package com.kdeloach.homelibrary.data

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL

// Version 18 is the baseline: the migrations up to it were squashed away, so an older
// database is wiped. Every schema change from here on needs a migration from 18 so the
// library is kept.
@Database(entities = [Item::class, Tag::class, ItemTag::class, Bin::class], version = 20, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun tagDao(): TagDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder<AppDatabase>(context.applicationContext, "home-library.db")
                // Use the platform's SQLite rather than bundling a copy.
                .setDriver(AndroidSQLiteDriver())
                .addMigrations(MIGRATION_18_19, MIGRATION_19_20)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()

        /**
         * Bins have a photo and notes; bins without a code get a generated one, so it can be printed.
         */
        private val MIGRATION_19_20 = object : Migration(19, 20) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE bins ADD COLUMN photoPath TEXT")
                connection.execSQL("ALTER TABLE bins ADD COLUMN notes TEXT")
                connection.execSQL("UPDATE bins SET code = 'HLBIN-' || hex(randomblob(4)) WHERE code IS NULL")
            }
        }

        /** Bins can be added without a code ([Bin.code] nullable): the table is rebuilt. */
        private val MIGRATION_18_19 = object : Migration(18, 19) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE bins_new (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "code TEXT, name TEXT, createdAt INTEGER NOT NULL)",
                )
                connection.execSQL("INSERT INTO bins_new (id, code, name, createdAt) SELECT id, code, name, createdAt FROM bins")
                connection.execSQL("DROP TABLE bins")
                connection.execSQL("ALTER TABLE bins_new RENAME TO bins")
                connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_bins_code ON bins (code)")
            }
        }
    }
}
