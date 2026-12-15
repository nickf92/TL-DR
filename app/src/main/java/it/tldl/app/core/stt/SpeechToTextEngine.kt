package it.tldl.app.core.stt

import java.io.File

interface SpeechToTextEngine {
    /** [language] is a Whisper language code; an empty string means automatic detection. */
    fun initialize(modelDirectory: File, language: String)
    fun transcribeStream(samples: ShortArray, onProgress: (progressPercent: Int, partialText: String) -> Unit): String
    fun release()
}
