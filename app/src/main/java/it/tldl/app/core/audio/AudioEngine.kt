package it.tldl.app.core.audio

import kotlinx.coroutines.CancellationException
import java.io.File

/**
 * Decodes shared audio to 16 kHz mono PCM with the system's MediaCodec, which reads every
 * format voice notes come in (Opus/OGG, AAC/M4A, MP3, AMR, WAV, FLAC). FFmpegKit was removed
 * (#141): its official builds are retired and the fork was a supply-chain and 16 KB risk.
 * [fallbackDecoder] remains as a seam for another decoder.
 */
open class AudioEngine(
    private val primaryDecoder: AudioDecoder = MediaCodecAudioDecoder(),
    private val fallbackDecoder: AudioDecoder? = null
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
        if (fallbackDecoder == null) {
            // MediaExtractor recognises the container by its content, whatever the file name.
            try {
                primaryDecoder.decode(file, onTotalSamples, tracked)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw Exception("Formato audio non supportato: ${e.message}", e)
            }
            return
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
