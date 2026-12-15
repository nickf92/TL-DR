# Report di analisi — TL;DL (dicembre 2026)

> Analisi statica del codice al commit `622979a`. Non è stato possibile compilare né eseguire i test: nel container non c'è un Android SDK. I riferimenti sono nel formato `file:riga`.

## 1. Che cosa fa l'app

App Android (Kotlin + Compose) che trascrive on-device i vocali condivisi da WhatsApp e Telegram:

1. `TransparentShareActivity` riceve l'intent `SEND audio/*`, copia il file in `cacheDir` e avvia `TranscriptionService` (foreground service).
2. `TranscriptionPipeline` decodifica l'audio con `AudioEngine` (MediaCodec, con FFmpegKit come fallback) in PCM 16 kHz mono, carica il modello Whisper con sherpa-onnx, trascrive a finestre da 30 s, applica un post-processing opzionale e salva nella cronologia.
3. Lo stato passa attraverso uno `StateFlow` statico verso il `TranscriptionBottomSheet`.
4. `MainActivity` mostra la cronologia (in RAM, oppure in Room + SQLCipher con opt-in) e le impostazioni. Da lì si scaricano i modelli (WorkManager + OkHttp da Hugging Face) e si sceglie il "text cleaner" (regole, punteggiatura ONNX, SmolLM).

## 2. Giudizio sullo stato attuale

**Sintesi: prototipo avanzato, non ancora pronto per il rilascio.** L'idea è solida e il flusso principale (condividi → trascrivi con Whisper → copia) è implementato in modo leggibile, ma ci sono problemi seri di ciclo di vita e di concorrenza nel servizio, e diverse funzionalità annunciate nel README sono assenti o non funzionano.

| Area | Valutazione | Note |
|---|---|---|
| Architettura core (audio → STT) | 🟡 Discreta | Interfacce pulite (`AudioDecoder`, `SpeechToTextEngine`, `TextCleanerEngine`), pipeline testabile. |
| Ciclo di vita servizio/activity | 🔴 Critica | Il servizio non si ferma mai, i job concorrenti condividono il motore nativo, l'annullamento non è reale (§5). |
| Qualità della trascrizione | 🟡 | Whisper con lingua fissata a "it", tagli netti ogni 30 s, resampling senza filtro anti-aliasing. |
| Post-processing | 🔴 | Il cleaner a regole altera il significato, SmolLM in pratica non funziona e il modello di punteggiatura è zh-en. |
| Privacy/sicurezza | 🟢/🟡 | Buone basi (`allowBackup=false`, KeyStore, controllo path traversal), ma il DB si apre anche senza opt-in e il fallback della chiave porta a perdita silenziosa dei dati. |
| UI | 🟡 | Curata (M3, dialog, haptics), ma `MainActivity.kt` è un monolite di 1121 righe e il cleaner gira nella composition. |
| Coerenza documentazione ↔ codice | 🔴 | README e PRD descrivono SenseVoice, Moonshine, sync del catalogo da HF, VAD e NDK/CMake: nulla di tutto questo esiste. `bundled_manifest.json` non è mai letto. |
| Test e CI | 🟡 | 33 test unitari e CI con test, lint e assembleRelease. Mancano test strumentali e test sul servizio reale. `RegexBenchmarkTest` è un benchmark, non un test. |
| Dipendenze | 🟡 | Room `2.7.0-alpha13` con kapt, `android-database-sqlcipher` deprecato, fork non ufficiale di FFmpegKit (`io.github.maxrave-dev`), due copie di ONNX Runtime. |

## 3. Bug funzionali

Ordinati per gravità. "Confermato" vuol dire che il problema si vede direttamente nel codice; "Probabile" vuol dire che dipende dal comportamento del runtime e va verificato su dispositivo.

### 🔴 Critici

**B1. Il foreground service non si ferma mai dopo successo o errore** (confermato)
`TranscriptionService.kt:98-106`: nei rami `Success` e `Error` viene solo aggiornata la notifica. `stopForeground` e `stopSelf` non vengono mai chiamati. Il servizio resta in foreground a tempo indeterminato e la notifica non si può chiudere. Su Android 15+ il tipo `dataSync` ha anche un limite di 6 h al giorno, che viene consumato inutilmente.
*Fix:* dopo uno stato terminale chiamare `stopForeground(STOP_FOREGROUND_DETACH)` (la notifica "Completata" resta visibile ma si può chiudere) e poi `stopSelf(startId)`.

**B2. Trascrizioni concorrenti condividono lo stesso `SherpaOnnxEngine`** (confermato)
`TranscriptionService.kt:27,84`: se arriva una seconda condivisione mentre una trascrizione è in corso, parte un nuovo job senza annullare il precedente. Entrambi usano la stessa istanza `sttEngine`. `initialize()` chiama `release()` (`SherpaOnnxEngine.kt:12`) e libera il recognizer nativo che l'altro thread sta usando. Il risultato è un use-after-free JNI, quindi un crash nativo (SIGSEGV), oppure due job che si sovrascrivono lo stato a vicenda.
*Fix:* un motore per job, oppure una coda o un `Mutex` che serializza le richieste. In alternativa si annulla il job precedente e si aspetta che termini (`cancelAndJoin`).

**B3. L'annullamento non interrompe davvero il lavoro** (confermato)
`ACTION_CANCEL` chiama `job.cancel()`, ma la trascrizione è codice bloccante (decodifica MediaCodec e `engine.decode()` nativo) senza punti di sospensione né `ensureActive()`. Il thread continua fino alla fine e poi:
- chiama `onProgress` e riporta `_state` a `Transcribing`/`Success` dopo che era stato messo a `Idle`;
- pubblica una notifica orfana dopo `stopSelf()`;
- **salva comunque la trascrizione nella cronologia**.
*Fix:* `coroutineContext.ensureActive()` tra un chunk e l'altro (in `transcribeOffline` e nel loop MediaCodec), poi controllo `isActive` prima di emettere stato e salvare.

**B4. "Riproduci audio" non funziona a trascrizione terminata** (confermato)
`TranscriptionPipeline.kt:61` cancella `audioFile` nel `finally`, cioè lo stesso file che `TransparentShareActivity` usa per la riproduzione (`currentCacheFile`). Se l'utente preme ▶ dopo la fine, vede "File audio non disponibile". Funziona solo se il player era già stato creato prima della cancellazione. Il commit `e049e6b` ha corretto la cancellazione in `onDestroy`, ma non questa.
*Fix:* la pipeline non deve cancellare il file di input. Lo cancella il proprietario (l'activity in `onDestroy`, o una pulizia della cache all'avvio).

**B5. Il bottom sheet mostra la trascrizione precedente** (confermato)
Lo `StateFlow` è statico e non viene mai riportato a `Idle` dopo `Success`. Se la copia del file fallisce (`TransparentShareActivity.kt:201`), se l'URI è nullo o se l'activity viene aperta dalla notifica, il sheet mostra il testo della trascrizione **precedente** con `isFinished=true`, come se fosse il risultato del nuovo audio. Anche nel caso normale può comparire per un frame il vecchio testo prima che il servizio imposti `Decoding` (probabile).
*Fix:* includere nello stato un id della richiesta, oppure resettare a `Idle` all'avvio di una nuova richiesta e gestire esplicitamente lo stato "nessun audio / errore di lettura".

### 🟠 Alti

**B6. Il cleaner SmolLM non funziona e quando funziona tronca il testo** (confermato/probabile)
`TextCleaner.kt:94-191`, `BpeTokenizer.kt`:
- il tokenizer non è un vero BPE: cerca parole intere nel vocabolario con fallback per carattere, non codifica gli spazi come `Ġ` e non applica i merge. I token prodotti non corrispondono a quelli del modello;
- i modelli `onnx-community/*` richiedono di solito anche `position_ids` e `past_key_values.*` come input. Senza questi input `session.run` va in eccezione e si ricade silenziosamente sul cleaner a regole (probabile). Inoltre il `catch` imposta `isOrtAvailable=false` per sempre;
- quando l'inferenza riesce, `maxNewTokens = 128` tronca l'output e **sostituisce l'intera trascrizione con un testo parziale**: è una perdita di contenuto;
- un modello da 135M parametri non è affidabile sull'italiano, quindi alto rischio di riscritture errate.

**B7. Il cleaner a regole altera il significato** (confermato)
`FILLER_REGEX` cancella parole italiane comuni e piene di significato: *tipo* ("che tipo di…"), *guardi*, *senta* (verbi), *diciamo*, *insomma*, *praticamente*. Per esempio "Senta, che tipo di contratto?" diventa "Che di contratto?". Inoltre `PUNCT_SPACE_ADD_REGEX` trasforma "..." in ". . ." e spezza URL ed email ("example.com" diventa "example. com").

**B8. Il modello di punteggiatura è cinese/inglese** (confermato)
`punct-onnx` è `ct-transformer-zh-en`: sull'italiano dà risultati scarsi o sbagliati, ma viene proposto come "Ripristino Punteggiatura IA" per testi in italiano.

**B9. Le finestre Whisper da 30 s tagliano le parole e generano allucinazioni** (confermato)
`SherpaOnnxEngine.kt:116`: le finestre sono consecutive e senza sovrapposizione, quindi una parola a cavallo di 30 s viene persa o deformata. Un audio di 31 s produce una seconda finestra da 1 s, e Whisper sull'italiano tende ad allucinare su segmenti brevi o silenziosi (classico "Sottotitoli a cura di…").
*Fix:* segmentare con Silero VAD (già previsto nei documenti di specifica) oppure usare finestre sovrapposte con taglio sulle pause.

**B10. Il riepilogo dei download si blocca dopo un retry** (probabile)
`SettingsViewModel.kt:196-239`: si osserva `getWorkInfosByTagFlow("download_<id>")`, ma il tag include anche i `WorkInfo` dei tentativi precedenti (`FAILED`/`CANCELLED`), che WorkManager conserva fino al pruning. Dopo un download fallito e ritentato:
- `hasFailed` resta `true`, quindi l'errore resta visibile anche durante il nuovo download;
- `workInfos.all { SUCCEEDED }` non diventa mai vero, quindi `refreshModels()` non viene chiamato e il modello non risulta scaricato finché non si riapre la schermata.
Inoltre, dopo la ricreazione del ViewModel l'osservazione dei download in corso non viene ripresa.
*Fix:* osservare `getWorkInfosForUniqueWorkFlow(name)` e riagganciarsi nell'`init`.

**B11. Perdita silenziosa della cronologia in caso di problemi con il KeyStore** (confermato)
`DatabaseProvider.kt:69-78`: se la decifratura della passphrase fallisce (chiave KeyStore invalidata, restore del dispositivo e simili), il `catch` pensato per i test JVM genera una **chiave casuale nuova** in produzione. SQLCipher poi non riesce ad aprire il DB, gli errori vengono ingoiati (`SettingsViewModel.loadHistory`, `TranscriptionPipeline`) e l'utente vede una cronologia vuota senza alcun messaggio. Inoltre i salvataggi successivi falliscono in silenzio.

### 🟡 Medi

- **B12. Il cleaner gira due volte, sul main thread e dentro la composition.** `TranscriptionBottomSheet.kt:70` chiama `textCleaner.cleanText()` dentro `remember{}`. Con `punct-onnx` o SmolLM questo carica un modello ONNX sul main thread, quindi jank o ANR. Il testo inoltre era già stato pulito dalla pipeline se il cleaner è attivo.
- **B13. La copia del file avviene sul main thread.** `TransparentShareActivity.kt:185`: `input.copyTo(output)` in `onCreate`. Un vocale lungo letto da un content provider può causare un ANR.
- **B14. La barra di avanzamento torna indietro.** La pipeline emette 20%, poi `transcribeOffline` per audio ≤ 30 s emette 10% e 50% (`SherpaOnnxEngine.kt:121-123`). Inoltre come "testo trascritto" vengono mostrati messaggi di servizio ("Avvio Whisper...").
- **B15. Whisper è fissato a `language = "it"`** (`SherpaOnnxEngine.kt:50`), mentre il catalogo presenta i modelli come "Multilingua". Un vocale in un'altra lingua viene forzato in italiano.
- **B16. Il motore streaming (Zipformer) non chiama `inputFinished()`.** Gli ultimi frame non vengono decodificati e la coda del vocale va persa. Il codice oggi è morto (nessun modello Zipformer nel catalogo), ma diventa un bug appena se ne aggiunge uno.
- **B17. Con `ACTION_START` e `audioPath == null`** il servizio va in foreground e non fa nient'altro, quindi resta in foreground per sempre.
- **B18. `SEND_MULTIPLE`** elabora silenziosamente solo il primo file.
- **B19. Lettura FFmpeg:** se `fis.read` restituisce un numero dispari di byte, l'ultimo byte viene scartato e tutti i campioni successivi risultano sfasati, cioè rumore (`FFmpegAudioDecoder.kt:47`). Su file locali è raro ma possibile.
- **B20. Disattivando l'opt-in della cronologia** i dati già salvati restano sul disco cifrati e non vengono mostrati. Per un'app privacy-first andrebbe chiesto all'utente se cancellarli.
- **B21. I file `input_audio_*` in cache** restano orfani se il servizio non parte o se il processo viene ucciso: nessuna pulizia all'avvio.
- **B22. `MediaExtractor.setDataSource`** può lanciare un'eccezione prima del `try`, e in quel caso l'extractor non viene rilasciato (`MediaCodecAudioDecoder.kt:20`).

## 4. Ottimizzazioni prestazionali

In ordine di impatto stimato.

1. **Spostare il post-processing fuori dalla composition e dal main thread** (vedi B12). È l'unico punto in cui oggi l'app può andare in ANR per colpa propria.
2. **Picco di memoria nella decodifica.** Per un vocale di 10 minuti a 48 kHz stereo:
   - `sampleChunks` (circa 115 MB di short);
   - `rawPcm` (altri circa 115 MB);
   - `monoPcm` e il buffer ricampionato;
   - `FloatArray` in `SherpaOnnxEngine` (×2 byte rispetto agli short);
   - `copyOfRange` per ogni chunk.
   Proposte:
   - fare downmix e conversione a `float` **in streaming**, direttamente dal buffer di output di MediaCodec, in un unico array che cresce;
   - eliminare il resampling manuale, perché `acceptWaveform(samples, sampleRate)` di sherpa-onnx ricampiona già internamente (con qualità migliore dell'interpolazione lineare senza anti-aliasing usata ora);
   - in alternativa, passare chunk direttamente al motore senza materializzare tutto l'audio.
3. **Usare il VAD (Silero, già supportato da sherpa-onnx) per eliminare i silenzi.** Si riduce la durata da trascrivere (tipicamente del 15–30% nei vocali), si migliora la segmentazione (risolve B9) e si riducono le allucinazioni.
4. **`numThreads = 2` fisso.** Conviene calcolarlo sui core disponibili, per esempio `min(4, availableProcessors())`. Su SoC moderni l'encoder Whisper scala bene fino a 4 thread.
5. **Modello caldo.** Oggi il modello viene caricato e rilasciato a ogni trascrizione (circa 0,5–2 s per Whisper base/small). Si può tenere il recognizer in memoria per N secondi dopo l'ultima richiesta, rilasciandolo su `onTrimMemory` o allo scadere del timeout. È utile quando si condividono più vocali di fila.
6. **Il DB SQLCipher si apre anche senza opt-in.** `HistoryRepository.getInstance` carica le librerie native SQLCipher e fa una decifratura KeyStore a ogni prima trascrizione, anche quando la cronologia persistente è disattivata. Conviene aprire il DB in modo lazy, solo con opt-in attivo.
7. **`OfflinePunctuation` viene creato a ogni chiamata** (`TextCleaner.kt:85`) e SmolLM ricrea `OrtSession` a ogni chiamata, senza KV cache: la generazione costa O(n²) perché ogni token rielabora tutto il prompt. Se SmolLM resta, servono una sessione riusata e KV cache.
8. **Due runtime ONNX nell'APK.** `onnxruntime-android` 1.18 più quello incluso in sherpa-onnx, con `pickFirst` su `libonnxruntime.so`: APK più pesante e rischio di mismatch ABI tra i due binding. Se SmolLM viene rimosso o rifatto, va eliminata la dipendenza separata.
9. **I/O sul main thread in `SettingsViewModel`.** `refreshModels()` gira su `viewModelScope` (Main) e chiama `isModelDownloaded` per ogni modello (accessi al file system). Va spostato su `Dispatchers.IO`. Inoltre `deleteHistoryItem` e `clearHistory` richiamano `loadHistory()`, che cancella e riavvia la collect del Flow: è superfluo, perché Room o lo `StateFlow` emettono già da soli.
10. **Dimensione APK:** ABI `armeabi-v7a`, `arm64-v8a` e `x86_64` in un unico APK, con FFmpeg, sherpa-onnx e due copie di ORT. Servono AAB con split per ABI, e va valutato se FFmpeg serve davvero: MediaCodec copre già Opus, AAC e MP3, che sono il 99% dei vocali.

## 5. Proposte di miglioramento (per priorità)

### P0 — Stabilità (prima di qualsiasi rilascio)
1. **Rifare il ciclo di vita di `TranscriptionService`:** `stopSelf` sugli stati terminali (B1), una coda o un `Mutex` per una trascrizione alla volta (B2), annullamento cooperativo (B3), gestione di `audioPath` nullo (B17).
2. **Stato legato alla singola richiesta:** id della richiesta nello stato, reset all'avvio, niente testo vecchio mostrato (B5).
3. **Proprietà del file audio chiara:** l'activity lo crea, la pipeline lo legge senza cancellarlo, pulizia della cache all'avvio (B4, B21).
4. **Copia dell'URI in background** (B13). Con l'occasione si può passare l'URI al servizio e copiare lì.
5. **Test di regressione** per B1–B5. `TranscriptionPipelineTest` e `TranscriptionServiceTest` esistono già e si possono estendere con un fake engine lento o bloccante.

### P1 — Correttezza delle funzionalità
6. **Disattivare o sistemare il post-processing:** rendere il filtro filler conservativo (solo *ehm*, *mmm*, *eh* isolati) e togliere SmolLM dalla UI finché non c'è un tokenizer reale con KV cache (B6–B8). Il cleaner a regole va eseguito una sola volta, in background (B12).
7. **VAD e segmentazione sulle pause** per Whisper (B9 e §4.3).
8. **Lingua configurabile o auto-detect** (`language = ""` in sherpa-onnx fa il rilevamento) (B15).
9. **Download robusti:** osservare per unique work (B10), `Result.retry()` con backoff sugli errori di rete, verifica SHA-256 dei file scaricati (oggi un file troncato di più di 1 KB viene considerato valido), ripresa con header `Range`.
10. **Gestione della chiave DB:** niente chiave casuale silenziosa in produzione. Avvisare l'utente e offrire il reset della cronologia (B11). Chiedere se cancellare il DB quando si disattiva l'opt-in (B20).

### P2 — Coerenza e manutenibilità
11. **Allineare README e PRD al codice**, oppure implementare quanto promesso:
    - catalogo da `bundled_manifest.json` e sync remoto (issue #10, già in backlog);
    - SenseVoice e Moonshine, che `SherpaOnnxEngine` non sa caricare (supporta solo transducer e Whisper) e i cui URL nel manifest puntano a un singolo `model.onnx` senza `tokens.txt`;
    - VAD;
    - NDK/CMake, che non c'è;
    - URL di clone `tuo-username/TL-DL`.
12. **Spezzare `MainActivity.kt` (1121 righe)** in `HistoryScreen`, `SettingsScreen` e componenti separati. Separare anche `HistoryViewModel` da `SettingsViewModel`.
13. **Togliere i typealias fuorvianti** (`AudioProcessor = AudioEngine`, `LocalTextCleaner`, `RuleBasedTextCleaner`, `OnnxPunctuationTextCleaner` e `SmolLmTextCleaner` sono tutti `TextCleaner`): nascondono il fatto che c'è una sola classe.
14. **Dipendenze:**
    - Room stabile con KSP al posto di `2.7.0-alpha13` e kapt;
    - `net.zetetic:sqlcipher-android` al posto del deprecato `android-database-sqlcipher`;
    - Compose BOM aggiornato;
    - valutare se eliminare FFmpegKit (progetto ufficiale ritirato, ora si usa un fork di terzi: rischio supply chain);
    - `exportSchema = true` e migrazioni vere al posto di `fallbackToDestructiveMigration`, che cancellerebbe la cronologia cifrata dell'utente al primo cambio di schema.
15. **Tipo di foreground service:** `dataSync` è pensato per il trasferimento dati. Per elaborazione locale su API 35+ è più corretto `mediaProcessing`, che evita problemi con la policy di Google Play.
16. **Stringhe hardcoded in italiano nel codice:** spostarle in `strings.xml` per abilitare la localizzazione.
17. **Test:** spostare `RegexBenchmarkTest` fuori dalla suite (o trasformarlo in un vero benchmark), aggiungere un test strumentale end-to-end con un WAV breve e un modello piccolo, e un test sulla decodifica MediaCodec per file stereo a 48 kHz.

### P3 — Nice to have
18. Tenere il modello caldo e calcolare i thread in modo adattivo (§4.4–4.5).
19. Supporto reale a `SEND_MULTIPLE` con una coda di trascrizioni (B18).
20. Mostrare la durata dell'audio e un timestamp per segmento nella cronologia (`durationSeconds` esiste nell'entity ma è sempre 0).
