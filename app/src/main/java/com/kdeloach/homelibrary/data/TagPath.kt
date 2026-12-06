package com.kdeloach.homelibrary.data

/*
 * Nested tags are stored by full path in Tag.name, segments joined by "/"
 * ("Movies/Fiction"). A parent's items include its sub-tags' items.
 */

/** Tidies a typed tag path: trims each segment and drops empty ones. Null if nothing is left. */
fun normalizeTagPath(raw: String): String? =
    raw.split('/').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("/").ifEmpty { null }

/** The last segment: "Fiction" for "Movies/Fiction". */
val Tag.leafName: String get() = name.substringAfterLast('/')

/** The full path for display: "Movies / Fiction". */
val Tag.displayName: String get() = name.replace("/", " / ")

/** The parent's path, or null for a top-level tag. */
val Tag.parentPath: String? get() = name.substringBeforeLast('/', "").ifEmpty { null }

/** How deep the tag is: 0 for top-level. */
val Tag.depth: Int get() = name.count { it == '/' }

/** True if this tag is a sub-tag (at any depth) of [ancestor]. */
fun Tag.isUnder(ancestor: Tag): Boolean = name.startsWith(ancestor.name + "/")

/** Every prefix path of [path], parents first: "A/B/C" gives "A", "A/B", "A/B/C". */
fun tagPathPrefixes(path: String): List<String> {
    val segments = path.split('/')
    return segments.indices.map { segments.take(it + 1).joinToString("/") }
}

/** [tags] in tree order: each tag followed by its sub-tags, siblings sorted by name. */
fun <T> treeOrder(tags: List<T>, tagOf: (T) -> Tag): List<T> {
    val byParent = tags.groupBy { tagOf(it).parentPath }
    val known = tags.map { tagOf(it).name }.toSet()
    val result = mutableListOf<T>()
    fun visit(parent: String?) {
        byParent[parent].orEmpty().sortedBy { tagOf(it).leafName.lowercase() }.forEach {
            result += it
            visit(tagOf(it).name)
        }
    }
    visit(null)
    // Sub-tags whose parent is missing are listed as if top-level.
    byParent.keys.filter { it != null && it !in known }.sortedBy { it!!.lowercase() }.forEach { visit(it) }
    return result
}
