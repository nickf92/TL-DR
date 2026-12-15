package it.tldl.app.core.stt

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class StreamingChunkerTest {

    /** The grouping done before on the whole list of segments: the reference for the stream. */
    private fun groupWhole(segments: List<FloatArray>, max: Int, gap: Int): List<FloatArray> {
        val chunks = mutableListOf<FloatArray>()
        var current = FloatArray(0)
        for (segment in segments.flatMap { SpeechChunker.split(it, max) }) {
            current = when {
                current.isEmpty() -> segment
                current.size + gap + segment.size <= max -> current + FloatArray(gap) + segment
                else -> {
                    chunks += current
                    segment
                }
            }
        }
        if (current.isNotEmpty()) chunks += current
        return chunks
    }

    private fun assertSameChunks(expected: List<FloatArray>, actual: List<FloatArray>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (e, a) -> assertArrayEquals(e, a, 0f) }
    }

    @Test
    fun `streamed chunks match grouping all segments at once`() {
        val random = Random(7)
        for (gap in listOf(0, 3, 20)) {
            val segments = List(200) { i -> FloatArray(random.nextInt(0, 150)) { (i + 1).toFloat() } }
            val chunker = StreamingChunker(maxSamples = 100, gapSamples = gap)
            val streamed = segments.flatMap { chunker.add(it) } + listOfNotNull(chunker.flush())

            assertSameChunks(groupWhole(segments, 100, gap), streamed)
        }
    }

    @Test
    fun `nothing is left after a flush`() {
        val chunker = StreamingChunker(maxSamples = 10, gapSamples = 2)
        chunker.add(FloatArray(4) { 1f })

        assertEquals(4, chunker.flush()?.size)
        assertNull(chunker.flush())
    }

    @Test
    fun `windows are whole until the rest`() {
        val windower = Windower(4)

        val first = windower.push(floatArrayOf(1f, 2f, 3f))
        val second = windower.push(floatArrayOf(4f, 5f, 6f, 7f, 8f, 9f))

        assertEquals(0, first.size)
        assertSameChunks(listOf(floatArrayOf(1f, 2f, 3f, 4f), floatArrayOf(5f, 6f, 7f, 8f)), second)
        assertArrayEquals(floatArrayOf(9f), windower.rest(), 0f)
        assertNull(windower.rest())
    }
}
