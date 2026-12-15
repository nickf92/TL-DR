package it.tldl.app.core.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteBuffer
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

    override suspend fun decodeToPcm(file: File): ShortArray {
        val sampleChunks = mutableListOf<ShortArray>()
        var totalShortCount = 0
        var sampleRate = 16000
        var channelCount = 1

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
                    val chunkShortCount = bufferInfo.size / 2
                    val data = ShortArray(chunkShortCount)
                    outputBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(data)
                    sampleChunks.add(data)
                    totalShortCount += chunkShortCount

                    decoder.releaseOutputBuffer(outputBufferIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        isCodecDone = true
                    }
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

        val rawPcm = ShortArray(totalShortCount)
        var pos = 0
        for (chunk in sampleChunks) {
            System.arraycopy(chunk, 0, rawPcm, pos, chunk.size)
            pos += chunk.size
        }

        val monoPcm = if (channelCount > 1) {
            val numFrames = rawPcm.size / channelCount
            ShortArray(numFrames) { i ->
                var sum = 0L
                for (c in 0 until channelCount) {
                    sum += rawPcm[i * channelCount + c]
                }
                (sum / channelCount).toShort()
            }
        } else {
            rawPcm
        }

        val targetSampleRate = 16000
        return if (sampleRate != targetSampleRate && sampleRate > 0) {
            resampleLinear(monoPcm, sampleRate, targetSampleRate)
        } else {
            monoPcm
        }
    }

    private fun resampleLinear(inputMono: ShortArray, srcSampleRate: Int, targetSampleRate: Int): ShortArray {
        if (srcSampleRate == targetSampleRate || inputMono.isEmpty()) return inputMono
        val ratio = srcSampleRate.toDouble() / targetSampleRate.toDouble()
        val outputLength = (inputMono.size / ratio).toInt()
        val output = ShortArray(outputLength)
        for (i in 0 until outputLength) {
            val srcPos = i * ratio
            val index = srcPos.toInt()
            val frac = srcPos - index
            if (index + 1 < inputMono.size) {
                val s1 = inputMono[index].toDouble()
                val s2 = inputMono[index + 1].toDouble()
                val interpolated = s1 + frac * (s2 - s1)
                output[i] = interpolated.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            } else if (index < inputMono.size) {
                output[i] = inputMono[index]
            }
        }
        return output
    }
}
