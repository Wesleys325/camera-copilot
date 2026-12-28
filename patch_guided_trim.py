import os

repo = os.path.expanduser("~/camera-copilot")
pkg_dir = os.path.join(repo, "app/src/main/java/com/cameracopilot/app")
overlay_path = os.path.join(pkg_dir, "GuidedTrimOverlay.kt")
main_path = os.path.join(pkg_dir, "MainActivity.kt")

overlay_kt = '''package com.cameracopilot.app

import android.graphics.PathMeasure
import android.graphics.PointF
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.hypot
import kotlin.math.sin

enum class GrowthLevel(val label: String, val allowed: List<BeardStyle>) {
    CHIN_ONLY("Chin Only", listOf(BeardStyle.GOATEE)),
    JAW_LIGHT("Jaw / Light", listOf(BeardStyle.THIN_JAW, BeardStyle.GOATEE)),
    FULL("Full Growth", listOf(BeardStyle.FULL_BOX, BeardStyle.THIN_JAW, BeardStyle.GOATEE)),
    SHOW_ALL("Show All", BeardStyle.entries)
}

enum class TrimStep(
    val label: String,
    val guard: String,
    val tip: String,
    val upDown: Boolean,
    val isEstimate: Boolean = false
) {
    CHEEK_LINE("Cheek Line", "#0.5 / Razor", "Trim above the line — keep inside stencil", false),
    JAW_TAPER("Jaw Taper", "#1 -> #2", "Up & down flick along the jawline", true),
    NECKLINE_EST("Neckline (Est.)", "#0 Trimmer", "Estimate: drag to 2 fingers above Adam's apple", true, true),
    BROWS("Brows", "#1 / Razor", "Light passes along the outer brow arch", false)
}

@Composable
fun GuidedTrimOverlay(
    frame: FaceOverlayFrame,
    guideMode: GuideMode,
    beardStyle: BeardStyle,
    onBeardStyleChange: (BeardStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val relevantMode = guideMode == GuideMode.BEARD_JAWLINE || guideMode == GuideMode.BROW_ARCH
    if (!relevantMode) return

    var guideActive by remember { mutableStateOf(false) }
    var stencilLocked by remember { mutableStateOf(false) }
    var growthLevel by remember { mutableStateOf(GrowthLevel.SHOW_ALL) }
    var step by remember(guideMode) {
        mutableStateOf(if (guideMode == GuideMode.BROW_ARCH) TrimStep.BROWS else TrimStep.CHEEK_LINE)
    }

    // Landmark-relative vertical offsets (fraction of faceH)
    var cheekOffset by remember { mutableFloatStateOf(0f) }
    var neckOffset by remember { mutableFloatStateOf(0f) }

    // Occlusion / jump safety detector on chin (152)
    var prevChinX by remember { mutableFloatStateOf(-1f) }
    var prevChinY by remember { mutableFloatStateOf(-1f) }
    var trackingUnsteady by remember { mutableStateOf(false) }

    LaunchedEffect(frame) {
        if (!frame.hasFace || frame.points.size < 455) {
            trackingUnsteady = true
            prevChinX = -1f
            prevChinY = -1f
        } else {
            val chin = frame.points[152]
            val top = frame.points[10]
            val faceH = hypot(chin.x - top.x, chin.y - top.y).coerceAtLeast(0.01f)
            if (prevChinX >= 0f) {
                val jump = hypot(chin.x - prevChinX, chin.y - prevChinY)
                trackingUnsteady = jump > faceH * 0.08f
            } else {
                trackingUnsteady = false
            }
            prevChinX = chin.x
            prevChinY = chin.y
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "trimGuide")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pathProgress"
    )
    val bounce by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "clipperBounce"
    )

    val dragModifier = if (guideActive && !stencilLocked && (step == TrimStep.CHEEK_LINE || step == TrimStep.NECKLINE_EST)) {
        Modifier.pointerInput(step, stencilLocked) {
            detectVerticalDragGestures { _, dragAmount ->
                val delta = dragAmount / 600f
                if (step == TrimStep.CHEEK_LINE) {
                    cheekOffset = (cheekOffset + delta).coerceIn(-0.08f, 0.08f)
                } else if (step == TrimStep.NECKLINE_EST) {
                    neckOffset = (neckOffset + delta).coerceIn(-0.06f, 0.12f)
                }
            }
        }
    } else {
        Modifier
    }

    Box(modifier = modifier.fillMaxSize().zIndex(25f).then(dragModifier)) {
        if (guideActive && !trackingUnsteady && frame.hasFace && frame.points.size >= 455) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val scale = maxOf(w / frame.frameWidth.toFloat(), h / frame.frameHeight.toFloat())
                val scaledW = frame.frameWidth * scale
                val scaledH = frame.frameHeight * scale
                val ox = (w - scaledW) / 2f
                val oy = (h - scaledH) / 2f

                fun pt(idx: Int, dyPx: Float = 0f): PointF {
                    val p = frame.points[idx]
                    return PointF(p.x * scaledW + ox, p.y * scaledH + oy + dyPx)
                }

                val foreheadTop = pt(10)
                val chin = pt(152)
                val faceH = hypot(chin.x - foreheadTop.x, chin.y - foreheadTop.y).coerceAtLeast(1f)
                val cheekA = pt(234)
                val cheekB = pt(454)
                val leftCheek = if (cheekA.x <= cheekB.x) cheekA else cheekB
                val rightCheek = if (cheekA.x <= cheekB.x) cheekB else cheekA
                val cheekW = hypot(rightCheek.x - leftCheek.x, rightCheek.y - leftCheek.y).coerceAtLeast(1f)
                val yawRatio = ((pt(1).x - (leftCheek.x + rightCheek.x) * 0.5f) / cheekW).coerceIn(-0.45f, 0.45f)
                val aIsLeft = cheekA.x <= cheekB.x
                val showA = !(if (aIsLeft) yawRatio < -0.14f else yawRatio > 0.14f)

                val pts: List<PointF> = when (step) {
                    TrimStep.CHEEK_LINE -> {
                        val dy = cheekOffset * faceH
                        if (showA) listOf(pt(234, dy), pt(123, dy), pt(205, dy), pt(61, dy))
                        else listOf(pt(454, dy), pt(352, dy), pt(425, dy), pt(291, dy))
                    }
                    TrimStep.JAW_TAPER -> {
                        if (showA) listOf(234, 132, 172, 136, 150, 149, 176, 148, 152).map { pt(it) }
                        else listOf(454, 361, 397, 365, 379, 378, 400, 377, 152).map { pt(it) }
                    }
                    TrimStep.NECKLINE_EST -> {
                        val dy = (0.10f + neckOffset) * faceH
                        listOf(172, 136, 150, 149, 176, 148, 152, 377, 400, 378, 379, 365, 397).map { pt(it, dy) }
                    }
                    TrimStep.BROWS -> {
                        listOf(70, 63, 105, 66, 107).map { pt(it) }
                    }
                }

                if (pts.size >= 2) {
                    val composePath = Path().apply {
                        moveTo(pts[0].x, pts[0].y)
                        for (i in 0 until pts.size - 1) {
                            val a = pts[maxOf(i - 1, 0)]
                            val b = pts[i]
                            val c = pts[i + 1]
                            val d = pts[minOf(i + 2, pts.size - 1)]
                            cubicTo(
                                b.x + (c.x - a.x) / 6f, b.y + (c.y - a.y) / 6f,
                                c.x - (d.x - b.x) / 6f, c.y - (d.y - b.y) / 6f,
                                c.x, c.y
                            )
                        }
                    }

                    val lineColor = if (step.isEstimate) Color(0xFFF59E0B) else Color(0xFF00F0FF)
                    drawPath(
                        path = composePath,
                        color = lineColor.copy(alpha = 0.28f),
                        style = Stroke(width = 16f, cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = composePath,
                        color = lineColor,
                        style = Stroke(
                            width = 5f,
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                        )
                    )

                    // PathMeasure for smooth animated clipper along the curve
                    val pm = PathMeasure(composePath.asAndroidPath(), false)
                    val pos = FloatArray(2)
                    pm.getPosTan(pm.length * progress, pos, null)
                    val dyBounce = if (step.upDown) bounce * 22f else sin(progress * 12f) * 5f
                    val cx = pos[0]
                    val cy = pos[1] + dyBounce

                    rotate(degrees = if (step.upDown) -14f else 0f, pivot = Offset(cx, cy)) {
                        drawRect(
                            color = Color(0xFFE5E7EB),
                            topLeft = Offset(cx - 16f, cy - 10f),
                            size = Size(32f, 11f)
                        )
                        drawRoundRect(
                            color = if (stencilLocked) Color(0xFF10B981) else Color(0xFFFFB300),
                            topLeft = Offset(cx - 13f, cy + 1f),
                            size = Size(26f, 44f),
                            cornerRadius = CornerRadius(9f, 9f)
                        )
                        drawCircle(
                            color = Color(0xFF00F0FF),
                            radius = 3.5f,
                            center = Offset(cx, cy + 18f)
                        )
                    }
                }
            }
        }

        // Top warning or active step instruction pill
        if (guideActive) {
            Surface(
                color = if (trackingUnsteady) Color(0xE6B91C1C) else Color(0xDD0F172A),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    1.dp,
                    if (trackingUnsteady) Color(0xFFFCA5A5)
                    else if (step.isEstimate) Color(0xFFF59E0B)
                    else Color(0xFF00F0FF)
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 124.dp, start = 16.dp, end = 16.dp)
            ) {
                Text(
                    text = if (trackingUnsteady) {
                        "Tracking unsteady — pause & check before cutting"
                    } else {
                        val lockTag = if (stencilLocked) " [LOCKED]" else if (step == TrimStep.CHEEK_LINE || step == TrimStep.NECKLINE_EST) " (Drag up/down)" else ""
                        "${step.label} • ${step.guard}$lockTag — ${step.tip}"
                    },
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        // Compact Growth Filter + Guide + Lock + Next Step bar above bottom dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 178.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (guideMode == GuideMode.BEARD_JAWLINE && guideActive) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GrowthLevel.entries.forEach { gl ->
                        val active = growthLevel == gl
                        Surface(
                            color = if (active) Color(0xE610B981) else Color(0xCC1E293B),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.clickable {
                                growthLevel = gl
                                if (beardStyle !in gl.allowed) {
                                    onBeardStyleChange(gl.allowed.first())
                                }
                            }
                        ) {
                            Text(
                                text = gl.label,
                                color = if (active) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = if (guideActive) Color(0xE600F0FF) else Color(0xCC1E293B),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.clickable { guideActive = !guideActive }
                ) {
                    Text(
                        text = if (guideActive) "Trim Guide: ON" else "Trim Guide: OFF",
                        color = if (guideActive) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }

                if (guideActive) {
                    Surface(
                        color = if (stencilLocked) Color(0xE610B981) else Color(0xCCF59E0B),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable { stencilLocked = !stencilLocked }
                    ) {
                        Text(
                            text = if (stencilLocked) "Locked" else "Lock Stencil",
                            color = Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }

                    Surface(
                        color = Color(0xCC334155),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            val steps = if (guideMode == GuideMode.BROW_ARCH) {
                                listOf(TrimStep.BROWS)
                            } else {
                                listOf(TrimStep.CHEEK_LINE, TrimStep.JAW_TAPER, TrimStep.NECKLINE_EST)
                            }
                            val nextIdx = (steps.indexOf(step) + 1) % steps.size
                            step = steps[nextIdx]
                        }
                    ) {
                        Text(
                            text = "Next Step ->",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}
'''

with open(overlay_path, "w", encoding="utf-8") as f:
    f.write(overlay_kt)
print(f"Wrote {overlay_path}")

with open(main_path, "r", encoding="utf-8") as f:
    src = f.read()

if "GuidedTrimOverlay(" in src:
    print("MainActivity.kt already wired with GuidedTrimOverlay.")
else:
    anchor = '''        ArOutlinerOverlay(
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
        )'''
    if anchor not in src:
        raise SystemExit("Anchor not found in MainActivity.kt — no changes made.")
    with open(main_path + ".bak", "w", encoding="utf-8") as f:
        f.write(src)
    injected = anchor + '''

        GuidedTrimOverlay(
            frame = faceFrame,
            guideMode = guideMode,
            beardStyle = beardStyle,
            onBeardStyleChange = { beardStyle = it },
            modifier = Modifier.fillMaxSize()
        )'''
    with open(main_path, "w", encoding="utf-8") as f:
        f.write(src.replace(anchor, injected, 1))
    print("Patched MainActivity.kt cleanly (backup saved to MainActivity.kt.bak).")
