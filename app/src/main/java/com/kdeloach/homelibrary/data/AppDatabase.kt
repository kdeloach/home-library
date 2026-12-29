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
@Database(entities = [Item::class, Tag::class, ItemTag::class, Bin::class], version = 18, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun tagDao(): TagDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder<AppDatabase>(context.applicationContext, "home-library.db")
                // Use the platform's SQLite rather than bundling a copy.
                .setDriver(AndroidSQLiteDriver())
                .addMigrations(MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18)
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

        /** Items remember when they were put in their bin ([Item.binnedAt]); those already in one take their addedAt. */
        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE items ADD COLUMN binnedAt INTEGER")
                connection.execSQL("UPDATE items SET binnedAt = addedAt WHERE binId IS NOT NULL")
            }
        }

        /**
         * Items go in a bin directly ([Item.binId]): each takes the bin its tags (or their
         * parents) were in, and tags stop having codes.
         */
        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE items ADD COLUMN binId INTEGER")
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_items_binId ON items (binId)")
                connection.execSQL("DROP TABLE IF EXISTS bin_tree")
                connection.execSQL(
                    "CREATE TEMP TABLE bin_tree AS WITH RECURSIVE tree(binId, id) AS " +
                        "(SELECT b.id, t.id FROM bins b JOIN tags t ON t.code = b.code " +
                        "UNION SELECT tree.binId, c.id FROM tags c JOIN tree ON c.parentId = tree.id) " +
                        "SELECT binId, id FROM tree",
                )
                connection.execSQL(
                    "UPDATE items SET binId = (SELECT MIN(bin_tree.binId) FROM item_tags " +
                        "JOIN bin_tree ON bin_tree.id = item_tags.tagId WHERE item_tags.itemId = items.id)",
                )
                connection.execSQL("DROP TABLE bin_tree")
                connection.execSQL("UPDATE tags SET code = NULL")
            }
        }

        /** Bins: each code already linked to a tag becomes one. */
        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override suspend fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS bins (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "code TEXT NOT NULL, name TEXT, createdAt INTEGER NOT NULL)",
                )
                connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_bins_code ON bins (code)")
                connection.execSQL(
                    "INSERT INTO bins (code, createdAt) SELECT code, MIN(createdAt) FROM tags " +
                        "WHERE code IS NOT NULL GROUP BY code",
                )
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
