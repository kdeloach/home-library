package com.kdeloach.homelibrary.debug

import android.os.Build
import com.kdeloach.homelibrary.BuildConfig
import java.io.File
import java.time.LocalDateTime

/**
 * Saves a report when the app crashes, so it can be shown and shared on the
 * next launch. The report includes the stack trace, app/device details and the
 * end of the debug log (if it's on).
 */
class CrashReporter(dir: File) {
    private val file = File(dir, "last-crash.txt")

    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                file.writeText(buildReport(thread, error))
            } catch (e: Exception) {
                // Nothing more we can do while crashing.
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The report from the last crash, if there is one not yet dismissed. */
    fun pendingReport(): String? = file.takeIf(File::exists)?.readText()

    fun dismiss() {
        file.delete()
    }

    private fun buildReport(thread: Thread, error: Throwable): String = buildString {
        appendLine("Home Library crash report")
        appendLine("Time: ${LocalDateTime.now()}")
        appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_TYPE}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Thread: ${thread.name}")
        appendLine()
        appendLine(error.stackTraceToString())
        val log = DebugLog.read()
        if (log.isNotEmpty()) {
            appendLine("--- Debug log (most recent last) ---")
            append(log.takeLast(16 * 1024))
        }
    }
}
