package com.kdeloach.homelibrary.metadata

import android.graphics.BitmapFactory
import java.io.File
import kotlin.math.sqrt

/**
 * False if [file] isn't a picture worth keeping: unreadable, tiny, or nearly one
 * flat colour (catalogs sometimes serve a blank or black placeholder).
 */
internal fun isUsableImage(file: File): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val width = bounds.outWidth
    val height = bounds.outHeight
    if (width < MIN_IMAGE_SIDE || height < MIN_IMAGE_SIDE) return false
    // A small copy is plenty to judge the colours.
    var sample = 1
    while (width / (sample * 2) >= 64 && height / (sample * 2) >= 64) sample *= 2
    val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return false
    return try {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        !isNearlyFlat(pixels)
    } finally {
        bitmap.recycle()
    }
}

/** True if the ARGB [pixels] are almost all the same brightness. Transparent counts as black. */
internal fun isNearlyFlat(pixels: IntArray): Boolean {
    if (pixels.isEmpty()) return true
    var sum = 0.0
    var sumSquares = 0.0
    for (p in pixels) {
        val alpha = (p ushr 24) and 0xFF
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        val luma = (0.299 * r + 0.587 * g + 0.114 * b) * alpha / 255.0
        sum += luma
        sumSquares += luma * luma
    }
    val mean = sum / pixels.size
    val variance = (sumSquares / pixels.size - mean * mean).coerceAtLeast(0.0)
    return sqrt(variance) < FLAT_STD_DEV
}

private const val MIN_IMAGE_SIDE = 40
private const val FLAT_STD_DEV = 6.0
