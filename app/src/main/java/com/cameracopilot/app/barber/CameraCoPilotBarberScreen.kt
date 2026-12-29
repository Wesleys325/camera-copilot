package com.cameracopilot.app.barber

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import java.util.concurrent.Executors
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraCoPilotBarberScreen(
    vm: FullHeadBarberViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val state by vm.uiState.collectAsState()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val voiceCoach = remember { BarberVoiceCoach(context) }
    LaunchedEffect(state.voiceEnabled) {
        voiceCoach.isEnabled = state.voiceEnabled
        if (!state.voiceEnabled) voiceCoach.stop()
    }
    DisposableEffect(Unit) {
        onDispose { voiceCoach.release() }
    }

    LaunchedEffect(state.autoLock.isAutoLocked) {
        if (state.autoLock.isAutoLocked) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    if (!hasCameraPermission) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0F17))
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Camera permission needed for Barber CoPilot", color = Color.White, fontWeight = FontWeight.Bold)
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("Enable Camera")
                }
            }
        }
        return
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val faceDetector = remember {
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .build()
        FaceDetection.getClient(opts)
    }
    DisposableEffect(Unit) {
        onDispose {
            faceDetector.close()
            analysisExecutor.shutdown()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // 1. Live CameraX PreviewView (COMPATIBLE mode guarantees crisp bitmap capture)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    previewViewRef = this
                }
            }
        )

        // Bind CameraX whenever lens changes
        LaunchedEffect(state.useFrontCamera, previewViewRef) {
            val pv = previewViewRef ?: return@LaunchedEffect
            val providerFuture = ProcessCameraProvider.getInstance(context)
            providerFuture.addListener({
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(pv.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    processFaceFrame(
                        imageProxy = imageProxy,
                        previewView = pv,
                        faceDetector = faceDetector,
                        onSample = { sample ->
                            vm.onGeometrySample(sample) { cue, force ->
                                voiceCoach.speak(cue, force)
                            }
                        },
                        onLost = { vm.onFaceLost() }
                    )
                }

                val selector = if (state.useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                try {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(context))
        }

        // 2. Full-Head Drag/Pinch/Rotate/Lock Stencil & Guard-Comb Overlay
        FullHeadStencilOverlay(
            angle = state.activeAngle,
            template = state.activeTemplate,
            transform = state.transform,
            faceAnchor = state.faceAnchor,
            selectedZoneId = state.selectedZoneId,
            onGesture = vm::applyGesture
        )

        // 3. Top HUD (Android 16 API 36 safeDrawing insets)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 4-Angle Full-Head Stepper + Lens / Voice toggles
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeadAngle.entries.forEach { angle ->
                    FilterChip(
                        selected = state.activeAngle == angle,
                        onClick = {
                            vm.selectAngle(angle) { cue, force -> voiceCoach.speak(cue, force) }
                        },
                        label = { Text(angle.label, fontSize = 11.sp) }
                    )
                }
                AssistChip(
                    onClick = vm::toggleCameraLens,
                    label = { Text(if (state.useFrontCamera) "Front Cam" else "Rear Cam", fontSize = 11.sp) }
                )
                AssistChip(
                    onClick = vm::toggleVoice,
                    label = { Text(if (state.voiceEnabled) "Voice ON" else "Muted", fontSize = 11.sp) }
                )
            }

            // Live Symmetry + Face Shape + Auto-Lock Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCC0D1117))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val badgeColor = if (state.symmetry.isAligned) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                    Text(
                        text = if (state.activeAngle.usesFaceTracking) {
                            "Symmetry ${state.symmetry.bilateralScorePct}% • Tilt ${state.symmetry.rollDeg.toInt()}°"
                        } else {
                            "Back / Nape Free-Drag Stencil"
                        },
                        color = badgeColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1F2937))
                                .clickable { vm.cycleFaceShape() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${state.detectedShape.label}${if (state.isManualShape) "*" else ""}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (state.transform.isLocked) Color(0xFF16A34A) else Color(0xFF2563EB))
                                .clickable { vm.toggleLock() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (state.transform.isLocked) "LOCKED" else "LOCK",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Auto-Lock Status & Custom Cross-Version Progress Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.autoLock.statusLabel,
                            color = Color(0xFFD1D5DB),
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF26303D))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(state.autoLock.progress.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .background(if (state.transform.isLocked) Color(0xFF4ADE80) else Color(0xFF38BDF8))
                            )
                        }
                    }
                    Text(
                        text = if (state.autoLock.enabled) "Auto ON" else "Auto OFF",
                        color = Color(0xFF93C5FD),
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { vm.toggleAutoLock() }
                    )
                }
            }
        }

        // 4. Bottom Barber Dock
        val selectedZone = state.activeTemplate.zones.firstOrNull { it.id == state.selectedZoneId }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xE00D1117))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Hair Pick / Beard Pick / Combo + Smart Ranked Cards
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PickMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.pickMode == mode,
                        onClick = { vm.setPickMode(mode) },
                        label = { Text(mode.label, fontSize = 11.sp) }
                    )
                }
                state.recommendations.forEach { rec ->
                    val active = rec.template.id == state.activeTemplate.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) Color(0xFF1D4ED8) else Color(0xFF1E293B))
                            .clickable { vm.selectTemplate(rec.template) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "${rec.template.name} (${rec.matchScore}%)",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            // Tap-to-Cycle Guard-Comb Zones
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                state.activeTemplate.zones.forEach { z ->
                    val isSel = z.id == state.selectedZoneId
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF18202C))
                            .border(if (isSel) 2.dp else 1.dp, if (isSel) z.color else Color(0xFF334155), RoundedCornerShape(10.dp))
                            .clickable { vm.selectOrCycleZone(z.id) }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(z.name, color = z.color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text("${z.guard.code} • ${z.lever.shortLabel}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (selectedZone != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Step ${selectedZone.stepOrder}: ${selectedZone.tip}",
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Lever",
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clickable { vm.cycleSelectedLever() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Opacity + Before / After Capture + Sign & Send Client Card
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Slider(
                    value = state.transform.opacity,
                    onValueChange = vm::setOpacity,
                    valueRange = 0.2f..1f,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        previewViewRef?.bitmap?.let {
                            vm.saveBeforePhoto(it)
                            voiceCoach.speak("Before photo saved", true)
                            Toast.makeText(context, "Before photo captured", Toast.LENGTH_SHORT).show()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(if (state.beforePhoto != null) "Before ✓" else "Before", fontSize = 11.sp)
                }
                FilledTonalButton(
                    onClick = {
                        previewViewRef?.bitmap?.let {
                            vm.saveAfterPhoto(it)
                            voiceCoach.speak("After photo saved. Ready to sign.", true)
                            Toast.makeText(context, "After photo captured", Toast.LENGTH_SHORT).show()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(if (state.afterPhoto != null) "After ✓" else "After", fontSize = 11.sp)
                }
                Button(
                    onClick = { vm.showFinishCard(true) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Sign & Send", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Tap selected zone to cycle guard • Verify on test pass", color = Color(0xFF94A3B8), fontSize = 10.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Reset", color = Color(0xFF93C5FD), fontSize = 11.sp, modifier = Modifier.clickable { vm.resetTransform() })
                    Text("Cut Steps", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.showCutSteps(true) })
                }
            }
        }
    }

    // Cut Steps Dialog
    if (state.showCutStepsDialog) {
        AlertDialog(
            onDismissRequest = { vm.showCutSteps(false) },
            title = { Text("${state.activeTemplate.name} — Cut Order") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.activeTemplate.zones.sortedBy { it.stepOrder }.forEach { z ->
                        Text("${z.stepOrder}. ${z.name}: ${z.guard.code} (${z.guard.mmLabel}, ${z.lever.shortLabel}) — ${z.tip}", fontSize = 13.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.showCutSteps(false) }) { Text("Close") } }
        )
    }

    // Finish Dialog: Barber Signature + Send Before & After Card to Client
    if (state.showFinishCardDialog) {
        var strokes by remember { mutableStateOf<List<SignatureStroke>>(emptyList()) }
        var shopInput by remember { mutableStateOf(state.shopName) }
        var barberInput by remember { mutableStateOf(state.barberName) }

        AlertDialog(
            onDismissRequest = { vm.showFinishCard(false) },
            title = { Text("Barber Sign & Send Client Card") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Before: ${if (state.beforePhoto != null) "Captured ✓" else "Missing"}  •  After: ${if (state.afterPhoto != null) "Captured ✓" else "Missing"}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = shopInput,
                        onValueChange = { shopInput = it },
                        label = { Text("Shop / Salon Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = barberInput,
                        onValueChange = { barberInput = it },
                        label = { Text("Barber Name") },
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Barber Signature (sign with finger):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { strokes = emptyList() }) { Text("Clear", fontSize = 11.sp) }
                    }
                    BarberSignaturePad(
                        strokes = strokes,
                        onStartStroke = { pt -> strokes = strokes + SignatureStroke(listOf(pt)) },
                        onDragStroke = { pt ->
                            if (strokes.isNotEmpty()) {
                                val last = strokes.last()
                                strokes = strokes.dropLast(1) + last.copy(points = last.points + pt)
                            }
                        }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.updateShopMeta(shopInput, barberInput)
                    val card = ClientCutCardExporter.renderBeforeAfterCard(
                        before = state.beforePhoto,
                        after = state.afterPhoto,
                        template = state.activeTemplate,
                        faceShape = state.detectedShape,
                        shopName = shopInput,
                        barberName = barberInput,
                        signatureStrokes = strokes
                    )
                    vm.showFinishCard(false)
                    ClientCutCardExporter.shareCardToClient(context, card, shopInput)
                }) {
                    Text("Send to Client")
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.showFinishCard(false) }) { Text("Cancel") }
            }
        )
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
private fun processFaceFrame(
    imageProxy: androidx.camera.core.ImageProxy,
    previewView: PreviewView,
    faceDetector: com.google.mlkit.vision.face.FaceDetector,
    onSample: (FaceGeometrySample) -> Unit,
    onLost: () -> Unit
) {
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    val rotation = imageProxy.imageInfo.rotationDegrees
    val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
    val rotated = rotation == 90 || rotation == 270
    val srcW = (if (rotated) imageProxy.height else imageProxy.width).toFloat().coerceAtLeast(1f)
    val srcH = (if (rotated) imageProxy.width else imageProxy.height).toFloat().coerceAtLeast(1f)

    faceDetector.process(inputImage)
        .addOnSuccessListener { faces ->
            val face = faces.firstOrNull()
            if (face == null || previewView.width <= 0 || previewView.height <= 0) {
                onLost()
                return@addOnSuccessListener
            }
            val scale = maxOf(previewView.width / srcW, previewView.height / srcH)
            val dx = (previewView.width - srcW * scale) * 0.5f
            val dy = (previewView.height - srcH * scale) * 0.5f

            val box = face.boundingBox
            val mappedLeft = box.left * scale + dx
            val mappedRight = box.right * scale + dx
            val mappedTop = box.top * scale + dy
            val mappedBottom = box.bottom * scale + dy

            val contour = face.getContour(FaceContour.FACE)?.points
            val foreheadW = if (contour != null && contour.size >= 36) abs(contour[4].x - contour[32].x) * scale else (mappedRight - mappedLeft) * 0.85f
            val cheekW = if (contour != null && contour.size >= 36) abs(contour[9].x - contour[27].x) * scale else (mappedRight - mappedLeft)
            val jawW = if (contour != null && contour.size >= 36) abs(contour[13].x - contour[23].x) * scale else (mappedRight - mappedLeft) * 0.78f
            val noseX = face.getLandmark(FaceLandmark.NOSE_BASE)?.position?.x?.let { it * scale + dx } ?: ((mappedLeft + mappedRight) * 0.5f)

            onSample(
                FaceGeometrySample(
                    centerX = (mappedLeft + mappedRight) * 0.5f,
                    centerY = (mappedTop + mappedBottom) * 0.5f,
                    faceWidth = (mappedRight - mappedLeft).coerceAtLeast(1f),
                    faceHeight = (mappedBottom - mappedTop).coerceAtLeast(1f),
                    foreheadWidth = foreheadW.coerceAtLeast(1f),
                    cheekboneWidth = cheekW.coerceAtLeast(1f),
                    jawWidth = jawW.coerceAtLeast(1f),
                    leftHalfWidth = abs(noseX - mappedLeft).coerceAtLeast(1f),
                    rightHalfWidth = abs(mappedRight - noseX).coerceAtLeast(1f),
                    rollDeg = face.headEulerAngleZ,
                    yawDeg = face.headEulerAngleY,
                    pitchDeg = face.headEulerAngleX,
                    timestampMs = System.currentTimeMillis()
                )
            )
        }
        .addOnFailureListener { onLost() }
        .addOnCompleteListener { imageProxy.close() }
}
