package com.kdeloach.homelibrary

import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.animation.ExperimentalSharedTransitionApi
import com.kdeloach.homelibrary.ui.LocalNavAnimatedScope
import com.kdeloach.homelibrary.ui.LocalSharedTransitionScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.BackEventCompat
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.runtime.CompositionLocalProvider
import com.kdeloach.homelibrary.ui.LocalTableColumns
import com.kdeloach.homelibrary.ui.TableColumns
import com.kdeloach.homelibrary.ui.BIN_COLUMNS
import com.kdeloach.homelibrary.bins.printBinLabels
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
import com.kdeloach.homelibrary.ui.BinPickerSheet
import com.kdeloach.homelibrary.ui.BinDetailContent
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
private const val UNBINNED = "unbinned"
private const val SCAN = "scan"
private const val ITEM = "item:"
private const val TAG = "tag:"
private const val EDIT = "edit:"
private const val SUBTAGS = "subtags:"

@OptIn(ExperimentalSharedTransitionApi::class)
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
    val bins by viewModel.bins.collectAsStateWithLifecycle()
    // Scans a bin's code (adding the bin if it's new) and passes its id on; an item's barcode is refused.
    fun scanBin(onBin: (Long) -> Unit) {
        startBarcodeScan(context) { result ->
            viewModel.addBin(result) { binId, problem ->
                problem?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                binId?.let(onBin)
            }
        }
    }
    val bulkActions = BulkActions(
        tags = tags,
        bins = bins,
        moveToBin = viewModel::moveItemsToBin,
        scanBin = ::scanBin,
        setTag = viewModel::setTagOnItems,
        createTag = { name, parentId, onReady -> viewModel.createTag(name, parentId, onReady) },
        delete = viewModel::deleteItems,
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
    val closeDrawer: () -> Unit = { drawerScope.launch { drawerState.close() } }
    // A tab (bottom bar or sidebar) starts its own back stack; an unsaved scan is dropped.
    fun toTab(route: String) {
        if (SCAN in stack) viewModel.endScanSession()
        stackText = route
    }
    fun fromDrawer(route: String) {
        closeDrawer()
        if (route == SETTINGS) stackText = "$stackText|$SETTINGS" else toTab(route)
    }
    val allItems by viewModel.items.collectAsStateWithLifecycle()
    // Undo for the last delete, move or untag: a snackbar until it times out or Undo is pressed.
    val snackbars = remember { SnackbarHostState() }
    val undoOffer by viewModel.undo.collectAsStateWithLifecycle()
    LaunchedEffect(undoOffer?.id) {
        val offer = undoOffer ?: return@LaunchedEffect
        val result = snackbars.showSnackbar(offer.message, actionLabel = "Undo", duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) viewModel.undo(offer.id) else viewModel.keepChange(offer.id)
    }
    val tableColumns = TableColumns(settings.tableColumns, viewModel::setTableColumns)
    CompositionLocalProvider(LocalTableColumns provides tableColumns) {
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
                            selected = stack.size == 1 && top == kind.key,
                            onClick = { fromDrawer(kind.key) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
                    NavigationDrawerItem(
                        label = { Text("Bins") },
                        icon = { Icon(AppIcons.Bin, contentDescription = null) },
                        selected = stack.size == 1 && top == BINS,
                        onClick = { fromDrawer(BINS) },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
                    NavigationDrawerItem(
                        label = { Text("Tags") },
                        icon = { Icon(AppIcons.Tag, contentDescription = null) },
                        selected = stack.size == 1 && top == TAGS,
                        onClick = { fromDrawer(TAGS) },
                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                    )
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
                snackbarHost = { SnackbarHost(snackbars) },
                bottomBar = {
                    // On every screen, except while the camera or a full-screen picker is open.
                    if (cameraMode == null && picker == null && artPicker == null && photoAdd == null) {
                        val root = stack.first()
                        NavigationBar {
                            NavigationBarItem(
                                selected = root != TAGS && root != BINS && root != SETTINGS,
                                onClick = { toTab(libraryCategory) },
                                icon = { Icon(AppIcons.Library, contentDescription = null) },
                                label = { Text("Library") },
                            )
                            NavigationBarItem(
                                selected = root == BINS,
                                onClick = { toTab(BINS) },
                                icon = { Icon(AppIcons.Bin, contentDescription = null) },
                                label = { Text("Bins") },
                            )
                            NavigationBarItem(
                                selected = root == TAGS,
                                onClick = { toTab(TAGS) },
                                icon = { Icon(AppIcons.Tag, contentDescription = null) },
                                label = { Text("Tags") },
                            )
                        }
                    }
                },
            ) { innerPadding ->
                val modifier = Modifier.padding(innerPadding)
                // How far a predictive back swipe has gone (0 to 1), and from which edge (1 left, -1 right).
                var backProgress by remember { mutableFloatStateOf(0f) }
                var backEdge by remember { mutableFloatStateOf(1f) }
                val screenStates = rememberSaveableStateHolder()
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
                    stack.size > 1 -> PredictiveBackHandler { progress ->
                        try {
                            progress.collect { event ->
                                backProgress = event.progress
                                backEdge = if (event.swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                            }
                            pop()
                        } finally {
                            backProgress = 0f
                        }
                    }
                }
                // Screens fade through; an item's cover grows into its page (`sharedCover`). A predictive
                // back gesture shrinks the screen with the swipe (`backProgress`).
                SharedTransitionLayout {
                    AnimatedContent(
                        targetState = top,
                        contentKey = { route -> if (Category.entries.any { it.key == route }) "library" else route },
                        transitionSpec = {
                            (fadeIn(tween(220, delayMillis = 90)) + scaleIn(tween(220, delayMillis = 90), initialScale = 0.96f))
                                .togetherWith(fadeOut(tween(90)))
                        },
                        modifier = Modifier.graphicsLayer {
                            val p = backProgress
                            scaleX = 1f - 0.1f * p
                            scaleY = 1f - 0.1f * p
                            translationX = backEdge * p * 24.dp.toPx()
                            shape = RoundedCornerShape((28 * p).dp)
                            clip = p > 0f
                        },
                        label = "screens",
                    ) { route ->
                        // Each screen keeps its saved state (scroll position, search text) while it's
                        // under another, so Back returns to the same spot and the cover lands in place.
                        screenStates.SaveableStateProvider(route) {
                        CompositionLocalProvider(
                            LocalSharedTransitionScope provides this@SharedTransitionLayout,
                            LocalNavAnimatedScope provides this@AnimatedContent,
                        ) screen@{
                        when {
                            route == SETTINGS -> SettingsRoute(viewModel, onBack = ::pop, modifier = modifier)
                            route == SCAN -> {
                                val scanStatus = status
                                if (scanStatus == null) {
                                    // Only the showing screen leaves (not one animating out).
                                    LaunchedEffect(Unit) { if (route == top) pop() }
                                    return@screen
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
                            route.startsWith(ITEM) -> {
                                val id = route.removePrefix(ITEM).toLong()
                                val item by remember(id) { viewModel.item(id) }.collectAsStateWithLifecycle(initialValue = null)
                                val itemTags by remember(id) { viewModel.tagsForItem(id) }.collectAsStateWithLifecycle(initialValue = emptyList())
                                var picking by rememberSaveable { mutableStateOf(false) }
                                var pickingBin by rememberSaveable { mutableStateOf(false) }
                                val shown = item ?: return@screen
                                val itemBin = shown.binId?.let { binId -> bins.firstOrNull { it.bin.id == binId }?.bin }
                                if (pickingBin) {
                                    BinPickerSheet(
                                        bins = bins,
                                        current = shown.binId,
                                        onPick = { binId ->
                                            pickingBin = false
                                            viewModel.moveItemsToBin(setOf(id), binId)
                                        },
                                        onScanNew = {
                                            pickingBin = false
                                            scanBin { viewModel.moveItemsToBin(setOf(id), it) }
                                        },
                                        onDismiss = { pickingBin = false },
                                    )
                                }
                                key(id) {
                                    ItemContent(
                                        bin = itemBin,
                                        onOpenBin = { itemBin?.let { push("$BIN${it.id}") } },
                                        onChooseBin = { pickingBin = true },
                                        onTakeOutOfBin = { viewModel.moveItemsToBin(setOf(id), null) },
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
                            route.startsWith(EDIT) -> {
                                val id = route.removePrefix(EDIT).toLong()
                                val item by remember(id) { viewModel.item(id) }.collectAsStateWithLifecycle(initialValue = null)
                                // Wait for the item's tags so the editor starts from them.
                                val itemTags by remember(id) { viewModel.tagsForItem(id) }.collectAsStateWithLifecycle(initialValue = null)
                                val shown = item ?: return@screen
                                val startTags = itemTags ?: return@screen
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
                            route.startsWith(TAG) -> {
                                val id = route.removePrefix(TAG).toLong()
                                TagRoute(
                                    viewModel, id, tags, bulkActions,
                                    onBack = { tagUp(id) },
                                    onItemClick = { push("$ITEM${it.id}") },
                                    onOpenTag = { push("$TAG${it.id}") },
                                    onShowAllSubTags = { push("$SUBTAGS$id") },
                                    modifier = modifier,
                                )
                            }
                            route == TAGS || route.startsWith(SUBTAGS) -> {
                                // The Tags tab, or (subtags:ID) the same list for one tag's sub-tags.
                                val parent = if (route == TAGS) {
                                    null
                                } else {
                                    tags.firstOrNull { it.tag.id == route.removePrefix(SUBTAGS).toLong() }?.tag ?: return@screen
                                }
                                var namingTag by rememberSaveable(route) { mutableStateOf(false) }
                                key(route) {
                                    TagsListContent(
                                        tags = tags,
                                        onOpen = { push("$TAG${it.id}") },
                                        onAdd = { namingTag = true },
                                        naming = namingTag,
                                        onCreate = { name ->
                                            namingTag = false
                                            viewModel.createTag(name, parent?.id) { push("$TAG$it") }
                                        },
                                        onCancelCreate = { namingTag = false },
                                        onOpenMenu = openDrawer,
                                        modifier = modifier,
                                        expanded = expandedTags.toSet(),
                                        onToggleExpanded = { tagId ->
                                            expandedTags = if (tagId in expandedTags) expandedTags.filter { it != tagId }.toLongArray() else expandedTags + tagId
                                        },
                                        parent = parent,
                                        onBack = ::pop,
                                    )
                                }
                            }
                            route == BINS -> {
                                BinsListContent(
                                    bins = bins,
                                    onOpen = { push("$BIN${it.id}") },
                                    onScanBin = { scanBin { push("$BIN$it") } },
                                    onOpenMenu = openDrawer,
                                    onCreateBin = { name ->
                                        viewModel.createBin(name) { push("$BIN$it") }
                                    },
                                    onRenameBins = viewModel::renameBins,
                                    onOpenUnbinned = { push(UNBINNED) },
                                    lastBinNumber = settings.lastBinNumber,
                                    columns = BIN_COLUMNS.filter { it.key in settings.binColumns }.toSet(),
                                    onColumnsChange = { picked -> viewModel.setBinColumns(picked.map { it.key }.toSet()) },
                                    onPrint = { picked -> printBinLabels(context, picked) },
                                    modifier = modifier,
                                )
                            }
                            route == UNBINNED -> {
                                val unbinned = remember(allItems) { allItems.filter { it.binId == null } }
                                BinDetailContent(
                                    bin = null,
                                    items = unbinned,
                                    onBack = ::pop,
                                    onRename = {},
                                    onDelete = {},
                                    onItemClick = { push("$ITEM${it.id}") },
                                    modifier = modifier,
                                    onItemShown = viewModel::ensureArtwork,
                                    bulk = bulkActions,
                                    listView = settings.tagListView,
                                    onListViewChange = viewModel::setTagListView,
                                )
                            }
                            route.startsWith(BIN) -> BinRoute(
                                viewModel = viewModel,
                                id = route.removePrefix(BIN).toLong(),
                                bulk = bulkActions,
                                onBack = ::pop,
                                onItemClick = { push("$ITEM${it.id}") },
                                modifier = modifier,
                            )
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
    onBack: () -> Unit,
    onItemClick: (Item) -> Unit,
    onOpenTag: (Tag) -> Unit,
    onShowAllSubTags: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Opening a tag moves it to the front of its parent's sub-tags.
    LaunchedEffect(id) { viewModel.markTagViewed(id) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val tag by remember(id) { viewModel.tag(id) }.collectAsStateWithLifecycle(initialValue = null)
    val items by remember(id) { viewModel.itemsForTag(id) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val taggedAt by remember(id) { viewModel.taggedAt(id) }.collectAsStateWithLifecycle(initialValue = emptyMap())
    val shown = tag ?: return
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
            onOpenTag = onOpenTag,
            onAddSubTag = { name -> viewModel.createTag(name, parentId = shown.id) },
            onBack = onBack,
            onRename = { name, onResult -> viewModel.renameTag(id, name, onResult) },
            onDelete = {
                onBack()
                viewModel.deleteTag(id)
            },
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
private fun BinRoute(
    viewModel: LibraryViewModel,
    id: Long,
    bulk: BulkActions,
    onBack: () -> Unit,
    onItemClick: (Item) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bin by remember(id) { viewModel.observeBin(id) }.collectAsStateWithLifecycle(initialValue = null)
    val binItems by remember(id) { viewModel.itemsInBin(id) }.collectAsStateWithLifecycle(initialValue = emptyList())
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = cameraUri
        cameraUri = null
        if (saved && uri != null) viewModel.setBinPhoto(id, Uri.parse(uri))
    }
    val choosePhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setBinPhoto(id, uri)
    }
    val shown = bin ?: return
    val toast: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    key(id) {
        BinDetailContent(
            bin = shown,
            items = binItems,
            onBack = onBack,
            onRename = { viewModel.renameBin(id, it) },
            onDelete = {
                onBack()
                viewModel.deleteBin(id)
            },
            onItemClick = onItemClick,
            modifier = modifier,
            onItemShown = viewModel::ensureArtwork,
            bulk = bulk,
            listView = settings.tagListView,
            onListViewChange = viewModel::setTagListView,
            onLinkCode = {
                startBarcodeScan(context) { result -> viewModel.setBinCode(id, result, toast) }
            },
            onRemoveCode = { viewModel.setBinCode(id, null) {} },
            onTakePhoto = {
                val uri = viewModel.newCameraUri()
                cameraUri = uri.toString()
                takePicture.launch(uri)
            },
            onChoosePhoto = {
                choosePhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onRemovePhoto = { viewModel.removeBinPhoto(id) },
            onNotesChange = { viewModel.setBinNotes(id, it) },
            onPrint = { printBinLabels(context, listOf(shown)) },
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
