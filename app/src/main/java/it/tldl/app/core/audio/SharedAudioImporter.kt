package it.tldl.app.core.audio

import android.content.ContentResolver
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Copies a shared audio into the app cache off the main thread: a long voice message or a slow
 * content provider would otherwise keep the share sheet from appearing.
 */
object SharedAudioImporter {

    const val CACHE_PREFIX = "input_audio_"

    /** The cache file that [import] will write for an audio of [mimeType]. */
    fun cacheFileFor(cacheDir: File, mimeType: String?, now: Long = System.currentTimeMillis()): File {
        val extension = mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: "audio"
        return File(cacheDir, "$CACHE_PREFIX$now.$extension")
    }

    /**
     * Copies [uri] into [target]. Throws [IOException] when the audio cannot be read;
     * a partial copy is deleted.
     */
    suspend fun import(
        resolver: ContentResolver,
        uri: Uri,
        target: File,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): File = withContext(dispatcher) {
        try {
            val input = resolver.openInputStream(uri) ?: throw IOException("Audio non leggibile: $uri")
            input.use { source -> target.outputStream().use { source.copyTo(it) } }
            target
        } catch (e: Exception) {
            target.delete()
            throw if (e is IOException) e else IOException(e.message, e)
        }
    }

    /** How long a copied audio may stay in the cache once nobody plays it back. */
    const val ORPHAN_MAX_AGE_MS = 60 * 60 * 1000L

    /**
     * The copied audio at [path], only if this importer wrote it: the share activity is exported,
     * so a path from an intent must never reach a file outside the copies in the cache.
     */
    fun ownedAudio(cacheDir: File, path: String?): File? {
        if (path.isNullOrEmpty()) return null
        val file = File(path)
        val inCache = file.canonicalFile.parentFile == cacheDir.canonicalFile
        return if (inCache && file.name.startsWith(CACHE_PREFIX)) file else null
    }

    /**
     * Deletes the copies older than [maxAgeMs]: left by a sheet closed during the transcription
     * or by a killed process.
     */
    fun deleteOrphans(cacheDir: File, now: Long = System.currentTimeMillis(), maxAgeMs: Long = ORPHAN_MAX_AGE_MS): Int {
        val stale = cacheDir.listFiles { f -> f.isFile && f.name.startsWith(CACHE_PREFIX) && now - f.lastModified() > maxAgeMs }
            ?: return 0
        return stale.count { it.delete() }
    }
}
