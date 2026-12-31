package com.kdeloach.homelibrary.data

/** Tag nesting helpers over a full list of tags (each [Tag.parentId] points at its parent). */
class TagTree(tags: List<Tag>) {
    private val byId = tags.associateBy { it.id }

    /** How deep [tag] is: 0 at top level. A missing parent counts as top level. */
    fun depth(tag: Tag): Int = ancestors(tag).size

    /** [tag]'s parents, nearest last: Movies, Fiction for Movies › Fiction › Sci-fi. */
    fun ancestors(tag: Tag): List<Tag> {
        val result = mutableListOf<Tag>()
        var parent = tag.parentId?.let { byId[it] }
        while (parent != null && parent.id != tag.id && parent !in result) {
            result.add(0, parent)
            parent = parent.parentId?.let { byId[it] }
        }
        return result
    }

    /** The full path for display: "Movies › Fiction". */
    fun label(tag: Tag): String = (ancestors(tag) + tag).joinToString(" › ") { it.name }

    /** True if [tag] is a sub-tag (at any depth) of tag [ancestorId]. */
    fun isUnder(tag: Tag, ancestorId: Long): Boolean = ancestors(tag).any { it.id == ancestorId }

    /** True if [tag] has no parent, or its parent no longer exists. */
    fun isTopLevel(tag: Tag): Boolean = tag.parentId == null || tag.parentId !in byId
}

/** [items] in tree order: each tag followed by its sub-tags, siblings sorted by name (or by [siblings]). */
fun <T> treeOrder(items: List<T>, siblings: Comparator<T>? = null, tagOf: (T) -> Tag): List<T> {
    val ids = items.map { tagOf(it).id }.toSet()
    val byParent = items.groupBy { tagOf(it).parentId?.takeIf { p -> p in ids } }
    val result = mutableListOf<T>()
    val seen = mutableSetOf<Long>()
    fun visit(parent: Long?) {
        val order = siblings ?: compareBy { tagOf(it).name.lowercase() }
        byParent[parent].orEmpty().sortedWith(order).forEach {
            if (seen.add(tagOf(it).id)) {
                result += it
                visit(tagOf(it).id)
            }
        }
    }
    visit(null)
    return result
}

/** How many sub-tags a tag's page shows before "All N sub-tags". */
const val RECENT_SUB_TAGS = 10

/**
 * Sub-tags in the order a tag page shows them: most recently opened first,
 * then those never opened, newest first.
 */
fun <T> recentFirst(subTags: List<T>, tagOf: (T) -> Tag): List<T> = subTags.sortedWith(
    compareByDescending<T> { tagOf(it).lastViewedAt ?: Long.MIN_VALUE }
        .thenByDescending { tagOf(it).createdAt }
        .thenByDescending { tagOf(it).id },
)
