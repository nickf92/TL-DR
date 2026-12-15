package it.tldl.app.ui

import it.tldl.app.core.service.ErrorReason
import it.tldl.app.core.service.TranscriptionState

/** What the share sheet shows: one screen for each moment of a transcription. */
sealed interface SheetUiState {
    /** Queued behind another transcription, or the audio is still being copied. */
    data object Waiting : SheetUiState

    /** Opening the audio or loading the model: no progress to show yet. */
    data object Preparing : SheetUiState

    /** Speech being transcribed: [percent] done and the text so far. */
    data class Transcribing(val percent: Int, val partialText: String) : SheetUiState

    data class Done(val text: String) : SheetUiState

    /** Finished, but no speech was recognised. */
    data object NoSpeech : SheetUiState

    /** The transcription cannot start until a model is chosen or downloaded. */
    data object NoModel : SheetUiState

    data class Failed(val message: String) : SheetUiState

    data object Cancelled : SheetUiState

    /** No further state follows: the sheet shows its result and can be closed. */
    val isFinal: Boolean
        get() = this is Done || this is NoSpeech || this is NoModel || this is Failed || this is Cancelled
}

/** The progress at which the model is loaded and the speech starts to come in. */
private const val TRANSCRIPTION_START_PERCENT = 20

/** The sheet's screen for [state]. */
fun sheetUiState(state: TranscriptionState): SheetUiState = when (state) {
    TranscriptionState.Idle, TranscriptionState.Queued -> SheetUiState.Waiting
    TranscriptionState.Decoding -> SheetUiState.Preparing
    is TranscriptionState.Transcribing ->
        if (state.progress < TRANSCRIPTION_START_PERCENT && state.partialText.isBlank()) SheetUiState.Preparing
        else SheetUiState.Transcribing(state.progress.coerceIn(0, 100), state.partialText.trim())
    is TranscriptionState.Success ->
        if (state.text.isBlank()) SheetUiState.NoSpeech else SheetUiState.Done(state.text.trim())
    is TranscriptionState.Error ->
        if (state.reason == ErrorReason.NO_MODEL) SheetUiState.NoModel else SheetUiState.Failed(state.message)
    TranscriptionState.Cancelled -> SheetUiState.Cancelled
}
