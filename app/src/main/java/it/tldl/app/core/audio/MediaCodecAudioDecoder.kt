package it.tldl.app.core.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteOrder

/**
 * [newExtractor] and [newDecoder] are seams for tests: on any failure, everything that was
 * created is released.
 */
class MediaCodecAudioDecoder(
    private val newExtractor: () -> MediaExtractor = { MediaExtractor() },
    private val newDecoder: (mime: String) -> MediaCodec = { MediaCodec.createDecoderByType(it) },
) : AudioDecoder {

    override fun canDecode(file: File): Boolean {
        if (!file.exists() || file.length() == 0L) return false
        val ext = file.extension.lowercase()
        return ext in listOf("opus", "ogg", "m4a", "mp3", "wav", "aac", "flac")
    }

    override suspend fun decodeToPcm(file: File): ShortArray = collectPcm { sink -> decode(file, {}, sink) }

    /**
     * Each output buffer of the codec becomes one block: downmixed and resampled on the way,
     * so memory does not grow with the length of the file.
     */
    override suspend fun decode(
        file: File,
        onTotalSamples: (Long) -> Unit,
        sink: suspend (ShortArray) -> Unit,
    ) {
        var sampleRate = PCM_SAMPLE_RATE
        var channelCount = 1
        // Created at the first output, once the codec has said its real rate.
        var resampler: StreamingResampler? = null

        val extractor = newExtractor()
        var codec: MediaCodec? = null
        var codecStarted = false
        try {
            extractor.setDataSource(file.absolutePath)

            var trackIndex = -1
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    break
                }
            }
            require(trackIndex >= 0) { "Nessuna traccia audio trovata in ${file.name}" }

            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!

            if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            }
            if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                channelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            }
            if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                onTotalSamples(samplesForDurationUs(inputFormat.getLong(MediaFormat.KEY_DURATION)))
            }

            val decoder = newDecoder(mime).also { codec = it }
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()
            codecStarted = true

            val bufferInfo = MediaCodec.BufferInfo()
            var isExtractorDone = false
            var isCodecDone = false

            while (!isCodecDone) {
                // A cancelled transcription stops decoding here; finally releases codec and extractor.
                currentCoroutineContext().ensureActive()
                if (!isExtractorDone) {
                    val inputBufferIndex = decoder.dequeueInputBuffer(10000)
                    if (inputBufferIndex >= 0) {
                        val inputBuffer = decoder.getInputBuffer(inputBufferIndex)!!
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(inputBufferIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            isExtractorDone = true
                        } else {
                            decoder.queueInputBuffer(inputBufferIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outputBufferIndex = decoder.dequeueOutputBuffer(bufferInfo, 10000)
                if (outputBufferIndex >= 0) {
                    val outputBuffer = decoder.getOutputBuffer(outputBufferIndex)!!
                    outputBuffer.position(bufferInfo.offset)
                    val data = ShortArray(bufferInfo.size / 2)
                    outputBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(data)
                    decoder.releaseOutputBuffer(outputBufferIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        isCodecDone = true
                    }

                    val stage = resampler ?: StreamingResampler(sampleRate).also { resampler = it }
                    val block = stage.process(downmix(data, channelCount))
                    if (block.isNotEmpty()) sink(block)
                } else if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val newFormat = decoder.outputFormat
                    if (newFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = newFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (newFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channelCount = newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                }
            }
        } finally {
            codec?.let {
                if (codecStarted) try { it.stop() } catch (_: Exception) {}
                try { it.release() } catch (_: Exception) {}
            }
            try { extractor.release() } catch (_: Exception) {}
        }

        resampler?.finish()?.takeIf { it.isNotEmpty() }?.let { sink(it) }
    }
}
