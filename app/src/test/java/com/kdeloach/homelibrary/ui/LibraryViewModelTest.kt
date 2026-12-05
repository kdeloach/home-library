package com.kdeloach.homelibrary.ui

import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.ItemDao
import com.kdeloach.homelibrary.scan.ScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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
    override suspend fun deleteById(id: Long) {
        items.value = items.value.filterNot { it.id == id }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    private val dao = FakeItemDao()
    private lateinit var viewModel: LibraryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = LibraryViewModel(dao, clock = { 1_000L })
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val scan = ScanResult.Success("9780345391803", "EAN-13", "ISBN")

    @Test
    fun successfulScan_savesItem() {
        viewModel.onScanResult(scan)

        val status = viewModel.status.value
        assertTrue(status is ScanStatus.Saved)
        assertEquals(1, dao.items.value.size)
        assertEquals(Item(1, "9780345391803", "EAN-13", "ISBN", 1_000L), dao.items.value.single())
    }

    @Test
    fun duplicateScan_isNotSavedTwice() {
        viewModel.onScanResult(scan)
        viewModel.onScanResult(scan)

        assertTrue(viewModel.status.value is ScanStatus.AlreadySaved)
        assertEquals(1, dao.items.value.size)
    }

    @Test
    fun failedScan_reportsErrorAndSavesNothing() {
        viewModel.onScanResult(ScanResult.Failure("boom"))

        assertEquals(ScanStatus.Failed("boom"), viewModel.status.value)
        assertTrue(dao.items.value.isEmpty())
    }

    @Test
    fun delete_removesItemAndClearsItsSavedStatus() {
        viewModel.onScanResult(scan)
        val saved = (viewModel.status.value as ScanStatus.Saved).item

        viewModel.delete(saved)

        assertTrue(dao.items.value.isEmpty())
        assertEquals(null, viewModel.status.value)
    }
}
