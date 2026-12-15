package it.tldl.app.core.stt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechChunkerTest {

    private fun segment(size: Int, value: Float = 1f) = FloatArray(size) { value }

    @Test
    fun `split cuts audio into pieces no longer than the limit`() {
        val pieces = SpeechChunker.split(segment(25), maxSamples = 10)

        assertEquals(listOf(10, 10, 5), pieces.map { it.size })
    }

    @Test
    fun `split of empty audio gives no chunks`() {
        assertTrue(SpeechChunker.split(FloatArray(0), maxSamples = 10).isEmpty())
    }

    @Test
    fun `no speech gives no chunks`() {
        assertTrue(SpeechChunker.group(emptyList()).isEmpty())
    }

    @Test
    fun `short segments are joined with a silence gap`() {
        val chunks = SpeechChunker.group(listOf(segment(100, 1f), segment(50, 2f)))

        assertEquals(1, chunks.size)
        val chunk = chunks.single()
        assertEquals(100 + SpeechChunker.GAP_SAMPLES + 50, chunk.size)
        assertEquals(1f, chunk[99])
        assertEquals(0f, chunk[100])
        assertEquals(0f, chunk[100 + SpeechChunker.GAP_SAMPLES - 1])
        assertEquals(2f, chunk[100 + SpeechChunker.GAP_SAMPLES])
    }

    @Test
    fun `a segment that does not fit starts a new chunk`() {
        val max = SpeechChunker.GAP_SAMPLES * 3
        val chunks = SpeechChunker.group(
            listOf(segment(SpeechChunker.GAP_SAMPLES * 2), segment(SpeechChunker.GAP_SAMPLES)),
            maxSamples = max
        )

        assertEquals(listOf(SpeechChunker.GAP_SAMPLES * 2, SpeechChunker.GAP_SAMPLES), chunks.map { it.size })
    }

    @Test
    fun `no chunk is longer than the Whisper window`() {
        val segments = listOf(segment(40 * SpeechChunker.SAMPLE_RATE), segment(5 * SpeechChunker.SAMPLE_RATE))

        val chunks = SpeechChunker.group(segments)

        assertTrue(chunks.all { it.size <= SpeechChunker.MAX_CHUNK_SAMPLES })
        assertTrue(SpeechChunker.MAX_CHUNK_SAMPLES < 30 * SpeechChunker.SAMPLE_RATE)
        val speech = chunks.sumOf { chunk -> chunk.count { it != 0f } }
        assertEquals(45 * SpeechChunker.SAMPLE_RATE, speech)
    }

    @Test
    fun `thread count stays between 1 and 4`() {
        assertEquals(1, recommendedThreadCount(1))
        assertEquals(2, recommendedThreadCount(2))
        assertEquals(4, recommendedThreadCount(8))
    }
}
