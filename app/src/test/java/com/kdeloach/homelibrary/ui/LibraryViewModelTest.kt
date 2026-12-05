package com.kdeloach.homelibrary.ui

import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.ItemDao
import com.kdeloach.homelibrary.metadata.MetadataLookup
import com.kdeloach.homelibrary.metadata.MetadataResult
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
    override suspend fun checkTmdbKey(tmdbKey: String): String? = if (tmdbKey == "good") null else "bad key"
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private val dao = FakeItemDao()
    private val settings = FakeSettingsStore(MetadataSettings())
    private val lookup = FakeLookup(MetadataResult.Found("The Matrix", 1999, "https://img/x.jpg", 603, "movie"))
    private lateinit var viewModel: LibraryViewModel

    private val scan = ScanResult.Success("883929140855", "UPC-A", "Product")

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = LibraryViewModel(dao, settings, lookup, clock = { 1_000L })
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
        assertEquals(603L, saved.tmdbId)
        assertEquals(LookupState.Done, scanned().lookup)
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
        assertEquals(LookupState.Done, scanned().lookup)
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
}
