package com.cameracopilot.app

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.OrientationEventListener
import android.view.Surface as AndroidSurface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

private const val PREVIEW_AUTO_WIPE_MS = 90_000L

private enum class PinDialogMode { NONE, SET_PIN, UNPIN }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B1120)) {
                    CameraCoPilotRoot()
                }
            }
        }
    }
}

@Composable
private fun CameraCoPilotRoot() {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Camera CoPilot AR Outliner", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Grant camera access to project live hairline, beard, and brow symmetry guides.",
                color = Color(0xFF94A3B8),
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
            ) {
                Text("Enable Camera", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }

    ArCameraStudio()
}

@Composable
private fun ArCameraStudio() {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var useFrontCamera by remember { mutableStateOf(true) }
    var guideMode by remember { mutableStateOf(GuideMode.SYMMETRICAL_HAIRLINE) }
    var hairlineOffset by remember { mutableFloatStateOf(-0.02f) }
    var showHeightSlider by remember { mutableStateOf(false) }
    var asymFlipRight by remember { mutableStateOf(true) }
    var burnGuidesOnCapture by remember { mutableStateOf(true) }
    var screenPinned by remember { mutableStateOf(KioskPrefs.isPinned(context)) }

    var pinDialogMode by remember { mutableStateOf(PinDialogMode.NONE) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    var statusBanner by remember { mutableStateOf<String?>(null) }
    var overlayFrame by remember { mutableStateOf(FaceOverlayFrame()) }
    var standRollDegrees by remember { mutableFloatStateOf(0f) }

    val initialRotation = remember(activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity?.display?.rotation ?: AndroidSurface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            activity?.windowManager?.defaultDisplay?.rotation ?: AndroidSurface.ROTATION_0
        }
    }
    var displayRotation by remember { mutableIntStateOf(initialRotation) }
    val bindGeneration = remember { AtomicInteger(0) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var capturedPreview by remember { mutableStateOf<Bitmap?>(null) }

    val trueHeadRollDegrees = overlayFrame.headScreenRollDegrees + standRollDegrees

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val previewRef = remember { mutableStateOf<Preview?>(null) }
    val imageAnalysisRef = remember { mutableStateOf<ImageAnalysis?>(null) }

    var pendingSaveAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) pendingSaveAction?.invoke()
        else statusBanner = "Storage permission required to save on Android 8-9"
        pendingSaveAction = null
    }

    fun touchSession() {
        lastInteractionMs = System.currentTimeMillis()
    }

    fun resetClientSession(message: String = "Ready for new client") {
        capturedPreview = null
        hairlineOffset = -0.02f
        guideMode = GuideMode.SYMMETRICAL_HAIRLINE
        asymFlipRight = true
        showHeightSlider = false
        statusBanner = message
        touchSession()
    }

    fun applyScreenPinning(enable: Boolean) {
        activity?.let { act ->
            val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
            if (enable) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                try {
                    act.startLockTask()
                    val dpm = act.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                    val am = act.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                    val isDeviceOwner = dpm.isDeviceOwnerApp(act.packageName)
                    val isLocked = am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
                    statusBanner = when {
                        isDeviceOwner && isLocked -> "Dedicated Kiosk Lock active"
                        isLocked -> "Screen pinned (user-exitable on unmanaged device)"
                        else -> "Controls PIN-locked (confirm Android screen pin if prompted)"
                    }
                } catch (t: Throwable) {
                    statusBanner = "Controls PIN-locked (system pin unavailable: ${t.message})"
                }
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
                try {
                    act.stopLockTask()
                } catch (t: Throwable) {
                    statusBanner = "Controls unpinned (stopLockTask: ${t.message})"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (screenPinned) applyScreenPinning(true)
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(3500)
            statusBanner = null
        }
    }

    LaunchedEffect(screenPinned, lastInteractionMs, capturedPreview) {
        if (screenPinned && capturedPreview != null) {
            delay(PREVIEW_AUTO_WIPE_MS)
            capturedPreview = null
            statusBanner = "Preview auto-cleared for next client"
        }
    }

    DisposableEffect(context) {
        val levelSensor = StandLevelSensor(
            context = context,
            displayRotationProvider = { previewView.display?.rotation ?: displayRotation },
            onStandRollChanged = { roll -> standRollDegrees = roll }
        )
        levelSensor.start()
        onDispose { levelSensor.stop() }
    }

    DisposableEffect(context) {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val syncRotation = {
            val rot = previewView.display?.rotation ?: AndroidSurface.ROTATION_0
            if (rot != displayRotation) {
                displayRotation = rot
                previewRef.value?.targetRotation = rot
                imageAnalysisRef.value?.targetRotation = rot
            }
        }

        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) = syncRotation()
        }
        displayManager.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))

        val orientationListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation != ORIENTATION_UNKNOWN) syncRotation()
            }
        }
        if (orientationListener.canDetectOrientation()) orientationListener.enable()

        onDispose {
            displayManager.unregisterDisplayListener(displayListener)
            orientationListener.disable()
        }
    }

    val faceTracker = remember {
        FaceTracker(
            context = context,
            onResult = { frame -> overlayFrame = frame },
            onError = { msg -> statusBanner = msg }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            faceTracker.close()
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(useFrontCamera, displayRotation) {
        val gen = bindGeneration.incrementAndGet()
        previewView.post {
            if (bindGeneration.get() != gen) return@post
            val providerFuture = ProcessCameraProvider.getInstance(context)
            providerFuture.addListener({
                if (bindGeneration.get() != gen) return@addListener
                try {
                    val cameraProvider = providerFuture.get()
                    val rot = previewView.display?.rotation ?: displayRotation

                    val preview = Preview.Builder()
                        .setTargetRotation(rot)
                        .build()
                        .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    previewRef.value = preview

                    val analysis = ImageAnalysis.Builder()
                        .setTargetRotation(rot)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                        .also { analyzer ->
                            analyzer.setAnalyzer(analysisExecutor) { proxy ->
                                faceTracker.analyzeFrame(proxy, mirrorHorizontally = useFrontCamera)
                            }
                        }
                    imageAnalysisRef.value = analysis

                    val selector = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }

                    cameraProvider.unbindAll()
                    val vp = previewView.viewPort
                    if (vp != null) {
                        val group = UseCaseGroup.Builder()
                            .setViewPort(vp)
                            .addUseCase(preview)
                            .addUseCase(analysis)
                            .build()
                        cameraProvider.bindToLifecycle(lifecycleOwner, selector, group)
                    } else {
                        cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                    }
                } catch (t: Throwable) {
                    statusBanner = "Camera error: ${t.message}"
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    fun executeCapture() {
        touchSession()
        val rawSnapshot = previewView.bitmap
        if (rawSnapshot == null) {
            statusBanner = "Camera not ready yet"
            return
        }
        val frameSnapshot = overlayFrame
        val modeSnapshot = guideMode
        val offsetSnapshot = hairlineOffset
        val flipSnapshot = asymFlipRight
        val rollSnapshot = trueHeadRollDegrees
        val withGuides = burnGuidesOnCapture
        val isPinned = screenPinned

        scope.launch {
            var composed: Bitmap? = null
            var handedToPreview = false
            try {
                val resultBitmap = withContext(Dispatchers.IO) {
                    val mutable = rawSnapshot.copy(Bitmap.Config.ARGB_8888, true)
                    if (withGuides) {
                        ArGuideRenderer.drawGuides(
                            canvas = Canvas(mutable),
                            width = mutable.width.toFloat(),
                            height = mutable.height.toFloat(),
                            frame = frameSnapshot,
                            mode = modeSnapshot,
                            hairlineOffset = offsetSnapshot,
                            asymFlipRight = flipSnapshot,
                            trueHeadRollDegrees = rollSnapshot,
                            drawCaptureStamp = true
                        )
                    }
                    mutable
                }
                composed = resultBitmap
                if (isPinned) {
                    capturedPreview = resultBitmap
                    handedToPreview = true
                    statusBanner = "Private preview ready (memory-only)"
                } else {
                    statusBanner = withContext(Dispatchers.IO) {
                        CaptureUtils.saveBitmapToPublicGallery(context, resultBitmap)
                    }
                }
            } catch (t: Throwable) {
                statusBanner = "Capture failed: ${t.message ?: "unknown error"}"
            } finally {
                if (!rawSnapshot.isRecycled) rawSnapshot.recycle()
                if (!handedToPreview && composed != null && !composed.isRecycled) {
                    composed.recycle()
                }
            }
        }
    }

    fun handleCaptureButton() {
        if (!screenPinned && Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingSaveAction = { executeCapture() }
                legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                return
            }
        }
        executeCapture()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        ArOutlinerOverlay(
            frame = overlayFrame,
            mode = guideMode,
            hairlineOffset = hairlineOffset,
            asymFlipRight = asymFlipRight,
            trueHeadRollDegrees = trueHeadRollDegrees,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LevelBadge(hasFace = overlayFrame.hasFace, trueHeadRoll = trueHeadRollDegrees)

                HudPill(
                    text = "New Client",
                    selected = false,
                    onClick = { resetClientSession() }
                )

                if (!screenPinned) {
                    HudPill(
                        text = if (useFrontCamera) "Front" else "Rear",
                        selected = false,
                        onClick = {
                            touchSession()
                            useFrontCamera = !useFrontCamera
                        }
                    )
                }

                HudPill(
                    text = if (screenPinned) "Unpin" else "Pin Screen",
                    selected = screenPinned,
                    onClick = {
                        touchSession()
                        pinInput = ""
                        pinError = null
                        pinDialogMode = if (!screenPinned) PinDialogMode.SET_PIN else PinDialogMode.UNPIN
                    }
                )
            }

            if (abs(standRollDegrees) > 3.0f) {
                Surface(color = Color(0xCCD97706), shape = RoundedCornerShape(50)) {
                    Text(
                        text = String.format(Locale.US, "STAND TILT %.1f° (Compensated)", abs(standRollDegrees)),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        statusBanner?.let { msg ->
            Surface(
                color = Color(0xDD111827),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 74.dp, start = 16.dp, end = 16.dp)
            ) {
                Text(
                    text = msg,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color(0xC20B1120))
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GuideMode.entries.forEach { m ->
                    HudPill(
                        text = m.label,
                        selected = guideMode == m,
                        onClick = {
                            touchSession()
                            guideMode = m
                        }
                    )
                }
            }

            val supportsHeight = guideMode == GuideMode.SYMMETRICAL_HAIRLINE ||
                guideMode == GuideMode.ASYMMETRICAL_CONTOUR ||
                guideMode == GuideMode.FULL_BARBER_GRID

            if (showHeightSlider && supportsHeight) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Line Height", color = Color(0xFFE2E8F0), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.width(10.dp))
                    Slider(
                        value = hairlineOffset,
                        onValueChange = {
                            touchSession()
                            hairlineOffset = it
                        },
                        valueRange = -0.15f..0.12f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF00F0FF),
                            activeTrackColor = Color(0xFF00F0FF)
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (supportsHeight) {
                        HudPill(
                            text = "Height",
                            selected = showHeightSlider,
                            onClick = {
                                touchSession()
                                showHeightSlider = !showHeightSlider
                            }
                        )
                    }
                    if (guideMode == GuideMode.ASYMMETRICAL_CONTOUR) {
                        HudPill(
                            text = if (asymFlipRight) "Part: R" else "Part: L",
                            selected = true,
                            onClick = {
                                touchSession()
                                asymFlipRight = !asymFlipRight
                            }
                        )
                    }
                    HudPill(
                        text = if (burnGuidesOnCapture) "Guides: ON" else "Guides: OFF",
                        selected = burnGuidesOnCapture,
                        onClick = {
                            touchSession()
                            burnGuidesOnCapture = !burnGuidesOnCapture
                        }
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = { handleCaptureButton() },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
                ) {
                    Text(
                        text = "Capture",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        capturedPreview?.let { bmp ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xEE0B1120))
                    .safeDrawingPadding()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Private Client Preview (Memory Only)",
                        color = Color(0xFF38BDF8),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Captured Look",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        HudPill(
                            text = "Back to Live",
                            selected = false,
                            onClick = {
                                touchSession()
                                capturedPreview = null
                            }
                        )
                        Button(
                            onClick = { resetClientSession("Preview cleared — ready for next client") },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                        ) {
                            Text("Done / New Client", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (pinDialogMode != PinDialogMode.NONE) {
            val isSetting = pinDialogMode == PinDialogMode.SET_PIN
            AlertDialog(
                onDismissRequest = { pinDialogMode = PinDialogMode.NONE },
                title = { Text(if (isSetting) "Pin Screen for Client Demo" else "Unpin Screen") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (isSetting) {
                                "Set a 4-6 digit PIN to lock controls and keep previews memory-only. Uses Android screen pinning on unmanaged devices."
                            } else {
                                "Enter your Barber PIN to unpin controls."
                            }
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                pinInput = it.filter { ch -> ch.isDigit() }.take(6)
                                pinError = null
                            },
                            label = { Text("PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                        )
                        pinError?.let { Text(text = it, color = Color(0xFFEF4444), fontSize = 12.sp) }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (isSetting) {
                            if (pinInput.length < 4) {
                                pinError = "Enter at least 4 digits"
                            } else {
                                KioskPrefs.enablePin(context, pinInput)
                                screenPinned = true
                                pinDialogMode = PinDialogMode.NONE
                                applyScreenPinning(true)
                            }
                        } else {
                            if (KioskPrefs.verifyAndDisablePin(context, pinInput)) {
                                screenPinned = false
                                pinDialogMode = PinDialogMode.NONE
                                applyScreenPinning(false)
                                statusBanner = "Screen unpinned"
                            } else {
                                pinError = "Incorrect PIN"
                            }
                        }
                    }) {
                        Text(if (isSetting) "Pin Screen" else "Unpin")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pinDialogMode = PinDialogMode.NONE }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun LevelBadge(hasFace: Boolean, trueHeadRoll: Float) {
    val (label, bgColor) = when {
        !hasFace -> "ALIGN FACE" to Color(0xCC334155)
        abs(trueHeadRoll) <= 2.0f -> "HEAD LEVEL 0°" to Color(0xCC059669)
        trueHeadRoll > 0f -> String.format(Locale.US, "HEAD R %.1f°", trueHeadRoll) to Color(0xCCD97706)
        else -> String.format(Locale.US, "HEAD L %.1f°", abs(trueHeadRoll)) to Color(0xCCD97706)
    }
    Surface(color = bgColor, shape = RoundedCornerShape(50)) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun HudPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) Color(0xFF0EA5E9) else Color(0xCC1E293B),
        border = BorderStroke(1.dp, if (selected) Color(0xFF38BDF8) else Color(0xFF475569))
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
