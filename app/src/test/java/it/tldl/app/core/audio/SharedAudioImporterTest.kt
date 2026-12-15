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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.File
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

    @Test
    fun `ownedAudio accepts only the copies in the cache`() {
        val cache = context.cacheDir
        val copy = File(cache, "input_audio_1.ogg")

        assertEquals(copy, SharedAudioImporter.ownedAudio(cache, copy.absolutePath))
        assertNull(SharedAudioImporter.ownedAudio(cache, null))
        assertNull(SharedAudioImporter.ownedAudio(cache, File(cache, "other.ogg").absolutePath))
        assertNull(SharedAudioImporter.ownedAudio(cache, File(context.filesDir, "input_audio_1.ogg").absolutePath))
        assertNull(SharedAudioImporter.ownedAudio(cache, "${cache.absolutePath}/../files/input_audio_1.ogg"))
    }

    @Test
    fun `deleteOrphans removes only the old copies`() {
        val cache = File(context.cacheDir, "orphans").apply { mkdirs() }
        val now = 10 * SharedAudioImporter.ORPHAN_MAX_AGE_MS
        val old = File(cache, "input_audio_old.ogg").apply { writeText("x"); setLastModified(now - SharedAudioImporter.ORPHAN_MAX_AGE_MS - 1) }
        val recent = File(cache, "input_audio_new.ogg").apply { writeText("x"); setLastModified(now - 1000) }
        val unrelated = File(cache, "model.tmp").apply { writeText("x"); setLastModified(0) }

        assertEquals(1, SharedAudioImporter.deleteOrphans(cache, now))

        assertFalse(old.exists())
        assertTrue(recent.exists())
        assertTrue(unrelated.exists())
    }
}
