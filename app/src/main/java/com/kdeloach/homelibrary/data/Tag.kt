package com.kdeloach.homelibrary.data

import androidx.room3.ColumnInfo
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * A user-defined label such as a storage box ("Box 3") or a genre, with optional
 * notes and photo. Tags can nest: [parentId] is the parent tag, null at top level.
 * Names are plain labels, unique (ignoring case) among siblings.
 */
@Entity(tableName = "tags", indices = [Index("parentId"), Index("code")])
data class Tag(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val parentId: Long? = null,
    /**
     * Hidden key of an auto-generated tag: "movie" or "book" (marks what an item is), or
     * [UNCATEGORIZED] (items added from a photo that Claude couldn't classify).
     * The tag is found by this, not its name, so it can be renamed; it can be deleted too,
     * and is recreated when a movie or book is next added.
     */
    val reserved: String? = null,
    val notes: String? = null,
    /** Absolute path of the tag's photo in app storage, if any. */
    val photoPath: String? = null,
    val createdAt: Long,
    /** The code of the [Bin] the tag is in (a QR code or barcode stuck on a box or shelf); several tags can share one. */
    val code: String? = null,
    /** Index into the tag palette (0 until [TAG_COLOR_COUNT]); picked at random when the tag is created. */
    val color: Int? = null,
    /** When the tag's page was last opened (ms), null if never; orders a tag page's sub-tags. */
    val lastViewedAt: Long? = null,
)

/** Hidden key of the auto-generated tag for items Claude couldn't classify. */
const val UNCATEGORIZED = "uncategorized"

/** Hidden keys of auto-generated tags: movie, book and uncategorized. */
val RESERVED_KEYS = Category.entries.mapNotNull { it.tagName } + UNCATEGORIZED

/** How many colors tags can have. */
const val TAG_COLOR_COUNT = 12

/** Links an item to a tag (many-to-many). Removed automatically when either side is deleted. */
@Entity(
    tableName = "item_tags",
    primaryKeys = ["itemId", "tagId"],
    foreignKeys = [
        ForeignKey(entity = Item::class, parentColumns = ["id"], childColumns = ["itemId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Tag::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("tagId")],
)
data class ItemTag(
    val itemId: Long,
    val tagId: Long,
    /** When the tag was put on the item (epoch ms); links from before version 14 use the item's addedAt. */
    @ColumnInfo(defaultValue = "0") val taggedAt: Long = 0,
)

/** When item [itemId] was tagged with a tag (the latest of the tag and its sub-tags). */
data class TaggedAt(val itemId: Long, val taggedAt: Long)

data class TagWithCount(
    @Embedded val tag: Tag,
    val itemCount: Int,
)
