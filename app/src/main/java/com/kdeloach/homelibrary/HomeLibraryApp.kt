package com.kdeloach.homelibrary

import android.app.Application
import com.kdeloach.homelibrary.data.AppDatabase

class HomeLibraryApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
}
