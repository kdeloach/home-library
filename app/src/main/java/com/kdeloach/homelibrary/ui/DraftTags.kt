package com.kdeloach.homelibrary.ui

import com.kdeloach.homelibrary.data.Tag

/** Chip id for a suggested tag that will be created when the item is saved. */
const val NEW_TAG_ID = -1L

/** Tags picked for an item that isn't saved yet. */
data class DraftTags(
    val ids: Set<Long> = emptySet(),
    /** A suggested tag to create on save, when no tag has that name yet. */
    val newName: String? = null,
    /** The tag added for the item's type, so a type change can swap it and it doesn't carry over. */
    val typeTagId: Long? = null,
) {
    fun toggle(tagId: Long, on: Boolean): DraftTags = when {
        tagId == NEW_TAG_ID -> if (on) this else copy(newName = null)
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
        return DraftTags(
            ids = kept + setOfNotNull(existing?.id),
            newName = name.takeIf { existing == null },
            typeTagId = added,
        )
    }

    /** Tags to start the next item with: everything but the type tag. */
    fun carried(): Set<Long> = ids - setOfNotNull(typeTagId)

    /** The chips to show, given all [tags]. */
    fun chips(tags: List<Tag>): List<Tag> =
        tags.filter { it.id in ids } + listOfNotNull(newName?.let { Tag(id = NEW_TAG_ID, name = it, createdAt = 0) })
}
