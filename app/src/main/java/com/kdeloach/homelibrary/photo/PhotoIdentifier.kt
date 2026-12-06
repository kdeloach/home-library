package com.kdeloach.homelibrary.photo

import com.anthropic.errors.UnauthorizedException
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.debug.DebugLog
import java.io.File

/** A suggested name for an item photographed without a barcode. */
data class PhotoSuggestion(val title: String, val author: String? = null)

/** Identifying a photo failed; [message] is short and fit to show the user. */
class IdentifyException(message: String, cause: Throwable? = null) : Exception(message, cause)

interface PhotoIdentifier {
    /**
     * Suggests a name for the item in [photoPath] using the Anthropic [key], or null
     * if it couldn't be recognised. Throws [IdentifyException] if the request fails.
     */
    suspend fun identify(photoPath: String, category: Category, key: String): PhotoSuggestion?

    /** Returns null if the Anthropic key works, otherwise why it doesn't. */
    suspend fun checkAnthropicKey(key: String): String?
}

/** Asks Claude what the photographed item is. */
class ClaudePhotoIdentifier(private val claude: ClaudeVision = ClaudeVision()) : PhotoIdentifier {

    override suspend fun identify(photoPath: String, category: Category, key: String): PhotoSuggestion? {
        val guess = try {
            claude.identify(key.trim(), File(photoPath), category)
        } catch (e: UnauthorizedException) {
            DebugLog.e("Claude rejected the key", e)
            throw IdentifyException("Anthropic rejected your key. Check it in Settings.", e)
        } catch (e: Exception) {
            DebugLog.e("Claude couldn't identify the photo", e)
            throw IdentifyException("Couldn't reach Claude.", e)
        }
        DebugLog.d("Claude suggested: ${guess?.title} / ${guess?.creator}")
        return guess?.let {
            PhotoSuggestion(
                title = it.title.trim(),
                author = it.creator.trim().takeIf { author -> category == Category.Book && author.isNotEmpty() },
            )
        }
    }

    override suspend fun checkAnthropicKey(key: String): String? = claude.checkKey(key.trim())
}
