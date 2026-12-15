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

    @Test
    fun `the slider moves the playback to the same fraction of the audio`() {
        assertEquals(0L, seekPositionMs(0f, 60_000))
        assertEquals(15_000L, seekPositionMs(0.25f, 60_000))
        assertEquals(60_000L, seekPositionMs(1f, 60_000))
    }

    @Test
    fun `the slider never seeks outside the audio`() {
        assertEquals(0L, seekPositionMs(-0.5f, 60_000))
        assertEquals(60_000L, seekPositionMs(1.5f, 60_000))
        assertEquals(0L, seekPositionMs(0.5f, 0))
    }

    @Test
    fun `lengths are read aloud in words`() {
        assertEquals("0 secondi", spokenDuration(0))
        assertEquals("1 secondo", spokenDuration(1_000))
        assertEquals("47 secondi", spokenDuration(47_900))
        assertEquals("1 minuto", spokenDuration(60_000))
        assertEquals("1 minuto e 5 secondi", spokenDuration(65_000))
        assertEquals("2 minuti e 1 secondo", spokenDuration(121_000))
    }

    @Test
    fun `slider state says where the audio is`() {
        assertEquals("12 secondi di 47 secondi", playbackStateDescription(12_000, 47_000))
    }
}
