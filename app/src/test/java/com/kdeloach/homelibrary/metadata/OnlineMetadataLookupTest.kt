package com.kdeloach.homelibrary.metadata

import com.kdeloach.homelibrary.data.Details
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeHttp(private val routes: (String) -> HttpResponse) : HttpGet {
    val requests = mutableListOf<Pair<String, Map<String, String>>>()
    override suspend fun get(url: String, headers: Map<String, String>): HttpResponse {
        requests += url to headers
        return routes(url)
    }
}

class OnlineMetadataLookupTest {
    private val upcFound = HttpResponse(
        200,
        """{"code":"OK","total":1,"offset":0,"items":[{"ean":"0883929140855","title":"The Matrix (1999) [Blu-ray]","upc":"883929140855","brand":"Warner","images":["http://shop.example/case.jpg","https://other.example/case.jpg","ftp://x/y.jpg"]}]}""",
    )
    private val tmdbFound = HttpResponse(
        200,
        """{"page":1,"results":[
            {"id":1,"media_type":"person","name":"Someone"},
            {"id":604,"media_type":"movie","title":"The Matrix Reloaded","release_date":"2003-05-15","poster_path":"/r.jpg"},
            {"id":603,"media_type":"movie","title":"The Matrix","release_date":"1999-03-31","poster_path":"/m.jpg","vote_average":8.2}
        ],"total_pages":1,"total_results":3}""",
    )

    private val matrixDetails = HttpResponse(
        200,
        """{"id":603,"title":"The Matrix","overview":"A hacker learns the truth.","runtime":136,
            "genres":[{"id":28,"name":"Action"},{"id":878,"name":"Science Fiction"}],
            "credits":{"cast":[{"name":"Carrie-Anne Moss","order":2},{"name":"Keanu Reeves","order":0},
                {"name":"Laurence Fishburne","order":1}],
              "crew":[{"name":"Lana Wachowski","job":"Director"},{"name":"Joel Silver","job":"Producer"},
                {"name":"Lilly Wachowski","job":"Director"}]}}""",
    )
    private val matrixInfo = Details(
        director = "Lana Wachowski, Lilly Wachowski",
        cast = "Keanu Reeves, Laurence Fishburne, Carrie-Anne Moss",
        genres = "Action, Science Fiction",
        overview = "A hacker learns the truth.",
        runtimeMinutes = 136,
    )

    private fun lookupWith(upc: HttpResponse, tmdb: HttpResponse = tmdbFound): Pair<OnlineMetadataLookup, FakeHttp> {
        val http = FakeHttp { url ->
            when {
                "upcitemdb" in url -> upc
                "/movie/603?" in url -> matrixDetails
                else -> tmdb
            }
        }
        return OnlineMetadataLookup(http) to http
    }

    @Test
    fun findsTitleYearAndPoster_preferringMatchingYear() = runTest {
        val (lookup, _) = lookupWith(upcFound)

        val result = lookup.lookup("883929140855", "v3key")

        val reloaded = TmdbMatch(604, "movie", "The Matrix Reloaded", 2003, "https://image.tmdb.org/t/p/w342/r.jpg")
        val matrix = TmdbMatch(603, "movie", "The Matrix", 1999, "https://image.tmdb.org/t/p/w342/m.jpg")
        assertEquals(
            MetadataResult.Found(
                "The Matrix", 1999, "https://image.tmdb.org/t/p/w342/m.jpg", 603, "movie",
                query = "The Matrix",
                // TMDB's order, people filtered out.
                alternatives = listOf(reloaded, matrix),
                // http upgraded to https; unusable links dropped.
                boxArtUrls = listOf("https://shop.example/case.jpg", "https://other.example/case.jpg"),
                details = matrixInfo,
            ),
            result,
        )
    }

    @Test
    fun tmdbDetails_tvShowCreatorsAndEpisodeLength() = runTest {
        val show = HttpResponse(
            200,
            """{"id":1396,"name":"Breaking Bad","created_by":[{"name":"Vince Gilligan"}],"episode_run_time":[47],
                "genres":[{"name":"Drama"}],"credits":{"cast":[{"name":"Bryan Cranston","order":0}],"crew":[]}}""",
        )
        val http = FakeHttp { show }

        val details = OnlineMetadataLookup(http).tmdbDetails(1396, "tv", "k")

        assertEquals(
            Details(director = "Vince Gilligan", cast = "Bryan Cranston", genres = "Drama", runtimeMinutes = 47),
            details,
        )
        assertTrue(http.requests.single().first.startsWith("https://api.themoviedb.org/3/tv/1396?append_to_response=credits"))
    }

    @Test
    fun tmdbDetails_failureIsNull() = runTest {
        assertNull(OnlineMetadataLookup(HttpGet { _, _ -> HttpResponse(500, "") }).tmdbDetails(603, "movie", "k"))
        assertNull(OnlineMetadataLookup(HttpGet { _, _ -> throw java.io.IOException("offline") }).tmdbDetails(603, "movie", "k"))
    }

    @Test
    fun v3KeyIsSentAsQueryParam_v4TokenAsBearer() = runTest {
        val (lookup, http) = lookupWith(upcFound)

        lookup.lookup("883929140855", "v3key")
        val tmdbV3 = http.requests.last { "search/multi" in it.first }
        assertTrue(tmdbV3.first.contains("query=The+Matrix"))
        assertTrue(tmdbV3.first.endsWith("&api_key=v3key"))
        assertTrue(tmdbV3.second.isEmpty())

        lookup.lookup("883929140855", "eyJhbGciOi.token")
        val tmdbV4 = http.requests.last { "search/multi" in it.first }
        assertEquals("Bearer eyJhbGciOi.token", tmdbV4.second["Authorization"])
        assertTrue("api_key" !in tmdbV4.first)
    }

    @Test
    fun unknownBarcode_isNotFound() = runTest {
        val (lookup, _) = lookupWith(HttpResponse(200, """{"code":"OK","total":0,"offset":0,"items":[]}"""))
        assertTrue(lookup.lookup("883929140855", "k") is MetadataResult.NotFound)
    }

    @Test
    fun rateLimited_isError() = runTest {
        val (lookup, _) = lookupWith(HttpResponse(429, """{"code":"EXCEED_LIMIT","message":"..."}"""))
        val result = lookup.lookup("883929140855", "k")
        assertTrue(result is MetadataResult.Error && "limit" in result.message)
    }

    @Test
    fun nonProductBarcode_isNotLookedUp() = runTest {
        val (lookup, http) = lookupWith(upcFound)
        assertTrue(lookup.lookup("https://example.com", "k") is MetadataResult.NotFound)
        assertTrue(http.requests.isEmpty())
    }

    @Test
    fun noTmdbMatch_keepsCleanedProductName() = runTest {
        val (lookup, _) = lookupWith(upcFound, HttpResponse(200, """{"page":1,"results":[]}"""))
        assertEquals(
            MetadataResult.Found(
                "The Matrix", 1999, null, null, null, query = "The Matrix",
                boxArtUrls = listOf("https://shop.example/case.jpg", "https://other.example/case.jpg"),
            ),
            lookup.lookup("883929140855", "k"),
        )
    }

    @Test
    fun rejectedKey_isError() = runTest {
        val (lookup, _) = lookupWith(upcFound, HttpResponse(401, """{"status_code":7}"""))
        val result = lookup.lookup("883929140855", "k")
        assertTrue(result is MetadataResult.Error && "rejected" in result.message)
    }

    @Test
    fun networkFailure_isError() = runTest {
        val lookup = OnlineMetadataLookup(HttpGet { _, _ -> throw java.io.IOException("offline") })
        val result = lookup.lookup("883929140855", "k")
        assertTrue(result is MetadataResult.Error && "offline" in result.message)
    }

    @Test
    fun checkTmdbKey() = runTest {
        assertNull(OnlineMetadataLookup(HttpGet { _, _ -> HttpResponse(200, "{}") }).checkTmdbKey("k"))
        assertEquals("TMDB rejected this key.", OnlineMetadataLookup(HttpGet { _, _ -> HttpResponse(401, "{}") }).checkTmdbKey("k"))
    }

    @Test
    fun searchTmdb_returnsMoviesAndShows() = runTest {
        val (lookup, http) = lookupWith(upcFound)
        val result = lookup.searchTmdb("matrix", "k") as TmdbSearchResult.Matches
        assertEquals(listOf(604L, 603L), result.matches.map { it.tmdbId })
        assertTrue(http.requests.single().first.contains("query=matrix"))
    }

    @Test
    fun searchTmdb_networkFailureIsError() = runTest {
        val lookup = OnlineMetadataLookup(HttpGet { _, _ -> throw java.io.IOException("offline") })
        assertTrue(lookup.searchTmdb("matrix", "k") is TmdbSearchResult.Error)
    }

    @Test
    fun postersFor_listsTmdbPosters() = runTest {
        val images = HttpResponse(200, """{"id":603,"backdrops":[],"posters":[{"file_path":"/a.jpg"},{"file_path":"/b.jpg"}]}""")
        val (lookup, http) = lookupWith(upcFound, images)

        val result = lookup.postersFor(603, "movie", "v3key")

        assertEquals(
            ArtworkResult.Found(listOf("https://image.tmdb.org/t/p/w342/a.jpg", "https://image.tmdb.org/t/p/w342/b.jpg")),
            result,
        )
        assertTrue(http.requests.single().first.startsWith("https://api.themoviedb.org/3/movie/603/images?"))
    }

    @Test
    fun lookupBook_readsOpenLibrary() = runTest {
        val ol = HttpResponse(
            200,
            """{"ISBN:9780441013593":{"title":"Dune","authors":[{"name":"Frank Herbert"}],"publish_date":"August 2, 2005",
               "publishers":[{"name":"Ace Books"}],"number_of_pages":528,
               "subjects":[{"name":"Science fiction"},{"name":"Deserts"}],
               "cover":{"medium":"https://covers.openlibrary.org/b/id/1-M.jpg","large":"https://covers.openlibrary.org/b/id/1-L.jpg"}}}""",
        )
        val http = FakeHttp { url -> if ("openlibrary" in url) ol else HttpResponse(200, """{"totalItems":0}""") }

        val result = OnlineMetadataLookup(http).lookupBook("9780441013593")

        assertEquals(
            MetadataResult.Found(
                "Dune", 2005, "https://covers.openlibrary.org/b/id/1-L.jpg?default=false", null, null, "Dune",
                author = "Frank Herbert",
                details = Details(genres = "Science fiction, Deserts", publisher = "Ace Books", pageCount = 528),
            ),
            result,
        )
        assertTrue(http.requests.none { "upcitemdb" in it.first })
    }

    private val googleDune = HttpResponse(
        200,
        """{"totalItems":1,"items":[{"volumeInfo":{"title":"Dune","authors":["Frank Herbert"],"publishedDate":"2005-08-02",
           "publisher":"Penguin","description":"Desert planet.","pageCount":600,"categories":["Fiction"],
           "imageLinks":{"thumbnail":"http://books.google.com/books/content?id=B1hSG45JCX4C&printsec=frontcover&img=1&zoom=1&edge=curl&source=gbs_api"}}}]}""",
    )
    private val googleCover =
        "https://books.google.com/books/content?id=B1hSG45JCX4C&printsec=frontcover&img=1&zoom=1&source=gbs_api&fife=w800"

    @Test
    fun lookupBook_usesGoogleBooksWhenNotOnOpenLibrary() = runTest {
        val http = FakeHttp { url ->
            when {
                "openlibrary" in url -> HttpResponse(200, "{}")
                "googleapis" in url -> googleDune
                else -> upcFound
            }
        }

        val result = OnlineMetadataLookup(http).lookupBook("9780441013593") as MetadataResult.Found

        assertEquals("Dune", result.title)
        assertEquals(2005, result.year)
        assertEquals("Frank Herbert", result.author)
        assertEquals(googleCover, result.coverUrl)
        assertTrue(http.requests.any { it.first.contains("q=isbn%3A9780441013593") })
        assertTrue(http.requests.none { "upcitemdb" in it.first })
    }

    @Test
    fun lookupBook_keepsGoogleCoverAsBackup() = runTest {
        val ol = HttpResponse(
            200,
            """{"ISBN:9780441013593":{"title":"Dune","cover":{"large":"https://covers.openlibrary.org/b/id/1-L.jpg"}}}""",
        )
        val http = FakeHttp { url -> if ("openlibrary" in url) ol else googleDune }

        val result = OnlineMetadataLookup(http).lookupBook("9780441013593") as MetadataResult.Found

        assertEquals("https://covers.openlibrary.org/b/id/1-L.jpg?default=false", result.coverUrl)
        assertEquals(listOf(googleCover), result.moreCoverUrls)
        assertEquals("Frank Herbert", result.author)
        // Open Library had no details, so Google's are used.
        assertEquals(
            Details(genres = "Fiction", overview = "Desert planet.", publisher = "Penguin", pageCount = 600),
            result.details,
        )
    }

    @Test
    fun lookupBook_fallsBackToBarcodeDatabase() = runTest {
        val http = FakeHttp { url -> if ("openlibrary" in url) HttpResponse(200, "{}") else upcFound }

        val result = OnlineMetadataLookup(http).lookupBook("883929140855") as MetadataResult.Found

        assertEquals("The Matrix", result.title)
        assertEquals(1999, result.year)
        assertEquals(listOf("https://shop.example/case.jpg", "https://other.example/case.jpg"), result.boxArtUrls)
    }

    @Test
    fun bookCoversFor_collectsEditionCovers() = runTest {
        val http = FakeHttp { url ->
            when {
                "/isbn/" in url -> HttpResponse(200, """{"covers":[10,-1],"works":[{"key":"/works/OL1W"}]}""")
                "/editions.json" in url -> HttpResponse(200, """{"entries":[{"covers":[10,11]},{}]}""")
                else -> HttpResponse(404, "")
            }
        }

        assertEquals(
            ArtworkResult.Found(listOf(openLibraryCover(10), openLibraryCover(11))),
            OnlineMetadataLookup(http).bookCoversFor("9780441013593"),
        )
    }

    @Test
    fun bookCoversFor_searchesByTitleWithoutAnIsbn() = runTest {
        val http = FakeHttp { url ->
            when {
                "/search.json" in url && "title=Dune" in url && "author=Frank+Herbert" in url ->
                    HttpResponse(200, """{"docs":[{"key":"/works/OL1W","cover_i":20},{"key":"/works/OL2W","cover_i":21},{"key":"/works/OL3W"}]}""")
                "/works/OL1W/editions.json" in url -> HttpResponse(200, """{"entries":[{"covers":[20,22]}]}""")
                "googleapis" in url -> HttpResponse(200, """{"items":[{"volumeInfo":{"title":"Dune","imageLinks":{"thumbnail":"http://books.google.com/x?id=1&zoom=1"}}}]}""")
                else -> HttpResponse(404, "")
            }
        }

        val result = OnlineMetadataLookup(http).bookCoversFor("SAMPLE-B0001", "Dune", "Frank Herbert") as ArtworkResult.Found
        assertEquals(listOf(openLibraryCover(20), openLibraryCover(21), openLibraryCover(22)), result.urls.take(3))
        assertEquals(4, result.urls.size)
        // A sample code isn't an ISBN, so it isn't looked up as one.
        assertTrue(http.requests.none { "/isbn/" in it.first })
    }

    @Test
    fun lookupProduct_keepsRawNameAndPhotos() = runTest {
        val (lookup, _) = lookupWith(upcFound)
        val result = lookup.lookupProduct("883929140855") as MetadataResult.Found
        assertEquals("The Matrix (1999) [Blu-ray]", result.title)
        assertNull(result.tmdbId)
    }

    private val upcEmpty = HttpResponse(200, """{"code":"OK","total":0,"offset":0,"items":[]}""")
    private val offFound = HttpResponse(
        200,
        """{"code":"3017620422003","status":1,"product":{"product_name":"Nutella","brands":"Ferrero,Nutella",
            "image_front_url":"https://images.openfoodfacts.org/n.jpg","categories":"Spreads,Hazelnut spreads"}}""",
    )
    private val openFactsMissing = HttpResponse(404, """{"status":0,"status_verbose":"product not found"}""")

    @Test
    fun lookupProduct_fallsBackToOpenFoodFacts() = runTest {
        val http = FakeHttp { url ->
            when {
                "upcitemdb" in url -> upcEmpty
                "openfoodfacts" in url -> offFound
                else -> openFactsMissing
            }
        }
        val result = OnlineMetadataLookup(http).lookupProduct("3017620422003") as MetadataResult.Found
        assertEquals("Ferrero Nutella", result.title)
        assertEquals(listOf("https://images.openfoodfacts.org/n.jpg"), result.boxArtUrls)
        assertEquals("Hazelnut spreads", result.productCategory)
        val off = http.requests.single { "openfoodfacts" in it.first }
        assertEquals("HomeLibrary/1.0 (Android app)", off.second["User-Agent"])
        assertTrue(http.requests.none { "openproductsfacts" in it.first })
    }

    @Test
    fun lookupProduct_triesOpenProductsFactsAfterFood() = runTest {
        val http = FakeHttp { url ->
            when {
                "upcitemdb" in url -> upcEmpty
                "openproductsfacts" in url -> HttpResponse(200, """{"status":1,"product":{"product_name":"LEGO City Fire Truck","brands":"LEGO"}}""")
                else -> openFactsMissing
            }
        }
        val result = OnlineMetadataLookup(http).lookupProduct("5702017416434") as MetadataResult.Found
        assertEquals("LEGO City Fire Truck", result.title)
    }

    @Test
    fun lookupProduct_skipsSwitchedOffDatabases() = runTest {
        val http = FakeHttp { url -> if ("upcitemdb" in url) upcEmpty else offFound }
        val lookup = OnlineMetadataLookup(http) { ProductSources(openFoodFacts = false, openProductsFacts = false) }
        assertTrue(lookup.lookupProduct("3017620422003") is MetadataResult.NotFound)
        assertEquals(1, http.requests.size)
    }

    @Test
    fun lookupProduct_rateLimitedFallsBackToOpenFoodFacts() = runTest {
        val http = FakeHttp { url -> if ("upcitemdb" in url) HttpResponse(429, "{}") else offFound }
        assertTrue(OnlineMetadataLookup(http).lookupProduct("3017620422003") is MetadataResult.Found)
    }

    @Test
    fun lookupMusic_findsAlbumByBarcode() = runTest {
        val http = FakeHttp { url ->
            when {
                "/release/?query=barcode" in url -> HttpResponse(
                    200,
                    """{"releases":[{"id":"r1","title":"OK Computer","date":"1997-05-21",
                        "artist-credit":[{"name":"Radiohead","joinphrase":""}],
                        "release-group":{"id":"g1","primary-type":"Album"},
                        "label-info":[{"label":{"name":"Parlophone"}}]}]}""",
                )
                "/release-group/g1" in url -> HttpResponse(
                    200,
                    """{"genres":[{"name":"electronic","count":2},{"name":"alternative rock","count":9}]}""",
                )
                else -> HttpResponse(404, "")
            }
        }
        val result = OnlineMetadataLookup(http).lookupMusic("724385522925") as MetadataResult.Found
        assertEquals("OK Computer", result.title)
        assertEquals("Radiohead", result.author)
        assertEquals(1997, result.year)
        assertEquals("https://coverartarchive.org/release/r1/front-500", result.coverUrl)
        assertEquals(listOf("https://coverartarchive.org/release-group/g1/front-500"), result.moreCoverUrls)
        assertEquals(Details(genres = "alternative rock, electronic", publisher = "Parlophone"), result.details)
        assertTrue(http.requests.all { it.second["User-Agent"] == "HomeLibrary/1.0 (Android app)" })
    }

    @Test
    fun searchGame_needsAKeyAndReadsRawg() = runTest {
        val http = FakeHttp { url ->
            when {
                "/games?search=" in url -> HttpResponse(
                    200,
                    """{"results":[{"id":3328,"name":"The Witcher 3: Wild Hunt","released":"2015-05-18",
                        "background_image":"https://media.rawg.io/w3.jpg",
                        "platforms":[{"platform":{"name":"PC"}},{"platform":{"name":"PlayStation 4"}}],
                        "genres":[{"name":"RPG"}]}]}""",
                )
                "/games/3328" in url -> HttpResponse(
                    200,
                    """{"description_raw":"Geralt hunts monsters.","developers":[{"name":"CD PROJEKT RED"}],
                        "publishers":[{"name":"CD PROJEKT RED"}]}""",
                )
                else -> HttpResponse(404, "")
            }
        }
        val lookup = OnlineMetadataLookup(http)
        assertTrue(lookup.searchGame("Witcher 3", "") is MetadataResult.NotFound)
        val result = lookup.searchGame("Witcher 3", "k") as MetadataResult.Found
        assertEquals("The Witcher 3: Wild Hunt", result.title)
        assertEquals(2015, result.year)
        assertEquals("https://media.rawg.io/w3.jpg", result.coverUrl)
        assertEquals(
            Details(
                director = "CD PROJEKT RED", genres = "RPG", overview = "Geralt hunts monsters.",
                publisher = "CD PROJEKT RED", platforms = "PC, PlayStation 4",
            ),
            result.details,
        )
    }
}
