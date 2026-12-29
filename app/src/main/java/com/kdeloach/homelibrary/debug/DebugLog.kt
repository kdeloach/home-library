package com.kdeloach.homelibrary.debug

import android.util.Log
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * App-wide debug log. Always writes to logcat; when [enabled], also appends to a
 * file the user can share from Settings. Does nothing until [init] is called, so
 * code that logs stays safe in JVM unit tests.
 */
object DebugLog {
    private const val TAG = "HomeLibrary"
    private const val MAX_BYTES = 256 * 1024

    private var file: File? = null

    @Volatile
    var enabled: Boolean = false

    fun init(dir: File, enabled: Boolean) {
        file = File(dir, "debug-log.txt")
        this.enabled = enabled
    }

    fun d(message: String) = write("D", message, null)

    fun e(message: String, error: Throwable? = null) = write("E", message, error)

    /** The saved log, or an empty string. */
    fun read(): String = synchronized(this) { file?.takeIf(File::exists)?.readText().orEmpty() }

    fun clear() = synchronized(this) { file?.delete(); Unit }

    private fun write(level: String, message: String, error: Throwable?) {
        val target = file ?: return
        if (level == "E") Log.e(TAG, message, error) else Log.d(TAG, message)
        if (!enabled) return
        val line = buildString {
            append(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)).append(' ')
            append(level).append(' ').append(message).append('\n')
            if (error != null) append(error.stackTraceToString())
        }
        synchronized(this) {
            try {
                if (target.length() > MAX_BYTES) {
                    // Keep the newer half.
                    val text = target.readText()
                    target.writeText(text.substring(text.length / 2))
                }
                target.appendText(line)
            } catch (e: Exception) {
                Log.e(TAG, "Couldn't write debug log", e)
            }
        }
    }
}

/** Hides API keys in URLs before they're logged. */
fun redactUrl(url: String): String = url.replace(Regex("""([?&](?:api_)?key=)[^&]*"""), "$1***")
