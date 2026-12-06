package com.kdeloach.homelibrary.metadata

import com.kdeloach.homelibrary.debug.DebugLog
import com.kdeloach.homelibrary.debug.redactUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

/** Keeps permanent local copies of cover images so they show offline. */
interface CoverStore {
    /** Downloads the image at [url] as [fileName]; returns the saved file's path, or null on failure. */
    suspend fun save(fileName: String, url: String): String?
    suspend fun delete(path: String)
    fun exists(path: String): Boolean
}

/** Stores covers as files in [dir] (app-private storage, kept until the item is removed). */
class FileCoverStore(private val dir: File) : CoverStore {

    override suspend fun save(fileName: String, url: String): String? = withContext(Dispatchers.IO) {
        val temp = File(dir, "$fileName.download")
        val dest = File(dir, fileName)
        try {
            dir.mkdirs()
            val connection = URI(url).toURL().openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                if (connection.responseCode !in 200..299) return@withContext null
                // Retail links sometimes return an HTML page instead of an image.
                if (connection.contentType?.startsWith("image/") != true) return@withContext null
                connection.inputStream.use { input -> temp.outputStream().use { input.copyTo(it) } }
            } finally {
                connection.disconnect()
            }
            if (temp.length() == 0L) return@withContext null
            if (!isUsableImage(temp)) {
                DebugLog.d("Skipped a blank or tiny image from ${redactUrl(url)}")
                return@withContext null
            }
            dest.delete()
            if (!temp.renameTo(dest)) return@withContext null
            dest.absolutePath
        } catch (e: Exception) {
            null
        } finally {
            temp.delete()
        }
    }

    override suspend fun delete(path: String) {
        withContext(Dispatchers.IO) { File(path).delete() }
    }

    override fun exists(path: String): Boolean = File(path).exists()
}

/** File name for an item's TMDB poster. */
fun posterFileName(itemId: Long) = "$itemId.jpg"

/** File name for an item's retail box art (e.g. Blu-ray case). */
fun boxArtFileName(itemId: Long) = "$itemId-box.jpg"

/**
 * File name for artwork the user picked. It's new each time so image caches
 * don't keep showing the previous picture.
 */
fun chosenPosterFileName(itemId: Long, time: Long) = "$itemId-poster-$time.jpg"

/** File name for artwork of a scanned item that isn't saved yet ([part] is "poster" or "box"). */
fun draftFileName(key: Long, part: String, time: Long) = "draft${-key}-$part-$time.jpg"
