package com.kdeloach.homelibrary.ui

import android.net.Uri
import com.kdeloach.homelibrary.data.Bin
import com.kdeloach.homelibrary.data.nextBinCode
import com.kdeloach.homelibrary.data.BinWithCount
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Details
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.kind
import com.kdeloach.homelibrary.data.ItemDao
import com.kdeloach.homelibrary.data.ItemTag
import com.kdeloach.homelibrary.data.TAG_COLOR_COUNT
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.TagDao
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.data.TaggedAt
import com.kdeloach.homelibrary.data.UNCATEGORIZED
import com.kdeloach.homelibrary.debug.SampleSet
import com.kdeloach.homelibrary.metadata.ArtworkResult
import com.kdeloach.homelibrary.metadata.CoverStore
import com.kdeloach.homelibrary.metadata.MetadataLookup
import com.kdeloach.homelibrary.metadata.MetadataResult
import com.kdeloach.homelibrary.metadata.TmdbMatch
import com.kdeloach.homelibrary.metadata.TmdbSearchResult
import com.kdeloach.homelibrary.scan.ScanResult
import com.kdeloach.homelibrary.settings.MetadataSettings
import com.kdeloach.homelibrary.settings.SettingsStore
import com.kdeloach.homelibrary.photo.Classification
import com.kdeloach.homelibrary.photo.IdentifyException
import com.kdeloach.homelibrary.photo.PhotoIdentifier
import com.kdeloach.homelibrary.photo.PhotoSuggestion
import com.kdeloach.homelibrary.tags.TagPhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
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
        val id = if (item.id != 0L) item.id else nextId++
        nextId = maxOf(nextId, id + 1)
        items.value = listOf(item.copy(id = id)) + items.value
        return id
    }
    override suspend fun getById(id: Long): Item? = items.value.firstOrNull { it.id == id }
    override fun observeById(id: Long): Flow<Item?> = items.map { list -> list.firstOrNull { it.id == id } }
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

private class FakeTagDao(private val itemDao: FakeItemDao) : TagDao {
    val tags = MutableStateFlow<List<Tag>>(emptyList())
    val links = MutableStateFlow<Set<ItemTag>>(emptySet())
    private var nextId = 1L

    private fun subtreeIds(id: Long, tags: List<Tag>): Set<Long> =
        setOf(id) + tags.filter { it.parentId == id }.flatMap { subtreeIds(it.id, tags) }

    override fun observeTagsWithCounts(): Flow<List<TagWithCount>> = combine(tags, links) { tags, links ->
        tags.sortedBy { it.name.lowercase() }.map { tag ->
            val ids = subtreeIds(tag.id, tags)
            TagWithCount(tag, links.filter { it.tagId in ids }.map { it.itemId }.distinct().size)
        }
    }
    override suspend fun descendantsOf(id: Long): List<Tag> =
        (subtreeIds(id, tags.value) - id).let { ids -> tags.value.filter { it.id in ids } }
    override fun observeTag(id: Long): Flow<Tag?> = tags.map { list -> list.firstOrNull { it.id == id } }
    override suspend fun getTag(id: Long): Tag? = tags.value.firstOrNull { it.id == id }
    override suspend fun findByName(name: String): Tag? = tags.value.firstOrNull { it.name.equals(name, ignoreCase = true) }
    override suspend fun findReserved(key: String): Tag? = tags.value.firstOrNull { it.reserved == key }
    override suspend fun findByCode(code: String): Tag? = tags.value.firstOrNull { it.code == code }
    override suspend fun findChild(name: String, parentId: Long?): Tag? =
        tags.value.firstOrNull { it.parentId == parentId && it.name.equals(name, ignoreCase = true) }
    override fun observeTagsForItem(itemId: Long): Flow<List<Tag>> = combine(tags, links) { tags, links ->
        tags.filter { tag -> ItemTag(itemId, tag.id) in links }
    }
    override fun observeItemsForTag(tagId: Long): Flow<List<Item>> = combine(itemDao.items, tags, links) { items, tags, links ->
        val ids = subtreeIds(tagId, tags)
        items.filter { item -> links.any { it.itemId == item.id && it.tagId in ids } }
    }
    override fun observeTaggedAt(tagId: Long): Flow<List<TaggedAt>> = combine(tags, links) { tags, links ->
        val ids = subtreeIds(tagId, tags)
        links.filter { it.tagId in ids }.groupBy { it.itemId }.map { (itemId, l) -> TaggedAt(itemId, l.maxOf { it.taggedAt }) }
    }
    override suspend fun insert(tag: Tag): Long {
        require(findChild(tag.name, tag.parentId) == null) { "duplicate tag" }
        val id = if (tag.id != 0L) tag.id else nextId++
        nextId = maxOf(nextId, id + 1)
        tags.value += tag.copy(id = id)
        return id
    }
    override suspend fun update(tag: Tag) {
        tags.value = tags.value.map { if (it.id == tag.id) tag else it }
    }
    override suspend fun moveLinks(from: Long, to: Long) {
        val moved = links.value.filter { it.tagId == from }.map { ItemTag(it.itemId, to) }
        links.value = (links.value.filterNot { it.tagId == from } + moved).toSet()
    }
    override suspend fun deleteLinksForTag(id: Long) {
        links.value = links.value.filterNot { it.tagId == id }.toSet()
    }
    override suspend fun deleteById(id: Long) {
        tags.value = tags.value.filterNot { it.id == id }
    }
    override suspend fun addLink(itemId: Long, tagId: Long) {
        links.value += ItemTag(itemId, tagId)
    }
    override suspend fun removeLink(itemId: Long, tagId: Long) {
        links.value = links.value.filterNot { it.itemId == itemId && it.tagId == tagId }.toSet()
    }
    override suspend fun deleteLinksForItem(itemId: Long) {
        links.value = links.value.filterNot { it.itemId == itemId }.toSet()
    }
    override suspend fun linksForItems(itemIds: List<Long>): List<ItemTag> = links.value.filter { it.itemId in itemIds }
    override suspend fun restoreLink(itemId: Long, tagId: Long, taggedAt: Long) {
        if (links.value.none { it.itemId == itemId && it.tagId == tagId }) links.value += ItemTag(itemId, tagId, taggedAt)
    }
    override suspend fun restoreItemBin(itemId: Long, binId: Long?, binnedAt: Long?) {
        itemDao.items.value = itemDao.items.value.map { if (it.id == itemId) it.copy(binId = binId, binnedAt = binnedAt) else it }
    }
    val bins = MutableStateFlow<List<Bin>>(emptyList())
    private var nextBinId = 1L
    override fun observeBins(): Flow<List<BinWithCount>> = combine(bins, itemDao.items) { bins, items ->
        bins.map { bin -> BinWithCount(bin, items.count { it.binId == bin.id }) }
    }
    override fun observeBin(id: Long): Flow<Bin?> = bins.map { list -> list.firstOrNull { it.id == id } }
    override suspend fun getBin(id: Long): Bin? = bins.value.firstOrNull { it.id == id }
    fun getBinNow(id: Long): Bin = bins.value.single { it.id == id }
    override suspend fun findBinByCode(code: String): Bin? = bins.value.firstOrNull { it.code == code }
    override suspend fun insertBin(bin: Bin): Long {
        require(bin.code == null || findBinByCode(bin.code) == null) { "duplicate bin" }
        val id = if (bin.id != 0L) bin.id else nextBinId++
        nextBinId = maxOf(nextBinId, id + 1)
        bins.value += bin.copy(id = id)
        return id
    }
    override suspend fun updateBin(bin: Bin) {
        bins.value = bins.value.map { if (it.id == bin.id) bin else it }
    }
    override suspend fun deleteBin(id: Long) {
        bins.value = bins.value.filterNot { it.id == id }
    }
    override suspend fun binsOfItems(itemIds: List<Long>): List<Long> =
        itemDao.items.value.filter { it.id in itemIds }.mapNotNull { it.binId }.distinct()
    override suspend fun touchBins(binIds: List<Long>, at: Long) {
        bins.value = bins.value.map { if (it.id in binIds) it.copy(updatedAt = at) else it }
    }
    override suspend fun clearBin(binId: Long) {
        itemDao.items.value = itemDao.items.value.map { if (it.binId == binId) it.copy(binId = null, binnedAt = null) else it }
    }
    override suspend fun setItemsBin(itemIds: List<Long>, binId: Long?) {
        itemDao.items.value = itemDao.items.value.map {
            when {
                it.id !in itemIds -> it
                binId == null -> it.copy(binId = null, binnedAt = null)
                it.binId == binId -> it
                else -> it.copy(binId = binId, binnedAt = 2_000L)
            }
        }
    }
    override fun observeItemsInBin(binId: Long): Flow<List<Item>> = itemDao.items.map { items -> items.filter { it.binId == binId } }
}

private class FakeTagPhotos : TagPhotoStore {
    val deleted = mutableListOf<String>()
    override suspend fun importBinPhoto(binId: Long, uri: Uri): String = "/bin-photos/$binId.jpg"
    override suspend fun delete(path: String) {
        deleted += path
    }
    override fun newCameraUri(): Uri = throw UnsupportedOperationException()
    override suspend fun importItemPhoto(uri: Uri): String = "/item-photos/1.jpg"
    private var copies = 0
    override suspend fun copyItemPhoto(path: String): String = "/item-photos/copy-${++copies}.jpg"
}

private class FakePhotoIdentifier : PhotoIdentifier {
    var suggestions: List<PhotoSuggestion> = listOf(PhotoSuggestion("Dune", "Frank Herbert"))
    var failure: String? = null
    val descriptions = mutableListOf<String?>()
    override suspend fun identify(
        photoPath: String,
        key: String,
        tagNames: List<String>,
        description: String?,
    ): List<PhotoSuggestion> {
        descriptions += description
        failure?.let { throw IdentifyException(it) }
        return suggestions
    }
    var classification: Classification? = Classification(Category.Movie)
    val classified = mutableListOf<Pair<String?, List<String>>>()
    override suspend fun classify(
        key: String,
        barcode: String,
        name: String?,
        category: String?,
        tagNames: List<String>,
    ): Classification? {
        classified += name to tagNames
        return classification
    }
    override suspend fun checkAnthropicKey(key: String): String? = if (key == "good") null else "bad key"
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
    var posters: ArtworkResult = ArtworkResult.Found(listOf("https://img/p1.jpg", "https://img/p2.jpg"))
    override suspend fun postersFor(tmdbId: Long, tmdbType: String, tmdbKey: String): ArtworkResult = posters
    val details = mutableMapOf<Long, Details>()
    override suspend fun tmdbDetails(tmdbId: Long, tmdbType: String, tmdbKey: String): Details? = details[tmdbId]
    var bookResult: MetadataResult = MetadataResult.Found(
        "Dune", 1965, "https://covers/dune.jpg", null, null, "Dune", author = "Frank Herbert",
    )
    val bookLookups = mutableListOf<String>()
    override suspend fun lookupBook(isbn: String): MetadataResult = bookResult.also { bookLookups += isbn }
    var titleSearch: MetadataResult = MetadataResult.Found(
        "Dune", 1965, "https://covers/dune-search.jpg", null, null, "Dune Frank Herbert", author = "Frank Herbert",
    )
    val bookSearches = mutableListOf<String>()
    override suspend fun searchBook(query: String): MetadataResult = titleSearch.also { bookSearches += query }
    var productResult: MetadataResult = MetadataResult.Found(
        "The Matrix (1999) [Blu-ray]", null, null, null, null, "The Matrix (1999) [Blu-ray]",
        boxArtUrls = listOf("https://shop/dead.jpg", "https://shop/case.jpg"),
        productCategory = "Media > DVDs & Videos",
    )
    val productLookups = mutableListOf<String>()
    override suspend fun lookupProduct(barcode: String): MetadataResult = productResult.also { productLookups += barcode }
    override suspend fun bookCoversFor(isbn: String, title: String?, author: String?): ArtworkResult = ArtworkResult.Found(listOf("https://covers/1.jpg"))
    override suspend fun boxArtFor(barcode: String): ArtworkResult = ArtworkResult.Found(listOf("https://shop/1.jpg"))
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
            details = Details(director = "Lana Wachowski", cast = "Keanu Reeves", runtimeMinutes = 136),
        ),
    )
    private val covers = FakeCoverStore()
    private val tagDao = FakeTagDao(dao)
    private val tagPhotos = FakeTagPhotos()
    private val photos = FakePhotoIdentifier()
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var viewModel: LibraryViewModel

    private val scan = ScanResult.Success("883929140855", "UPC-A", "Product")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        // A library that already has the movie (id 1) and book (id 2) tags.
        runBlocking {
            tagDao.insert(Tag(name = "movie", reserved = "movie", createdAt = 0, color = 0))
            tagDao.insert(Tag(name = "book", reserved = "book", createdAt = 0, color = 1))
        }
        viewModel = LibraryViewModel(dao, settings, lookup, covers, tagDao, tagPhotos, photos, clock = { 1_000L })
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun scanned() = viewModel.status.value as ScanStatus.Scanned

    /** Sets an Anthropic key so Claude (the fake) classifies scans as [classification]. */
    private fun useClaude(classification: Classification? = Classification(Category.Movie)) {
        viewModel.setAnthropicKey("good")
        photos.classification = classification
    }

    /** Scans [result] and taps Save. */
    private fun scanAndSave(result: ScanResult.Success = scan) {
        viewModel.onScanResult(result)
        viewModel.saveScan()
    }

    @Test
    fun lookupOff_savesItemOnlyWhenSaveIsTapped() {
        viewModel.onScanResult(scan)
        assertTrue(dao.items.value.isEmpty())
        assertTrue(!scanned().saved)

        viewModel.saveScan()
        assertEquals(Item(1, "883929140855", "UPC-A", "Product", 1_000L, category = "misc"), dao.items.value.single())
        assertTrue(scanned().saved)
        assertEquals(LookupState.Disabled, scanned().lookup)
        assertTrue(scanned().isNew)
        assertTrue(lookup.lookedUp.isEmpty())
    }

    @Test
    fun lookupOnWithoutTmdbKey_namesMovieFromBarcodeDatabase() {
        viewModel.setLookupOn(true)
        useClaude()
        scanAndSave()

        val saved = dao.items.value.single()
        assertEquals("movie", saved.category)
        assertEquals("The Matrix", saved.title)
        assertEquals(1999, saved.year)
        assertNull(saved.tmdbId)
        assertTrue(lookup.titleLookups.isEmpty())
    }

    @Test
    fun lookupEnabled_fillsInTitleAndCover() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        scanAndSave(scan)

        val saved = dao.items.value.single()
        assertEquals("The Matrix", saved.title)
        assertEquals(1999, saved.year)
        assertEquals("https://img/x.jpg", saved.coverUrl)
        assertEquals("/covers/draft1-poster-1000.jpg", saved.coverPath)
        assertTrue("/covers/draft1-poster-1000.jpg" in covers.files)
        assertEquals(603L, saved.tmdbId)
        assertTrue(scanned().lookup is LookupState.Done)
        assertEquals(saved, scanned().item)
    }

    @Test
    fun lookupNotFound_keepsItemAndReportsIt() {
        lookup.productResult = MetadataResult.NotFound("nope")
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        scanAndSave(scan)

        assertNull(dao.items.value.single().title)
        assertEquals(LookupState.NotFound("nope"), scanned().lookup)
    }

    @Test
    fun notFoundScan_photoInsteadKeepsTheBarcode() = kotlinx.coroutines.test.runTest(dispatcher) {
        lookup.productResult = MetadataResult.NotFound("nope")
        viewModel.setLookupOn(true)
        viewModel.setAnthropicKey("good")
        useClaude(null)
        viewModel.onScanResult(scan)
        assertTrue(scanned().notFound)

        // Scan another doesn't save the empty scan.
        var scannedAgain = false
        viewModel.scanAnother { scannedAgain = true }
        assertTrue(scannedAgain)
        assertTrue(dao.items.value.isEmpty())

        photos.suggestions = listOf(PhotoSuggestion("HDMI cable 2m"))
        viewModel.beginPhotoAdd(forScan = true)
        assertNull(viewModel.status.value)
        viewModel.identifyPhoto("/item-photos/1.jpg")
        viewModel.savePhotoAdd {}

        val saved = dao.items.value.single()
        assertEquals("HDMI cable 2m", saved.title)
        assertEquals("883929140855", saved.barcode)
        assertEquals("UPC-A", saved.barcodeFormat)
        assertEquals("Product", saved.barcodeType)
    }

    @Test
    fun photoNotForScan_hasNoBarcode() = kotlinx.coroutines.test.runTest(dispatcher) {
        lookup.productResult = MetadataResult.NotFound("nope")
        viewModel.setLookupOn(true)
        useClaude(null)
        viewModel.onScanResult(scan)
        photos.suggestions = emptyList()
        viewModel.beginPhotoAdd(forScan = false)
        viewModel.identifyPhoto("/item-photos/1.jpg")
        viewModel.addPhotoItem("Lamp")
        viewModel.savePhotoAdd {}
        assertEquals("", dao.items.value.single().barcode)
    }

    @Test
    fun duplicateScan_isNotSavedTwice_andRetriesLookupWhenUntitled() {
        scanAndSave(scan)
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        scanAndSave(scan)

        assertEquals(1, dao.items.value.size)
        assertTrue(!scanned().isNew)
        assertEquals("The Matrix", dao.items.value.single().title)
    }

    @Test
    fun duplicateScanWithTitle_doesNotLookUpAgain() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        scanAndSave(scan)
        scanAndSave(scan)

        assertEquals(1, lookup.productLookups.size)
        assertTrue(scanned().lookup is LookupState.Done)
    }

    @Test
    fun preview_isLookedUpButNotSaved_andDiscardDeletesItsArtwork() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        viewModel.onScanResult(scan)

        assertTrue(dao.items.value.isEmpty())
        assertEquals("The Matrix", scanned().item.title)
        assertTrue(covers.files.isNotEmpty())

        viewModel.endScanSession()
        assertTrue(dao.items.value.isEmpty())
        assertTrue(covers.files.isEmpty())
    }

    @Test
    fun scan_savesCatalogDetails() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        viewModel.onScanResult(scan)
        viewModel.saveScan()

        val saved = dao.items.value.single()
        assertEquals("Lana Wachowski", saved.director)
        assertEquals("Keanu Reeves", saved.cast)
        assertEquals(136, saved.runtimeMinutes)
    }

    @Test
    fun chooseMatch_fetchesTheNewTitlesDetails() {
        lookup.details[604] = Details(director = "The Wachowskis", genres = "Action")
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        viewModel.onScanResult(scan)
        viewModel.saveScan()
        viewModel.openMatchPicker()
        viewModel.chooseMatch(reloaded)

        val saved = dao.items.value.single()
        assertEquals("The Matrix Reloaded", saved.title)
        assertEquals("The Wachowskis", saved.director)
        assertEquals("Action", saved.genres)
        assertNull(saved.cast)
    }

    @Test
    fun preview_notesTagsAndMatchAreSavedWithIt() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        viewModel.onScanResult(scan)
        viewModel.createTag("Bin 3") { viewModel.setScanTag(it, true) }
        viewModel.setScanNotes("Disc 2 scratched")
        viewModel.openMatchPicker()
        viewModel.chooseMatch(reloaded)
        assertTrue(dao.items.value.isEmpty())
        assertTrue(tagDao.links.value.isEmpty())

        viewModel.saveScan()
        val saved = dao.items.value.single()
        assertEquals("The Matrix Reloaded", saved.title)
        assertEquals("Disc 2 scratched", saved.notes)
        // The first match's details went with it; the new match has none here.
        assertNull(saved.director)
        assertNull(saved.runtimeMinutes)
        assertEquals(setOf(ItemTag(1, tagNamed("Bin 3").id), ItemTag(1, tagNamed("movie").id)), tagDao.links.value)
        assertEquals(setOf(saved.coverPath, saved.boxArtPath), covers.files)
    }

    @Test
    fun failedScan_reportsErrorAndSavesNothing() {
        viewModel.onScanResult(ScanResult.Failure("boom"))

        assertEquals(ScanStatus.Failed("boom"), viewModel.status.value)
        assertTrue(dao.items.value.isEmpty())
    }

    @Test
    fun delete_removesItemAndClearsItsStatus() {
        scanAndSave(scan)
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
        useClaude()
        scanAndSave(scan)

        val saved = dao.items.value.single()
        assertEquals("The Matrix", saved.title)
        assertEquals("https://img/x.jpg", saved.coverUrl)
        assertNull(saved.coverPath)
    }

    @Test
    fun delete_removesSavedCover() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        scanAndSave(scan)
        viewModel.delete(dao.items.value.single())
        keepLastChange()

        assertTrue(covers.files.isEmpty())
    }

    @Test
    fun nothingIsDownloadedAtStartup() {
        dao.items.value = listOf(Item(7, "1", "UPC-A", "Product", 0, title = "T", coverUrl = "https://img/t.jpg"))
        LibraryViewModel(dao, settings, lookup, covers, tagDao, tagPhotos, photos, clock = { 1_000L })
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
        val sample = Item(5, "SAMPLE-001", "Sample", "Movie", 0, title = "The Matrix", year = 1999, category = "movie")
        dao.items.value = listOf(sample)

        viewModel.ensureArtwork(sample)
        assertTrue(lookup.titleLookups.isEmpty())

        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        lookup.result = MetadataResult.NotFound("no")
        viewModel.ensureArtwork(sample)
        viewModel.ensureArtwork(sample)
        assertEquals(listOf("The Matrix" to 1999), lookup.titleLookups)
    }

    @Test
    fun ensureArtwork_titleLookupFillsPoster() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        val sample = Item(5, "SAMPLE-001", "Sample", "Movie", 0, title = "The Matrix", year = 1999, category = "movie")
        dao.items.value = listOf(sample)

        viewModel.ensureArtwork(sample)

        val saved = dao.items.value.single()
        assertEquals(603L, saved.tmdbId)
        assertEquals("/covers/5.jpg", saved.coverPath)
    }

    @Test
    fun sampleMovies_addOnceAndRemove() {
        viewModel.addSamples(SampleSet.Movies)
        viewModel.addSamples(SampleSet.Movies)
        assertEquals(250, dao.items.value.size)
        assertTrue(dao.items.value.all { it.barcode.startsWith("SAMPLE-") && it.title != null })

        viewModel.addSamples(SampleSet.Books)
        viewModel.addSamples(SampleSet.ComputerParts)
        // Adding movies again doesn't touch the other sets.
        viewModel.addSamples(SampleSet.Movies)
        val books = dao.items.value.filter { it.category == "book" }
        assertEquals(SampleSet.Books.items.size, books.size)
        assertEquals("Frank Herbert", books.single { it.title == "Dune" }.author)
        assertEquals(250 + SampleSet.Books.items.size + SampleSet.ComputerParts.items.size, dao.items.value.size)

        // Computer parts are tagged Computer parts › their kind.
        val parent = tagNamed("Computer parts")
        val gpu = tagNamed("Graphics card")
        assertEquals(parent.id, gpu.parentId)
        val card = dao.items.value.single { it.title == "NVIDIA GeForce RTX 4070" }
        assertTrue(ItemTag(card.id, gpu.id) in tagDao.links.value)
        assertEquals("misc", card.category)
        val dune = books.single { it.title == "Dune" }
        assertTrue(ItemTag(dune.id, tagNamed("book").id) in tagDao.links.value)

        scanAndSave(scan)
        viewModel.removeSamples()
        assertEquals(listOf("883929140855"), dao.items.value.map { it.barcode })
    }

    private fun scanWithLookup() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        scanAndSave(scan)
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
        scanAndSave(scan)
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
        assertEquals("/covers/draft1-box-1000.jpg", saved.boxArtPath)
        assertEquals("/covers/draft1-poster-1000.jpg", saved.coverPath)
    }

    @Test
    fun lookup_withNoWorkingBoxArt_keepsPosterOnly() {
        covers.brokenUrls += listOf("https://shop/dead.jpg", "https://shop/case.jpg")
        scanWithLookup()

        val saved = dao.items.value.single()
        assertNull(saved.boxArtUrl)
        assertEquals("/covers/draft1-poster-1000.jpg", saved.coverPath)
    }

    @Test
    fun changingMatch_keepsBoxArt() {
        scanWithLookup()
        viewModel.openMatchPicker(dao.items.value.single())
        viewModel.chooseMatch(reloaded)

        val saved = dao.items.value.single()
        assertEquals("The Matrix Reloaded", saved.title)
        assertEquals("/covers/draft1-box-1000.jpg", saved.boxArtPath)
    }

    @Test
    fun delete_removesBoxArtToo() {
        scanWithLookup()
        viewModel.delete(dao.items.value.single())
        keepLastChange()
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

    /** The tag saved for [name] (tag names are stored lowercase). */
    private fun tagNamed(name: String) = tagDao.tags.value.single { it.name == normalTagName(name) }

    /** Tags other than the reserved movie (id 1) and book (id 2) tags. */
    private fun userTags() = tagDao.tags.value.filter { it.reserved == null }

    @Test
    fun tags_carryOverOnlyWithScanAnother() {
        viewModel.onScanResult(scan)
        viewModel.createTag("Bin 3") { viewModel.setScanTag(it, true) }
        val bin = tagNamed("Bin 3")
        var scans = 0
        viewModel.scanAnother { scans++ }
        assertEquals(1, scans)
        assertEquals(setOf(ItemTag(1, bin.id)), tagDao.links.value)

        // The next scan starts with the carried tag.
        viewModel.onScanResult(ScanResult.Success("5051892000001", "EAN-13", "Product"))
        assertEquals(setOf(bin.id), scanned().draftTags.ids)
        viewModel.saveScan()
        assertTrue(ItemTag(2, bin.id) in tagDao.links.value)

        // Plain Save, then leaving: nothing carries over.
        viewModel.endScanSession()
        viewModel.onScanResult(ScanResult.Success("5051892000002", "EAN-13", "Product"))
        assertTrue(scanned().draftTags.ids.isEmpty())
    }

    @Test
    fun removingTagFromSavedScan_untagsItem() {
        scanAndSave()
        viewModel.createTag("Bin 3") { viewModel.setScanTag(it, true) }
        assertEquals(1, tagDao.links.value.size)
        viewModel.setScanTag(tagNamed("Bin 3").id, false)
        assertTrue(tagDao.links.value.isEmpty())
    }

    @Test
    fun createTag_reusesExistingNameIgnoringCase() {
        val ids = mutableListOf<Long>()
        viewModel.createTag("Box 1") { ids += it }
        viewModel.createTag("  box 1 ") { ids += it }
        viewModel.createTag("   ") { ids += it }
        assertEquals(listOf(3L, 3L), ids)
        assertEquals(1, userTags().size)
    }

    @Test
    fun renameTag_refusesNameOfAnotherTag() {
        viewModel.createTag("Box 1")
        viewModel.createTag("Box 2")
        val results = mutableListOf<Boolean>()
        viewModel.renameTag(4, "BOX 1") { results += it }
        viewModel.renameTag(4, "Shelf") { results += it }
        viewModel.renameTag(4, "Movie") { results += it }
        assertEquals(listOf(false, true, false), results)
        assertEquals(listOf("box 1", "shelf"), userTags().map { it.name })
    }

    @Test
    fun movieTag_canBeRenamedAndDeleted_andComesBackWithTheNextMovie() {
        val ids = mutableListOf<Long>()
        viewModel.createTag("Movie") { ids += it }
        assertEquals(listOf(1L), ids)

        // Renamed, it still marks movies.
        val results = mutableListOf<Boolean>()
        viewModel.renameTag(1, "Films") { results += it }
        assertEquals(listOf(true), results)
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        scanAndSave(scan)
        val item = dao.items.value.single()
        assertEquals(Category.Movie, item.kind)
        assertEquals(listOf("films"), runBlocking { tagDao.observeTagsForItem(item.id).first() }.filter { it.parentId == null }.map { it.name })

        // Deleted, its items stop being movies.
        viewModel.deleteTag(1)
        assertNull(tagDao.tags.value.firstOrNull { it.reserved == "movie" })
        assertEquals(Category.Misc, dao.items.value.single().kind)

        // Tagging it "movie" again recreates the auto-generated tag.
        viewModel.createTag("movie") { viewModel.setItemTag(item.id, it, true) }
        assertEquals("movie", tagDao.tags.value.single { it.reserved == "movie" }.name)
        assertEquals(Category.Movie, dao.items.value.single().kind)
    }

    @Test
    fun saveItemEdits_renamesAndSetsExactlyTheChosenTags() {
        scanAndSave(scan)
        val id = dao.items.value.single().id
        viewModel.createTag("Box 1") { viewModel.setItemTag(id, it, true) }
        viewModel.createTag("Shelf")
        var done = false
        viewModel.saveItemEdits(id, "  The Matrix (4K)  ", setOf(tagNamed("shelf").id, 1L)) { done = true }
        assertTrue(done)
        assertEquals("The Matrix (4K)", dao.items.value.single().title)
        val names = runBlocking { tagDao.observeTagsForItem(id).first() }.map { it.name }.toSet()
        assertEquals(setOf("shelf", "movie"), names)
        assertEquals(Category.Movie, dao.items.value.single().kind)

        // A blank title is ignored; dropping movie makes it Other.
        viewModel.saveItemEdits(id, " ", setOf(tagNamed("shelf").id))
        assertEquals("The Matrix (4K)", dao.items.value.single().title)
        assertEquals(Category.Misc, dao.items.value.single().kind)
    }

    @Test
    fun movieAndBookTags_arentCreatedAtStartup() {
        tagDao.tags.value = emptyList()
        LibraryViewModel(dao, settings, lookup, covers, tagDao, tagPhotos, photos, clock = { 1_000L })
        assertTrue(tagDao.tags.value.isEmpty())
    }

    @Test
    fun itemNotes_areSavedAfterTypingPauses() {
        scanAndSave(scan)
        viewModel.setItemNotes(1, "Disc ")
        viewModel.setItemNotes(1, "Disc 2 scratched")
        assertNull(dao.items.value.single().notes)

        dispatcher.scheduler.advanceUntilIdle()
        assertEquals("Disc 2 scratched", dao.items.value.single().notes)

        viewModel.setItemNotes(1, "  ")
        dispatcher.scheduler.advanceUntilIdle()
        assertNull(dao.items.value.single().notes)
    }

    @Test
    fun lookup_keepsNotesSavedMeanwhile() {
        dao.items.value = listOf(Item(1, scan.rawValue, "UPC-A", "Product", 0, notes = "Shelf B"))
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        scanAndSave(scan)
        assertEquals("The Matrix", dao.items.value.single().title)
        assertEquals("Shelf B", dao.items.value.single().notes)
    }

    @Test
    fun deleteTag_keepsItemsAndRemovesAnOldPhoto() {
        scanAndSave(scan)
        viewModel.createTag("Bin") { viewModel.setItemTag(1, it, true) }
        // Uri can't be built in JVM tests, so attach the photo directly.
        runBlocking { tagDao.update(tagNamed("Bin").copy(photoPath = "/tag-photos/1.jpg")) }

        viewModel.deleteTag(3)
        assertTrue(userTags().isEmpty())
        assertTrue(tagDao.links.value.isEmpty())
        assertEquals(1, dao.items.value.size)
        // The photo goes only once Undo is no longer offered.
        assertTrue(tagPhotos.deleted.isEmpty())
        keepLastChange()
        assertEquals(listOf("/tag-photos/1.jpg"), tagPhotos.deleted)
    }

    /** The snackbar times out: the last change stays. */
    private fun keepLastChange() = viewModel.keepChange(viewModel.undo.value!!.id)

    private fun undoLastChange() = viewModel.undo(viewModel.undo.value!!.id)

    @Test
    fun undo_putsBackDeletedItems_tags_andBins() {
        useClaude()
        scanAndSave(scan)
        val item = dao.items.value.single()
        viewModel.createTag("Shelf") { viewModel.setItemTag(item.id, it, true) }
        val shelf = tagNamed("Shelf")
        val linksBefore = tagDao.links.value
        var binId = 0L
        viewModel.createBin("") { binId = it }
        viewModel.moveItemsToBin(setOf(item.id), binId)
        val binnedAt = dao.items.value.single().binnedAt
        val coversBefore = covers.files.toSet()

        // Deleting an item, then Undo: it's back with its tags, bin and artwork.
        viewModel.delete(dao.items.value.single())
        assertTrue(dao.items.value.isEmpty())
        assertEquals("Deleted “${item.title ?: item.barcode}”", viewModel.undo.value!!.message)
        undoLastChange()
        assertNull(viewModel.undo.value)
        assertEquals(item.id, dao.items.value.single().id)
        assertEquals(binId, dao.items.value.single().binId)
        assertEquals(linksBefore, tagDao.links.value)
        assertEquals(coversBefore, covers.files)

        // Untagging, then Undo.
        viewModel.removeTagsFromItems(setOf(item.id), setOf(shelf.id))
        assertTrue(tagDao.links.value.none { it.tagId == shelf.id })
        undoLastChange()
        assertEquals(linksBefore, tagDao.links.value)

        // Taking it out of its bin, then Undo: back in, with the same Binned date.
        viewModel.moveItemsToBin(setOf(item.id), null)
        assertNull(dao.items.value.single().binId)
        undoLastChange()
        assertEquals(binId, dao.items.value.single().binId)
        assertEquals(binnedAt, dao.items.value.single().binnedAt)

        // Deleting the bin, then Undo: the bin and its contents are back.
        viewModel.deleteBin(binId)
        assertTrue(tagDao.bins.value.isEmpty())
        undoLastChange()
        assertEquals(binId, tagDao.bins.value.single().id)
        assertEquals(binId, dao.items.value.single().binId)

        // Deleting the tag, then Undo.
        viewModel.deleteTag(shelf.id)
        undoLastChange()
        assertEquals(shelf, tagNamed("Shelf"))
        assertEquals(linksBefore, tagDao.links.value)

        // A new change ends the last offer: its cleanup runs then.
        viewModel.delete(dao.items.value.single())
        viewModel.createBin("") { }
        viewModel.deleteBin(tagDao.bins.value.last().id)
        assertTrue(covers.files.isEmpty())
    }

    @Test
    fun scan_opensABinByItsCode_andAnItemAlreadyInTheLibrary() {
        val qr = ScanResult.Success("https://example.com/box/3", "QR code", "URL")
        var binId: Long? = null
        viewModel.addBin(qr) { id, _ -> binId = id }
        val targets = mutableListOf<ScanTarget>()
        viewModel.onScanResult(qr) { targets += it }
        assertEquals(listOf<ScanTarget>(ScanTarget.OpenBin(binId!!)), targets)

        // A new code goes to the scan screen; once saved with a title, scanning it opens the item.
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        viewModel.onScanResult(scan) { targets += it }
        viewModel.saveScan()
        viewModel.onScanResult(scan) { targets += it }
        val id = dao.items.value.single().id
        assertEquals(listOf(ScanTarget.OpenBin(binId!!), ScanTarget.Screen, ScanTarget.OpenItem(id)), targets)
    }
    @Test
    fun bins_areAddedByScanning_namedAndGivenTags() {
        scanAndSave(scan)
        val results = mutableListOf<Pair<Long?, String?>>()
        viewModel.addBin(scan) { id, problem -> results += id to problem }
        val qr = ScanResult.Success("BIN-1", "QR code", "Text")
        viewModel.addBin(qr) { id, problem -> results += id to problem }
        viewModel.addBin(qr) { id, problem -> results += id to problem }
        val bin = tagDao.bins.value.single()
        assertTrue(results[0].second!!.contains("in your library"))
        assertEquals(listOf<Pair<Long?, String?>>(bin.id to null, bin.id to null), results.drop(1))

        viewModel.renameBin(bin.id, " Garage shelf ")
        assertEquals("Garage shelf", tagDao.bins.value.single().label)
        viewModel.renameBin(bin.id, "")
        assertEquals("BIN-1", tagDao.bins.value.single().label)

        // Items are in one bin at a time; deleting the bin leaves them in none.
        val itemId = dao.items.value.single().id
        viewModel.moveItemsToBin(setOf(itemId), bin.id)
        assertEquals(bin.id, dao.items.value.single().binId)
        assertEquals(2_000L, dao.items.value.single().binnedAt)
        assertEquals(1, tagDao.bins.value.size)
        viewModel.addBin(ScanResult.Success("BIN-2", "QR code", "Text")) { id, _ -> results += id to null }
        val other = tagDao.bins.value.single { it.code == "BIN-2" }
        // Moving counts as an update of the bin left and the bin entered.
        tagDao.bins.value = tagDao.bins.value.map { it.copy(updatedAt = 0) }
        viewModel.moveItemsToBin(setOf(itemId), other.id)
        assertEquals(listOf(1_000L, 1_000L), tagDao.bins.value.map { it.updatedAt })
        assertEquals(other.id, dao.items.value.single().binId)
        viewModel.deleteBin(other.id)
        assertNull(dao.items.value.single().binId)
        assertEquals(listOf("BIN-1"), tagDao.bins.value.map { it.code })
    }

    @Test
    fun bins_sortByName_created_orUpdated() {
        fun bin(id: Long, name: String, created: Long, updated: Long) =
            BinWithCount(Bin(id = id, code = "C$id", name = name, createdAt = created, updatedAt = updated), 0)
        val bins = listOf(bin(1, "garage", 10, 50), bin(2, "Attic", 20, 30), bin(3, "basement", 30, 40))
        assertEquals(listOf(2L, 3L, 1L), sortBins(bins, BinSort.Name, ascending = true).map { it.bin.id })
        assertEquals(listOf(3L, 2L, 1L), sortBins(bins, BinSort.Created, ascending = false).map { it.bin.id })
        assertEquals(listOf(1L, 3L, 2L), sortBins(bins, BinSort.Updated, ascending = false).map { it.bin.id })
    }

    @Test
    fun bins_addedInTheApp_getTheNextBinNumber_neverReused_namesCanRepeat_andCodesCanBeLinked() {
        scanAndSave(scan)
        var newId: Long? = null
        viewModel.createBin(" Attic ") { newId = it }
        viewModel.createBin("BIN-002") {}
        viewModel.createBin("Attic") {}
        val attic = tagDao.getBinNow(newId!!)
        assertEquals("BIN-001", attic.code)
        assertEquals("Attic", attic.label)
        // A name that's just the code leaves the bin unnamed; names can repeat, codes can't.
        val second = tagDao.bins.value.single { it.code == "BIN-002" }
        assertNull(second.name)
        assertEquals("BIN-002", second.label)
        assertEquals(listOf("Attic", "BIN-002", "Attic"), tagDao.bins.value.map { it.label })
        assertEquals("BIN-003", tagDao.bins.value.last().code)

        val problems = mutableListOf<String>()
        viewModel.setBinCode(attic.id, ScanResult.Success("BIN-9", "QR code", "Text")) { problems += it }
        assertEquals("BIN-9", tagDao.getBinNow(attic.id).code)
        // Another bin can't take it, nor can an item's barcode be used.
        viewModel.setBinCode(second.id, ScanResult.Success("BIN-9", "QR code", "Text")) { problems += it }
        viewModel.setBinCode(second.id, scan) { problems += it }
        assertEquals(2, problems.size)
        assertEquals("BIN-002", tagDao.getBinNow(second.id).code)
        viewModel.setBinCode(attic.id, null) { problems += it }
        assertNull(tagDao.getBinNow(attic.id).code)
        // Numbers aren't reused, even after the newest bin is deleted.
        viewModel.createBin("") {}
        val fourth = tagDao.bins.value.last()
        assertEquals("BIN-004", fourth.code)
        viewModel.deleteBin(fourth.id)
        viewModel.createBin("") {}
        assertEquals("BIN-005", tagDao.bins.value.last().code)

        viewModel.renameBins(mapOf(attic.id to "Box", second.id to " box "))
        assertEquals(listOf("Box", "box"), listOf(tagDao.getBinNow(attic.id).label, tagDao.getBinNow(second.id).label))
        assertEquals("BIN-004", nextBinCode(listOf("bin-001", null, "BIN-003")))
        assertEquals("BIN-012", nextBinCode(listOf("BIN-002", "BIN-011"), lastNumber = 9))
        assertEquals("BIN-008", nextBinCode(listOf("BIN-002"), lastNumber = 7))
    }

    @Test
    fun tags_getDifferentColorsUntilThePaletteRunsOut_andCanBeRecolored() {
        // Movie and book already have colors 0 and 1.
        repeat(TAG_COLOR_COUNT - 2) { viewModel.createTag("Tag $it") }
        val colors = tagDao.tags.value.map { it.color }
        assertEquals((0 until TAG_COLOR_COUNT).toSet(), colors.filterNotNull().toSet())
        assertEquals(TAG_COLOR_COUNT, colors.size)

        viewModel.setTagColor(tagNamed("tag 0").id, 5)
        assertEquals(5, tagNamed("tag 0").color)
        viewModel.setTagColor(tagNamed("tag 0").id, TAG_COLOR_COUNT)
        assertEquals(5, tagNamed("tag 0").color)
    }

    @Test
    fun duplicateSiblingTags_areMerged() = runBlocking {
        // Saved by the old race: the fake DAO's insert refuses duplicates, so add them directly.
        val comedy1 = 101L
        val comedy2 = 102L
        val sub = 103L
        val otherParent = 104L
        tagDao.tags.value += listOf(
            Tag(id = comedy1, name = "comedy", parentId = 1, createdAt = 0, color = 0, notes = "funny"),
            Tag(id = comedy2, name = "comedy", parentId = 1, createdAt = 0, color = 1),
            Tag(id = sub, name = "dark", parentId = comedy2, createdAt = 0, color = 2),
            Tag(id = otherParent, name = "comedy", createdAt = 0, color = 3),
        )
        tagDao.addLink(10, comedy1)
        tagDao.addLink(11, comedy2)
        tagDao.addLink(10, comedy2)

        viewModel.mergeDuplicateTags()

        val comedies = tagDao.tags.value.filter { it.name == "comedy" }
        assertEquals(setOf(comedy1, otherParent), comedies.map { it.id }.toSet())
        assertEquals("funny", comedies.single { it.id == comedy1 }.notes)
        assertEquals(setOf(10L, 11L), tagDao.links.value.filter { it.tagId == comedy1 }.map { it.itemId }.toSet())
        assertEquals(comedy1, tagDao.tags.value.single { it.id == sub }.parentId)
    }

    @Test
    fun openingATag_recordsWhenItWasViewed() {
        assertNull(tagNamed("movie").lastViewedAt)
        viewModel.markTagViewed(tagNamed("movie").id)
        assertEquals(1_000L, tagNamed("movie").lastViewedAt)
    }

    @Test
    fun tagsSavedWithoutAColor_getOneAtStartup() {
        runBlocking { tagDao.insert(Tag(name = "old", createdAt = 0)) }
        LibraryViewModel(dao, settings, lookup, covers, tagDao, tagPhotos, photos, clock = { 1_000L })
        assertTrue(tagNamed("old").color in 0 until TAG_COLOR_COUNT)
    }

    @Test
    fun scan_addsGenreTagsUnderMovieOnSave() {
        lookup.result = (lookup.result as MetadataResult.Found).copy(
            details = Details(genres = "Action, Science Fiction, Thriller, Drama"),
        )
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        viewModel.onScanResult(scan)

        // Shown as draft chips (at most three) until saved; nothing is created yet.
        assertEquals(listOf("action", "science fiction", "thriller"), scanned().draftTags.genres)
        assertEquals(emptyList<Tag>(), userTags())

        // Removing one before saving drops it.
        viewModel.setScanTag(genreChipId(2), false)
        viewModel.saveScan()

        val movie = tagNamed("movie")
        assertEquals(listOf("action", "science fiction"), userTags().map { it.name })
        assertTrue(userTags().all { it.parentId == movie.id })
        assertEquals(
            setOf(ItemTag(1, movie.id), ItemTag(1, tagNamed("action").id), ItemTag(1, tagNamed("science fiction").id)),
            tagDao.links.value,
        )
        assertEquals("movie", dao.items.value.single().category)
    }

    @Test
    fun scan_genresAreDroppedWhenTheKindChanges() {
        lookup.result = (lookup.result as MetadataResult.Found).copy(details = Details(genres = "Action"))
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        viewModel.onScanResult(scan)
        assertEquals(listOf("action"), scanned().draftTags.genres)

        viewModel.setScanTag(tagNamed("movie").id, false)
        viewModel.setScanTag(tagNamed("book").id, true)
        assertTrue("action" !in scanned().draftTags.genres)
    }

    @Test
    fun tags_areSavedLowercase() {
        viewModel.createTag("  Box ONE ")
        viewModel.createTag("Fiction", parentId = 1)
        assertEquals(listOf("box one", "fiction"), userTags().map { it.name })
        viewModel.renameTag(3, "Shelf B")
        assertEquals("shelf b", userTags().first().name)
    }

    @Test
    fun createTag_slashIsJustPartOfTheName() {
        viewModel.createTag("Movies/Fiction")
        assertEquals(listOf("movies/fiction"), userTags().map { it.name })
        assertNull(userTags().single().parentId)
    }

    @Test
    fun createTag_subTagNamesAreUniqueOnlyAmongSiblings() {
        val ids = mutableListOf<Long>()
        viewModel.createTag("Films")
        viewModel.createTag("Novels")
        viewModel.createTag("Favorite", parentId = 3) { ids += it }
        viewModel.createTag("favorite ", parentId = 3) { ids += it }
        viewModel.createTag("Favorite", parentId = 4) { ids += it }
        viewModel.createTag("Favorite") { ids += it }
        assertEquals(listOf(5L, 5L, 6L, 7L), ids)
        assertEquals(listOf(null, null, 3L, 4L, null), userTags().map { it.parentId })
    }

    @Test
    fun renameTag_refusesASiblingsName() {
        viewModel.createTag("Films")
        viewModel.createTag("Fiction", parentId = 3)
        viewModel.createTag("Kids", parentId = 3)
        viewModel.createTag("Fiction")
        val results = mutableListOf<Boolean>()
        viewModel.renameTag(5, "fiction") { results += it }
        viewModel.renameTag(6, "Kids") { results += it }
        viewModel.renameTag(4, "Sci-fi / fantasy") { results += it }
        assertEquals(listOf(false, true, true), results)
        assertEquals(listOf("films", "sci-fi / fantasy", "kids", "kids"), userTags().map { it.name })
    }

    @Test
    fun parentTag_countsAndListsSubTagItems() = kotlinx.coroutines.test.runTest(dispatcher) {
        scanAndSave(scan)
        viewModel.createTag("Fiction", parentId = 1) { viewModel.setItemTag(1, it, true) }
        val counts = tagDao.observeTagsWithCounts().first().associate { it.tag.name to it.itemCount }
        assertEquals(mapOf("book" to 0, "fiction" to 1, "movie" to 1), counts)
        assertEquals(1, tagDao.observeItemsForTag(1).first().size)
        // Tagged with a sub-tag of movie, so it's a movie.
        assertEquals("movie", dao.items.value.single().category)
    }

    @Test
    fun deleteTag_removesSubTagsButKeepsSiblings() {
        scanAndSave(scan)
        viewModel.createTag("Fiction", parentId = 1)
        viewModel.createTag("Sci-fi", parentId = 3) { viewModel.setItemTag(1, it, true) }
        viewModel.createTag("Kids", parentId = 1)
        assertEquals("movie", dao.items.value.single().category)
        viewModel.deleteTag(3)
        assertEquals(listOf("kids"), userTags().map { it.name })
        assertTrue(tagDao.links.value.isEmpty())
        assertEquals(1, dao.items.value.size)
        assertEquals("misc", dao.items.value.single().category)
    }

    @Test
    fun deleteItem_removesItsTagLinks() {
        scanAndSave(scan)
        viewModel.createTag("Bin") { viewModel.setItemTag(1, it, true) }
        viewModel.delete(dao.items.value.single())
        assertTrue(tagDao.links.value.isEmpty())
        assertEquals(1, userTags().size)
    }

    private fun savedMatrix(): Item {
        val item = Item(
            1, scan.rawValue, "UPC-A", "Product", 0, title = "The Matrix", tmdbId = 603, tmdbType = "movie", category = "movie",
            coverUrl = "https://img/x.jpg", coverPath = "/covers/1.jpg",
            boxArtUrl = "https://shop/a.jpg", boxArtPath = "/covers/1-box.jpg", notes = "Shelf B",
        )
        dao.items.value = listOf(item)
        covers.files += listOf("/covers/1.jpg", "/covers/1-box.jpg")
        return item
    }

    @Test
    fun artworkPicker_listsPosters() {
        viewModel.openArtworkPicker(savedMatrix())
        assertEquals(
            ArtworkChoices.Loaded(listOf("https://img/p1.jpg", "https://img/p2.jpg")),
            viewModel.artworkPicker.value!!.posters,
        )
    }

    @Test
    fun artworkPicker_withoutMatch_explainsMissingPosters() {
        val item = Item(1, scan.rawValue, "UPC-A", "Product", 0, category = "movie")
        dao.items.value = listOf(item)
        viewModel.openArtworkPicker(item)
        assertTrue(viewModel.artworkPicker.value!!.posters is ArtworkChoices.Failed)
    }

    @Test
    fun choosePoster_dropsBoxArtSoThePosterShows() {
        viewModel.openArtworkPicker(savedMatrix())
        viewModel.chooseArtwork("https://img/p2.jpg")

        val saved = dao.items.value.single()
        assertEquals("https://img/p2.jpg", saved.coverUrl)
        assertEquals("/covers/1-poster-1000.jpg", saved.coverPath)
        assertNull(saved.boxArtUrl)
        assertNull(saved.boxArtPath)
        assertEquals("Shelf B", saved.notes)
        assertEquals(setOf("/covers/1-poster-1000.jpg"), covers.files)
        assertNull(viewModel.artworkPicker.value)
    }

    @Test
    fun chooseArtwork_failedDownloadKeepsPickerOpenWithError() {
        val item = savedMatrix()
        viewModel.openArtworkPicker(item)
        covers.brokenUrls += "https://img/p2.jpg"
        viewModel.chooseArtwork("https://img/p2.jpg")

        assertEquals(item, dao.items.value.single())
        val picker = viewModel.artworkPicker.value!!
        assertTrue(picker.error != null)
        assertTrue(!picker.saving)
    }

    @Test
    fun bookScan_usesOpenLibraryWithoutTmdbKey() {
        viewModel.setLookupOn(true)
        useClaude(Classification(Category.Book))
        scanAndSave(ScanResult.Success("9780441013593", "EAN-13", "ISBN"))

        val saved = dao.items.value.single()
        assertEquals("book", saved.category)
        assertEquals("Dune", saved.title)
        assertEquals("Frank Herbert", saved.author)
        assertEquals("/covers/draft1-poster-1000.jpg", saved.coverPath)
        assertEquals(listOf("9780441013593"), lookup.bookLookups)
    }

    @Test
    fun bookScan_blankCover_triesNextCover() {
        viewModel.setLookupOn(true)
        useClaude(Classification(Category.Book))
        covers.brokenUrls += "https://covers/dune.jpg"
        lookup.bookResult = MetadataResult.Found(
            "Dune", 1965, "https://covers/dune.jpg", null, null, "Dune",
            moreCoverUrls = listOf("https://books.google/dune.jpg"),
        )
        scanAndSave(ScanResult.Success("9780441013593", "EAN-13", "ISBN"))

        val saved = dao.items.value.single()
        assertEquals("https://books.google/dune.jpg", saved.coverUrl)
        assertEquals("/covers/draft1-poster-1000.jpg", saved.coverPath)
    }

    @Test
    fun bookScan_noUsableCover_keepsNoCoverLink() {
        viewModel.setLookupOn(true)
        useClaude(Classification(Category.Book))
        covers.brokenUrls += "https://covers/dune.jpg"
        scanAndSave(ScanResult.Success("9780441013593", "EAN-13", "ISBN"))

        val saved = dao.items.value.single()
        assertNull(saved.coverUrl)
        assertNull(saved.coverPath)
    }

    @Test
    fun miscScan_savesProductPhotoAsArtwork() {
        viewModel.setLookupOn(true)
        lookup.productResult = MetadataResult.Found(
            "HDMI cable 2m", null, null, null, null, "HDMI cable 2m", boxArtUrls = listOf("https://shop/hdmi.jpg"),
        )
        scanAndSave(ScanResult.Success("0123456789012", "UPC-A", "Product"))

        val saved = dao.items.value.single()
        assertEquals("misc", saved.category)
        assertEquals("HDMI cable 2m", saved.title)
        assertEquals("https://shop/hdmi.jpg", saved.boxArtUrl)
        assertEquals("/covers/draft1-box-1000.jpg", saved.boxArtPath)
    }

    @Test
    fun artworkPicker_offersBookCoversAndProductPhotos() {
        val book = Item(1, "9780441013593", "EAN-13", "ISBN", 0, category = "book")
        val misc = Item(2, "0123456789012", "UPC-A", "Product", 0, category = "misc")
        dao.items.value = listOf(book, misc)
        viewModel.openArtworkPicker(book)
        assertEquals(ArtworkChoices.Loaded(listOf("https://covers/1.jpg")), viewModel.artworkPicker.value!!.posters)
        viewModel.openArtworkPicker(misc)
        assertEquals(ArtworkChoices.Loaded(listOf("https://shop/1.jpg")), viewModel.artworkPicker.value!!.posters)
    }

    @Test
    fun photo_otherItem_isSavedWithACopyOfThePhotoAndClaudesTag() = kotlinx.coroutines.test.runTest(dispatcher) {
        photos.suggestions = listOf(PhotoSuggestion("HDMI cable 2m", classification = Classification(Category.Misc, "cables")))
        viewModel.setAnthropicKey("good")
        viewModel.identifyPhoto("/item-photos/1.jpg")
        val add = viewModel.photoAdd.value!!
        assertEquals(PhotoAddState.Listed, add.state)
        assertEquals(listOf("HDMI cable 2m"), add.items.map { it.title })

        var savedIds: List<Long>? = null
        viewModel.savePhotoAdd { savedIds = it }

        val saved = dao.items.value.single()
        assertEquals(listOf(saved.id), savedIds)
        assertEquals("", saved.barcode)
        assertEquals("misc", saved.category)
        assertEquals("HDMI cable 2m", saved.title)
        assertEquals("/item-photos/copy-1.jpg", saved.coverPath)
        assertEquals(listOf("cables"), userTags().map { it.name })
        assertNull(viewModel.photoAdd.value)
        // The original photo goes once each item has its copy.
        assertTrue("/item-photos/1.jpg" in tagPhotos.deleted)
    }

    @Test
    fun photo_severalItems_areAllAdded_andUnknownOnesAreUncategorized() = kotlinx.coroutines.test.runTest(dispatcher) {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        viewModel.setAnthropicKey("good")
        photos.suggestions = listOf(
            PhotoSuggestion("Dune", "Frank Herbert", Classification(Category.Book)),
            PhotoSuggestion("The Matrix", classification = Classification(Category.Movie)),
            PhotoSuggestion("Mystery box"),
            PhotoSuggestion("Lamp"),
        )
        viewModel.identifyPhoto("/item-photos/1.jpg")
        // Looked up while reviewing.
        val items = viewModel.photoAdd.value!!.items
        assertEquals(1965, items[0].match?.year)
        assertEquals(603L, items[1].match?.tmdbId)
        assertNull(items[2].match)

        // A wrong one is removed.
        viewModel.removePhotoItem(items[3].key)
        viewModel.createTag("Shelf 2") { viewModel.setPhotoTag(it, true) }
        var savedIds: List<Long> = emptyList()
        viewModel.savePhotoAdd { savedIds = it }

        assertEquals(3, savedIds.size)
        val byTitle = dao.items.value.associateBy { it.title }
        assertEquals(setOf("Dune", "The Matrix", "Mystery box"), byTitle.keys)
        assertEquals(Category.Book, byTitle.getValue("Dune").kind)
        assertEquals(Category.Movie, byTitle.getValue("The Matrix").kind)
        assertEquals("Lana Wachowski", byTitle.getValue("The Matrix").director)
        assertEquals(Category.Misc, byTitle.getValue("Mystery box").kind)
        // Official covers where found; a copy of the photo otherwise.
        assertTrue(byTitle.getValue("Dune").coverPath!!.startsWith("/covers/"))
        assertTrue(byTitle.getValue("Mystery box").coverPath!!.startsWith("/item-photos/copy-"))
        val uncategorized = tagDao.tags.value.single { it.reserved == UNCATEGORIZED }
        val shelf = tagNamed("shelf 2")
        fun tagsOf(title: String) = runBlocking { tagDao.observeTagsForItem(byTitle.getValue(title).id).first() }.map { it.id }.toSet()
        assertEquals(setOf(uncategorized.id, shelf.id), tagsOf("Mystery box"))
        assertTrue(shelf.id in tagsOf("Dune") && shelf.id in tagsOf("The Matrix"))
    }

    @Test
    fun addingFromABinsPage_putsNewItemsInThatBin() = kotlinx.coroutines.test.runTest(dispatcher) {
        val binId = tagDao.insertBin(Bin(code = "BIN-001", createdAt = 0))
        photos.suggestions = listOf(PhotoSuggestion("Lamp"), PhotoSuggestion("Rug"))
        viewModel.setAnthropicKey("good")
        viewModel.setAddingToBin(binId)
        viewModel.identifyPhoto("/item-photos/1.jpg")
        viewModel.savePhotoAdd {}
        assertEquals(listOf(binId, binId), dao.items.value.map { it.binId })

        // Opened from anywhere else, the camera adds items to no bin.
        viewModel.setAddingToBin(null)
        photos.suggestions = listOf(PhotoSuggestion("Chair"))
        viewModel.identifyPhoto("/item-photos/2.jpg")
        viewModel.savePhotoAdd {}
        assertNull(dao.items.value.single { it.title == "Chair" }.binId)
    }

    @Test
    fun photo_nothingRecognised_leavesAnEmptyListToTypeInto() = kotlinx.coroutines.test.runTest(dispatcher) {
        photos.suggestions = emptyList()
        viewModel.setAnthropicKey("good")
        viewModel.identifyPhoto("/item-photos/1.jpg")
        assertEquals(PhotoAddState.Listed, viewModel.photoAdd.value!!.state)
        assertTrue(viewModel.photoAdd.value!!.items.isEmpty())

        viewModel.addPhotoItem("Desk lamp")
        viewModel.savePhotoAdd {}
        assertEquals("Desk lamp", dao.items.value.single().title)
        assertEquals(UNCATEGORIZED, tagDao.tags.value.single { it.reserved != null && it.reserved !in setOf("movie", "book") }.reserved)
    }

    @Test
    fun photo_withoutAnthropicKey_asksToTypeNames() = kotlinx.coroutines.test.runTest(dispatcher) {
        viewModel.identifyPhoto("/item-photos/1.jpg")
        assertEquals(PhotoAddState.NoKey, viewModel.photoAdd.value!!.state)
    }

    @Test
    fun photo_claudeError_isShown() = kotlinx.coroutines.test.runTest(dispatcher) {
        photos.failure = "Couldn't reach Claude."
        viewModel.setAnthropicKey("good")
        viewModel.identifyPhoto("/item-photos/1.jpg")
        assertEquals(PhotoAddState.Failed("Couldn't reach Claude."), viewModel.photoAdd.value!!.state)
    }

    @Test
    fun photo_retryWithDescription_keepsTypedItemsAndRemovedOnesStayRemoved() = kotlinx.coroutines.test.runTest(dispatcher) {
        viewModel.setAnthropicKey("good")
        photos.suggestions = listOf(PhotoSuggestion("Lamp"), PhotoSuggestion("Table"))
        viewModel.identifyPhoto("/item-photos/1.jpg")
        viewModel.removePhotoItem(viewModel.photoAdd.value!!.items.single { it.title == "Table" }.key)
        viewModel.addPhotoItem("Rug")

        photos.suggestions = listOf(PhotoSuggestion("Lamp"), PhotoSuggestion("Table"), PhotoSuggestion("Chair"))
        viewModel.retryPhoto("the furniture")
        assertEquals("the furniture", photos.descriptions.last())
        assertEquals(listOf("Lamp", "Chair", "Rug"), viewModel.photoAdd.value!!.items.map { it.title })
    }

    @Test
    fun photo_fixingAnItem_looksItUpAsTheNewKind() = kotlinx.coroutines.test.runTest(dispatcher) {
        viewModel.setLookupOn(true)
        viewModel.setAnthropicKey("good")
        photos.suggestions = listOf(PhotoSuggestion("Dune"))
        viewModel.identifyPhoto("/item-photos/1.jpg")
        val key = viewModel.photoAdd.value!!.items.single().key
        assertTrue(lookup.bookSearches.isEmpty())

        viewModel.editPhotoItem(key, "Dune", "Frank Herbert", Category.Book)
        assertEquals(listOf("Dune Frank Herbert"), lookup.bookSearches)
        assertEquals(1965, viewModel.photoAdd.value!!.items.single().match?.year)
    }

    @Test
    fun photo_aScanWithNoMatch_givesItsBarcodeOnlyToASingleItem() = kotlinx.coroutines.test.runTest(dispatcher) {
        lookup.productResult = MetadataResult.NotFound("nope")
        viewModel.setLookupOn(true)
        viewModel.setAnthropicKey("good")
        useClaude(null)
        viewModel.onScanResult(scan)
        photos.suggestions = listOf(PhotoSuggestion("Lamp"), PhotoSuggestion("Rug"))
        viewModel.beginPhotoAdd(forScan = true)
        viewModel.identifyPhoto("/item-photos/1.jpg")
        viewModel.savePhotoAdd {}
        assertEquals(listOf("", ""), dao.items.value.map { it.barcode })
    }

    @Test
    fun identify_searchesTmdbWithClaudesTitle() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude(Classification(Category.Movie, title = "Sin City"))
        lookup.productResult = MetadataResult.Found(
            "Miramax - Sin City [BLU-RAY]", null, null, null, null, "Miramax - Sin City [BLU-RAY]",
        )
        viewModel.onScanResult(scan)
        assertEquals(listOf("Sin City" to null), lookup.titleLookups)
        assertEquals("The Matrix", scanned().item.title)
    }

    @Test
    fun identify_movieIsTaggedMovieOnSave() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        viewModel.onScanResult(scan)
        val movie = tagNamed("movie")
        assertEquals(setOf(movie.id), scanned().draftTags.ids)
        assertNull(scanned().draftTags.newName)
        assertTrue(tagDao.links.value.isEmpty())

        viewModel.saveScan()
        assertEquals(setOf(ItemTag(1, movie.id)), tagDao.links.value)
        assertEquals("movie", dao.items.value.single().category)
    }

    @Test
    fun replaceItemTag_swapsForSubTagAndKeepsKind() {
        scanAndSave()
        viewModel.setItemTag(1, 1, true)
        viewModel.createTag("Fiction", parentId = 1) { viewModel.replaceItemTag(1, 1, it) }
        assertEquals(setOf(ItemTag(1, 3)), tagDao.links.value)
        assertEquals("movie", dao.items.value.single().category)
    }

    @Test
    fun taggingSavedItem_movieOrBook_changesItsTab() {
        scanAndSave()
        assertEquals("misc", dao.items.value.single().category)
        viewModel.setItemTag(1, 2, true)
        assertEquals("book", dao.items.value.single().category)
        viewModel.setItemTag(1, 2, false)
        assertEquals("misc", dao.items.value.single().category)
    }

    @Test
    fun identify_otherItemGetsClaudesTag() {
        viewModel.setLookupOn(true)
        viewModel.setAnthropicKey("good")
        viewModel.createTag("Cables")
        lookup.productResult = MetadataResult.Found("HDMI cable 2m", null, null, null, null, "HDMI cable 2m")
        photos.classification = Classification(Category.Misc, "cables")
        scanAndSave()

        assertEquals(listOf("HDMI cable 2m" to listOf("book", "cables", "movie")), photos.classified)
        val saved = dao.items.value.single()
        assertEquals("misc", saved.category)
        assertEquals("HDMI cable 2m", saved.title)
        assertEquals(setOf(ItemTag(1, 3)), tagDao.links.value)
    }

    @Test
    fun identify_withoutClaude_userPicksType() {
        viewModel.setLookupOn(true)
        lookup.productResult = MetadataResult.Found("The Matrix [Blu-ray]", null, null, null, null, "The Matrix [Blu-ray]")
        viewModel.onScanResult(ScanResult.Success("9780441013593", "EAN-13", "ISBN"))
        // No rules: even a disc name or an ISBN isn't typed without Claude.
        assertNull(scanned().item.category)
        assertEquals("The Matrix [Blu-ray]", scanned().item.title)
        assertTrue(photos.classified.isEmpty())
        assertTrue(lookup.bookLookups.isEmpty())
        assertEquals(DraftTags(), scanned().draftTags)

        viewModel.saveScan()
        assertEquals("misc", dao.items.value.single().category)
    }

    @Test
    fun identify_claudeUnsure_asksUserToCheck() {
        viewModel.setLookupOn(true)
        useClaude(Classification(Category.Book, sure = false))
        viewModel.onScanResult(scan)
        assertEquals("book", scanned().item.category)
        assertTrue(scanned().typeUnsure)

        viewModel.setScanTag(2, true)
        assertTrue(!scanned().typeUnsure)
        assertEquals("book", scanned().item.category)
    }

    @Test
    fun identify_unknownBarcode_isStillAskedOfClaude() {
        viewModel.setLookupOn(true)
        useClaude(Classification(Category.Book))
        lookup.productResult = MetadataResult.NotFound("not in database")
        viewModel.onScanResult(ScanResult.Success("9780441013593", "EAN-13", "ISBN"))
        assertEquals(listOf(null to listOf("book", "movie")), photos.classified)
        assertEquals("book", scanned().item.category)
        assertEquals("Dune", scanned().item.title)
    }

    @Test
    fun taggingDraftMovie_looksItUpAsAMovie() {
        viewModel.setLookupOn(true)
        viewModel.setTmdbKey("key")
        useClaude()
        lookup.productResult = MetadataResult.Found("Heat (1995) DVD player edition", null, null, null, null, "x")
        photos.classification = Classification(Category.Misc, "Players")
        viewModel.onScanResult(scan)
        assertEquals(Category.Misc, scanned().item.kind)

        viewModel.setScanTag(1, true)
        assertEquals(Category.Movie, scanned().item.kind)
        assertEquals("The Matrix", scanned().item.title)
        assertEquals(1, lookup.titleLookups.size)

        viewModel.setScanTag(1, false)
        assertEquals(Category.Misc, scanned().item.kind)
        assertEquals("players", scanned().draftTags.newName)
    }

    @Test
    fun scanAnother_doesNotCarryTheTypeTag() {
        scanWithLookup()
        viewModel.createTag("Bin 3") { viewModel.setScanTag(it, true) }
        viewModel.scanAnother {}
        viewModel.onScanResult(ScanResult.Success("5051892000001", "EAN-13", "Product"))
        assertEquals(setOf(tagNamed("Bin 3").id), scanned().draftTags.carried())
        assertEquals(setOf(tagNamed("Bin 3").id, tagNamed("movie").id), scanned().draftTags.ids)
    }

    @Test
    fun anthropicKeyCheck_reportsResult() {
        viewModel.setAnthropicKey(" good ")
        viewModel.checkAnthropicKey()
        assertEquals(KeyCheck.Valid, viewModel.anthropicKeyCheck.value)
    }
}
