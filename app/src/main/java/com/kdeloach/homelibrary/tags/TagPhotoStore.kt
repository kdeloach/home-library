package com.kdeloach.homelibrary.tags

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.kdeloach.homelibrary.debug.DebugLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/** Saves photos (from the camera or gallery) into app storage, shrunk to a sensible size. */
interface TagPhotoStore {
    /** Copies a photo of an item being added without a barcode; returns the saved file's path. */
    suspend fun importItemPhoto(uri: Uri): String?

    /** Copies an item photo at [path] (one per item, when a photo shows several); returns the copy's path. */
    suspend fun copyItemPhoto(path: String): String?

    /** Copies the image at [uri] for [tagId]; returns the saved file's path, or null on failure. */
    suspend fun import(tagId: Long, uri: Uri): String?
    suspend fun delete(path: String)
    /** A temporary location the camera app can write a new photo to. */
    fun newCameraUri(): Uri
}

class FileTagPhotoStore(private val context: Context) : TagPhotoStore {
    private val dir = File(context.filesDir, "tag-photos")

    override suspend fun import(tagId: Long, uri: Uri): String? = save(uri, dir, "tag-$tagId")

    override suspend fun importItemPhoto(uri: Uri): String? = save(uri, File(context.filesDir, "item-photos"), "item")

    private var copies = 0

    override suspend fun copyItemPhoto(path: String): String? = withContext(Dispatchers.IO) {
        try {
            val source = File(path)
            val copy = File(source.parentFile, "item-${System.currentTimeMillis()}-${copies++}.jpg")
            source.copyTo(copy, overwrite = true).path
        } catch (e: Exception) {
            DebugLog.e("Couldn't copy item photo", e)
            null
        }
    }

    private suspend fun save(uri: Uri, dir: File, prefix: String): String? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decodeScaled(uri) ?: return@withContext null
            dir.mkdirs()
            // A new name each time so image caches never show the old photo.
            val file = File(dir, "$prefix-${System.currentTimeMillis()}.jpg")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            bitmap.recycle()
            file.absolutePath
        } catch (e: Exception) {
            DebugLog.e("Couldn't import photo", e)
            null
        }
    }

    override suspend fun delete(path: String) {
        withContext(Dispatchers.IO) { File(path).delete() }
    }

    override fun newCameraUri(): Uri {
        val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(cameraDir, "capture.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun decodeScaled(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder also applies the photo's EXIF rotation.
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_SIZE) {
                    val scale = MAX_SIZE.toFloat() / longest
                    decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_SIZE * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private companion object {
        const val MAX_SIZE = 1600
    }
}
