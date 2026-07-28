package it.tldl.app.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureTimeMillis

@RunWith(AndroidJUnit4::class)
class HistoryRepositoryPerfTest {

    @Test
    fun testIsOptInEnabledPerformance() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = HistoryRepository.getInstance(appContext)

        // Warm up
        for (i in 0 until 100) {
            val v = repo.isOptInEnabled
        }

        val time = measureTimeMillis {
            for (i in 0 until 10000) {
                val v = repo.isOptInEnabled
            }
        }

        println("Performance of 10000 reads: ${time}ms")
    }
}
