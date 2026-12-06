package com.kdeloach.homelibrary.metadata

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder

/** A movie or TV show on TMDB. */
data class TmdbMatch(
    val tmdbId: Long,
    /** "movie" or "tv". */
    val tmdbType: String,
    val title: String,
    val year: Int?,
    val posterUrl: String?,
)

sealed interface MetadataResult {
    data class Found(
        val title: String,
        val year: Int?,
        val coverUrl: String?,
        val tmdbId: Long?,
        val tmdbType: String?,
        /** The title that was searched on TMDB. */
        val query: String,
        /** All TMDB results for [query], in TMDB's order, for picking a different match. */
        val alternatives: List<TmdbMatch> = emptyList(),
        /** Retail product photos (e.g. the Blu-ray case) from the barcode database, best first. */
        val boxArtUrls: List<String> = emptyList(),
    ) : MetadataResult

    data class NotFound(val message: String) : MetadataResult
    data class Error(val message: String) : MetadataResult
}

sealed interface TmdbSearchResult {
    data class Matches(val matches: List<TmdbMatch>) : TmdbSearchResult
    data class Error(val message: String) : TmdbSearchResult
}

/** Candidate artwork images, or why they couldn't be listed. */
sealed interface ArtworkResult {
    data class Found(val urls: List<String>) : ArtworkResult
    data class Error(val message: String) : ArtworkResult
}

interface MetadataLookup {
    /** Finds a title and cover for a product barcode. */
    suspend fun lookup(barcode: String, tmdbKey: String): MetadataResult

    /** Finds TMDB metadata for a known [title], preferring a result from [year]. */
    suspend fun lookupTitle(title: String, year: Int?, tmdbKey: String): MetadataResult

    /** Searches TMDB for movies and TV shows matching [query]. */
    suspend fun searchTmdb(query: String, tmdbKey: String): TmdbSearchResult

    /** Returns null if the TMDB key works, otherwise a reason it doesn't. */
    suspend fun checkTmdbKey(tmdbKey: String): String?

    /** Retail box art images for [barcode] (repeats the barcode lookup, which has a daily limit). */
    suspend fun boxArtFor(barcode: String): ArtworkResult

    /** All TMDB posters for a title. */
    suspend fun postersFor(tmdbId: Long, tmdbType: String, tmdbKey: String): ArtworkResult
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
        val product = try {
            when (val upc = findProductName(barcode)) {
                is UpcOutcome.Name -> upc
                is UpcOutcome.Failed -> return upc.result
            }
        } catch (e: Exception) {
            return MetadataResult.Error("Couldn't reach the barcode database: ${e.describe()}")
        }

        val clean = cleanProductTitle(product.name)
        return try {
            when (val result = matchOnTmdb(clean, tmdbKey)) {
                is MetadataResult.Found -> result.copy(boxArtUrls = product.images)
                else -> result
            }
        } catch (e: Exception) {
            MetadataResult.Error("Couldn't reach TMDB: ${e.describe()}")
        }
    }

    override suspend fun lookupTitle(title: String, year: Int?, tmdbKey: String): MetadataResult = try {
        matchOnTmdb(CleanTitle(title, year), tmdbKey)
    } catch (e: Exception) {
        MetadataResult.Error("Couldn't reach TMDB: ${e.describe()}")
    }

    override suspend fun searchTmdb(query: String, tmdbKey: String): TmdbSearchResult = try {
        searchTmdbMatches(query, tmdbKey)
    } catch (e: Exception) {
        TmdbSearchResult.Error("Couldn't reach TMDB: ${e.describe()}")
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

    override suspend fun boxArtFor(barcode: String): ArtworkResult {
        if (!barcode.matches(Regex("""\d{8,14}"""))) {
            return ArtworkResult.Error("Only product barcodes (UPC/EAN) have box art.")
        }
        return try {
            when (val upc = findProductName(barcode)) {
                is UpcOutcome.Name -> ArtworkResult.Found(upc.images)
                is UpcOutcome.Failed -> ArtworkResult.Error(
                    when (val r = upc.result) {
                        is MetadataResult.NotFound -> r.message
                        is MetadataResult.Error -> r.message
                        is MetadataResult.Found -> "No box art found."
                    },
                )
            }
        } catch (e: Exception) {
            ArtworkResult.Error("Couldn't reach the barcode database: ${e.describe()}")
        }
    }

    override suspend fun postersFor(tmdbId: Long, tmdbType: String, tmdbKey: String): ArtworkResult {
        if (tmdbType != "movie" && tmdbType != "tv") return ArtworkResult.Error("No TMDB title to get posters for.")
        return try {
            // Posters in English plus ones with no text, the usual pick for a collection.
            val response = tmdbGet("$TMDB_API/$tmdbType/$tmdbId/images?include_image_language=en,null", tmdbKey)
            when (response.code) {
                in 200..299 -> ArtworkResult.Found(
                    json.decodeFromString<TmdbImagesResponse>(response.body).posters
                        .map { "$TMDB_IMAGES${it.filePath}" }
                        .distinct(),
                )
                401 -> ArtworkResult.Error("TMDB rejected your key. Check it in Settings.")
                else -> ArtworkResult.Error("TMDB returned an error (HTTP ${response.code}).")
            }
        } catch (e: Exception) {
            ArtworkResult.Error("Couldn't reach TMDB: ${e.describe()}")
        }
    }

    private sealed interface UpcOutcome {
        data class Name(val name: String, val images: List<String>) : UpcOutcome
        data class Failed(val result: MetadataResult) : UpcOutcome
    }

    private suspend fun findProductName(barcode: String): UpcOutcome {
        val response = http.get("$UPCITEMDB_LOOKUP?upc=$barcode", emptyMap())
        val notFound = UpcOutcome.Failed(MetadataResult.NotFound("This barcode isn't in the barcode database."))
        return when (response.code) {
            in 200..299 -> {
                val product = json.decodeFromString<UpcResponse>(response.body)
                    .items.firstOrNull { !it.title.isNullOrBlank() }
                if (product?.title != null) {
                    UpcOutcome.Name(product.title, product.images.mapNotNull(::secureImageUrl).distinct())
                } else {
                    notFound
                }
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

    private suspend fun matchOnTmdb(clean: CleanTitle, tmdbKey: String): MetadataResult {
        val candidates = when (val search = searchTmdbMatches(clean.title, tmdbKey)) {
            is TmdbSearchResult.Matches -> search.matches
            is TmdbSearchResult.Error -> return MetadataResult.Error(search.message)
        }
        // Prefer a result from the year on the packaging, else TMDB's top result.
        val match = candidates.firstOrNull { clean.year != null && it.year == clean.year }
            ?: candidates.firstOrNull()
            // No TMDB match: still keep the product name as the title.
            ?: return MetadataResult.Found(clean.title, clean.year, null, null, null, query = clean.title)

        return MetadataResult.Found(
            title = match.title,
            year = match.year ?: clean.year,
            coverUrl = match.posterUrl,
            tmdbId = match.tmdbId,
            tmdbType = match.tmdbType,
            query = clean.title,
            alternatives = candidates,
        )
    }

    private suspend fun searchTmdbMatches(query: String, tmdbKey: String): TmdbSearchResult {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val response = tmdbGet("$TMDB_API/search/multi?query=$encoded&include_adult=false&page=1", tmdbKey)
        return when (response.code) {
            in 200..299 -> TmdbSearchResult.Matches(
                json.decodeFromString<TmdbSearchResponse>(response.body).results.mapNotNull { result ->
                    val type = result.mediaType?.takeIf { it == "movie" || it == "tv" } ?: return@mapNotNull null
                    TmdbMatch(
                        tmdbId = result.id,
                        tmdbType = type,
                        title = result.displayTitle ?: return@mapNotNull null,
                        year = result.year,
                        posterUrl = result.posterPath?.let { "$TMDB_IMAGES$it" },
                    )
                },
            )
            401 -> TmdbSearchResult.Error("TMDB rejected your key. Check it in Settings.")
            else -> TmdbSearchResult.Error("TMDB returned an error (HTTP ${response.code}).")
        }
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
internal data class UpcItem(val title: String? = null, val images: List<String> = emptyList())

/** Android blocks plain-http downloads, so try retail image links over https. */
internal fun secureImageUrl(url: String): String? {
    val trimmed = url.trim()
    return when {
        trimmed.startsWith("https://") -> trimmed
        trimmed.startsWith("http://") -> "https://" + trimmed.removePrefix("http://")
        else -> null
    }
}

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

@Serializable
internal data class TmdbImagesResponse(val posters: List<TmdbImage> = emptyList())

@Serializable
internal data class TmdbImage(@SerialName("file_path") val filePath: String)
