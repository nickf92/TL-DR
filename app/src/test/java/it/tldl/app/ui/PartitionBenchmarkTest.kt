package it.tldl.app.ui

import it.tldl.app.core.stt.ModelCategory
import it.tldl.app.core.stt.ModelInfo
import org.junit.Test
import kotlin.system.measureNanoTime

class PartitionBenchmarkTest {
    @Test
    fun benchmarkFilterVsPartition() {
        // Setup mock data
        val mockInfo1 = ModelInfo(id = "1", name = "Transcription Model", category = ModelCategory.TRANSCRIPTION, ramRequiredMb = 100)
        val mockInfo2 = ModelInfo(id = "2", name = "Cleaning Model", category = ModelCategory.TEXT_CLEANING, ramRequiredMb = 100)

        val allStates = buildList {
            repeat(1000) {
                add(ModelItemState(info = mockInfo1, isDownloaded = true))
                add(ModelItemState(info = mockInfo2, isDownloaded = true))
            }
        }

        // Warm up
        repeat(1000) {
            val a = allStates.filter { it.info.category == ModelCategory.TRANSCRIPTION }
            val b = allStates.filter { it.info.category == ModelCategory.TEXT_CLEANING }
            val (c, d) = allStates.partition { it.info.category == ModelCategory.TRANSCRIPTION }
        }

        // Benchmark
        var filterTime = 0L
        var partitionTime = 0L
        val iterations = 10000

        for (i in 0 until iterations) {
            filterTime += measureNanoTime {
                val a = allStates.filter { it.info.category == ModelCategory.TRANSCRIPTION }
                val b = allStates.filter { it.info.category == ModelCategory.TEXT_CLEANING }
            }
        }

        for (i in 0 until iterations) {
            partitionTime += measureNanoTime {
                val (a, b) = allStates.partition { it.info.category == ModelCategory.TRANSCRIPTION }
            }
        }

        println("Filter approach total time: ${filterTime / 1_000_000} ms")
        println("Partition approach total time: ${partitionTime / 1_000_000} ms")
    }
}
