package com.kdeloach.homelibrary.photo

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.ImageBlockParam
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.TextBlockParam
import com.kdeloach.homelibrary.debug.DebugLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.util.Base64

/** Claude's answer about a photo. */
data class PhotoGuess(
    /** The item's name as a store would list it; for books and movies, the title. */
    val title: String,
    /** The author for books, the artist for music; otherwise empty. */
    val creator: String,
    /** "movie", "book", "music", "game" or "other". */
    val kind: String,
    /** For other items, a tag naming what sort of thing it is; otherwise empty. */
    val tag: String,
    /** False when the item could reasonably be more than one kind. */
    val sure: Boolean,
)

/** Claude's answer about a barcode. */
data class ProductGuess(
    val kind: String,
    val tag: String,
    val sure: Boolean,
    /** For movies, books, music and games, the title to search the catalogs for; otherwise empty. */
    val title: String = "",
)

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

    /**
     * Names and classifies every item in [photo]. [tagNames] are the user's tags, to reuse;
     * [description] is what the user says the photo shows.
     */
    suspend fun identify(key: String, photo: File, tagNames: List<String>, description: String?): List<PhotoGuess> =
        withContext(Dispatchers.IO) {
        val image = ImageBlockParam.builder()
            .source(
                Base64ImageSource.builder()
                    .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG)
                    .data(Base64.getEncoder().encodeToString(photo.readBytes()))
                    .build(),
            )
            .build()
        val prompt = "This photo shows one or more items from someone's home collection, for example a single " +
            "product or a shelf of books, movies, albums or games. List every distinct item you can identify, at most " +
            "$MAX_PHOTO_ITEMS, in the items array. For each, set title to its name as a store would list it; " +
            "for a book, movie, album or game, just the title (read it from the cover or spine). " +
            "Set creator to the author for a book or the artist for music, otherwise leave it empty. " +
            KIND_AND_TAG + tagList(tagNames) +
            (description?.let { " The user says the photo shows: \"$it\". Follow that." } ?: "") +
            " If you can't name an item, describe it instead in a few plain words as its title (for example " +
            "Framed family photo, Blue ceramic vase, Stuffed bear) and set sure to false. Don't say who a person " +
            "is from how they look; use a name only when it's printed or written on the item. " +
            "Return an empty items array only if the photo shows no items at all."
        val params = MessageCreateParams.builder()
            .model(MODEL)
            .maxTokens(4000L)
            .outputConfig(jsonListOutput(PHOTO_FIELDS))
            .addUserMessageOfContentBlockParams(
                listOf(
                    ContentBlockParam.ofImage(image),
                    ContentBlockParam.ofText(TextBlockParam.builder().text(prompt).build()),
                ),
            )
            .build()
        val items = replyJson(key, params)?.optJSONArray("items") ?: return@withContext emptyList()
        (0 until items.length()).mapNotNull { i ->
            items.optJSONObject(i)?.let {
                PhotoGuess(
                    title = it.optString("title"),
                    creator = it.optString("creator"),
                    kind = it.optString("kind"),
                    tag = it.optString("tag"),
                    sure = it.optBoolean("sure", true),
                )
            }
        }.filter { it.title.isNotBlank() }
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
                KIND_AND_TAG + tagList(tagNames) +
                " For a movie, book, album or game, set title to just its title as a catalog would list it " +
                "(no studio, artist, platform, format, edition or packaging words); otherwise leave title empty."
            val params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(1000L)
                .outputConfig(jsonOutput(PRODUCT_FIELDS))
                .addUserMessage(prompt)
                .build()
            replyJson(key, params)?.let {
                ProductGuess(
                    kind = it.optString("kind"),
                    tag = it.optString("tag"),
                    sure = it.optBoolean("sure", true),
                    title = it.optString("title"),
                )
            }
        }

    /** Sends [params] and parses the JSON text Claude replies with. */
    private fun replyJson(key: String, params: MessageCreateParams): JSONObject? {
        val text = clientFor(key).messages().create(params).content()
            .firstNotNullOfOrNull { block -> block.text().orElse(null)?.text() } ?: return null
        return try {
            JSONObject(text)
        } catch (e: JSONException) {
            DebugLog.e("Claude's reply wasn't JSON", e)
            null
        }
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

        /** Field names and JSON types of each answer. */
        val PHOTO_FIELDS = listOf(
            "title" to "string", "creator" to "string",
            "kind" to "string", "tag" to "string", "sure" to "boolean",
        )
        val PRODUCT_FIELDS = listOf("kind" to "string", "tag" to "string", "sure" to "boolean", "title" to "string")

        /**
         * Asks for JSON with [fields]. The schema is written out by hand: the SDK's
         * class-based helper generates it by reflection, which crashes on Android
         * (it calls Method.getAnnotatedReturnType, which Android doesn't have).
         */
        /** Most items asked for from one photo. */
        const val MAX_PHOTO_ITEMS = 20

        /** Like [jsonOutput], for an object with an "items" array of objects with [fields]. */
        fun jsonListOutput(fields: List<Pair<String, String>>): OutputConfig {
            val item = mapOf(
                "type" to "object",
                "properties" to fields.associate { (name, type) -> name to mapOf("type" to type) },
                "required" to fields.map { it.first },
                "additionalProperties" to false,
            )
            val schema = JsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty("properties", JsonValue.from(mapOf("items" to mapOf("type" to "array", "items" to item))))
                .putAdditionalProperty("required", JsonValue.from(listOf("items")))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .build()
            return OutputConfig.builder()
                .format(JsonOutputFormat.builder().type(JsonValue.from("json_schema")).schema(schema).build())
                .build()
        }

        fun jsonOutput(fields: List<Pair<String, String>>): OutputConfig {
            val schema = JsonOutputFormat.Schema.builder()
                .putAdditionalProperty("type", JsonValue.from("object"))
                .putAdditionalProperty(
                    "properties",
                    JsonValue.from(fields.associate { (name, type) -> name to mapOf("type" to type) }),
                )
                .putAdditionalProperty("required", JsonValue.from(fields.map { it.first }))
                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                .build()
            return OutputConfig.builder()
                .format(JsonOutputFormat.builder().type(JsonValue.from("json_schema")).schema(schema).build())
                .build()
        }
        const val KIND_AND_TAG = "Set kind to \"movie\" for a film or TV show on disc, \"book\" for a book, " +
            "\"music\" for a music album or single (CD, vinyl, cassette), \"game\" for a video game, " +
            "otherwise \"other\". For other items, set tag to a short plural name for what sort of thing it is " +
            "(for example Tools, Board games, Furniture), using one of the user's existing tags when one fits; " +
            "for movies, books, music and games leave tag empty. Give your best guess, but set sure to false if it could " +
            "reasonably be more than one kind, so the user checks it."
    }
}
