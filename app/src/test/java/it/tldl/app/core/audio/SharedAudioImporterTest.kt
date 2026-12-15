package it.tldl.app.core.audio

import android.net.Uri
import android.content.ContentResolver
import android.content.Context
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class SharedAudioImporterTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `import copies the shared audio into the cache file`() = runTest {
        val uri = Uri.parse("content://whatsapp/shared.ogg")
        val resolver = mockk<ContentResolver> {
            every { openInputStream(uri) } returns ByteArrayInputStream(byteArrayOf(1, 2, 3, 4))
        }
        val target = SharedAudioImporter.cacheFileFor(context.cacheDir, null, now = 42L)

        val result = SharedAudioImporter.import(
            resolver, uri, target, StandardTestDispatcher(testScheduler)
        )

        assertEquals(target, result)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), result.readBytes())
    }

    @Test
    fun `import of an unreadable audio throws and leaves no file behind`() = runTest {
        val uri = Uri.parse("content://whatsapp/missing.ogg")
        val resolver = mockk<ContentResolver> {
            every { openInputStream(uri) } throws FileNotFoundException("missing")
        }
        val target = SharedAudioImporter.cacheFileFor(context.cacheDir, null, now = 43L)

        try {
            SharedAudioImporter.import(
                resolver, uri, target, StandardTestDispatcher(testScheduler)
            )
            fail("An unreadable audio must throw")
        } catch (e: IOException) {
            // expected
        }
        assertFalse(target.exists())
    }

    @Test
    fun `a provider that returns no stream is an unreadable audio`() = runTest {
        val uri = Uri.parse("content://whatsapp/empty.ogg")
        val resolver = mockk<ContentResolver> { every { openInputStream(uri) } returns null }
        val target = SharedAudioImporter.cacheFileFor(context.cacheDir, null, now = 44L)

        try {
            SharedAudioImporter.import(resolver, uri, target, StandardTestDispatcher(testScheduler))
            fail("A missing stream must throw")
        } catch (e: IOException) {
            // expected
        }
        assertFalse(target.exists())
    }

    @Test
    fun `cache file keeps the prefix the pipeline uses for the history name`() {
        val file = SharedAudioImporter.cacheFileFor(context.cacheDir, null, now = 7L)
        assertTrue(file.name.startsWith("input_audio_"))
        assertEquals("input_audio_7.audio", file.name)
    }
}
