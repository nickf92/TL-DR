package it.tldl.app.core.audio

import java.io.File

interface AudioDecoder {
    fun canDecode(file: File): Boolean

    /**
     * Streams the audio of [file] to [sink] as consecutive blocks of 16 kHz mono PCM, so a
     * long file never sits in memory whole. [onTotalSamples] gets the expected number of
     * samples, when the decoder knows it, before or while the blocks arrive.
     * The default hands over the whole audio as one block.
     */
    suspend fun decode(
        file: File,
        onTotalSamples: (Long) -> Unit = {},
        sink: suspend (ShortArray) -> Unit,
    ) {
        val pcm = decodeToPcm(file)
        onTotalSamples(pcm.size.toLong())
        sink(pcm)
    }

    /** The whole audio at once, as 16 kHz mono PCM. */
    suspend fun decodeToPcm(file: File): ShortArray
}
