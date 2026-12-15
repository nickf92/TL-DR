package it.tldl.app.core.audio

/** The sample rate of the PCM that decoders hand to the transcription: 16 kHz mono. */
const val PCM_SAMPLE_RATE = 16000

/** Samples of 16 kHz audio in [durationUs] microseconds. */
internal fun samplesForDurationUs(durationUs: Long): Long = durationUs * PCM_SAMPLE_RATE / 1_000_000

/** Runs a streaming [decode] and joins its blocks: for callers that want the whole audio at once. */
internal suspend fun collectPcm(decode: suspend (sink: suspend (ShortArray) -> Unit) -> Unit): ShortArray {
    val blocks = mutableListOf<ShortArray>()
    var total = 0
    decode { block ->
        blocks += block
        total += block.size
    }
    val pcm = ShortArray(total)
    var pos = 0
    for (block in blocks) {
        System.arraycopy(block, 0, pcm, pos, block.size)
        pos += block.size
    }
    return pcm
}

/** Averages the channels of whole interleaved frames into mono. */
internal fun downmix(interleaved: ShortArray, channels: Int): ShortArray {
    if (channels <= 1) return interleaved
    val frames = interleaved.size / channels
    return ShortArray(frames) { i ->
        var sum = 0L
        for (c in 0 until channels) sum += interleaved[i * channels + c]
        (sum / channels).toShort()
    }
}

/**
 * Linear resampling fed block by block, with the same output as resampling the whole
 * audio at once: it keeps only the last sample of the previous block.
 */
internal class StreamingResampler(private val sourceRate: Int, private val targetRate: Int = PCM_SAMPLE_RATE) {
    private val ratio = sourceRate.toDouble() / targetRate.toDouble()
    private val passthrough = sourceRate == targetRate || sourceRate <= 0

    /** Input samples received so far. */
    private var inputCount = 0L
    /** Output samples produced so far. */
    private var outputCount = 0L
    /** The last sample of the previous block, at index inputCount - 1 before the new block. */
    private var lastSample: Short = 0

    fun process(block: ShortArray): ShortArray {
        if (passthrough) return block
        if (block.isEmpty()) return block
        val blockStart = inputCount
        inputCount += block.size
        fun sampleAt(index: Long): Short =
            if (index < blockStart) lastSample else block[(index - blockStart).toInt()]

        // At most this many outputs have both of their input samples available.
        val bound = (((inputCount - 1) / ratio).toLong() - outputCount + 2).coerceAtLeast(0)
        val out = ShortArray(bound.toInt())
        var n = 0
        while (n < out.size) {
            val srcPos = outputCount * ratio
            val index = srcPos.toLong()
            if (index + 1 >= inputCount) break // the next sample is in a later block
            val frac = srcPos - index
            val s1 = sampleAt(index).toDouble()
            val s2 = sampleAt(index + 1).toDouble()
            out[n++] = (s1 + frac * (s2 - s1)).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            outputCount++
        }
        lastSample = block.last()
        return if (n == out.size) out else out.copyOf(n)
    }

    /** The samples left at the end of the audio, which have no next sample to blend with. */
    fun finish(): ShortArray {
        if (passthrough) return ShortArray(0)
        val total = (inputCount / ratio).toLong()
        if (outputCount >= total) return ShortArray(0)
        val rest = ShortArray((total - outputCount).toInt()) { i ->
            val index = ((outputCount + i) * ratio).toLong()
            if (index == inputCount - 1) lastSample else 0
        }
        outputCount = total
        return rest
    }
}
