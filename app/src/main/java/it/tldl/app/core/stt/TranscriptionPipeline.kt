package it.tldl.app.core.stt

import it.tldl.app.core.audio.AudioProcessor
import it.tldl.app.core.database.HistoryRepository
import it.tldl.app.core.service.MissingModelException
import it.tldl.app.core.service.TranscriptionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.concurrent.atomic.AtomicLong

class TranscriptionPipeline(
    private val audioProcessor: AudioProcessor = AudioProcessor(),
    private val sttEngine: SpeechToTextEngine = SherpaOnnxEngine(),
    private val modelManager: ModelManager,
    private val textCleaner: TextCleanerEngine = LocalTextCleaner(),
    private val historyRepository: HistoryRepository? = null,
    /** false keeps the model in memory for the next audio: the caller then releases the engine. */
    private val releaseEngineAfterUse: Boolean = true,
    /** false leaves the audio to its owner, e.g. the share sheet that plays it back. */
    private val deleteInputAfterUse: Boolean = true
) {

    suspend fun execute(
        audioFile: File,
        onProgress: (TranscriptionState) -> Unit
    ): String {
        // A cancel is observed between stages and between the chunks of the STT engine,
        // without waiting for the whole file.
        val job = currentCoroutineContext()[Job]
        // Every sample the decoder produced: the real length of the audio, for the history.
        val decodedSamples = AtomicLong(0)
        try {
            onProgress(TranscriptionState.Decoding)

            val model = modelManager.getActiveModel()
                ?: throw MissingModelException("Nessun modello scaricato. Apri l'app per scaricare un modello.")

            val modelPath = modelManager.getModelPath(model.id)
                ?: throw MissingModelException("Modello ${model.name} non scaricato. Scaricalo nelle impostazioni.")

            // The text of Transcribing is always transcribed speech: none yet while the model loads.
            onProgress(TranscriptionState.Transcribing(10, ""))
            val language = modelManager.getTranscriptionLanguage()
            sttEngine.initialize(modelPath, language, model.type)
            job?.ensureActive()
            onProgress(TranscriptionState.Transcribing(20, ""))

            // Decoding and transcription run side by side and pass the audio in blocks: at most
            // PCM_BUFFER_BLOCKS wait between them, whatever the length of the file.
            val rawResult = coroutineScope {
                val blocks = Channel<ShortArray>(PCM_BUFFER_BLOCKS)
                val totalSamples = AtomicLong(0)
                launch {
                    try {
                        audioProcessor.decode(audioFile, { totalSamples.set(it) }) { block ->
                            decodedSamples.addAndGet(block.size.toLong())
                            blocks.send(block)
                        }
                        blocks.close()
                    } catch (t: Throwable) {
                        blocks.close(t) // the engine stops with the decoder's error
                        throw t
                    }
                }
                sttEngine.transcribe(blocks) { samplesRead, partial ->
                    // Thrown out of the engine's chunk loop, which releases its native stream first.
                    job?.ensureActive()
                    onProgress(TranscriptionState.Transcribing(streamProgress(samplesRead, totalSamples.get()), partial))
                }.also {
                    // An engine that stopped reading early must not leave the decoder waiting.
                    blocks.cancel()
                }
            }

            // The rule-based cleaner is tuned for Italian.
            val finalResult = if (modelManager.isTextCleanerEnabled() && language == "it") {
                onProgress(TranscriptionState.Transcribing(98, rawResult))
                textCleaner.cleanText(rawResult)
            } else {
                rawResult
            }

            // A cancelled transcription is neither saved nor reported as done.
            currentCoroutineContext().ensureActive()
            historyRepository?.let { repo ->
                try {
                    val displayName = if (audioFile.name.startsWith("input_audio_")) "Trascrizione Vocale" else audioFile.name
                    repo.saveTranscription(displayName, finalResult, durationSeconds(decodedSamples.get()))
                } catch (t: Throwable) {
                    // Ignore optional history saving errors
                }
            }

            onProgress(TranscriptionState.Success(finalResult))
            return finalResult
        } finally {
            if (releaseEngineAfterUse) sttEngine.release()
            if (deleteInputAfterUse && audioFile.exists()) {
                audioFile.delete()
            }
        }
    }
}

/** Blocks of decoded audio that may wait for the engine: a few seconds at most. */
internal const val PCM_BUFFER_BLOCKS = 8

/**
 * The share of the work done, from 20 (model loaded) to 95 (text cleaning), after reading
 * [samplesRead] of [totalSamples]. With an unknown length it grows ever more slowly.
 */
internal fun streamProgress(samplesRead: Long, totalSamples: Long): Int {
    val done = when {
        totalSamples > 0 -> samplesRead.toDouble() / totalSamples
        else -> samplesRead.toDouble() / (samplesRead + 60L * SpeechChunker.SAMPLE_RATE)
    }
    return (20 + 75 * done.coerceIn(0.0, 1.0)).toInt()
}

/** Whole seconds of 16 kHz audio, rounded to the nearest. */
internal fun durationSeconds(samples: Long): Int =
    ((samples + SpeechChunker.SAMPLE_RATE / 2) / SpeechChunker.SAMPLE_RATE).toInt()
