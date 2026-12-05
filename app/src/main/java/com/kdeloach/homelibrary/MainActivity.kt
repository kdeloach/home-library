package com.kdeloach.homelibrary

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kdeloach.homelibrary.scan.startBarcodeScan
import com.kdeloach.homelibrary.ui.HomeContent
import com.kdeloach.homelibrary.ui.LibraryViewModel
import com.kdeloach.homelibrary.ui.MatchPickerContent
import com.kdeloach.homelibrary.ui.SettingsContent
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as HomeLibraryApp
        val factory = viewModelFactory {
            initializer { LibraryViewModel(app.database.itemDao(), app.settingsStore, app.metadataLookup, app.coverStore) }
        }
        setContent {
            HomeLibraryTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    App(
                        viewModel = viewModel(factory = factory),
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }
}

@Composable
private fun App(viewModel: LibraryViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val matchPicker by viewModel.matchPicker.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val picker = matchPicker

    if (showSettings) {
        BackHandler { showSettings = false }
        val keyCheck by viewModel.keyCheck.collectAsStateWithLifecycle()
        SettingsContent(
            settings = settings,
            keyCheck = keyCheck,
            onLookupOnChange = viewModel::setLookupOn,
            onTmdbKeyChange = viewModel::setTmdbKey,
            onCheckKey = viewModel::checkTmdbKey,
            onBack = { showSettings = false },
            modifier = modifier,
        )
    } else if (picker != null) {
        BackHandler(onBack = viewModel::closeMatchPicker)
        MatchPickerContent(
            picker = picker,
            onSearch = viewModel::searchMatches,
            onChoose = viewModel::chooseMatch,
            onCancel = viewModel::closeMatchPicker,
            modifier = modifier,
        )
    } else {
        val items by viewModel.items.collectAsStateWithLifecycle()
        val status by viewModel.status.collectAsStateWithLifecycle()
        HomeContent(
            items = items,
            status = status,
            onScanClick = { startBarcodeScan(context, viewModel::onScanResult) },
            onDelete = viewModel::delete,
            onOpenSettings = { showSettings = true },
            canPickMatch = settings.lookupEnabled,
            onPickMatch = { viewModel.openMatchPicker() },
            onPickMatchFor = viewModel::openMatchPicker,
            modifier = modifier,
        )
    }
}
