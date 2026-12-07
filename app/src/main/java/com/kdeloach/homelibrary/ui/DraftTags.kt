package com.kdeloach.homelibrary.ui

import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Tag

/** Chip id for a suggested tag that will be created when the item is saved. */
const val NEW_TAG_ID = -1L

/** Chip id for the genre tag at [index] in [DraftTags.genres]. */
fun genreChipId(index: Int): Long = -2L - index

/** Tags picked for an item that isn't saved yet. */
data class DraftTags(
    val ids: Set<Long> = emptySet(),
    /** A suggested tag to create on save, when no tag has that name yet. */
    val newName: String? = null,
    /** The tag added for the item's type, so a type change can swap it and it doesn't carry over. */
    val typeTagId: Long? = null,
    /** Genre tags from the lookup, added under [genreKind]'s tag (movie or book) on save. */
    val genres: List<String> = emptyList(),
    val genreKind: Category? = null,
) {
    fun toggle(tagId: Long, on: Boolean): DraftTags = when {
        tagId == NEW_TAG_ID -> if (on) this else copy(newName = null)
        tagId < NEW_TAG_ID -> if (on) this else copy(genres = genres.filterIndexed { i, _ -> genreChipId(i) != tagId })
        on -> copy(ids = ids + tagId)
        else -> copy(ids = ids - tagId, typeTagId = typeTagId.takeIf { it != tagId })
    }

    /**
     * Replaces the type tag with [existing] (a tag already named for the type) or,
     * if there's none, a new tag called [name].
     */
    fun withType(name: String?, existing: Tag?): DraftTags {
        val kept = ids - setOfNotNull(typeTagId)
        val added = existing?.id?.takeIf { it !in kept }
        return copy(
            ids = kept + setOfNotNull(existing?.id),
            newName = name.takeIf { existing == null },
            typeTagId = added,
        )
    }

    /** Replaces the genre tags with [names], to go under [kind]'s tag. */
    fun withGenres(kind: Category, names: List<String>): DraftTags = copy(genres = names, genreKind = kind)

    /** Tags to start the next item with: everything but the type tag (and genres). */
    fun carried(): Set<Long> = ids - setOfNotNull(typeTagId)

    /** The chips to show, given all [tags]. */
    fun chips(tags: List<Tag>): List<Tag> =
        tags.filter { it.id in ids } +
            listOfNotNull(newName?.let { Tag(id = NEW_TAG_ID, name = it, createdAt = 0) }) +
            genres.mapIndexed { i, name -> Tag(id = genreChipId(i), name = name, createdAt = 0) }
}

/** A tag name as stored: trimmed and lowercase. */
fun normalTagName(name: String): String = name.trim().lowercase()

/**
 * Genre tags for a lookup's comma-separated [genres] (TMDB genres, or book
 * subjects): lowercase, without catalog bookkeeping subjects, at most [max].
 */
fun genreTags(genres: String?, max: Int = 3): List<String> =
    genres.orEmpty().split(",")
        .map { normalTagName(it) }
        .filter { it.length in 2..30 && it !in NOT_GENRES && it.none { c -> c in "():;/" || c.isDigit() } }
        .distinct()
        .take(max)

/** Open Library subjects that describe the record, not the book. */
private val NOT_GENRES = setOf(
    "general", "accessible book", "protected daisy", "in library", "lending library", "large type books",
    "open library staff picks", "overdrive", "juvenile literature", "readers", "english language", "textbooks",
)
