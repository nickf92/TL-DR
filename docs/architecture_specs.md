# Specifiche Tecniche e Architetturali (Rifinite)
**Progetto:** TL;DL - App di Trascrizione Vocale Offline e Privacy-First per Android

## 1. Sintesi delle Decisioni Architetturali (Grill-Me)

| Ambito | Scelta Architetturale | Rationale & Benefici |
| :--- | :--- | :--- |
| **Background Execution** | `Foreground Service` con notifica persistente e progress bar | Garantisce che l'elaborazione non venga terminata da Android durante l'uso di altre app e aggiorna in tempo reale la percentuale di completamento. |
| **Audio Pipeline & Decodifica** | `Android MediaCodec` (Primary) + `FFmpegKit audio-only` (Fallback) | Riduce la dimensione dell'APK di ~10-15MB sfruttando i decodificatori hardware nativi di Android (Opus, AAC, MP3), usando FFmpeg solo per formati non riconosciuti. |
| **Gestione Catalogo Modelli** | `Asset locale (bundled_manifest.json)` + Sync da Hugging Face (pianificato, #10/#130: oggi il catalogo è in `ModelManager`) | Funzionamento 100% offline out-of-the-box con aggiornamento remoto delle ultime novità quando la rete è disponibile. |
| **UX & Trigger Share Intent** | `Bottom Sheet su Activity Trasparente` | Interfaccia in sovraimpressione diretta sulle app di messaggistica (WhatsApp, Telegram) senza richiedere permessi speciali di overlay (`SYSTEM_ALERT_WINDOW`). |
| **Persistenza & Privacy** | `Room DB Cifrato` (Android KeyStore + AES-256/SQLCipher) | Cronologia opt-in criptata nativamente con chiavi generate in hardware safe-storage; di default vige la sola memoria RAM temporanea. |

---

## 2. Dettaglio Componenti e Flussi di Sistema

### 2.1. Pipeline Audio & Conversione (`AudioProcessor`)
1. **Ricezione File:** L'utente invia un file audio (es. `.opus` da WhatsApp, `.m4a` da Telegram, `.mp3`, `.wav`) all'app tramite `ACTION_SEND` (Share Intent).
2. **Estrazione e Parsing:** `MediaExtractor` analizza il contenitore e le tracce audio.
3. **Decodifica Hardware (`MediaCodec`):** L'audio viene decodificato in streaming PCM raw.
4. **Resampling & Downmixing:** I campioni audio vengono convertiti in **PCM 16-bit Mono @ 16000 Hz** (formato standard richiesto dai modelli STT).
5. **Fallback Strategy:** Se `MediaCodec` restituisce un errore di parsing/decodifica, l'operazione viene delegata a `FFmpegKit` per una conversione via codice C/C++.

*Per la specifica dettagliata della pipeline audio, fare riferimento a [audio_pipeline_specs.md](specs/audio_pipeline_specs.md).*

---

## 2.2. Motore STT (`sherpa-onnx` JNI Integration)
* **Pattern Strategy:** Interfaccia `SpeechToTextEngine` con classe concreta `SherpaOnnxEngine`.
* **Approccio Streaming (Chunk-based):** 
  * Il file PCM convertito viene passato al motore `sherpa-onnx` a blocchi (chunk di buffer audio).
  * Consente l'elaborazione progressiva e riduce il picco di allocazione RAM.
  * Fornisce feedback temporali frequenti per la barra di progresso nella notifica e nella UI.
* **Gestione Memoria RAM (Single-Model Constraint & JNI Release):**
  * Un solo modello caricato in memoria C++/JNI alla volta.
  * Invocazione esplicita di `release()` / `destroy()` prima del cambio modello e alla chiusura del servizio per liberare le risorse nativo-C++ e prevenire Out-Of-Memory (OOM) (Issue #15).
  * Il calcolo della RAM libera del dispositivo assegna un badge visivo **Verde** ai modelli compatibili nel catalogo.

*Per la specifica dell'integrazione JNI e calcolo RAM, fare riferimento a [sherpa_onnx_implementation_specs.md](specs/sherpa_onnx_implementation_specs.md).*

---

## 2.3. Trascrizione in Background (`TranscriptionService`)
* **Service Type:** `ForegroundService` (con tipo `shortService` o `dataSync` in base all'API level Android).
* **Notifica di Sistema:**
  * Mostra titolo "Trascrizione in corso...", percentuale avanzamento (0-100%) e pulsante "Annulla" (`ACTION_CANCEL`, Issue #12).
  * A completamento, la notifica si aggiorna in "Trascrizione completata" con azione rapida "Copia testo" o "Apri".
* **Scollegamento dalla UI:** Se la `BottomSheet` viene chiusa, il `TranscriptionService` continua la sua esecuzione senza perdite di stato.

---

## 2.4. Interfaccia Utente (Jetpack Compose & Material 3)
* **Theme:** Dynamic Colors (Material You) + AMOLED Dark Mode (Issue #18).
* **Activity:** `TransparentShareActivity` (tema `Theme.Transparent` / `Theme.Material3.DayNight.NoActionBar`).
* **Componenti UI principale:** `ModalBottomSheetLayout` con:
  * Anteprima stato (Loading / Progress Bar / Risultato).
  * Pulsanti d'azione rapida: *Copia negli appunti*, *Ricondividi testo*, *Riproduci audio originale* (Issue #11).
  * Suggerimento modello iniziale basato su RAM libera (Onboarding "Smart Default" & badge verdi, Issue #17).

---

## 2.5. Storage & Privacy Layer (`HistoryRepository`)
* **Default (RAM Cache):** `SessionMemoryStore` conserva gli ultimi testi trascritti solo in RAM finché il processo resta in vita.
* **Opt-In (Local History):**
  * Interruttore nelle Impostazioni: "Salva cronologia locale".
  * Se abilitato, i dati vengono persistiti in `AppDatabase` (Room) cifrato con **SQLCipher** / **Encrypted DB** tramite chiavi gestite dall'**Android KeyStore (AES-256)** (Issue #8).
  * Zero invio di dati all'esterno; zero analytics.
* **Chiave del database (#124):** la passphrase SQLCipher (32 byte casuali) è salvata in `tldl_keystore_prefs`, cifrata AES-GCM con una chiave dell'Android KeyStore (`DatabaseKeyManager`, `AndroidKeyStoreCipher`). Non viene mai usata una passphrase che non sia stata salvata, e l'apertura ha tre esiti espliciti:
  * **disponibile**: il database si apre;
  * **non disponibile**: il KeyStore ha un errore temporaneo. Non viene scritto nulla, la UI mostra "Cronologia non disponibile" con "Riprova", e le nuove trascrizioni restano in RAM;
  * **chiave persa**: chiave invalidata o assente, passphrase corrotta, oppure database presente senza passphrase dopo un ripristino. Nulla viene cancellato finché l'utente non sceglie "Ricomincia da zero", che elimina database, passphrase e chiave. Se manca la chiave ma non esiste ancora un database, non c'è nulla da perdere e se ne crea uno nuovo.
* **Backup:** `allowBackup="false"` esclude il backup cloud. `data_extraction_rules.xml` (Android 12+) e `backup_rules.xml` escludono comunque, sia dal cloud sia dal trasferimento tra dispositivi, il database e `tldl_keystore_prefs.xml`. La chiave del KeyStore non lascia mai il telefono, quindi una copia del database sarebbe illeggibile: la cronologia cifrata resta sul telefono che l'ha creata.

---

## 2.6. Pre-Processing VAD & Post-Processing Formattazione
* **VAD Trimming:** Silero VAD (`silero_vad.onnx` negli asset) filtra il silenzio e raggruppa il parlato in blocchi da al massimo 28 s prima dell'elaborazione STT (#157).
* **Text Formatting:** cleaner a regole opzionale (`TextCleaner`) che toglie le esitazioni e sistema spazi e maiuscole. I modelli di punteggiatura e SmolLM sono stati ritirati (#132, #133).

*Per la specifica completa dei moduli VAD e formattazione, fare riferimento a [vad_postprocessing_specs.md](specs/vad_postprocessing_specs.md).*

---

## 3. Guida allo Sviluppo e Contributi

Per la configurazione del campo di lavoro locale, l'esecuzione della suite di test unitari e le linee guida per le Pull Request, fare riferimento a [contributing.md](contributing.md).
