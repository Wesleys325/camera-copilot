package com.cameracopilot.app

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.zIndex
import android.graphics.Bitmap
import android.content.ContentValues
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

data class GuideAdjustments(
    val beardThickness: Float = 1.0f,
    val cheekHeight: Float = 0.0f,
    val hairlineWidth: Float = 1.0f
)

@Composable
fun ApiKeyDialog(
    initialKey: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var keyText by remember { mutableStateOf(initialKey) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gemini / Vertex AI Key") },
        text = {
            Column {
                Text(
                    "Paste your AQ... (Vertex Express) or AIza... (AI Studio) key. Stored locally on this phone only.",
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = keyText,
                    onValueChange = { keyText = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(keyText.trim()) }) {
                Text("Save Key")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun GuideSlidersCard(
    adjustments: GuideAdjustments,
    onChange: (GuideAdjustments) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xCC11161C),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("Live Outline Sizing", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Spacer(Modifier.height(4.dp))
            Text("Beard Size: ${(adjustments.beardThickness * 100).toInt()}%", color = Color(0xFF9CE8D8), fontSize = 11.sp)
            Slider(
                value = adjustments.beardThickness,
                onValueChange = { onChange(adjustments.beardThickness.let { _ -> adjustments.copy(beardThickness = it) }) },
                valueRange = 0.7f..1.4f
            )
            Text("Cheek Line Offset: ${(adjustments.cheekHeight * 100).toInt()}%", color = Color(0xFF9CE8D8), fontSize = 11.sp)
            Slider(
                value = adjustments.cheekHeight,
                onValueChange = { onChange(adjustments.copy(cheekHeight = it)) },
                valueRange = -0.15f..0.15f
            )
            Text("Hairline Width: ${(adjustments.hairlineWidth * 100).toInt()}%", color = Color(0xFF9CE8D8), fontSize = 11.sp)
            Slider(
                value = adjustments.hairlineWidth,
                onValueChange = { onChange(adjustments.copy(hairlineWidth = it)) },
                valueRange = 0.8f..1.15f
            )
        }
    }
}

@Composable
fun CoPilotResultOverlay(
    isLoading: Boolean,
    loadingLabel: String,
    originalBitmap: Bitmap?,
    previewResult: StylePreviewResult?,
    coachResult: BarberCoachResult?,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var showBefore by remember { mutableStateOf(false) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }

    DisposableEffect(Unit) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.US
            }
        }
        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
            .background(Color(0xD90A0D12))
            .safeDrawingPadding()
            .clickable(enabled = false) {}
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Color(0xFF141B24),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (previewResult != null) "Client Style Preview" else "Barber Coach & Critique",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    TextButton(onClick = {
                        tts?.stop()
                        onClose()
                    }) {
                        Text("Close", color = Color(0xFFFF8A80))
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (isLoading) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Color(0xFF00E5A0))
                        Spacer(Modifier.height(12.dp))
                        Text(loadingLabel, color = Color(0xFFD0DAE5), fontSize = 13.sp)
                    }
                } else if (previewResult != null) {
                    if (previewResult.error != null) {
                        Text(previewResult.error, color = Color(0xFFFF8A80), fontSize = 13.sp)
                    } else {
                        val shown = if (showBefore) originalBitmap else previewResult.previewBitmap
                        if (shown != null) {
                            Image(
                                bitmap = shown.asImageBitmap(),
                                contentDescription = "Style Preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(380.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showBefore = !showBefore },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (showBefore) "Show After" else "Show Before")
                                }
                                Button(
                                    onClick = {
                                        val ok = saveBitmapToGallery(context, previewResult.previewBitmap!!)
                                        Toast.makeText(
                                            context,
                                            if (ok) "Saved to Pictures/CameraCoPilot" else "Save failed",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Save Photo")
                                }
                            }
                        }
                        if (previewResult.note.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(previewResult.note, color = Color(0xFFB8C7D9), fontSize = 12.sp)
                        }
                    }
                } else if (coachResult != null) {
                    if (coachResult.error != null) {
                        Text(coachResult.error, color = Color(0xFFFF8A80), fontSize = 13.sp)
                    } else {
                        if (coachResult.summary.isNotBlank()) {
                            Text("Game Plan", color = Color(0xFF00E5A0), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(coachResult.summary, color = Color.White, fontSize = 13.sp)
                            Spacer(Modifier.height(10.dp))
                        }
                        if (coachResult.critique.isNotBlank()) {
                            Text("Live Critique", color = Color(0xFFFFCA28), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(coachResult.critique, color = Color(0xFFE6EDF5), fontSize = 13.sp)
                            Spacer(Modifier.height(12.dp))
                        }
                        coachResult.steps.forEach { step ->
                            Surface(
                                color = Color(0xFF1D2733),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Step ${step.stepNumber} • ${step.zone}",
                                            color = Color(0xFF00E5A0),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            "Speak",
                                            color = Color(0xFF64B5F6),
                                            fontSize = 12.sp,
                                            modifier = Modifier.clickable {
                                                val line = "Step ${step.stepNumber}, ${step.zone}. Use ${step.guardSize}, lever ${step.lever}. ${step.action}"
                                                tts?.speak(line, TextToSpeech.QUEUE_FLUSH, null, "step_${step.stepNumber}")
                                            }
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        "Guard: ${step.guardSize}   |   Lever: ${step.lever}",
                                        color = Color(0xFFFFD54F),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(step.action, color = Color.White, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


private fun saveBitmapToGallery(context: android.content.Context, bitmap: Bitmap): Boolean {
    return try {
        val filename = "CoPilot_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/CameraCoPilot")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        context.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        true
    } catch (_: Exception) {
        false
    }
}
