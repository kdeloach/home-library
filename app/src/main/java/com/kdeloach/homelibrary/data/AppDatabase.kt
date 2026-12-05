package com.kdeloach.homelibrary.data

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL

// Schema export is off for now; enable it with the Room Gradle plugin's
// schemaDirectory (and check schemas in) before the first public release.
@Database(entities = [Item::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder<AppDatabase>(context.applicationContext, "home-library.db")
                // Use the platform's SQLite rather than bundling a copy.
                .setDriver(AndroidSQLiteDriver())
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
    }
}

/** Version 2 adds online-lookup metadata columns. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE items ADD COLUMN title TEXT")
        connection.execSQL("ALTER TABLE items ADD COLUMN year INTEGER")
        connection.execSQL("ALTER TABLE items ADD COLUMN coverUrl TEXT")
        connection.execSQL("ALTER TABLE items ADD COLUMN tmdbId INTEGER")
        connection.execSQL("ALTER TABLE items ADD COLUMN tmdbType TEXT")
    }
}

/** Version 3 adds the path of the locally saved cover image. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE items ADD COLUMN coverPath TEXT")
    }
}

/** Version 4 adds retail box art. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE items ADD COLUMN boxArtUrl TEXT")
        connection.execSQL("ALTER TABLE items ADD COLUMN boxArtPath TEXT")
    }
}
