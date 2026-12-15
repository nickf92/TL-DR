package it.tldl.app.ui

import it.tldl.app.core.service.TranscriptionState

/** "Vocale 2 di 5" for one of several shared voice notes; null for a single one. */
internal fun batchLabel(index: Int, total: Int): String? =
    if (total <= 1 || index !in 0 until total) null else "Vocale ${index + 1} di $total"

/**
 * One line on the whole batch, such as "2 completati · 1 in corso · 2 in coda";
 * null for a single voice note. Failed and cancelled notes count as done.
 */
internal fun batchSummary(states: List<TranscriptionState>): String? {
    if (states.size <= 1) return null
    val done = states.count { it.isTerminal }
    val queued = states.count { it is TranscriptionState.Queued || it is TranscriptionState.Idle }
    val running = states.size - done - queued
    return buildList {
        if (done > 0) add("$done completati")
        if (running > 0) add("$running in corso")
        if (queued > 0) add("$queued in coda")
    }.joinToString(" · ")
}

/** The notes "Annulla tutti" stops: those not yet finished, in order. */
internal fun <T> unfinished(ids: List<T>, stateOf: (T) -> TranscriptionState): List<T> =
    ids.filterNot { stateOf(it).isTerminal }
