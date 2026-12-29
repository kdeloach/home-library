package com.kdeloach.homelibrary.metadata

import com.kdeloach.homelibrary.data.Details
import com.kdeloach.homelibrary.debug.DebugLog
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
        /** Book author(s), when known. */
        val author: String? = null,
        /** Other covers to try, in order, if [coverUrl] can't be saved. */
        val moreCoverUrls: List<String> = emptyList(),
        /** The barcode database's category for the product, e.g. "Media > DVDs & Videos". */
        val productCategory: String? = null,
        /** Director, cast, genres, publisher and so on, when the catalog has them. */
        val details: Details? = null,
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

    /** Director, cast, genres and so on for a TMDB title; null if TMDB can't be reached. */
    suspend fun tmdbDetails(tmdbId: Long, tmdbType: String, tmdbKey: String): Details?

    /** All TMDB posters for a title. */
    suspend fun postersFor(tmdbId: Long, tmdbType: String, tmdbKey: String): ArtworkResult

    /** Finds a book by ISBN on Open Library, then Google Books, then the barcode database. */
    suspend fun lookupBook(isbn: String): MetadataResult

    /** Finds a product's name and photos in the barcode database. */
    suspend fun lookupProduct(barcode: String): MetadataResult

    /**
     * Covers of every edition of the book with this ISBN, on Open Library and Google Books.
     * Without a usable ISBN (books added from a photo, samples) or covers for it, searches
     * by [title] and [author] instead.
     */
    suspend fun bookCoversFor(isbn: String, title: String? = null, author: String? = null): ArtworkResult

    /** Product photos for [barcode] (repeats the barcode lookup, which has a daily limit). */
    suspend fun boxArtFor(barcode: String): ArtworkResult

    /** Finds a book by title (and author), for items added from a photo. */
    suspend fun searchBook(query: String): MetadataResult

    /** Finds an album by its barcode on MusicBrainz, with its cover from the Cover Art Archive. */
    suspend fun lookupMusic(barcode: String): MetadataResult = MetadataResult.NotFound("Music lookup isn't available.")

    /** Finds an album by [title] (and [artist]) on MusicBrainz. */
    suspend fun searchMusic(title: String, artist: String?): MetadataResult =
        MetadataResult.NotFound("Music lookup isn't available.")

    /** Covers of the albums matching [title] (and [artist]), from the Cover Art Archive. */
    suspend fun musicCoversFor(title: String, artist: String?): ArtworkResult = ArtworkResult.Found(emptyList())

    /** Finds a video game by [title] on RAWG (needs [rawgKey]). */
    suspend fun searchGame(title: String, rawgKey: String): MetadataResult =
        MetadataResult.NotFound("Game lookup isn't available.")

    /** Pictures of the games matching [title] on RAWG. */
    suspend fun gameArtFor(title: String, rawgKey: String): ArtworkResult = ArtworkResult.Found(emptyList())

    /** Returns null if the RAWG key works, otherwise a reason it doesn't. */
    suspend fun checkRawgKey(rawgKey: String): String? = null
}

/**
 * Barcode -> product name via UPCitemdb's free tier (no key, ~100 lookups/day),
 * then product name -> title and poster via TMDB search.
 */
class OnlineMetadataLookup(
    private val http: HttpGet = UrlConnectionHttpGet,
    /** Which open databases to try when UPCitemdb doesn't know a barcode (read on every lookup). */
    private val productSources: () -> ProductSources = { ProductSources() },
) : MetadataLookup {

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

    override suspend fun tmdbDetails(tmdbId: Long, tmdbType: String, tmdbKey: String): Details? {
        if (tmdbType != "movie" && tmdbType != "tv") return null
        return try {
            val response = tmdbGet("$TMDB_API/$tmdbType/$tmdbId?append_to_response=credits", tmdbKey)
            if (response.code !in 200..299) {
                DebugLog.d("TMDB details returned HTTP ${response.code}")
                return null
            }
            val title = json.decodeFromString<TmdbDetails>(response.body)
            val directors = if (tmdbType == "tv") {
                title.createdBy.map { it.name }
            } else {
                title.credits?.crew.orEmpty().filter { it.job == "Director" }.map { it.name }
            }
            Details(
                director = directors.joinNames(),
                cast = title.credits?.cast.orEmpty().sortedBy { it.order }.take(CAST_SIZE).map { it.name }.joinNames(),
                genres = title.genres.map { it.name }.joinNames(),
                overview = title.overview?.trim()?.ifBlank { null },
                runtimeMinutes = (title.runtime ?: title.episodeRunTime.firstOrNull())?.takeIf { it > 0 },
            ).orNull()
        } catch (e: Exception) {
            DebugLog.e("Couldn't get TMDB details", e)
            null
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

    override suspend fun lookupBook(isbn: String): MetadataResult {
        val clean = cleanIsbn(isbn)
        val openLibrary = try {
            findOnOpenLibrary(clean)
        } catch (e: Exception) {
            MetadataResult.Error("Couldn't reach Open Library: ${e.describe()}")
        }
        // Google Books fills in books Open Library lacks, and is a second source of covers.
        val google = searchGoogleBooks("isbn:$clean")
        if (openLibrary is MetadataResult.Found) {
            return withBackupCover(openLibrary, google as? MetadataResult.Found)
        }
        if (google is MetadataResult.Found) return google
        // Not in either catalog (or they're down): try the barcode database.
        return when (val product = lookupProduct(isbn)) {
            is MetadataResult.Found -> {
                val title = cleanProductTitle(product.title)
                product.copy(title = title.title, year = title.year, query = title.title)
            }
            is MetadataResult.NotFound -> openLibrary as? MetadataResult.Error
                ?: MetadataResult.NotFound("This book isn't on Open Library, Google Books or in the barcode database.")
            is MetadataResult.Error -> product
        }
    }

    /** [primary], with [backup]'s cover to try if its own is missing or blank, and its details filling gaps. */
    private fun withBackupCover(primary: MetadataResult.Found, backup: MetadataResult.Found?): MetadataResult.Found {
        if (backup == null) return primary
        val merged = primary.copy(
            author = primary.author ?: backup.author,
            details = primary.details?.orElse(backup.details) ?: backup.details,
        )
        val backupCover = backup.coverUrl ?: return merged
        return if (primary.coverUrl == null) {
            merged.copy(coverUrl = backupCover)
        } else {
            merged.copy(moreCoverUrls = primary.moreCoverUrls + backupCover)
        }
    }

    override suspend fun lookupProduct(barcode: String): MetadataResult {
        if (!barcode.matches(Regex("""\d{8,14}"""))) {
            return MetadataResult.NotFound("Only product barcodes (UPC/EAN) can be looked up.")
        }
        return try {
            when (val upc = findProductName(barcode)) {
                is UpcOutcome.Name -> MetadataResult.Found(
                    title = upc.name.trim(),
                    year = null,
                    coverUrl = null,
                    tmdbId = null,
                    tmdbType = null,
                    query = upc.name.trim(),
                    boxArtUrls = upc.images,
                    productCategory = upc.category,
                )
                is UpcOutcome.Failed -> upc.result
            }
        } catch (e: Exception) {
            MetadataResult.Error("Couldn't reach the barcode database: ${e.describe()}")
        }
    }

    override suspend fun bookCoversFor(isbn: String, title: String?, author: String?): ArtworkResult {
        val clean = cleanIsbn(isbn)
        val byIsbn = if (clean.length == 10 || clean.length == 13) coversForIsbn(clean) else null
        if (byIsbn is ArtworkResult.Found && byIsbn.urls.isNotEmpty()) return byIsbn
        if (title.isNullOrBlank()) return byIsbn ?: ArtworkResult.Error("No covers found for this book.")
        return when (val byTitle = coversForTitle(title.trim(), author?.trim()?.ifBlank { null })) {
            is ArtworkResult.Found -> byTitle
            // Prefer the ISBN lookup's message (e.g. a network error) when it had one.
            is ArtworkResult.Error -> byIsbn ?: byTitle
        }
    }

    private suspend fun coversForIsbn(clean: String): ArtworkResult {
        val openLibrary = openLibraryEditionCovers(clean)
        val google = (searchGoogleBooks("isbn:$clean") as? MetadataResult.Found)?.coverUrl
        return when {
            openLibrary is ArtworkResult.Found -> ArtworkResult.Found((openLibrary.urls + listOfNotNull(google)).distinct())
            google != null -> ArtworkResult.Found(listOf(google))
            else -> openLibrary
        }
    }

    /** Covers of the books Open Library and Google Books find for [title] (and [author]): each match's, then its other editions'. */
    private suspend fun coversForTitle(title: String, author: String?): ArtworkResult {
        val olQuery = "title=${URLEncoder.encode(title, "UTF-8")}" +
            (author?.let { "&author=${URLEncoder.encode(it, "UTF-8")}" } ?: "")
        val openLibrary = try {
            val response = http.get(
                "$OPEN_LIBRARY/search.json?$olQuery&limit=$TITLE_COVER_MATCHES&fields=key,cover_i",
                OPEN_LIBRARY_HEADERS,
            )
            if (response.code !in 200..299) {
                DebugLog.d("Open Library search returned HTTP ${response.code}")
                emptyList()
            } else {
                val docs = json.decodeFromString<OlSearch>(response.body).docs
                val ids = docs.mapNotNull { it.coverId }.toMutableList()
                // The best match's other editions.
                docs.firstOrNull()?.key?.takeIf { it.startsWith("/works/") }?.let { work ->
                    val editions = http.get("$OPEN_LIBRARY$work/editions.json?limit=100", OPEN_LIBRARY_HEADERS)
                    if (editions.code in 200..299) {
                        json.decodeFromString<OlEditions>(editions.body).entries.forEach { ids += it.covers }
                    }
                }
                ids.filter { it > 0 }.distinct().map(::openLibraryCover)
            }
        } catch (e: Exception) {
            DebugLog.e("Couldn't search Open Library for covers", e)
            emptyList()
        }
        val google = googleBooksCovers("intitle:$title" + (author?.let { " inauthor:$it" } ?: ""))
        val urls = (openLibrary + google).distinct()
        return if (urls.isEmpty()) ArtworkResult.Error("No covers found for this book.") else ArtworkResult.Found(urls)
    }

    /** Cover images of the first few Google Books results for [query]; none on errors. */
    private suspend fun googleBooksCovers(query: String): List<String> = try {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val response = http.get("$GOOGLE_BOOKS?q=$encoded&maxResults=$TITLE_COVER_MATCHES&printType=books", emptyMap())
        if (response.code !in 200..299) {
            emptyList()
        } else {
            json.decodeFromString<GbResponse>(response.body).items
                .mapNotNull { it.volumeInfo?.imageLinks?.let { links -> links.thumbnail ?: links.smallThumbnail } }
                .mapNotNull(::googleBooksCover)
        }
    } catch (e: Exception) {
        DebugLog.e("Couldn't search Google Books for covers", e)
        emptyList()
    }

    private suspend fun openLibraryEditionCovers(isbn: String): ArtworkResult = try {
        val edition = http.get("$OPEN_LIBRARY/isbn/$isbn.json", OPEN_LIBRARY_HEADERS)
        when (edition.code) {
            404 -> ArtworkResult.Error("No covers found for this book.")
            !in 200..299 -> ArtworkResult.Error("Open Library returned an error (HTTP ${edition.code}).")
            else -> {
                val book = json.decodeFromString<OlEdition>(edition.body)
                val ids = book.covers.toMutableList()
                book.works.firstOrNull()?.key?.let { work ->
                    val editions = http.get("$OPEN_LIBRARY$work/editions.json?limit=100", OPEN_LIBRARY_HEADERS)
                    if (editions.code in 200..299) {
                        json.decodeFromString<OlEditions>(editions.body).entries.forEach { ids += it.covers }
                    }
                }
                // Open Library uses -1 for "no cover".
                ArtworkResult.Found(ids.filter { it > 0 }.distinct().map(::openLibraryCover))
            }
        }
    } catch (e: Exception) {
        ArtworkResult.Error("Couldn't reach Open Library: ${e.describe()}")
    }

    override suspend fun boxArtFor(barcode: String): ArtworkResult = when (val product = lookupProduct(barcode)) {
        is MetadataResult.Found -> ArtworkResult.Found(product.boxArtUrls)
        is MetadataResult.NotFound -> ArtworkResult.Error(product.message)
        is MetadataResult.Error -> ArtworkResult.Error(product.message)
    }

    override suspend fun searchBook(query: String): MetadataResult {
        val openLibrary = searchOpenLibrary(query)
        if (openLibrary is MetadataResult.Found && openLibrary.coverUrl != null) {
            return withBackupCover(openLibrary, searchGoogleBooks(query) as? MetadataResult.Found)
        }
        val google = searchGoogleBooks(query)
        return when {
            openLibrary is MetadataResult.Found -> withBackupCover(openLibrary, google as? MetadataResult.Found)
            google is MetadataResult.Found -> google.copy(query = query)
            else -> openLibrary
        }
    }

    private suspend fun searchOpenLibrary(query: String): MetadataResult = try {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val response = http.get(
            "$OPEN_LIBRARY/search.json?q=$encoded&limit=1&fields=title,author_name,first_publish_year,cover_i,subject,publisher,number_of_pages_median",
            OPEN_LIBRARY_HEADERS,
        )
        if (response.code !in 200..299) {
            MetadataResult.Error("Open Library returned an error (HTTP ${response.code}).")
        } else {
            val doc = json.decodeFromString<OlSearch>(response.body).docs.firstOrNull { !it.title.isNullOrBlank() }
            if (doc?.title == null) {
                MetadataResult.NotFound("No match on Open Library.")
            } else {
                MetadataResult.Found(
                    title = doc.title,
                    year = doc.firstPublishYear,
                    coverUrl = doc.coverId?.takeIf { it > 0 }?.let(::openLibraryCover),
                    tmdbId = null,
                    tmdbType = null,
                    query = query,
                    author = doc.authorName.joinToString(", ").ifBlank { null },
                    details = Details(
                        genres = doc.subject.take(SUBJECTS_SIZE).joinNames(),
                        publisher = doc.publisher.firstOrNull()?.trim()?.ifBlank { null },
                        pageCount = doc.pages?.takeIf { it > 0 },
                    ).orNull(),
                )
            }
        }
    } catch (e: Exception) {
        MetadataResult.Error("Couldn't reach Open Library: ${e.describe()}")
    }

    /**
     * Searches Google Books (no key needed) with [query], e.g. "isbn:9780441013593".
     * Errors count as not found: it's only ever a fallback.
     */
    private suspend fun searchGoogleBooks(query: String): MetadataResult = try {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val response = http.get("$GOOGLE_BOOKS?q=$encoded&maxResults=1&printType=books", emptyMap())
        val info = if (response.code in 200..299) {
            json.decodeFromString<GbResponse>(response.body).items.firstOrNull()?.volumeInfo
        } else {
            DebugLog.d("Google Books returned HTTP ${response.code}")
            null
        }
        val title = info?.let { listOfNotNull(it.title, it.subtitle).joinToString(": ").ifBlank { null } }
        if (info == null || title == null) {
            MetadataResult.NotFound("Not on Google Books.")
        } else {
            MetadataResult.Found(
                title = title,
                year = info.publishedDate?.take(4)?.toIntOrNull(),
                coverUrl = info.imageLinks?.let { it.thumbnail ?: it.smallThumbnail }?.let(::googleBooksCover),
                tmdbId = null,
                tmdbType = null,
                query = title,
                author = info.authors.joinToString(", ").ifBlank { null },
                details = Details(
                    genres = info.categories.joinNames(),
                    overview = info.description?.trim()?.ifBlank { null },
                    publisher = info.publisher?.trim()?.ifBlank { null },
                    pageCount = info.pageCount?.takeIf { it > 0 },
                ).orNull(),
            )
        }
    } catch (e: Exception) {
        DebugLog.e("Couldn't reach Google Books", e)
        MetadataResult.NotFound("Not on Google Books.")
    }

    private fun cleanIsbn(isbn: String) = isbn.filter { it.isDigit() || it == 'X' }

    override suspend fun lookupMusic(barcode: String): MetadataResult {
        val digits = barcode.filter { it.isDigit() }
        if (digits.length < 8) return MetadataResult.NotFound("Not a music barcode.")
        return musicBrainzRelease("barcode:$digits", barcode)
    }

    override suspend fun searchMusic(title: String, artist: String?): MetadataResult {
        val query = buildString {
            append("release:\"${luceneQuote(title)}\"")
            artist?.takeIf { it.isNotBlank() }?.let { append(" AND artist:\"${luceneQuote(it)}\"") }
        }
        return musicBrainzRelease(query, listOfNotNull(title, artist).joinToString(" "))
    }

    /** The best MusicBrainz release for a search [query], with its cover and genres. */
    private suspend fun musicBrainzRelease(query: String, shownQuery: String): MetadataResult = try {
        val releases = musicBrainzSearch(query, limit = 5)
        val release = releases.firstOrNull { !it.title.isNullOrBlank() }
        if (release?.title == null) {
            MetadataResult.NotFound("No match on MusicBrainz.")
        } else {
            val group = release.releaseGroup?.id
            MetadataResult.Found(
                title = release.title,
                year = release.date?.take(4)?.toIntOrNull(),
                coverUrl = "$COVER_ART_ARCHIVE/release/${release.id}/front-500",
                tmdbId = null,
                tmdbType = null,
                query = shownQuery,
                author = release.artistCredit.joinToString("") { (it.name ?: "") + it.joinphrase }.trim().ifBlank { null },
                // The release may have no art of its own; its release group's front cover is the fallback.
                moreCoverUrls = listOfNotNull(group?.let { "$COVER_ART_ARCHIVE/release-group/$it/front-500" }),
                details = Details(
                    genres = group?.let { musicGenres(it) },
                    publisher = release.labelInfo.mapNotNull { it.label?.name }.joinNames(),
                ).orNull(),
            )
        }
    } catch (e: Exception) {
        MetadataResult.Error("Couldn't reach MusicBrainz: ${e.describe()}")
    }

    private suspend fun musicBrainzSearch(query: String, limit: Int): List<MbRelease> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val response = http.get("$MUSICBRAINZ/release/?query=$encoded&limit=$limit&fmt=json", OPEN_LIBRARY_HEADERS)
        if (response.code !in 200..299) throw java.io.IOException("HTTP ${response.code}")
        return json.decodeFromString<MbReleases>(response.body).releases
    }

    /** A release group's most-voted genres, or null (it's only extra detail). */
    private suspend fun musicGenres(groupId: String): String? = try {
        val response = http.get("$MUSICBRAINZ/release-group/$groupId?inc=genres&fmt=json", OPEN_LIBRARY_HEADERS)
        if (response.code !in 200..299) {
            null
        } else {
            json.decodeFromString<MbGenres>(response.body).genres
                .sortedByDescending { it.count }.take(SUBJECTS_SIZE).map { it.name }.joinNames()
        }
    } catch (e: Exception) {
        DebugLog.e("Couldn't get genres from MusicBrainz", e)
        null
    }

    override suspend fun musicCoversFor(title: String, artist: String?): ArtworkResult = try {
        val query = buildString {
            append("release:\"${luceneQuote(title)}\"")
            artist?.takeIf { it.isNotBlank() }?.let { append(" AND artist:\"${luceneQuote(it)}\"") }
        }
        val groups = musicBrainzSearch(query, limit = TITLE_COVER_MATCHES).mapNotNull { it.releaseGroup?.id }.distinct()
        ArtworkResult.Found(groups.map { "$COVER_ART_ARCHIVE/release-group/$it/front-500" })
    } catch (e: Exception) {
        ArtworkResult.Error("Couldn't reach MusicBrainz: ${e.describe()}")
    }

    override suspend fun searchGame(title: String, rawgKey: String): MetadataResult {
        if (rawgKey.isBlank()) return MetadataResult.NotFound("Add a RAWG key in Settings to look up games.")
        return try {
            val game = rawgSearch(title, rawgKey, size = 5).firstOrNull { !it.name.isNullOrBlank() }
            if (game?.name == null) {
                MetadataResult.NotFound("No match on RAWG.")
            } else {
                val more = rawgDetails(game.id, rawgKey)
                MetadataResult.Found(
                    title = game.name,
                    year = game.released?.take(4)?.toIntOrNull(),
                    coverUrl = game.backgroundImage,
                    tmdbId = null,
                    tmdbType = null,
                    query = title,
                    details = Details(
                        // The developer shows under the title, like a movie's director.
                        director = more?.developers?.mapNotNull { it.name }?.joinNames(),
                        genres = game.genres.mapNotNull { it.name }.joinNames(),
                        overview = more?.description?.trim()?.ifBlank { null },
                        publisher = more?.publishers?.mapNotNull { it.name }?.joinNames(),
                        platforms = game.platforms.orEmpty().mapNotNull { it.platform?.name }.joinNames(),
                    ).orNull(),
                )
            }
        } catch (e: Exception) {
            MetadataResult.Error("Couldn't reach RAWG: ${e.describe()}")
        }
    }

    private suspend fun rawgSearch(title: String, rawgKey: String, size: Int): List<RawgGame> {
        val response = http.get(
            "$RAWG/games?search=${URLEncoder.encode(title.trim(), "UTF-8")}&page_size=$size&key=${URLEncoder.encode(rawgKey.trim(), "UTF-8")}",
            emptyMap(),
        )
        if (response.code !in 200..299) throw java.io.IOException("HTTP ${response.code}")
        return json.decodeFromString<RawgSearch>(response.body).results
    }

    /** A game's description, developers and publishers, or null (it's only extra detail). */
    private suspend fun rawgDetails(id: Long, rawgKey: String): RawgDetails? = try {
        val response = http.get("$RAWG/games/$id?key=${URLEncoder.encode(rawgKey.trim(), "UTF-8")}", emptyMap())
        if (response.code in 200..299) json.decodeFromString<RawgDetails>(response.body) else null
    } catch (e: Exception) {
        DebugLog.e("Couldn't get game details from RAWG", e)
        null
    }

    override suspend fun gameArtFor(title: String, rawgKey: String): ArtworkResult {
        if (rawgKey.isBlank()) return ArtworkResult.Error("Add a RAWG key in Settings to find game pictures.")
        return try {
            ArtworkResult.Found(rawgSearch(title, rawgKey, size = TITLE_COVER_MATCHES).mapNotNull { it.backgroundImage }.distinct())
        } catch (e: Exception) {
            ArtworkResult.Error("Couldn't reach RAWG: ${e.describe()}")
        }
    }

    override suspend fun checkRawgKey(rawgKey: String): String? = try {
        val response = http.get("$RAWG/games?page_size=1&key=${URLEncoder.encode(rawgKey.trim(), "UTF-8")}", emptyMap())
        when (response.code) {
            in 200..299 -> null
            401, 403 -> "RAWG rejected the key."
            else -> "RAWG returned an error (HTTP ${response.code})."
        }
    } catch (e: Exception) {
        "Couldn't reach RAWG: ${e.describe()}"
    }

    /** [text] safe inside a quoted MusicBrainz (Lucene) search term. */
    private fun luceneQuote(text: String) = text.trim().replace("\\", "\\\\").replace("\"", "\\\"")

    private suspend fun findOnOpenLibrary(clean: String): MetadataResult {
        val response = http.get(
            "$OPEN_LIBRARY/api/books?bibkeys=ISBN:$clean&format=json&jscmd=data",
            OPEN_LIBRARY_HEADERS,
        )
        if (response.code !in 200..299) {
            return MetadataResult.Error("Open Library returned an error (HTTP ${response.code}).")
        }
        val book = json.decodeFromString<Map<String, OlBook>>(response.body).values.firstOrNull()
            ?: return MetadataResult.NotFound("This ISBN isn't on Open Library.")
        val title = listOfNotNull(book.title, book.subtitle).joinToString(": ").ifBlank { null }
            ?: return MetadataResult.NotFound("This ISBN isn't on Open Library.")
        return MetadataResult.Found(
            title = title,
            year = book.publishDate?.let { Regex("""(1[5-9]|20)\d\d""").find(it)?.value?.toInt() },
            coverUrl = book.cover?.let { it.large ?: it.medium }?.let(::secureImageUrl)?.let(::noPlaceholder),
            tmdbId = null,
            tmdbType = null,
            query = title,
            author = book.authors.mapNotNull { it.name }.joinToString(", ").ifBlank { null },
            details = Details(
                genres = book.subjects.mapNotNull { it.name }.take(SUBJECTS_SIZE).joinNames(),
                publisher = book.publishers.firstNotNullOfOrNull { it.name?.trim()?.ifBlank { null } },
                pageCount = book.pages?.takeIf { it > 0 },
            ).orNull(),
        )
    }

    private sealed interface UpcOutcome {
        data class Name(val name: String, val images: List<String>, val category: String?) : UpcOutcome
        data class Failed(val result: MetadataResult) : UpcOutcome
    }

    /**
     * UPCitemdb first; when it doesn't know the barcode (or its daily limit is spent),
     * Open Food Facts and Open Products Facts, if switched on in Settings.
     */
    private suspend fun findProductName(barcode: String): UpcOutcome {
        val upc = try {
            findOnUpcItemDb(barcode)
        } catch (e: Exception) {
            UpcOutcome.Failed(MetadataResult.Error("Couldn't reach the barcode database: ${e.describe()}")).also {
                DebugLog.e("UPCitemdb lookup failed", e)
            }
        }
        if (upc is UpcOutcome.Name) return upc
        val sources = productSources()
        val fallbacks = buildList {
            if (sources.openFoodFacts) add(OPEN_FOOD_FACTS)
            if (sources.openProductsFacts) add(OPEN_PRODUCTS_FACTS)
        }
        for (base in fallbacks) {
            val found = try {
                findOnOpenFacts(base, barcode)
            } catch (e: Exception) {
                DebugLog.e("Open Facts lookup failed ($base)", e)
                null
            }
            if (found != null) return found
        }
        return upc
    }

    /** A product on an Open Food Facts-style database (same API for food and other products). */
    private suspend fun findOnOpenFacts(base: String, barcode: String): UpcOutcome.Name? {
        val response = http.get("$base/api/v2/product/$barcode.json?fields=$OPEN_FACTS_FIELDS", OPEN_LIBRARY_HEADERS)
        if (response.code !in 200..299) return null
        val result = json.decodeFromString<OpenFactsResponse>(response.body)
        val product = result.product?.takeIf { result.status == 1 } ?: return null
        val name = listOf(product.productName, product.productNameEn, product.genericName)
            .firstOrNull { !it.isNullOrBlank() }?.trim() ?: return null
        val brand = product.brands?.split(',')?.firstOrNull()?.trim()?.ifBlank { null }
        val title = if (brand == null || name.contains(brand, ignoreCase = true)) name else "$brand $name"
        return UpcOutcome.Name(
            title,
            listOfNotNull(product.imageFrontUrl, product.imageUrl).mapNotNull(::secureImageUrl).distinct(),
            product.categories?.split(',')?.lastOrNull()?.trim()?.ifBlank { null },
        )
    }

    private suspend fun findOnUpcItemDb(barcode: String): UpcOutcome {
        val response = http.get("$UPCITEMDB_LOOKUP?upc=$barcode", emptyMap())
        val notFound = UpcOutcome.Failed(MetadataResult.NotFound("This barcode isn't in the barcode database."))
        return when (response.code) {
            in 200..299 -> {
                val product = json.decodeFromString<UpcResponse>(response.body)
                    .items.firstOrNull { !it.title.isNullOrBlank() }
                if (product?.title != null) {
                    UpcOutcome.Name(
                        product.title,
                        product.images.mapNotNull(::secureImageUrl).distinct(),
                        product.category?.trim()?.ifBlank { null },
                    )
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
            details = tmdbDetails(match.tmdbId, match.tmdbType, tmdbKey),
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

    /** Names joined with ", ", without blanks or repeats; null if none. */
    private fun List<String>.joinNames(): String? =
        map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ").ifBlank { null }

    private fun Exception.describe(): String = localizedMessage ?: this::class.simpleName.orEmpty()

    private companion object {
        const val UPCITEMDB_LOOKUP = "https://api.upcitemdb.com/prod/trial/lookup"
        const val TMDB_API = "https://api.themoviedb.org/3"
        const val TMDB_IMAGES = "https://image.tmdb.org/t/p/w342"
        const val OPEN_LIBRARY = "https://openlibrary.org"
        const val GOOGLE_BOOKS = "https://www.googleapis.com/books/v1/volumes"
        const val MUSICBRAINZ = "https://musicbrainz.org/ws/2"
        const val COVER_ART_ARCHIVE = "https://coverartarchive.org"
        const val RAWG = "https://api.rawg.io/api"
        const val CAST_SIZE = 10
        const val SUBJECTS_SIZE = 8
        /** How many title-search matches to take covers from. */
        const val TITLE_COVER_MATCHES = 10

        // Open Library asks apps to identify themselves.
        const val OPEN_FOOD_FACTS = "https://world.openfoodfacts.org"
        const val OPEN_PRODUCTS_FACTS = "https://world.openproductsfacts.org"
        const val OPEN_FACTS_FIELDS = "product_name,product_name_en,generic_name,brands,image_front_url,image_url,categories"
        val OPEN_LIBRARY_HEADERS = mapOf("User-Agent" to "HomeLibrary/1.0 (Android app)")
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    }
}

/** Open databases tried when UPCitemdb doesn't know a barcode. */
data class ProductSources(val openFoodFacts: Boolean = true, val openProductsFacts: Boolean = true)

@Serializable
internal data class OpenFactsResponse(val status: Int = 0, val product: OpenFactsProduct? = null)

@Serializable
internal data class OpenFactsProduct(
    @SerialName("product_name") val productName: String? = null,
    @SerialName("product_name_en") val productNameEn: String? = null,
    @SerialName("generic_name") val genericName: String? = null,
    val brands: String? = null,
    @SerialName("image_front_url") val imageFrontUrl: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    val categories: String? = null,
)

@Serializable
internal data class UpcResponse(val items: List<UpcItem> = emptyList())

@Serializable
internal data class UpcItem(
    val title: String? = null,
    val images: List<String> = emptyList(),
    val category: String? = null,
)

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

internal fun openLibraryCover(id: Long) = "https://covers.openlibrary.org/b/id/$id-L.jpg?default=false"

/** Asks Open Library for a 404 instead of a blank placeholder when it has no image. */
internal fun noPlaceholder(url: String): String =
    if ("covers.openlibrary.org" in url && "default=" !in url) url + (if ('?' in url) "&" else "?") + "default=false" else url

/** A Google Books thumbnail link, over https, without the page-curl effect and larger. */
internal fun googleBooksCover(url: String): String? =
    secureImageUrl(url)?.replace("&edge=curl", "")?.let { if ("fife=" in it) it else "$it&fife=w800" }

@Serializable
internal data class GbResponse(val items: List<GbVolume> = emptyList())

@Serializable
internal data class GbVolume(val volumeInfo: GbInfo? = null)

@Serializable
internal data class GbInfo(
    val title: String? = null,
    val subtitle: String? = null,
    val authors: List<String> = emptyList(),
    val publishedDate: String? = null,
    val imageLinks: GbImages? = null,
    val publisher: String? = null,
    val description: String? = null,
    val pageCount: Int? = null,
    val categories: List<String> = emptyList(),
)

@Serializable
internal data class GbImages(val thumbnail: String? = null, val smallThumbnail: String? = null)

@Serializable
internal data class OlBook(
    val title: String? = null,
    val subtitle: String? = null,
    val authors: List<OlName> = emptyList(),
    @SerialName("publish_date") val publishDate: String? = null,
    val cover: OlCover? = null,
    val publishers: List<OlName> = emptyList(),
    val subjects: List<OlName> = emptyList(),
    @SerialName("number_of_pages") val pages: Int? = null,
)

/** An Open Library author, publisher or subject. */
@Serializable
internal data class OlName(val name: String? = null)

@Serializable
internal data class OlCover(val medium: String? = null, val large: String? = null)

@Serializable
internal data class OlEdition(val covers: List<Long> = emptyList(), val works: List<OlKey> = emptyList())

@Serializable
internal data class OlKey(val key: String)

@Serializable
internal data class OlEditions(val entries: List<OlEdition> = emptyList())

@Serializable
internal data class OlSearch(val docs: List<OlDoc> = emptyList())

@Serializable
internal data class OlDoc(
    /** The work, e.g. "/works/OL45804W". */
    val key: String? = null,
    val title: String? = null,
    @SerialName("author_name") val authorName: List<String> = emptyList(),
    @SerialName("first_publish_year") val firstPublishYear: Int? = null,
    @SerialName("cover_i") val coverId: Long? = null,
    val subject: List<String> = emptyList(),
    val publisher: List<String> = emptyList(),
    @SerialName("number_of_pages_median") val pages: Int? = null,
)

@Serializable
internal data class TmdbDetails(
    val overview: String? = null,
    val genres: List<TmdbName> = emptyList(),
    val runtime: Int? = null,
    @SerialName("episode_run_time") val episodeRunTime: List<Int> = emptyList(),
    @SerialName("created_by") val createdBy: List<TmdbName> = emptyList(),
    val credits: TmdbCredits? = null,
)

@Serializable
internal data class TmdbName(val name: String = "")

@Serializable
internal data class TmdbCredits(val cast: List<TmdbCast> = emptyList(), val crew: List<TmdbCrew> = emptyList())

@Serializable
internal data class TmdbCast(val name: String = "", val order: Int = Int.MAX_VALUE)

@Serializable
internal data class TmdbCrew(val name: String = "", val job: String? = null)

@Serializable
internal data class MbReleases(val releases: List<MbRelease> = emptyList())

@Serializable
internal data class MbRelease(
    val id: String,
    val title: String? = null,
    val date: String? = null,
    @SerialName("artist-credit") val artistCredit: List<MbCredit> = emptyList(),
    @SerialName("release-group") val releaseGroup: MbGroup? = null,
    @SerialName("label-info") val labelInfo: List<MbLabelInfo> = emptyList(),
)

@Serializable
internal data class MbCredit(val name: String? = null, val joinphrase: String = "")

@Serializable
internal data class MbGroup(val id: String? = null)

@Serializable
internal data class MbLabelInfo(val label: MbLabel? = null)

@Serializable
internal data class MbLabel(val name: String? = null)

@Serializable
internal data class MbGenres(val genres: List<MbGenre> = emptyList())

@Serializable
internal data class MbGenre(val name: String, val count: Int = 0)

@Serializable
internal data class RawgSearch(val results: List<RawgGame> = emptyList())

@Serializable
internal data class RawgGame(
    val id: Long,
    val name: String? = null,
    val released: String? = null,
    @SerialName("background_image") val backgroundImage: String? = null,
    val platforms: List<RawgPlatformEntry>? = null,
    val genres: List<RawgNamed> = emptyList(),
)

@Serializable
internal data class RawgPlatformEntry(val platform: RawgNamed? = null)

@Serializable
internal data class RawgNamed(val name: String? = null)

@Serializable
internal data class RawgDetails(
    @SerialName("description_raw") val description: String? = null,
    val developers: List<RawgNamed> = emptyList(),
    val publishers: List<RawgNamed> = emptyList(),
)
