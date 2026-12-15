package it.tldl.app.core.audio

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FFmpegAudioDecoder : AudioDecoder {

    override fun canDecode(file: File): Boolean {
        return file.exists() && file.length() > 0L
    }

    override suspend fun decodeToPcm(file: File): ShortArray = collectPcm { sink -> decode(file, {}, sink) }

    /**
     * FFmpeg writes the 16 kHz mono PCM to a temporary file, which is then read back in
     * blocks: the memory used does not depend on the length of the audio.
     */
    override suspend fun decode(
        file: File,
        onTotalSamples: (Long) -> Unit,
        sink: suspend (ShortArray) -> Unit,
    ) {
        require(canDecode(file)) { "Impossibile decodificare il file audio: ${file.name}" }

        val tempDir = file.parentFile ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        val outputRaw = try {
            File.createTempFile("ffmpeg_pcm_", ".raw", tempDir)
        } catch (e: Exception) {
            File.createTempFile("ffmpeg_pcm_", ".raw")
        }

        try {
            convert(file, outputRaw)
            val totalShorts = outputRaw.length() / 2
            onTotalSamples(totalShorts)
            java.io.FileInputStream(outputRaw).buffered().use { input ->
                var read = 0L
                while (read < totalShorts) {
                    currentCoroutineContext().ensureActive()
                    val count = minOf(PCM_BLOCK_SAMPLES.toLong(), totalShorts - read).toInt()
                    sink(readPcm16Le(input, count))
                    read += count
                }
            }
        } finally {
            if (outputRaw.exists()) outputRaw.delete()
        }
    }

    /** Converts [file] to raw 16-bit 16 kHz mono PCM in [outputRaw]. */
    private suspend fun convert(file: File, outputRaw: File) {
        // Arguments, not a command line: no injection through the file name.
        val commandArgs = arrayOf(
            "-y",
            "-i", file.absolutePath,
            "-f", "s16le",
            "-acodec", "pcm_s16le",
            "-ar", "16000",
            "-ac", "1",
            outputRaw.absolutePath
        )

        suspendCancellableCoroutine { continuation ->
            val session = FFmpegKit.executeWithArgumentsAsync(commandArgs) { session ->
                if (ReturnCode.isSuccess(session.returnCode)) {
                    continuation.resume(Unit)
                } else {
                    continuation.resumeWithException(IllegalStateException("Decodifica FFmpeg fallita con return code: ${session.returnCode}"))
                }
            }
            continuation.invokeOnCancellation { FFmpegKit.cancel(session.sessionId) }
        }
    }
}

/** Samples read from FFmpeg's output at a time. */
private const val PCM_BLOCK_SAMPLES = 16 * 1024

/**
 * Reads [numShorts] little-endian 16-bit samples. readFully always fills whole samples, so a
 * read() that returns an odd number of bytes cannot shift the following samples.
 */
internal fun readPcm16Le(input: java.io.InputStream, numShorts: Int): ShortArray {
    val shorts = ShortArray(numShorts)
    val data = java.io.DataInputStream(input)
    val byteBuffer = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
    var shortsRead = 0
    while (shortsRead < numShorts) {
        val count = minOf(byteBuffer.capacity() / 2, numShorts - shortsRead)
        data.readFully(byteBuffer.array(), 0, count * 2)
        byteBuffer.rewind()
        byteBuffer.limit(count * 2)
        byteBuffer.asShortBuffer().get(shorts, shortsRead, count)
        shortsRead += count
    }
    return shorts
}
