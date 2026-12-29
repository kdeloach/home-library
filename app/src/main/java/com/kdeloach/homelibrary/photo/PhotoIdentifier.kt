package com.kdeloach.homelibrary.photo

import com.anthropic.errors.UnauthorizedException
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.debug.DebugLog
import java.io.File

/**
 * Claude's best guess at what an item is: its [category] and, for other items,
 * a [tag] for its sort. [sure] is false when it could be more than one type,
 * so the user should check.
 */
data class Classification(
    val category: Category,
    val tag: String? = null,
    val sure: Boolean = true,
    /** For a barcode that's a movie, book, album or game, its clean title to search for. */
    val title: String? = null,
)

/** A suggested name and type for an item photographed without a barcode. */
data class PhotoSuggestion(
    val title: String,
    val author: String? = null,
    val classification: Classification = Classification(Category.Misc),
)

/** Identifying failed; [message] is short and fit to show the user. */
class IdentifyException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Uses Claude to say what an item is. Calls throw [IdentifyException] if the request fails. */
interface PhotoIdentifier {
    /**
     * Names and classifies every item in [photoPath] using the Anthropic [key]; empty if
     * none could be recognised. [tagNames] are reused for their tags. [description] is the
     * user's note on what the photo shows, for a retry.
     */
    suspend fun identify(photoPath: String, key: String, tagNames: List<String>, description: String? = null): List<PhotoSuggestion>

    /** Classifies an item from its [barcode] and, if the barcode database knows it, its [name] and [category]. */
    suspend fun classify(key: String, barcode: String, name: String?, category: String?, tagNames: List<String>): Classification?

    /** Returns null if the Anthropic key works, otherwise why it doesn't. */
    suspend fun checkAnthropicKey(key: String): String?
}

/** Asks Claude what the item is. */
class ClaudePhotoIdentifier(private val claude: ClaudeVision = ClaudeVision()) : PhotoIdentifier {

    override suspend fun identify(
        photoPath: String,
        key: String,
        tagNames: List<String>,
        description: String?,
    ): List<PhotoSuggestion> {
        val guesses = ask { claude.identify(key.trim(), File(photoPath), tagNames, description) }
        DebugLog.d("Claude found: " + guesses.joinToString("; ") { "${it.title} / ${it.creator} (${it.kind}, ${it.tag})" })
        return guesses.map {
            val classification = classification(it.kind, it.tag, it.sure)
            PhotoSuggestion(
                title = it.title.trim(),
                author = it.creator.trim().takeIf { author -> classification.category.hasCreator && author.isNotEmpty() },
                classification = classification,
            )
        }
    }

    override suspend fun classify(
        key: String,
        barcode: String,
        name: String?,
        category: String?,
        tagNames: List<String>,
    ): Classification? {
        val guess = ask { claude.classify(key.trim(), barcode, name, category, tagNames) }
        DebugLog.d("Claude classified $barcode \"$name\" as ${guess?.kind} (${guess?.tag}, sure: ${guess?.sure})")
        return guess?.let { g ->
            classification(g.kind, g.tag, g.sure).let { c ->
                c.copy(title = g.title.trim().takeIf { it.isNotEmpty() && c.category != Category.Misc })
            }
        }
    }

    override suspend fun checkAnthropicKey(key: String): String? = claude.checkKey(key.trim())

    private suspend fun <T> ask(call: suspend () -> T): T = try {
        call()
    } catch (e: UnauthorizedException) {
        DebugLog.e("Claude rejected the key", e)
        throw IdentifyException("Anthropic rejected your key. Check it in Settings.", e)
    } catch (e: Exception) {
        DebugLog.e("Couldn't reach Claude", e)
        throw IdentifyException("Couldn't reach Claude.", e)
    } catch (e: LinkageError) {
        // A library mismatch on this Android version: report it instead of crashing the app.
        DebugLog.e("Claude request failed on this device", e)
        throw IdentifyException("Couldn't ask Claude on this device.", e)
    }
}

/** Maps Claude's "movie" / "book" / "music" / "game" / "other" and tag to a [Classification]. */
internal fun classification(kind: String, tag: String, sure: Boolean = true): Classification {
    val category = when (kind.trim().lowercase()) {
        "movie" -> Category.Movie
        "book" -> Category.Book
        "music" -> Category.Music
        "game" -> Category.Game
        else -> Category.Misc
    }
    return Classification(category, tag.trim().takeIf { category == Category.Misc && it.isNotEmpty() }, sure)
}
