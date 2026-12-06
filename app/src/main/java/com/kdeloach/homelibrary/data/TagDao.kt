package com.kdeloach.homelibrary.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    /** Every tag; counts include items tagged with its sub-tags. */
    @Query(
        "SELECT t.*, (SELECT COUNT(DISTINCT it.itemId) FROM item_tags it JOIN tags c ON c.id = it.tagId " +
            "WHERE c.id = t.id OR substr(c.name, 1, length(t.name) + 1) = t.name || '/') AS itemCount " +
            "FROM tags t ORDER BY t.name COLLATE NOCASE",
    )
    fun observeTagsWithCounts(): Flow<List<TagWithCount>>

    /** Sub-tags of the tag at [path], at any depth. */
    @Query("SELECT * FROM tags WHERE substr(name, 1, length(:path) + 1) = :path || '/'")
    suspend fun descendantsOf(path: String): List<Tag>

    @Query("SELECT * FROM tags WHERE id = :id")
    fun observeTag(id: Long): Flow<Tag?>

    @Query("SELECT * FROM tags WHERE id = :id")
    suspend fun getTag(id: Long): Tag?

    @Query("SELECT * FROM tags WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): Tag?

    @Query(
        "SELECT tags.* FROM tags JOIN item_tags ON tags.id = item_tags.tagId " +
            "WHERE item_tags.itemId = :itemId ORDER BY tags.name COLLATE NOCASE",
    )
    fun observeTagsForItem(itemId: Long): Flow<List<Tag>>

    /** Items tagged with the tag or any of its sub-tags. */
    @Query(
        "SELECT DISTINCT items.* FROM items JOIN item_tags ON items.id = item_tags.itemId " +
            "JOIN tags c ON c.id = item_tags.tagId JOIN tags t ON t.id = :tagId " +
            "WHERE c.id = t.id OR substr(c.name, 1, length(t.name) + 1) = t.name || '/' " +
            "ORDER BY items.addedAt DESC, items.id DESC",
    )
    fun observeItemsForTag(tagId: Long): Flow<List<Item>>

    @Insert
    suspend fun insert(tag: Tag): Long

    @Update
    suspend fun update(tag: Tag)

    @Query("DELETE FROM item_tags WHERE tagId = :id")
    suspend fun deleteLinksForTag(id: Long)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("INSERT OR IGNORE INTO item_tags (itemId, tagId) VALUES (:itemId, :tagId)")
    suspend fun addLink(itemId: Long, tagId: Long)

    @Query("DELETE FROM item_tags WHERE itemId = :itemId AND tagId = :tagId")
    suspend fun removeLink(itemId: Long, tagId: Long)

    @Query("DELETE FROM item_tags WHERE itemId = :itemId")
    suspend fun deleteLinksForItem(itemId: Long)
}
