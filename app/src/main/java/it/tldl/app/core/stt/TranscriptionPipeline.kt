package it.tldl.app.core.stt

import it.tldl.app.core.audio.AudioProcessor
import it.tldl.app.core.database.HistoryRepository
import it.tldl.app.core.service.TranscriptionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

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
        try {
            onProgress(TranscriptionState.Decoding)

            val pcmData = audioProcessor.processAudioFile(audioFile)
            job?.ensureActive()

            onProgress(TranscriptionState.Transcribing(5, "Caricamento modello in RAM..."))

            val model = modelManager.getActiveModel()
                ?: throw IllegalStateException("Nessun modello scaricato. Apri l'app per scaricare un modello.")

            val modelPath = modelManager.getModelPath(model.id)
                ?: throw IllegalStateException("Modello ${model.name} non scaricato. Scaricalo nelle impostazioni.")

            onProgress(TranscriptionState.Transcribing(10, "Caricamento ${model.name} in RAM..."))
            val language = modelManager.getTranscriptionLanguage()
            sttEngine.initialize(modelPath, language, model.type)
            job?.ensureActive()
            onProgress(TranscriptionState.Transcribing(20, "Modello pronto in RAM. Avvio trascrizione..."))

            val rawResult = sttEngine.transcribeStream(pcmData) { progress, partial ->
                // Thrown out of the engine's chunk loop, which releases its native stream first.
                job?.ensureActive()
                onProgress(TranscriptionState.Transcribing(progress, partial))
            }

            // The rule-based cleaner is tuned for Italian.
            val finalResult = if (modelManager.isTextCleanerEnabled() && language == "it") {
                onProgress(TranscriptionState.Transcribing(98, "Pulizia testo con Post-Processor..."))
                textCleaner.cleanText(rawResult)
            } else {
                rawResult
            }

            // A cancelled transcription is neither saved nor reported as done.
            currentCoroutineContext().ensureActive()
            historyRepository?.let { repo ->
                try {
                    val displayName = if (audioFile.name.startsWith("input_audio_")) "Trascrizione Vocale" else audioFile.name
                    repo.saveTranscription(displayName, finalResult)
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
