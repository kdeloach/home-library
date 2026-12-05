package com.kdeloach.homelibrary

import android.app.Application
import com.kdeloach.homelibrary.data.AppDatabase
import com.kdeloach.homelibrary.metadata.CoverStore
import com.kdeloach.homelibrary.metadata.FileCoverStore
import com.kdeloach.homelibrary.metadata.MetadataLookup
import com.kdeloach.homelibrary.metadata.OnlineMetadataLookup
import com.kdeloach.homelibrary.settings.SettingsStore
import com.kdeloach.homelibrary.settings.SharedPrefsSettingsStore

class HomeLibraryApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val settingsStore: SettingsStore by lazy { SharedPrefsSettingsStore(this) }
    val metadataLookup: MetadataLookup by lazy { OnlineMetadataLookup() }
    val coverStore: CoverStore by lazy { FileCoverStore(filesDir.resolve("covers")) }
}
