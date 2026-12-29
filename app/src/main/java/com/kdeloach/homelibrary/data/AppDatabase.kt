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
@Database(entities = [Item::class, Tag::class, ItemTag::class], version = 15, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun tagDao(): TagDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder<AppDatabase>(context.applicationContext, "home-library.db")
                // Use the platform's SQLite rather than bundling a copy.
                .setDriver(AndroidSQLiteDriver())
                .addMigrations(MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)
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

        /** Tags remember when their page was last opened ([Tag.lastViewedAt]). */
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE tags ADD COLUMN lastViewedAt INTEGER")
            }
        }

        /** Games list their platforms ([Item.platforms]). */
        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE items ADD COLUMN platforms TEXT")
            }
        }

        /** Links record when they were made ([ItemTag.taggedAt]); older ones take the item's addedAt. */
        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE item_tags ADD COLUMN taggedAt INTEGER NOT NULL DEFAULT 0")
                connection.execSQL(
                    "UPDATE item_tags SET taggedAt = COALESCE((SELECT addedAt FROM items WHERE items.id = item_tags.itemId), 0)",
                )
            }
        }
    }
}
