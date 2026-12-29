package com.kdeloach.homelibrary

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import com.kdeloach.homelibrary.ui.BinsListContent
import com.kdeloach.homelibrary.ui.BinDetailContent
import com.kdeloach.homelibrary.data.Bin
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kdeloach.homelibrary.data.Category
import com.kdeloach.homelibrary.data.Tag
import com.kdeloach.homelibrary.data.TagTree
import com.kdeloach.homelibrary.data.TagWithCount
import com.kdeloach.homelibrary.data.Item
import com.kdeloach.homelibrary.data.kind
import com.kdeloach.homelibrary.debug.DebugLog
import com.kdeloach.homelibrary.scan.ScanResult
import com.kdeloach.homelibrary.scan.startBarcodeScan
import com.kdeloach.homelibrary.scan.CameraCapture
import com.kdeloach.homelibrary.scan.CameraMode
import com.kdeloach.homelibrary.ui.AppIcons
import com.kdeloach.homelibrary.ui.ArtworkPickerContent
import com.kdeloach.homelibrary.ui.ItemContent
import com.kdeloach.homelibrary.ui.LibraryContent
import com.kdeloach.homelibrary.ui.LibraryViewModel
import com.kdeloach.homelibrary.ui.MatchPickerContent
import com.kdeloach.homelibrary.ui.PhotoAddContent
import com.kdeloach.homelibrary.ui.ScanResultContent
import com.kdeloach.homelibrary.ui.ScanStatus
import com.kdeloach.homelibrary.ui.ScanTarget
import kotlinx.coroutines.flow.flowOf
import com.kdeloach.homelibrary.ui.SettingsContent
import com.kdeloach.homelibrary.ui.SubTagsContent
import com.kdeloach.homelibrary.ui.BulkActions
import com.kdeloach.homelibrary.ui.TagDetailContent
import com.kdeloach.homelibrary.ui.NEW_TAG_ID
import com.kdeloach.homelibrary.ui.TagEditSheet
import com.kdeloach.homelibrary.ui.TagPickerSheet
import com.kdeloach.homelibrary.ui.TagsListContent
import com.kdeloach.homelibrary.ui.ItemEditContent
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as HomeLibraryApp
        val factory = viewModelFactory {
            initializer {
                LibraryViewModel(
                    app.database.itemDao(), app.settingsStore, app.metadataLookup, app.coverStore,
                    app.database.tagDao(), app.tagPhotos, app.photoIdentifier,
                )
            }
        }
        setContent {
            HomeLibraryTheme {
                App(viewModel = viewModel(factory = factory))
                CrashReportDialog(app)
            }
        }
    }
}

/**
 * Screens, kept as a back stack of route strings so it survives rotation:
 * the category keys ("movie", "book", "music", "game", "misc"; the Library tab), "bins" and "tags" are the
 * bottom-bar tabs; "settings", "scan", "item:ID", "bin:ID" and "tag:ID" sit on top.
 */
private const val TAGS = "tags"
private const val BINS = "bins"
private const val BIN = "bin:"
private const val SETTINGS = "settings"
private const val SCAN = "scan"
private const val ITEM = "item:"
private const val TAG = "tag:"
private const val EDIT = "edit:"
private const val SUBTAGS = "subtags:"

@Composable
private fun App(viewModel: LibraryViewModel) {
    val context = LocalContext.current
    var stackText by rememberSaveable { mutableStateOf(Category.Movie.key) }
    val stack = stackText.split('|')
    val top = stack.last()
    // The Library chip (or Tags) under everything else.
    val tabCategory = Category.of(stack.first())
    // The Library tab reopens on the chip last shown.
    var libraryCategory by rememberSaveable { mutableStateOf(Category.Movie.key) }
    LaunchedEffect(stack.first()) {
        if (Category.entries.any { it.key == stack.first() }) libraryCategory = stack.first()
    }
    fun push(route: String) {
        if (top != route) stackText = "$stackText|$route"
    }
    fun pop() {
        if (stack.size > 1) stackText = stack.dropLast(1).joinToString("|")
    }
    // An item page's up arrow: back past any other item pages to the nearest tag page or tab
    // (system Back still goes one screen at a time).
    fun navigateUp() {
        val kept = stack.dropLast(1).dropLastWhile { it.startsWith(ITEM) || it.startsWith(EDIT) }
        stackText = kept.ifEmpty { stack.take(1) }.joinToString("|")
    }

    val matchPicker by viewModel.matchPicker.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    // The Tags tab's expanded tags, kept here so they stay open while tag pages are visited.
    var expandedTags by rememberSaveable { mutableStateOf(LongArray(0)) }
    // Bulk mode (long press on an item in any item list) does these.
    val bulkActions = BulkActions(
        tags = tags,
        setTag = viewModel::setTagOnItems,
        createTag = { name, parentId, onReady -> viewModel.createTag(name, parentId, onReady) },
        delete = { doomed -> doomed.forEach(viewModel::delete) },
    )
    // A tag page's up arrow: to its parent tag (reusing that page if it's already in the trail),
    // or to the Tags tab from a top-level tag.
    fun tagUp(id: Long) {
        val parentId = tags.firstOrNull { it.tag.id == id }?.tag?.parentId
        if (parentId == null || tags.none { it.tag.id == parentId }) {
            stackText = TAGS
            return
        }
        val below = stack.dropLast(1)
        val parentRoute = "$TAG$parentId"
        val at = below.lastIndexOf(parentRoute)
        stackText = (if (at >= 0) below.take(at + 1) else below + parentRoute).joinToString("|")
    }
    val picker = matchPicker
    val artworkPicker by viewModel.artworkPicker.collectAsStateWithLifecycle()
    val artPicker = artworkPicker
    val photoAddState by viewModel.photoAdd.collectAsStateWithLifecycle()
    val photoAdd = photoAddState

    // The in-app camera (scan a barcode or take a photo), drawn over everything while open:
    // the mode it's in, or null when closed. + opens it in the mode last used.
    var cameraMode by rememberSaveable { mutableStateOf<CameraMode?>(null) }
    var lastCameraMode by rememberSaveable { mutableStateOf(CameraMode.Barcode) }
    // True while adding a photo for a scanned barcode that wasn't found.
    var photoForScan by rememberSaveable { mutableStateOf(false) }
    fun closeCamera() {
        cameraMode = null
    }
    val photo = { cameraMode = CameraMode.Photo }
    val photoForNotFoundScan = {
        photoForScan = true
        photo()
    }
    // A photo already on the phone (from the camera's gallery button too).
    val choosePhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            closeCamera()
            viewModel.startPhotoAdd(uri, forScan = photoForScan)
            photoForScan = false
        }
    }
    val gallery = {
        choosePhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val galleryForNotFoundScan = {
        photoForScan = true
        gallery()
    }

    // A code read by the camera: something already in the library opens; anything else goes to the scan screen.
    val onScanned = { result: ScanResult ->
        viewModel.onScanResult(result) { target ->
            val route = when (target) {
                ScanTarget.Screen -> SCAN
                is ScanTarget.OpenItem -> "$ITEM${target.id}"
                is ScanTarget.OpenTag -> "$TAG${target.id}"
                is ScanTarget.OpenBin -> "$BIN${target.id}"
            }
            if (stackText.split('|').last() != route) stackText = "$stackText|$route"
        }
    }
    val scan = { cameraMode = CameraMode.Barcode }
    val openCamera = { cameraMode = lastCameraMode }
    val leaveScan = {
        viewModel.endScanSession()
        pop()
    }

    // The sidebar (☰ in each tab's search box): shortcuts to each kind of item, and Settings.
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    val openDrawer: () -> Unit = { drawerScope.launch { drawerState.open() } }
    fun fromDrawer(route: String) {
        closeDrawer()
        stackText = if (route == SETTINGS) "$stackText|$SETTINGS" else route
    }
    val allItems by viewModel.items.collectAsStateWithLifecycle()
    val kindCounts = remember(allItems) { allItems.groupingBy { it.kind }.eachCount() }
    val closeDrawer: () -> Unit = { drawerScope.launch { drawerState.close() } }
    ModalNavigationDrawer(
        drawerState = drawerState,
        // Only drag it closed: an edge swipe to open would fight the tabs' own gestures.
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                Text(
                    "Home Library",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 28.dp, top = 24.dp, bottom = 12.dp),
                )
                for (kind in Category.entries) {
                    NavigationDrawerItem(
                        label = { Text(kind.label) },
                        icon = { Icon(kindIcon(kind), contentDescription = null) },
                        badge = { Text((kindCounts[kind] ?: 0).toString()) },
                        selected = stack.size == 1 && top == kind.key,
                        onClick = { fromDrawer(kind.key) },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
                NavigationDrawerItem(
                    label = { Text("Settings") },
                    icon = { Icon(AppIcons.Settings, contentDescription = null) },
                    selected = false,
                    onClick = { fromDrawer(SETTINGS) },
                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                )
            }
        },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                if (cameraMode == null && picker == null && artPicker == null && photoAdd == null && stack.size == 1) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = top != TAGS && top != BINS,
                            onClick = { stackText = libraryCategory },
                            icon = { Icon(AppIcons.Library, contentDescription = null) },
                            label = { Text("Library") },
                        )
                        NavigationBarItem(
                            selected = top == BINS,
                            onClick = { stackText = BINS },
                            icon = { Icon(AppIcons.Bin, contentDescription = null) },
                            label = { Text("Bins") },
                        )
                        NavigationBarItem(
                            selected = top == TAGS,
                            onClick = { stackText = TAGS },
                            icon = { Icon(AppIcons.Tag, contentDescription = null) },
                            label = { Text("Tags") },
                        )
                    }
                }
            },
        ) { innerPadding ->
            val modifier = Modifier.padding(innerPadding)
            val camera = cameraMode
            if (camera != null) {
                val close = {
                    closeCamera()
                    photoForScan = false
                }
                BackHandler(onBack = close)
                CameraCapture(
                    mode = camera,
                    onModeChange = {
                        cameraMode = it
                        lastCameraMode = it
                    },
                    onBarcode = { result ->
                        close()
                        onScanned(result)
                    },
                    onPhoto = { uri ->
                        closeCamera()
                        viewModel.startPhotoAdd(uri, forScan = photoForScan)
                        photoForScan = false
                    },
                    onGallery = gallery,
                    onClose = close,
                    modifier = modifier,
                )
                return@Scaffold
            }
            if (picker != null) {
                BackHandler(onBack = viewModel::closeMatchPicker)
                MatchPickerContent(
                    picker = picker,
                    onSearch = viewModel::searchMatches,
                    onChoose = viewModel::chooseMatch,
                    onCancel = viewModel::closeMatchPicker,
                    modifier = modifier,
                )
                return@Scaffold
            }
            if (photoAdd != null) {
                BackHandler(onBack = viewModel::cancelPhotoAdd)
                var pickingPhotoTags by rememberSaveable { mutableStateOf(false) }
                var editingPhotoTag by remember { mutableStateOf<Tag?>(null) }
                PhotoAddContent(
                    add = photoAdd,
                    onSave = { another ->
                        viewModel.savePhotoAdd(another) { ids ->
                            when {
                                another -> photo()
                                // One item opens its page; several are announced.
                                ids.size == 1 -> push("$ITEM${ids.single()}")
                                else -> Toast.makeText(context, "Added ${ids.size} items.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    allTags = tags.map { it.tag },
                    sharedTags = photoAdd.tags.chips(tags.map { it.tag }),
                    onRemoveItem = viewModel::removePhotoItem,
                    onEditItem = viewModel::editPhotoItem,
                    onAddItem = viewModel::addPhotoItem,
                    onRetry = viewModel::retryPhoto,
                    onAddTag = { pickingPhotoTags = true },
                    onTagClick = { editingPhotoTag = it },
                    onRetake = photo,
                    onCancel = viewModel::cancelPhotoAdd,
                    onOpenSettings = {
                        viewModel.cancelPhotoAdd()
                        push(SETTINGS)
                    },
                    modifier = modifier,
                )
                editingPhotoTag?.let { editing ->
                    DraftTagEditSheet(
                        tag = editing,
                        tags = tags,
                        onSet = viewModel::setPhotoTag,
                        createTag = { name, parentId, onReady -> viewModel.createTag(name, parentId, onReady) },
                        onDismiss = { editingPhotoTag = null },
                    )
                }
                if (pickingPhotoTags) {
                    TagPickerSheet(
                        tags = tags,
                        selected = photoAdd.tags.ids,
                        onToggle = viewModel::setPhotoTag,
                        onCreate = { name, parentId -> viewModel.createTag(name, parentId) { viewModel.setPhotoTag(it, true) } },
                        onDismiss = { pickingPhotoTags = false },
                    )
                }
                return@Scaffold
            }
            if (artPicker != null) {
                BackHandler(onBack = viewModel::closeArtworkPicker)
                ArtworkPickerContent(
                    picker = artPicker,
                    onChoose = viewModel::chooseArtwork,
                    onCancel = viewModel::closeArtworkPicker,
                    modifier = modifier,
                )
                return@Scaffold
            }
            when {
                // Back closes the sidebar first.
                drawerState.isOpen -> BackHandler(onBack = closeDrawer)
                top == SCAN -> BackHandler(onBack = leaveScan)
                stack.size == 1 && (top == TAGS || top == BINS) -> BackHandler { stackText = libraryCategory }
                stack.size > 1 -> BackHandler { pop() }
            }
            when {
                top == SETTINGS -> SettingsRoute(viewModel, onBack = ::pop, modifier = modifier)
                top == SCAN -> {
                    val scanStatus = status
                    if (scanStatus == null) {
                        LaunchedEffect(Unit) { pop() }
                        return@Scaffold
                    }
                    val scanned = scanStatus as? ScanStatus.Scanned
                    // A saved item's tags come from the library; a preview's are held until it's saved.
                    val savedId = if (scanned != null && scanned.saved) scanned.item.id else null
                    val savedTags by remember(savedId) {
                        savedId?.let { viewModel.tagsForItem(it) } ?: flowOf(emptyList<Tag>())
                    }.collectAsStateWithLifecycle(initialValue = emptyList())
                    val scanTags = if (scanned != null && !scanned.saved) {
                        scanned.draftTags.chips(tags.map { it.tag })
                    } else {
                        savedTags
                    }
                    var picking by rememberSaveable { mutableStateOf(false) }
                    var editingScanTag by remember { mutableStateOf<Tag?>(null) }
                    editingScanTag?.let { editing ->
                        DraftTagEditSheet(
                            tag = editing,
                            tags = tags,
                            onSet = viewModel::setScanTag,
                            createTag = { name, parentId, onReady -> viewModel.createTag(name, parentId, onReady) },
                            onDismiss = { editingScanTag = null },
                        )
                    }
                    ScanResultContent(
                        status = scanStatus,
                        canPickMatch = settings.lookupEnabled &&
                            (scanStatus as? ScanStatus.Scanned)?.item?.kind == Category.Movie,
                        onPickMatch = { viewModel.openMatchPicker() },
                        onOpenSettings = { push(SETTINGS) },
                        onSave = { viewModel.saveScan() },
                        onScanAnother = { viewModel.scanAnother(scan) },
                        onBack = leaveScan,
                        modifier = modifier,
                        tags = scanTags,
                        onAddTag = { picking = true },
                        onTagClick = { editingScanTag = it },
                        onNotesChange = viewModel::setScanNotes,
                        onTakePhoto = photoForNotFoundScan,
                        onChoosePhoto = galleryForNotFoundScan,
                    )
                    if (picking) {
                        TagPickerSheet(
                            tags = tags,
                            selected = scanTags.map { it.id }.toSet(),
                            onToggle = viewModel::setScanTag,
                            onCreate = { name, parentId -> viewModel.createTag(name, parentId) { viewModel.setScanTag(it, true) } },
                            onDismiss = { picking = false },
                        )
                    }
                }
                top.startsWith(ITEM) -> {
                    val id = top.removePrefix(ITEM).toLong()
                    val item by remember(id) { viewModel.item(id) }.collectAsStateWithLifecycle(initialValue = null)
                    val itemTags by remember(id) { viewModel.tagsForItem(id) }.collectAsStateWithLifecycle(initialValue = emptyList())
                    var picking by rememberSaveable { mutableStateOf(false) }
                    val shown = item ?: return@Scaffold
                    key(id) {
                        ItemContent(
                            item = shown,
                            tags = itemTags,
                            canChooseArtwork = settings.lookupEnabledFor(shown.kind),
                            onBack = ::navigateUp,
                            onAddTag = { picking = true },
                            onTagClick = { push("$TAG${it.id}") },
                            onRemoveTag = { viewModel.setItemTag(id, it.id, false) },
                            onEdit = { push("$EDIT$id") },
                            onNotesChange = { viewModel.setItemNotes(id, it) },
                            onChooseArtwork = { viewModel.openArtworkPicker(shown) },
                            onDelete = {
                                pop()
                                viewModel.delete(shown)
                            },
                            modifier = modifier,
                        )
                    }
                    if (picking) {
                        TagPickerSheet(
                            tags = tags,
                            selected = itemTags.map { it.id }.toSet(),
                            onToggle = { tagId, on -> viewModel.setItemTag(id, tagId, on) },
                            onCreate = { name, parentId -> viewModel.createTag(name, parentId) { viewModel.setItemTag(id, it, true) } },
                            onDismiss = { picking = false },
                        )
                    }
                }
                top.startsWith(EDIT) -> {
                    val id = top.removePrefix(EDIT).toLong()
                    val item by remember(id) { viewModel.item(id) }.collectAsStateWithLifecycle(initialValue = null)
                    // Wait for the item's tags so the editor starts from them.
                    val itemTags by remember(id) { viewModel.tagsForItem(id) }.collectAsStateWithLifecycle(initialValue = null)
                    val shown = item ?: return@Scaffold
                    val startTags = itemTags ?: return@Scaffold
                    key(id) {
                        ItemEditContent(
                            item = shown,
                            tags = tags,
                            initialTagIds = startTags.map { it.id }.toSet(),
                            onClose = ::pop,
                            onSave = { title, tagIds -> viewModel.saveItemEdits(id, title, tagIds) { pop() } },
                            onCreateTag = { name, parentId, onReady -> viewModel.createTag(name, parentId, onReady) },
                            modifier = modifier,
                        )
                    }
                }
                top.startsWith(TAG) -> {
                    val id = top.removePrefix(TAG).toLong()
                    TagRoute(
                        viewModel, id, tags, bulkActions,
                        onOpenBin = { bin -> push("$BIN${bin.id}") },
                        onBack = { tagUp(id) },
                        onItemClick = { push("$ITEM${it.id}") },
                        onOpenTag = { push("$TAG${it.id}") },
                        onShowAllSubTags = { push("$SUBTAGS$id") },
                        modifier = modifier,
                    )
                }
                top.startsWith(SUBTAGS) -> {
                    val id = top.removePrefix(SUBTAGS).toLong()
                    val parent = tags.firstOrNull { it.tag.id == id }?.tag ?: return@Scaffold
                    SubTagsContent(
                        tag = parent,
                        subTags = tags.filter { it.tag.parentId == id },
                        onOpen = { push("$TAG${it.id}") },
                        onBack = ::pop,
                        modifier = modifier,
                    )
                }
                top == BINS -> {
                    val bins by viewModel.bins.collectAsStateWithLifecycle()
                    BinsListContent(
                        bins = bins,
                        tags = tags,
                        onOpen = { push("$BIN${it.id}") },
                        onScanBin = {
                            startBarcodeScan(context) { result ->
                                viewModel.addBin(result) { binId, problem ->
                                    problem?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                                    binId?.let { push("$BIN$it") }
                                }
                            }
                        },
                        onOpenMenu = openDrawer,
                        modifier = modifier,
                    )
                }
                top.startsWith(BIN) -> {
                    val id = top.removePrefix(BIN).toLong()
                    val bin by remember(id) { viewModel.observeBin(id) }.collectAsStateWithLifecycle(initialValue = null)
                    val shown = bin ?: return@Scaffold
                    val binItems by remember(shown.code) { viewModel.itemsForCode(shown.code) }
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    val binTags = tags.map { it.tag }.filter { it.code == shown.code }
                    var picking by rememberSaveable { mutableStateOf(false) }
                    key(id) {
                        BinDetailContent(
                            bin = shown,
                            binTags = binTags,
                            items = binItems,
                            onBack = ::pop,
                            onRename = { viewModel.renameBin(id, it) },
                            onDelete = {
                                pop()
                                viewModel.deleteBin(id)
                            },
                            onAddTags = { picking = true },
                            onOpenTag = { push("$TAG${it.id}") },
                            onRemoveTag = { viewModel.setTagInBin(shown.code, it.id, false) },
                            onItemClick = { push("$ITEM${it.id}") },
                            modifier = modifier,
                            onItemShown = viewModel::ensureArtwork,
                        )
                    }
                    if (picking) {
                        TagPickerSheet(
                            tags = tags,
                            selected = binTags.map { it.id }.toSet(),
                            onToggle = { tagId, on -> viewModel.setTagInBin(shown.code, tagId, on) },
                            onCreate = { name, parentId ->
                                viewModel.createTag(name, parentId) { viewModel.setTagInBin(shown.code, it, true) }
                            },
                            onDismiss = { picking = false },
                        )
                    }
                }
                top == TAGS -> {
                    // + scans a code for the new tag first; cancelling still lets you name one without a code.
                    var namingTag by rememberSaveable { mutableStateOf(false) }
                    var newTagCode by rememberSaveable { mutableStateOf<String?>(null) }
                    TagsListContent(
                        tags = tags,
                        onOpen = { push("$TAG${it.id}") },
                        onAddClick = openCamera,
                        onAdd = {
                            newTagCode = null
                            namingTag = true
                        },
                        naming = namingTag,
                        newTagCode = newTagCode,
                        // Optional: link a code from the New tag dialog. One already in use opens its owner instead.
                        onScanNewTagCode = {
                            startBarcodeScan(context) { result ->
                                when (result) {
                                    is ScanResult.Success -> viewModel.findCodeOwner(result.rawValue) { owner ->
                                        when (owner) {
                                            is ScanTarget.OpenTag -> {
                                                Toast.makeText(context, "That code is already linked to this tag.", Toast.LENGTH_SHORT).show()
                                                namingTag = false
                                                push("$TAG${owner.id}")
                                            }
                                            is ScanTarget.OpenItem -> {
                                                Toast.makeText(context, "That code belongs to an item in your library.", Toast.LENGTH_SHORT).show()
                                                namingTag = false
                                                push("$ITEM${owner.id}")
                                            }
                                            else -> newTagCode = result.rawValue
                                        }
                                    }
                                    is ScanResult.Failure -> Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                                    ScanResult.Cancelled -> Unit
                                }
                            }
                        },
                        onRemoveNewTagCode = { newTagCode = null },
                        onCreate = { name ->
                            namingTag = false
                            viewModel.createTagWithCode(name, newTagCode) { push("$TAG$it") }
                            newTagCode = null
                        },
                        onCancelCreate = {
                            namingTag = false
                            newTagCode = null
                        },
                        onOpenMenu = openDrawer,
                        modifier = modifier,
                        expanded = expandedTags.toSet(),
                        onToggleExpanded = { tagId ->
                            expandedTags = if (tagId in expandedTags) expandedTags.filter { it != tagId }.toLongArray() else expandedTags + tagId
                        },
                    )
                }
                else -> {
                    val tabItems = remember(allItems, tabCategory) { allItems.filter { it.kind == tabCategory } }
                    // Each tab gets a fresh search box and sort.
                    key(tabCategory) {
                        LibraryContent(
                            category = tabCategory,
                            onCategoryChange = { stackText = it.key },
                            items = tabItems,
                            listView = settings.listView,
                            onListViewChange = viewModel::setListView,
                            onAddClick = openCamera,
                            onOpenMenu = openDrawer,
                            onItemClick = { push("$ITEM${it.id}") },
                            modifier = modifier,
                            onItemShown = viewModel::ensureArtwork,
                            bulk = bulkActions,
                        )
                    }
                }
            }
        }
    }
}

/** The sidebar icon for each kind of item. */
private fun kindIcon(kind: Category) = when (kind) {
    Category.Movie -> AppIcons.Movie
    Category.Book -> AppIcons.Book
    Category.Music -> AppIcons.MusicNote
    Category.Game -> AppIcons.Game
    Category.Misc -> AppIcons.Misc
}

@Composable
private fun TagRoute(
    viewModel: LibraryViewModel,
    id: Long,
    allTags: List<TagWithCount>,
    bulk: BulkActions,
    onOpenBin: (Bin) -> Unit,
    onBack: () -> Unit,
    onItemClick: (Item) -> Unit,
    onOpenTag: (Tag) -> Unit,
    onShowAllSubTags: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Opening a tag moves it to the front of its parent's sub-tags.
    LaunchedEffect(id) { viewModel.markTagViewed(id) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tag by remember(id) { viewModel.tag(id) }.collectAsStateWithLifecycle(initialValue = null)
    val items by remember(id) { viewModel.itemsForTag(id) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val taggedAt by remember(id) { viewModel.taggedAt(id) }.collectAsStateWithLifecycle(initialValue = emptyMap())
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = cameraUri
        cameraUri = null
        if (saved && uri != null) viewModel.setTagPhoto(id, Uri.parse(uri))
    }
    val choosePhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setTagPhoto(id, uri)
    }
    val shown = tag ?: return
    val bins by viewModel.bins.collectAsStateWithLifecycle()
    val bin = shown.code?.let { code -> bins.firstOrNull { it.bin.code == code }?.bin }
    // This tag and its sub-tags: the page lists their items too, so removing or moving takes them all off.
    fun subtreeIds(): Set<Long> {
        val tree = TagTree(allTags.map { it.tag })
        return allTags.map { it.tag }.filter { it.id == id || tree.isUnder(it, id) }.map { it.id }.toSet()
    }
    key(id) {
        TagDetailContent(
            tag = shown,
            items = items,
            subTags = allTags.filter { it.tag.parentId == shown.id },
            allSubTagCount = TagTree(allTags.map { it.tag }).let { tree -> allTags.count { tree.isUnder(it.tag, shown.id) } },
            onOpenTag = onOpenTag,
            onAddSubTag = { name -> viewModel.createTag(name, parentId = shown.id) },
            onBack = onBack,
            onRename = { name, onResult -> viewModel.renameTag(id, name, onResult) },
            onDelete = {
                onBack()
                viewModel.deleteTag(id)
            },
            onTakePhoto = {
                val uri = viewModel.newCameraUri()
                cameraUri = uri.toString()
                takePicture.launch(uri)
            },
            onChoosePhoto = {
                choosePhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onRemovePhoto = { viewModel.removeTagPhoto(id) },
            onScanCode = {
                startBarcodeScan(context) { result ->
                    // On success the tag page shows the linked code; only problems need a message.
                    viewModel.linkTagCode(id, result) { problem ->
                        problem?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                    }
                }
            },
            onRemoveCode = { viewModel.unlinkTagCode(id) },
            binLabel = bin?.label,
            onOpenBin = { bin?.let(onOpenBin) },
            onColorChange = { viewModel.setTagColor(id, it) },
            onNotesChange = { viewModel.setTagNotes(id, it) },
            onItemClick = onItemClick,
            modifier = modifier,
            onItemShown = viewModel::ensureArtwork,
            onShowAllSubTags = onShowAllSubTags,
            ancestors = TagTree(allTags.map { it.tag }).ancestors(shown),
            listView = settings.tagListView,
            onListViewChange = viewModel::setTagListView,
            bulk = bulk,
            taggedAt = taggedAt,
            // The page lists the sub-tags' items too, so take those tags off as well.
            onRemoveFromTag = { itemIds -> viewModel.removeTagsFromItems(itemIds, subtreeIds()) },
            onMoveToTag = { itemIds, toTagIds -> viewModel.moveItemsToTag(itemIds, subtreeIds(), toTagIds) },
        )
    }
}

@Composable
private fun SettingsRoute(viewModel: LibraryViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val keyCheck by viewModel.keyCheck.collectAsStateWithLifecycle()
    val anthropicKeyCheck by viewModel.anthropicKeyCheck.collectAsStateWithLifecycle()
    val rawgKeyCheck by viewModel.rawgKeyCheck.collectAsStateWithLifecycle()
    SettingsContent(
        settings = settings,
        keyCheck = keyCheck,
        onLookupOnChange = viewModel::setLookupOn,
        onTmdbKeyChange = viewModel::setTmdbKey,
        onCheckKey = viewModel::checkTmdbKey,
        onDebugLogChange = viewModel::setDebugLog,
        onOpenFoodFactsChange = viewModel::setOpenFoodFacts,
        onOpenProductsFactsChange = viewModel::setOpenProductsFacts,
        onShareDebugLog = {
            val log = DebugLog.read()
            if (log.isBlank()) {
                Toast.makeText(context, "The debug log is empty.", Toast.LENGTH_SHORT).show()
            } else {
                shareText(context, "Home Library debug log", log)
            }
        },
        onClearDebugLog = {
            DebugLog.clear()
            Toast.makeText(context, "Debug log cleared.", Toast.LENGTH_SHORT).show()
        },
        onBack = onBack,
        anthropicKeyCheck = anthropicKeyCheck,
        onAnthropicKeyChange = viewModel::setAnthropicKey,
        onCheckAnthropicKey = viewModel::checkAnthropicKey,
        rawgKeyCheck = rawgKeyCheck,
        onRawgKeyChange = viewModel::setRawgKey,
        onCheckRawgKey = viewModel::checkRawgKey,
        showDeveloperOptions = BuildConfig.DEBUG,
        onAddSamples = { set ->
            viewModel.addSamples(set)
            Toast.makeText(context, "Adding sample ${set.label}\u2026", Toast.LENGTH_SHORT).show()
        },
        onRemoveSamples = {
            viewModel.removeSamples()
            Toast.makeText(context, "Removing samples\u2026", Toast.LENGTH_SHORT).show()
        },
        modifier = modifier,
    )
}

/** After a crash, offers to share the saved report on the next launch. */
@Composable
private fun CrashReportDialog(app: HomeLibraryApp) {
    val context = LocalContext.current
    var report by rememberSaveable { mutableStateOf(app.crashReporter.pendingReport()) }
    val text = report ?: return
    val dismiss = {
        app.crashReporter.dismiss()
        report = null
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Home Library closed unexpectedly") },
        text = {
            Text(
                "A crash report was saved. Share it to help fix the problem.\n\n" +
                    text.lineSequence().drop(6).firstOrNull { it.isNotBlank() }.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                shareText(context, "Home Library crash report", text)
                dismiss()
            }) { Text("Share report") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Dismiss") } },
    )
}

private fun shareText(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, subject))
}

/**
 * [TagEditSheet] for a tag on an item being added (scan or photo): changes go
 * through [onSet], like the tag picker's ticks. A suggested or genre tag that will
 * only be created on save (a negative id, e.g. [NEW_TAG_ID]) can only be removed.
 */
@Composable
private fun DraftTagEditSheet(
    tag: Tag,
    tags: List<TagWithCount>,
    onSet: (tagId: Long, on: Boolean) -> Unit,
    createTag: (name: String, parentId: Long, onReady: (Long) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val existing = tag.id > 0
    val replace: (Long) -> Unit = { newId ->
        onSet(newId, true)
        onSet(tag.id, false)
    }
    TagEditSheet(
        tag = tag,
        subTags = if (existing) tags.filter { it.tag.parentId == tag.id } else emptyList(),
        onUseSubTag = { sub ->
            replace(sub.id)
            onDismiss()
        },
        onCreateSubTag = if (existing) {
            { name ->
                createTag(name, tag.id, replace)
                onDismiss()
            }
        } else {
            null
        },
        onOpenTag = null,
        onRemove = {
            onSet(tag.id, false)
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}
