package com.kdeloach.homelibrary.data

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL

// A schema change with no migration wipes the database. From version 10 on,
// changes come with a migration so the library is kept.
@Database(entities = [Item::class, Tag::class, ItemTag::class], version = 12, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun tagDao(): TagDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder<AppDatabase>(context.applicationContext, "home-library.db")
                // Use the platform's SQLite rather than bundling a copy.
                .setDriver(AndroidSQLiteDriver())
                .addMigrations(MIGRATION_10_11, MIGRATION_11_12)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()

        /** Tags can have a linked code ([Tag.code]). */
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE tags ADD COLUMN code TEXT")
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_tags_code ON tags (code)")
            }
        }

        /** Tags have a color ([Tag.color]); existing tags get theirs at startup. */
        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE tags ADD COLUMN color INTEGER")
            }
        }
    }
}
