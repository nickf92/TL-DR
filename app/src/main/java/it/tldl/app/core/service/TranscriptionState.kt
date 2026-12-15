package it.tldl.app.core.service

sealed class TranscriptionState {
    object Idle : TranscriptionState()
    /** Waiting for its audio to be copied, or for the transcription before it to end. */
    object Queued : TranscriptionState()
    object Decoding : TranscriptionState()
    data class Transcribing(val progress: Int, val partialText: String) : TranscriptionState()
    data class Success(val text: String) : TranscriptionState()
    data class Error(val message: String) : TranscriptionState()
    object Cancelled : TranscriptionState()

    /** No further state follows. */
    val isTerminal: Boolean
        get() = this is Success || this is Error || this is Cancelled
}
