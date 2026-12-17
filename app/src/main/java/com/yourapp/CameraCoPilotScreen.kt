package com.yourapp

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.graphics.ImageDecoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlinx.coroutines.delay

private val Ink = Color(0xFF0B0B12)
private val Panel = Color(0xCC1C1C29)
private val Lilac = Color(0xFFB7A1FF)
private val Mint = Color(0xFF65E5D1)
private val Muted = Color(0xFFAAA9BA)

@Composable
fun CameraCoPilotScreen() {
    var tab by remember { mutableStateOf("Studio") }
    var tryHair by remember { mutableStateOf<String?>(null) }
    var tryOutfit by remember { mutableStateOf<String?>(null) }
    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF14141E)) {
                listOf("Studio", "Live AR", "Trends", "Drive", "Inspect").forEach { label ->
                    NavigationBarItem(
                        selected = tab == label,
                        onClick = { tab = label },
                        icon = { Text(when (label) { "Studio" -> "✦"; "Live AR" -> "◎"; "Trends" -> "↗"; "Drive" -> "⌁"; else -> "▣" }) },
                        label = { Text(label, fontSize = 10.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                "Studio" -> StudioScreen(initialHair = tryHair, initialOutfit = tryOutfit)
                "Live AR" -> LiveArScreen()
                "Trends" -> TrendsScreen(onTry = { hair, outfit ->
                    tryHair = hair
                    tryOutfit = outfit
                    tab = "Studio"
                })
                "Drive" -> DriveScreen()
                else -> InspectionScreen()
            }
        }
    }
}

data class LookItem(val name: String, val category: String, val kind: String, val colors: List<Color>)

private val hairLooks = listOf(
    LookItem("Silk Press Bob", "Bobs", "Hair", listOf(Color(0xFF29201C), Color(0xFF8A5E3B), Color(0xFFCC9C68))),
    LookItem("Knotless Braids", "Braids", "Hair", listOf(Color(0xFF211916), Color(0xFF5C3825))),
    LookItem("Fulani Braids", "Braids", "Hair", listOf(Color(0xFF211916), Color(0xFF8E6846))),
    LookItem("Textured High Puff", "Curls", "Hair", listOf(Color(0xFF231916), Color(0xFF583A2B))),
    LookItem("Curly Pixie", "Curls", "Hair", listOf(Color(0xFF241A17), Color(0xFF865D3F))),
    LookItem("Dark Curly Crop", "Curls", "Hair", listOf(Color(0xFF171514), Color(0xFF42302A))),
    LookItem("Blonde-Accented Curls", "Curls", "Hair", listOf(Color(0xFF2A2019), Color(0xFFD8A94F), Color(0xFFB9783B))),
    LookItem("Taper Fade", "Short & Fades", "Hair", listOf(Color(0xFF171514), Color(0xFF51382D))),
    LookItem("French Crop", "Short & Fades", "Hair", listOf(Color(0xFF211916), Color(0xFF624433))),
    LookItem("Buzz Cut", "Short & Fades", "Hair", listOf(Color(0xFF171514), Color(0xFF4B3831))),
    LookItem("Boxed Beard", "Beards", "Hair", listOf(Color(0xFF251B17), Color(0xFF574033))),
    LookItem("Stubble", "Beards", "Hair", listOf(Color(0xFF29211D), Color(0xFF6D5649))),
    LookItem("Goatee", "Beards", "Hair", listOf(Color(0xFF241916), Color(0xFF51382D))),
    LookItem("Clean Shaven", "Beards", "Hair", listOf(Color(0xFFE7B591), Color(0xFFC78966)))
)

private val outfitLooks = listOf(
    LookItem("Belted Power Suit", "Full Looks", "Outfit", listOf(Color(0xFF34283E), Color(0xFFCEB6A1), Color(0xFF293A39))),
    LookItem("Structured Blazer Dress", "Full Looks", "Outfit", listOf(Color(0xFF482E42), Color(0xFF1E2229))),
    LookItem("Tweed Blazer & Trousers", "Full Looks", "Outfit", listOf(Color(0xFF8D7563), Color(0xFF4C4D55))),
    LookItem("Casual Summer Wear", "Full Looks", "Outfit", listOf(Color(0xFFE6CFA8), Color(0xFF7FA69A))),
    LookItem("Oversized Trench & Wide-Leg", "Outerwear", "Outfit", listOf(Color(0xFFC9A982), Color(0xFF504C54))),
    LookItem("Monochrome Linen Set", "Full Looks", "Outfit", listOf(Color(0xFFE6DDC8), Color(0xFFAAA18F))),
    LookItem("Relaxed Streetwear Bomber", "Outerwear", "Outfit", listOf(Color(0xFF353D4A), Color(0xFF8A604E))),
    LookItem("Tailored Waistcoat Set", "Full Looks", "Outfit", listOf(Color(0xFF393342), Color(0xFFB4A78E))),
    LookItem("Silk Blouse", "Tops", "Outfit", listOf(Color(0xFFE8DED1), Color(0xFF7B6A87))),
    LookItem("Tailored Trousers", "Bottoms", "Outfit", listOf(Color(0xFF37333E), Color(0xFF8C8175))),
    LookItem("Sculpted Loafers", "Footwear", "Outfit", listOf(Color(0xFF34251E), Color(0xFF9A7652))),
    LookItem("Sculptural Bag", "Accessories", "Outfit", listOf(Color(0xFF51424D), Color(0xFFC19C63)))
)

interface AvatarPreviewRenderer {
    @Composable fun Render(hair: LookItem, outfit: LookItem, scene: String, photo: android.graphics.Bitmap?, volume: Float, fade: Float)
}

private object ComposeAvatarPreview : AvatarPreviewRenderer {
    @Composable override fun Render(hair: LookItem, outfit: LookItem, scene: String, photo: android.graphics.Bitmap?, volume: Float, fade: Float) {
        BoxWithConstraints(Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)).background(
            Brush.verticalGradient(sceneColors(scene))
        ), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * .78f)
                drawCircle(Mint.copy(alpha = .14f), size.minDimension * .34f, center)
                drawCircle(Mint.copy(alpha = .4f), size.minDimension * .24f, center, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                drawCircle(Color(0xFF252634), size.minDimension * .18f, center)
                drawOval(Color(0xFF292633), topLeft = Offset(size.width * .31f, size.height * .25f), size = androidx.compose.ui.geometry.Size(size.width * .38f, size.height * .55f))
                val hairWidth = size.width * (.26f + volume * .08f)
                val hairHeight = size.height * (.13f + volume * .11f)
                drawOval(hair.colors.first(), topLeft = Offset((size.width - hairWidth) / 2f, size.height * .17f), size = androidx.compose.ui.geometry.Size(hairWidth, hairHeight))
                drawOval(Color.Black.copy(alpha = fade * .4f), topLeft = Offset(size.width * .37f, size.height * .25f), size = androidx.compose.ui.geometry.Size(size.width * .26f, size.height * .11f))
                drawOval(outfit.colors.first(), topLeft = Offset(size.width * .27f, size.height * .52f), size = androidx.compose.ui.geometry.Size(size.width * .46f, size.height * .39f))
                drawCircle(Color(0xFFE5B397), size.width * .095f, Offset(size.width / 2f, size.height * .38f))
                drawOval(hair.colors.last().copy(alpha = .9f), topLeft = Offset(size.width * .365f, size.height * .22f), size = androidx.compose.ui.geometry.Size(size.width * .27f, size.height * .08f))
            }
            if (photo != null) {
                androidx.compose.foundation.Image(
                    bitmap = photo.asImageBitmap(), contentDescription = "Selected photo",
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(28.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop, alpha = .64f
                )
                Canvas(Modifier.fillMaxSize()) {
                    drawLine(Mint.copy(alpha = .65f), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.dp.toPx())
                }
            }
            Column(Modifier.align(Alignment.TopCenter).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(scene.uppercase(), color = Color.White.copy(alpha = .7f), fontSize = 11.sp, letterSpacing = 2.sp)
                Text(hair.name, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).size(12.dp).background(Mint, CircleShape))
        }
    }
}

private fun sceneColors(scene: String) = when (scene) {
    "Urban Street" -> listOf(Color(0xFF343744), Color(0xFF171A24), Color(0xFF302A33))
    "Sunny Park" -> listOf(Color(0xFF596951), Color(0xFF2E4438), Color(0xFF192A27))
    else -> listOf(Color(0xFF302A43), Color(0xFF191824), Color(0xFF111119))
}

@Composable
private fun StudioScreen(initialHair: String?, initialOutfit: String?) {
    var hair by remember { mutableStateOf(hairLooks.first { it.name == initialHair }.takeIf { initialHair != null } ?: hairLooks[0]) }
    var outfit by remember { mutableStateOf(outfitLooks.first { it.name == initialOutfit }.takeIf { initialOutfit != null } ?: outfitLooks[0]) }
    var scene by remember { mutableStateOf("Studio Loft") }
    var subtab by remember { mutableStateOf("Human Avatar") }
    var category by remember { mutableStateOf("All") }
    var outfitCategory by remember { mutableStateOf("Full Looks") }
    var compare by remember { mutableStateOf(false) }
    var symmetry by remember { mutableStateOf(false) }
    var rotate by remember { mutableStateOf(false) }
    var customize by remember { mutableStateOf(false) }
    var zoom by remember { mutableIntStateOf(1) }
    var dragTurn by remember { mutableFloatStateOf(0f) }
    var length by remember { mutableFloatStateOf(.55f) }
    var fade by remember { mutableFloatStateOf(.35f) }
    var selectedColor by remember { mutableIntStateOf(0) }
    var selectedColorway by remember { mutableIntStateOf(0) }
    var photoBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var compactPicker by remember { mutableStateOf("Hair") }
    var savedSummary by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        photoBitmap = uri?.let { decodePhoto(context, it) }
    }
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 800 ||
        androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val renderedHair = hair.copy(colors = hair.colors.mapIndexed { index, color ->
        if (index == 0) hair.colors.getOrElse(selectedColor) { color } else color
    })
    val renderedOutfit = outfit.copy(colors = outfit.colors.mapIndexed { index, color ->
        if (index == 0) outfit.colors.getOrElse(selectedColorway) { color } else color
    })
    LaunchedEffect(rotate) {
        while (rotate) {
            delay(80)
            dragTurn = (dragTurn + 2f) % 360f
        }
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF15131F), Ink))).padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column { Text("CAMERA COPILOT", color = Lilac, fontSize = 10.sp, letterSpacing = 2.sp); Text("Studio", fontSize = 23.sp, fontWeight = FontWeight.Bold) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Human Avatar", "Imagery & Scenes").forEach {
                    FilterChip(selected = subtab == it, onClick = {
                        subtab = it
                        compactPicker = if (it == "Human Avatar") "Hair" else "Scene"
                    }, label = { Text(it, fontSize = 11.sp) })
                }
            }
        }
        if (wide) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StudioPickerCard("Hair & Grooming", hairLooks, hair, listOf("All", "Short & Fades", "Braids", "Bobs", "Curls", "Beards"), category, { category = it }, { hair = it; selectedColor = 0 }, Modifier.weight(1f))
                StudioStage(renderedHair, renderedOutfit, scene, photoBitmap, symmetry, dragTurn, zoom, compare, length, fade, Modifier.weight(1.35f), { dragTurn += it }, { delta -> zoom = (zoom + delta.toInt()).coerceIn(1, 3) })
                StudioOutfitCard(outfit, outfitCategory, selectedColorway, { outfitCategory = it }, { outfit = it; selectedColorway = 0 }, { selectedColorway = it }, Modifier.weight(1f))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("Hair", "Outfit", "Scene").forEach { FilterChip(compactPicker == it, { compactPicker = it }, label = { Text(it) }) }
            }
            StudioStage(renderedHair, renderedOutfit, scene, photoBitmap, symmetry, dragTurn, zoom, compare, length, fade, Modifier.weight(1f).fillMaxWidth(), { dragTurn += it }, { delta -> zoom = (zoom + delta.toInt()).coerceIn(1, 3) })
            if (compactPicker == "Hair") StudioPickerCard("Hair & Grooming", hairLooks, hair, listOf("All", "Short & Fades", "Braids", "Bobs", "Curls", "Beards"), category, { category = it }, { hair = it; selectedColor = 0 }, Modifier.fillMaxWidth().heightIn(max = 158.dp))
            else if (compactPicker == "Outfit") StudioOutfitCard(outfit, outfitCategory, selectedColorway, { outfitCategory = it }, { outfit = it; selectedColorway = 0 }, { selectedColorway = it }, Modifier.fillMaxWidth().heightIn(max = 158.dp))
            else EnvironmentStrip(scene, { scene = it }, { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
        }
        if (customize) {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { Text("Length / volume", fontSize = 11.sp); Slider(length, { length = it }) }
                Column(Modifier.weight(1f)) { Text("Fade / trim", fontSize = 11.sp); Slider(fade, { fade = it }) }
            }
            ColorSwatches(hair.colors, selectedColor) { selectedColor = it }
        }
        if (wide) EnvironmentStrip(scene, { scene = it }, { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { rotate = !rotate }) { Text(if (rotate) "Stop 360°" else "Rotate 360°") }
            OutlinedButton(onClick = { zoom = zoom % 3 + 1 }) { Text("Zoom ${zoom}×") }
            OutlinedButton(onClick = { symmetry = !symmetry }) { Text(if (symmetry) "Symmetry on" else "Symmetry") }
            OutlinedButton(onClick = { compare = !compare }) { Text(if (compare) "After" else "Before / After") }
            OutlinedButton(onClick = { customize = !customize }) { Text("Customize") }
            Button(onClick = { savedSummary = "${hair.name} · ${outfit.name} · $scene" }) { Text("Confirm") }
        }
        if (savedSummary != null) Text("Saved look: $savedSummary", color = Mint, modifier = Modifier.padding(bottom = 6.dp))
    }
}

@Composable
private fun StudioStage(hair: LookItem, outfit: LookItem, scene: String, photo: android.graphics.Bitmap?, symmetry: Boolean, rotation: Float, zoom: Int, compare: Boolean, volume: Float, fade: Float, modifier: Modifier, onDrag: (Float) -> Unit, onPinch: (Float) -> Unit) {
    Box(modifier.pointerInput(Unit) { detectDragGestures { change, amount -> change.consume(); onDrag(amount.x) } }
        .pointerInput(Unit) { detectTransformGestures { _, _, zoomChange, _ ->
            if (zoomChange > 1.08f) onPinch(1f) else if (zoomChange < .92f) onPinch(-1f)
        } }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            scaleX = zoom.toFloat()
            scaleY = zoom.toFloat()
            rotationY = rotation
        }) {
            if (compare) {
                Row(Modifier.fillMaxSize().padding(4.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        ComposeAvatarPreview.Render(hairLooks[0], outfitLooks[0], scene, photo, .55f, .35f)
                        Text("BEFORE", Modifier.align(Alignment.BottomCenter).padding(10.dp), color = Color.White, fontSize = 9.sp)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        ComposeAvatarPreview.Render(hair, outfit, scene, photo, volume, fade)
                        Text("AFTER", Modifier.align(Alignment.BottomCenter).padding(10.dp), color = Mint, fontSize = 9.sp)
                    }
                }
            } else {
                Box(Modifier.fillMaxSize().padding(4.dp)) { ComposeAvatarPreview.Render(hair, outfit, scene, photo, volume, fade) }
            }
        }
        if (symmetry) Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            drawLine(Mint.copy(alpha = .8f), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.dp.toPx())
            for (p in listOf(.35f, .43f, .57f, .68f)) drawLine(Mint.copy(alpha = .45f), Offset(size.width * .25f, size.height * p), Offset(size.width * .75f, size.height * p), 1.dp.toPx())
        }
        Text("↻ ${rotation.toInt()}°  ·  ${zoom}×", Modifier.align(Alignment.BottomEnd).padding(14.dp).clip(CircleShape).background(Panel).padding(9.dp), color = Color.White, fontSize = 11.sp)
        if (compare) Text("BEFORE  |  AFTER", Modifier.align(Alignment.BottomStart).padding(14.dp).clip(CircleShape).background(Panel).padding(9.dp), color = Mint, fontSize = 9.sp)
    }
}

@Composable
private fun StudioPickerCard(title: String, items: List<LookItem>, selected: LookItem, filters: List<String>, filter: String, onFilter: (String) -> Unit, onSelect: (LookItem) -> Unit, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(Panel).border(1.dp, Lilac.copy(alpha = .25f), RoundedCornerShape(20.dp)).padding(10.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            filters.forEach { FilterChip(filter == it, { onFilter(it) }, label = { Text(it, fontSize = 9.sp) }) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items(items.filter { filter == "All" || it.category == filter }) { item ->
                SelectableLookRow(item, selected == item) { onSelect(item) }
            }
        }
    }
}

@Composable
private fun SelectableLookRow(item: LookItem, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (selected) Lilac.copy(alpha = .18f) else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(item.name, fontSize = 11.sp, color = if (selected) Color.White else Muted, modifier = Modifier.weight(1f))
        ColorSwatches(item.colors, -1) { }
    }
}

@Composable
private fun StudioOutfitCard(selected: LookItem, filter: String, colorway: Int, onFilter: (String) -> Unit, onSelect: (LookItem) -> Unit, onColorway: (Int) -> Unit, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(Panel).border(1.dp, Mint.copy(alpha = .22f), RoundedCornerShape(20.dp)).padding(10.dp)) {
        Text("Outfit & Styling", fontWeight = FontWeight.SemiBold)
        val filters = listOf("Full Looks", "Tops", "Outerwear", "Bottoms", "Footwear", "Accessories")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            filters.forEach { FilterChip(filter == it, { onFilter(it) }, label = { Text(it, fontSize = 9.sp) }) }
        }
        val shown = outfitLooks.filter { filter == "Full Looks" || it.category == filter }
        if (shown.isEmpty()) Text("Curated ${filter.lowercase()} styling options coming up.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(12.dp))
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items(shown) { item -> SelectableLookRow(item, item == selected) { onSelect(item) } }
        }
        Text("Colorway", color = Muted, fontSize = 10.sp)
        ColorSwatches(selected.colors, colorway, onColorway)
    }
}

@Composable
private fun ColorSwatches(colors: List<Color>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        colors.forEachIndexed { index, color ->
            Box(Modifier.size(15.dp).clip(CircleShape).background(color).border(if (index == selected) 2.dp else 1.dp, if (index == selected) Mint else Color.White.copy(alpha = .35f), CircleShape).clickable { onSelect(index) })
        }
    }
}

@Composable
private fun EnvironmentStrip(scene: String, onScene: (String) -> Unit, onUpload: () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Studio Loft", "Urban Street", "Sunny Park").forEach { FilterChip(scene == it, { onScene(it) }, label = { Text(it, fontSize = 10.sp) }) }
        OutlinedButton(onClick = onUpload, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("Upload Photo", fontSize = 10.sp) }
    }
}

private fun decodePhoto(context: Context, uri: Uri): android.graphics.Bitmap? = try {
    if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
    else context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
} catch (_: Exception) { null }

private enum class CameraMode { Front, Rear }

private fun hasFaceLandmarkerModel(context: Context): Boolean = try {
    context.assets.list("")?.contains("face_landmarker.task") == true
} catch (_: java.io.IOException) {
    false
}

@Composable
private fun LiveArScreen() {
    var granted by remember { mutableStateOf(false) }
    var cameraMode by remember { mutableStateOf(CameraMode.Front) }
    var guide by remember { mutableStateOf(true) }
    var mirror by remember { mutableStateOf(false) }
    var dots by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf(false) }
    var micEnabled by remember { mutableStateOf(false) }
    var micGranted by remember { mutableStateOf(false) }
    var micDenied by remember { mutableStateOf(false) }
    var alignOffset by remember { mutableFloatStateOf(0f) }
    var alignScale by remember { mutableFloatStateOf(1f) }
    var style by remember { mutableStateOf("French Crop") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        micGranted = it
        micEnabled = it
        micDenied = !it
    }
    val context = LocalContext.current
    val modelAvailable = remember { hasFaceLandmarkerModel(context) }
    LaunchedEffect(Unit) { granted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) CameraPreview(cameraMode, Modifier.fillMaxSize()) {}
        else Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Camera access is needed for Live AR.", color = Color.White)
            Button(onClick = { permission.launch(android.Manifest.permission.CAMERA) }) { Text("Grant camera access") }
            TextButton(onClick = { permission.launch(android.Manifest.permission.CAMERA) }) { Text("Retry permission") }
        }
        if (granted) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("LIVE AR", color = Mint, fontSize = 11.sp, letterSpacing = 2.sp)
                        Text(if (modelAvailable) "Landmarker asset present · offline analysis adapter pending" else "Face model not bundled · offline guide active", color = Color.White, fontSize = 11.sp)
                    }
                    Row {
                        TextButton(onClick = { cameraMode = if (cameraMode == CameraMode.Front) CameraMode.Rear else CameraMode.Front }) { Text("Flip camera", color = Color.White) }
                        TextButton(onClick = { capture = !capture }) { Text(if (capture) "Stop" else "Capture", color = Color.White) }
                    }
                }
                if (guide) AlignmentCanvas(Modifier.fillMaxWidth().weight(1f), mirror, dots, alignOffset, alignScale)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xCC171722)).padding(10.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        hairLooks.filter { it.category != "Bobs" || it.name == "Silk Press Bob" }.forEach { FilterChip(style == it.name, { style = it.name }, label = { Text(it.name, fontSize = 9.sp) }) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Symmetry guide", color = Color.White)
                        Switch(guide, { guide = it })
                        Text("Mirror", color = Color.White); Switch(mirror, { mirror = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Landmark dots", color = Color.White, fontSize = 12.sp); Switch(dots, { dots = it })
                    }
                    Text("Balance — · Head tilt — · Manual alignment", color = Mint, fontSize = 11.sp)
                    Slider(alignOffset, { alignOffset = it }, valueRange = -.2f.. .2f)
                    Slider(alignScale, { alignScale = it }, valueRange = .8f..1.2f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Session audio", color = Color.White, fontSize = 11.sp)
                        Switch(micEnabled, {
                            if (it) {
                                audioPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                            } else {
                                micEnabled = false
                            }
                        })
                        if (micDenied) Text("Audio permission denied", color = Muted, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AlignmentCanvas(modifier: Modifier, mirror: Boolean, dots: Boolean, offset: Float, scale: Float) {
    Canvas(modifier) {
        val cx = size.width * (.5f + offset)
        drawLine(Mint, Offset(cx, size.height * .08f), Offset(cx, size.height * .95f), 2.dp.toPx())
        val railHalfWidth = size.width * .3f * scale
        listOf(.3f, .38f, .48f, .7f).forEach { y ->
            drawLine(Mint.copy(alpha = .65f), Offset(cx - railHalfWidth, size.height * y), Offset(cx + railHalfWidth, size.height * y), 1.dp.toPx())
        }
        if (mirror) drawLine(Color.White.copy(alpha = .6f), Offset(size.width * .5f, size.height * .15f), Offset(size.width * .5f, size.height * .85f), 1.dp.toPx())
        if (dots) for (i in 0..8) drawCircle(Mint, 5.dp.toPx(), Offset(cx + (i % 2 - .5f) * size.width * .25f * scale, size.height * (.25f + i * .065f)))
    }
}

@Composable
private fun DriveScreen() {
    var granted by remember { mutableStateOf(false) }
    var cameraMode by remember { mutableStateOf(CameraMode.Rear) }
    var sport by remember { mutableStateOf(false) }
    var driving by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val context = LocalContext.current
    LaunchedEffect(Unit) { granted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED }
    Box(Modifier.fillMaxSize().background(Color(0xFF0B1114))) {
        if (granted) CameraPreview(cameraMode, Modifier.fillMaxSize()) {}
        else Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Camera access enables the driving view.", color = Color.White)
            Button(onClick = { permission.launch(android.Manifest.permission.CAMERA) }) { Text("Grant camera access") }
        }
        Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column { Text("DRIVING COPILOT", color = Mint, letterSpacing = 2.sp, fontSize = 11.sp); Text(if (driving) "Session active" else "Ready", color = Color.White, fontSize = 20.sp) }
                TextButton(onClick = { cameraMode = if (cameraMode == CameraMode.Rear) CameraMode.Front else CameraMode.Rear }) { Text("Camera ↻", color = Color.White) }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xDD111923)).padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Row { FilterChip(!sport, { sport = false }, label = { Text("Economy") }); Spacer(Modifier.width(6.dp)); FilterChip(sport, { sport = true }, label = { Text("Sport") }) }
                    Button(onClick = { driving = !driving }) { Text(if (driving) "Stop drive" else "Start drive") }
                }
                GuidanceCard("TRAFFIC FLOW", if (driving) "Steady · observe road conditions" else "Offline guidance ready")
                GuidanceCard("FOLLOWING DISTANCE", "Maintain a safe distance")
                GuidanceCard("CORNERING LINE", if (sport) "Smooth, progressive steering" else "Ease through the turn")
                Text("Offline camera scaffold · no road metrics inferred", color = Muted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun GuidanceCard(title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF202934)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("➤", color = Mint, modifier = Modifier.padding(end = 10.dp))
        Column { Text(title, color = Mint, fontSize = 9.sp, letterSpacing = 1.sp); Text(text, color = Color.White, fontSize = 12.sp) }
    }
}

@Composable
private fun CameraPreview(mode: CameraMode, modifier: Modifier, onCaptureReady: (ImageCapture?) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner
        ?: error("CameraPreview requires a LifecycleOwner context")
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    AndroidView(modifier = modifier, factory = { ctx ->
        PreviewView(ctx).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }.also { previewView = it }
    })
    DisposableEffect(previewView, mode, lifecycleOwner) {
        val view = previewView
        if (view == null) return@DisposableEffect onDispose { }
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var active = true
        providerFuture.addListener({
            if (!active) return@addListener
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            val imageCapture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { image ->
                OfflineCameraAnalyzer.analyze(image, mode == CameraMode.Front)
            }
            val selector = if (mode == CameraMode.Front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            try {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture, analysis)
                onCaptureReady(imageCapture)
            } catch (_: Exception) {
                onCaptureReady(null)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            active = false
            if (providerFuture.isDone) runCatching { providerFuture.get().unbindAll() }
            onCaptureReady(null)
        }
    }
}

private interface FaceLandmarkAnalyzer {
    fun analyze(image: ImageProxy, mirrorHorizontally: Boolean)
}

private object OfflineCameraAnalyzer : FaceLandmarkAnalyzer {
    override fun analyze(image: ImageProxy, mirrorHorizontally: Boolean) {
        // Replace this adapter with MediaPipe when a local model is bundled.
        image.close()
    }
}

data class Trend(val title: String, val tag: String, val category: String, val note: String, val colors: List<Color>, val hair: String? = null, val outfit: String? = null)
interface TrendsRepository { fun getTrends(): List<Trend> }
private object LocalTrendsRepository : TrendsRepository {
    override fun getTrends() = listOf(
        Trend("Blonde-Accented Curls", "Trending", "Hair Trends", "Keep a deep base and place warmth around the face.", listOf(Color(0xFF35241A), Color(0xFFD7A34B)), hair = "Blonde-Accented Curls"),
        Trend("Oversized Trench & Wide-Leg", "New", "Streetwear", "Balance volume with a fitted knit and clean accessories.", listOf(Color(0xFFC5A57C), Color(0xFF45434A)), outfit = "Oversized Trench & Wide-Leg"),
        Trend("Monochrome Linen Set", "2026/27", "Minimalist", "Mix linen textures within one warm neutral palette.", listOf(Color(0xFFE7DDC8), Color(0xFFB8AA92)), outfit = "Monochrome Linen Set"),
        Trend("Tailored Waistcoat Set", "Trending", "Tailored", "Layer over a crisp shirt for a versatile day-to-evening look.", listOf(Color(0xFF393342), Color(0xFFB4A78E)), outfit = "Tailored Waistcoat Set"),
        Trend("Silk Press Bob", "New", "Smart Casual", "A polished shape pairs well with soft, structured tailoring.", listOf(Color(0xFF29201C), Color(0xFF8A5E3B)), hair = "Silk Press Bob"),
        Trend("Casual Summer Wear", "2026/27", "Casual Summer", "Choose breathable layers and a considered accent color.", listOf(Color(0xFFE6CFA8), Color(0xFF7FA69A)), outfit = "Casual Summer Wear"),
        Trend("Relaxed Streetwear Bomber", "Trending", "Athleisure", "Pair a relaxed bomber with a clean, tapered base.", listOf(Color(0xFF353D4A), Color(0xFF8A604E)), outfit = "Relaxed Streetwear Bomber"),
        Trend("Belted Power Suit", "New", "Formal", "Define the silhouette with a belt and tonal accessories.", listOf(Color(0xFF34283E), Color(0xFFCEB6A1)), outfit = "Belted Power Suit")
    )
}

@Composable
private fun TrendsScreen(onTry: (String?, String?) -> Unit) {
    val filters = listOf("All", "Hair Trends", "Streetwear", "Smart Casual", "Tailored", "Minimalist", "Casual Summer", "Formal", "Athleisure")
    var filter by remember { mutableStateOf("All") }
    val saved = remember { mutableStateListOf<String>() }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF171522), Ink))).padding(horizontal = 14.dp)) {
        Text("TRENDS & LOOKBOOK", color = Lilac, fontSize = 10.sp, letterSpacing = 2.sp, modifier = Modifier.padding(top = 14.dp))
        Text("Curated for you", fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            filters.forEach { FilterChip(filter == it, { filter = it }, label = { Text(it, fontSize = 10.sp) }) }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
            items(LocalTrendsRepository.getTrends().filter { filter == "All" || it.category == filter }) { trend ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column { Text(trend.tag.uppercase(), color = Mint, fontSize = 9.sp, letterSpacing = 1.sp); Text(trend.title, fontWeight = FontWeight.SemiBold, fontSize = 17.sp) }
                            TextButton(onClick = { if (trend.title in saved) saved.remove(trend.title) else saved.add(trend.title) }) { Text(if (trend.title in saved) "♥ Saved" else "♡ Save") }
                        }
                        Text(trend.note, color = Muted, fontSize = 12.sp)
                        ColorSwatches(trend.colors, -1) {}
                        Button(onClick = { onTry(trend.hair, trend.outfit) }, modifier = Modifier.padding(top = 7.dp)) { Text("Try in Studio") }
                    }
                }
            }
        }
    }
}

private data class InspectionDefect(val type: String, val severity: String, val note: String, val photo: String?)
private val inspectionItems = listOf("Front panel", "Rear panel", "Left side", "Right side", "Front bumper", "Rear bumper", "Glass", "Lights", "Interior trim", "Tires", "Odometer", "VIN / documents")

@Composable
private fun InspectionScreen() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(false) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var flash by remember { mutableStateOf(false) }
    var alignment by remember { mutableStateOf(false) }
    var plate by remember { mutableStateOf("") }
    var selectedItem by remember { mutableStateOf(inspectionItems.first()) }
    var showDefect by remember { mutableStateOf(false) }
    var gap by remember { mutableStateOf("") }
    var tolerance by remember { mutableStateOf(true) }
    var showScorecard by remember { mutableStateOf(false) }
    var captureMessage by remember { mutableStateOf<String?>(null) }
    val states = remember { mutableStateMapOf<String, String>() }
    val photos = remember { mutableStateListOf<String>() }
    val defects = remember { mutableStateListOf<InspectionDefect>() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { granted = ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) CameraPreview(CameraMode.Rear, Modifier.fillMaxSize()) { capture = it }
        else Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Camera access is required for inspection photos.", color = Color.White)
            Button(onClick = { permission.launch(android.Manifest.permission.CAMERA) }) { Text("Grant camera access") }
        }
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column { Text("VEHICLE INSPECTION", color = Mint, fontSize = 10.sp, letterSpacing = 2.sp); Text("${states.size}/${inspectionItems.size} checked · ${defects.size} defects", color = Color.White) }
                Row {
                    TextButton(onClick = { flash = !flash; capture?.flashMode = if (flash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF }) { Text(if (flash) "Flash on" else "Flash off", color = Color.White) }
                    TextButton(onClick = { alignment = !alignment }) { Text(if (alignment) "Grid on" else "Grid", color = Color.White) }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (alignment) InspectionAlignmentOverlay(Modifier.fillMaxSize())
                if (!granted) Text("Rear camera preview", Modifier.align(Alignment.Center), color = Muted)
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xDD11131A)).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(selectedItem, color = Color.White, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            captureInspectionPhoto(context, capture) { path ->
                                if (path != null) {
                                    photos.add(path)
                                    captureMessage = "Photo saved · ${File(path).name}"
                                    showDefect = true
                                } else {
                                    captureMessage = "Could not capture photo. Check camera permission and retry."
                                }
                            }
                        }) { Text("●", color = Color.Red, fontSize = 24.sp) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        inspectionItems.forEach { item ->
                            FilterChip(selectedItem == item, { selectedItem = item }, label = { Text(if (states[item] != null) "$item · ${states[item]}" else item, fontSize = 9.sp) })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("Pass", "Fail", "Flagged").forEach { status ->
                            OutlinedButton(onClick = { states[selectedItem] = status; if (status == "Flagged") showDefect = true }, contentPadding = PaddingValues(horizontal = 9.dp, vertical = 3.dp)) { Text(status, fontSize = 10.sp) }
                        }
                        TextButton(onClick = { showDefect = true }) { Text("Tag defect") }
                    }
                }
            }
            OutlinedTextField(plate, { plate = it }, Modifier.fillMaxWidth().padding(top = 4.dp), label = { Text("Optional vehicle plate / ID") }, singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Measured gap (mm)", color = Color.White, fontSize = 12.sp)
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(gap, { input -> if (input.isEmpty() || input.matches(Regex("\\d{0,3}(\\.\\d{0,2})?"))) gap = input }, Modifier.width(90.dp), singleLine = true)
                Spacer(Modifier.width(8.dp))
                Text("OEM ref: 4.0–5.0 mm*", color = Muted, fontSize = 10.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(tolerance, { tolerance = it }); Text("Show tolerance note only (not calibrated)", color = Muted, fontSize = 10.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { shareInspection(context, plate, states, defects, photos, gap, tolerance) }) { Text("Export / Share") }
            }
            if (photos.isNotEmpty()) Text("${photos.size} photo(s) saved in app storage", color = Mint, fontSize = 10.sp)
            captureMessage?.let { Text(it, color = if (it.startsWith("Photo saved")) Mint else Color(0xFFFF9E9E), fontSize = 10.sp) }
            TextButton(onClick = { showScorecard = true }) { Text("View scorecard") }
        }
        if (showDefect) DefectDialog(selectedItem, photos.lastOrNull(), onDismiss = { showDefect = false }) { defect ->
            defects.add(defect)
            showDefect = false
        }
        if (showScorecard) {
            AlertDialog(
                onDismissRequest = { showScorecard = false },
                title = { Text("Inspection scorecard") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 440.dp)) {
                        item { Text("Date: ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())}") }
                        item { Text("Vehicle: ${plate.ifBlank { "Not provided" }}") }
                        item { Text("Checklist: ${states.size}/${inspectionItems.size} complete · ${states.values.count { it == "Flagged" }} flagged") }
                        items(inspectionItems) { item -> Text("• $item — ${states[item] ?: "Not checked"}", fontSize = 12.sp) }
                        item { Text("Defects (${defects.size})", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                        items(defects) { defect -> Text("• ${defect.type} · ${defect.severity}: ${defect.note.ifBlank { "No note" }}", fontSize = 12.sp) }
                        item { Text("Photos saved: ${photos.size}", fontSize = 12.sp) }
                    }
                },
                confirmButton = { TextButton(onClick = { showScorecard = false }) { Text("Close") } },
                dismissButton = { TextButton(onClick = { shareInspection(context, plate, states, defects, photos, gap, tolerance) }) { Text("Share") } }
            )
        }
    }
}

@Composable
private fun InspectionAlignmentOverlay(modifier: Modifier) {
    Canvas(modifier) {
        for (x in 0..10) {
            val px = size.width * x / 10f
            drawLine(Color.White.copy(alpha = .22f), Offset(px, 0f), Offset(px, size.height), 1.dp.toPx())
        }
        for (y in 0..8) {
            val py = size.height * y / 8f
            drawLine(Color.White.copy(alpha = .22f), Offset(0f, py), Offset(size.width, py), 1.dp.toPx())
        }
        listOf(.3f, .5f, .7f).forEach { y ->
            drawLine(Mint.copy(alpha = .8f), Offset(size.width * .08f, size.height * y), Offset(size.width * .92f, size.height * y), 2.dp.toPx())
        }
    }
}

@Composable
private fun DefectDialog(item: String, photo: String?, onDismiss: () -> Unit, onSave: (InspectionDefect) -> Unit) {
    var type by remember { mutableStateOf("Panel Gap") }
    var severity by remember { mutableStateOf("Minor") }
    var note by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Tag defect · $item") }, text = {
        Column {
            Text("Type", fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                listOf("Panel Gap", "Paint Defect", "Orange Peel", "Dust Nib", "Color Mismatch", "Scratch / Dent", "Missing Trim", "Other").forEach {
                    FilterChip(type == it, { type = it }, label = { Text(it, fontSize = 9.sp) })
                }
            }
            Text("Severity", fontWeight = FontWeight.SemiBold)
            Row { listOf("Minor", "Moderate", "Critical").forEach { FilterChip(severity == it, { severity = it }, label = { Text(it) }) } }
            OutlinedTextField(note, { note = it }, label = { Text("Short note") }, singleLine = true)
            if (photo != null) Text("Attached photo saved locally", color = Mint, fontSize = 10.sp)
        }
    }, confirmButton = { TextButton(onClick = { onSave(InspectionDefect(type, severity, note, photo)) }) { Text("Save defect") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

private fun captureInspectionPhoto(context: Context, imageCapture: ImageCapture?, onDone: (String?) -> Unit) {
    if (imageCapture == null) { onDone(null); return }
    val dir = File(context.filesDir, "inspections").apply { mkdirs() }
    val file = File(dir, "inspection_${System.currentTimeMillis()}.jpg")
    val options = ImageCapture.OutputFileOptions.Builder(file).build()
    imageCapture.takePicture(options, ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
        override fun onImageSaved(output: ImageCapture.OutputFileResults) { onDone(file.absolutePath) }
        override fun onError(exception: ImageCaptureException) { onDone(null) }
    })
}

private fun shareInspection(context: Context, plate: String, states: Map<String, String>, defects: List<InspectionDefect>, photos: List<String>, gap: String, tolerance: Boolean) {
    val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
    val report = buildString {
        appendLine("Camera CoPilot · Vehicle Inspection")
        appendLine("Date: $date")
        appendLine("Vehicle: ${plate.ifBlank { "Not provided" }}")
        appendLine("Checklist: ${states.size}/${inspectionItems.size} completed")
        inspectionItems.forEach { appendLine("- $it: ${states[it] ?: "Not checked"}") }
        appendLine("Measured gap: ${gap.ifBlank { "Not entered" }} mm")
        if (tolerance) appendLine("Reference note: Typical OEM panel gap reference 4.0–5.0 mm; visual/manual only, not calibrated.")
        appendLine("Photos captured: ${photos.size}")
        appendLine("Flagged defects (${defects.size}):")
        defects.forEach { appendLine("- ${it.type} · ${it.severity}: ${it.note.ifBlank { "No note" }}${if (it.photo != null) " [photo attached locally]" else ""}") }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Vehicle inspection ${plate}".trim())
        putExtra(Intent.EXTRA_TEXT, report)
    }
    context.startActivity(Intent.createChooser(intent, "Share inspection summary"))
}
