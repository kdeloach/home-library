package com.kdeloach.homelibrary.photo

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.ImageBlockParam
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.TextBlockParam
import com.kdeloach.homelibrary.data.Category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Base64

/** Claude's answer. Fields are non-null so the generated schema stays simple. */
class PhotoGuess {
    /** False when Claude can't tell what the item is. */
    var found: Boolean = false

    /** The item's name as a store would list it; for books and movies, the title. */
    var title: String = ""

    /** The author, for books; otherwise empty. */
    var creator: String = ""
}

/** Asks Claude Haiku to name the item in a photo. */
class ClaudeVision {
    private var client: AnthropicClient? = null
    private var clientKey: String? = null

    private fun clientFor(key: String): AnthropicClient = synchronized(this) {
        client?.takeIf { clientKey == key } ?: AnthropicOkHttpClient.builder().apiKey(key).build().also {
            client = it
            clientKey = key
        }
    }

    suspend fun identify(key: String, photo: File, category: Category): PhotoGuess? = withContext(Dispatchers.IO) {
        val image = ImageBlockParam.builder()
            .source(
                Base64ImageSource.builder()
                    .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG)
                    .data(Base64.getEncoder().encodeToString(photo.readBytes()))
                    .build(),
            )
            .build()
        val params = MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(4000L)
            .outputConfig(PhotoGuess::class.java)
            .addUserMessageOfContentBlockParams(
                listOf(
                    ContentBlockParam.ofImage(image),
                    ContentBlockParam.ofText(TextBlockParam.builder().text(prompt(category)).build()),
                ),
            )
            .build()
        clientFor(key).messages().create(params).content()
            .firstNotNullOfOrNull { block -> block.text().orElse(null)?.text() }
            ?.takeIf { it.found && it.title.isNotBlank() }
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

    private fun prompt(category: Category): String {
        val section = when (category) {
            Category.Movie -> "movies (DVDs, Blu-rays, box sets)"
            Category.Book -> "books"
            Category.Misc -> "miscellaneous belongings (games, electronics, toys, tools and so on)"
        }
        return "This photo shows one item from someone's home collection, from their $section. " +
            "Identify it. Set title to its name as a store would list it; for a book or movie, just the title. " +
            "Set creator to the author for a book, otherwise leave it empty. " +
            "If you can't tell what the item is, set found to false."
    }

    private companion object {
        const val MODEL = "claude-haiku-5-5"
    }
}
