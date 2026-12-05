package com.kdeloach.homelibrary.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.ItemDao
import com.kdeloach.homelibrary.scan.ScanResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What happened with the most recent scan. */
sealed interface ScanStatus {
    data class Saved(val item: Item) : ScanStatus
    data class AlreadySaved(val item: Item) : ScanStatus
    data class Failed(val message: String) : ScanStatus
    data object Cancelled : ScanStatus
}

class LibraryViewModel(
    private val dao: ItemDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    val items: StateFlow<List<Item>> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _status = MutableStateFlow<ScanStatus?>(null)
    val status: StateFlow<ScanStatus?> = _status.asStateFlow()

    fun onScanResult(result: ScanResult) {
        when (result) {
            is ScanResult.Success -> save(result)
            is ScanResult.Failure -> _status.value = ScanStatus.Failed(result.message)
            ScanResult.Cancelled -> _status.value = ScanStatus.Cancelled
        }
    }

    fun delete(item: Item) {
        viewModelScope.launch {
            dao.deleteById(item.id)
            if (_status.value.let { it is ScanStatus.Saved && it.item.id == item.id }) {
                _status.value = null
            }
        }
    }

    private fun save(result: ScanResult.Success) {
        viewModelScope.launch {
            _status.value = try {
                val existing = dao.findByBarcode(result.rawValue)
                if (existing != null) {
                    ScanStatus.AlreadySaved(existing)
                } else {
                    val item = Item(
                        barcode = result.rawValue,
                        barcodeFormat = result.format,
                        barcodeType = result.valueType,
                        addedAt = clock(),
                    )
                    ScanStatus.Saved(item.copy(id = dao.insert(item)))
                }
            } catch (e: Exception) {
                ScanStatus.Failed("Couldn't save the item: ${e.localizedMessage ?: e::class.simpleName}")
            }
        }
    }
}
