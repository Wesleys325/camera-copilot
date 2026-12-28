package com.cameracopilot.app

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private const val STYLING_DISCLAIMER =
    "AI previews and recommendations are for visual & general wellness guidance only. AI can make mistakes."

private enum class WardrobeCategory(val label: String) {
    TOP("Top"),
    BOTTOM("Bottom"),
    FOOTWEAR("Footwear"),
    FULL_OUTFIT("Full Outfit")
}

private data class WardrobeItem(
    val id: String,
    val category: WardrobeCategory,
    val filename: String,
    val createdAt: Long,
    val dominantColor: Int
)

private enum class TryOnMode(val label: String) {
    COMPARE("Compare 50/50"),
    OVERLAY("Opacity Overlay")
}

private enum class SkinTone(val label: String, val advice: String, val contrast: String) {
    FAIR("Fair", "Cool blues, emerald and soft rose flatter; avoid washed-out beige.", "Cool / jewel tones"),
    LIGHT("Light", "Olive, burgundy and navy add warmth without harsh contrast.", "Warm earth + navy"),
    MEDIUM("Medium", "Mustard, teal and terracotta complement golden undertones.", "Rich mid-tones"),
    OLIVE("Olive", "Plum, rust and cream balance green/gold undertones.", "Warm jewel + cream"),
    TAN("Tan", "Cobalt, coral and crisp white create clean contrast.", "Saturated brights"),
    DEEP("Deep", "Bright cobalt, fuchsia, saffron and crisp white pop beautifully.", "High-contrast brights")
}

private enum class CaptureTarget { BASE_PHOTO, WARDROBE }

private class WardrobeCameraContract : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri): Intent {
        return Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, input)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("output", input)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Boolean = resultCode == Activity.RESULT_OK
}

private class WardrobeRepository(context: Context) {
    private val appContext = context.applicationContext
    private val filesDir: File = appContext.filesDir
    private val wardrobeDir: File = File(filesDir, "wardrobe").apply { mkdirs() }
    private val capturesDir: File = File(filesDir, "captures").apply { mkdirs() }
    private val jsonFile: File = File(filesDir, "wardrobe.json")
    private val tmpJson: File = File(filesDir, "wardrobe.json.tmp")
    private val lock = Any()

    suspend fun loadAndSweep(): List<WardrobeItem> = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (!jsonFile.exists()) return@withContext emptyList()
            val raw = readJsonOrNull() ?: return@withContext emptyList()
            val diskNames = wardrobeDir.listFiles()
                ?.filter { it.isFile && it.extension.equals("jpg", ignoreCase = true) }
                ?.map { it.name }
                ?.toSet()
                ?: emptySet()
            val valid = raw.filter { it.filename in diskNames }
            val referenced = valid.map { it.filename }.toSet()
            diskNames.filter { it !in referenced }.forEach { File(wardrobeDir, it).delete() }
            if (valid.size != raw.size) writeJson(valid)
            valid
        }
    }

    suspend fun addFromUri(uri: Uri, category: WardrobeCategory): WardrobeItem? = withContext(Dispatchers.IO) {
        val temp = File(capturesDir, "pick_${UUID.randomUUID()}.tmp")
        val copied = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
                true
            } ?: false
        }.getOrDefault(false)
        val result = if (!copied) null else addFromFile(temp, category)
        temp.delete()
        result
    }

    suspend fun addFromFile(sourceFile: File, category: WardrobeCategory): WardrobeItem? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (!sourceFile.exists()) return@withContext null
            val existing = readJsonOrNull() ?: return@withContext null
            val id = UUID.randomUUID().toString()
            val dest = File(wardrobeDir, "$id.jpg")
            val bmp = saveDownsampledJpeg(sourceFile, dest, 1080) ?: return@withContext null
            val dominant = computeDominantColor(bmp)
            val item = WardrobeItem(
                id = id,
                category = category,
                filename = dest.name,
                createdAt = System.currentTimeMillis(),
                dominantColor = dominant
            )
            writeJson(existing + item)
            item
        }
    }

    suspend fun delete(item: WardrobeItem): List<WardrobeItem>? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = readJsonOrNull() ?: return@withContext null
            File(wardrobeDir, item.filename).delete()
            val updated = current.filter { it.id != item.id }
            writeJson(updated)
            updated
        }
    }

    fun imageFile(filename: String): File = File(wardrobeDir, filename)

    private fun readJsonOrNull(): List<WardrobeItem>? {
        if (!jsonFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(jsonFile.readText())
            val out = mutableListOf<WardrobeItem>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val filename = o.optString("filename")
                if (id.isEmpty() || filename.isEmpty()) continue
                val cat = runCatching { WardrobeCategory.valueOf(o.optString("category")) }
                    .getOrDefault(WardrobeCategory.FULL_OUTFIT)
                out += WardrobeItem(
                    id = id,
                    category = cat,
                    filename = filename,
                    createdAt = o.optLong("createdAt"),
                    dominantColor = o.optInt("dominantColor", AndroidColor.rgb(128, 128, 128))
                )
            }
            out
        }.getOrNull()
    }

    private fun writeJson(items: List<WardrobeItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("category", item.category.name)
                put("filename", item.filename)
                put("createdAt", item.createdAt)
                put("dominantColor", item.dominantColor)
            })
        }
        val text = arr.toString()
        runCatching {
            tmpJson.writeText(text)
            if (!tmpJson.renameTo(jsonFile)) {
                jsonFile.writeText(text)
                tmpJson.delete()
            }
        }
    }
}

private fun computeDominantColor(bitmap: Bitmap): Int {
    val small = Bitmap.createScaledBitmap(bitmap, 128, 128, true)
    val counts = IntArray(4096)
    var y = 0
    while (y < 128) {
        var x = 0
        while (x < 128) {
            val px = small.getPixel(x, y)
            val a = (px ushr 24) and 0xFF
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val maxC = maxOf(r, g, b)
            val minC = minOf(r, g, b)
            if (a > 200 && maxC > 30 && minC < 235) {
                val idx = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
                counts[idx]++
            }
            x += 2
        }
        y += 2
    }
    var bestIdx = 0
    var bestCount = -1
    for (i in counts.indices) {
        if (counts[i] > bestCount) { bestCount = counts[i]; bestIdx = i }
    }
    var sumR = 0L; var sumG = 0L; var sumB = 0L; var n = 0L
    if (bestCount > 0) {
        y = 0
        while (y < 128) {
            var x = 0
            while (x < 128) {
                val px = small.getPixel(x, y)
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val idx = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
                if (idx == bestIdx) { sumR += r; sumG += g; sumB += b; n++ }
                x += 2
            }
            y += 2
        }
    }
    val result = if (n > 0) {
        AndroidColor.rgb((sumR / n).toInt(), (sumG / n).toInt(), (sumB / n).toInt())
    } else AndroidColor.rgb(128, 128, 128)
    if (small !== bitmap) small.recycle()
    return result
}

private data class DominantHsl(val hue: Float, val saturation: Float, val value: Float, val rgb: Int)

private fun dominantToHsl(rgb: Int): DominantHsl {
    val hsv = FloatArray(3)
    AndroidColor.RGBToHSV((rgb ushr 16) and 0xFF, (rgb ushr 8) and 0xFF, rgb and 0xFF, hsv)
    return DominantHsl(hsv[0], hsv[1], hsv[2], rgb)
}

private fun hsvColor(h: Float, s: Float, v: Float): Color {
    val hue = ((h % 360f) + 360f) % 360f
    return Color(AndroidColor.HSVToColor(floatArrayOf(hue, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))
}

private fun stylingDir(context: Context): File =
    File(context.filesDir, "styling").apply { mkdirs() }

@Composable
fun StylingWardrobeScreen(
    audienceTrack: UserTrack,
    onBackHome: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { WardrobeRepository(context.applicationContext) }
    val audienceLabel = audienceTrack.label

    var items by remember { mutableStateOf<List<WardrobeItem>>(emptyList()) }
    var thumbnails by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var selectedItemId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedItem = items.firstOrNull { it.id == selectedItemId }
    var pendingDeleteItem by remember { mutableStateOf<WardrobeItem?>(null) }

    var basePath by rememberSaveable { mutableStateOf<String?>(null) }
    var baseBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var outfitBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var tryOnModeName by rememberSaveable { mutableStateOf(TryOnMode.COMPARE.name) }
    val tryOnMode = remember(tryOnModeName) {
        runCatching { TryOnMode.valueOf(tryOnModeName) }.getOrDefault(TryOnMode.COMPARE)
    }
    var splitFraction by rememberSaveable { mutableStateOf(0.5f) }
    var overlayOpacity by rememberSaveable { mutableStateOf(0.55f) }

    var captureCategoryName by rememberSaveable { mutableStateOf(WardrobeCategory.TOP.name) }
    val captureCategory = remember(captureCategoryName) {
        runCatching { WardrobeCategory.valueOf(captureCategoryName) }.getOrDefault(WardrobeCategory.TOP)
    }

    var skinToneName by rememberSaveable { mutableStateOf(SkinTone.MEDIUM.name) }
    val skinTone = remember(skinToneName) {
        runCatching { SkinTone.valueOf(skinToneName) }.getOrDefault(SkinTone.MEDIUM)
    }

    var storeQuery by rememberSaveable { mutableStateOf("linen shirt") }
    var status by remember { mutableStateOf<String?>(null) }

    fun refreshWardrobe() {
        scope.launch {
            val loaded = repo.loadAndSweep()
            items = loaded
            thumbnails = withContext(Dispatchers.IO) {
                val map = mutableMapOf<String, Bitmap>()
                loaded.forEach { item ->
                    decodeSampledFile(repo.imageFile(item.filename), 240)?.let { map[item.id] = it }
                }
                map
            }
            if (selectedItemId == null || loaded.none { it.id == selectedItemId }) {
                selectedItemId = loaded.firstOrNull()?.id
            }
        }
    }

    var pendingCapturePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingTargetName by rememberSaveable { mutableStateOf(CaptureTarget.BASE_PHOTO.name) }
    var pendingCategoryName by rememberSaveable { mutableStateOf(WardrobeCategory.TOP.name) }

    val cameraLauncher = rememberLauncherForActivityResult(WardrobeCameraContract()) { ok ->
        val temp = pendingCapturePath?.let { File(it) }
        pendingCapturePath = null
        if (ok && temp != null && temp.exists()) {
            val target = runCatching { CaptureTarget.valueOf(pendingTargetName) }
                .getOrDefault(CaptureTarget.BASE_PHOTO)
            val category = runCatching { WardrobeCategory.valueOf(pendingCategoryName) }
                .getOrDefault(WardrobeCategory.TOP)
            scope.launch {
                if (target == CaptureTarget.BASE_PHOTO) {
                    val dest = File(stylingDir(context), "base.jpg")
                    val bmp = withContext(Dispatchers.IO) { saveDownsampledJpeg(temp, dest, 1080) }
                    temp.delete()
                    if (bmp != null) {
                        baseBitmap = bmp
                        basePath = dest.absolutePath
                        status = "Base photo saved offline."
                    } else {
                        status = "Could not process captured base photo."
                    }
                } else {
                    val item = withContext(Dispatchers.IO) { repo.addFromFile(temp, category) }
                    temp.delete()
                    if (item != null) {
                        status = "${category.label} added to closet."
                        refreshWardrobe()
                        selectedItemId = item.id
                    } else {
                        status = "Could not save captured outfit."
                    }
                }
            }
        } else {
            temp?.delete()
            status = "Camera capture cancelled."
        }
    }

    fun launchCameraForPending() {
        val dir = File(context.filesDir, "captures").apply { mkdirs() }
        val temp = File(dir, "tmp_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", temp)
        pendingCapturePath = temp.absolutePath
        try {
            cameraLauncher.launch(uri)
        } catch (_: Exception) {
            temp.delete()
            pendingCapturePath = null
            status = "No camera app available on this device."
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCameraForPending()
        else status = "Camera permission denied — use Gallery instead."
    }

    fun requestCameraForPending() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCameraForPending()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val target = runCatching { CaptureTarget.valueOf(pendingTargetName) }.getOrDefault(CaptureTarget.BASE_PHOTO)
            val category = runCatching { WardrobeCategory.valueOf(pendingCategoryName) }.getOrDefault(WardrobeCategory.TOP)
            scope.launch {
                if (target == CaptureTarget.BASE_PHOTO) {
                    val dest = File(stylingDir(context), "base.jpg")
                    val bmp = withContext(Dispatchers.IO) { saveUriToDownsampledJpeg(context, uri, dest, 1080) }
                    if (bmp != null) {
                        baseBitmap = bmp
                        basePath = dest.absolutePath
                        status = "Base photo saved offline."
                    } else {
                        status = "Could not read selected base photo."
                    }
                } else {
                    val item = withContext(Dispatchers.IO) { repo.addFromUri(uri, category) }
                    if (item != null) {
                        status = "${category.label} added to closet."
                        refreshWardrobe()
                        selectedItemId = item.id
                    } else {
                        status = "Could not save selected outfit."
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshWardrobe()
        if (basePath == null) {
            val savedBase = withContext(Dispatchers.IO) {
                File(stylingDir(context), "base.jpg").takeIf { it.exists() }?.absolutePath
            }
            if (savedBase != null) basePath = savedBase
        }
    }

    LaunchedEffect(basePath) {
        val p = basePath
        baseBitmap = if (p == null) null else withContext(Dispatchers.IO) {
            decodeSampledFile(File(p), 1080)
        }
    }

    LaunchedEffect(selectedItem?.id, selectedItem?.filename) {
        val item = selectedItem
        outfitBitmap = if (item == null) null else withContext(Dispatchers.IO) {
            decodeSampledFile(repo.imageFile(item.filename), 1080)
        }
    }

    pendingDeleteItem?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("Remove from closet?") },
            text = { Text("Delete this saved ${target.category.label.lowercase()} item from your device?") },
            confirmButton = {
                TextButton(onClick = {
                    val itemToDelete = target
                    pendingDeleteItem = null
                    scope.launch {
                        val updated = repo.delete(itemToDelete)
                        if (updated == null) {
                            status = "Closet index is corrupted — nothing was deleted."
                        } else {
                            items = updated
                            thumbnails = thumbnails - itemToDelete.id
                            if (selectedItemId == itemToDelete.id) {
                                selectedItemId = updated.firstOrNull()?.id
                            }
                        }
                    }
                }) { Text("Delete", color = Color(0xFFF87171)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            HudPillLocal(text = "<- Home", selected = false, onClick = onBackHome)
            Text(
                text = "Styling & Wardrobe",
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFFFFD27D).copy(alpha = 0.18f),
                border = BorderStroke(1.dp, Color(0xFFFFD27D))
            ) {
                Text(
                    text = audienceTrack.label,
                    color = Color(0xFFFFD27D),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, Color(0xFF334155))
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("Your Base Photo", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = {
                            pendingTargetName = CaptureTarget.BASE_PHOTO.name
                            pendingCategoryName = captureCategoryName
                            requestCameraForPending()
                        }) { Text("Snap Base", fontSize = 12.sp) }
                        Button(onClick = {
                            pendingTargetName = CaptureTarget.BASE_PHOTO.name
                            pendingCategoryName = captureCategoryName
                            galleryLauncher.launch("image/*")
                        }) { Text("Pick Base", fontSize = 12.sp) }
                    }
                    status?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = Color(0xFF38BDF8), fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, Color(0xFF334155))
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("Snap & Closet Storage (Offline)", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Tag category", color = Color(0xFF94A3B8), fontSize = 11.sp)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WardrobeCategory.values().forEach { cat ->
                            HudPillLocal(
                                text = cat.label,
                                selected = cat == captureCategory,
                                onClick = { captureCategoryName = cat.name }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = {
                            pendingTargetName = CaptureTarget.WARDROBE.name
                            pendingCategoryName = captureCategoryName
                            requestCameraForPending()
                        }) { Text("Snap Outfit", fontSize = 12.sp) }
                        Button(onClick = {
                            pendingTargetName = CaptureTarget.WARDROBE.name
                            pendingCategoryName = captureCategoryName
                            galleryLauncher.launch("image/*")
                        }) { Text("Pick Outfit", fontSize = 12.sp) }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Saved Closet (${items.size})", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
            if (items.isEmpty()) {
                Text(
                    "No outfits saved yet — snap an outfit or pick from gallery to start your offline closet.",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                items.forEach { item ->
                    val thumb = thumbnails[item.id]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (item.id == selectedItemId) Color(0xFF0EA5E9).copy(alpha = 0.16f) else Color(0x22FFFFFF))
                            .clickable { selectedItemId = item.id }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1E293B)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (thumb != null) {
                                Image(bitmap = thumb.asImageBitmap(), contentDescription = item.category.label, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            } else {
                                Text("No img", color = Color(0xFF94A3B8), fontSize = 9.sp)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.category.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(14.dp).clip(RoundedCornerShape(50)).background(Color(item.dominantColor)))
                                Spacer(Modifier.width(6.dp))
                                Text("#${Integer.toHexString(item.dominantColor and 0xFFFFFF).uppercase()}", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                            }
                        }
                        TextButton(onClick = { pendingDeleteItem = item }) {
                            Text("Delete", color = Color(0xFFF87171), fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("Virtual Try-On & Comparison", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TryOnMode.values().forEach { m ->
                    HudPillLocal(text = m.label, selected = m == tryOnMode, onClick = { tryOnModeName = m.name })
                }
            }
            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0F172A))
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(16.dp))
            ) {
                val base = baseBitmap
                val outfit = outfitBitmap
                when {
                    base == null && outfit == null -> {
                        Column(
                            modifier = Modifier.align(Alignment.Center).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Try-On Preview", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Add a base photo and select a saved outfit to compare or overlay.",
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    base != null && outfit == null -> {
                        Image(bitmap = base.asImageBitmap(), contentDescription = "Base photo", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    base == null && outfit != null -> {
                        Image(bitmap = outfit.asImageBitmap(), contentDescription = "Selected outfit", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    else -> {
                        if (tryOnMode == TryOnMode.COMPARE) {
                            val split = splitFraction.coerceIn(0.1f, 0.9f)
                            Row(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(split).fillMaxSize().clipToBounds()) {
                                    Image(bitmap = base!!.asImageBitmap(), contentDescription = "Base half", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                }
                                Box(Modifier.weight(1f - split).fillMaxSize().clipToBounds()) {
                                    Image(bitmap = outfit!!.asImageBitmap(), contentDescription = "Outfit half", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                }
                            }
                        } else {
                            Image(bitmap = base!!.asImageBitmap(), contentDescription = "Base photo", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Image(bitmap = outfit!!.asImageBitmap(), contentDescription = "Outfit overlay", modifier = Modifier.fillMaxSize().alpha(overlayOpacity.coerceIn(0f, 1f)), contentScale = ContentScale.Crop)
                        }
                    }
                }
            }

            if (tryOnMode == TryOnMode.COMPARE) {
                Text("Split position: ${(splitFraction * 100).toInt()}%", color = Color(0xFFCBD5E1), fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                Slider(value = splitFraction, onValueChange = { splitFraction = it.coerceIn(0.1f, 0.9f) }, valueRange = 0.1f..0.9f)
            } else {
                Text("Outfit opacity: ${(overlayOpacity * 100).toInt()}%", color = Color(0xFFCBD5E1), fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                Slider(value = overlayOpacity, onValueChange = { overlayOpacity = it.coerceIn(0f, 1f) }, valueRange = 0f..1f)
            }

            Spacer(Modifier.height(14.dp))
            Text("Color Matcher & Harmony", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            val current = selectedItem
            if (current == null) {
                Text("Select a saved outfit to see dominant color and palette harmony.", color = Color(0xFF94A3B8), fontSize = 12.sp)
            } else {
                val hsl = remember(current.dominantColor) { dominantToHsl(current.dominantColor) }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, Color(0xFF334155))
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Color(current.dominantColor)))
                            Spacer(Modifier.width(8.dp))
                            Text("Dominant: #${Integer.toHexString(current.dominantColor and 0xFFFFFF).uppercase()}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PaletteSwatch("Complement", hsvColor(hsl.hue + 180f, hsl.saturation, hsl.value))
                            PaletteSwatch("Analogous +", hsvColor(hsl.hue + 30f, hsl.saturation * 0.9f, hsl.value))
                            PaletteSwatch("Analogous -", hsvColor(hsl.hue - 30f, hsl.saturation * 0.9f, hsl.value))
                            PaletteSwatch("Neutral", hsvColor(hsl.hue, hsl.saturation * 0.25f, if (hsl.value > 0.7f) 0.45f else 0.78f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Skin-Tone Harmony", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkinTone.values().forEach { tone ->
                    HudPillLocal(text = tone.label, selected = tone == skinTone, onClick = { skinToneName = tone.name })
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(skinTone.advice, color = Color(0xFFCBD5E1), fontSize = 12.sp, lineHeight = 16.sp)
            Text("Suggested contrast: ${skinTone.contrast}", color = Color(0xFFFFD27D), fontSize = 11.sp, fontWeight = FontWeight.Medium)

            Spacer(Modifier.height(14.dp))
            Text("Online Store Search", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = storeQuery,
                onValueChange = { storeQuery = it },
                label = { Text("Search item (e.g. linen shirt)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            listOf(
                "Superbalist" to "https://www.superbalist.com/search?q=",
                "Bash" to "https://www.bash.com/catalogsearch/result/?q=",
                "Takealot" to "https://www.takealot.com/all?q=",
                "Zara" to "https://www.zara.com/za/en/search?searchTerm=",
                "H&M" to "https://www2.hm.com/en_za/search-results.html?q="
            ).forEach { (name, baseUrl) ->
                StoreLinkCard(
                    label = name,
                    subtitle = "Search \u201C${storeQuery.ifBlank { "outfit" }}\u201D",
                    onClick = { openExternalUrl(context, baseUrl + Uri.encode(storeQuery.ifBlank { "outfit" })) }
                )
                Spacer(Modifier.height(6.dp))
            }
            Spacer(Modifier.height(16.dp))
        }

        Surface(modifier = Modifier.fillMaxWidth(), color = Color(0xFF0F172A), tonalElevation = 2.dp) {
            Text(
                text = STYLING_DISCLAIMER,
                color = Color(0xFF94A3B8),
                fontSize = 10.sp,
                lineHeight = 13.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun PaletteSwatch(label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(color).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(8.dp)))
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color(0xFFCBD5E1), fontSize = 10.sp)
    }
}

@Composable
private fun StoreLinkCard(label: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x22FFFFFF))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 12.sp)
            Text(subtitle, color = Color(0xFF94A3B8), fontSize = 10.sp)
        }
        Spacer(Modifier.width(8.dp))
        Text("Open ↗", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HudPillLocal(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color(0xFF0EA5E9) else Color(0xCC1E293B))
            .border(1.dp, if (selected) Color(0xFF38BDF8) else Color(0xFF475569), RoundedCornerShape(50))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

private fun openExternalUrl(context: Context, url: String) {
    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: ActivityNotFoundException) {} catch (_: Exception) {}
}

private fun saveUriToDownsampledJpeg(context: Context, uri: Uri, dest: File, maxEdge: Int): Bitmap? {
    val captures = File(context.filesDir, "captures").apply { mkdirs() }
    val temp = File(captures, "pick_${UUID.randomUUID()}.tmp")
    val copied = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }; true
        } ?: false
    }.getOrDefault(false)
    if (!copied) { temp.delete(); return null }
    val bmp = saveDownsampledJpeg(temp, dest, maxEdge)
    temp.delete()
    return bmp
}

private fun saveDownsampledJpeg(source: File, dest: File, maxEdge: Int): Bitmap? {
    val bmp = decodeSampledFile(source, maxEdge) ?: return null
    dest.parentFile?.mkdirs()
    val ok = runCatching { dest.outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 88, out) } }.getOrDefault(false)
    if (!ok) { dest.delete(); return null }
    return bmp
}

private fun decodeSampledFile(file: File, maxEdge: Int): Bitmap? {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
    while (maxDim / sample > maxEdge) sample *= 2
    val decoded = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val orientation = runCatching { ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val degrees = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) return decoded
    return runCatching {
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        rotated
    }.getOrDefault(decoded)
}
