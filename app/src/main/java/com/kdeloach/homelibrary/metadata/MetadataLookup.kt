package com.kdeloach.homelibrary.metadata

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder

sealed interface MetadataResult {
    data class Found(
        val title: String,
        val year: Int?,
        val coverUrl: String?,
        val tmdbId: Long?,
        val tmdbType: String?,
    ) : MetadataResult

    data class NotFound(val message: String) : MetadataResult
    data class Error(val message: String) : MetadataResult
}

interface MetadataLookup {
    /** Finds a title and cover for a product barcode. */
    suspend fun lookup(barcode: String, tmdbKey: String): MetadataResult

    /** Returns null if the TMDB key works, otherwise a reason it doesn't. */
    suspend fun checkTmdbKey(tmdbKey: String): String?
}

/**
 * Barcode -> product name via UPCitemdb's free tier (no key, ~100 lookups/day),
 * then product name -> title and poster via TMDB search.
 */
class OnlineMetadataLookup(private val http: HttpGet = UrlConnectionHttpGet) : MetadataLookup {

    override suspend fun lookup(barcode: String, tmdbKey: String): MetadataResult {
        if (!barcode.matches(Regex("""\d{8,14}"""))) {
            return MetadataResult.NotFound("Only product barcodes (UPC/EAN) can be looked up.")
        }
        val productName = try {
            when (val upc = findProductName(barcode)) {
                is UpcOutcome.Name -> upc.name
                is UpcOutcome.Failed -> return upc.result
            }
        } catch (e: Exception) {
            return MetadataResult.Error("Couldn't reach the barcode database: ${e.describe()}")
        }

        val clean = cleanProductTitle(productName)
        return try {
            searchTmdb(clean, tmdbKey)
        } catch (e: Exception) {
            MetadataResult.Error("Couldn't reach TMDB: ${e.describe()}")
        }
    }

    override suspend fun checkTmdbKey(tmdbKey: String): String? {
        if (tmdbKey.isBlank()) return "Enter a key first."
        return try {
            val response = tmdbGet("$TMDB_API/authentication", tmdbKey)
            when (response.code) {
                in 200..299 -> null
                401 -> "TMDB rejected this key."
                else -> "TMDB returned an error (HTTP ${response.code})."
            }
        } catch (e: Exception) {
            "Couldn't reach TMDB: ${e.describe()}"
        }
    }

    private sealed interface UpcOutcome {
        data class Name(val name: String) : UpcOutcome
        data class Failed(val result: MetadataResult) : UpcOutcome
    }

    private suspend fun findProductName(barcode: String): UpcOutcome {
        val response = http.get("$UPCITEMDB_LOOKUP?upc=$barcode", emptyMap())
        val notFound = UpcOutcome.Failed(MetadataResult.NotFound("This barcode isn't in the barcode database."))
        return when (response.code) {
            in 200..299 -> {
                val name = json.decodeFromString<UpcResponse>(response.body)
                    .items.firstNotNullOfOrNull { it.title?.takeIf(String::isNotBlank) }
                if (name != null) UpcOutcome.Name(name) else notFound
            }
            400, 404 -> notFound
            429 -> UpcOutcome.Failed(
                MetadataResult.Error("Daily barcode lookup limit reached. Try again tomorrow."),
            )
            else -> UpcOutcome.Failed(
                MetadataResult.Error("Barcode database returned an error (HTTP ${response.code})."),
            )
        }
    }

    private suspend fun searchTmdb(clean: CleanTitle, tmdbKey: String): MetadataResult {
        val query = URLEncoder.encode(clean.title, "UTF-8")
        val response = tmdbGet("$TMDB_API/search/multi?query=$query&include_adult=false&page=1", tmdbKey)
        when (response.code) {
            in 200..299 -> Unit
            401 -> return MetadataResult.Error("TMDB rejected your key. Check it in Settings.")
            else -> return MetadataResult.Error("TMDB returned an error (HTTP ${response.code}).")
        }

        val candidates = json.decodeFromString<TmdbSearchResponse>(response.body)
            .results.filter { it.mediaType == "movie" || it.mediaType == "tv" }
        val match = candidates.firstOrNull { clean.year != null && it.year == clean.year }
            ?: candidates.firstOrNull()
            // No TMDB match: still keep the product name as the title.
            ?: return MetadataResult.Found(clean.title, clean.year, null, null, null)

        return MetadataResult.Found(
            title = match.displayTitle ?: clean.title,
            year = match.year ?: clean.year,
            coverUrl = match.posterPath?.let { "$TMDB_IMAGES$it" },
            tmdbId = match.id,
            tmdbType = match.mediaType,
        )
    }

    private suspend fun tmdbGet(url: String, tmdbKey: String): HttpResponse {
        val key = tmdbKey.trim()
        // v4 "API Read Access Token" is a JWT sent as a bearer token; v3 "API Key" is a query parameter.
        return if (key.startsWith("eyJ")) {
            http.get(url, mapOf("Authorization" to "Bearer $key"))
        } else {
            val separator = if ('?' in url) '&' else '?'
            http.get("$url${separator}api_key=${URLEncoder.encode(key, "UTF-8")}", emptyMap())
        }
    }

    private fun Exception.describe(): String = localizedMessage ?: this::class.simpleName.orEmpty()

    private companion object {
        const val UPCITEMDB_LOOKUP = "https://api.upcitemdb.com/prod/trial/lookup"
        const val TMDB_API = "https://api.themoviedb.org/3"
        const val TMDB_IMAGES = "https://image.tmdb.org/t/p/w342"
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    }
}

@Serializable
internal data class UpcResponse(val items: List<UpcItem> = emptyList())

@Serializable
internal data class UpcItem(val title: String? = null)

@Serializable
internal data class TmdbSearchResponse(val results: List<TmdbResult> = emptyList())

@Serializable
internal data class TmdbResult(
    val id: Long,
    @SerialName("media_type") val mediaType: String? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
) {
    val displayTitle: String? get() = title ?: name
    val year: Int? get() = (releaseDate ?: firstAirDate)?.take(4)?.toIntOrNull()
}
