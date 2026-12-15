package it.tldl.app.core.service

sealed class TranscriptionState {
    object Idle : TranscriptionState()
    /** Waiting for its audio to be copied, or for the transcription before it to end. */
    object Queued : TranscriptionState()
    object Decoding : TranscriptionState()
    data class Transcribing(val progress: Int, val partialText: String) : TranscriptionState()
    data class Success(val text: String) : TranscriptionState()
    /** [reason] lets a screen offer the way out, such as choosing a model. */
    data class Error(val message: String, val reason: ErrorReason = ErrorReason.OTHER) : TranscriptionState()
    object Cancelled : TranscriptionState()

    /** No further state follows. */
    val isTerminal: Boolean
        get() = this is Success || this is Error || this is Cancelled
}

/** Why a transcription failed, when a screen can do something about it. */
enum class ErrorReason {
    /** No transcription model is chosen, or its files are missing. */
    NO_MODEL,
    OTHER,
}

/** The transcription cannot start without a model: the user has to choose or download one. */
class MissingModelException(message: String) : IllegalStateException(message)
