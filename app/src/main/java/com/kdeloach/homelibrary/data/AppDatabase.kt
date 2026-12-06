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
@Database(entities = [Item::class, Tag::class, ItemTag::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun tagDao(): TagDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder<AppDatabase>(context.applicationContext, "home-library.db")
                // Use the platform's SQLite rather than bundling a copy.
                .setDriver(AndroidSQLiteDriver())
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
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

/** Version 5 adds item notes, tags and item-tag links. SQL matches what Room generates for the entities. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE items ADD COLUMN notes TEXT")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `tags` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `notes` TEXT, `photoPath` TEXT, `createdAt` INTEGER NOT NULL)",
        )
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `item_tags` (`itemId` INTEGER NOT NULL, `tagId` INTEGER NOT NULL, " +
                "PRIMARY KEY(`itemId`, `tagId`), " +
                "FOREIGN KEY(`itemId`) REFERENCES `items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`tagId`) REFERENCES `tags`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_item_tags_tagId` ON `item_tags` (`tagId`)")
    }
}

/** Version 6 adds categories (Movies, Books, Misc) and book authors. Existing items stay movies (null). */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE items ADD COLUMN category TEXT")
        connection.execSQL("ALTER TABLE items ADD COLUMN author TEXT")
    }
}
