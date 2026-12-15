package it.tldl.app.core.stt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamProgressTest {

    @Test
    fun `progress follows the audio read, from 20 to 95`() {
        assertEquals(20, streamProgress(0, 1000))
        assertEquals(57, streamProgress(500, 1000))
        assertEquals(95, streamProgress(1000, 1000))
        assertEquals(95, streamProgress(1200, 1000))
    }

    @Test
    fun `with an unknown length progress grows but never reaches the end`() {
        val values = listOf(0L, 16_000L, 960_000L, 16_000L * 3600).map { streamProgress(it, 0) }

        assertEquals(values.sorted(), values)
        assertEquals(20, values.first())
        assertTrue(values.last() < 95)
    }
}
