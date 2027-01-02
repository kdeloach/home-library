package com.kdeloach.homelibrary.ui

import com.kdeloach.homelibrary.data.ItemTag
import com.kdeloach.homelibrary.data.nextBinCode
import com.kdeloach.homelibrary.data.binNumber
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kdeloach.homelibrary.data.Bin
import com.kdeloach.homelibrary.data.BinWithCount
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Details
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.kind
import com.kdeloach.homelibrary.data.ItemDao
import com.kdeloach.homelibrary.debug.DebugLog
import com.kdeloach.homelibrary.metadata.CoverStore
import com.kdeloach.homelibrary.metadata.MetadataLookup
import com.kdeloach.homelibrary.metadata.MetadataResult
import com.kdeloach.homelibrary.metadata.TmdbMatch
import com.kdeloach.homelibrary.metadata.TmdbSearchResult
import com.kdeloach.homelibrary.metadata.ArtworkResult
import com.kdeloach.homelibrary.metadata.boxArtFileName
import com.kdeloach.homelibrary.metadata.chosenPosterFileName
import com.kdeloach.homelibrary.metadata.draftFileName
import com.kdeloach.homelibrary.metadata.posterFileName
import com.kdeloach.homelibrary.scan.ScanResult
import com.kdeloach.homelibrary.settings.MetadataSettings
import com.kdeloach.homelibrary.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import android.net.Uri
import com.kdeloach.homelibrary.data.RESERVED_KEYS
import com.kdeloach.homelibrary.data.TAG_COLOR_COUNT
import com.kdeloach.homelibrary.data.UNCATEGORIZED
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.TagDao
import com.kdeloach.homelibrary.data.TagTree
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.data.withDetails
import com.kdeloach.homelibrary.data.withoutDetails
import com.kdeloach.homelibrary.photo.Classification
import com.kdeloach.homelibrary.photo.IdentifyException
import com.kdeloach.homelibrary.metadata.cleanProductTitle
import com.kdeloach.homelibrary.photo.PhotoIdentifier
import com.kdeloach.homelibrary.tags.TagPhotoStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlin.random.Random
import com.kdeloach.homelibrary.debug.SAMPLE_BARCODE_PREFIX
import com.kdeloach.homelibrary.debug.SampleSet

/** Progress of the online title/cover lookup for a scanned item. */
sealed interface LookupState {
    /** Lookup is turned off in Settings (or no key yet). */
    data object Disabled : LookupState
    data object InProgress : LookupState
    /**
     * Item already has metadata, or the lookup just found it. [query] and
     * [alternatives] are the TMDB search behind the match, when known.
     */
    data class Done(val query: String? = null, val alternatives: List<TmdbMatch> = emptyList()) : LookupState
    data class NotFound(val message: String) : LookupState
    data class Failed(val message: String) : LookupState
}

/** What happened with the most recent scan. */
sealed interface ScanStatus {
    data class Scanned(
        val item: Item,
        val isNew: Boolean,
        val lookup: LookupState,
        /** False while a new item is only a preview: nothing is in the library until it's saved. */
        val saved: Boolean = true,
        /** The unsaved item's tags (after saving, still remembers its type tag). */
        val draftTags: DraftTags = DraftTags(),
        val saving: Boolean = false,
        /** Identifies this scan, including before the item has a database id. */
        val key: Long = item.id,
        /** The barcode database's name for the product, for looking it up again as another type. */
        val productName: String? = null,
        /** Claude's tag for an "other" item, reapplied if the type is switched back. */
        val suggestedTag: String? = null,
        /** Claude wasn't sure what type this is, so the user should check it. */
        val typeUnsure: Boolean = false,
    ) : ScanStatus {
        /** An unsaved scan whose barcode turned up nothing (no name at all): add it from a photo instead. */
        val notFound: Boolean
            get() = !saved && item.title == null && (lookup is LookupState.NotFound || lookup is LookupState.Failed)
    }
    data class Failed(val message: String) : ScanStatus
    data object Cancelled : ScanStatus
}

/** Where a scan leads: the scan screen, or straight to something already in the library. */
sealed interface ScanTarget {
    data object Screen : ScanTarget
    data class OpenItem(val id: Long) : ScanTarget
    data class OpenTag(val id: Long) : ScanTarget
    data class OpenBin(val id: Long) : ScanTarget
}

/** State of the "choose the right match" screen. */
data class MatchPicker(
    val item: Item,
    val query: String,
    val results: List<TmdbMatch>,
    val searching: Boolean = false,
    val error: String? = null,
)

/** Posters offered by the artwork picker. */
sealed interface ArtworkChoices {
    data object Loading : ArtworkChoices
    data class Loaded(val urls: List<String>) : ArtworkChoices
    data class Failed(val message: String) : ArtworkChoices
}

/** State of the "Choose artwork" screen for [item]. */
data class ArtworkPicker(
    val item: Item,
    val posters: ArtworkChoices = ArtworkChoices.Loading,
    val saving: Boolean = false,
    val error: String? = null,
)

/** Where "Add from photo" has got to. */
sealed interface PhotoAddState {
    data object Identifying : PhotoAddState

    /** Claude's answer is in [PhotoAdd.items] (empty if it couldn't tell what's in the photo). */
    data object Listed : PhotoAddState

    /** No Anthropic key, so the user types the names. */
    data object NoKey : PhotoAddState

    data class Failed(val message: String) : PhotoAddState
}

/**
 * One thing in the photo, reviewed before it's added: what Claude read (or the user
 * typed), and for movies and books what the catalogs found.
 */
data class PhotoItem(
    /** Stable within one photo add, for list keys and edits. */
    val key: Long,
    val title: String,
    /** A book's author, as read from the photo. */
    val author: String? = null,
    val category: Category = Category.Misc,
    /** Claude's tag for an other item; null means the auto-generated "uncategorized" tag. */
    val tag: String? = null,
    /** Typed by the user, so a retry keeps it. */
    val manual: Boolean = false,
    /** True while a movie or book is being looked up by name. */
    val lookingUp: Boolean = false,
    /** What TMDB or the book catalogs found: its title, details and cover are saved. */
    val match: MetadataResult.Found? = null,
)

/** Items being added from a photo. */
data class PhotoAdd(
    val photoPath: String? = null,
    val state: PhotoAddState = PhotoAddState.Identifying,
    val items: List<PhotoItem> = emptyList(),
    val saving: Boolean = false,
    /** Tags for every item, besides each one's type tag. */
    val tags: DraftTags = DraftTags(),
    /** Titles the user removed (normalized), so a retry doesn't bring them back. */
    val removed: Set<String> = emptySet(),
    /** The scan this photo stands in for (its barcode wasn't found); a single item keeps its barcode. */
    val scanned: Item? = null,
)

/** Result of the "Test key" button in Settings. */
sealed interface KeyCheck {
    data object Checking : KeyCheck
    data object Valid : KeyCheck
    data class Invalid(val message: String) : KeyCheck
}

class LibraryViewModel(
    private val dao: ItemDao,
    private val settingsStore: SettingsStore,
    private val metadataLookup: MetadataLookup,
    private val coverStore: CoverStore,
    private val tagDao: TagDao,
    private val tagPhotos: TagPhotoStore,
    private val photoIdentifier: PhotoIdentifier,
    private val clock: () -> Long = System::currentTimeMillis,
    private val random: Random = Random.Default,
) : ViewModel() {

    val tags: StateFlow<List<TagWithCount>> = tagDao.observeTagsWithCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Every bin (scanned box or shelf code), newest first. */
    val bins: StateFlow<List<BinWithCount>> = tagDao.observeBins()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /*
     * A tag or bin page's data, kept per id for as long as the app runs: going back to a page
     * shows its last items at once (not an empty list first), so its scroll position holds.
     */
    private val binFlows = mutableMapOf<Long, StateFlow<Bin?>>()
    private val binItemFlows = mutableMapOf<Long, StateFlow<List<Item>>>()
    private val tagFlows = mutableMapOf<Long, StateFlow<Tag?>>()
    private val tagItemFlows = mutableMapOf<Long, StateFlow<List<Item>>>()
    private val taggedAtFlows = mutableMapOf<Long, StateFlow<Map<Long, Long>>>()

    private fun <T> Flow<T>.kept(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    fun observeBin(id: Long): StateFlow<Bin?> = binFlows.getOrPut(id) { tagDao.observeBin(id).kept(null) }

    fun itemsInBin(binId: Long): StateFlow<List<Item>> =
        binItemFlows.getOrPut(binId) { tagDao.observeItemsInBin(binId).kept(emptyList()) }

    /** Tags the next new scan starts with: the last item's, carried over by "Scan another". */
    private val _carriedTagIds = MutableStateFlow<Set<Long>>(emptySet())

    /**
     * The bin new items go into: set when the camera is opened from a bin's page, cleared when
     * it's opened anywhere else. Kept through "scan another" and Retake.
     */
    private val _addingToBin = MutableStateFlow<Long?>(null)
    val addingToBin: StateFlow<Long?> = _addingToBin

    fun setAddingToBin(binId: Long?) {
        _addingToBin.value = binId
    }

    /** Puts a newly added item in [addingToBin], if there is one. */
    private suspend fun putInAddingBin(itemId: Long) {
        val binId = _addingToBin.value ?: return
        try {
            tagDao.setItemsBin(listOf(itemId), binId)
            tagDao.touchBins(listOf(binId), clock())
        } catch (e: Exception) {
            DebugLog.e("Couldn't put item $itemId in bin $binId", e)
        }
    }

    /** Keys of previews that were saved, mapped to their item ids, for lookups that finish late. */
    private val savedDrafts = mutableMapOf<Long, Long>()
    private var nextDraftKey = -1L

    /** Pending debounced text saves, keyed by what they edit, so only the latest text is written. */
    private val pendingSaves = mutableMapOf<String, Job>()

    private val reservedLock = Mutex()
    // Finding a tag by name and creating it if missing must not interleave (parallel lookups
    // adding the same genre made duplicate sub-tags).
    private val tagLock = Mutex()

    init {
        // The movie and book tags aren't created here: they come back when a movie or book is
        // added, so deleting one sticks until then.
        viewModelScope.launch {
            // Tag names are lowercase; convert any saved before that rule.
            try {
                for (tag in tagDao.observeTagsWithCounts().first().map { it.tag }) {
                    val lower = normalTagName(tag.name)
                    if (lower != tag.name) tagDao.update(tag.copy(name = lower))
                }
            } catch (e: Exception) {
                DebugLog.e("Couldn't lowercase tag names", e)
            }
            try {
                mergeDuplicateTags()
            } catch (e: Exception) {
                DebugLog.e("Couldn't merge duplicate tags", e)
            }
            // Every tag has a color; give one to any saved before that.
            try {
                for (tag in tagDao.observeTagsWithCounts().first().map { it.tag }.filter { it.color == null }) {
                    tagDao.update(tag.copy(color = newTagColor()))
                }
            } catch (e: Exception) {
                DebugLog.e("Couldn't color tags", e)
            }
        }
    }

    /**
     * The movie or book tag for [category], found by its hidden key ([Tag.reserved]) so it
     * can be renamed; created if missing (it may have been deleted). Null for other items.
     * A top-level tag that already has the name becomes it.
     */
    private suspend fun reservedTag(category: Category): Tag? = category.tagName?.let { reservedTag(it) }

    /** The auto-generated tag with hidden [key] (see [RESERVED_KEYS]), created if missing. */
    private suspend fun reservedTag(key: String): Tag =
        reservedLock.withLock {
            tagDao.findReserved(key)
                ?: tagDao.findChild(key, null)?.copy(name = key, reserved = key)?.also { tagDao.update(it) }
                ?: Tag(name = key, reserved = key, createdAt = clock(), color = newTagColor()).let { it.copy(id = tagDao.insert(it)) }
        }

    /** What items with tags [tagIds] are: a movie, book, music or game if tagged so (or with a sub-tag of one). */
    private suspend fun kindOf(tagIds: Set<Long>): Category {
        val all = tagDao.observeTagsWithCounts().first().map { it.tag }
        val tree = TagTree(all)
        val tagged = all.filter { it.id in tagIds }
        fun has(category: Category): Boolean {
            val reserved = all.firstOrNull { it.reserved == category.tagName } ?: return false
            return tagged.any { it.id == reserved.id || tree.isUnder(it, reserved.id) }
        }
        return Category.entries.firstOrNull { it.tagName != null && has(it) } ?: Category.Misc
    }

    /** Updates a saved item's [Category] to match its tags. */
    private suspend fun syncKind(itemId: Long) {
        try {
            val kind = kindOf(tagDao.observeTagsForItem(itemId).first().map { it.id }.toSet())
            updateFresh(itemId) { if (it.category == kind.key) it else it.copy(category = kind.key) }
        } catch (e: Exception) {
            DebugLog.e("Couldn't update item $itemId's kind", e)
        }
    }

    fun item(id: Long): Flow<Item?> = dao.observeById(id)
    fun tag(id: Long): StateFlow<Tag?> = tagFlows.getOrPut(id) { tagDao.observeTag(id).kept(null) }
    fun tagsForItem(itemId: Long): Flow<List<Tag>> = tagDao.observeTagsForItem(itemId)
    fun itemsForTag(tagId: Long): StateFlow<List<Item>> =
        tagItemFlows.getOrPut(tagId) { tagDao.observeItemsForTag(tagId).kept(emptyList()) }

    /** When each of a tag page's items was tagged, by item id. */
    fun taggedAt(tagId: Long): StateFlow<Map<Long, Long>> = taggedAtFlows.getOrPut(tagId) {
        tagDao.observeTaggedAt(tagId).map { rows -> rows.associate { it.itemId to it.taggedAt } }.kept(emptyMap())
    }

    fun setItemNotes(itemId: Long, notes: String) = debouncedSave("item-notes-$itemId") {
        updateFresh(itemId) { it.copy(notes = notes.ifBlank { null }) }
    }

    fun setItemTag(itemId: Long, tagId: Long, on: Boolean) {
        viewModelScope.launch {
            if (on) tagDao.addLink(itemId, tagId) else tagDao.removeLink(itemId, tagId)
            syncKind(itemId)
        }
    }

    /** Bulk mode: adds tag [tagId] to (or removes it from) every item in [itemIds]. */
    fun setTagOnItems(itemIds: Set<Long>, tagId: Long, on: Boolean) {
        viewModelScope.launch {
            itemIds.forEach { itemId ->
                try {
                    if (on) tagDao.addLink(itemId, tagId) else tagDao.removeLink(itemId, tagId)
                } catch (e: Exception) {
                    DebugLog.e("Couldn't change tag $tagId on item $itemId", e)
                }
                syncKind(itemId)
            }
        }
    }

    /**
     * Bulk mode on a tag page: moves every item in [itemIds] off [fromTagIds] (the tag and
     * its sub-tags) and onto every tag in [toTagIds].
     */
    fun moveItemsToTag(itemIds: Set<Long>, fromTagIds: Set<Long>, toTagIds: Set<Long>) {
        viewModelScope.launch {
            val before = tagDao.linksForItems(itemIds.toList()).filter { it.tagId in fromTagIds + toTagIds }
            itemIds.forEach { itemId ->
                try {
                    fromTagIds.forEach { tagDao.removeLink(itemId, it) }
                    toTagIds.forEach { tagDao.addLink(itemId, it) }
                } catch (e: Exception) {
                    DebugLog.e("Couldn't move item $itemId to tags $toTagIds", e)
                }
                syncKind(itemId)
            }
            offerUndo("Moved to ${if (toTagIds.size == 1) "tag" else "tags"}") { restoreLinks(itemIds, fromTagIds + toTagIds, before) }
        }
    }

    /** Undo for tag changes: [itemIds]' links to [tagIds] become exactly [before] again. */
    private suspend fun restoreLinks(itemIds: Set<Long>, tagIds: Set<Long>, before: List<ItemTag>) {
        itemIds.forEach { itemId -> tagIds.forEach { tagDao.removeLink(itemId, it) } }
        before.forEach { tagDao.restoreLink(it.itemId, it.tagId, it.taggedAt) }
        itemIds.forEach { syncKind(it) }
    }

    /** Bulk mode on a tag page: takes [tagIds] (the tag and its sub-tags) off every item in [itemIds]. */
    fun removeTagsFromItems(itemIds: Set<Long>, tagIds: Set<Long>) {
        viewModelScope.launch {
            val before = tagDao.linksForItems(itemIds.toList()).filter { it.tagId in tagIds }
            itemIds.forEach { itemId ->
                try {
                    tagIds.forEach { tagDao.removeLink(itemId, it) }
                } catch (e: Exception) {
                    DebugLog.e("Couldn't untag item $itemId", e)
                }
                syncKind(itemId)
            }
            offerUndo("Untagged") { restoreLinks(itemIds, tagIds, before) }
        }
    }

    /**
     * Saves the Edit item screen: item [itemId]'s [title] (ignored if blank) and its tags,
     * which become exactly [tagIds]. [onDone] runs once it's saved.
     */
    fun saveItemEdits(itemId: Long, title: String, tagIds: Set<Long>, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                title.trim().takeIf { it.isNotEmpty() }?.let { newTitle ->
                    updateFresh(itemId) { if (it.title == newTitle) it else it.copy(title = newTitle) }
                }
                val current = tagDao.observeTagsForItem(itemId).first().map { it.id }.toSet()
                (current - tagIds).forEach { tagDao.removeLink(itemId, it) }
                (tagIds - current).forEach { tagDao.addLink(itemId, it) }
            } catch (e: Exception) {
                DebugLog.e("Couldn't save edits to item $itemId", e)
            }
            syncKind(itemId)
            onDone()
        }
    }

    /** Swaps tag [oldId] on a saved item for [newId] (one of its sub-tags). */
    fun replaceItemTag(itemId: Long, oldId: Long, newId: Long) {
        if (oldId == newId) return
        viewModelScope.launch {
            try {
                tagDao.addLink(itemId, newId)
                tagDao.removeLink(itemId, oldId)
            } catch (e: Exception) {
                DebugLog.e("Couldn't change tag on item $itemId", e)
            }
            syncKind(itemId)
        }
    }

    /** Adds or removes a tag on the item on the scan screen (saved or not). */
    fun setScanTag(tagId: Long, on: Boolean) {
        val scanned = _status.value as? ScanStatus.Scanned ?: return
        if (scanned.saved) {
            if (tagId > 0) setItemTag(scanned.item.id, tagId, on)
        } else {
            var tags: DraftTags? = null
            _status.update { s ->
                if (s is ScanStatus.Scanned && s.key == scanned.key && !s.saved) {
                    s.copy(draftTags = s.draftTags.toggle(tagId, on), typeUnsure = false).also { tags = it.draftTags }
                } else {
                    s
                }
            }
            tags?.let { draftTags -> viewModelScope.launch { followTags(scanned.key, draftTags) } }
        }
    }

    /**
     * After the user changes an unsaved scan's tags: if that makes it a movie or
     * book (or no longer one), look it up again as that.
     */
    private suspend fun followTags(key: Long, tags: DraftTags) {
        val kind = kindOf(tags.ids)
        val before = (_status.value as? ScanStatus.Scanned)?.takeIf { it.key == key && !it.saved } ?: return
        if (before.item.category == kind.key) return
        val changed = Category.of(before.item.category) != kind
        val latest = before.copy(item = before.item.copy(category = kind.key))
        val lookUp = changed && settings.value.lookupOn && before.lookup != LookupState.InProgress
        _status.update { s ->
            if (s is ScanStatus.Scanned && s.key == key) {
                s.copy(
                    item = s.item.copy(category = kind.key),
                    lookup = if (lookUp) LookupState.InProgress else s.lookup,
                    // Genres found for the old kind don't apply.
                    draftTags = if (changed) s.draftTags.withGenres(kind, emptyList()) else s.draftTags,
                )
            } else {
                s
            }
        }
        if (!lookUp) return
        val name = latest.productName ?: latest.item.title
        enrich(latest.item, key, name?.let { MetadataResult.Found(it, null, null, null, null, it) })
    }

    /** Notes typed on the scan screen. */
    fun setScanNotes(notes: String) {
        val scanned = _status.value as? ScanStatus.Scanned ?: return
        if (scanned.saved) {
            setItemNotes(scanned.item.id, notes)
        } else {
            _status.update { s ->
                if (s is ScanStatus.Scanned && s.key == scanned.key && !s.saved) {
                    s.copy(item = s.item.copy(notes = notes.ifBlank { null }))
                } else {
                    s
                }
            }
        }
    }

    /** Adds the previewed item to the library. [onSaved] gets the tags to carry to the next item. */
    fun saveScan(onSaved: (carried: Set<Long>) -> Unit = {}) {
        val scanned = _status.value as? ScanStatus.Scanned ?: return
        if (scanned.saved || scanned.saving) return
        _status.value = scanned.copy(saving = true)
        viewModelScope.launch {
            val id = try {
                // An item whose type was never picked is filed under Other.
                dao.insert(scanned.item.copy(category = scanned.item.category ?: Category.Misc.key))
            } catch (e: Exception) {
                DebugLog.e("Couldn't save scanned item", e)
                _status.update { s ->
                    if (s is ScanStatus.Scanned && s.key == scanned.key) {
                        s.copy(saving = false, lookup = LookupState.Failed("Couldn't save the item: ${e.localizedMessage}"))
                    } else {
                        s
                    }
                }
                return@launch
            }
            savedDrafts[scanned.key] = id
            var shown: ScanStatus.Scanned? = null
            _status.update { s ->
                if (s is ScanStatus.Scanned && s.key == scanned.key) {
                    s.copy(item = s.item.copy(id = id), saved = true, saving = false).also { shown = it }
                } else {
                    s
                }
            }
            val latest = shown
            putInAddingBin(id)
            val tags = linkDraftTags(id, latest?.draftTags ?: scanned.draftTags)
            _status.update { s -> if (s is ScanStatus.Scanned && s.key == scanned.key) s.copy(draftTags = tags) else s }
            // A lookup or edit that landed while saving.
            if (latest != null && latest.item != scanned.item.copy(id = id)) {
                try {
                    dao.update(latest.item)
                } catch (e: Exception) {
                    DebugLog.e("Couldn't save item $id", e)
                }
            }
            onSaved(tags.carried())
        }
    }

    /** Creates the suggested new tag if needed and links [tags] to [itemId]. Returns them with the new tag's id. */
    private suspend fun linkDraftTags(itemId: Long, tags: DraftTags): DraftTags {
        var resolved = tags
        tags.newName?.let { name ->
            try {
                val id = ensureTag(name)
                // Only the type tag is ever suggested new.
                resolved = tags.copy(ids = tags.ids + id, newName = null, typeTagId = id)
            } catch (e: Exception) {
                DebugLog.e("Couldn't create tag $name", e)
            }
        }
        for (tagId in resolved.ids) tagDao.addLink(itemId, tagId)
        tags.genreKind?.let { linkGenres(itemId, it, tags.genres) }
        syncKind(itemId)
        return resolved
    }

    /**
     * "Scan another": a new item's tags (except its type tag) carry over to the
     * next scan. An unsaved item is saved first. Calls [startScan] when ready.
     */
    fun scanAnother(startScan: () -> Unit) {
        val scanned = _status.value as? ScanStatus.Scanned
        when {
            // Nothing was found for it, so there's nothing to save.
            scanned == null || !scanned.isNew || scanned.notFound -> startScan()
            !scanned.saved -> saveScan { carried ->
                _carriedTagIds.value = carried
                startScan()
            }
            else -> viewModelScope.launch {
                val ids = tagDao.observeTagsForItem(scanned.item.id).first().map { it.id }.toSet()
                _carriedTagIds.value = ids - setOfNotNull(scanned.draftTags.typeTagId)
                startScan()
            }
        }
    }

    /** Leaving the scan flow: drop an unsaved preview, the last result and carried tags. */
    fun endScanSession() {
        discardPreview()
        _status.value = null
        _carriedTagIds.value = emptySet()
    }

    /** Deletes the artwork downloaded for an unsaved preview. */
    private fun discardPreview() {
        val scanned = _status.value as? ScanStatus.Scanned ?: return
        if (scanned.saved || scanned.saving) return
        val files = listOfNotNull(scanned.item.coverPath, scanned.item.boxArtPath)
        if (files.isNotEmpty()) viewModelScope.launch { files.forEach { coverStore.delete(it) } }
    }

    /**
     * Creates a tag under [parentId] (null for top level), or reuses the sibling
     * with the same name ignoring case, and passes its id to [onReady].
     */
    fun createTag(name: String, parentId: Long? = null, onReady: (Long) -> Unit = {}) {
        val trimmed = name.trim().ifEmpty { return }
        viewModelScope.launch {
            val id = try {
                ensureTag(trimmed, parentId)
            } catch (e: Exception) {
                DebugLog.e("Couldn't create tag $trimmed", e)
                return@launch
            }
            onReady(id)
        }
    }

    private suspend fun ensureTag(name: String, parentId: Long? = null): Long {
        val lower = normalTagName(name)
        // A new top-level "movie", "book" or "uncategorized" tag, while there's none, becomes the auto-generated one.
        if (parentId == null && lower in RESERVED_KEYS && tagDao.findReserved(lower) == null) return reservedTag(lower).id
        return tagLock.withLock {
            tagDao.findChild(lower, parentId)?.id
                ?: tagDao.insert(Tag(name = lower, parentId = parentId, createdAt = clock(), color = newTagColor()))
        }
    }

    /**
     * Merges sibling tags with the same name (made by an old race in [ensureTag]): the
     * auto-generated or oldest one keeps the others' items, sub-tags, notes, photo and code.
     */
    internal suspend fun mergeDuplicateTags() {
        // Moving sub-tags can make new duplicates a level down, so repeat until there are none.
        repeat(MAX_TAG_DEPTH) {
            val all = tagDao.observeTagsWithCounts().first().map { it.tag }
            val groups = all.groupBy { it.parentId to normalTagName(it.name) }.values.filter { it.size > 1 }
            if (groups.isEmpty()) return
            for (group in groups) {
                var keep = group.firstOrNull { it.reserved != null } ?: group.minBy { it.id }
                for (dupe in group.filter { it.id != keep.id }) {
                    DebugLog.d("Merging duplicate tag ${dupe.id} into ${keep.id} (${keep.name})")
                    tagDao.moveLinks(dupe.id, keep.id)
                    tagDao.deleteLinksForTag(dupe.id)
                    all.filter { it.parentId == dupe.id }.forEach { tagDao.update(it.copy(parentId = keep.id)) }
                    keep = keep.copy(
                        notes = keep.notes ?: dupe.notes,
                        photoPath = keep.photoPath ?: dupe.photoPath,
                        code = keep.code ?: dupe.code,
                        lastViewedAt = listOfNotNull(keep.lastViewedAt, dupe.lastViewedAt).maxOrNull(),
                    )
                    tagDao.deleteById(dupe.id)
                    if (dupe.photoPath != null && dupe.photoPath != keep.photoPath) tagPhotos.delete(dupe.photoPath)
                }
                tagDao.update(keep)
            }
        }
    }

    /** A random color for a new tag, among the ones fewest tags have, so tags look different. */
    private suspend fun newTagColor(): Int {
        val used = tagDao.observeTagsWithCounts().first().mapNotNull { it.tag.color }.groupingBy { it }.eachCount()
        val counts = (0 until TAG_COLOR_COUNT).associateWith { used[it] ?: 0 }
        val fewest = counts.values.min()
        return counts.filterValues { it == fewest }.keys.random(random)
    }

    /** Sets tag [tagId]'s color (an index into the tag palette). */
    /** Records that the tag's page was opened, so its parent's page lists it first. */
    fun markTagViewed(tagId: Long) {
        viewModelScope.launch {
            try {
                tagDao.getTag(tagId)?.let { tagDao.update(it.copy(lastViewedAt = clock())) }
            } catch (e: Exception) {
                DebugLog.e("Couldn't mark tag $tagId as viewed", e)
            }
        }
    }

    fun setTagColor(tagId: Long, color: Int) {
        if (color !in 0 until TAG_COLOR_COUNT) return
        viewModelScope.launch {
            try {
                tagDao.getTag(tagId)?.let { tagDao.update(it.copy(color = color)) }
            } catch (e: Exception) {
                DebugLog.e("Couldn't set tag $tagId's color", e)
            }
        }
    }

    /** Tags item [itemId] with [genres], as sub-tags of [kind]'s tag (movie or book). */
    private suspend fun linkGenres(itemId: Long, kind: Category, genres: List<String>) {
        if (genres.isEmpty()) return
        try {
            val parent = reservedTag(kind) ?: return
            for (genre in genres) tagDao.addLink(itemId, ensureTag(genre, parent.id))
        } catch (e: Exception) {
            DebugLog.e("Couldn't add genre tags to item $itemId", e)
        }
    }

    /**
     * Genre tags for the scan with [key] from a lookup's [details]: shown as
     * draft tags until it's saved, or added straight away if it already is.
     */
    private suspend fun tagGenres(key: Long, kind: Category, details: Details?) {
        if (kind == Category.Misc) return
        val genres = genreTags(details?.genres)
        var savedId: Long? = null
        _status.update { s ->
            when {
                s !is ScanStatus.Scanned || s.key != key -> s
                s.saved -> s.also { savedId = it.item.id }
                else -> s.copy(draftTags = s.draftTags.withGenres(kind, genres))
            }
        }
        (savedId ?: savedDrafts[key])?.let { linkGenres(it, kind, genres) }
    }

    /** Renames a tag. Returns false (via [onResult]) if a sibling already has the name. */
    fun renameTag(id: Long, name: String, onResult: (Boolean) -> Unit = {}) {
        val trimmed = normalTagName(name).ifEmpty { return }
        viewModelScope.launch {
            val tag = tagDao.getTag(id) ?: return@launch
            // The movie and book tags can be renamed: they're known by their hidden key.
            val clash = tagDao.findChild(trimmed, tag.parentId)
            if (clash != null && clash.id != id) {
                onResult(false)
                return@launch
            }
            try {
                tagDao.update(tag.copy(name = trimmed))
            } catch (e: Exception) {
                DebugLog.e("Couldn't rename tag $id", e)
                onResult(false)
                return@launch
            }
            onResult(true)
        }
    }

    fun setTagNotes(id: Long, notes: String) = debouncedSave("tag-notes-$id") {
        val tag = tagDao.getTag(id) ?: return@debouncedSave
        tagDao.update(tag.copy(notes = notes.ifBlank { null }))
    }

    /** Deletes a tag and its sub-tags. Their items stay in the library. */
    fun deleteTag(id: Long) {
        viewModelScope.launch {
            // The movie and book tags can go too; they're recreated when a movie or book is added.
            val tag = tagDao.getTag(id) ?: return@launch
            // Items under movie or book (or a sub-tag of one) may stop being one.
            val affected = tagDao.observeItemsForTag(id).first().map { it.id }
            val doomedTags = listOf(tag) + tagDao.descendantsOf(tag.id)
            val doomedIds = doomedTags.map { it.id }.toSet()
            val links = tagDao.linksForItems(affected).filter { it.tagId in doomedIds }
            for (doomed in doomedTags) {
                tagDao.deleteLinksForTag(doomed.id)
                tagDao.deleteById(doomed.id)
                _carriedTagIds.update { it - doomed.id }
                _photoAdd.update { add -> add?.copy(tags = add.tags.toggle(doomed.id, false)) }
                _status.update { s -> if (s is ScanStatus.Scanned) s.copy(draftTags = s.draftTags.toggle(doomed.id, false)) else s }
            }
            affected.forEach { syncKind(it) }
            offerUndo(
                "Deleted tag “${tag.name}”",
                cleanup = { doomedTags.forEach { doomed -> doomed.photoPath?.let { tagPhotos.delete(it) } } },
            ) {
                doomedTags.forEach { tagDao.insert(it) }
                links.forEach { tagDao.restoreLink(it.itemId, it.tagId, it.taggedAt) }
                affected.forEach { syncKind(it) }
            }
        }
    }

    fun newCameraUri(): Uri = tagPhotos.newCameraUri()

    fun setBinPhoto(id: Long, uri: Uri) {
        viewModelScope.launch {
            val path = tagPhotos.importBinPhoto(id, uri) ?: return@launch
            val bin = tagDao.getBin(id)
            if (bin == null) {
                tagPhotos.delete(path)
                return@launch
            }
            tagDao.updateBin(bin.copy(photoPath = path))
            bin.photoPath?.let { tagPhotos.delete(it) }
        }
    }

    fun removeBinPhoto(id: Long) {
        viewModelScope.launch {
            val bin = tagDao.getBin(id) ?: return@launch
            tagDao.updateBin(bin.copy(photoPath = null))
            bin.photoPath?.let { tagPhotos.delete(it) }
        }
    }

    fun setBinNotes(id: Long, notes: String) = debouncedSave("bin-notes-$id") {
        val bin = tagDao.getBin(id) ?: return@debouncedSave
        tagDao.updateBin(bin.copy(notes = notes.ifBlank { null }))
    }

    private fun debouncedSave(key: String, save: suspend () -> Unit) {
        pendingSaves[key]?.cancel()
        pendingSaves[key] = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            try {
                save()
            } catch (e: Exception) {
                DebugLog.e("Couldn't save $key", e)
            }
        }
    }

    val items: StateFlow<List<Item>> = dao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<MetadataSettings> = settingsStore.settings

    private val _status = MutableStateFlow<ScanStatus?>(null)
    val status: StateFlow<ScanStatus?> = _status.asStateFlow()

    private val _keyCheck = MutableStateFlow<KeyCheck?>(null)
    val keyCheck: StateFlow<KeyCheck?> = _keyCheck.asStateFlow()

    private val _matchPicker = MutableStateFlow<MatchPicker?>(null)
    val matchPicker: StateFlow<MatchPicker?> = _matchPicker.asStateFlow()

    /** Items with artwork work in progress, and items already searched on TMDB this session. */
    private val artworkInFlight = mutableSetOf<Long>()
    private val artworkSearched = mutableSetOf<Long>()
    private val artworkLimit = Semaphore(MAX_ARTWORK_JOBS)

    /**
     * Called when an item's cover scrolls into view. Saves artwork that's only
     * online, or (for titled items with no artwork, like sample movies) finds it
     * on TMDB by title. Nothing is fetched for items that never appear.
     */
    fun ensureArtwork(item: Item) {
        if (item.id in artworkInFlight) return
        val needsDownload = needsLocalCopy(item.boxArtUrl, item.boxArtPath) || needsLocalCopy(item.coverUrl, item.coverPath)
        val current = settings.value
        val needsSearch = item.title != null && item.tmdbId == null && item.coverUrl == null &&
            item.boxArtUrl == null && item.coverPath == null && item.kind != Category.Misc &&
            current.lookupEnabledFor(item.kind) && item.id !in artworkSearched
        if (!needsDownload && !needsSearch) return

        artworkInFlight += item.id
        viewModelScope.launch {
            try {
                artworkLimit.withPermit {
                    if (needsSearch) {
                        artworkSearched += item.id
                        findArtworkByTitle(item)
                    } else {
                        saveArtworkLocally(item)
                    }
                }
            } finally {
                artworkInFlight -= item.id
            }
        }
    }

    private fun needsLocalCopy(url: String?, path: String?) = url != null && (path == null || !coverStore.exists(path))

    private suspend fun saveArtworkLocally(item: Item) {
        val poster = item.coverUrl?.takeIf { needsLocalCopy(it, item.coverPath) }
            ?.let { coverStore.save(posterFileName(item.id), it) }
        val boxArt = item.boxArtUrl?.takeIf { needsLocalCopy(it, item.boxArtPath) }
            ?.let { coverStore.save(boxArtFileName(item.id), it) }
        if (poster == null && boxArt == null) return
        updateFresh(item.id) { it.copy(coverPath = poster ?: it.coverPath, boxArtPath = boxArt ?: it.boxArtPath) }
    }

    private suspend fun findArtworkByTitle(item: Item) {
        val title = item.title ?: return
        val result = titleLookup(item.kind, title, item.author, item.year)
        when (val found = result) {
            is MetadataResult.Found -> {
                // Book and album covers fall back to the next source if one won't download.
                val saved = saveFirstCover(posterFileName(item.id), found)
                val isMovie = item.kind == Category.Movie
                updateFresh(item.id) {
                    it.copy(
                        // A book, album or game search's title can differ (subtitles, editions): keep the one given.
                        title = if (isMovie) found.title else it.title,
                        year = found.year ?: it.year,
                        author = it.author ?: found.author,
                        // A TMDB poster that didn't download is retried later; other covers aren't.
                        coverUrl = saved?.first ?: found.coverUrl.takeIf { isMovie },
                        coverPath = saved?.second,
                        tmdbId = found.tmdbId,
                        tmdbType = found.tmdbType,
                    ).withDetails(found.details)
                }
                linkGenres(item.id, item.kind, genreTags(found.details?.genres))
            }
            else -> DebugLog.d("No artwork for item ${item.id} ($title): $found")
        }
    }

    /** Applies [change] to the latest saved copy of the item, so concurrent edits aren't lost. */
    private suspend fun updateFresh(id: Long, change: (Item) -> Item) {
        try {
            val latest = dao.getById(id) ?: return
            dao.update(change(latest))
        } catch (e: Exception) {
            DebugLog.e("Couldn't save artwork for item $id", e)
        }
    }

    /**
     * Developer option: fills the library with the [set] fixture for testing
     * (each item once). Movies and books get the movie/book tag; other items a
     * tag for the set with a sub-tag per kind.
     */
    fun addSamples(set: SampleSet) {
        viewModelScope.launch {
            val now = clock()
            val prefix = SAMPLE_BARCODE_PREFIX + set.code
            val existing = dao.itemsWithBarcodePrefix(prefix).map { it.barcode }.toSet()
            val items = set.items
            val samples = items.mapIndexedNotNull { index, sample ->
                val barcode = set.barcode(index)
                if (barcode in existing) {
                    null
                } else {
                    // Earlier entries count as newer, so the list keeps its order when sorted by date added.
                    Item(
                        barcode = barcode, barcodeFormat = "Sample", barcodeType = set.category.label,
                        addedAt = now - index, title = sample.title, year = sample.year, author = sample.author,
                        category = set.category.key,
                    )
                }
            }
            dao.insertAll(samples)
            val byBarcode = items.indices.associateBy { set.barcode(it) }
            val parentId = set.tag?.let { ensureTag(it) }
            val subTagIds = mutableMapOf<String, Long>()
            val reservedId = reservedTag(set.category)?.id
            for (item in dao.itemsWithBarcodePrefix(prefix)) {
                // Movie samples' prefix also matches the other sets' barcodes.
                val sample = byBarcode[item.barcode]?.let { items[it] } ?: continue
                val tagId = reservedId
                    ?: sample.subTag?.let { sub -> subTagIds.getOrPut(sub) { ensureTag(sub, parentId) } }
                    ?: parentId
                    ?: continue
                tagDao.addLink(item.id, tagId)
            }
            DebugLog.d("Added ${samples.size} sample ${set.label}")
        }
    }

    /** Developer option: removes every sample item and its artwork. */
    fun removeSamples() {
        viewModelScope.launch {
            val samples = dao.itemsWithBarcodePrefix(SAMPLE_BARCODE_PREFIX)
            for (item in samples) {
                tagDao.deleteLinksForItem(item.id)
                dao.deleteById(item.id)
                item.coverPath?.let { coverStore.delete(it) }
                item.boxArtPath?.let { coverStore.delete(it) }
            }
            DebugLog.d("Removed ${samples.size} sample items")
        }
    }

    private val _artworkPicker = MutableStateFlow<ArtworkPicker?>(null)
    val artworkPicker: StateFlow<ArtworkPicker?> = _artworkPicker.asStateFlow()

    /** Opens "Choose artwork" for [item]: TMDB posters, Open Library covers or product photos. */
    fun openArtworkPicker(item: Item) {
        _artworkPicker.value = ArtworkPicker(item)
        val key = settings.value.tmdbKey
        viewModelScope.launch {
            val posters = when (item.kind) {
                Category.Movie -> if (item.tmdbId != null && item.tmdbType != null) {
                    metadataLookup.postersFor(item.tmdbId, item.tmdbType, key).toChoices()
                } else {
                    ArtworkChoices.Failed("This item has no TMDB match, so there are no posters to choose from.")
                }
                Category.Book -> metadataLookup.bookCoversFor(item.barcode, item.title, item.author).toChoices()
                Category.Music -> item.title?.let { metadataLookup.musicCoversFor(it, item.author).toChoices() }
                    ?: metadataLookup.boxArtFor(item.barcode).toChoices()
                Category.Game -> item.title?.let { metadataLookup.gameArtFor(it, settings.value.rawgKey).toChoices() }
                    ?: metadataLookup.boxArtFor(item.barcode).toChoices()
                Category.Misc -> metadataLookup.boxArtFor(item.barcode).toChoices()
            }
            _artworkPicker.update { if (it?.item?.id == item.id) it.copy(posters = posters) else it }
        }
    }

    private fun ArtworkResult.toChoices(): ArtworkChoices = when (this) {
        is ArtworkResult.Found -> ArtworkChoices.Loaded(urls)
        is ArtworkResult.Error -> ArtworkChoices.Failed(message)
    }

    fun closeArtworkPicker() {
        _artworkPicker.value = null
    }

    /** Saves [url] as the item's artwork, dropping any box art (which would otherwise show first). */
    fun chooseArtwork(url: String) {
        val picker = _artworkPicker.value ?: return
        val itemId = picker.item.id
        _artworkPicker.value = picker.copy(saving = true, error = null)
        viewModelScope.launch {
            val path = coverStore.save(chosenPosterFileName(itemId, clock()), url)
            if (path == null) {
                _artworkPicker.update {
                    it?.copy(saving = false, error = "Couldn't download that image. Try another one.")
                }
                return@launch
            }
            val latest = dao.getById(itemId)
            if (latest == null) {
                coverStore.delete(path)
                _artworkPicker.value = null
                return@launch
            }
            val updated = latest.copy(coverUrl = url, coverPath = path, boxArtUrl = null, boxArtPath = null)
            try {
                dao.update(updated)
            } catch (e: Exception) {
                DebugLog.e("Couldn't save chosen artwork for item $itemId", e)
                coverStore.delete(path)
                _artworkPicker.update { it?.copy(saving = false, error = "Couldn't save the artwork.") }
                return@launch
            }
            listOfNotNull(latest.boxArtPath, latest.coverPath)
                .filter { it != updated.boxArtPath && it != updated.coverPath }
                .forEach { coverStore.delete(it) }
            _status.update { status ->
                if (status is ScanStatus.Scanned && status.item.id == itemId) status.copy(item = updated) else status
            }
            _artworkPicker.value = null
        }
    }

    /** Opens the match picker for the item on the scan card. */
    fun openMatchPicker() {
        val scanned = _status.value as? ScanStatus.Scanned ?: return
        if (scanned.lookup is LookupState.Done) openMatchPicker(scanned.item)
    }

    /** Opens the match picker for [item], reusing the scan card's search results when they're for it. */
    fun openMatchPicker(item: Item) {
        val scanned = _status.value as? ScanStatus.Scanned
        val done = (scanned?.lookup as? LookupState.Done)?.takeIf { scanned.item.id == item.id }
        val alternatives = done?.alternatives.orEmpty()
        val query = done?.query ?: item.title.orEmpty()
        _matchPicker.value = MatchPicker(item, query, alternatives)
        if (alternatives.isEmpty() && query.isNotBlank()) searchMatches(query)
    }

    fun closeMatchPicker() {
        _matchPicker.value = null
    }

    fun searchMatches(query: String) {
        val picker = _matchPicker.value ?: return
        if (query.isBlank()) return
        _matchPicker.value = picker.copy(query = query, searching = true, error = null)
        viewModelScope.launch {
            val result = metadataLookup.searchTmdb(query, settings.value.tmdbKey)
            _matchPicker.update { current ->
                if (current?.item?.id != picker.item.id) {
                    current
                } else {
                    when (result) {
                        is TmdbSearchResult.Matches -> current.copy(results = result.matches, searching = false)
                        is TmdbSearchResult.Error -> current.copy(searching = false, error = result.message)
                    }
                }
            }
        }
    }

    /** Replaces the item's title, year and cover with [match]. */
    fun chooseMatch(match: TmdbMatch) {
        val picker = _matchPicker.value ?: return
        _matchPicker.value = null
        val item = picker.item
        if (match.tmdbId == item.tmdbId && match.tmdbType == item.tmdbType) return

        viewModelScope.launch {
            if (item.id == 0L) {
                chooseMatchForPreview(match, picker)
                return@launch
            }
            val newPath = match.posterUrl?.let { coverStore.save(posterFileName(item.id), it) }
            val details = metadataLookup.tmdbDetails(match.tmdbId, match.tmdbType, settings.value.tmdbKey)
            val latest = try { dao.getById(item.id) } catch (_: Exception) { null } ?: item
            val updated = latest.copy(
                title = match.title,
                year = match.year,
                coverUrl = match.posterUrl,
                coverPath = newPath,
                tmdbId = match.tmdbId,
                tmdbType = match.tmdbType,
            ).withoutDetails().withDetails(details)
            val newLookup: LookupState = try {
                dao.update(updated)
                linkGenres(item.id, Category.Movie, genreTags(details?.genres))
                if (item.coverPath != null && item.coverPath != newPath) coverStore.delete(item.coverPath)
                LookupState.Done(query = picker.query, alternatives = picker.results)
            } catch (e: Exception) {
                LookupState.Failed("Couldn't save the new match: ${e.localizedMessage}")
            }
            _status.update { status ->
                if (status is ScanStatus.Scanned && status.item.id == item.id) {
                    status.copy(item = if (newLookup is LookupState.Done) updated else status.item, lookup = newLookup)
                } else {
                    status
                }
            }
        }
    }

    private suspend fun chooseMatchForPreview(match: TmdbMatch, picker: MatchPicker) {
        val key = (_status.value as? ScanStatus.Scanned)?.takeIf { !it.saved }?.key ?: return
        val newPath = match.posterUrl?.let { coverStore.save(draftFileName(key, "poster", clock()), it) }
        val details = metadataLookup.tmdbDetails(match.tmdbId, match.tmdbType, settings.value.tmdbKey)
        val scanned = (_status.value as? ScanStatus.Scanned)?.takeIf { it.key == key && !it.saved && !it.saving }
        if (scanned == null) {
            newPath?.let { coverStore.delete(it) }
            return
        }
        _status.value = scanned.copy(
            item = scanned.item.copy(
                title = match.title,
                year = match.year,
                coverUrl = match.posterUrl,
                coverPath = newPath,
                tmdbId = match.tmdbId,
                tmdbType = match.tmdbType,
            ).withoutDetails().withDetails(details),
            draftTags = scanned.draftTags.withGenres(Category.Movie, genreTags(details?.genres)),
            lookup = LookupState.Done(query = picker.query, alternatives = picker.results),
        )
        scanned.item.coverPath?.takeIf { it != newPath }?.let { coverStore.delete(it) }
    }

    /** Handles a barcode scan. */
    /**
     * Handles a barcode or QR code scan, then tells [onTarget] where to go: a
     * tag whose code it is, an item already in the library (with a title), or
     * the scan screen. Not called for a cancelled scan.
     */
    fun onScanResult(result: ScanResult, onTarget: (ScanTarget) -> Unit = {}) {
        DebugLog.d("Scan result: $result")
        if (result !is ScanResult.Cancelled) discardPreview()
        when (result) {
            is ScanResult.Success -> viewModelScope.launch { onTarget(previewAndLookUp(result)) }
            is ScanResult.Failure -> {
                _status.value = ScanStatus.Failed(result.message)
                onTarget(ScanTarget.Screen)
            }
            ScanResult.Cancelled -> _status.value = ScanStatus.Cancelled
        }
    }

    /** The id of the bin with [code], created if there's none. */
    private val binLock = Mutex()

    private suspend fun ensureBin(code: String): Long = binLock.withLock {
        tagDao.findBinByCode(code)?.id ?: tagDao.insertBin(Bin(code = code, createdAt = clock()))
    }

    /**
     * Opens the bin for a code scanned on the Bins tab, creating it if it's new.
     * Reports a problem instead if the code is an item's barcode.
     */
    fun addBin(result: ScanResult, onResult: (binId: Long?, problem: String?) -> Unit) {
        val code = when (result) {
            is ScanResult.Success -> result.rawValue
            is ScanResult.Failure -> return onResult(null, result.message)
            ScanResult.Cancelled -> return
        }
        viewModelScope.launch {
            try {
                val item = dao.findByBarcode(code)
                if (item != null) {
                    onResult(null, "That code belongs to “${item.title ?: item.barcode}” in your library.")
                } else {
                    onResult(ensureBin(code), null)
                }
            } catch (e: Exception) {
                DebugLog.e("Couldn't add a bin", e)
                onResult(null, "Couldn't add the bin: ${e.localizedMessage}")
            }
        }
    }

    /**
     * Adds a bin with the next code, BIN-NNN ([nextBinCode]: after the highest number given so far,
     * [MetadataSettings.lastBinNumber], skipping item barcodes), named
     * [name]; a blank name, or one that's just the code, leaves it unnamed so the code shows.
     * [onCreated] gets its id.
     */
    fun createBin(name: String, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val id = binLock.withLock {
                    val taken = tagDao.observeBins().first().map { it.bin.code }.toMutableList<String?>()
                    val last = settingsStore.settings.value.lastBinNumber
                    var code = nextBinCode(taken, last)
                    while (dao.findByBarcode(code) != null) {
                        taken += code
                        code = nextBinCode(taken, last)
                    }
                    val number = binNumber(code) ?: last
                    settingsStore.update { it.copy(lastBinNumber = maxOf(it.lastBinNumber, number)) }
                    val wanted = name.trim().takeIf { it.isNotEmpty() && it != code }
                    tagDao.insertBin(Bin(code = code, name = wanted, createdAt = clock()))
                }
                onCreated(id)
            } catch (e: Exception) {
                DebugLog.e("Couldn't add a bin", e)
            }
        }
    }

    /** Names several bins at once ([names]: bin id to name; blank clears the name). Names can repeat. */
    fun renameBins(names: Map<Long, String>) {
        viewModelScope.launch {
            try {
                for ((id, name) in names) {
                    val bin = tagDao.getBin(id) ?: continue
                    val newName = name.trim().ifBlank { null }
                    if (newName != bin.name) tagDao.updateBin(bin.copy(name = newName))
                }
            } catch (e: Exception) {
                DebugLog.e("Couldn't rename ${names.size} bins", e)
            }
        }
    }

    /**
     * Links the scanned code to bin [id], replacing its old one (null [result] removes it).
     * [onProblem] says why not when the code is another bin's or an item's barcode.
     */
    fun setBinCode(id: Long, result: ScanResult?, onProblem: (String) -> Unit) {
        val code = when (result) {
            null -> null
            is ScanResult.Success -> result.rawValue
            is ScanResult.Failure -> return onProblem(result.message)
            ScanResult.Cancelled -> return
        }
        viewModelScope.launch {
            try {
                binLock.withLock {
                    val bin = tagDao.getBin(id) ?: return@withLock
                    if (code != null) {
                        val other = tagDao.findBinByCode(code)
                        if (other != null && other.id != id) return@withLock onProblem("That code is already on “${other.label}”.")
                        val item = dao.findByBarcode(code)
                        if (item != null) return@withLock onProblem("That code belongs to “${item.title ?: item.barcode}” in your library.")
                    }
                    tagDao.updateBin(bin.copy(code = code))
                }
            } catch (e: Exception) {
                DebugLog.e("Couldn't change bin $id's code", e)
                onProblem("Couldn't link the code: ${e.localizedMessage}")
            }
        }
    }

    /** Names bin [id] (blank clears the name, so its code shows). */
    fun renameBin(id: Long, name: String) = renameBins(mapOf(id to name))

    /** Deletes bin [id]; its items stay in the library, just in no bin. */
    fun deleteBin(id: Long) {
        viewModelScope.launch {
            try {
                val bin = tagDao.getBin(id) ?: return@launch
                val members = tagDao.observeItemsInBin(id).first()
                tagDao.clearBin(id)
                tagDao.deleteBin(id)
                offerUndo("Deleted bin “${bin.label}”", cleanup = { bin.photoPath?.let { tagPhotos.delete(it) } }) {
                    tagDao.insertBin(bin)
                    members.forEach { tagDao.restoreItemBin(it.id, bin.id, it.binnedAt) }
                }
            } catch (e: Exception) {
                DebugLog.e("Couldn't delete bin $id", e)
            }
        }
    }

    /** Puts items [itemIds] in bin [binId] (out of any other), or in no bin if null. */
    fun moveItemsToBin(itemIds: Set<Long>, binId: Long?) {
        if (itemIds.isEmpty()) return
        viewModelScope.launch {
            try {
                // Both the bins they leave and the one they go into count as updated.
                val touched = (tagDao.binsOfItems(itemIds.toList()) + listOfNotNull(binId)).distinct()
                val before = itemIds.mapNotNull { dao.getById(it) }
                val binTimes = touched.mapNotNull { tagDao.getBin(it) }.associate { it.id to it.updatedAt }
                tagDao.setItemsBin(itemIds.toList(), binId)
                tagDao.touchBins(touched, clock())
                val target = binId?.let { tagDao.getBin(it) }
                offerUndo(if (target == null) "Taken out of bin" else "Moved to “${target.label}”") {
                    before.forEach { tagDao.restoreItemBin(it.id, it.binId, it.binnedAt) }
                    binTimes.forEach { (id, at) -> tagDao.touchBins(listOf(id), at) }
                }
            } catch (e: Exception) {
                DebugLog.e("Couldn't move ${itemIds.size} items to bin $binId", e)
            }
        }
    }

    fun delete(item: Item) = deleteItems(listOf(item))

    /** Deletes [doomed] from the library, offering Undo; their artwork files go once Undo has passed. */
    fun deleteItems(doomed: Collection<Item>) {
        if (doomed.isEmpty()) return
        viewModelScope.launch {
            val saved = doomed.mapNotNull { dao.getById(it.id) }
            if (saved.isEmpty()) return@launch
            val links = tagDao.linksForItems(saved.map { it.id })
            val bins = saved.mapNotNull { it.binId }.distinct()
            val binTimes = bins.mapNotNull { tagDao.getBin(it) }.associate { it.id to it.updatedAt }
            saved.forEach {
                tagDao.deleteLinksForItem(it.id)
                dao.deleteById(it.id)
            }
            tagDao.touchBins(bins, clock())
            if ((_status.value as? ScanStatus.Scanned)?.item?.id in saved.map { it.id }) {
                _status.value = null
            }
            offerUndo(
                if (saved.size == 1) "Deleted “${saved[0].title ?: saved[0].barcode}”" else "Deleted ${saved.size} items",
                cleanup = {
                    saved.forEach { item ->
                        item.coverPath?.let { coverStore.delete(it) }
                        item.boxArtPath?.let { coverStore.delete(it) }
                    }
                },
            ) {
                saved.forEach { dao.insert(it) }
                links.forEach { tagDao.restoreLink(it.itemId, it.tagId, it.taggedAt) }
                binTimes.forEach { (id, at) -> tagDao.touchBins(listOf(id), at) }
            }
        }
    }

    /** The last change that can be undone, offered in a snackbar; null when there's none. */
    data class UndoOffer(val id: Long, val message: String)

    private val _undo = MutableStateFlow<UndoOffer?>(null)
    val undo: StateFlow<UndoOffer?> = _undo.asStateFlow()
    private var undoSeq = 0L
    private var undoRestore: (suspend () -> Unit)? = null
    private var undoCleanup: (suspend () -> Unit)? = null

    /**
     * Offers Undo for a change just made: [restore] puts it back; [cleanup] (deleting files)
     * runs once Undo is no longer offered. A new offer ends the previous one.
     */
    private suspend fun offerUndo(message: String, cleanup: suspend () -> Unit = {}, restore: suspend () -> Unit) {
        finishUndo()
        undoRestore = restore
        undoCleanup = cleanup
        _undo.value = UndoOffer(++undoSeq, message)
    }

    private suspend fun finishUndo() {
        val cleanup = undoCleanup
        undoRestore = null
        undoCleanup = null
        _undo.value = null
        try {
            cleanup?.invoke()
        } catch (e: Exception) {
            DebugLog.e("Couldn't clean up after a change", e)
        }
    }

    /** The snackbar for offer [id] closed without Undo: the change stays. */
    fun keepChange(id: Long) {
        if (_undo.value?.id != id) return
        viewModelScope.launch { finishUndo() }
    }

    /** Undo pressed for offer [id]: puts the change back. */
    fun undo(id: Long) {
        if (_undo.value?.id != id) return
        val restore = undoRestore
        undoRestore = null
        undoCleanup = null
        _undo.value = null
        viewModelScope.launch {
            try {
                restore?.invoke()
            } catch (e: Exception) {
                DebugLog.e("Couldn't undo", e)
            }
        }
    }

    fun setLookupOn(on: Boolean) = settingsStore.update { it.copy(lookupOn = on) }

    fun setOpenFoodFacts(on: Boolean) = settingsStore.update { it.copy(openFoodFacts = on) }

    fun setOpenProductsFacts(on: Boolean) = settingsStore.update { it.copy(openProductsFacts = on) }

    fun setTagListView(on: Boolean) = settingsStore.update { it.copy(tagListView = on) }

    fun setBinColumns(keys: Set<String>) = settingsStore.update { it.copy(binColumns = keys) }

    fun setTableColumns(entries: Set<String>) = settingsStore.update { it.copy(tableColumns = entries) }

    fun setListView(on: Boolean) = settingsStore.update { it.copy(listView = on) }

    fun setDebugLog(on: Boolean) {
        settingsStore.update { it.copy(debugLog = on) }
        DebugLog.enabled = on
        DebugLog.d("Debug log turned ${if (on) "on" else "off"}")
    }

    fun setTmdbKey(key: String) {
        settingsStore.update { it.copy(tmdbKey = key.trim()) }
        _keyCheck.value = null
    }

    private val _anthropicKeyCheck = MutableStateFlow<KeyCheck?>(null)
    val anthropicKeyCheck: StateFlow<KeyCheck?> = _anthropicKeyCheck.asStateFlow()

    fun setAnthropicKey(key: String) {
        settingsStore.update { it.copy(anthropicKey = key.trim()) }
        _anthropicKeyCheck.value = null
    }

    fun checkAnthropicKey() {
        _anthropicKeyCheck.value = KeyCheck.Checking
        viewModelScope.launch {
            val problem = photoIdentifier.checkAnthropicKey(settings.value.anthropicKey)
            _anthropicKeyCheck.value = if (problem == null) KeyCheck.Valid else KeyCheck.Invalid(problem)
        }
    }

    private val _rawgKeyCheck = MutableStateFlow<KeyCheck?>(null)
    val rawgKeyCheck: StateFlow<KeyCheck?> = _rawgKeyCheck.asStateFlow()

    fun setRawgKey(key: String) {
        settingsStore.update { it.copy(rawgKey = key.trim()) }
        _rawgKeyCheck.value = null
    }

    fun checkRawgKey() {
        _rawgKeyCheck.value = KeyCheck.Checking
        viewModelScope.launch {
            val problem = metadataLookup.checkRawgKey(settings.value.rawgKey)
            _rawgKeyCheck.value = if (problem == null) KeyCheck.Valid else KeyCheck.Invalid(problem)
        }
    }

    private val _photoAdd = MutableStateFlow<PhotoAdd?>(null)
    val photoAdd: StateFlow<PhotoAdd?> = _photoAdd.asStateFlow()

    /**
     * Starts adding items from a camera photo at [uri] (also used for Retake).
     * With [forScan], the photo replaces the current scan, whose barcode wasn't
     * found, and keeps its barcode if it shows a single item.
     */
    fun startPhotoAdd(uri: Uri, forScan: Boolean = false) {
        val previous = beginPhotoAdd(forScan)
        viewModelScope.launch {
            previous?.photoPath?.let { tagPhotos.delete(it) }
            val path = tagPhotos.importItemPhoto(uri)
            if (path == null) {
                _photoAdd.update { it?.copy(state = PhotoAddState.Failed("Couldn't read the photo.")) }
            } else {
                identifyPhoto(path)
            }
        }
    }

    /** Opens a fresh photo add (see [startPhotoAdd]) and returns the one it replaces. */
    internal fun beginPhotoAdd(forScan: Boolean): PhotoAdd? {
        val previous = _photoAdd.value
        val scanned = if (forScan) (_status.value as? ScanStatus.Scanned)?.takeIf { it.notFound }?.item else null
        if (scanned != null) {
            discardPreview()
            _status.value = null
        }
        // The review screen has no tags section, so none are carried in (they'd be added unseen).
        _photoAdd.value = PhotoAdd(
            tags = previous?.tags ?: DraftTags(),
            scanned = previous?.scanned ?: scanned,
        )
        return previous
    }

    /** Asks Claude what the photo at [path] shows, with the user's [description] if they gave one. */
    internal suspend fun identifyPhoto(path: String, description: String? = null) {
        val key = settings.value.anthropicKey
        val current = _photoAdd.value
        val tags = current?.tags ?: DraftTags()
        // Retrying keeps what the user typed and what they removed.
        val kept = current?.takeIf { it.photoPath == path }?.items.orEmpty().filter { it.manual }
        val removed = current?.takeIf { it.photoPath == path }?.removed.orEmpty()
        val base = PhotoAdd(path, tags = tags, scanned = current?.scanned, items = kept, removed = removed)
        if (key.isBlank()) {
            _photoAdd.value = base.copy(state = PhotoAddState.NoKey)
            return
        }
        _photoAdd.value = base
        val (state, found) = try {
            PhotoAddState.Listed to photoIdentifier.identify(path, key, tagNames(), description?.trim()?.ifBlank { null })
        } catch (e: IdentifyException) {
            PhotoAddState.Failed(e.message.orEmpty()) to emptyList()
        } catch (e: Exception) {
            DebugLog.e("Couldn't identify photo", e)
            PhotoAddState.Listed to emptyList()
        }
        val items = found
            .filter { titleKey(it.title) !in removed }
            .distinctBy { titleKey(it.title) }
            .map { PhotoItem(nextPhotoItemKey++, it.title, it.author, it.classification.category, it.classification.tag) }
        _photoAdd.update { add -> if (add?.photoPath != path) add else add.copy(state = state, items = items + add.items) }
        items.forEach { matchPhotoItem(path, it.key) }
    }

    private var nextPhotoItemKey = 1L

    private fun titleKey(title: String) = title.trim().lowercase()

    /** Asks Claude again about the current photo, with the user's [description] of what's in it. */
    fun retryPhoto(description: String) {
        val path = _photoAdd.value?.photoPath ?: return
        viewModelScope.launch { identifyPhoto(path, description) }
    }

    /**
     * Looks up photo item [key] by name if it's a movie or book, so its title, details
     * and official cover can be shown and saved.
     */
    private suspend fun matchPhotoItem(path: String, key: Long) {
        val item = _photoAdd.value?.takeIf { it.photoPath == path }?.items?.firstOrNull { it.key == key } ?: return
        fun update(change: (PhotoItem) -> PhotoItem) = _photoAdd.update { add ->
            if (add?.photoPath != path) add else add.copy(items = add.items.map { if (it.key == key) change(it) else it })
        }
        if (item.category == Category.Misc || !settings.value.lookupEnabledFor(item.category)) {
            update { it.copy(lookingUp = false, match = null) }
            return
        }
        update { it.copy(lookingUp = true, match = null) }
        val result = titleLookup(item.category, item.title, item.author)
        DebugLog.d("Photo match for ${item.title}: $result")
        // Unless the item was changed meanwhile.
        update { if (it.title == item.title && it.category == item.category) it.copy(lookingUp = false, match = result as? MetadataResult.Found) else it }
    }

    /** Searches TMDB (movies), the book catalogs, MusicBrainz or RAWG by name; [author] is a book's author or an album's artist. */
    private suspend fun titleLookup(category: Category, title: String, author: String?, year: Int? = null): MetadataResult = try {
        when (category) {
            Category.Movie -> metadataLookup.lookupTitle(title, year, settings.value.tmdbKey)
            Category.Book -> metadataLookup.searchBook(listOfNotNull(title, author).joinToString(" "))
            Category.Music -> metadataLookup.searchMusic(title, author)
            Category.Game -> metadataLookup.searchGame(title, settings.value.rawgKey)
            Category.Misc -> MetadataResult.NotFound("Only movies, books, music and games are looked up by name.")
        }
    } catch (e: Exception) {
        MetadataResult.Error("Lookup failed: ${e.localizedMessage ?: e::class.simpleName}")
    }

    /** Removes photo item [key]; a retry won't bring it back. */
    fun removePhotoItem(key: Long) {
        _photoAdd.update { add ->
            val item = add?.items?.firstOrNull { it.key == key } ?: return@update add
            add.copy(items = add.items - item, removed = add.removed + titleKey(item.title))
        }
    }

    /** Adds an item the user typed (Claude missed it, or there's no key); it's uncategorized until they say otherwise. */
    fun addPhotoItem(title: String) {
        val name = title.trim().ifEmpty { return }
        _photoAdd.update { add ->
            add?.copy(items = add.items + PhotoItem(nextPhotoItemKey++, name, manual = true), removed = add.removed - titleKey(name))
        }
    }

    /** Fixes photo item [key]'s name, author and type; a movie or book is looked up again. */
    fun editPhotoItem(key: Long, title: String, author: String?, category: Category) {
        val name = title.trim().ifEmpty { return }
        val path = _photoAdd.value?.photoPath ?: return
        var changed = false
        _photoAdd.update { add ->
            add?.copy(
                items = add.items.map { item ->
                    if (item.key != key) return@map item
                    val updated = item.copy(
                        title = name,
                        author = author?.trim()?.ifBlank { null }.takeIf { category.hasCreator },
                        category = category,
                        // Claude's tag only fits the kind it guessed.
                        tag = item.tag.takeIf { category == Category.Misc && item.category == Category.Misc },
                    )
                    changed = updated.title != item.title || updated.author != item.author || updated.category != item.category
                    if (changed) updated.copy(match = null) else item
                },
            )
        }
        if (changed) viewModelScope.launch { matchPhotoItem(path, key) }
    }

    /** Adds or removes a tag for every item in the photo. */
    fun setPhotoTag(tagId: Long, on: Boolean) {
        _photoAdd.update { add -> add?.copy(tags = add.tags.toggle(tagId, on)) }
    }

    fun cancelPhotoAdd() {
        val path = _photoAdd.value?.photoPath
        _photoAdd.value = null
        if (path != null) viewModelScope.launch { tagPhotos.delete(path) }
    }

    /**
     * Saves every item in the photo, each with its type tag (movie, book, Claude's tag
     * or "uncategorized") and the shared tags, then passes their ids to [onSaved].
     * Movies and books get what the catalogs found; anything without an official cover
     * gets a copy of the photo. With [another], the shared tags carry over to the next photo.
     */
    fun savePhotoAdd(another: Boolean = false, onSaved: (List<Long>) -> Unit) {
        val add = _photoAdd.value ?: return
        if (add.items.isEmpty() || add.saving) return
        _photoAdd.value = add.copy(saving = true)
        viewModelScope.launch {
            val ids = mutableListOf<Long>()
            val pending = mutableListOf<Item>()
            val covers = mutableListOf<Pair<Item, MetadataResult.Found>>()
            for (photoItem in add.items) {
                val saved = try {
                    savePhotoItem(add, photoItem)
                } catch (e: Exception) {
                    DebugLog.e("Couldn't save photo item ${photoItem.title}", e)
                    null
                } ?: continue
                ids += saved.id
                // Still being looked up: finish in the background.
                if (photoItem.lookingUp) pending += saved
                photoItem.match?.let { covers += saved to it }
            }
            if (ids.isEmpty()) {
                _photoAdd.update { it?.copy(saving = false) }
                return@launch
            }
            if (another) _carriedTagIds.value = add.tags.carried()
            _photoAdd.value = null
            onSaved(ids)
            // Covers download after the screen has closed, a few at a time; the photo is
            // kept until then as the fallback for items without one.
            val downloads = Semaphore(COVER_DOWNLOADS)
            val jobs = covers.map { (item, match) ->
                launch { downloads.withPermit { attachPhotoItemCover(item, match, add.photoPath) } }
            } + pending.map { item -> launch { downloads.withPermit { lookUpByTitle(item) } } }
            jobs.forEach { it.join() }
            add.photoPath?.let { tagPhotos.delete(it) }
        }
    }

    /** Downloads the official cover for a saved photo item, or falls back to a copy of [photoPath]. */
    private suspend fun attachPhotoItemCover(item: Item, match: MetadataResult.Found, photoPath: String?) {
        val cover = try {
            saveFirstCover(posterFileName(item.id), match)
        } catch (e: Exception) {
            DebugLog.e("Couldn't download the cover for item ${item.id}", e)
            null
        }
        val photo = if (cover == null) photoPath?.let { tagPhotos.copyItemPhoto(it) } else null
        if (cover == null && photo == null) return
        val latest = dao.getById(item.id) ?: return
        dao.update(latest.copy(coverUrl = cover?.first ?: latest.coverUrl, coverPath = cover?.second ?: photo))
    }

    private suspend fun savePhotoItem(add: PhotoAdd, photoItem: PhotoItem): Item? {
        val match = photoItem.match
        val category = photoItem.category
        // The barcode of a scan with no match belongs to the photo's only item.
        val scanned = add.scanned?.takeIf { add.items.size == 1 }
        val item = Item(
            barcode = scanned?.barcode.orEmpty(),
            barcodeFormat = scanned?.barcodeFormat.orEmpty(),
            barcodeType = scanned?.barcodeType ?: "Photo",
            addedAt = clock(),
            title = match?.title ?: photoItem.title,
            author = (photoItem.author ?: match?.author).takeIf { category.hasCreator },
            year = match?.year,
            tmdbId = match?.tmdbId,
            tmdbType = match?.tmdbType,
            category = category.key,
        ).withDetails(match?.details)
        val id = dao.insert(item)
        // A matched item's cover is downloaded after saving (attachPhotoItemCover); others keep the photo.
        val photo = if (match == null) add.photoPath?.let { tagPhotos.copyItemPhoto(it) } else null
        val saved = item.copy(id = id, coverPath = photo)
        if (saved.coverPath != null) dao.update(saved)
        val typeTag = when {
            category != Category.Misc -> reservedTag(category)?.id
            photoItem.tag != null -> findTag(normalTagName(photoItem.tag))?.id ?: ensureTag(photoItem.tag)
            else -> reservedTag(UNCATEGORIZED).id
        }
        (add.tags.ids + setOfNotNull(typeTag)).forEach { tagDao.addLink(id, it) }
        putInAddingBin(id)
        linkGenres(id, category, genreTags(match?.details?.genres))
        syncKind(id)
        return saved
    }

    /**
     * Finds the official cover (and year, author or TMDB match) for an item added
     * from a photo, or uses [known] if it was already found. The photo stays only
     * if no cover is found.
     */
    private suspend fun lookUpByTitle(item: Item, known: MetadataResult.Found? = null) {
        val title = item.title ?: return
        if (item.kind == Category.Misc) return
        val result = known ?: titleLookup(item.kind, title, item.author)
        DebugLog.d("Title lookup for item ${item.id}: $result")
        val (updatedItem, lookup) = when (result) {
            is MetadataResult.Found -> {
                val saved = saveFirstCover(posterFileName(item.id), result)
                val cover = saved?.second
                val latest = dao.getById(item.id) ?: return
                // Keep the name the user confirmed; add what the lookup knows.
                val updated = latest.copy(
                    year = result.year ?: latest.year,
                    author = latest.author ?: result.author,
                    tmdbId = result.tmdbId,
                    tmdbType = result.tmdbType,
                    coverUrl = saved?.first ?: latest.coverUrl,
                    coverPath = cover ?: latest.coverPath,
                ).withDetails(result.details)
                try {
                    dao.update(updated)
                    linkGenres(item.id, item.kind, genreTags(result.details?.genres))
                    // The photo is replaced by the proper artwork.
                    if (cover != null && latest.coverPath != null && latest.coverPath != cover) {
                        coverStore.delete(latest.coverPath)
                    }
                    updated to LookupState.Done(result.query, result.alternatives)
                } catch (e: Exception) {
                    DebugLog.e("Couldn't save title lookup", e)
                    latest to LookupState.Failed("Couldn't save the details: ${e.localizedMessage}")
                }
            }
            is MetadataResult.NotFound -> item to LookupState.NotFound(result.message)
            is MetadataResult.Error -> item to LookupState.Failed(result.message)
        }
        _status.update { status ->
            if (status is ScanStatus.Scanned && status.item.id == item.id) status.copy(item = updatedItem, lookup = lookup) else status
        }
    }

    fun checkTmdbKey() {
        val key = settings.value.tmdbKey
        _keyCheck.value = KeyCheck.Checking
        viewModelScope.launch {
            val problem = metadataLookup.checkTmdbKey(key)
            _keyCheck.value = if (problem == null) KeyCheck.Valid else KeyCheck.Invalid(problem)
        }
    }

    /** Shows what was scanned. A new item is only a preview until it's saved. */
    private suspend fun previewAndLookUp(result: ScanResult.Success): ScanTarget {
        val (bin, existing) = try {
            tagDao.findBinByCode(result.rawValue) to dao.findByBarcode(result.rawValue)
        } catch (e: Exception) {
            _status.value = ScanStatus.Failed("Couldn't check your library: ${e.localizedMessage ?: e::class.simpleName}")
            return ScanTarget.Screen
        }
        // A code stuck on a box or shelf: open its bin.
        if (bin != null) return ScanTarget.OpenBin(bin.id)
        val current = settings.value
        if (existing != null) {
            // Scanned while filling a bin: an item already in the library moves into it (with Undo).
            _addingToBin.value?.takeIf { it != existing.binId }?.let { moveItemsToBin(setOf(existing.id), it) }
            when {
                // Already in the library: open it.
                existing.title != null -> {
                    _status.value = ScanStatus.Scanned(existing, false, LookupState.Done())
                    return ScanTarget.OpenItem(existing.id)
                }
                // Untitled (never identified): the scan screen tries again.
                !current.lookupOn -> _status.value = ScanStatus.Scanned(existing, false, LookupState.Disabled)
                else -> {
                    _status.value = ScanStatus.Scanned(existing, false, LookupState.InProgress)
                    viewModelScope.launch { identifyBarcode(existing, existing.id) }
                }
            }
            return ScanTarget.Screen
        }
        // The type stays unset until Claude or the user says what this is.
        val draft = Item(
            barcode = result.rawValue,
            barcodeFormat = result.format,
            barcodeType = result.valueType,
            addedAt = clock(),
        )
        val key = nextDraftKey--
        _status.value = ScanStatus.Scanned(
            draft,
            isNew = true,
            lookup = if (current.lookupOn) LookupState.InProgress else LookupState.Disabled,
            saved = false,
            draftTags = DraftTags(_carriedTagIds.value),
            key = key,
        )
        if (current.lookupOn) viewModelScope.launch { identifyBarcode(draft, key) }
        return ScanTarget.Screen
    }

    /** Works out what a barcode is (the barcode database, then Claude's guess), then looks it up. */
    private suspend fun identifyBarcode(item: Item, key: Long) {
        val product = try {
            metadataLookup.lookupProduct(item.barcode)
        } catch (e: Exception) {
            MetadataResult.Error("Lookup failed: ${e.localizedMessage ?: e::class.simpleName}")
        }
        DebugLog.d("Product lookup: $product")
        val found = product as? MetadataResult.Found
        found?.let { p -> _status.update { s -> if (s is ScanStatus.Scanned && s.key == key) s.copy(productName = p.title) else s } }
        val classification = classifyBarcode(item.barcode, found)
        DebugLog.d("Identified ${item.barcode} as $classification")
        if (classification == null) {
            // No guess: show what the barcode database knows and let the user pick the type.
            if (found == null) applyLookup(key, item, product.problem()) { it } else enrich(item, key, found)
            return
        }
        setType(key, classification.category, classification.tag, classification.sure)
        // Only books (an ISBN) and music (MusicBrainz knows album barcodes) can be looked up by barcode alone;
        // others need the database's name.
        if (found == null && classification.category !in BARCODE_KINDS && classification.title == null) {
            applyLookup(key, item.copy(category = classification.category.key), product.problem()) { it }
            return
        }
        enrich(item.copy(category = classification.category.key), key, found, classification.title)
    }

    /** Claude's best guess at what the barcode is, or null without a key or an answer. */
    private suspend fun classifyBarcode(barcode: String, product: MetadataResult.Found?): Classification? {
        val key = settings.value.anthropicKey
        if (key.isBlank()) return null
        return try {
            photoIdentifier.classify(key, barcode, product?.title, product?.productCategory, tagNames())
        } catch (e: Exception) {
            DebugLog.e("Claude couldn't classify the barcode", e)
            null
        }
    }

    /**
     * Type-specific lookups for [item]: TMDB for movies, book catalogs for books,
     * and the [product]'s name and photos for anything else.
     */
    private suspend fun enrich(item: Item, key: Long, product: MetadataResult.Found?, searchTitle: String? = null) {
        val current = settings.value
        val clean = product?.let { cleanProductTitle(it.title) }
        // For movies and books, Claude's clean title, else the product name tidied
        // ("The Matrix (1999) [Blu-ray]" -> "The Matrix").
        val fromProduct = when {
            item.kind == Category.Misc -> product
            searchTitle != null -> (product ?: MetadataResult.Found(searchTitle, null, null, null, null, searchTitle))
                .copy(title = searchTitle, year = clean?.year, query = searchTitle)
            clean == null -> product
            else -> product.copy(title = clean.title, year = clean.year, query = clean.title)
        }
        val result: MetadataResult = try {
            when (item.kind) {
                Category.Movie -> if (fromProduct != null && current.lookupEnabled) {
                    metadataLookup.lookupTitle(fromProduct.title, fromProduct.year, current.tmdbKey)
                } else {
                    fromProduct
                }
                Category.Book -> {
                    // The barcode may be an ISBN; if the book catalogs don't know it, search by name.
                    val byBarcode = item.barcode.takeIf { it.isNotBlank() }?.let { metadataLookup.lookupBook(it) }
                    byBarcode as? MetadataResult.Found
                        ?: fromProduct?.let { metadataLookup.searchBook(it.title) as? MetadataResult.Found ?: it }
                        ?: byBarcode
                }
                Category.Music -> {
                    // MusicBrainz knows most album barcodes; if not, search by the product's name.
                    val byBarcode = item.barcode.takeIf { it.isNotBlank() && current.lookupOn }?.let { metadataLookup.lookupMusic(it) }
                    byBarcode as? MetadataResult.Found
                        ?: fromProduct?.let { metadataLookup.searchMusic(it.title, null) as? MetadataResult.Found ?: it }
                        ?: byBarcode
                }
                Category.Game -> if (fromProduct != null && current.lookupEnabledFor(Category.Game)) {
                    metadataLookup.searchGame(fromProduct.title, current.rawgKey) as? MetadataResult.Found ?: fromProduct
                } else {
                    fromProduct
                }
                Category.Misc -> fromProduct
            } ?: MetadataResult.NotFound("This barcode isn't in the barcode database.")
        } catch (e: Exception) {
            DebugLog.e("Lookup crashed", e)
            MetadataResult.Error("Lookup failed: ${e.localizedMessage ?: e::class.simpleName}")
        }
        DebugLog.d("Lookup result: $result")
        val found = result as? MetadataResult.Found ?: fromProduct
        if (found == null) {
            applyLookup(key, item, result.problem()) { it }
            return
        }
        val preview = item.id == 0L
        val time = clock()
        val boxArt = saveFirstBoxArt(
            if (preview) draftFileName(key, "box", time) else boxArtFileName(item.id),
            product?.boxArtUrls?.ifEmpty { null } ?: found.boxArtUrls,
        )
        val cover = saveFirstCover(if (preview) draftFileName(key, "poster", time) else posterFileName(item.id), found)
        DebugLog.d("Saved poster: ${cover?.second}, box art: ${boxArt?.first} -> ${boxArt?.second}")
        val lookup = (result as? MetadataResult.Error)?.let { LookupState.Failed(it.message) }
            ?: LookupState.Done(found.query, found.alternatives)
        applyLookup(key, item, lookup) {
            it.copy(
                title = found.title,
                year = found.year,
                // A TMDB poster that didn't download is retried later; other covers
                // that fail are often blank placeholders, so they're dropped.
                coverUrl = cover?.first ?: found.coverUrl.takeIf { item.kind == Category.Movie },
                coverPath = cover?.second,
                boxArtUrl = boxArt?.first ?: it.boxArtUrl,
                boxArtPath = boxArt?.second ?: it.boxArtPath,
                tmdbId = found.tmdbId,
                tmdbType = found.tmdbType,
                author = found.author ?: it.author,
            ).withDetails(found.details)
        }
        tagGenres(key, item.kind, found.details)
    }

    private fun MetadataResult.problem(): LookupState = when (this) {
        is MetadataResult.Found -> LookupState.Done(query, alternatives)
        is MetadataResult.NotFound -> LookupState.NotFound(message)
        is MetadataResult.Error -> LookupState.Failed(message)
    }

    /**
     * Records what the scan with [key] is: its category and type tag (the
     * category's tag, else [suggestedTag], reusing an existing tag by name).
     */
    private suspend fun setType(key: Long, category: Category, suggestedTag: String?, sure: Boolean = true) {
        val (name, existing) = typeTag(category, suggestedTag)
        var savedId: Long? = null
        _status.update { s ->
            if (s is ScanStatus.Scanned && s.key == key) {
                if (s.saved) savedId = s.item.id
                s.copy(
                    item = s.item.copy(category = category.key),
                    draftTags = if (s.saved) s.draftTags else s.draftTags.withType(name, existing),
                    suggestedTag = suggestedTag ?: s.suggestedTag,
                    typeUnsure = !sure,
                )
            } else {
                s
            }
        }
        savedId?.let { id ->
            // Already saved (the lookup finished late, or it was in the library): tag it now.
            try {
                (existing?.id ?: name?.let { ensureTag(it) })?.let { tagDao.addLink(id, it) }
            } catch (e: Exception) {
                DebugLog.e("Couldn't tag item $id", e)
            }
            syncKind(id)
        }
    }

    /** The tag that says what an item is: movie or book, else [suggestedTag] (an existing tag, or a name to create). */
    private suspend fun typeTag(category: Category, suggestedTag: String?): Pair<String?, Tag?> = try {
        reservedTag(category)?.let { it.name to it }
            ?: suggestedTag?.let(::normalTagName).let { name -> name to name?.let { findTag(it) } }
    } catch (e: Exception) {
        DebugLog.e("Couldn't find the tag for $category", e)
        (category.tagName ?: suggestedTag?.let(::normalTagName)) to null
    }

    private suspend fun findTag(name: String): Tag? = try {
        tagDao.findByName(name)
    } catch (e: Exception) {
        DebugLog.e("Couldn't look up tag $name", e)
        null
    }

    /** The user's tag names, for Claude to reuse. */
    private suspend fun tagNames(): List<String> = try {
        tagDao.observeTagsWithCounts().first().map { it.tag.name }
    } catch (e: Exception) {
        DebugLog.e("Couldn't read tags", e)
        emptyList()
    }

    /**
     * Applies a lookup to the scan card for [key] and, once the item is in the
     * library, to its saved row. Artwork for a preview discarded meanwhile is deleted.
     */
    private suspend fun applyLookup(key: Long, item: Item, lookup: LookupState, change: (Item) -> Item) {
        var shown: ScanStatus.Scanned? = null
        _status.update { s ->
            if (s is ScanStatus.Scanned && s.key == key) s.copy(item = change(s.item), lookup = lookup).also { shown = it } else s
        }
        val id = shown?.item?.id?.takeIf { it != 0L } ?: savedDrafts[key] ?: item.id.takeIf { it != 0L }
        if (id != null) {
            updateFresh(id, change)
        } else if (shown == null) {
            val dropped = change(item)
            listOfNotNull(dropped.coverPath, dropped.boxArtPath).forEach { coverStore.delete(it) }
        }
    }

    /** Saves the first of [found]'s covers that downloads as a real picture: its URL and saved path. */
    private suspend fun saveFirstCover(fileName: String, found: MetadataResult.Found): Pair<String, String>? {
        for (url in listOfNotNull(found.coverUrl) + found.moreCoverUrls) {
            val path = coverStore.save(fileName, url)
            if (path != null) return url to path
        }
        return null
    }

    /**
     * Retail image links are often dead or not images, so try a few in order.
     * Returns the working URL and its saved path.
     */
    private suspend fun saveFirstBoxArt(fileName: String, urls: List<String>): Pair<String, String>? {
        for (url in urls.take(MAX_BOX_ART_TRIES)) {
            val path = coverStore.save(fileName, url)
            if (path != null) return url to path
        }
        return null
    }

    private companion object {
        /** Kinds whose catalogs can find an item from its barcode alone. */
        val BARCODE_KINDS = setOf(Category.Book, Category.Music)
        const val MAX_BOX_ART_TRIES = 3
        const val MAX_ARTWORK_JOBS = 4
        /** Covers downloaded at once after adding items from a photo. */
        const val COVER_DOWNLOADS = 4
        /** Passes when merging duplicate tags (one per level of nesting). */
        const val MAX_TAG_DEPTH = 10
        const val SAVE_DEBOUNCE_MS = 400L
    }
}
