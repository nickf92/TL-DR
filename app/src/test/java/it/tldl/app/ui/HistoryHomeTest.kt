package it.tldl.app.ui

import it.tldl.app.core.database.HistoryAvailability
import it.tldl.app.core.database.TranscriptionEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class HistoryHomeTest {

    private val rome = ZoneId.of("Europe/Rome")
    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        LocalDateTime.of(year, month, day, hour, minute).atZone(rome).toInstant().toEpochMilli()

    // Tuesday 15 December 2026, 21:00.
    private val now = at(2026, 12, 15, 21, 0)

    @Test
    fun `today and yesterday are said in words`() {
        assertEquals("Oggi 15:46", historyDate(at(2026, 12, 15, 15, 46), now, rome))
        assertEquals("Oggi 00:05", historyDate(at(2026, 12, 15, 0, 5), now, rome))
        assertEquals("Ieri 23:59", historyDate(at(2026, 12, 14, 23, 59), now, rome))
    }

    @Test
    fun `within the week the weekday is enough`() {
        assertEquals("Sabato 09:30", historyDate(at(2026, 12, 12, 9, 30), now, rome))
        assertEquals("Mercoledì 18:00", historyDate(at(2026, 12, 9, 18, 0), now, rome))
    }

    @Test
    fun `older dates show day and month, and the year only when it differs`() {
        assertEquals("8 dic 18:00", historyDate(at(2026, 12, 8, 18, 0), now, rome))
        assertEquals("3 gen 10:00", historyDate(at(2026, 1, 3, 10, 0), now, rome))
        assertEquals("25 dic 2025", historyDate(at(2025, 12, 25, 14, 2), now, rome))
    }

    @Test
    fun `durations are minutes and seconds`() {
        assertEquals("0:03", historyDuration(3))
        assertEquals("0:47", historyDuration(47))
        assertEquals("12:05", historyDuration(725))
    }

    @Test
    fun `without a model the welcome comes first`() {
        assertEquals(HomeNotice.NO_MODEL, homeNotice(false, false, HistoryAvailability.AVAILABLE))
        assertEquals(HomeNotice.NO_MODEL, homeNotice(false, true, HistoryAvailability.KEY_LOST))
    }

    @Test
    fun `a history that cannot be read is said, only when the history is on`() {
        assertEquals(HomeNotice.HISTORY_UNREADABLE, homeNotice(true, true, HistoryAvailability.KEY_LOST))
        assertEquals(HomeNotice.HISTORY_UNAVAILABLE, homeNotice(true, true, HistoryAvailability.UNAVAILABLE))
        assertEquals(HomeNotice.HISTORY_OFF, homeNotice(true, false, HistoryAvailability.KEY_LOST))
    }

    @Test
    fun `with a model and a readable history there is no notice`() {
        assertEquals(HomeNotice.NONE, homeNotice(true, true, HistoryAvailability.AVAILABLE))
    }

    @Test
    fun `the list hides what is being deleted and what does not match`() {
        val items = listOf(
            TranscriptionEntity(1, "Trascrizione Vocale", "Ci vediamo al cinema"),
            TranscriptionEntity(2, "Trascrizione Vocale", "Compra il latte"),
            TranscriptionEntity(3, "Trascrizione Vocale", "Il CINEMA è chiuso"),
        )

        assertEquals(listOf(1L, 2L, 3L), visibleHistory(items, "", emptySet()).map { it.id })
        assertEquals(listOf(1L, 3L), visibleHistory(items, "cinema", emptySet()).map { it.id })
        assertEquals(listOf(3L), visibleHistory(items, "cinema", setOf(1L)).map { it.id })
    }

    @Test
    fun `the opened transcription shows its length and words`() {
        assertEquals("0:47 · 12 parole", historyDetailSubtitle(47, "Ciao! Domani alle sei non riesco a passare, ho una riunione lunga"))
        assertEquals("1 parola", historyDetailSubtitle(0, " Ciao "))
        assertEquals("0:03 · 0 parole", historyDetailSubtitle(3, ""))
    }
}
