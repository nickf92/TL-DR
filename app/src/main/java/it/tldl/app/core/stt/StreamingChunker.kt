package it.tldl.app.core.stt

/**
 * Groups audio pieces, as they arrive, into chunks of at most [maxSamples], with [gapSamples]
 * of silence between two pieces of the same chunk. A piece longer than [maxSamples] is split.
 * Only the chunk being filled is kept in memory.
 */
class StreamingChunker(
    private val maxSamples: Int = SpeechChunker.MAX_CHUNK_SAMPLES,
    private val gapSamples: Int = SpeechChunker.GAP_SAMPLES,
) {
    private val buffer = FloatArray(maxSamples)
    private var size = 0

    /** Adds [piece] and returns the chunks it completed, in order. */
    fun add(piece: FloatArray): List<FloatArray> {
        val done = mutableListOf<FloatArray>()
        var start = 0
        while (start < piece.size) {
            val length = minOf(maxSamples, piece.size - start)
            when {
                size == 0 -> Unit
                size + gapSamples + length <= maxSamples -> size += gapSamples // buffer past size is zeros
                else -> {
                    done += buffer.copyOf(size)
                    buffer.fill(0f, 0, size)
                    size = 0
                }
            }
            System.arraycopy(piece, start, buffer, size, length)
            size += length
            start += length
        }
        return done
    }

    /** The last, partly filled chunk, or null when nothing is left. */
    fun flush(): FloatArray? {
        if (size == 0) return null
        val last = buffer.copyOf(size)
        buffer.fill(0f, 0, size)
        size = 0
        return last
    }
}

/** Cuts a stream into consecutive windows of exactly [size] samples, keeping the remainder. */
class Windower(private val size: Int) {
    private val pending = FloatArray(size)
    private var filled = 0

    /** The whole windows completed by [samples]. */
    fun push(samples: FloatArray): List<FloatArray> {
        val windows = mutableListOf<FloatArray>()
        var start = 0
        while (start < samples.size) {
            val n = minOf(size - filled, samples.size - start)
            System.arraycopy(samples, start, pending, filled, n)
            filled += n
            start += n
            if (filled == size) {
                windows += pending.copyOf()
                filled = 0
            }
        }
        return windows
    }

    /** The last, shorter window, or null when nothing is left. */
    fun rest(): FloatArray? = if (filled == 0) null else pending.copyOf(filled).also { filled = 0 }
}
