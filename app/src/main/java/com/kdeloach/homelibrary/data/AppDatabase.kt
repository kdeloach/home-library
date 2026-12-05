package com.kdeloach.homelibrary.data

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver

// Schema export is off until the first migration is needed; enable it then with
// the Room Gradle plugin's schemaDirectory so schemas are checked in.
@Database(entities = [Item::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder<AppDatabase>(context.applicationContext, "home-library.db")
                // Use the platform's SQLite rather than bundling a copy.
                .setDriver(AndroidSQLiteDriver())
                .build()
    }
}
