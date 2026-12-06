package com.kdeloach.homelibrary.ui

import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.ItemDao
import com.kdeloach.homelibrary.metadata.CoverStore
import com.kdeloach.homelibrary.metadata.MetadataLookup
import com.kdeloach.homelibrary.metadata.MetadataResult
import com.kdeloach.homelibrary.metadata.TmdbMatch
import com.kdeloach.homelibrary.metadata.TmdbSearchResult
import com.kdeloach.homelibrary.scan.ScanResult
import com.kdeloach.homelibrary.settings.MetadataSettings
import com.kdeloach.homelibrary.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class FakeItemDao : ItemDao {
    val items = MutableStateFlow<List<Item>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<Item>> = items
    override suspend fun findByBarcode(barcode: String): Item? = items.value.firstOrNull { it.barcode == barcode }
    override suspend fun insert(item: Item): Long {
        val id = nextId++
        items.value = listOf(item.copy(id = id)) + items.value
        return id
    }
    override suspend fun getById(id: Long): Item? = items.value.firstOrNull { it.id == id }
    override suspend fun itemsWithBarcodePrefix(prefix: String): List<Item> =
        items.value.filter { it.barcode.startsWith(prefix) }
    override suspend fun insertAll(items: List<Item>) {
        items.forEach { insert(it) }
    }
    override suspend fun update(item: Item) {
        items.value = items.value.map { if (it.id == item.id) item else it }
    }
    override suspend fun deleteById(id: Long) {
        items.value = items.value.filterNot { it.id == id }
    }
}

private class FakeSettingsStore(initial: MetadataSettings) : SettingsStore {
    override val settings: StateFlow<MetadataSettings> = MutableStateFlow(initial)
    override fun update(transform: (MetadataSettings) -> MetadataSettings) {
        (settings as MutableStateFlow).value = transform(settings.value)
    }
}

private class FakeLookup(var result: MetadataResult) : MetadataLookup {
    val lookedUp = mutableListOf<String>()
    override suspend fun lookup(barcode: String, tmdbKey: String): MetadataResult {
        lookedUp += barcode
        return result
    }
    val titleLookups = mutableListOf<Pair<String, Int?>>()
    override suspend fun lookupTitle(title: String, year: Int?, tmdbKey: String): MetadataResult {
        titleLookups += title to year
        return result
    }
    var searchResult: TmdbSearchResult = TmdbSearchResult.Matches(emptyList())
    val searches = mutableListOf<String>()
    override suspend fun searchTmdb(query: String, tmdbKey: String): TmdbSearchResult {
        searches += query
        return searchResult
    }
    override suspend fun checkTmdbKey(tmdbKey: String): String? = if (tmdbKey == "good") null else "bad key"
}

private class FakeCoverStore : CoverStore {
    val files = mutableSetOf<String>()
    var failDownloads = false
    /** URLs that fail to download (e.g. dead retail image links). */
    val brokenUrls = mutableSetOf<String>()
    override suspend fun save(fileName: String, url: String): String? =
        if (failDownloads || url in brokenUrls) null else "/covers/$fileName".also { files += it }
    override suspend fun delete(path: String) {
        files -= path
    }
    override fun exists(path: String): Boolean = path in files
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private val dao = FakeItemDao()
    private val settings = FakeSettingsStore(MetadataSettings())
    private val matrix = TmdbMatch(603, "movie", "The Matrix", 1999, "https://img/x.jpg")
    private val reloaded = TmdbMatch(604, "movie", "The Matrix Reloaded", 2003, "https://img/r.jpg")
    private val lookup = FakeLookup(
        MetadataResult.Found(
            "The Matrix", 1999, "https://img/x.jpg", 603, "movie", "The Matrix", listOf(matrix, reloaded),
            boxArtUrls = listOf("https://shop/dead.jpg", "https://shop/case.jpg"),
        ),
    )
    private val covers = FakeCoverStore()
    private lateinit var viewModel: LibraryViewModel

    private val scan = ScanResult.Success("883929140855", "UPC-A", "Product")

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = LibraryViewModel(dao, settings, lookup, covers, clock = { 1_000L })
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun scanned() = viewModel.status.value as ScanStatus.Scanned

    @Test
    fun lookupOff_savesItemAndShowsHelp() {
        viewModel.onScanResult(scan)

        assertEquals(Item(1, "883929140855", "UPC-A", "Product", 1_000L), dao.items.value.single())
        assertEquals(LookupState.Disabled, scanned().lookup)
        assertTrue(scanned().isNew)
        assertTrue(lookup.lookedUp.isEmpty())
    }

    @Test
    fun lookupOnWithoutKey_doesNotLookUp() {
        viewModel.setLookupOn(true)
        viewModel.onScanResult(scan)

        assertEquals(LookupState.Disabled, scanned().lookup)
        assertTrue(lookup.lookedUp.isEmpty())
    }

    @Test
    fun lookupEnabled_fillsInTitleAndCover() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        viewModel.onScanResult(scan)

        val saved = dao.items.value.single()
        assertEquals("The Matrix", saved.title)
        assertEquals(1999, saved.year)
        assertEquals("https://img/x.jpg", saved.coverUrl)
        assertEquals("/covers/1.jpg", saved.coverPath)
        assertTrue("/covers/1.jpg" in covers.files)
        assertEquals(603L, saved.tmdbId)
        assertTrue(scanned().lookup is LookupState.Done)
        assertEquals(saved, scanned().item)
    }

    @Test
    fun lookupNotFound_keepsItemAndReportsIt() {
        lookup.result = MetadataResult.NotFound("nope")
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        viewModel.onScanResult(scan)

        assertNull(dao.items.value.single().title)
        assertEquals(LookupState.NotFound("nope"), scanned().lookup)
    }

    @Test
    fun duplicateScan_isNotSavedTwice_andRetriesLookupWhenUntitled() {
        viewModel.onScanResult(scan)
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        viewModel.onScanResult(scan)

        assertEquals(1, dao.items.value.size)
        assertTrue(!scanned().isNew)
        assertEquals("The Matrix", dao.items.value.single().title)
    }

    @Test
    fun duplicateScanWithTitle_doesNotLookUpAgain() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        viewModel.onScanResult(scan)
        viewModel.onScanResult(scan)

        assertEquals(1, lookup.lookedUp.size)
        assertTrue(scanned().lookup is LookupState.Done)
    }

    @Test
    fun failedScan_reportsErrorAndSavesNothing() {
        viewModel.onScanResult(ScanResult.Failure("boom"))

        assertEquals(ScanStatus.Failed("boom"), viewModel.status.value)
        assertTrue(dao.items.value.isEmpty())
    }

    @Test
    fun delete_removesItemAndClearsItsStatus() {
        viewModel.onScanResult(scan)
        viewModel.delete(scanned().item)

        assertTrue(dao.items.value.isEmpty())
        assertNull(viewModel.status.value)
    }

    @Test
    fun checkTmdbKey_reportsResult() {
        viewModel.setTmdbKey("good")
        viewModel.checkTmdbKey()
        assertEquals(KeyCheck.Valid, viewModel.keyCheck.value)

        viewModel.setTmdbKey("other")
        viewModel.checkTmdbKey()
        assertEquals(KeyCheck.Invalid("bad key"), viewModel.keyCheck.value)
    }

    @Test
    fun coverDownloadFailure_stillSavesTitle() {
        covers.failDownloads = true
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        viewModel.onScanResult(scan)

        val saved = dao.items.value.single()
        assertEquals("The Matrix", saved.title)
        assertEquals("https://img/x.jpg", saved.coverUrl)
        assertNull(saved.coverPath)
    }

    @Test
    fun delete_removesSavedCover() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        viewModel.onScanResult(scan)
        viewModel.delete(dao.items.value.single())

        assertTrue(covers.files.isEmpty())
    }

    @Test
    fun nothingIsDownloadedAtStartup() {
        dao.items.value = listOf(Item(7, "1", "UPC-A", "Product", 0, title = "T", coverUrl = "https://img/t.jpg"))
        LibraryViewModel(dao, settings, lookup, covers, clock = { 1_000L })
        assertTrue(covers.files.isEmpty())
    }

    @Test
    fun ensureArtwork_savesOnlineArtworkLocally() {
        val onlineOnly = Item(7, "1", "UPC-A", "Product", 0, title = "T", coverUrl = "https://img/t.jpg")
        val missingFile = Item(8, "2", "UPC-A", "Product", 0, title = "U", boxArtUrl = "https://box/u.jpg", boxArtPath = "/gone.jpg")
        dao.items.value = listOf(onlineOnly, missingFile)

        viewModel.ensureArtwork(onlineOnly)
        viewModel.ensureArtwork(missingFile)

        assertEquals("/covers/7.jpg", dao.items.value[0].coverPath)
        assertEquals("/covers/8-box.jpg", dao.items.value[1].boxArtPath)
    }

    @Test
    fun ensureArtwork_findsArtworkByTitle_onceAndOnlyWhenLookupEnabled() {
        val sample = Item(5, "SAMPLE-001", "Sample", "Movie", 0, title = "The Matrix", year = 1999)
        dao.items.value = listOf(sample)

        viewModel.ensureArtwork(sample)
        assertTrue(lookup.titleLookups.isEmpty())

        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        lookup.result = MetadataResult.NotFound("no")
        viewModel.ensureArtwork(sample)
        viewModel.ensureArtwork(sample)
        assertEquals(listOf("The Matrix" to 1999), lookup.titleLookups)
    }

    @Test
    fun ensureArtwork_titleLookupFillsPoster() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        val sample = Item(5, "SAMPLE-001", "Sample", "Movie", 0, title = "The Matrix", year = 1999)
        dao.items.value = listOf(sample)

        viewModel.ensureArtwork(sample)

        val saved = dao.items.value.single()
        assertEquals(603L, saved.tmdbId)
        assertEquals("/covers/5.jpg", saved.coverPath)
    }

    @Test
    fun sampleMovies_addOnceAndRemove() {
        viewModel.addSampleMovies()
        viewModel.addSampleMovies()
        assertEquals(250, dao.items.value.size)
        assertTrue(dao.items.value.all { it.barcode.startsWith("SAMPLE-") && it.title != null })

        viewModel.onScanResult(scan)
        viewModel.removeSampleMovies()
        assertEquals(listOf("883929140855"), dao.items.value.map { it.barcode })
    }

    private fun scanWithLookup() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        viewModel.onScanResult(scan)
    }

    @Test
    fun matchPicker_opensWithAlternativesFromLookup() {
        scanWithLookup()
        viewModel.openMatchPicker()

        val picker = viewModel.matchPicker.value!!
        assertEquals("The Matrix", picker.query)
        assertEquals(listOf(matrix, reloaded), picker.results)
        assertTrue(lookup.searches.isEmpty())
    }

    @Test
    fun choosingAlternative_updatesItemAndCover() {
        scanWithLookup()
        viewModel.openMatchPicker()
        viewModel.chooseMatch(reloaded)

        val saved = dao.items.value.single()
        assertEquals("The Matrix Reloaded", saved.title)
        assertEquals(2003, saved.year)
        assertEquals(604L, saved.tmdbId)
        assertEquals("https://img/r.jpg", saved.coverUrl)
        assertEquals("/covers/1.jpg", saved.coverPath)
        assertEquals(saved, scanned().item)
        assertNull(viewModel.matchPicker.value)
    }

    @Test
    fun choosingCurrentMatch_changesNothing() {
        scanWithLookup()
        val before = dao.items.value.single()
        viewModel.openMatchPicker()
        viewModel.chooseMatch(matrix)

        assertEquals(before, dao.items.value.single())
        assertNull(viewModel.matchPicker.value)
    }

    @Test
    fun matchPicker_searchesWhenNoAlternativesKnown() {
        scanWithLookup()
        // Re-scan: item already has a title, so no lookup ran and alternatives are unknown.
        viewModel.onScanResult(scan)
        lookup.searchResult = TmdbSearchResult.Matches(listOf(reloaded))
        viewModel.openMatchPicker()

        assertEquals(listOf("The Matrix"), lookup.searches)
        assertEquals(listOf(reloaded), viewModel.matchPicker.value!!.results)
    }

    @Test
    fun matchPicker_customSearchAndErrors() {
        scanWithLookup()
        viewModel.openMatchPicker()

        lookup.searchResult = TmdbSearchResult.Error("offline")
        viewModel.searchMatches("Matrix Resurrections")

        val picker = viewModel.matchPicker.value!!
        assertEquals("Matrix Resurrections", picker.query)
        assertEquals("offline", picker.error)
        assertTrue(!picker.searching)
    }

    @Test
    fun lookup_savesFirstWorkingBoxArt() {
        covers.brokenUrls += "https://shop/dead.jpg"
        scanWithLookup()

        val saved = dao.items.value.single()
        assertEquals("https://shop/case.jpg", saved.boxArtUrl)
        assertEquals("/covers/1-box.jpg", saved.boxArtPath)
        assertEquals("/covers/1.jpg", saved.coverPath)
    }

    @Test
    fun lookup_withNoWorkingBoxArt_keepsPosterOnly() {
        covers.brokenUrls += listOf("https://shop/dead.jpg", "https://shop/case.jpg")
        scanWithLookup()

        val saved = dao.items.value.single()
        assertNull(saved.boxArtUrl)
        assertEquals("/covers/1.jpg", saved.coverPath)
    }

    @Test
    fun changingMatch_keepsBoxArt() {
        scanWithLookup()
        viewModel.openMatchPicker(dao.items.value.single())
        viewModel.chooseMatch(reloaded)

        val saved = dao.items.value.single()
        assertEquals("The Matrix Reloaded", saved.title)
        assertEquals("/covers/1-box.jpg", saved.boxArtPath)
    }

    @Test
    fun delete_removesBoxArtToo() {
        scanWithLookup()
        viewModel.delete(dao.items.value.single())
        assertTrue(covers.files.isEmpty())
    }

    @Test
    fun openMatchPickerForListItem_searchesByTitle() {
        scanWithLookup()
        viewModel.onScanResult(ScanResult.Cancelled)
        lookup.searchResult = TmdbSearchResult.Matches(listOf(reloaded))
        viewModel.openMatchPicker(dao.items.value.single())

        assertEquals(listOf("The Matrix"), lookup.searches)
        assertEquals(listOf(reloaded), viewModel.matchPicker.value!!.results)
    }
}
