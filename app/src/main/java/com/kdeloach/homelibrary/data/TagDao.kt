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
        "WITH RECURSIVE tree(rootId, id) AS (SELECT id, id FROM tags " +
            "UNION ALL SELECT tree.rootId, c.id FROM tags c JOIN tree ON c.parentId = tree.id) " +
            "SELECT t.*, (SELECT COUNT(DISTINCT it.itemId) FROM item_tags it JOIN tree ON tree.id = it.tagId " +
            "WHERE tree.rootId = t.id) AS itemCount FROM tags t ORDER BY t.name COLLATE NOCASE",
    )
    fun observeTagsWithCounts(): Flow<List<TagWithCount>>

    /** Sub-tags of tag [id], at any depth. */
    @Query(
        "WITH RECURSIVE sub(id) AS (SELECT id FROM tags WHERE parentId = :id " +
            "UNION ALL SELECT c.id FROM tags c JOIN sub ON c.parentId = sub.id) " +
            "SELECT * FROM tags WHERE id IN (SELECT id FROM sub)",
    )
    suspend fun descendantsOf(id: Long): List<Tag>

    @Query("SELECT * FROM tags WHERE id = :id")
    fun observeTag(id: Long): Flow<Tag?>

    @Query("SELECT * FROM tags WHERE id = :id")
    suspend fun getTag(id: Long): Tag?

    @Query("SELECT * FROM tags WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findByName(name: String): Tag?

    /** The tag whose linked code is [code]. */
    @Query("SELECT * FROM tags WHERE code = :code LIMIT 1")
    suspend fun findByCode(code: String): Tag?

    /** The reserved tag for [key] ("movie" or "book"). */
    @Query("SELECT * FROM tags WHERE reserved = :key LIMIT 1")
    suspend fun findReserved(key: String): Tag?

    /** The tag named [name] (ignoring case) directly under [parentId], or at top level if null. */
    @Query("SELECT * FROM tags WHERE name = :name COLLATE NOCASE AND parentId IS :parentId LIMIT 1")
    suspend fun findChild(name: String, parentId: Long?): Tag?

    @Query(
        "SELECT tags.* FROM tags JOIN item_tags ON tags.id = item_tags.tagId " +
            "WHERE item_tags.itemId = :itemId ORDER BY tags.name COLLATE NOCASE",
    )
    fun observeTagsForItem(itemId: Long): Flow<List<Tag>>

    /** Items tagged with the tag or any of its sub-tags. */
    @Query(
        "WITH RECURSIVE tree(id) AS (SELECT :tagId UNION ALL SELECT c.id FROM tags c JOIN tree ON c.parentId = tree.id) " +
            "SELECT DISTINCT items.* FROM items JOIN item_tags ON items.id = item_tags.itemId " +
            "WHERE item_tags.tagId IN (SELECT id FROM tree) ORDER BY items.addedAt DESC, items.id DESC",
    )
    fun observeItemsForTag(tagId: Long): Flow<List<Item>>

    /** When each item on the tag (or its sub-tags) was tagged: the latest such link. */
    @Query(
        "WITH RECURSIVE tree(id) AS (SELECT :tagId UNION ALL SELECT c.id FROM tags c JOIN tree ON c.parentId = tree.id) " +
            "SELECT itemId, MAX(taggedAt) AS taggedAt FROM item_tags WHERE tagId IN (SELECT id FROM tree) GROUP BY itemId",
    )
    fun observeTaggedAt(tagId: Long): Flow<List<TaggedAt>>

    @Insert
    suspend fun insert(tag: Tag): Long

    @Update
    suspend fun update(tag: Tag)

    @Query("DELETE FROM item_tags WHERE tagId = :id")
    suspend fun deleteLinksForTag(id: Long)

    /** Moves tag [from]'s items to tag [to] (items already on [to] keep their link there). */
    @Query("UPDATE OR IGNORE item_tags SET tagId = :to WHERE tagId = :from")
    suspend fun moveLinks(from: Long, to: Long)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "INSERT OR IGNORE INTO item_tags (itemId, tagId, taggedAt) " +
            "VALUES (:itemId, :tagId, CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER))",
    )
    suspend fun addLink(itemId: Long, tagId: Long)

    @Query("DELETE FROM item_tags WHERE itemId = :itemId AND tagId = :tagId")
    suspend fun removeLink(itemId: Long, tagId: Long)

    @Query("DELETE FROM item_tags WHERE itemId = :itemId")
    suspend fun deleteLinksForItem(itemId: Long)

    /** Every tag link of these items (to put back on Undo). */
    @Query("SELECT * FROM item_tags WHERE itemId IN (:itemIds)")
    suspend fun linksForItems(itemIds: List<Long>): List<ItemTag>

    /** Puts back a link as it was, keeping its [taggedAt]. */
    @Query("INSERT OR IGNORE INTO item_tags (itemId, tagId, taggedAt) VALUES (:itemId, :tagId, :taggedAt)")
    suspend fun restoreLink(itemId: Long, tagId: Long, taggedAt: Long)

    /** Puts item [itemId] back in [binId] as it was (Undo). */
    @Query("UPDATE items SET binId = :binId, binnedAt = :binnedAt WHERE id = :itemId")
    suspend fun restoreItemBin(itemId: Long, binId: Long?, binnedAt: Long?)

    /** Every bin, newest first, with how many items are in it. */
    @Query(
        "SELECT b.*, (SELECT COUNT(*) FROM items WHERE items.binId = b.id) AS itemCount " +
            "FROM bins b ORDER BY b.createdAt DESC, b.id DESC",
    )
    fun observeBins(): Flow<List<BinWithCount>>

    @Query("SELECT * FROM bins WHERE id = :id")
    fun observeBin(id: Long): Flow<Bin?>

    @Query("SELECT * FROM bins WHERE id = :id")
    suspend fun getBin(id: Long): Bin?

    @Query("SELECT * FROM bins WHERE code = :code LIMIT 1")
    suspend fun findBinByCode(code: String): Bin?

    @Insert
    suspend fun insertBin(bin: Bin): Long

    @Update
    suspend fun updateBin(bin: Bin)

    @Query("DELETE FROM bins WHERE id = :id")
    suspend fun deleteBin(id: Long)

    /** The bins items [itemIds] are in. */
    @Query("SELECT DISTINCT binId FROM items WHERE id IN (:itemIds) AND binId IS NOT NULL")
    suspend fun binsOfItems(itemIds: List<Long>): List<Long>

    /** Notes that items went in or out of bins [binIds] at [at]. */
    @Query("UPDATE bins SET updatedAt = :at WHERE id IN (:binIds)")
    suspend fun touchBins(binIds: List<Long>, at: Long)

    /** Takes every item out of bin [binId]. */
    @Query("UPDATE items SET binId = NULL, binnedAt = NULL WHERE binId = :binId")
    suspend fun clearBin(binId: Long)

    /** Puts items [itemIds] in bin [binId] (null: in no bin), noting when; items already in it keep their time. */
    @Query(
        "UPDATE items SET binnedAt = CASE WHEN :binId IS NULL THEN NULL WHEN binId IS :binId THEN binnedAt " +
            "ELSE CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER) END, binId = :binId " +
            "WHERE id IN (:itemIds)",
    )
    suspend fun setItemsBin(itemIds: List<Long>, binId: Long?)

    @Query("SELECT * FROM items WHERE binId = :binId ORDER BY addedAt DESC, id DESC")
    fun observeItemsInBin(binId: Long): Flow<List<Item>>
}
