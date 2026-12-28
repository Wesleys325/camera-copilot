@file:OptIn(ExperimentalMaterial3Api::class)

package com.cameracopilot.app

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private data class ScanStylePreset(
    val id: String,
    val name: String,
    val category: String,
    val bestShapes: List<String>,
    val bestTextures: List<String>,
    val guardPlan: String,
    val trimInstruction: String
)

private val SCAN_STYLE_LIBRARY = listOf(
    ScanStylePreset(
        id = "faded_boxed",
        name = "Faded Boxed Beard + Mid Taper",
        category = "Beard + Fade",
        bestShapes = listOf("Oval", "Round", "Square"),
        bestTextures = listOf("Coily", "Curly", "Wavy", "Straight"),
        guardPlan = "#0 Trimmer -> #0.5 Open -> #1 -> #2",
        trimInstruction = "Keep dense chin & crisp cheek line; shave cleanly below jawline boundary."
    ),
    ScanStylePreset(
        id = "low_drop_stubble",
        name = "Designer Stubble + Low Drop Fade",
        category = "Beard + Fade",
        bestShapes = listOf("Square", "Diamond", "Oval"),
        bestTextures = listOf("Wavy", "Straight", "Curly"),
        guardPlan = "#0.5 Open -> #1.5 -> #3 Crown",
        trimInstruction = "Uniform #1 stubble across cheeks; taper temples cleanly behind ear."
    ),
    ScanStylePreset(
        id = "sculpted_goatee",
        name = "Sculpted Goatee + High Skin Fade",
        category = "Beard + Fade",
        bestShapes = listOf("Round", "Heart", "Oval"),
        bestTextures = listOf("Coily", "Curly", "Straight"),
        guardPlan = "#0 Foil -> #0.5 -> #1 -> #2",
        trimInstruction = "Zero-gap cheeks completely; keep balanced chin/mustache anchor."
    ),
    ScanStylePreset(
        id = "full_barber_box",
        name = "Full Executive Beard + Burst Fade",
        category = "Beard + Fade",
        bestShapes = listOf("Oval", "Heart", "Diamond"),
        bestTextures = listOf("Coily", "Curly", "Wavy"),
        guardPlan = "#0.5 -> #1 -> #2 -> #3 Blend",
        trimInstruction = "Square off bottom jaw line; blend sideburns upward into burst arc."
    )
)

@Composable
fun CoPilotRootWithSuite(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        content()
        CoPilotSuiteHud()
    }
}

@Composable
private fun BoxScope.CoPilotSuiteHud() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val activeProfile by ProfileManager.activeProfileFlow(context)
        .collectAsState(initial = ProfileManager.DEFAULT_PROFILE_ID)

    var showPopupMenu by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(0) } // 0=Styles, 1=Wardrobe, 2=Profiles
    var show360Studio by remember { mutableStateOf(false) }

    // Scan-matched style & live trim overlay state
    var faceShape by remember { mutableStateOf("Oval") }
    var hairTexture by remember { mutableStateOf("Curly") }
    var selectedStyle by remember { mutableStateOf(SCAN_STYLE_LIBRARY.first()) }
    var liveGuideActive by remember { mutableStateOf(false) }
    var guideLocked by remember { mutableStateOf(false) }
    var guideOffset by remember { mutableStateOf(Offset.Zero) }
    var occlusionPaused by remember { mutableStateOf(false) }

    // Wardrobe & Catalog state
    var personalItems by remember { mutableStateOf<List<File>>(emptyList()) }
    var catalogItems by remember { mutableStateOf<List<PartnerCatalogItem>>(emptyList()) }
    var showPartnerAttribution by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var customProfileInput by remember { mutableStateOf("") }

    // Floating button drag position
    var fabOffset by remember { mutableStateOf(Offset.Zero) }

    fun refreshWardrobe(profileId: String) {
        val dir = ProfileManager.stylingDir(context, profileId)
        personalItems = dir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".webp") || it.name.endsWith(".png") || it.name.endsWith(".jpg")) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    LaunchedEffect(Unit) {
        ProfileManager.migrateLegacyStylingIfNeeded(context)
        catalogItems = runCatching { CatalogRepository(context).loadCatalog() }.getOrDefault(emptyList())
    }

    LaunchedEffect(activeProfile) {
        ProfileManager.ensureProfileDirs(context, activeProfile)
        refreshWardrobe(activeProfile)
    }

    val garmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                statusMessage = "Auto-cropping garment..."
                val resultText = withContext(Dispatchers.IO) {
                    runCatching {
                        val bmp = context.contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it)
                        } ?: error("Could not read image")
                        val outFile = File(
                            ProfileManager.stylingDir(context, activeProfile),
                            "outfit_${System.currentTimeMillis()}.webp"
                        )
                        val res = GarmentCropper.autoCutoutAndCrop(bmp, outFile)
                        if (res.usedAutoMask) "Auto-cropped & saved to [$activeProfile]"
                        else "Saved clean crop to [$activeProfile]"
                    }.getOrElse { "Upload failed: ${it.message}" }
                }
                refreshWardrobe(activeProfile)
                statusMessage = resultText
            }
        }
    }

    // 1) Live AR Fade & Trim Guide Overlay (sits above live camera when active)
    if (liveGuideActive && !show360Studio) {
        val intervention = GuidedInterventionEngine.evaluateSymmetry(
            leftHeightMm = 24.0f,
            rightHeightMm = if (guideLocked) 24.5f else 29.0f,
            stableFrames = if (guideLocked) 35 else 18,
            handOrClipperOccluded = occlusionPaused
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!guideLocked) {
                        Modifier.pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                guideOffset = Offset(guideOffset.x + drag.x, guideOffset.y + drag.y)
                            }
                        }
                    } else Modifier
                )
        ) {
            if (!intervention.overlayPausedForOcclusion) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f + guideOffset.x
                    val cy = size.height * 0.44f + guideOffset.y
                    val fw = size.width * 0.56f
                    val fh = size.height * 0.36f

                    // Fade guard bands on sides of head
                    val bands = GuidedInterventionEngine.defaultFadeBands
                    bands.forEachIndexed { idx, band ->
                        val y = cy - fh * 0.45f + idx * (fh * 0.12f)
                        drawLine(
                            color = Color(band.colorHex).copy(alpha = 0.85f),
                            start = Offset(cx - fw * 0.52f, y),
                            end = Offset(cx - fw * 0.28f, y + 10f),
                            strokeWidth = 6f
                        )
                        drawLine(
                            color = Color(band.colorHex).copy(alpha = 0.85f),
                            start = Offset(cx + fw * 0.28f, y + 10f),
                            end = Offset(cx + fw * 0.52f, y),
                            strokeWidth = 6f
                        )
                    }

                    // KEEP zone (emerald outline)
                    drawOval(
                        color = Color(0xFF34D399).copy(alpha = 0.16f),
                        topLeft = Offset(cx - fw * 0.42f, cy + fh * 0.04f),
                        size = Size(fw * 0.84f, fh * 0.46f)
                    )
                    drawOval(
                        color = Color(0xFF34D399),
                        topLeft = Offset(cx - fw * 0.42f, cy + fh * 0.04f),
                        size = Size(fw * 0.84f, fh * 0.46f),
                        style = Stroke(width = 4f)
                    )

                    // REMOVE / SHAVE trim boundary (coral dashed)
                    drawLine(
                        color = Color(0xFFF43F5E),
                        start = Offset(cx - fw * 0.44f, cy + fh * 0.54f),
                        end = Offset(cx + fw * 0.44f, cy + fh * 0.54f),
                        strokeWidth = 5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
                    )
                }
            }

            // Compact live guide HUD card at top
            Surface(
                color = Color(0xD90B1120),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp, start = 12.dp, end = 12.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${selectedStyle.name}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            if (guideLocked) "LOCKED" else "DRAG TO ALIGN",
                            color = if (guideLocked) Color(0xFF34D399) else Color(0xFFFBBF24),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        "Guards: ${selectedStyle.guardPlan}",
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp
                    )
                    Text(
                        intervention.message,
                        color = when (intervention.tier) {
                            InterventionTier.WARNING_NUDGE_AMBER -> Color(0xFFFBBF24)
                            InterventionTier.HARD_STOP_RED -> Color(0xFFF43F5E)
                            else -> Color(0xFF94A3B8)
                        },
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = guideLocked,
                            onClick = { guideLocked = !guideLocked },
                            label = { Text(if (guideLocked) "Unlock" else "Auto-Lock", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = occlusionPaused,
                            onClick = { occlusionPaused = !occlusionPaused },
                            label = { Text(if (occlusionPaused) "Resume" else "Pause", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = { show360Studio = true },
                            label = { Text("360°", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = { liveGuideActive = false },
                            label = { Text("Hide", fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
    }

    // 2) Full-screen 360 Studio overlay
    if (show360Studio) {
        BarberSimScreen(
            activeBeardAsset = "models/beard_faded_boxed.glb",
            onBackToLiveAr = { show360Studio = false },
            onApplyStyle = { chosen ->
                selectedStyle = SCAN_STYLE_LIBRARY.firstOrNull {
                    it.name.contains(chosen, ignoreCase = true)
                } ?: selectedStyle
                liveGuideActive = true
                guideLocked = true
            }
        )
        return
    }

    // 3) Floating Draggable Pop-Up Menu Tab Pill
    if (!showPopupMenu) {
        Surface(
            color = Color(0xEE0F172A),
            shape = RoundedCornerShape(28.dp),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 94.dp)
                .offset { IntOffset(fabOffset.x.roundToInt(), fabOffset.y.roundToInt()) }
                .border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(28.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        fabOffset = Offset(fabOffset.x + drag.x, fabOffset.y + drag.y)
                    }
                }
                .clickable { showPopupMenu = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF34D399))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Styles & 360",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }
    }

    // 4) Pop-Up Tab Menu Sheet
    AnimatedVisibility(
        visible = showPopupMenu,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x99000000))
                .clickable { showPopupMenu = false }
        ) {
            Surface(
                color = Color(0xFF0F172A),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.78f)
                    .clickable(enabled = false) {}
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("CoPilot Style & Studio Menu", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("Active Profile: $activeProfile", color = Color(0xFF38BDF8), fontSize = 12.sp)
                        }
                        TextButton(onClick = { showPopupMenu = false }) {
                            Text("Close", color = Color(0xFF94A3B8))
                        }
                    }

                    // Pop-up Menu Tabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Scan Styles", "Wardrobe & Brands", "Profiles").forEachIndexed { idx, title ->
                            FilterChip(
                                selected = activeTab == idx,
                                onClick = { activeTab = idx },
                                label = { Text(title, fontSize = 12.sp) }
                            )
                        }
                    }

                    statusMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(msg, color = Color(0xFF34D399), fontSize = 12.sp)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    when (activeTab) {
                        0 -> {
                            // TAB 0: Scan-Matched Styles + 360 + Live Trim Guide
                            Text("Face Structure (from Scan)", color = Color(0xFF94A3B8), fontSize = 12.sp)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Oval", "Square", "Round", "Diamond", "Heart").forEach { shape ->
                                    FilterChip(
                                        selected = faceShape == shape,
                                        onClick = { faceShape = shape },
                                        label = { Text(shape, fontSize = 12.sp) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Hair Texture", color = Color(0xFF94A3B8), fontSize = 12.sp)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Coily", "Curly", "Wavy", "Straight").forEach { tex ->
                                    FilterChip(
                                        selected = hairTexture == tex,
                                        onClick = { hairTexture = tex },
                                        label = { Text(tex, fontSize = 12.sp) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            val ranked = SCAN_STYLE_LIBRARY.sortedByDescending {
                                (if (faceShape in it.bestShapes) 2 else 0) +
                                    (if (hairTexture in it.bestTextures) 1 else 0)
                            }
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(ranked) { preset ->
                                    val isMatch = faceShape in preset.bestShapes && hairTexture in preset.bestTextures
                                    Surface(
                                        color = Color(0xFF1E293B),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(preset.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                if (isMatch) {
                                                    Text("SCAN MATCH", color = Color(0xFF34D399), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            Text("Comb Levels: ${preset.guardPlan}", color = Color(0xFF38BDF8), fontSize = 12.sp)
                                            Text(preset.trimInstruction, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = {
                                                        selectedStyle = preset
                                                        liveGuideActive = true
                                                        guideLocked = false
                                                        showPopupMenu = false
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("Snap Trim Guide", fontSize = 12.sp)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        selectedStyle = preset
                                                        showPopupMenu = false
                                                        show360Studio = true
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("360° Preview", color = Color.White, fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            // TAB 1: Personal Auto-Crop Wardrobe + Partner Brand Catalog
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "My Collection (${personalItems.size})",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        )
                                        Button(onClick = { garmentPicker.launch("image/*") }) {
                                            Text("+ Upload & Auto-Crop", fontSize = 12.sp)
                                        }
                                    }
                                }

                                if (personalItems.isEmpty()) {
                                    item {
                                        Text(
                                            "No personal outfits in [$activeProfile] yet. Tap Upload & Auto-Crop to cut out your own clothing.",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 12.sp
                                        )
                                    }
                                } else {
                                    items(personalItems) { file ->
                                        val bmp = remember(file.absolutePath, file.lastModified()) {
                                            BitmapFactory.decodeFile(file.absolutePath)
                                        }
                                        Surface(
                                            color = Color(0xFF1E293B),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (bmp != null) {
                                                    Image(
                                                        bitmap = bmp.asImageBitmap(),
                                                        contentDescription = file.name,
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier
                                                            .size(56.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(Color(0xFF0F172A))
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(file.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                    Text("Profile: $activeProfile • Auto-cropped", color = Color(0xFF34D399), fontSize = 11.sp)
                                                }
                                                TextButton(onClick = {
                                                    file.delete()
                                                    refreshWardrobe(activeProfile)
                                                }) {
                                                    Text("Remove", color = Color(0xFFF43F5E), fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Partner Brand Catalog", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("Brand Credits", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Switch(
                                                checked = showPartnerAttribution,
                                                onCheckedChange = { showPartnerAttribution = it }
                                            )
                                        }
                                    }
                                }

                                items(catalogItems) { item ->
                                    Surface(
                                        color = Color(0xFF1E293B),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(item.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            if (showPartnerAttribution) {
                                                Text("${item.brandName} • SKU ${item.sku} • ${item.priceDisplay}", color = Color(0xFF38BDF8), fontSize = 12.sp)
                                            }
                                            item.guardTag?.let {
                                                Text("Guard Mapping: $it", color = Color(0xFFFBBF24), fontSize = 11.sp)
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = {
                                                        showPopupMenu = false
                                                        if (item.assetType == "GLB_BEARD") show360Studio = true
                                                        else liveGuideActive = true
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("Try Preset", fontSize = 12.sp)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        if (item.deepLinkUrl.startsWith("https://")) {
                                                            runCatching {
                                                                context.startActivity(
                                                                    Intent(Intent.ACTION_VIEW, Uri.parse(item.deepLinkUrl))
                                                                )
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("Partner Link", color = Color.White, fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            // TAB 2: Profile Isolation Switcher
                            val presets = listOf(
                                "default" to "Default Personal",
                                "barber_men" to "Men / Barber Track",
                                "beauty_women" to "Women / Beauty Track",
                                "salon_pro" to "Salon / Pro Workspace"
                            )
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    Text(
                                        "Each profile isolates saved looks, auto-cropped outfits, and grooming files under filesDir/profiles/{id}/.",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp
                                    )
                                }
                                items(presets) { (id, label) ->
                                    val selected = activeProfile == id
                                    Surface(
                                        color = if (selected) Color(0xFF0C4A6E) else Color(0xFF1E293B),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                scope.launch {
                                                    ProfileManager.setActiveProfile(context, id)
                                                    statusMessage = "Switched to profile: $label"
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                Text("Folder: profiles/$id/", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                            }
                                            if (selected) {
                                                Text("ACTIVE", color = Color(0xFF34D399), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                                item {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = customProfileInput,
                                        onValueChange = { customProfileInput = it },
                                        label = { Text("New Client / Profile ID") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Button(
                                        onClick = {
                                            val clean = customProfileInput.trim()
                                            if (clean.isNotEmpty()) {
                                                scope.launch {
                                                    ProfileManager.setActiveProfile(context, clean)
                                                    customProfileInput = ""
                                                    statusMessage = "Created & switched to [$clean]"
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Create & Switch Profile")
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
