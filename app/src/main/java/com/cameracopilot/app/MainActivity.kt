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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.zIndex
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt

private const val PREVIEW_AUTO_WIPE_MS = 90_000L

private enum class PinDialogMode { NONE, SET_PIN, UNPIN }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0B1120)) {
                    CoPilotRootWithSuite { CameraCoPilotRoot() }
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
            Text("Camera CoPilot Studio", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Grant camera access for live grooming, makeup shading, brow, earring, and nail try-on.",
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

    var activeWorkspace by rememberSaveable { mutableStateOf(CoPilotWorkspace.HOME_HUB) }
    var hubSettings by remember { mutableStateOf(SettingsPrefs.load(context)) }
    when (activeWorkspace) {
        CoPilotWorkspace.HOME_HUB -> HomeHubScreen(
            selectedTrack = hubSettings.track,
            onTrackSelected = { t ->
                val u = hubSettings.copy(track = t, onboardingDone = true)
                hubSettings = u
                SettingsPrefs.save(context, u)
            },
            onOpenWorkspace = { activeWorkspace = it }
        )
        CoPilotWorkspace.GROOMING_HAIR -> ArCameraStudio(onBackHome = { activeWorkspace = CoPilotWorkspace.HOME_HUB })
        CoPilotWorkspace.FITNESS_BODY -> FitnessBodyScreen(
                audienceTrack = hubSettings.track,
                onBackHome = { activeWorkspace = CoPilotWorkspace.HOME_HUB }
            )
        CoPilotWorkspace.STYLING_WARDROBE -> StylingWardrobeScreen(
                audienceTrack = hubSettings.track,
                onBackHome = { activeWorkspace = CoPilotWorkspace.HOME_HUB }
            )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArCameraStudio(onBackHome: () -> Unit = {}) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var settings by remember { mutableStateOf(SettingsPrefs.load(context)) }
    var showOnboarding by remember { mutableStateOf(!settings.onboardingDone) }
    var showStyleCard by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(false) }

    val availableModes = remember(settings) { buildVisibleModes(settings) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var guideMode by remember { mutableStateOf(availableModes.first()) }
    var hairlineOffset by remember { mutableFloatStateOf(-0.02f) }
    var templeWidthScale by remember { mutableFloatStateOf(0.49f) }
    var showSliders by remember { mutableStateOf(false) }
    var asymFlipRight by remember { mutableStateOf(true) }

    var beardStyle by remember { mutableStateOf(BeardStyle.FULL_BOX) }
    var browStyle by remember { mutableStateOf(BrowStyle.SOFT_ARCH) }
    var shadingStep by remember { mutableStateOf(ShadingStep.ALL) }
    var earringStyle by remember { mutableStateOf(EarringStyle.HOOPS) }
    var nailShape by remember { mutableStateOf(NailShape.ALMOND) }
    var nailPattern by remember { mutableStateOf(NailPattern.FRENCH) }

    var burnGuidesOnCapture by remember { mutableStateOf(settings.burnGuidesDefault) }
    var screenPinned by remember { mutableStateOf(KioskPrefs.isPinned(context)) }

    var pinDialogMode by remember { mutableStateOf(PinDialogMode.NONE) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    var statusBanner by remember { mutableStateOf<String?>(null) }
    var faceFrame by remember { mutableStateOf(FaceOverlayFrame()) }
    var handFrame by remember { mutableStateOf(HandOverlayFrame()) }
    var standRollDegrees by remember { mutableFloatStateOf(0f) }

    val isNailsModeRef = remember { AtomicBoolean(false) }
    LaunchedEffect(guideMode, availableModes) {
        if (guideMode !in availableModes) {
            guideMode = availableModes.first()
        }
        isNailsModeRef.set(guideMode == GuideMode.NAILS)
    }

    val liveReport = remember(faceFrame) { FaceShapeAnalyzer.analyze(faceFrame) }
    val shapeSamples = remember { mutableListOf<FaceStructureReport>() }
    var faceReport by remember { mutableStateOf<FaceStructureReport?>(null) }
    LaunchedEffect(faceFrame) {
        val r = liveReport
        if (faceReport == null && !showOnboarding && r != null &&
            abs(r.yawRatio) < 0.08f && abs(faceFrame.headScreenRollDegrees) < 8f
        ) {
            shapeSamples.add(r)
            if (shapeSamples.size >= 30) {
                val best = shapeSamples.groupingBy { it.shape }.eachCount()
                    .maxByOrNull { it.value }?.key
                faceReport = shapeSamples.lastOrNull { it.shape == best }
            }
        }
    }
    val effectiveStandRoll = if (settings.standCompensationEnabled) standRollDegrees else 0f
    val trueHeadRollDegrees = faceFrame.headScreenRollDegrees + effectiveStandRoll

    val coachTip = remember(guideMode, faceFrame.hasFace, handFrame.hasHand, trueHeadRollDegrees, liveReport, shadingStep) {
        buildCoachTip(guideMode, faceFrame.hasFace, handFrame.hasHand, trueHeadRollDegrees, liveReport, shadingStep)
    }

    val voiceCoach = remember { VoiceCoach(context) }
    LaunchedEffect(coachTip, settings.voiceCoachEnabled, showOnboarding, showSettings, showManual, showStyleCard) {
        val overlayOpen = showOnboarding || showSettings || showManual || showStyleCard
        if (!overlayOpen) {
            voiceCoach.speakIfEnabled(settings.voiceCoachEnabled, coachTip)
        } else {
            voiceCoach.stop()
        }
    }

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
    val coPilotScope = rememberCoroutineScope()
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var aiDrawerOpen by remember { mutableStateOf(false) }
    var showStylePromptDialog by remember { mutableStateOf(false) }
    var customStylePrompt by remember { mutableStateOf("Clean mid skin fade with textured crop and sharp beard lineup") }
    var coPilotLoading by remember { mutableStateOf(false) }
    var coPilotLoadingLabel by remember { mutableStateOf("") }
    var coPilotFrame by remember { mutableStateOf<Bitmap?>(null) }
    var stylePreviewResult by remember { mutableStateOf<StylePreviewResult?>(null) }
    var barberCoachResult by remember { mutableStateOf<BarberCoachResult?>(null) }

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
        faceReport = null
        shapeSamples.clear()
        hairlineOffset = -0.02f
        templeWidthScale = 0.49f
        asymFlipRight = true
        showSliders = false
        showStyleCard = false
        if (screenPinned) {
            showOnboarding = true
        }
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
            onResult = { frame -> faceFrame = frame },
            onError = { msg -> statusBanner = msg }
        )
    }
    val handTracker = remember {
        HandTracker(
            context = context,
            onResult = { frame -> handFrame = frame },
            onError = { msg -> statusBanner = msg }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            faceTracker.close()
            handTracker.close()
            voiceCoach.shutdown()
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
                                if (isNailsModeRef.get()) {
                                    handTracker.analyzeFrame(proxy, mirrorHorizontally = useFrontCamera)
                                } else {
                                    faceTracker.analyzeFrame(proxy, mirrorHorizontally = useFrontCamera)
                                }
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
        val faceSnap = faceFrame
        val handSnap = handFrame
        val modeSnap = guideMode
        val offsetSnap = hairlineOffset
        val widthSnap = templeWidthScale
        val flipSnap = asymFlipRight
        val beardSnap = beardStyle
        val browSnap = browStyle
        val shadeSnap = shadingStep
        val earringSnap = earringStyle
        val nailShapeSnap = nailShape
        val nailPatSnap = nailPattern
        val rollSnap = trueHeadRollDegrees
        val withGuides = burnGuidesOnCapture
        val isPinned = screenPinned

        scope.launch {
            var composed: Bitmap? = null
            var handedToPreview = false
            try {
                val resultBitmap = withContext(Dispatchers.IO) {
                    val mutable = rawSnapshot.copy(Bitmap.Config.ARGB_8888, true)
                    if (withGuides) {
                        val c = Canvas(mutable)
                        if (modeSnap == GuideMode.NAILS) {
                            HandGuideRenderer.drawNails(
                                canvas = c,
                                width = mutable.width.toFloat(),
                                height = mutable.height.toFloat(),
                                frame = handSnap,
                                shape = nailShapeSnap,
                                pattern = nailPatSnap,
                                drawCaptureStamp = true
                            )
                        } else {
                            ArGuideRenderer.drawGuides(
                                canvas = c,
                                width = mutable.width.toFloat(),
                                height = mutable.height.toFloat(),
                                frame = faceSnap,
                                mode = modeSnap,
                                hairlineOffset = offsetSnap,
                                templeWidthScale = widthSnap,
                                asymFlipRight = flipSnap,
                                beardStyle = beardSnap,
                                browStyle = browSnap,
                                shadingStep = shadeSnap,
                                earringStyle = earringSnap,
                                trueHeadRollDegrees = rollSnap,
                                drawCaptureStamp = true
                            )
                        }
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
            faceFrame = faceFrame,
            handFrame = handFrame,
            mode = guideMode,
            hairlineOffset = hairlineOffset,
            templeWidthScale = templeWidthScale,
            asymFlipRight = asymFlipRight,
            beardStyle = beardStyle,
            browStyle = browStyle,
            shadingStep = shadingStep,
            earringStyle = earringStyle,
            nailShape = nailShape,
            nailPattern = nailPattern,
            trueHeadRollDegrees = trueHeadRollDegrees,
            modifier = Modifier.fillMaxSize()
        )

        GuidedTrimOverlay(
            frame = faceFrame,
            guideMode = guideMode,
            beardStyle = beardStyle,
            onBeardStyleChange = { beardStyle = it },
            modifier = Modifier.fillMaxSize()
        )


            // AI CoPilot Pop-Up / Pop-Down Tab (never blocked by bottom controls)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .zIndex(15f)
                    .padding(end = 10.dp)
            ) {
                if (!aiDrawerOpen) {
                    Surface(
                        color = Color(0xF000BFA5),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable { aiDrawerOpen = true }
                    ) {
                        Text(
                            text = "AI Studio ▲",
                            color = Color(0xFF061318),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                } else {
                    Surface(
                        color = Color(0xF0111827),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.padding(start = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "AI Studio",
                                    color = Color(0xFF00E5A0),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Surface(
                                    color = Color(0xCC334155),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable { aiDrawerOpen = false }
                                ) {
                                    Text(
                                        text = "Hide ▼",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            val rankedStyles = remember(faceReport?.shape, settings.track) {
                                StyleCatalog.rankedForFaceShape(faceReport?.shape?.toString() ?: "OVAL", settings.track)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rankedStyles.forEach { preset ->
                                    val isSelected = customStylePrompt == preset.prompt
                                    Surface(
                                        color = if (isSelected) Color(0xE600E5A0) else Color(0xCC1E293B),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.clickable { customStylePrompt = preset.prompt }
                                    ) {
                                        Text(
                                            text = preset.label,
                                            color = if (isSelected) Color(0xFF061318) else Color(0xFFE5E7EB),
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = Color(0xE600BFA5),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable {
                                        aiDrawerOpen = false
                                        showStylePromptDialog = true
                                    }
                                ) {
                                    Text(
                                        text = "Try Style",
                                        color = Color(0xFF061318),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                                Surface(
                                    color = Color(0xE67C4DFF),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable {
                                        aiDrawerOpen = false
                                        val frame = previewView.bitmap
                                        if (frame != null) {
                                            coPilotFrame = frame
                                            barberCoachResult = null
                                            stylePreviewResult = null
                                            coPilotLoading = true
                                            coPilotLoadingLabel = "Building 2x2 Top-4 Lookbook Grid..."
                                            val shapeName = faceReport?.shape?.toString() ?: "OVAL"
                                            val topFour = StyleCatalog.rankedForFaceShape(shapeName, settings.track).take(4).map { it.label }
                                            coPilotScope.launch {
                                                stylePreviewResult = GeminiCoPilotClient.generateLookbookGrid(
                                                    context,
                                                    frame,
                                                    shapeName,
                                                    topFour
                                                )
                                                coPilotLoading = false
                                            }
                                        }
                                    }
                                ) {
                                    Text(
                                        text = "4-Look Grid",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                                Surface(
                                    color = Color(0xE6FFB300),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable {
                                        aiDrawerOpen = false
                                        val frame = previewView.bitmap
                                        if (frame != null) {
                                            coPilotFrame = frame
                                            stylePreviewResult = null
                                            barberCoachResult = null
                                            coPilotLoading = true
                                            coPilotLoadingLabel = "Analyzing cut & building guard steps..."
                                            val target = customStylePrompt.ifBlank { "${guideMode.name} / ${beardStyle.name}" }
                                            coPilotScope.launch {
                                                barberCoachResult = GeminiCoPilotClient.critiqueAndCoach(context, frame, target)
                                                coPilotLoading = false
                                            }
                                        }
                                    }
                                ) {
                                    Text(
                                        text = "Critique",
                                        color = Color(0xFF141004),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                                Surface(
                                    color = Color(0xE6334155),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable {
                                        aiDrawerOpen = false
                                        showApiKeyDialog = true
                                    }
                                ) {
                                    Text(
                                        text = "AI Key",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showApiKeyDialog) {
                ApiKeyDialog(
                    initialKey = GeminiCoPilotClient.getApiKey(context),
                    onSave = {
                        GeminiCoPilotClient.saveApiKey(context, it)
                        showApiKeyDialog = false
                    },
                    onDismiss = { showApiKeyDialog = false }
                )
            }

            if (showStylePromptDialog) {
                AlertDialog(
                    onDismissRequest = { showStylePromptDialog = false },
                    title = { Text("Client Style Preview") },
                    text = {
                        OutlinedTextField(
                            value = customStylePrompt,
                            onValueChange = { customStylePrompt = it },
                            label = { Text("Hair, beard, nails, or outfit") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        Button(onClick = {
                            showStylePromptDialog = false
                            val frame = previewView.bitmap
                            if (frame != null) {
                                coPilotFrame = frame
                                barberCoachResult = null
                                stylePreviewResult = null
                                coPilotLoading = true
                                coPilotLoadingLabel = "Generating photorealistic preview..."
                                coPilotScope.launch {
                                    stylePreviewResult = GeminiCoPilotClient.generateStylePreview(
                                        context,
                                        frame,
                                        customStylePrompt
                                    )
                                    coPilotLoading = false
                                }
                            }
                        }) { Text("Generate") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showStylePromptDialog = false }) { Text("Cancel") }
                    }
                )
            }

            if (coPilotLoading || stylePreviewResult != null || barberCoachResult != null) {
                CoPilotResultOverlay(
                    isLoading = coPilotLoading,
                    loadingLabel = coPilotLoadingLabel,
                    originalBitmap = coPilotFrame,
                    previewResult = stylePreviewResult,
                    coachResult = barberCoachResult,
                    onClose = {
                        coPilotLoading = false
                        stylePreviewResult = null
                        barberCoachResult = null
                    }
                )
            }

        // Top HUD Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FlowRow(
 modifier = Modifier
                    .fillMaxWidth(),
 verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HudPill(text = "← Home", selected = false, onClick = { touchSession(); onBackHome() })

                if (guideMode == GuideMode.NAILS) {
                    Surface(
                        color = if (handFrame.hasHand) Color(0xCC059669) else Color(0xCC334155),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = if (handFrame.hasHand) "HANDS: ${handFrame.hands.size}" else "SHOW HAND",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                } else {
                    LevelBadge(hasFace = faceFrame.hasFace, trueHeadRoll = trueHeadRollDegrees)
                }

                HudPill(
                    text = "${faceReport?.shape?.label ?: "Scan"} • ${settings.hairTexture.code}",
                    selected = false,
                    onClick = {
                        touchSession()
                        showStyleCard = true
                    }
                )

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
                    text = "Settings",
                    selected = false,
                    onClick = {
                        touchSession()
                        showSettings = true
                    }
                )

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

            // Stand Tilt warning + AI Guided Mode live cue
            FlowRow(
 modifier = Modifier.fillMaxWidth(),
 verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (settings.standCompensationEnabled && abs(standRollDegrees) > 3.0f && guideMode != GuideMode.NAILS) {
                    Surface(color = Color(0xCCD97706), shape = RoundedCornerShape(50)) {
                        Text(
                            text = String.format(Locale.US, "STAND TILT %.1f°", abs(standRollDegrees)),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (settings.guidedHudEnabled) {
                    Surface(color = Color(0xCC0F172A), shape = RoundedCornerShape(50), border = BorderStroke(1.dp, Color(0xFF38BDF8))) {
                        Text(
                            text = "Live Coach: $coachTip",
                            color = Color(0xFFE0F2FE),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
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
                    .padding(top = 86.dp, start = 16.dp, end = 16.dp)
            ) {
                Text(
                    text = msg,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Bottom Controls Dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color(0xC80B1120))
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Mode selector filtered by Men/Women track & Settings toggles
            FlowRow(
 modifier = Modifier.fillMaxWidth(),
 verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableModes.forEach { m ->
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

            // Contextual sub-options row per active mode
            when (guideMode) {
                GuideMode.BEARD_JAWLINE -> {
                    FlowRow(
 modifier = Modifier.fillMaxWidth(),
 verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BeardStyle.entries.forEach { bs ->
                            HudPill(bs.label, beardStyle == bs) {
                                touchSession()
                                beardStyle = bs
                            }
                        }
                    }
                }
                GuideMode.BROW_ARCH -> {
                    FlowRow(
 modifier = Modifier.fillMaxWidth(),
 verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BrowStyle.entries.forEach { br ->
                            HudPill(br.label, browStyle == br) {
                                touchSession()
                                browStyle = br
                            }
                        }
                    }
                }
                GuideMode.MAKEUP_SHADING -> {
                    FlowRow(
 modifier = Modifier.fillMaxWidth(),
 verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShadingStep.entries.forEach { st ->
                            HudPill(st.label, shadingStep == st) {
                                touchSession()
                                shadingStep = st
                            }
                        }
                    }
                }
                GuideMode.EARRINGS -> {
                    FlowRow(
 modifier = Modifier.fillMaxWidth(),
 verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EarringStyle.entries.forEach { er ->
                            HudPill(er.label, earringStyle == er) {
                                touchSession()
                                earringStyle = er
                            }
                        }
                    }
                }
                GuideMode.NAILS -> {
                    FlowRow(
 modifier = Modifier.fillMaxWidth(),
 verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NailShape.entries.forEach { ns ->
                            HudPill(ns.label, nailShape == ns) {
                                touchSession()
                                nailShape = ns
                            }
                        }
                        NailPattern.entries.forEach { np ->
                            HudPill(np.label, nailPattern == np) {
                                touchSession()
                                nailPattern = np
                            }
                        }
                    }
                }
                else -> Unit
            }

            val supportsSliders = guideMode == GuideMode.SYMMETRICAL_HAIRLINE ||
                guideMode == GuideMode.ASYMMETRICAL_CONTOUR ||
                guideMode == GuideMode.FULL_BARBER_GRID

            if (showSliders && supportsSliders) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Height", color = Color(0xFFE2E8F0), fontSize = 12.sp, modifier = Modifier.width(48.dp))
                        Slider(
                            value = hairlineOffset,
                            onValueChange = { touchSession(); hairlineOffset = it },
                            valueRange = -0.15f..0.12f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = Color(0xFF00F0FF), activeTrackColor = Color(0xFF00F0FF))
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Width", color = Color(0xFFE2E8F0), fontSize = 12.sp, modifier = Modifier.width(48.dp))
                        Slider(
                            value = templeWidthScale,
                            onValueChange = { touchSession(); templeWidthScale = it },
                            valueRange = 0.38f..0.62f,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(thumbColor = Color(0xFF10B981), activeTrackColor = Color(0xFF10B981))
                        )
                    }
                }
            }

            // Action bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
 modifier = Modifier.weight(1f),
 verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (supportsSliders) {
                        HudPill("Fit", showSliders) {
                            touchSession()
                            showSliders = !showSliders
                        }
                    }
                    if (guideMode == GuideMode.ASYMMETRICAL_CONTOUR) {
                        HudPill(if (asymFlipRight) "Part: R" else "Part: L", true) {
                            touchSession()
                            asymFlipRight = !asymFlipRight
                        }
                    }
                    HudPill(if (burnGuidesOnCapture) "Guides: ON" else "Guides: OFF", burnGuidesOnCapture) {
                        touchSession()
                        burnGuidesOnCapture = !burnGuidesOnCapture
                    }
                    HudPill("Guide", false) {
                        touchSession()
                        showManual = true
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = { handleCaptureButton() },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
                ) {
                    Text("Capture", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }

        // Private RAM-Only Preview Overlay (Pinned Mode)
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
                    Text("Private Client Preview (Memory Only)", color = Color(0xFF38BDF8), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Captured Look",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        HudPill("Back to Live", false) {
                            touchSession()
                            capturedPreview = null
                        }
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

        // Overlays: Onboarding, Style Card, Settings, Video Manual
        if (showOnboarding) {
            OnboardingOverlay(
                initialTrack = settings.track,
                initialTexture = settings.hairTexture,
                onComplete = { track, texture ->
                    val updated = settings.copy(onboardingDone = true, track = track, hairTexture = texture)
                    settings = updated
                    SettingsPrefs.save(context, updated)
                    val modes = buildVisibleModes(updated)
                    guideMode = modes.first()
                    showOnboarding = false
                    statusBanner = "${track.label}'s Studio (${texture.code}) ready"
                }
            )
        }

        if (showStyleCard) {
            FaceStyleCardOverlay(
                track = settings.track,
                texture = settings.hairTexture,
                report = faceReport,
                onSelectMode = { chosen ->
                    if (chosen in availableModes) guideMode = chosen
                },
                onClose = { showStyleCard = false }
            )
        }

        if (showSettings) {
            SettingsOverlay(
                settings = settings,
                screenPinned = screenPinned,
                onUpdate = { updated ->
                    settings = updated
                    burnGuidesOnCapture = updated.burnGuidesDefault
                    SettingsPrefs.save(context, updated)
                    statusBanner = "Settings saved"
                },
                onReopenOnboarding = { showOnboarding = true },
                onOpenManual = { showManual = true },
                onClose = { showSettings = false }
            )
        }

        if (showManual) {
            VideoManualOverlay(
                context = context,
                baseVideoUrl = settings.manualVideoBaseUrl,
                onClose = { showManual = false }
            )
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

private fun buildVisibleModes(s: StudioSettings): List<GuideMode> {
    val ordered = when (s.track) {
        UserTrack.MEN -> listOf(
            GuideMode.SYMMETRICAL_HAIRLINE to s.enableLineUp,
            GuideMode.BEARD_JAWLINE to s.enableBeard,
            GuideMode.ASYMMETRICAL_CONTOUR to s.enableAsym,
            GuideMode.BROW_ARCH to s.enableBrows,
            GuideMode.FULL_BARBER_GRID to s.enableFullGrid
        )
        UserTrack.WOMEN -> listOf(
            GuideMode.ASYMMETRICAL_CONTOUR to s.enableAsym,
            GuideMode.BROW_ARCH to s.enableBrows,
            GuideMode.MAKEUP_SHADING to s.enableShading,
            GuideMode.EARRINGS to s.enableEarrings,
            GuideMode.NAILS to s.enableNails,
            GuideMode.SYMMETRICAL_HAIRLINE to s.enableLineUp
        )
        UserTrack.ALL -> listOf(
            GuideMode.SYMMETRICAL_HAIRLINE to s.enableLineUp,
            GuideMode.BEARD_JAWLINE to s.enableBeard,
            GuideMode.ASYMMETRICAL_CONTOUR to s.enableAsym,
            GuideMode.BROW_ARCH to s.enableBrows,
            GuideMode.MAKEUP_SHADING to s.enableShading,
            GuideMode.EARRINGS to s.enableEarrings,
            GuideMode.NAILS to s.enableNails,
            GuideMode.FULL_BARBER_GRID to s.enableFullGrid
        )
    }
    val enabled = ordered.filter { it.second }.map { it.first }
    return enabled.ifEmpty { listOf(GuideMode.SYMMETRICAL_HAIRLINE) }
}

private fun buildCoachTip(
    mode: GuideMode,
    hasFace: Boolean,
    hasHand: Boolean,
    trueRoll: Float,
    report: FaceStructureReport?,
    shadingStep: ShadingStep
): String {
    if (mode == GuideMode.NAILS) {
        return if (!hasHand) {
            "Hold back of hand 30 cm from camera with fingers spread"
        } else {
            "Hand locked — tap shapes & patterns below"
        }
    }
    if (!hasFace) return "Center your face in good light"
    if (report != null && report.faceWidthRatio > 0.72f) return "Move slightly back so forehead fits"
    if (report != null && report.faceWidthRatio < 0.22f) return "Move slightly closer for sharp tracking"
    if (mode == GuideMode.MAKEUP_SHADING) return shadingStep.coachTip
    if (abs(trueRoll) > 2.5f) {
        return if (trueRoll > 0f) "Level head — tilt slightly left" else "Level head — tilt slightly right"
    }
    return if (report != null) {
        "Level locked (${report.shape.label} face) — tap card for tips"
    } else {
        "Head level locked — ready to trim or capture"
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


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProHudOverlay(
    faceLocked: Boolean,
    faceShapeLabel: String,
    sampleCount: Int,
    headTiltDegrees: Float,
    currentMode: GuideMode,
    onModeChange: (GuideMode) -> Unit,
    beardStyle: BeardStyle,
    onBeardStyleChange: (BeardStyle) -> Unit,
    browStyle: BrowStyle,
    onBrowStyleChange: (BrowStyle) -> Unit,
    onNewClient: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSecondary by remember { mutableStateOf(false) }
    LaunchedEffect(currentMode) { showSecondary = false }

    val primaryModes = listOf(
        GuideMode.SYMMETRICAL_HAIRLINE to "Line-Up",
        GuideMode.BEARD_JAWLINE to "Beard",
        GuideMode.BROW_ARCH to "Brows",
        GuideMode.ASYMMETRICAL_CONTOUR to "Asym Cut"
    )

    Box(modifier.fillMaxSize()) {
        // ---------- TOP BAR ----------
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp, start = 12.dp, end = 12.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.55f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (faceLocked) "Face: $faceShapeLabel" else "Scan $sampleCount/30",
                color = if (faceLocked) Color(0xFF8CFFB0) else Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp)
            )

            Box(
                Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(Color.White.copy(alpha = 0.25f))
            )

            Text(
                text = "Tilt ${headTiltDegrees.roundToInt()}°",
                color = Color.White,
                fontSize = 12.sp,
                maxLines = 1
            )

            Box(
                Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(Color.White.copy(alpha = 0.25f))
            )

            Text(
                text = "New Client",
                color = Color(0xFFFFD27D),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button) { onNewClient() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        // ---------- BOTTOM CONTROLS ----------
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.60f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                primaryModes.forEach { (mode, label) ->
                    val selected = currentMode == mode
                    Text(
                        text = label,
                        color = if (selected) Color.Black else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) Color.White else Color.Transparent)
                            .clickable(role = Role.Button) { onModeChange(mode) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            if (currentMode == GuideMode.BEARD_JAWLINE || currentMode == GuideMode.BROW_ARCH) {
                AnimatedVisibility(visible = showSecondary) {
                    Column(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.60f))
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (currentMode == GuideMode.BEARD_JAWLINE) {
                                listOf(
                                    BeardStyle.FULL_BOX to "Full Box",
                                    BeardStyle.THIN_JAW to "Thin Jaw",
                                    BeardStyle.GOATEE to "Goatee"
                                ).forEach { (style, label) ->
                                    HudStyleChip(label, beardStyle == style) { onBeardStyleChange(style) }
                                }
                            } else {
                                listOf(
                                    BrowStyle.SOFT_ARCH to "Soft Arch",
                                    BrowStyle.HIGH_ARCH to "High Arch",
                                    BrowStyle.STRAIGHT to "Straight",
                                    BrowStyle.FEATHERED to "Feathered"
                                ).forEach { (style, label) ->
                                    HudStyleChip(label, browStyle == style) { onBrowStyleChange(style) }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (showSecondary) "Hide styles ▲" else "Styles ▼",
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(role = Role.Button) { showSecondary = !showSecondary }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun HudStyleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Text(
        text = label,
        color = if (selected) Color.Black else Color.White,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color(0xFFFFD27D) else Color.White.copy(alpha = 0.14f))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}
