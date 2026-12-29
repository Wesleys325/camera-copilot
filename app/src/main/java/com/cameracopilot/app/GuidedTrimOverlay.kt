package com.cameracopilot.app

import android.graphics.Paint
import android.graphics.PathMeasure
import android.graphics.PointF
import android.graphics.Typeface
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
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class GrowthLevel(val label: String, val allowed: List<BeardStyle>) {
    CHIN_ONLY("Chin Only", listOf(BeardStyle.GOATEE)),
    JAW_LIGHT(
        "Jaw / Light",
        listOf(
            BeardStyle.THIN_JAW,
            BeardStyle.SHARP_THIN_BOX,
            BeardStyle.HEAVY_STUBBLE,
            BeardStyle.TAPERED_FADE_IN,
            BeardStyle.BEARDSTACHE,
            BeardStyle.GOATEE
        )
    ),
    FULL(
        "Full Growth",
        listOf(
            BeardStyle.FULL_BOX,
            BeardStyle.SHARP_THIN_BOX,
            BeardStyle.HEAVY_STUBBLE,
            BeardStyle.TAPERED_FADE_IN,
            BeardStyle.BEARDSTACHE,
            BeardStyle.THIN_JAW,
            BeardStyle.GOATEE
        )
    ),
    SHOW_ALL("Show All", BeardStyle.entries)
}

enum class TrimStep(
    val label: String,
    val guard: String,
    val tip: String,
    val upDown: Boolean,
    val isEstimate: Boolean = false
) {
    CHEEK_LINE("Cheek Line", "#0.5 / Razor", "Shave translucent red zone above crisp keep line", false),
    JAW_TAPER("Jaw Taper", "#1 -> #2", "Up & down flick along the jawline contour", true),
    NECKLINE_EST("Neckline (Est.)", "#0 Trimmer", "Shave amber neck zone below jaw line", true, true),
    BROWS("Brows", "#1 / Razor", "Trim red zones outside the brow arch", false)
}

private class StencilMetricsHolder {
    var faceH: Float = 600f
    var cheekW: Float = 400f
}

private fun BeardStyle.displayLabel(): String = when (name) {
    "FULL_BOX" -> "Full Box"
    "THIN_JAW" -> "Thin Jaw"
    "SHARP_THIN_BOX" -> "Sharp Thin Box"
    "HEAVY_STUBBLE" -> "Heavy Stubble"
    "TAPERED_FADE_IN" -> "Taper Fade-In"
    "BEARDSTACHE" -> "Beardstache"
    "GOATEE" -> "Goatee"
    else -> name.replace('_', ' ').lowercase()
        .split(' ')
        .filter { it.isNotEmpty() }
        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
}

private fun HairStyle.displayLabel(): String = when (name) {
    "NONE" -> "No Hair"
    else -> name.replace('_', ' ').lowercase()
        .split(' ')
        .filter { it.isNotEmpty() }
        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
}

private fun buildSmoothOpenPath(pts: List<PointF>): Path {
    return Path().apply {
        if (pts.isEmpty()) return@apply
        moveTo(pts[0].x, pts[0].y)
        if (pts.size == 1) return@apply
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
}

private fun buildClosedBandPath(topEdge: List<PointF>, bottomEdge: List<PointF>): Path {
    return Path().apply {
        if (topEdge.size < 2 || bottomEdge.size < 2) return@apply
        moveTo(topEdge[0].x, topEdge[0].y)
        for (i in 1 until topEdge.size) {
            lineTo(topEdge[i].x, topEdge[i].y)
        }
        for (i in bottomEdge.size - 1 downTo 0) {
            lineTo(bottomEdge[i].x, bottomEdge[i].y)
        }
        close()
    }
}

private fun averagePoint(pts: List<PointF>): PointF {
    if (pts.isEmpty()) return PointF(0f, 0f)
    var sx = 0f
    var sy = 0f
    for (p in pts) {
        sx += p.x
        sy += p.y
    }
    return PointF(sx / pts.size, sy / pts.size)
}

private fun DrawScope.drawShaveZone(
    zonePath: Path,
    fillColor: Color,
    hatchColor: Color,
    borderColor: Color,
    label: String,
    labelPos: PointF,
    textPaint: Paint,
    bgPaint: Paint
) {
    val bounds = zonePath.getBounds()
    if (bounds.width < 6f || bounds.height < 6f) return

    drawPath(path = zonePath, color = fillColor)

    clipPath(zonePath) {
        val spacing = 22f
        val span = bounds.width + bounds.height
        var offset = -bounds.height
        while (offset < span) {
            val sx = bounds.left + offset
            val sy = bounds.top
            val ex = sx + bounds.height
            val ey = bounds.bottom
            drawLine(
                color = hatchColor,
                start = Offset(sx, sy),
                end = Offset(ex, ey),
                strokeWidth = 2f
            )
            offset += spacing
        }
    }

    drawPath(
        path = zonePath,
        color = borderColor,
        style = Stroke(
            width = 2.5f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f)
        )
    )

    if (bounds.width >= 38f && bounds.height >= 20f && label.isNotEmpty()) {
        val textW = textPaint.measureText(label)
        val padH = 9f
        val padV = 5f
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val cx = labelPos.x
        val cy = labelPos.y
        drawContext.canvas.nativeCanvas.apply {
            drawRoundRect(
                cx - textW / 2f - padH,
                cy - textH / 2f - padV,
                cx + textW / 2f + padH,
                cy + textH / 2f + padV,
                10f,
                10f,
                bgPaint
            )
            drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, textPaint)
        }
    }
}

@Composable
fun GuidedTrimOverlay(
    frame: FaceOverlayFrame,
    guideMode: GuideMode,
    beardStyle: BeardStyle,
    onBeardStyleChange: (BeardStyle) -> Unit,
    modifier: Modifier = Modifier,
    hairStyle: HairStyle = HairStyle.NONE,
    onHairStyleChange: (HairStyle) -> Unit = {},
    showShaveZones: Boolean = true
) {
    val relevantMode = guideMode == GuideMode.BEARD_JAWLINE ||
        guideMode == GuideMode.BROW_ARCH ||
        guideMode == GuideMode.SYMMETRICAL_HAIRLINE ||
        guideMode == GuideMode.ASYMMETRICAL_CONTOUR
    if (!relevantMode) return

    val isHairMode = guideMode == GuideMode.SYMMETRICAL_HAIRLINE ||
        guideMode == GuideMode.ASYMMETRICAL_CONTOUR
    val allowHairGuides = guideMode == GuideMode.BEARD_JAWLINE || isHairMode

    val density = LocalDensity.current
    val dropThresholdPx = with(density) { 88.dp.toPx() }

    var guideActive by remember { mutableStateOf(false) }
    var stencilLocked by remember { mutableStateOf(false) }
    var shaveZonesVisible by remember(showShaveZones) { mutableStateOf(showShaveZones) }
    var growthLevel by remember { mutableStateOf(GrowthLevel.SHOW_ALL) }
    var step by remember(guideMode) {
        mutableStateOf(if (guideMode == GuideMode.BROW_ARCH) TrimStep.BROWS else TrimStep.CHEEK_LINE)
    }

    // Mirrored-safe screen-space offsets (normalized by faceW/faceH) and pinch scale
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var stencilScale by remember { mutableFloatStateOf(1f) }
    var cheekOffset by remember { mutableFloatStateOf(0f) }
    var neckOffset by remember { mutableFloatStateOf(0f) }

    val metricsHolder = remember { StencilMetricsHolder() }

    // Preset drag-onto-face preview state
    var overlayRootOrigin by remember { mutableStateOf(Offset.Zero) }
    var draggingPresetLabel by remember { mutableStateOf<String?>(null) }
    var draggingPresetIsHair by remember { mutableStateOf(false) }
    var dragGhostX by remember { mutableFloatStateOf(0f) }
    var dragGhostY by remember { mutableFloatStateOf(0f) }
    var dragTotalDeltaY by remember { mutableFloatStateOf(0f) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(1800)
            statusBanner = null
        }
    }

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

    val zoneLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 24f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val zoneLabelBgPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color(0xB80F172A).toArgb()
            style = Paint.Style.FILL
        }
    }

    val transformModifier = if (guideActive && !stencilLocked) {
        Modifier.pointerInput(stencilLocked) {
            detectTransformGestures { _, pan, zoom, _ ->
                val cw = metricsHolder.cheekW.coerceAtLeast(120f)
                val fh = metricsHolder.faceH.coerceAtLeast(180f)
                dragOffsetX = (dragOffsetX + pan.x / cw).coerceIn(-0.45f, 0.45f)
                dragOffsetY = (dragOffsetY + pan.y / fh).coerceIn(-0.45f, 0.45f)
                stencilScale = (stencilScale * zoom).coerceIn(0.65f, 1.65f)
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(25f)
            .onGloballyPositioned { coords ->
                overlayRootOrigin = coords.positionInRoot()
            }
    ) {
        // Full-screen transform gesture + landmark-anchored Canvas layer
        Box(modifier = Modifier.fillMaxSize().then(transformModifier)) {
            if (guideActive && !trackingUnsteady && frame.hasFace && frame.points.size >= 455) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val fw = frame.frameWidth.coerceAtLeast(1).toFloat()
                    val fh = frame.frameHeight.coerceAtLeast(1).toFloat()
                    val scale = maxOf(w / fw, h / fh)
                    val scaledW = fw * scale
                    val scaledH = fh * scale
                    val ox = (w - scaledW) / 2f
                    val oy = (h - scaledH) / 2f
                    val lastIdx = frame.points.lastIndex

                    fun rawPt(idx: Int): PointF {
                        val p = frame.points[idx.coerceIn(0, lastIdx)]
                        return PointF(p.x * scaledW + ox, p.y * scaledH + oy)
                    }

                    val rawForehead = rawPt(10)
                    val rawChin = rawPt(152)
                    val rawCheekA = rawPt(234)
                    val rawCheekB = rawPt(454)
                    val rawLeftCheek = if (rawCheekA.x <= rawCheekB.x) rawCheekA else rawCheekB
                    val rawRightCheek = if (rawCheekA.x <= rawCheekB.x) rawCheekB else rawCheekA

                    val baseFaceH = hypot(rawChin.x - rawForehead.x, rawChin.y - rawForehead.y).coerceAtLeast(1f)
                    val baseCheekW = hypot(rawRightCheek.x - rawLeftCheek.x, rawRightCheek.y - rawLeftCheek.y).coerceAtLeast(1f)
                    metricsHolder.faceH = baseFaceH
                    metricsHolder.cheekW = baseCheekW

                    val pivotX = (rawLeftCheek.x + rawRightCheek.x) * 0.5f
                    val pivotY = (rawForehead.y + rawChin.y) * 0.5f
                    val shiftX = dragOffsetX * baseCheekW
                    val shiftY = dragOffsetY * baseFaceH

                    // Head-aligned unit vectors (mirror-safe because derived from sorted screen coords)
                    val upX = (rawForehead.x - rawChin.x) / baseFaceH
                    val upY = (rawForehead.y - rawChin.y) / baseFaceH
                    val dnX = -upX
                    val dnY = -upY
                    val faceH = baseFaceH * stencilScale
                    val cheekW = baseCheekW * stencilScale

                    fun pt(idx: Int, alongDownFrac: Float = 0f, latOffsetPx: Float = 0f): PointF {
                        val p = rawPt(idx)
                        val tx = pivotX + (p.x - pivotX) * stencilScale + shiftX
                        val ty = pivotY + (p.y - pivotY) * stencilScale + shiftY
                        val df = alongDownFrac * faceH
                        return PointF(tx + dnX * df + latOffsetPx, ty + dnY * df)
                    }

                    val cheekA = pt(234)
                    val cheekB = pt(454)
                    val leftCheek = if (cheekA.x <= cheekB.x) cheekA else cheekB
                    val rightCheek = if (cheekA.x <= cheekB.x) cheekB else cheekA
                    val noseTip = pt(1)
                    val yawRatio = ((noseTip.x - (leftCheek.x + rightCheek.x) * 0.5f) / cheekW.coerceAtLeast(1f))
                        .coerceIn(-0.45f, 0.45f)
                    val aIsLeft = cheekA.x <= cheekB.x
                    val showA = !(if (aIsLeft) yawRatio < -0.14f else yawRatio > 0.14f)
                    val showB = !(if (!aIsLeft) yawRatio < -0.14f else yawRatio > 0.14f)
                    val outDirA = if (aIsLeft) -1f else 1f
                    val outDirB = -outDirA

                    // Beard style vertical cheek adjustment relative to natural line
                    val cheekDropFrac = cheekOffset + when (beardStyle.name) {
                        "THIN_JAW" -> 0.085f
                        "SHARP_THIN_BOX" -> 0.055f
                        "HEAVY_STUBBLE" -> 0.005f
                        "TAPERED_FADE_IN" -> 0.03f
                        "BEARDSTACHE" -> 0.065f
                        "GOATEE" -> 0.095f
                        else -> 0.0f // FULL_BOX
                    }
                    val neckDropFrac = 0.095f + neckOffset + when (beardStyle.name) {
                        "THIN_JAW", "SHARP_THIN_BOX" -> -0.025f
                        "GOATEE" -> -0.015f
                        else -> 0.0f
                    }

                    val isGoatee = beardStyle == BeardStyle.GOATEE
                    val isBeardstache = beardStyle.name == "BEARDSTACHE"

                    // Cheek keep lines (side A & side B)
                    val cheekKeepA = listOf(
                        pt(234, cheekDropFrac * 0.45f),
                        pt(123, cheekDropFrac),
                        pt(205, cheekDropFrac + 0.01f),
                        pt(61, cheekDropFrac * 0.35f)
                    )
                    val cheekKeepB = listOf(
                        pt(454, cheekDropFrac * 0.45f),
                        pt(352, cheekDropFrac),
                        pt(425, cheekDropFrac + 0.01f),
                        pt(291, cheekDropFrac * 0.35f)
                    )

                    val jawA = listOf(234, 132, 172, 136, 150, 149, 176, 148, 152).map { pt(it) }
                    val jawB = listOf(454, 361, 397, 365, 379, 378, 400, 377, 152).map { pt(it) }
                    val neckKeepPts = listOf(172, 136, 150, 149, 176, 148, 152, 377, 400, 378, 379, 365, 397)
                        .map { pt(it, neckDropFrac) }

                    // 1) Translucent red/amber SHAVE HERE zones
                    if (shaveZonesVisible) {
                        if (guideMode == GuideMode.BROW_ARCH) {
                            val browTopA = listOf(70, 63, 105, 66, 107).map { pt(it, -0.055f) }
                            val browKeepA = listOf(70, 63, 105, 66, 107).map { pt(it, -0.012f) }
                            val browZoneA = buildClosedBandPath(browTopA, browKeepA)
                            drawShaveZone(
                                zonePath = browZoneA,
                                fillColor = Color(0x52EF4444),
                                hatchColor = Color(0x45FCA5A5),
                                borderColor = Color(0xCCF87171),
                                label = "TRIM",
                                labelPos = averagePoint(browTopA + browKeepA),
                                textPaint = zoneLabelPaint,
                                bgPaint = zoneLabelBgPaint
                            )

                            val browTopB = listOf(300, 293, 334, 296, 336).map { pt(it, -0.055f) }
                            val browKeepB = listOf(300, 293, 334, 296, 336).map { pt(it, -0.012f) }
                            val browZoneB = buildClosedBandPath(browTopB, browKeepB)
                            drawShaveZone(
                                zonePath = browZoneB,
                                fillColor = Color(0x52EF4444),
                                hatchColor = Color(0x45FCA5A5),
                                borderColor = Color(0xCCF87171),
                                label = "TRIM",
                                labelPos = averagePoint(browTopB + browKeepB),
                                textPaint = zoneLabelPaint,
                                bgPaint = zoneLabelBgPaint
                            )
                        }

                        if (guideMode == GuideMode.BEARD_JAWLINE) {
                            // Cheek shave zone(s) above beard keep line (red translucent)
                            if (showA) {
                                val upperCheekA = listOf(
                                    pt(127, 0.02f),
                                    pt(34, 0.03f),
                                    pt(111, 0.035f),
                                    pt(117, 0.035f),
                                    pt(118, 0.03f)
                                )
                                val lowerBoundaryA = if (isGoatee) {
                                    listOf(pt(234), pt(132), pt(172), pt(136), pt(150), pt(149))
                                } else {
                                    cheekKeepA
                                }
                                val zoneA = buildClosedBandPath(upperCheekA, lowerBoundaryA)
                                val labelCenterA = averagePoint(upperCheekA + lowerBoundaryA)
                                drawShaveZone(
                                    zonePath = zoneA,
                                    fillColor = Color(0x52EF4444),
                                    hatchColor = Color(0x40FCA5A5),
                                    borderColor = Color(0xCCF87171),
                                    label = "SHAVE HERE",
                                    labelPos = labelCenterA,
                                    textPaint = zoneLabelPaint,
                                    bgPaint = zoneLabelBgPaint
                                )
                            }

                            if (showB) {
                                val upperCheekB = listOf(
                                    pt(356, 0.02f),
                                    pt(264, 0.03f),
                                    pt(340, 0.035f),
                                    pt(346, 0.035f),
                                    pt(347, 0.03f)
                                )
                                val lowerBoundaryB = if (isGoatee) {
                                    listOf(pt(454), pt(361), pt(397), pt(365), pt(379), pt(378))
                                } else {
                                    cheekKeepB
                                }
                                val zoneB = buildClosedBandPath(upperCheekB, lowerBoundaryB)
                                val labelCenterB = averagePoint(upperCheekB + lowerBoundaryB)
                                drawShaveZone(
                                    zonePath = zoneB,
                                    fillColor = Color(0x52EF4444),
                                    hatchColor = Color(0x40FCA5A5),
                                    borderColor = Color(0xCCF87171),
                                    label = "SHAVE HERE",
                                    labelPos = labelCenterB,
                                    textPaint = zoneLabelPaint,
                                    bgPaint = zoneLabelBgPaint
                                )
                            }

                            // Neck shave zone below jaw keep line (amber translucent)
                            val neckBottomPts = listOf(172, 136, 150, 149, 176, 148, 152, 377, 400, 378, 379, 365, 397)
                                .map { idx ->
                                    val base = pt(idx, neckDropFrac + 0.19f)
                                    val pulledX = pivotX + (base.x - pivotX) * 0.88f
                                    PointF(pulledX, base.y)
                                }
                            val neckZone = buildClosedBandPath(neckKeepPts, neckBottomPts)
                            drawShaveZone(
                                zonePath = neckZone,
                                fillColor = Color(0x4DF59E0B),
                                hatchColor = Color(0x42FCD34D),
                                borderColor = Color(0xCCFBBF24),
                                label = "SHAVE HERE",
                                labelPos = averagePoint(neckKeepPts + neckBottomPts),
                                textPaint = zoneLabelPaint,
                                bgPaint = zoneLabelBgPaint
                            )
                        }

                        // Forehead line-up shave zone for hairline modes or active HairStyle
                        if (isHairMode || (allowHairGuides && hairStyle != HairStyle.NONE)) {
                            val lineUpIdx = listOf(21, 54, 103, 67, 109, 10, 338, 297, 332, 284, 251)
                            val lineUpTop = lineUpIdx.map { pt(it, -0.025f) }
                            val lineUpBottom = lineUpIdx.map { pt(it, 0.01f) }
                            val lineUpZone = buildClosedBandPath(lineUpTop, lineUpBottom)
                            drawShaveZone(
                                zonePath = lineUpZone,
                                fillColor = Color(0x48EF4444),
                                hatchColor = Color(0x40FCA5A5),
                                borderColor = Color(0xCCF87171),
                                label = "LINE UP",
                                labelPos = averagePoint(lineUpTop + lineUpBottom),
                                textPaint = zoneLabelPaint,
                                bgPaint = zoneLabelBgPaint
                            )
                        }

                        // Temple / side fade zones for HairStyle
                        if (allowHairGuides && hairStyle != HairStyle.NONE) {
                            val hName = hairStyle.name
                            val isHigh = hName.contains("HIGH") || hName.contains("SKIN") || hName.contains("BUZZ")
                            val isLow = hName.contains("LOW") || hName.contains("TAPER")
                            val topIdxA = when {
                                isHigh -> listOf(103, 54, 21, 162, 127, 234)
                                isLow -> listOf(162, 127, 234, 132)
                                else -> listOf(54, 21, 162, 127, 234)
                            }
                            val topIdxB = when {
                                isHigh -> listOf(332, 284, 251, 389, 356, 454)
                                isLow -> listOf(389, 356, 454, 361)
                                else -> listOf(284, 251, 389, 356, 454)
                            }
                            val fadeWidth = cheekW * when {
                                isHigh -> 0.135f
                                isLow -> 0.085f
                                else -> 0.11f
                            }
                            val fadeLift = if (isHigh) -0.04f else -0.015f

                            if (showA) {
                                val innerA = topIdxA.map { pt(it, fadeLift) }
                                val outerA = topIdxA.map { pt(it, fadeLift - 0.02f, outDirA * fadeWidth) }
                                val templeZoneA = buildClosedBandPath(innerA, outerA)
                                drawShaveZone(
                                    zonePath = templeZoneA,
                                    fillColor = Color(0x4AF97316),
                                    hatchColor = Color(0x44FDBA74),
                                    borderColor = Color(0xCCFB923C),
                                    label = "FADE",
                                    labelPos = averagePoint(innerA + outerA),
                                    textPaint = zoneLabelPaint,
                                    bgPaint = zoneLabelBgPaint
                                )
                            }

                            if (showB) {
                                val innerB = topIdxB.map { pt(it, fadeLift) }
                                val outerB = topIdxB.map { pt(it, fadeLift - 0.02f, outDirB * fadeWidth) }
                                val templeZoneB = buildClosedBandPath(innerB, outerB)
                                drawShaveZone(
                                    zonePath = templeZoneB,
                                    fillColor = Color(0x4AF97316),
                                    hatchColor = Color(0x44FDBA74),
                                    borderColor = Color(0xCCFB923C),
                                    label = "FADE",
                                    labelPos = averagePoint(innerB + outerB),
                                    textPaint = zoneLabelPaint,
                                    bgPaint = zoneLabelBgPaint
                                )
                            }
                        }
                    }

                    // 2) Crisp keep contour outside the shave zones
                    val keepColor = if (stencilLocked) Color(0xFF10B981) else Color(0xFF34D399)
                    if (guideMode == GuideMode.BEARD_JAWLINE) {
                        if (isGoatee) {
                            val goateeLoop = listOf(61, 205, 2, 425, 291, 377, 152, 148, 61).map { pt(it) }
                            val goateePath = buildSmoothOpenPath(goateeLoop)
                            drawPath(
                                path = goateePath,
                                color = keepColor.copy(alpha = 0.24f),
                                style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                path = goateePath,
                                color = keepColor,
                                style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        } else {
                            if (showA) {
                                val kpA = buildSmoothOpenPath(cheekKeepA)
                                drawPath(kpA, color = keepColor.copy(alpha = 0.22f), style = Stroke(width = 10f, cap = StrokeCap.Round))
                                drawPath(kpA, color = keepColor, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
                            }
                            if (showB) {
                                val kpB = buildSmoothOpenPath(cheekKeepB)
                                drawPath(kpB, color = keepColor.copy(alpha = 0.22f), style = Stroke(width = 10f, cap = StrokeCap.Round))
                                drawPath(kpB, color = keepColor, style = Stroke(width = 3.2f, cap = StrokeCap.Round))
                            }
                            val neckKeepPath = buildSmoothOpenPath(neckKeepPts)
                            drawPath(neckKeepPath, color = keepColor.copy(alpha = 0.2f), style = Stroke(width = 9f, cap = StrokeCap.Round))
                            drawPath(neckKeepPath, color = keepColor, style = Stroke(width = 3f, cap = StrokeCap.Round))
                        }

                        if (isBeardstache) {
                            val stachePts = listOf(pt(61, -0.015f), pt(2, 0.01f), pt(291, -0.015f))
                            val stachePath = buildSmoothOpenPath(stachePts)
                            drawPath(
                                path = stachePath,
                                color = Color(0xFF38BDF8).copy(alpha = 0.35f),
                                style = Stroke(width = 16f, cap = StrokeCap.Round)
                            )
                            drawPath(
                                path = stachePath,
                                color = Color(0xFF38BDF8),
                                style = Stroke(width = 4f, cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Hair keep arc preview for hairline modes or whenever a HairStyle is active
                    if (isHairMode || (allowHairGuides && hairStyle != HairStyle.NONE)) {
                        val hairlinePts = listOf(234, 127, 162, 21, 54, 103, 67, 109, 10, 338, 297, 332, 284, 251, 389, 356, 454)
                            .map { pt(it, -0.025f) }
                        val hairKeepPath = buildSmoothOpenPath(hairlinePts)
                        drawPath(
                            path = hairKeepPath,
                            color = Color(0xFFFDBA74).copy(alpha = 0.25f),
                            style = Stroke(width = 10f, cap = StrokeCap.Round)
                        )
                        drawPath(
                            path = hairKeepPath,
                            color = Color(0xFFFB923C),
                            style = Stroke(
                                width = 3f,
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                            )
                        )
                    }

                    // 3) Active step animated trim curve + clipper icon
                    val pts: List<PointF> = when {
                        guideMode == GuideMode.BROW_ARCH -> {
                            listOf(70, 63, 105, 66, 107).map { pt(it) }
                        }
                        isHairMode -> {
                            listOf(234, 127, 162, 21, 54, 103, 67, 109, 10, 338, 297, 332, 284, 251, 389, 356, 454)
                                .map { pt(it, -0.025f) }
                        }
                        step == TrimStep.CHEEK_LINE -> {
                            if (showA) cheekKeepA else cheekKeepB
                        }
                        step == TrimStep.JAW_TAPER -> {
                            if (showA) jawA else jawB
                        }
                        step == TrimStep.NECKLINE_EST -> neckKeepPts
                        else -> emptyList()
                    }

                    if (pts.size >= 2) {
                        val composePath = buildSmoothOpenPath(pts)
                        val lineColor = if (!isHairMode && step.isEstimate) Color(0xFFF59E0B) else Color(0xFF00F0FF)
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

                        val pm = PathMeasure(composePath.asAndroidPath(), false)
                        val pos = FloatArray(2)
                        pm.getPosTan(pm.length * progress, pos, null)
                        val useUpDown = !isHairMode && step.upDown
                        val dyBounce = if (useUpDown) bounce * 22f else sin(progress * 12f) * 5f
                        val cx = pos[0]
                        val cy = pos[1] + dyBounce

                        rotate(degrees = if (useUpDown) -14f else 0f, pivot = Offset(cx, cy)) {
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
        }

        // Top warning / active step instruction pill
        if (guideActive || statusBanner != null) {
            Surface(
                color = when {
                    trackingUnsteady && guideActive -> Color(0xE6B91C1C)
                    statusBanner != null -> Color(0xE6065F46)
                    else -> Color(0xDD0F172A)
                },
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(
                    1.dp,
                    when {
                        trackingUnsteady && guideActive -> Color(0xFFFCA5A5)
                        statusBanner != null -> Color(0xFF34D399)
                        !isHairMode && step.isEstimate -> Color(0xFFF59E0B)
                        else -> Color(0xFF00F0FF)
                    }
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 124.dp, start = 16.dp, end = 16.dp)
            ) {
                val scalePct = (stencilScale * 100f).roundToInt()
                val text = when {
                    statusBanner != null -> statusBanner!!
                    trackingUnsteady -> "Tracking unsteady — pause & check before cutting"
                    isHairMode -> {
                        val lockTag = if (stencilLocked) " [LOCKED]" else " (Drag/Pinch • $scalePct%)"
                        val styleLabel = if (hairStyle == HairStyle.NONE) "Hairline" else hairStyle.displayLabel()
                        "$styleLabel$lockTag — Align edge & trim red/orange fade zones"
                    }
                    else -> {
                        val lockTag = if (stencilLocked) " [LOCKED]" else " (Drag/Pinch • $scalePct%)"
                        "${step.label} • ${step.guard}$lockTag — ${step.tip}"
                    }
                }
                Text(
                    text = text,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        // Floating ghost preview when dragging a beard or hair preset up onto the face
        val ghostLabel = draggingPresetLabel
        if (ghostLabel != null) {
            val readyToDrop = dragTotalDeltaY <= -dropThresholdPx
            Surface(
                color = when {
                    readyToDrop -> Color(0xF010B981)
                    draggingPresetIsHair -> Color(0xE6F97316)
                    else -> Color(0xE600F0FF)
                },
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.5.dp, Color.White),
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (dragGhostX - 60f).roundToInt(),
                            (dragGhostY - 22f).roundToInt()
                        )
                    }
                    .zIndex(40f)
            ) {
                Text(
                    text = if (readyToDrop) "Drop: $ghostLabel" else ghostLabel,
                    color = Color.Black,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Compact Growth Filter + Preset Bar (tap or drag up onto face) + HairStyle Row + Controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 178.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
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
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Preset bar: tap or drag upward onto face to apply beard styles
            if (guideMode == GuideMode.BEARD_JAWLINE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0x880F172A), RoundedCornerShape(14.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Beard",
                        color = Color(0xFF94A3B8),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                    growthLevel.allowed.forEach { style ->
                        val active = beardStyle == style
                        val label = style.displayLabel()
                        var chipPosInRoot by remember { mutableStateOf(Offset.Zero) }
                        var chipCenterOffset by remember { mutableStateOf(Offset.Zero) }
                        Surface(
                            color = if (active) Color(0xE600F0FF) else Color(0xCC1E293B),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(
                                1.dp,
                                if (active) Color.White else Color(0x5500F0FF)
                            ),
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    chipPosInRoot = coords.positionInRoot()
                                    chipCenterOffset = Offset(
                                        coords.size.width * 0.5f,
                                        coords.size.height * 0.5f
                                    )
                                }
                                .clickable {
                                    onBeardStyleChange(style)
                                    guideActive = true
                                    statusBanner = "Applied: $label"
                                }
                                .pointerInput(style, label, dropThresholdPx) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            draggingPresetLabel = label
                                            draggingPresetIsHair = false
                                            dragTotalDeltaY = 0f
                                            dragGhostX = chipPosInRoot.x - overlayRootOrigin.x + chipCenterOffset.x
                                            dragGhostY = chipPosInRoot.y - overlayRootOrigin.y + chipCenterOffset.y
                                        },
                                        onDragCancel = {
                                            draggingPresetLabel = null
                                            dragTotalDeltaY = 0f
                                        },
                                        onDragEnd = {
                                            val apply = dragTotalDeltaY <= -dropThresholdPx
                                            draggingPresetLabel = null
                                            dragTotalDeltaY = 0f
                                            if (apply) {
                                                onBeardStyleChange(style)
                                                guideActive = true
                                                statusBanner = "Applied: $label"
                                            }
                                        },
                                        onVerticalDrag = { _, dragAmount ->
                                            dragTotalDeltaY += dragAmount
                                            dragGhostY = (dragGhostY + dragAmount).coerceAtLeast(120f)
                                        }
                                    )
                                }
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.Black else Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // HairStyle chip row (tap or drag upward onto face)
            if (allowHairGuides && (guideActive || isHairMode)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0x880F172A), RoundedCornerShape(14.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Hair",
                        color = Color(0xFFFDBA74),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                    HairStyle.entries.forEach { hs ->
                        val active = hairStyle == hs
                        val label = hs.displayLabel()
                        var chipPosInRoot by remember { mutableStateOf(Offset.Zero) }
                        var chipCenterOffset by remember { mutableStateOf(Offset.Zero) }
                        Surface(
                            color = if (active) Color(0xE6FB923C) else Color(0xCC1E293B),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(
                                1.dp,
                                if (active) Color.White else Color(0x55FB923C)
                            ),
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    chipPosInRoot = coords.positionInRoot()
                                    chipCenterOffset = Offset(
                                        coords.size.width * 0.5f,
                                        coords.size.height * 0.5f
                                    )
                                }
                                .clickable {
                                    onHairStyleChange(hs)
                                    if (hs != HairStyle.NONE) guideActive = true
                                    statusBanner = if (hs == HairStyle.NONE) "Hair guide cleared" else "Hair: $label"
                                }
                                .pointerInput(hs, label, dropThresholdPx) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            draggingPresetLabel = label
                                            draggingPresetIsHair = true
                                            dragTotalDeltaY = 0f
                                            dragGhostX = chipPosInRoot.x - overlayRootOrigin.x + chipCenterOffset.x
                                            dragGhostY = chipPosInRoot.y - overlayRootOrigin.y + chipCenterOffset.y
                                        },
                                        onDragCancel = {
                                            draggingPresetLabel = null
                                            dragTotalDeltaY = 0f
                                        },
                                        onDragEnd = {
                                            val apply = dragTotalDeltaY <= -dropThresholdPx
                                            draggingPresetLabel = null
                                            dragTotalDeltaY = 0f
                                            if (apply) {
                                                onHairStyleChange(hs)
                                                if (hs != HairStyle.NONE) guideActive = true
                                                statusBanner = if (hs == HairStyle.NONE) "Hair guide cleared" else "Hair: $label"
                                            }
                                        },
                                        onVerticalDrag = { _, dragAmount ->
                                            dragTotalDeltaY += dragAmount
                                            dragGhostY = (dragGhostY + dragAmount).coerceAtLeast(120f)
                                        }
                                    )
                                }
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.Black else Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Primary controls: Trim Guide, Lock, Shave Zones, Reset, Next Step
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
                        color = if (shaveZonesVisible) Color(0xE6EF4444) else Color(0xCC334155),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable { shaveZonesVisible = !shaveZonesVisible }
                    ) {
                        Text(
                            text = if (shaveZonesVisible) "Shave Zones: ON" else "Shave Zones: OFF",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }

                    Surface(
                        color = Color(0xCC475569),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.clickable {
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                            stencilScale = 1f
                            cheekOffset = 0f
                            neckOffset = 0f
                            stencilLocked = false
                            statusBanner = "Stencil reset"
                        }
                    ) {
                        Text(
                            text = "Reset",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }

                    if (!isHairMode) {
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
}
