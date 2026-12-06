package com.kdeloach.homelibrary.photo

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.ImageBlockParam
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.TextBlockParam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Base64

/** Claude's answer about a photo. Fields are non-null so the generated schema stays simple. */
class PhotoGuess {
    /** False when Claude can't tell what the item is. */
    var found: Boolean = false

    /** The item's name as a store would list it; for books and movies, the title. */
    var title: String = ""

    /** The author, for books; otherwise empty. */
    var creator: String = ""

    /** "movie", "book" or "other". */
    var kind: String = ""

    /** For other items, a tag naming what sort of thing it is; otherwise empty. */
    var tag: String = ""

    /** False when the item could reasonably be more than one kind. */
    var sure: Boolean = true
}

/** Claude's answer about a barcode. */
class ProductGuess {
    /** "movie", "book" or "other". */
    var kind: String = ""

    /** For other items, a tag naming what sort of thing it is; otherwise empty. */
    var tag: String = ""

    /** False when the item could reasonably be more than one kind. */
    var sure: Boolean = true
}

/** Asks Claude Haiku what an item is. */
class ClaudeVision {
    private var client: AnthropicClient? = null
    private var clientKey: String? = null

    private fun clientFor(key: String): AnthropicClient = synchronized(this) {
        client?.takeIf { clientKey == key } ?: AnthropicOkHttpClient.builder().apiKey(key).build().also {
            client = it
            clientKey = key
        }
    }

    /** Names and classifies the item in [photo]. [tagNames] are the user's tags, to reuse. */
    suspend fun identify(key: String, photo: File, tagNames: List<String>): PhotoGuess? = withContext(Dispatchers.IO) {
        val image = ImageBlockParam.builder()
            .source(
                Base64ImageSource.builder()
                    .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG)
                    .data(Base64.getEncoder().encodeToString(photo.readBytes()))
                    .build(),
            )
            .build()
        val prompt = "This photo shows one item from someone's home collection. Identify it. " +
            "Set title to its name as a store would list it; for a book or movie, just the title. " +
            "Set creator to the author for a book, otherwise leave it empty. " +
            KIND_AND_TAG + tagList(tagNames) +
            " If you can't tell what the item is, set found to false."
        val params = MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(4000L)
            .outputConfig(PhotoGuess::class.java)
            .addUserMessageOfContentBlockParams(
                listOf(
                    ContentBlockParam.ofImage(image),
                    ContentBlockParam.ofText(TextBlockParam.builder().text(prompt).build()),
                ),
            )
            .build()
        clientFor(key).messages().create(params).content()
            .firstNotNullOfOrNull { block -> block.text().orElse(null)?.text() }
            ?.takeIf { it.found && it.title.isNotBlank() }
    }

    /** Classifies an item from its [barcode] and, if known, its barcode-database [name] and [category]. */
    suspend fun classify(key: String, barcode: String, name: String?, category: String?, tagNames: List<String>): ProductGuess? =
        withContext(Dispatchers.IO) {
            val listing = if (name == null) {
                "A product database doesn't know it."
            } else {
                "A product database lists it as \"$name\"" + (category?.let { " in the category \"$it\"" } ?: "") + "."
            }
            val prompt = "An item in someone's home collection has the barcode $barcode. $listing " +
                KIND_AND_TAG + tagList(tagNames)
            val params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(1000L)
                .outputConfig(ProductGuess::class.java)
                .addUserMessage(prompt)
                .build()
            clientFor(key).messages().create(params).content()
                .firstNotNullOfOrNull { block -> block.text().orElse(null)?.text() }
        }

    /** Returns null if the key works, otherwise why it doesn't. */
    suspend fun checkKey(key: String): String? = withContext(Dispatchers.IO) {
        if (key.isBlank()) return@withContext "Enter a key first."
        try {
            clientFor(key).models().list()
            null
        } catch (_: UnauthorizedException) {
            "Anthropic rejected this key."
        } catch (e: Exception) {
            "Couldn't reach Anthropic: ${e.localizedMessage ?: e::class.simpleName}"
        }
    }

    private fun tagList(tagNames: List<String>): String =
        if (tagNames.isEmpty()) "" else " The user's existing tags: ${tagNames.joinToString(", ")}."

    private companion object {
        const val MODEL = "claude-haiku-5-5"
        const val KIND_AND_TAG = "Set kind to \"movie\" for a film or TV show on disc, \"book\" for a book, " +
            "otherwise \"other\". For other items, set tag to a short plural name for what sort of thing it is " +
            "(for example Tools, Board games, Furniture), using one of the user's existing tags when one fits; " +
            "for movies and books leave tag empty. Give your best guess, but set sure to false if it could " +
            "reasonably be more than one kind, so the user checks it."
    }
}
