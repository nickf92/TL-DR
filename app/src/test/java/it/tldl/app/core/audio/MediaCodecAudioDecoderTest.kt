package it.tldl.app.core.audio

import android.media.MediaCodec
import android.media.MediaCrypto
import android.media.MediaExtractor
import android.media.MediaFormat
import android.view.Surface
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class MediaCodecAudioDecoderTest {

    private val decoder = MediaCodecAudioDecoder()

    @Test
    fun `canDecode should return true for valid extensions`() {
        val file = File.createTempFile("test", ".opus")
        file.writeText("audio data")
        assertTrue(decoder.canDecode(file))
        file.delete()
    }

    @Test
    fun `canDecode should return false for invalid extensions`() {
        val file = File.createTempFile("test", ".txt")
        file.writeText("text data")
        assertFalse(decoder.canDecode(file))
        file.delete()
    }
}

class MediaCodecAudioDecoderReleaseTest {

    private val file = File("missing.opus")

    @Test
    fun `extractor is released when setDataSource fails`() {
        val extractor = mockk<MediaExtractor>(relaxed = true)
        every { extractor.setDataSource(any<String>()) } throws IOException("unreadable")
        val decoder = MediaCodecAudioDecoder(newExtractor = { extractor })

        assertThrows(IOException::class.java) { runBlocking { decoder.decodeToPcm(file) } }
        verify(exactly = 1) { extractor.release() }
    }

    @Test
    fun `extractor is released when there is no audio track`() {
        val extractor = mockk<MediaExtractor>(relaxed = true)
        every { extractor.trackCount } returns 0
        val decoder = MediaCodecAudioDecoder(newExtractor = { extractor })

        assertThrows(IllegalArgumentException::class.java) { runBlocking { decoder.decodeToPcm(file) } }
        verify(exactly = 1) { extractor.release() }
    }

    @Test
    fun `extractor is released when the decoder cannot be created`() {
        val format = mockk<MediaFormat>(relaxed = true)
        every { format.getString(MediaFormat.KEY_MIME) } returns "audio/opus"
        every { format.containsKey(any()) } returns false
        val extractor = mockk<MediaExtractor>(relaxed = true)
        every { extractor.trackCount } returns 1
        every { extractor.getTrackFormat(0) } returns format
        val decoder = MediaCodecAudioDecoder(
            newExtractor = { extractor },
            newDecoder = { throw IOException("no decoder for $it") },
        )

        assertThrows(IOException::class.java) { runBlocking { decoder.decodeToPcm(file) } }
        verify(exactly = 1) { extractor.release() }
    }

    @Test
    fun `decoder and extractor are released when configure fails`() {
        val format = mockk<MediaFormat>(relaxed = true)
        every { format.getString(MediaFormat.KEY_MIME) } returns "audio/opus"
        every { format.containsKey(any()) } returns false
        val extractor = mockk<MediaExtractor>(relaxed = true)
        every { extractor.trackCount } returns 1
        every { extractor.getTrackFormat(0) } returns format
        val codec = mockk<MediaCodec>(relaxed = true)
        every { codec.configure(any<MediaFormat>(), isNull<Surface>(), isNull<MediaCrypto>(), any<Int>()) } throws IllegalStateException("bad format")
        val decoder = MediaCodecAudioDecoder(newExtractor = { extractor }, newDecoder = { codec })

        assertThrows(IllegalStateException::class.java) { runBlocking { decoder.decodeToPcm(file) } }
        verify(exactly = 0) { codec.stop() }
        verify(exactly = 1) { codec.release() }
        verify(exactly = 1) { extractor.release() }
    }
}
