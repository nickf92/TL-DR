package it.tldl.app.ui

import it.tldl.app.core.service.TranscriptionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareBatchTest {

    @Test
    fun `label counts from one`() {
        assertEquals("Vocale 1 di 5", batchLabel(0, 5))
        assertEquals("Vocale 5 di 5", batchLabel(4, 5))
    }

    @Test
    fun `no label for a single note or an index out of range`() {
        assertNull(batchLabel(0, 1))
        assertNull(batchLabel(0, 0))
        assertNull(batchLabel(5, 5))
        assertNull(batchLabel(-1, 3))
    }

    @Test
    fun `summary counts done, running and queued notes`() {
        val states = listOf(
            TranscriptionState.Success("a"),
            TranscriptionState.Error("x"),
            TranscriptionState.Transcribing(40, ""),
            TranscriptionState.Queued,
            TranscriptionState.Queued,
        )
        assertEquals("2 completati · 1 in corso · 2 in coda", batchSummary(states))
    }

    @Test
    fun `summary leaves out empty groups`() {
        assertEquals(
            "2 completati",
            batchSummary(listOf(TranscriptionState.Success("a"), TranscriptionState.Cancelled))
        )
        assertEquals(
            "1 in corso · 1 in coda",
            batchSummary(listOf(TranscriptionState.Decoding, TranscriptionState.Idle))
        )
    }

    @Test
    fun `no summary for a single note`() {
        assertNull(batchSummary(listOf(TranscriptionState.Queued)))
        assertNull(batchSummary(emptyList()))
    }

    @Test
    fun `cancel all skips the finished notes`() {
        val states = mapOf(
            1L to TranscriptionState.Success("a"),
            2L to TranscriptionState.Transcribing(10, ""),
            3L to TranscriptionState.Queued,
            4L to TranscriptionState.Cancelled,
        )
        assertEquals(listOf(2L, 3L), unfinished(listOf(1L, 2L, 3L, 4L)) { states.getValue(it) })
    }
}
