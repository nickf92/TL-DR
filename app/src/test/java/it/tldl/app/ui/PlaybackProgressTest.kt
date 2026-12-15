package it.tldl.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackProgressTest {

    @Test
    fun `fraction follows the position`() {
        assertEquals(0f, playbackFraction(0, 10_000), 0.0001f)
        assertEquals(0.25f, playbackFraction(2_500, 10_000), 0.0001f)
        assertEquals(1f, playbackFraction(10_000, 10_000), 0.0001f)
    }

    @Test
    fun `fraction stays in range with an unknown or exceeded duration`() {
        assertEquals(0f, playbackFraction(1_000, 0), 0.0001f)
        assertEquals(0f, playbackFraction(1_000, -1), 0.0001f)
        assertEquals(1f, playbackFraction(12_000, 10_000), 0.0001f)
    }

    @Test
    fun `time is shown as minutes and seconds`() {
        assertEquals("0:00", formatPlaybackTime(0))
        assertEquals("0:09", formatPlaybackTime(9_999))
        assertEquals("1:05", formatPlaybackTime(65_000))
        assertEquals("12:00", formatPlaybackTime(720_000))
        assertEquals("0:00", formatPlaybackTime(-5))
    }
}
