# Specifica Tecnica: Pipeline di Decodifica Audio (`AudioEngine`)

**Modulo:** `it.tldl.app.core.audio`  
**Aggiornata:** 15 dicembre 2026 (streaming #129, rimozione FFmpegKit #141)  
**Stato:** Approvato

---

## 1. Obiettivo ed architettura

`AudioEngine` (alias `AudioProcessor`) converte qualsiasi vocale condiviso (WhatsApp, Telegram, Signal o altre app) in **PCM 16000 Hz, mono, 16 bit**, il formato richiesto da `sherpa-onnx`.

- **Un solo decoder, quello di sistema (`MediaCodecAudioDecoder`):** `MediaExtractor` riconosce il contenitore dal contenuto del file, a prescindere dal nome, e `MediaCodec` decodifica, spesso in hardware. Non servono librerie native in più.
- **FFmpegKit è stato rimosso (#141, decisione del 15/12/2026).** Il progetto ufficiale è ritirato, il fork di terzi era un rischio per la supply chain e le sue librerie non erano allineate a 16 KB (#125). Tutti i formati dei vocali sono coperti da MediaCodec. Un formato che Android non legge produce l'errore esplicito "Formato audio non supportato". `AudioEngine` accetta ancora un `fallbackDecoder` opzionale, come punto di estensione.
- **Streaming (#129):** il decoder passa l'audio a blocchi (`AudioDecoder.decode(file, onTotalSamples, sink)`). Downmix e ricampionamento (`StreamingResampler`) avvengono blocco per blocco, e la pipeline collega decoder e motore STT con un `Channel` limitato. La memoria non dipende dalla durata del file.

```
 Vocale condiviso (copia in cache)
            |
            v
 AudioEngine.decode()  --- errore --->  "Formato audio non supportato"
            |
            v
 MediaCodecAudioDecoder: MediaExtractor -> MediaCodec -> downmix -> StreamingResampler
            |
            v  blocchi PCM 16 kHz mono (Channel, max 8 in attesa)
 SpeechToTextEngine.transcribe()
```

---

## 2. Formati supportati

| Formato / Contenitore | Estensione tipica | MediaCodec | Note |
| :--- | :--- | :--- | :--- |
| **Opus (Ogg)** | `.opus`, `.ogg` | Nativo da Android 10 | Vocali **WhatsApp** |
| **AAC / M4A** | `.m4a`, `.aac` | Hardware | Vocali **Telegram** |
| **MP3** | `.mp3` | Hardware | Audio generico |
| **FLAC** | `.flac` | Nativo | Audio ad alta fedeltà |
| **AMR-NB / AMR-WB** | `.amr`, `.3gp` | Nativo | Registrazioni telefoniche, vocali vecchi |
| **WAV (PCM)** | `.wav` | Nativo | |

---

## 3. Parametri di uscita

- **Sample rate:** 16000 Hz. Ricampionamento lineare in streaming, con lo stesso risultato del ricampionamento sull'intero file.
- **Canali:** 1. Downmix come media dei canali per ogni frame.
- **Encoding:** PCM 16 bit.

---

## 4. Errori e risorse

1. **Annullamento:** `ensureActive` a ogni giro del ciclo di MediaCodec. Un annullamento non viene trattato come errore.
2. **Cleanup:** `MediaExtractor` e `MediaCodec` vengono sempre rilasciati, anche quando qualcosa fallisce (#151).
3. **Errore a metà file:** se un decoder di riserva è configurato, interviene solo quando il primario fallisce prima di aver mandato audio. Altrimenti ripeterebbe audio già trascritto.
