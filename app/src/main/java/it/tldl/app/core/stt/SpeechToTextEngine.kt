package it.tldl.app.core.stt

import java.io.File

interface SpeechToTextEngine {
    /**
     * [language] is a Whisper language code; an empty string means automatic detection.
     * Models other than Whisper detect the language by themselves and ignore it.
     */
    fun initialize(modelDirectory: File, language: String, type: ModelType)
    fun transcribeStream(samples: ShortArray, onProgress: (progressPercent: Int, partialText: String) -> Unit): String
    fun release()
}
