package it.tldl.app.core.stt

/** Builds the audio chunks that Whisper decodes, each one shorter than its 30 s window. */
object SpeechChunker {
    const val SAMPLE_RATE = 16000

    /** Longest chunk: below Whisper's 30 s window, so nothing gets cut off. */
    const val MAX_CHUNK_SAMPLES = 28 * SAMPLE_RATE

    /** Silence put between two speech segments of the same chunk, so words do not run together. */
    const val GAP_SAMPLES = SAMPLE_RATE / 5

    /** Cuts [samples] into consecutive pieces of at most [maxSamples]. */
    fun split(samples: FloatArray, maxSamples: Int = MAX_CHUNK_SAMPLES): List<FloatArray> =
        (samples.indices step maxSamples).map { start ->
            samples.copyOfRange(start, minOf(start + maxSamples, samples.size))
        }

    /**
     * Groups the speech segments found by the VAD, in order, into as few chunks as possible:
     * fewer decoder runs and more context for Whisper. A segment longer than [maxSamples] is split.
     */
    fun group(segments: List<FloatArray>, maxSamples: Int = MAX_CHUNK_SAMPLES): List<FloatArray> {
        val chunks = mutableListOf<FloatArray>()
        var current = FloatArray(0)
        for (segment in segments.flatMap { split(it, maxSamples) }) {
            current = when {
                current.isEmpty() -> segment
                current.size + GAP_SAMPLES + segment.size <= maxSamples -> current + FloatArray(GAP_SAMPLES) + segment
                else -> {
                    chunks += current
                    segment
                }
            }
        }
        if (current.isNotEmpty()) chunks += current
        return chunks
    }
}
