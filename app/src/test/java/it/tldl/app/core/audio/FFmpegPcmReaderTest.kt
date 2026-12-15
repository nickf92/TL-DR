package it.tldl.app.core.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FFmpegPcmReaderTest {

    /** Returns at most [maxBytes] bytes per read, like a stream that splits samples. */
    private class ChoppyInputStream(bytes: ByteArray, private val maxBytes: Int) : InputStream() {
        private val delegate = ByteArrayInputStream(bytes)
        override fun read(): Int = delegate.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = delegate.read(b, off, minOf(len, maxBytes))
    }

    private fun toBytes(samples: ShortArray): ByteArray {
        val buffer = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        buffer.asShortBuffer().put(samples)
        return buffer.array()
    }

    @Test
    fun `odd sized reads keep samples aligned`() {
        val samples = ShortArray(10_000) { (it * 7 - 30_000).toShort() }

        val read = readPcm16Le(ChoppyInputStream(toBytes(samples), maxBytes = 3), samples.size)

        assertArrayEquals(samples, read)
    }

    @Test
    fun `reads samples spanning several internal buffers`() {
        val samples = ShortArray(20_000) { (it % 65_536 - 32_768).toShort() }

        val read = readPcm16Le(ByteArrayInputStream(toBytes(samples)), samples.size)

        assertArrayEquals(samples, read)
    }
}
