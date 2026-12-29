package com.kdeloach.homelibrary.data

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver

// Version 18 is the baseline: the migrations up to it were squashed away, so an older
// database is wiped. Every schema change from here on needs a migration from 18 so the
// library is kept.
@Database(entities = [Item::class, Tag::class, ItemTag::class, Bin::class], version = 18, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun tagDao(): TagDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder<AppDatabase>(context.applicationContext, "home-library.db")
                // Use the platform's SQLite rather than bundling a copy.
                .setDriver(AndroidSQLiteDriver())
                // Add migrations here (addMigrations) for any change after version 18.
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
