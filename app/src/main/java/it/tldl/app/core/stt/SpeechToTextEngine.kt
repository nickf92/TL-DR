package it.tldl.app.core.stt

import kotlinx.coroutines.channels.ReceiveChannel
import java.io.File

interface SpeechToTextEngine {
    /**
     * [language] is a Whisper language code; an empty string means automatic detection.
     * Models other than Whisper detect the language by themselves and ignore it.
     */
    fun initialize(modelDirectory: File, language: String, type: ModelType)

    /**
     * Transcribes the 16 kHz mono PCM blocks of [audio] as they arrive, keeping only the chunk
     * being decoded in memory. After each decoded chunk, [onProgress] gets the samples read so
     * far and the text so far; it may throw to stop the transcription.
     */
    suspend fun transcribe(
        audio: ReceiveChannel<ShortArray>,
        onProgress: (samplesRead: Long, partialText: String) -> Unit
    ): String

    fun release()
}
