package com.kdeloach.homelibrary

import android.app.Application
import com.kdeloach.homelibrary.data.AppDatabase
import com.kdeloach.homelibrary.debug.CrashReporter
import com.kdeloach.homelibrary.debug.DebugLog
import com.kdeloach.homelibrary.debug.LoggingHttpGet
import com.kdeloach.homelibrary.metadata.CoverStore
import com.kdeloach.homelibrary.metadata.FileCoverStore
import com.kdeloach.homelibrary.metadata.MetadataLookup
import com.kdeloach.homelibrary.metadata.OnlineMetadataLookup
import com.kdeloach.homelibrary.metadata.ProductSources
import com.kdeloach.homelibrary.metadata.UrlConnectionHttpGet
import com.kdeloach.homelibrary.photo.ClaudePhotoIdentifier
import com.kdeloach.homelibrary.photo.PhotoIdentifier
import com.kdeloach.homelibrary.settings.SettingsStore
import com.kdeloach.homelibrary.settings.SharedPrefsSettingsStore
import com.kdeloach.homelibrary.tags.FileTagPhotoStore
import com.kdeloach.homelibrary.tags.TagPhotoStore

class HomeLibraryApp : Application() {
    val crashReporter: CrashReporter by lazy { CrashReporter(filesDir) }
    val database: AppDatabase by lazy { AppDatabase.create(this) }
    val settingsStore: SettingsStore by lazy { SharedPrefsSettingsStore(this) }
    val metadataLookup: MetadataLookup by lazy {
        OnlineMetadataLookup(LoggingHttpGet(UrlConnectionHttpGet)) {
            settingsStore.settings.value.let { ProductSources(it.openFoodFacts, it.openProductsFacts) }
        }
    }
    val coverStore: CoverStore by lazy { FileCoverStore(filesDir.resolve("covers")) }
    val tagPhotos: TagPhotoStore by lazy { FileTagPhotoStore(this) }
    val photoIdentifier: PhotoIdentifier by lazy { ClaudePhotoIdentifier() }

    override fun onCreate() {
        super.onCreate()
        crashReporter.install()
        DebugLog.init(filesDir, enabled = settingsStore.settings.value.debugLog)
        DebugLog.d("App started, version ${BuildConfig.VERSION_NAME}")
    }
}
