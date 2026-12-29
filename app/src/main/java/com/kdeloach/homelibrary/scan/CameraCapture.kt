package com.kdeloach.homelibrary.scan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.provider.Settings
import android.view.OrientationEventListener
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview as ComposePreview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.kdeloach.homelibrary.debug.DebugLog
import com.kdeloach.homelibrary.ui.AppIcons
import com.kdeloach.homelibrary.ui.theme.HomeLibraryTheme
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberCoroutineScope
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** What the in-app camera does: read a barcode/QR code on its own, or take a photo with the shutter. */
enum class CameraMode { Barcode, Photo }

/**
 * The in-app camera for adding items: a Barcode/Photo toggle over the viewfinder,
 * a gallery button and, in Photo mode, a shutter. Reports the first code read
 * ([onBarcode]) or the photo taken ([onPhoto], a file in the app's cache).
 */
@Composable
fun CameraCapture(
    mode: CameraMode,
    onModeChange: (CameraMode) -> Unit,
    onBarcode: (ScanResult) -> Unit,
    onPhoto: (Uri) -> Unit,
    onGallery: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasCameraPermission(context)) }
    var asked by remember { mutableStateOf(false) }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        asked = true
    }
    LaunchedEffect(Unit) { if (!granted) requestPermission.launch(Manifest.permission.CAMERA) }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            CameraViewfinder(mode, onBarcode, onPhoto, onGallery, onModeChange, onClose)
        } else {
            CameraControls(
                mode = mode,
                onModeChange = onModeChange,
                onGallery = onGallery,
                onClose = onClose,
                torchOn = null,
                onTorch = {},
                busy = false,
                onShutter = null,
                message = null,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(32.dp),
                ) {
                    Text(
                        "Home Library needs the camera to scan barcodes and take photos. " +
                            "You can still choose a photo from the gallery.",
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Button(onClick = {
                        if (asked) openAppSettings(context) else requestPermission.launch(Manifest.permission.CAMERA)
                    }) { Text(if (asked) "Open settings" else "Allow camera") }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraViewfinder(
    mode: CameraMode,
    onBarcode: (ScanResult) -> Unit,
    onPhoto: (Uri) -> Unit,
    onGallery: () -> Unit,
    onModeChange: (CameraMode) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }
    val analysis = remember {
        ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
    }
    val analyzerThread = remember { Executors.newSingleThreadExecutor() }
    val captureThread = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember { BarcodeScanning.getClient() }
    // Read on the analyzer thread: only look for codes in Barcode mode, and report one code only.
    val scanning = remember { AtomicBoolean(mode == CameraMode.Barcode) }
    val delivered = remember { AtomicBoolean(false) }
    SideEffect { scanning.set(mode == CameraMode.Barcode) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                provider.unbindAll()
                camera = provider.bindToLifecycle(
                    lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis, imageCapture,
                )
            } catch (e: Exception) {
                DebugLog.e("Couldn't start the camera", e)
                message = "Couldn't start the camera."
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            if (future.isDone) {
                try {
                    future.get().unbindAll()
                } catch (e: Exception) {
                    DebugLog.e("Couldn't release the camera", e)
                }
            }
        }
    }
    // Follow how the phone is held (accelerometer), not the screen, so photos come out the right
    // way up even with auto-rotate off. The camera then reports how far to turn each picture.
    DisposableEffect(Unit) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation != ORIENTATION_UNKNOWN) imageCapture.targetRotation = surfaceRotation(orientation)
            }
        }
        if (listener.canDetectOrientation()) listener.enable()
        onDispose { listener.disable() }
    }
    DisposableEffect(Unit) {
        val main = ContextCompat.getMainExecutor(context)
        analysis.setAnalyzer(analyzerThread) { proxy: ImageProxy ->
            val image = proxy.image
            if (!scanning.get() || delivered.get() || image == null) {
                proxy.close()
                return@setAnalyzer
            }
            scanner.process(InputImage.fromMediaImage(image, proxy.imageInfo.rotationDegrees))
                .addOnSuccessListener { codes ->
                    val code = codes.firstOrNull { it.rawValue != null } ?: return@addOnSuccessListener
                    if (scanning.get() && delivered.compareAndSet(false, true)) {
                        main.execute { currentOnBarcode(code.toScanResult()) }
                    }
                }
                .addOnFailureListener { e ->
                    if (e is MlKitException && e.errorCode == MlKitException.UNAVAILABLE) {
                        main.execute { message = "The barcode reader is still downloading. Try again in a moment." }
                    }
                }
                .addOnCompleteListener { proxy.close() }
        }
        onDispose {
            analysis.clearAnalyzer()
            scanner.close()
            analyzerThread.shutdown()
            captureThread.shutdown()
        }
    }

    val takePhoto = {
        capturing = true
        val main = ContextCompat.getMainExecutor(context)
        imageCapture.takePicture(
            captureThread,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    // Turn the pixels upright before saving: an EXIF orientation note alone
                    // left photos sideways.
                    val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "capture.jpg")
                    val saved = try {
                        saveUpright(image, file)
                        true
                    } catch (e: Exception) {
                        DebugLog.e("Couldn't save the photo", e)
                        false
                    } finally {
                        image.close()
                    }
                    main.execute {
                        capturing = false
                        if (saved) onPhoto(Uri.fromFile(file)) else message = "Couldn't take the photo. Try again."
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    DebugLog.e("Couldn't take a photo", exception)
                    main.execute {
                        capturing = false
                        message = "Couldn't take the photo. Try again."
                    }
                }
            },
        )
    }

    CameraControls(
        mode = mode,
        onModeChange = onModeChange,
        onGallery = onGallery,
        onClose = onClose,
        torchOn = torchOn.takeIf { camera?.cameraInfo?.hasFlashUnit() == true },
        onTorch = {
            torchOn = !torchOn
            camera?.cameraControl?.enableTorch(torchOn)
        },
        busy = capturing,
        onShutter = takePhoto,
        message = message,
    ) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
    }
}

/**
 * The camera's chrome around [viewfinder]: close and torch on top, the Barcode/Photo
 * toggle under them, a scan frame in Barcode mode, and gallery + shutter at the bottom.
 */
@Composable
private fun CameraControls(
    mode: CameraMode,
    onModeChange: (CameraMode) -> Unit,
    onGallery: () -> Unit,
    onClose: () -> Unit,
    /** Null hides the torch button (no flash, or no camera yet). */
    torchOn: Boolean?,
    onTorch: () -> Unit,
    busy: Boolean,
    /** Null hides the shutter. */
    onShutter: (() -> Unit)?,
    message: String?,
    viewfinder: @Composable () -> Unit,
) {
    val currentMode by rememberUpdatedState(mode)
    val currentOnModeChange by rememberUpdatedState(onModeChange)
    val swipeDistance = with(LocalDensity.current) { SWIPE_DISTANCE.toPx() }
    // How far the mode's overlays (scan frame, hint, shutter) follow the finger; the camera image stays put.
    val dragOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // Swipe anywhere: left for Photo, right for Barcode (the toggle's order).
    val swipeModes = Modifier.pointerInput(Unit) {
        var dragged = 0f
        val settle: () -> Unit = {
            val target = when {
                dragged <= -swipeDistance -> CameraMode.Photo
                dragged >= swipeDistance -> CameraMode.Barcode
                else -> null
            }
            if (target != null && target != currentMode) {
                // The new mode's overlays slide in (AnimatedContent) from where the old ones were.
                scope.launch { dragOffset.snapTo(0f) }
                currentOnModeChange(target)
            } else {
                scope.launch { dragOffset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
            }
        }
        detectHorizontalDragGestures(
            onDragStart = { dragged = 0f },
            onHorizontalDrag = { _, amount ->
                dragged += amount
                // Follows freely toward the other mode, and only a little the wrong way.
                val towardOther = (currentMode == CameraMode.Barcode && dragged < 0) ||
                    (currentMode == CameraMode.Photo && dragged > 0)
                scope.launch { dragOffset.snapTo(if (towardOther) dragged else dragged * 0.2f) }
            },
            onDragEnd = { settle() },
            onDragCancel = { settle() },
        )
    }
    // The overlays fade as they're dragged away.
    val followFinger = Modifier.graphicsLayer {
        translationX = dragOffset.value
        alpha = (1f - abs(dragOffset.value) / (size.width.coerceAtLeast(1f))).coerceIn(0.3f, 1f)
    }
    // Barcode → Photo slides left (Photo comes in from the right); back the other way.
    val modeTransition: AnimatedContentTransitionScope<CameraMode>.() -> ContentTransform = {
        val forward = targetState == CameraMode.Photo
        (slideInHorizontally { if (forward) it else -it } + fadeIn()) togetherWith
            (slideOutHorizontally { if (forward) -it else it } + fadeOut())
    }
    Column(Modifier.fillMaxSize().then(swipeModes)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            viewfinder()
            AnimatedContent(
                targetState = mode,
                transitionSpec = modeTransition,
                contentAlignment = Alignment.Center,
                label = "scan frame",
                modifier = Modifier.fillMaxSize().then(followFinger),
            ) { shown ->
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    if (shown == CameraMode.Barcode && onShutter != null) {
                        Box(
                            Modifier
                                .fillMaxWidth(0.72f)
                                .height(150.dp)
                                .border(3.dp, Color.White, RoundedCornerShape(16.dp)),
                        )
                    }
                    val hint = message ?: if (shown == CameraMode.Barcode) "Point at a barcode or QR code" else null
                    if (hint != null) {
                        Text(
                            hint,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(24.dp)
                                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
            ) {
                RoundIcon(AppIcons.Close, "Close", onClose)
                Spacer(Modifier.weight(1f))
                if (torchOn != null) RoundIcon(AppIcons.Flash, if (torchOn) "Turn off light" else "Turn on light", onTorch, active = torchOn)
            }
            ModeToggle(mode, onModeChange, Modifier.align(Alignment.TopCenter).padding(top = 72.dp))
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
        ) {
            IconButton(
                onClick = onGallery,
                colors = IconButtonDefaults.iconButtonColors(containerColor = Color(0xFF333333), contentColor = Color.White),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 40.dp)
                    .size(52.dp),
            ) { Icon(AppIcons.Image, contentDescription = "Choose from gallery") }
            AnimatedContent(
                targetState = mode,
                transitionSpec = modeTransition,
                contentAlignment = Alignment.Center,
                label = "shutter",
                modifier = followFinger,
            ) { shown ->
                when {
                    onShutter == null -> Box(Modifier.size(76.dp))
                    shown == CameraMode.Barcode -> Text("Scanning…", color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodyMedium)
                    busy -> CircularProgressIndicator(color = Color.White, modifier = Modifier.size(56.dp))
                    else -> Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(76.dp)
                            .border(4.dp, Color.White, CircleShape)
                            .clip(CircleShape)
                            .clickable(onClickLabel = "Take photo", onClick = onShutter),
                    ) {
                        Box(Modifier.size(60.dp).background(Color.White, CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeToggle(mode: CameraMode, onModeChange: (CameraMode) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            .padding(4.dp),
    ) {
        for (option in CameraMode.entries) {
            val on = option == mode
            // The highlight fades across to the new mode.
            val container by animateColorAsState(
                if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                label = "mode background",
            )
            val color by animateColorAsState(
                if (on) MaterialTheme.colorScheme.onPrimaryContainer else Color(0xFFDDDDDD),
                label = "mode content",
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(container)
                    .clickable { onModeChange(option) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Icon(
                    if (option == CameraMode.Barcode) AppIcons.Barcode else AppIcons.Camera,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(option.name, color = color, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, onClick: () -> Unit, active: Boolean = false) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = if (active) Color.White else Color.Black.copy(alpha = 0.4f),
            contentColor = if (active) Color.Black else Color.White,
        ),
    ) { Icon(icon, contentDescription = label) }
}

/** Writes [image] to [file] as a JPEG turned upright (by its rotation) and at most [MAX_PHOTO_SIZE] px. */
private fun saveUpright(image: ImageProxy, file: File) {
    val full = image.toBitmap()
    val longest = maxOf(full.width, full.height)
    val scale = if (longest > MAX_PHOTO_SIZE) MAX_PHOTO_SIZE.toFloat() / longest else 1f
    val matrix = Matrix().apply {
        postScale(scale, scale)
        postRotate(image.imageInfo.rotationDegrees.toFloat())
    }
    val upright = Bitmap.createBitmap(full, 0, 0, full.width, full.height, matrix, true)
    file.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    if (upright !== full) upright.recycle()
    full.recycle()
}

private const val MAX_PHOTO_SIZE = 2400

/** How far a horizontal swipe must go to switch modes. */
private val SWIPE_DISTANCE = 48.dp

/** Maps the phone's tilt (degrees clockwise from upright, as `OrientationEventListener` gives it) to a `Surface` rotation. */
internal fun surfaceRotation(orientation: Int): Int = when (orientation) {
    in 45 until 135 -> Surface.ROTATION_270
    in 135 until 225 -> Surface.ROTATION_180
    in 225 until 315 -> Surface.ROTATION_90
    else -> Surface.ROTATION_0
}

private fun hasCameraPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

@ComposePreview(showBackground = true, widthDp = 412, heightDp = 860)
@Composable
private fun CameraControlsPreview() {
    HomeLibraryTheme {
        Box(Modifier.background(Color.Black)) {
            CameraControls(
                mode = CameraMode.Barcode, onModeChange = {}, onGallery = {}, onClose = {},
                torchOn = false, onTorch = {}, busy = false, onShutter = {}, message = null,
            ) { Box(Modifier.fillMaxSize().background(Color(0xFF3A3834))) }
        }
    }
}
