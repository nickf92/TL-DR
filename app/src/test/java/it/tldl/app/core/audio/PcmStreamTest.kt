package it.tldl.app.core.audio

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class PcmStreamTest {

    /** The resampling done before on the whole audio at once: the reference for the stream. */
    private fun resampleWhole(input: ShortArray, src: Int, dst: Int): ShortArray {
        if (src == dst || input.isEmpty()) return input
        val ratio = src.toDouble() / dst.toDouble()
        val output = ShortArray((input.size / ratio).toInt())
        for (i in output.indices) {
            val srcPos = i * ratio
            val index = srcPos.toInt()
            val frac = srcPos - index
            if (index + 1 < input.size) {
                val s1 = input[index].toDouble()
                val s2 = input[index + 1].toDouble()
                output[i] = (s1 + frac * (s2 - s1)).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            } else if (index < input.size) {
                output[i] = input[index]
            }
        }
        return output
    }

    private fun streamed(input: ShortArray, src: Int, blockSizes: Sequence<Int>): ShortArray {
        val resampler = StreamingResampler(src)
        val out = mutableListOf<Short>()
        var pos = 0
        val sizes = blockSizes.iterator()
        while (pos < input.size) {
            val n = minOf(sizes.next(), input.size - pos)
            out += resampler.process(input.copyOfRange(pos, pos + n)).toList()
            pos += n
        }
        out += resampler.finish().toList()
        return out.toShortArray()
    }

    @Test
    fun `streamed resampling matches resampling the whole audio`() {
        val random = Random(42)
        for (src in listOf(48000, 44100, 22050, 8000, 24000, 16000)) {
            val input = ShortArray(20_011) { random.nextInt(-32768, 32768).toShort() }
            val expected = resampleWhole(input, src, 16000)
            for (block in listOf(1, 7, 960, 4096, 30_000)) {
                assertArrayEquals("$src Hz, blocks of $block", expected, streamed(input, src, generateSequence { block }))
            }
            val randomBlocks = generateSequence { random.nextInt(1, 3000) }
            assertArrayEquals("$src Hz, random blocks", expected, streamed(input, src, randomBlocks))
        }
    }

    @Test
    fun `downmix averages whole frames`() {
        assertArrayEquals(shortArrayOf(15, -5), downmix(shortArrayOf(10, 20, -10, 0), 2))
        assertArrayEquals(shortArrayOf(1, 2, 3), downmix(shortArrayOf(1, 2, 3), 1))
    }

    @Test
    fun `collectPcm joins the blocks in order`() = runTest {
        val pcm = collectPcm { sink ->
            sink(shortArrayOf(1, 2))
            sink(shortArrayOf())
            sink(shortArrayOf(3))
        }
        assertArrayEquals(shortArrayOf(1, 2, 3), pcm)
    }

    @Test
    fun `duration becomes 16 kHz samples`() {
        assertEquals(16_000L, samplesForDurationUs(1_000_000))
        assertEquals(16_000L * 3600 * 2, samplesForDurationUs(2L * 3600 * 1_000_000))
    }
}
