package it.tldl.app.core.audio

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AudioProcessorTest {

    private class MockPrimaryDecoder(val succeed: Boolean) : AudioDecoder {
        override fun canDecode(file: File): Boolean = succeed
        override suspend fun decodeToPcm(file: File): ShortArray {
            if (!succeed) throw IllegalArgumentException("Primary decoder failed")
            return shortArrayOf(100, 200, 300, 400)
        }
    }

    private class MockFallbackDecoder : AudioDecoder {
        override fun canDecode(file: File): Boolean = true
        override suspend fun decodeToPcm(file: File): ShortArray {
            return shortArrayOf(500, 600, 700, 800)
        }
    }

    @Test
    fun testAudioProcessorUsesPrimaryDecoderWhenSupported() = runTest {
        val primary = MockPrimaryDecoder(succeed = true)
        val fallback = MockFallbackDecoder()
        val processor = AudioProcessor(primary, fallback)

        val tempFile = File.createTempFile("test_voice", ".opus")
        val result = processor.processAudioFile(tempFile)

        assertEquals(4, result.size)
        assertEquals(100.toShort(), result[0])

        val directEngine = AudioEngine(primary, fallback)
        val directResult = directEngine.decodeToPcm(tempFile)
        assertEquals(4, directResult.size)
        assertEquals(100.toShort(), directResult[0])
        tempFile.delete()
    }

    @Test
    fun testAudioProcessorUsesFallbackDecoderWhenPrimaryFails() = runTest {
        val primary = MockPrimaryDecoder(succeed = false)
        val fallback = MockFallbackDecoder()
        val processor = AudioProcessor(primary, fallback)

        val tempFile = File.createTempFile("test_voice_custom", ".raw")
        val result = processor.processAudioFile(tempFile)

        assertEquals(4, result.size)
        assertEquals(500.toShort(), result[0])
        tempFile.delete()
    }

    @Test
    fun testAudioProcessorThrowsExceptionWhenBothDecodersFail() = runTest {
        val primary = MockPrimaryDecoder(succeed = false)
        val failingFallback = object : AudioDecoder {
            override fun canDecode(file: File): Boolean = true
            override suspend fun decodeToPcm(file: File): ShortArray {
                throw IllegalStateException("FFmpeg failed")
            }
        }
        val processor = AudioProcessor(primary, failingFallback)

        val tempFile = File.createTempFile("test_voice_fail", ".unknown")
        try {
            processor.processAudioFile(tempFile)
            assertTrue("Dovrebbe aver lanciato un'eccezione", false)
        } catch (e: Exception) {
            assertTrue(e.message?.contains("Entrambi i decoder hanno fallito") == true)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun cancellationOfThePrimaryDecoderDoesNotStartTheFallback() = runTest {
        var fallbackCalled = false
        val primary = object : AudioDecoder {
            override fun canDecode(file: File) = true
            override suspend fun decodeToPcm(file: File): ShortArray =
                throw kotlinx.coroutines.CancellationException("annullata")
        }
        val fallback = object : AudioDecoder {
            override fun canDecode(file: File) = true
            override suspend fun decodeToPcm(file: File): ShortArray {
                fallbackCalled = true
                return shortArrayOf()
            }
        }
        val tempFile = File.createTempFile("test_voice_cancel", ".opus")

        val error = runCatching { AudioEngine(primary, fallback).decodeToPcm(tempFile) }.exceptionOrNull()

        assertTrue(error is kotlinx.coroutines.CancellationException)
        assertTrue(!fallbackCalled)
        tempFile.delete()
    }

    @Test
    fun noFallbackOnceThePrimaryHasSentAudio() = runTest {
        var fallbackCalled = false
        val primary = object : AudioDecoder {
            override fun canDecode(file: File) = true
            override suspend fun decodeToPcm(file: File): ShortArray = error("unused")
            override suspend fun decode(file: File, onTotalSamples: (Long) -> Unit, sink: suspend (ShortArray) -> Unit) {
                sink(shortArrayOf(1, 2))
                throw IllegalStateException("broken in the middle")
            }
        }
        val fallback = object : AudioDecoder {
            override fun canDecode(file: File) = true
            override suspend fun decodeToPcm(file: File): ShortArray {
                fallbackCalled = true
                return shortArrayOf(9)
            }
        }
        val tempFile = File.createTempFile("test_voice_mid", ".opus")
        val blocks = mutableListOf<ShortArray>()

        val error = runCatching { AudioEngine(primary, fallback).decode(tempFile, {}) { blocks += it } }.exceptionOrNull()

        assertEquals("broken in the middle", error?.message)
        assertEquals(1, blocks.size)
        assertTrue(!fallbackCalled)
        tempFile.delete()
    }

    @Test
    fun withoutFallbackThePrimaryTriesAnyFileAndNamesTheFormatError() = runTest {
        var tried = false
        val primary = object : AudioDecoder {
            override fun canDecode(file: File) = false // unknown extension
            override suspend fun decodeToPcm(file: File): ShortArray {
                tried = true
                throw IllegalStateException("contenitore sconosciuto")
            }
        }
        val tempFile = File.createTempFile("test_voice_unknown", ".audio")

        val error = runCatching { AudioEngine(primary).decodeToPcm(tempFile) }.exceptionOrNull()

        assertTrue(tried)
        assertEquals("Formato audio non supportato: contenitore sconosciuto", error?.message)
        tempFile.delete()
    }
}
