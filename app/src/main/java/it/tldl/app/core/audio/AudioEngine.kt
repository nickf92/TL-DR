package it.tldl.app.core.audio

import kotlinx.coroutines.CancellationException
import java.io.File

/**
 * Deep AudioEngine module that consolidates audio decoding, hardware MediaCodec
 * extraction, FFmpeg fallback, mono downmixing, 16kHz resampling, and temp file cleanup.
 */
open class AudioEngine(
    private val primaryDecoder: AudioDecoder = MediaCodecAudioDecoder(),
    private val fallbackDecoder: AudioDecoder = FFmpegAudioDecoder()
) {

    /**
     * Streams [file] as blocks of 16 kHz mono PCM. The fallback decoder takes over only when
     * the primary one fails before any block: afterwards it would repeat the audio already sent.
     */
    open suspend fun decode(
        file: File,
        onTotalSamples: (Long) -> Unit = {},
        sink: suspend (ShortArray) -> Unit,
    ) {
        require(file.exists()) { "File audio non trovato: ${file.absolutePath}" }

        var sent = false
        val tracked: suspend (ShortArray) -> Unit = { block ->
            sent = true
            sink(block)
        }
        try {
            if (primaryDecoder.canDecode(file)) {
                primaryDecoder.decode(file, onTotalSamples, tracked)
            } else {
                fallbackDecoder.decode(file, onTotalSamples, tracked)
            }
        } catch (e: CancellationException) {
            throw e // cancelled, not failed: no fallback
        } catch (e: Exception) {
            if (sent) throw e
            try {
                fallbackDecoder.decode(file, onTotalSamples, tracked)
            } catch (fallbackEx: CancellationException) {
                throw fallbackEx
            } catch (fallbackEx: Exception) {
                throw Exception("Entrambi i decoder hanno fallito. Primario: ${e.message}, Fallback: ${fallbackEx.message}", fallbackEx)
            }
        }
    }

    /** The whole audio at once: only for short files and tests. */
    open suspend fun decodeToPcm(file: File): ShortArray = collectPcm { sink -> decode(file, {}, sink) }

    open suspend fun processAudioFile(file: File): ShortArray = decodeToPcm(file)
}
