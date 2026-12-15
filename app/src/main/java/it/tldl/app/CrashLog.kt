package it.tldl.app

import android.content.Context
import java.io.File

/**
 * Keeps the stack trace of the last crash, so that it can be read on the phone without a PC:
 * the app shows it at the next start.
 */
object CrashLog {

    private const val FILE_NAME = "last_crash.txt"

    fun install(context: Context) {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                file.writeText(
                    "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), " +
                        "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n" +
                        "Thread: ${thread.name}\n\n" +
                        error.stackTraceToString()
                )
            } catch (_: Throwable) {
                // Never hide the original crash.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The last crash report, removed once read; null when there is none. */
    fun take(context: Context): String? {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return null
        return try {
            file.readText()
        } catch (_: Throwable) {
            null
        } finally {
            file.delete()
        }
    }
}
