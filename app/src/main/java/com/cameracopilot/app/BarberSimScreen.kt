@file:OptIn(ExperimentalMaterial3Api::class)

package com.cameracopilot.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BarberSimScreen(
    activeBeardAsset: String = "models/beard_faded_boxed.glb",
    onBackToLiveAr: () -> Unit,
    onApplyStyle: (String) -> Unit = {}
) {
    val beardPresets = listOf(
        "Stubble" to "models/beard_stubble.glb",
        "Full Box" to "models/beard_full.glb",
        "Goatee" to "models/beard_goatee.glb",
        "Faded Boxed" to "models/beard_faded_boxed.glb"
    )
    var selectedName by remember {
        mutableStateOf(beardPresets.firstOrNull { it.second == activeBeardAsset }?.first ?: "Faded Boxed")
    }
    var yawDeg by remember { mutableStateOf(0f) }
    var showFadeZones by remember { mutableStateOf(true) }

    val angleLabel = when {
        abs(yawDeg) <= 30f -> "Front View (${yawDeg.toInt()}°)"
        yawDeg in 31f..135f -> "Right Profile (+${yawDeg.toInt()}°)"
        yawDeg in -135f..-31f -> "Left Profile (${yawDeg.toInt()}°)"
        else -> "Back / Nape (${yawDeg.toInt()}°)"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1120))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("360° AR Beard & Fade Studio", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Drag left/right to orbit • $angleLabel", color = Color(0xFF94A3B8), fontSize = 12.sp)
            }
            TextButton(onClick = onBackToLiveAr) {
                Text("Close", color = Color(0xFF38BDF8))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color(0xFF111827), RoundedCornerShape(20.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        var next = yawDeg + dragAmount.x * 0.65f
                        if (next > 180f) next -= 360f
                        if (next < -180f) next += 360f
                        yawDeg = next
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val headW = size.width * 0.44f
                val headH = size.height * 0.56f
                val rad = Math.toRadians(yawDeg.toDouble())
                val sinY = sin(rad).toFloat()
                val cosY = cos(rad).toFloat()

                // Head-volume silhouette
                drawOval(
                    color = Color(0xFF1E293B),
                    topLeft = Offset(cx - headW / 2f, cy - headH / 2f),
                    size = Size(headW, headH)
                )
                drawOval(
                    color = Color(0xFF475569),
                    topLeft = Offset(cx - headW / 2f, cy - headH / 2f),
                    size = Size(headW, headH),
                    style = Stroke(width = 3f)
                )

                // Color-coded fade guard bands wrapping 360 degrees
                if (showFadeZones) {
                    val bandColors = listOf(
                        Color(0xFFA78BFA), // #3 Crown
                        Color(0xFFF97316), // #2 Bulk
                        Color(0xFFFBBF24), // #1 Mid
                        Color(0xFF34D399), // #0.5 Low
                        Color(0xFF38BDF8)  // #0 Trimmer edge
                    )
                    bandColors.forEachIndexed { idx, col ->
                        val yBand = cy - headH * 0.34f + idx * (headH * 0.11f)
                        val curveOffset = cosY * 18f
                        val path = Path().apply {
                            moveTo(cx - headW * 0.49f, yBand)
                            quadraticBezierTo(cx + sinY * 26f, yBand + curveOffset, cx + headW * 0.49f, yBand)
                        }
                        drawPath(
                            path = path,
                            color = col.copy(alpha = 0.85f),
                            style = Stroke(
                                width = 7f,
                                pathEffect = if (idx == 4) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null
                            )
                        )
                    }
                }

                // Beard overlay clipped cleanly when orbiting past +-105 degrees (head-volume occlusion)
                if (cosY > -0.25f) {
                    val visibility = ((cosY + 0.25f) / 1.25f).coerceIn(0f, 1f)
                    val shiftX = sinY * (headW * 0.34f)
                    val beardW = when (selectedName) {
                        "Goatee" -> headW * 0.36f
                        "Stubble" -> headW * 0.72f
                        else -> headW * 0.78f
                    } * (0.65f + 0.35f * visibility)
                    val beardH = when (selectedName) {
                        "Stubble" -> headH * 0.28f
                        "Goatee" -> headH * 0.30f
                        "Full Box" -> headH * 0.38f
                        else -> headH * 0.34f
                    }
                    val beardTop = cy + headH * 0.08f
                    val beardAlpha = if (selectedName == "Stubble") 0.38f else 0.72f

                    drawOval(
                        color = Color(0xFF0F172A).copy(alpha = beardAlpha * visibility),
                        topLeft = Offset(cx + shiftX - beardW / 2f, beardTop),
                        size = Size(beardW, beardH)
                    )
                    // Cheek/jaw trim outline (green keep, cyan trim edge)
                    drawOval(
                        color = Color(0xFF34D399).copy(alpha = visibility),
                        topLeft = Offset(cx + shiftX - beardW / 2f, beardTop),
                        size = Size(beardW, beardH),
                        style = Stroke(width = 4f)
                    )
                    // Neckline shave boundary
                    drawLine(
                        color = Color(0xFFF43F5E).copy(alpha = visibility),
                        start = Offset(cx + shiftX - beardW * 0.48f, beardTop + beardH + 14f),
                        end = Offset(cx + shiftX + beardW * 0.48f, beardTop + beardH + 14f),
                        strokeWidth = 4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                    )
                }
            }

            // Legend overlay
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .background(Color(0xAA020617), RoundedCornerShape(10.dp))
                    .padding(8.dp)
            ) {
                Text("Guard Progression", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                GuidedInterventionEngine.defaultFadeBands.forEach { band ->
                    Text(
                        "${band.guardLabel} • ${band.zoneName}",
                        color = Color(band.colorHex),
                        fontSize = 10.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            beardPresets.forEach { (label, _) ->
                FilterChip(
                    selected = selectedName == label,
                    onClick = { selectedName = label },
                    label = { Text(label) }
                )
            }
            FilterChip(
                selected = showFadeZones,
                onClick = { showFadeZones = !showFadeZones },
                label = { Text(if (showFadeZones) "Fade Bands: ON" else "Fade Bands: OFF") }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { yawDeg = 0f },
                modifier = Modifier.weight(1f)
            ) {
                Text("Reset 0°", color = Color.White)
            }
            Button(
                onClick = {
                    onApplyStyle(selectedName)
                    onBackToLiveAr()
                },
                modifier = Modifier.weight(1.4f)
            ) {
                Text("Snap to Live Trim Guide")
            }
        }
    }
}
