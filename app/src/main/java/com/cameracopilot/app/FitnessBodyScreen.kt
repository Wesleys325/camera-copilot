package com.cameracopilot.app

import android.Manifest
import android.app.Activity
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.core.content.*
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

private const val WELLNESS_DISCLAIMER =
    "AI previews and recommendations are for visual & general wellness guidance only. AI can make mistakes."
private const val FITNESS_PREFS = "camera_copilot_fitness_prefs"

private enum class FitnessGoal(val label: String, val subtitle: String) {
    LEAN_TONE("Lean / Tone", "Fat loss + definition"),
    ATHLETIC("Athletic", "Speed, core & conditioning"),
    MUSCLE_BULK("Muscle / Bulk", "Hypertrophy + strength"),
    POSTURE_MOBILITY("Posture & Mobility", "Alignment + joint health")
}

private data class DayPlan(val day: String, val focus: String, val exercises: List<String>)

private data class TrainingPlan(
    val weeklySplit: List<DayPlan>,
    val proteinMinG: Int,
    val proteinMaxG: Int,
    val waterLitres: Float,
    val postureCues: List<String>
)

private fun day(name: String, focus: String, vararg exercises: String) =
    DayPlan(name, focus, exercises.toList())

private fun buildPlan(goal: FitnessGoal, track: UserTrack, weightKg: Float): TrainingPlan {
    val split: List<DayPlan> = when (goal) {
        FitnessGoal.LEAN_TONE -> listOf(
            day("Mon", "Lower + Core Circuit", "Goblet squat 3x12", "Romanian deadlift 3x10", "Plank 3x40s", "Brisk incline walk 15m"),
            day("Tue", "Upper Push / Pull", "Push-up 3x12", "DB row 3x12", "Shoulder press 3x10", "Band pull-apart 3x15"),
            day("Wed", "Active Recovery", "30m zone-2 walk", "Hip flexor stretch 2x45s", "Thoracic openers 2x10"),
            day("Thu", "Full-Body Intervals", "Kettlebell swing 4x15", "Step-up 3x12/leg", "Mountain climber 4x30s"),
            day("Fri", "Lower + Core", "Reverse lunge 3x10/leg", "Hip thrust 3x12", "Side plank 3x30s/side"),
            day("Sat", "Mobility & Walk", "45m easy walk", "Full-body mobility flow 10m"),
            day("Sun", "Rest / Sleep Focus", "7–9h sleep target", "Light stretching 10m")
        )
        FitnessGoal.ATHLETIC -> listOf(
            day("Mon", "Sprint & Power", "Dynamic warm-up 10m", "Short sprints 6x20m", "Box jump 3x5", "Anti-rotation core 3x10/side"),
            day("Tue", "Upper Strength", "Pull-up / pulldown 4x8", "Push-up 3x12", "DB row 3x10", "Face pull 3x15"),
            day("Wed", "Tempo Conditioning", "20m tempo run", "Agility ladder 4 sets", "Calf raises 3x15"),
            day("Thu", "Lower Strength + Plyo", "Squat 4x6", "Broad jump 3x5", "Nordic / hamstring curl 3x8", "Hanging knee raise 3x12"),
            day("Fri", "Core & Mobility", "Dead bug 3x10", "Hollow hold 3x30s", "Hip & ankle mobility 10m"),
            day("Sat", "Long Zone-2", "40m easy run/cycle", "Post-run stretch 10m"),
            day("Sun", "Rest / Recovery", "Legs-up wall 5m", "Sleep 8h+")
        )

        FitnessGoal.MUSCLE_BULK -> listOf(
            day("Mon", "Push", "Bench press 4x6-8", "Incline DB press 3x8-10", "Lateral raise 3x12", "Triceps dip 3x10"),
            day("Tue", "Pull", "Deadlift 4x5", "Pull-up / lat pulldown 4x8", "Chest-supported row 3x10", "Face pull 3x15"),
            day("Wed", "Rest / Walk", "25m easy walk", "Hip mobility 10m"),
            day("Thu", "Legs", "Squat 4x6-8", "Romanian deadlift 3x10", "Walking lunge 3x10/leg", "Standing calf 4x12"),
            day("Fri", "Upper Hypertrophy", "Overhead press 4x8", "Incline fly 3x12", "Seated row 3x10", "Curl 3x12"),
            day("Sat", "Posterior Chain + Core", "Hip thrust 4x8", "Back extension 3x12", "Hanging leg raise 3x12"),
            day("Sun", "Rest", "Full rest", "Protein & sleep targets")
        )
        FitnessGoal.POSTURE_MOBILITY -> listOf(
            day("Mon", "Upper Posture Reset", "Chin tuck 3x10", "Wall slide 3x10", "Doorway pec stretch 2x45s", "Band external rotation 3x15"),
            day("Tue", "Hip & Spine Mobility", "90/90 hip switches 3x10", "Cat-cow 3x10", "Glute bridge 3x12", "Dead bug 3x10"),
            day("Wed", "Walk + Breath", "30m easy walk", "Box breathing 5m"),
            day("Thu", "Lower Alignment", "Tempo squat 3x10", "Step-up 3x10/leg", "Calf stretch 2x45s", "Side-lying hip abduction 3x12"),
            day("Fri", "Thoracic + Shoulder", "Thread-the-needle 3x10/side", "Scapular retraction 3x12", "Band pull-apart 3x15"),
            day("Sat", "Full-Body Flow", "15m mobility flow", "20m easy walk"),
            day("Sun", "Rest / Recovery", "Gentle stretch 10m", "Hydration check")
        )
    }

    val (pMin, pMax) = when (goal) {
        FitnessGoal.LEAN_TONE -> 1.8f to 2.2f
        FitnessGoal.ATHLETIC -> 1.6f to 2.0f
        FitnessGoal.MUSCLE_BULK -> 1.8f to 2.4f
        FitnessGoal.POSTURE_MOBILITY -> 1.4f to 1.8f
    }

    val proteinMin = (weightKg * pMin).toInt()
    val proteinMax = (weightKg * pMax).toInt()
    val water = ((weightKg * 0.033f * 10f).toInt() / 10f)

    val audienceCues = when (track) {
        UserTrack.MEN -> listOf(
            "Stand tall: ears over shoulders, ribs stacked over pelvis.",
            "Keep pelvis neutral and brace lightly before every set.",
            "Use the grid to spot shoulder tilt before loading weight."
        )
        UserTrack.WOMEN -> listOf(
            "Open the chest, soften shoulders back and down.",
            "Keep pelvis neutral over mid-foot in squats and hinges.",
            "Brace core before each rep; exhale on effort."
        )
        UserTrack.ALL -> listOf(
            "Screen alignment on the 9:16 grid before programming.",
            "Note shoulder line and hip level as baseline posture cues.",
            "Keep cue language neutral, supportive and non-diagnostic."
        )
    }

    val goalCue = when (goal) {
        FitnessGoal.LEAN_TONE -> "Pair training with consistent daily steps and protein target."
        FitnessGoal.ATHLETIC -> "Prioritise movement quality and recovery between high-intensity days."
        FitnessGoal.MUSCLE_BULK -> "Progress load slowly; keep rest 90-150s on main lifts."
        FitnessGoal.POSTURE_MOBILITY -> "Move daily; consistency beats intensity for posture change."
    }

    return TrainingPlan(split, proteinMin, proteinMax, water, audienceCues + goalCue)
}

private class FitnessCameraContract : ActivityResultContract<Uri, Boolean>() {
    override fun createIntent(context: Context, input: Uri): Intent {
        return Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, input)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("output", input)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Boolean = resultCode == Activity.RESULT_OK
}

@Composable
fun FitnessBodyScreen(
    audienceTrack: UserTrack,
    onBackHome: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.applicationContext.getSharedPreferences(FITNESS_PREFS, Context.MODE_PRIVATE) }

    var goalName by rememberSaveable(audienceTrack.name) {
        mutableStateOf(
            prefs.getString("lastGoal_${audienceTrack.name}", FitnessGoal.ATHLETIC.name)
                ?: FitnessGoal.ATHLETIC.name
        )
    }
    val goal = remember(goalName) {
        runCatching { FitnessGoal.valueOf(goalName) }.getOrDefault(FitnessGoal.ATHLETIC)
    }
    var weightKg by rememberSaveable { mutableStateOf(70f) }
    var scanPath by rememberSaveable { mutableStateOf<String?>(null) }
    var scanBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showGrid by rememberSaveable { mutableStateOf(true) }
    var status by remember { mutableStateOf<String?>(null) }
    var pendingCapturePath by rememberSaveable { mutableStateOf<String?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(FitnessCameraContract()) { ok ->
        val temp = pendingCapturePath?.let { File(it) }
        pendingCapturePath = null
        if (ok && temp != null && temp.exists()) {
            scope.launch {
                val dest = File(fitnessDir(context), "scan_${UUID.randomUUID()}.jpg")
                val bmp = withContext(Dispatchers.IO) { saveDownsampledJpeg(temp, dest, 1080) }
                temp.delete()
                if (bmp != null) {
                    scanBitmap = bmp
                    scanPath = dest.absolutePath
                    status = "Full-body scan saved offline."
                } else {
                    status = "Could not process captured photo."
                }
            }
        } else {
            temp?.delete()
            status = "Camera capture cancelled."
        }
    }

    fun launchCamera() {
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
        if (granted) launchCamera() else status = "Camera permission denied — use Gallery instead."
    }

    fun requestCamera() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val dest = File(fitnessDir(context), "scan_${UUID.randomUUID()}.jpg")
                val bmp = withContext(Dispatchers.IO) { saveUriToDownsampledJpeg(context, uri, dest, 1080) }
                if (bmp != null) {
                    scanBitmap = bmp
                    scanPath = dest.absolutePath
                    status = "Gallery photo loaded offline."
                } else {
                    dest.delete()
                    status = "Could not read selected photo."
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (scanPath == null) {
            val latest = withContext(Dispatchers.IO) {
                fitnessDir(context)
                    .listFiles { f -> f.isFile && f.name.startsWith("scan_") && f.extension.equals("jpg", ignoreCase = true) }
                    ?.maxByOrNull { it.lastModified() }
                    ?.absolutePath
            }
            if (latest != null) scanPath = latest
        }
    }

    LaunchedEffect(scanPath) {
        val p = scanPath
        scanBitmap = if (p == null) null else withContext(Dispatchers.IO) {
            decodeSampledFile(File(p), 1080)
        }
    }

    val plan = remember(goal, audienceTrack, weightKg) { buildPlan(goal, audienceTrack, weightKg) }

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
                text = "Fitness & Body",
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF0EA5E9).copy(alpha = 0.18f),
                border = BorderStroke(1.dp, Color(0xFF38BDF8))
            ) {
                Text(
                    text = audienceTrack.label,
                    color = Color(0xFF38BDF8),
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
                    Text(
                        "Full-Body Scan & Posture Guide",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(9f / 16f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0F172A))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
                    ) {
                        val bmp = scanBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Full-body scan",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Column(
                                modifier = Modifier.align(Alignment.Center).padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("No scan yet", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Capture a full-body photo or pick from gallery to view posture guides.",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        if (showGrid) PostureGridOverlay(Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(onClick = { requestCamera() }) { Text("Camera", fontSize = 12.sp) }
                        Button(onClick = { galleryLauncher.launch("image/*") }) { Text("Gallery", fontSize = 12.sp) }
                        HudPillLocal(
                            text = if (showGrid) "Grid: ON" else "Grid: OFF",
                            selected = showGrid,
                            onClick = { showGrid = !showGrid }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GuideLegendDot(Color(0xFFFFD27D), "Shoulder line")
                        GuideLegendDot(Color(0xFFFFD27D), "Hip line")
                        GuideLegendDot(Color(0x80FFFFFF), "Center / stance")
                    }
                    status?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = Color(0xFF38BDF8), fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "Goal & Plan Engine (Offline)",
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FitnessGoal.values().forEach { g ->
                    HudPillLocal(
                        text = g.label,
                        selected = g == goal,
                        onClick = {
                            goalName = g.name
                            prefs.edit().putString("lastGoal_${audienceTrack.name}", g.name).apply()
                        }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, Color(0xFF334155))
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(goal.subtitle, color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    Text("Bodyweight reference: ${weightKg.toInt()} kg", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp)
                    Slider(value = weightKg, onValueChange = { weightKg = it.coerceIn(40f, 130f) }, valueRange = 40f..130f)
                    Spacer(Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Protein / day", color = Color(0xFF94A3B8), fontSize = 11.sp)
                            Text("${plan.proteinMinG}-${plan.proteinMaxG} g", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Column {
                            Text("Water / day", color = Color(0xFF94A3B8), fontSize = 11.sp)
                            Text("${plan.waterLitres} L", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Weekly Split", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    plan.weeklySplit.forEach { d ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(d.day, color = Color(0xFFFFD27D), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(38.dp))
                            Column(Modifier.weight(1f)) {
                                Text(d.focus, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 12.sp)
                                Text(d.exercises.joinToString(" · "), color = Color(0xFFCBD5E1), fontSize = 11.sp, lineHeight = 14.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Posture Cues", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    plan.postureCues.forEach { cue ->
                        Text("• $cue", color = Color(0xFFCBD5E1), fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("Supplement & Gear Search", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            listOf(
                "Whey protein" to "https://www.takealot.com/all?q=whey+protein",
                "Creatine monohydrate" to "https://www.takealot.com/all?q=creatine+monohydrate",
                "Resistance bands" to "https://www.takealot.com/all?q=resistance+bands",
                "Foam roller" to "https://www.takealot.com/all?q=foam+roller"
            ).forEach { (label, url) ->
                StoreLinkCard(label = label, subtitle = "Search Takealot") { openExternalUrl(context, url) }
                Spacer(Modifier.height(6.dp))
            }
            Spacer(Modifier.height(16.dp))
        }

        Surface(modifier = Modifier.fillMaxWidth(), color = Color(0xFF0F172A), tonalElevation = 2.dp) {
            Text(
                text = WELLNESS_DISCLAIMER,
                color = Color(0xFF94A3B8),
                fontSize = 10.sp,
                lineHeight = 13.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun PostureGridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val gold = Color(0xFFFFD27D)
        val dim = Color(0x80FFFFFF)
        drawLine(dim, Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 2f)
        drawLine(gold, Offset(w * 0.18f, h * 0.28f), Offset(w * 0.82f, h * 0.28f), strokeWidth = 3f, cap = StrokeCap.Round)
        drawLine(gold, Offset(w * 0.5f, h * 0.28f - 7f), Offset(w * 0.5f, h * 0.28f + 7f), strokeWidth = 2f)
        drawLine(gold, Offset(w * 0.22f, h * 0.58f), Offset(w * 0.78f, h * 0.58f), strokeWidth = 3f, cap = StrokeCap.Round)
        drawLine(dim, Offset(w * 0.33f, h * 0.68f), Offset(w * 0.33f, h * 0.95f), strokeWidth = 2f)
        drawLine(dim, Offset(w * 0.67f, h * 0.68f), Offset(w * 0.67f, h * 0.95f), strokeWidth = 2f)
    }
}

@Composable
private fun GuideLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(14.dp).height(2.dp).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color(0xFF94A3B8), fontSize = 10.sp)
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
        Column {
            Text(label, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 12.sp)
            Text(subtitle, color = Color(0xFF94A3B8), fontSize = 10.sp)
        }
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

private fun fitnessDir(context: Context): File =
    File(context.filesDir, "fitness").apply { mkdirs() }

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
