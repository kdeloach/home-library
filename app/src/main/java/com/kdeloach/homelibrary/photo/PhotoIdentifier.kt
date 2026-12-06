package com.kdeloach.homelibrary.photo

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.debug.DebugLog
import com.kdeloach.homelibrary.metadata.MetadataLookup
import com.kdeloach.homelibrary.metadata.MetadataResult
import com.kdeloach.homelibrary.metadata.TmdbSearchResult
import com.kdeloach.homelibrary.settings.MetadataSettings
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A suggested name for an item photographed without a barcode. */
data class PhotoSuggestion(val title: String, val author: String? = null)

interface PhotoIdentifier {
    /** Suggests a name for the item in [photoPath], or null if nothing was recognised. */
    suspend fun identify(photoPath: String, category: Category, settings: MetadataSettings): PhotoSuggestion?

    /** Returns null if the Anthropic key works, otherwise why it doesn't. */
    suspend fun checkAnthropicKey(key: String): String?
}

/**
 * Reads the cover text on the phone first and, for books and movies, checks it
 * against Open Library or TMDB. When that doesn't settle it, asks Claude (if a
 * key is set), and finally falls back to the raw cover text.
 */
class OnDevicePhotoIdentifier(
    private val context: Context,
    private val lookup: MetadataLookup,
    private val claude: ClaudeVision = ClaudeVision(),
) : PhotoIdentifier {

    override suspend fun identify(photoPath: String, category: Category, settings: MetadataSettings): PhotoSuggestion? {
        val coverText = try {
            guessTitle(readText(photoPath))
        } catch (e: Exception) {
            DebugLog.e("Couldn't read text from photo", e)
            null
        }
        DebugLog.d("Cover text guess: $coverText")

        if (coverText != null && category != Category.Misc && settings.lookupEnabledFor(category)) {
            confirmed(coverText, category, settings)?.let { return it }
        }
        if (settings.anthropicKey.isNotBlank()) {
            try {
                claude.identify(settings.anthropicKey, File(photoPath), category)?.let { guess ->
                    DebugLog.d("Claude suggested: ${guess.title} / ${guess.creator}")
                    return PhotoSuggestion(
                        title = guess.title.trim(),
                        author = guess.creator.trim().takeIf { category == Category.Book && it.isNotEmpty() },
                    )
                }
            } catch (e: Exception) {
                DebugLog.e("Claude couldn't identify the photo", e)
            }
        }
        return coverText?.let { PhotoSuggestion(it) }
    }

    override suspend fun checkAnthropicKey(key: String): String? = claude.checkKey(key.trim())

    /** The cover text, when it matches a real movie or book. */
    private suspend fun confirmed(text: String, category: Category, settings: MetadataSettings): PhotoSuggestion? =
        when (category) {
            Category.Movie -> (lookup.searchTmdb(text, settings.tmdbKey) as? TmdbSearchResult.Matches)
                ?.matches?.firstOrNull()?.let { PhotoSuggestion(it.title) }
            Category.Book -> (lookup.searchBook(text) as? MetadataResult.Found)
                ?.let { PhotoSuggestion(it.title, it.author) }
            Category.Misc -> null
        }

    private suspend fun readText(photoPath: String): List<TextLine> {
        val image = InputImage.fromFilePath(context, Uri.fromFile(File(photoPath)))
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text = suspendCancellableCoroutine { cont ->
                recognizer.process(image)
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
            return text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                line.boundingBox?.let { TextLine(line.text, it.height(), it.top) }
            }
        } finally {
            recognizer.close()
        }
    }
}
