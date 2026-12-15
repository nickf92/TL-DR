package it.tldl.app.core.audio

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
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

    override suspend fun decodeToPcm(file: File): ShortArray {
        require(canDecode(file)) { "Impossibile decodificare il file audio: ${file.name}" }
        
        val tempDir = file.parentFile ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        val outputRaw = try {
            File.createTempFile("ffmpeg_pcm_", ".raw", tempDir)
        } catch (e: Exception) {
            File.createTempFile("ffmpeg_pcm_", ".raw")
        }

        // Comando FFmpeg per convertire in PCM 16-bit 16kHz Mono RAW - Use executeWithArgumentsAsync to prevent command injection
        val commandArgs = arrayOf(
            "-y",
            "-i", file.absolutePath,
            "-f", "s16le",
            "-acodec", "pcm_s16le",
            "-ar", "16000",
            "-ac", "1",
            outputRaw.absolutePath
        )
        
        return suspendCancellableCoroutine { continuation ->
            val session = FFmpegKit.executeWithArgumentsAsync(commandArgs) { session ->
                try {
                    if (ReturnCode.isSuccess(session.returnCode)) {
                        val numShorts = (outputRaw.length() / 2).toInt()
                        val shorts = java.io.FileInputStream(outputRaw).use { readPcm16Le(it, numShorts) }
                        if (outputRaw.exists()) outputRaw.delete()
                        continuation.resume(shorts)
                    } else {
                        if (outputRaw.exists()) outputRaw.delete()
                        continuation.resumeWithException(IllegalStateException("Decodifica FFmpeg fallita con return code: ${session.returnCode}"))
                    }
                } catch (t: Throwable) {
                    if (outputRaw.exists()) outputRaw.delete()
                    continuation.resumeWithException(t)
                }
            }
            
            continuation.invokeOnCancellation {
                FFmpegKit.cancel(session.sessionId)
                if (outputRaw.exists()) outputRaw.delete()
            }
        }
    }
}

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
