package com.cameracopilot.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

object ArGuideRenderer {

    private val colorCyan = Color.parseColor("#00F0FF")
    private val colorEmerald = Color.parseColor("#10B981")
    private val colorAmber = Color.parseColor("#F59E0B")
    private val colorMagenta = Color.parseColor("#FF2E93")
    private val colorGold = Color.parseColor("#FACC15")
    private val colorContour = Color.parseColor("#78350F")
    private val colorHighlight = Color.parseColor("#FEF08A")
    private val colorHairDark = Color.parseColor("#2A160C")
    private val colorShaveRed = Color.parseColor("#EF4444")
    private val colorWhite = Color.WHITE

    fun drawGuides(
        canvas: Canvas,
        width: Float,
        height: Float,
        frame: FaceOverlayFrame,
        mode: GuideMode,
        hairlineOffset: Float,
        templeWidthScale: Float,
        asymFlipRight: Boolean,
        beardStyle: BeardStyle,
        browStyle: BrowStyle,
        shadingStep: ShadingStep,
        earringStyle: EarringStyle,
        trueHeadRollDegrees: Float,
        drawCaptureStamp: Boolean,
        hairStyle: HairStyle = HairStyle.NONE,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        scale: Float = 1f,
        showShaveZones: Boolean = true
    ) {
        if (!frame.hasFace || frame.points.size < 455 || frame.frameWidth <= 0 || frame.frameHeight <= 0) return

        val fitScale = maxOf(
            width / frame.frameWidth.toFloat(),
            height / frame.frameHeight.toFloat()
        )
        val scaledW = frame.frameWidth * fitScale
        val scaledH = frame.frameHeight * fitScale
        val fitOffsetX = (width - scaledW) / 2f
        val fitOffsetY = (height - scaledH) / 2f

        val userScale = scale.coerceIn(0.4f, 2.5f)
        val pivotTop = frame.points[10]
        val pivotBottom = frame.points[152]
        val pivotX = ((pivotTop.x + pivotBottom.x) * 0.5f) * scaledW + fitOffsetX
        val pivotY = ((pivotTop.y + pivotBottom.y) * 0.5f) * scaledH + fitOffsetY

        fun pt(idx: Int): PointF {
            val p = frame.points[idx]
            val bx = p.x * scaledW + fitOffsetX
            val by = p.y * scaledH + fitOffsetY
            return PointF(
                pivotX + (bx - pivotX) * userScale + offsetX,
                pivotY + (by - pivotY) * userScale + offsetY
            )
        }

        val rawEyeA = pt(33)
        val rawEyeB = pt(263)
        val leftEye = if (rawEyeA.x <= rawEyeB.x) rawEyeA else rawEyeB
        val rightEye = if (rawEyeA.x <= rawEyeB.x) rawEyeB else rawEyeA

        val eyeDx = rightEye.x - leftEye.x
        val eyeDy = rightEye.y - leftEye.y
        val eyeLen = hypot(eyeDx, eyeDy).coerceAtLeast(1f)
        val uXx = eyeDx / eyeLen
        val uXy = eyeDy / eyeLen
        val uYx = -uXy
        val uYy = uXx

        val foreheadTop = pt(10)
        val glabella = pt(168)
        val chin = pt(152)
        val noseTip = pt(1)
        val cheekA = pt(234)
        val cheekB = pt(454)
        val leftCheekPt = if (cheekA.x <= cheekB.x) cheekA else cheekB
        val rightCheekPt = if (cheekA.x <= cheekB.x) cheekB else cheekA
        val cheekW = hypot(rightCheekPt.x - leftCheekPt.x, rightCheekPt.y - leftCheekPt.y).coerceAtLeast(1f)
        val midCheekX = (leftCheekPt.x + rightCheekPt.x) * 0.5f
        val yawRatio = ((noseTip.x - midCheekX) / cheekW).coerceIn(-0.45f, 0.45f)

        val faceH = hypot(chin.x - foreheadTop.x, chin.y - foreheadTop.y).coerceAtLeast(1f)
        val templeA = pt(54)
        val templeB = pt(284)
        val templeHalfW = hypot(templeB.x - templeA.x, templeB.y - templeA.y) * templeWidthScale

        val levelColor = if (abs(trueHeadRollDegrees) <= 2.0f) colorEmerald else colorAmber
        val strokeScale = (minOf(width, height) / 1080f).coerceIn(0.85f, 2.0f)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dashedPaint = Paint(linePaint).apply {
            pathEffect = DashPathEffect(floatArrayOf(18f * strokeScale, 12f * strokeScale), 0f)
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        val showLeftSide = yawRatio >= -0.14f
        val showRightSide = yawRatio <= 0.14f

        // Center symmetry line
        if (mode == GuideMode.SYMMETRICAL_HAIRLINE ||
            mode == GuideMode.FULL_BARBER_GRID ||
            mode == GuideMode.BEARD_JAWLINE
        ) {
            dashedPaint.color = levelColor
            dashedPaint.alpha = 175
            dashedPaint.strokeWidth = 3f * strokeScale
            canvas.drawLine(
                foreheadTop.x - uYx * (faceH * 0.14f),
                foreheadTop.y - uYy * (faceH * 0.14f),
                chin.x + uYx * (faceH * 0.08f),
                chin.y + uYy * (faceH * 0.08f),
                dashedPaint
            )
        }

        // 1. Symmetrical Line-Up, C-Cups & Hairline/Fade Shave Zones
        if (mode == GuideMode.SYMMETRICAL_HAIRLINE || mode == GuideMode.FULL_BARBER_GRID) {
            val ax = foreheadTop.x + uYx * (faceH * hairlineOffset)
            val ay = foreheadTop.y + uYy * (faceH * hairlineOffset)
            val leftScale = (1f + yawRatio * 0.65f).coerceIn(0.65f, 1.15f)
            val rightScale = (1f - yawRatio * 0.65f).coerceIn(0.65f, 1.15f)

            val lcx = ax - uXx * (templeHalfW * leftScale)
            val lcy = ay - uXy * (templeHalfW * leftScale)
            val rcx = ax + uXx * (templeHalfW * rightScale)
            val rcy = ay + uXy * (templeHalfW * rightScale)

            if (showShaveZones) {
                val leftCorner = PointF(lcx, lcy)
                val rightCorner = PointF(rcx, rcy)
                drawHairlineAndFadeShaveZones(
                    canvas = canvas,
                    leftCorner = leftCorner,
                    rightCorner = rightCorner,
                    uXx = uXx,
                    uXy = uXy,
                    uYx = uYx,
                    uYy = uYy,
                    faceH = faceH,
                    cheekW = cheekW,
                    strokeScale = strokeScale,
                    hairStyle = hairStyle,
                    showLeft = showLeftSide,
                    showRight = showRightSide
                )
            }

            linePaint.color = levelColor
            linePaint.strokeWidth = 6f * strokeScale
            canvas.drawLine(lcx, lcy, rcx, rcy, linePaint)

            linePaint.strokeWidth = 5f * strokeScale
            canvas.drawLine(lcx, lcy, lcx + uYx * (faceH * 0.18f), lcy + uYy * (faceH * 0.18f), linePaint)
            canvas.drawLine(rcx, rcy, rcx + uYx * (faceH * 0.18f), rcy + uYy * (faceH * 0.18f), linePaint)

            dotPaint.color = colorWhite
            canvas.drawCircle(ax, ay, 6f * strokeScale, dotPaint)
            dotPaint.color = levelColor
            canvas.drawCircle(lcx, lcy, 7f * strokeScale, dotPaint)
            canvas.drawCircle(rcx, rcy, 7f * strokeScale, dotPaint)
        }

        // 2. Yaw-Clamped Asymmetrical Cut & Diagonal Part Guide
        if (mode == GuideMode.ASYMMETRICAL_CONTOUR) {
            val dir = if (asymFlipRight) 1f else -1f
            val highClamp = (1f - dir * yawRatio * 1.15f).coerceIn(0.38f, 1.05f)
            val lowClamp = (1f + dir * yawRatio * 1.15f).coerceIn(0.45f, 1.08f)

            val hx = foreheadTop.x + uYx * (faceH * (hairlineOffset - 0.05f)) + uXx * (templeHalfW * 0.64f * dir * highClamp)
            val hy = foreheadTop.y + uYy * (faceH * (hairlineOffset - 0.05f)) + uXy * (templeHalfW * 0.64f * dir * highClamp)
            val lx = foreheadTop.x + uYx * (faceH * (hairlineOffset + 0.10f)) - uXx * (templeHalfW * 0.98f * dir * lowClamp)
            val ly = foreheadTop.y + uYy * (faceH * (hairlineOffset + 0.10f)) - uXy * (templeHalfW * 0.98f * dir * lowClamp)
            val px = hx - uYx * (faceH * 0.18f) - uXx * (templeHalfW * 0.12f * dir * highClamp)
            val py = hy - uYy * (faceH * 0.18f) - uXy * (templeHalfW * 0.12f * dir * highClamp)

            val midPt = PointF((hx + lx) * 0.5f, (hy + ly) * 0.5f - faceH * 0.04f)
            val curvePts = listOf(PointF(hx, hy), midPt, PointF(lx, ly))
            if (showShaveZones) {
                val trimLower = shiftList(curvePts, uYx * (faceH * 0.048f), uYy * (faceH * 0.048f))
                drawShaveZone(canvas, buildBandPath(curvePts, trimLower, smooth = true), strokeScale, "SHAVE", false)
            }

            val path = Path().apply {
                moveTo(hx, hy)
                quadTo(midPt.x, midPt.y, lx, ly)
            }
            linePaint.color = colorMagenta
            linePaint.strokeWidth = 6f * strokeScale
            canvas.drawPath(path, linePaint)

            dashedPaint.color = colorCyan
            dashedPaint.alpha = 255
            dashedPaint.strokeWidth = 5f * strokeScale
            canvas.drawLine(hx, hy, px, py, dashedPaint)

            dotPaint.color = colorWhite
            canvas.drawCircle(hx, hy, 7f * strokeScale, dotPaint)
            dotPaint.color = colorMagenta
            canvas.drawCircle(lx, ly, 7f * strokeScale, dotPaint)
        }

        // 3. Men's Beard Trim Guide (smooth, shaded + SHAVE zones outside keep contours)
        if (mode == GuideMode.BEARD_JAWLINE || mode == GuideMode.FULL_BARBER_GRID) {
            val activeBeard = if (mode == GuideMode.FULL_BARBER_GRID) BeardStyle.FULL_BOX else beardStyle
            val aIsLeft = cheekA.x <= cheekB.x
            val showA = if (aIsLeft) showLeftSide else showRightSide
            val showB = if (aIsLeft) showRightSide else showLeftSide
            fun pts(vararg ids: Int) = ids.map { pt(it) }

            val fullJawA = pts(234, 93, 132, 58, 172, 136, 150, 149, 176, 148, 152)
            val fullJawB = pts(454, 323, 361, 288, 397, 365, 379, 378, 400, 377, 152)
            val thinJawA = pts(234, 132, 172, 136, 150, 149, 176, 148, 152)
            val thinJawB = pts(454, 361, 397, 365, 379, 378, 400, 377, 152)
            val lipA = pts(17, 84, 181, 91, 146, 61)
            val lipB = pts(17, 314, 405, 321, 375, 291)
            val fullCheekA = pts(234, 123, 205, 61)
            val fullCheekB = pts(454, 352, 425, 291)
            val thinCheekA = pts(234, 132, 58, 138, 212, 61)
            val thinCheekB = pts(454, 361, 288, 367, 432, 291)

            val keepMask = Path()
            val cheekBandH = faceH * 0.078f
            val neckBandH = faceH * 0.105f

            fun drawStandardSide(
                jaw: List<PointF>,
                lip: List<PointF>,
                cheek: List<PointF>,
                topAlpha: Int,
                bottomAlpha: Int,
                edgeColor: Int,
                cheekColor: Int,
                smooth: Boolean = true,
                sharp: Boolean = false
            ) {
                val area = buildSideBeardArea(jaw, lip, cheek, smooth)
                keepMask.addPath(area)
                drawBeardKeepZone(
                    canvas = canvas,
                    area = area,
                    jawPath = if (smooth) smoothOpen(jaw) else straightOpen(jaw),
                    cheekPath = if (smooth) smoothOpen(cheek) else straightOpen(cheek),
                    edgeColor = edgeColor,
                    cheekColor = cheekColor,
                    topAlpha = topAlpha,
                    bottomAlpha = bottomAlpha,
                    strokeWidth = (if (sharp) 3.0f else 3.5f) * strokeScale,
                    sharp = sharp
                )
            }

            fun shadeCheekAndNeck(
                jaw: List<PointF>,
                cheek: List<PointF>,
                cheekLift: Float,
                neckDrop: Float,
                smooth: Boolean = true,
                isFadeCheek: Boolean = false
            ) {
                if (!showShaveZones) return
                val upperCheek = shiftList(cheek, -uYx * cheekLift, -uYy * cheekLift)
                val cheekShave = buildBandPath(upperCheek, cheek, smooth)
                subtractKeep(cheekShave, keepMask)
                drawShaveZone(
                    canvas,
                    cheekShave,
                    strokeScale,
                    if (isFadeCheek) "FADE" else "SHAVE",
                    isFadeZone = isFadeCheek
                )
                val lowerNeck = shiftList(jaw, uYx * neckDrop, uYy * neckDrop)
                val neckShave = buildBandPath(jaw, lowerNeck, smooth = true)
                subtractKeep(neckShave, keepMask)
                drawShaveZone(canvas, neckShave, strokeScale, "SHAVE", isFadeZone = false)
            }

            when (activeBeard) {
                BeardStyle.FULL_BOX -> {
                    if (showA) drawStandardSide(fullJawA, lipA, fullCheekA, 55, 125, colorCyan, colorEmerald)
                    if (showB) drawStandardSide(fullJawB, lipB, fullCheekB, 55, 125, colorCyan, colorEmerald)
                    if (showA) shadeCheekAndNeck(fullJawA, fullCheekA, cheekBandH, neckBandH)
                    if (showB) shadeCheekAndNeck(fullJawB, fullCheekB, cheekBandH, neckBandH)
                }
                BeardStyle.THIN_JAW -> {
                    if (showA) drawStandardSide(thinJawA, lipA, thinCheekA, 55, 125, colorCyan, colorEmerald)
                    if (showB) drawStandardSide(thinJawB, lipB, thinCheekB, 55, 125, colorCyan, colorEmerald)
                    if (showA) shadeCheekAndNeck(thinJawA, thinCheekA, faceH * 0.095f, neckBandH)
                    if (showB) shadeCheekAndNeck(thinJawB, thinCheekB, faceH * 0.095f, neckBandH)
                }
                BeardStyle.SHARP_THIN_BOX -> {
                    val sharpJawA = pts(234, 132, 58, 172, 136, 150, 149, 176, 148, 152)
                    val sharpJawB = pts(454, 361, 288, 397, 365, 379, 378, 400, 377, 152)
                    val sharpCheekA = pts(234, 132, 212, 61)
                    val sharpCheekB = pts(454, 361, 432, 291)
                    if (showA) drawStandardSide(sharpJawA, lipA, sharpCheekA, 85, 150, colorCyan, colorEmerald, smooth = false, sharp = true)
                    if (showB) drawStandardSide(sharpJawB, lipB, sharpCheekB, 85, 150, colorCyan, colorEmerald, smooth = false, sharp = true)
                    if (showA) shadeCheekAndNeck(sharpJawA, sharpCheekA, faceH * 0.098f, faceH * 0.11f, smooth = false)
                    if (showB) shadeCheekAndNeck(sharpJawB, sharpCheekB, faceH * 0.098f, faceH * 0.11f, smooth = false)
                }
                BeardStyle.HEAVY_STUBBLE -> {
                    fun drawStubbleSide(jaw: List<PointF>, lip: List<PointF>, cheek: List<PointF>) {
                        val area = buildSideBeardArea(jaw, lip, cheek, smooth = true)
                        keepMask.addPath(area)
                        softFill(canvas, area, colorHairDark, 28, 72)
                        dashedPaint.color = colorCyan
                        dashedPaint.alpha = 185
                        dashedPaint.strokeWidth = 2.6f * strokeScale
                        canvas.drawPath(smoothOpen(cheek), dashedPaint)
                        dashedPaint.color = colorEmerald
                        canvas.drawPath(smoothOpen(jaw), dashedPaint)
                    }
                    if (showA) drawStubbleSide(fullJawA, lipA, fullCheekA)
                    if (showB) drawStubbleSide(fullJawB, lipB, fullCheekB)
                    if (showA) shadeCheekAndNeck(fullJawA, fullCheekA, cheekBandH * 0.85f, neckBandH * 0.9f)
                    if (showB) shadeCheekAndNeck(fullJawB, fullCheekB, cheekBandH * 0.85f, neckBandH * 0.9f)
                }
                BeardStyle.TAPERED_FADE_IN -> {
                    fun drawFadeSide(jaw: List<PointF>, lip: List<PointF>, cheek: List<PointF>) {
                        val area = buildSideBeardArea(jaw, lip, cheek, smooth = true)
                        keepMask.addPath(area)
                        drawFadeKeepZone(canvas, area, smoothOpen(jaw), smoothOpen(cheek), strokeScale)
                        val midFadeLine = cheek.zip(jaw.take(cheek.size).ifEmpty { cheek }) { c, _ ->
                            PointF(c.x + uYx * (faceH * 0.045f), c.y + uYy * (faceH * 0.045f))
                        }
                        dashedPaint.color = colorAmber
                        dashedPaint.alpha = 185
                        dashedPaint.strokeWidth = 2.4f * strokeScale
                        canvas.drawPath(smoothOpen(midFadeLine), dashedPaint)
                    }
                    if (showA) drawFadeSide(fullJawA, lipA, fullCheekA)
                    if (showB) drawFadeSide(fullJawB, lipB, fullCheekB)
                    if (showA) shadeCheekAndNeck(fullJawA, fullCheekA, cheekBandH * 0.9f, neckBandH, isFadeCheek = true)
                    if (showB) shadeCheekAndNeck(fullJawB, fullCheekB, cheekBandH * 0.9f, neckBandH, isFadeCheek = true)
                }
                BeardStyle.BEARDSTACHE -> {
                    if (showA) drawStandardSide(fullJawA, lipA, fullCheekA, 28, 72, colorCyan, colorCyan)
                    if (showB) drawStandardSide(fullJawB, lipB, fullCheekB, 28, 72, colorCyan, colorCyan)
                    val mustache = buildMustachePath(
                        upper = pts(61, 92, 165, 167, 164, 393, 391, 322, 291),
                        lower = pts(61, 185, 40, 39, 37, 0, 267, 269, 270, 409, 291),
                        uXx = uXx, uXy = uXy, uYx = uYx, uYy = uYy,
                        flareOut = cheekW * 0.016f,
                        flareDown = faceH * 0.018f
                    )
                    keepMask.addPath(mustache)
                    softFill(canvas, mustache, colorHairDark, 118, 170)
                    glowStroke(canvas, mustache, colorEmerald, 3.6f * strokeScale)
                    if (showA) shadeCheekAndNeck(fullJawA, fullCheekA, cheekBandH, neckBandH)
                    if (showB) shadeCheekAndNeck(fullJawB, fullCheekB, cheekBandH, neckBandH)
                }
                BeardStyle.GOATEE -> {
                    val outer = smoothClosed(
                        pts(61, 92, 165, 167, 164, 393, 391, 322, 291, 432, 378, 377, 152, 148, 149, 212)
                    )
                    val lips = smoothClosed(
                        pts(61, 185, 40, 39, 37, 0, 267, 269, 270, 409,
                            291, 375, 321, 405, 314, 17, 84, 181, 91, 146)
                    )
                    val area = Path(outer).apply {
                        addPath(lips)
                        fillType = Path.FillType.EVEN_ODD
                    }
                    softFill(canvas, area, colorHairDark, 75, 130)
                    glowStroke(canvas, outer, colorEmerald, 3.5f * strokeScale)
                    glowStroke(canvas, lips, colorCyan, 2.5f * strokeScale)

                    if (showShaveZones) {
                        fun shadeGoateeSide(cheek: List<PointF>, jaw: List<PointF>) {
                            val upper = shiftList(cheek, -uYx * (faceH * 0.055f), -uYy * (faceH * 0.055f))
                            val lower = shiftList(jaw, uYx * (faceH * 0.088f), uYy * (faceH * 0.088f))
                            val panel = buildBandPath(upper, lower, smooth = true)
                            subtractKeep(panel, outer)
                            drawShaveZone(canvas, panel, strokeScale, "SHAVE", isFadeZone = false)
                        }
                        if (showA) shadeGoateeSide(fullCheekA, fullJawA)
                        if (showB) shadeGoateeSide(fullCheekB, fullJawB)
                    }
                }
            }

            if (hairStyle != HairStyle.NONE && showShaveZones && mode == GuideMode.BEARD_JAWLINE) {
                val leftCorner = PointF(pt(54).x, pt(54).y)
                val rightCorner = PointF(pt(284).x, pt(284).y)
                drawHairlineAndFadeShaveZones(
                    canvas, leftCorner, rightCorner,
                    uXx, uXy, uYx, uYy, faceH, cheekW, strokeScale,
                    hairStyle, showLeftSide, showRightSide, includeFrontLine = false
                )
            }
        }

        // 4. Eyebrow Shapes (smooth, shaded)
        if (mode == GuideMode.BROW_ARCH || mode == GuideMode.FULL_BARBER_GRID) {
            val activeBrow = if (mode == GuideMode.FULL_BARBER_GRID) BrowStyle.SOFT_ARCH else browStyle
            val liftFactor = when (activeBrow) {
                BrowStyle.SOFT_ARCH -> 0.0f
                BrowStyle.HIGH_ARCH -> -0.028f
                BrowStyle.STRAIGHT -> 0.014f
                BrowStyle.FEATHERED -> -0.012f
            }
            val browColor = when (activeBrow) {
                BrowStyle.HIGH_ARCH -> colorMagenta
                BrowStyle.STRAIGHT -> colorCyan
                BrowStyle.FEATHERED -> colorGold
                BrowStyle.SOFT_ARCH -> colorAmber
            }
            fun drawStyledBrow(upperIds: IntArray, lowerIds: IntArray) {
                fun lifted(ids: IntArray) = ids.mapIndexed { i, id ->
                    val p = pt(id)
                    val boost = when (i) {
                        2 -> liftFactor * faceH
                        1, 3 -> liftFactor * 0.5f * faceH
                        else -> 0f
                    }
                    PointF(p.x + uYx * boost, p.y + uYy * boost)
                }
                val upper = lifted(upperIds)
                val lower = lifted(lowerIds)
                val area = buildBandPath(upper, lower, smooth = true)
                softFill(canvas, area, browColor, 90, 45)
                glowStroke(canvas, area, browColor, 3f * strokeScale)

                if (activeBrow == BrowStyle.FEATHERED) {
                    linePaint.color = browColor
                    linePaint.strokeWidth = 2.4f * strokeScale
                    for (p in upper) {
                        canvas.drawLine(p.x, p.y, p.x - uYx * (faceH * 0.025f), p.y - uYy * (faceH * 0.025f), linePaint)
                    }
                }
                dotPaint.color = colorWhite
                listOf(upper.first(), upper[2], upper.last()).forEach {
                    canvas.drawCircle(it.x, it.y, 4f * strokeScale, dotPaint)
                }
            }
            drawStyledBrow(intArrayOf(70, 63, 105, 66, 107), intArrayOf(46, 53, 52, 65, 55))
            drawStyledBrow(intArrayOf(300, 293, 334, 296, 336), intArrayOf(276, 283, 282, 295, 285))

            dashedPaint.color = levelColor
            dashedPaint.alpha = 180
            dashedPaint.strokeWidth = 2.5f * strokeScale
            val bStart = pt(70)
            val bEnd = pt(300)
            canvas.drawLine(bStart.x, bStart.y, bEnd.x, bEnd.y, dashedPaint)
        }

        // 5. Live Women's Makeup Shading & Contour Map (Contour = Bronze, Highlight = Champagne)
        if (mode == GuideMode.MAKEUP_SHADING) {
            val contourFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = colorContour
                alpha = 115
            }
            val highlightFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = colorHighlight
                alpha = 110
            }
            val zoneStroke = Paint(dashedPaint).apply {
                strokeWidth = 3f * strokeScale
            }

            fun drawZone(points: List<PointF>, isContour: Boolean) {
                if (points.size < 3) return
                val path = Path().apply {
                    moveTo(points[0].x, points[0].y)
                    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
                    close()
                }
                canvas.drawPath(path, if (isContour) contourFill else highlightFill)
                zoneStroke.color = if (isContour) colorAmber else colorWhite
                zoneStroke.alpha = 200
                canvas.drawPath(path, zoneStroke)
            }

            if (shadingStep == ShadingStep.ALL || shadingStep == ShadingStep.CHEEKS) {
                drawZone(listOf(pt(234), pt(123), pt(205), pt(207), pt(132)), true)
                drawZone(listOf(pt(454), pt(352), pt(425), pt(427), pt(361)), true)
                drawZone(listOf(pt(116), pt(117), pt(118), pt(101), pt(123)), false)
                drawZone(listOf(pt(345), pt(346), pt(347), pt(330), pt(352)), false)
            }

            if (shadingStep == ShadingStep.ALL || shadingStep == ShadingStep.NOSE) {
                linePaint.color = colorContour
                linePaint.alpha = 190
                linePaint.strokeWidth = 9f * strokeScale
                drawPolyline(canvas, listOf(pt(193), pt(122), pt(196), pt(219)), colorContour, 8f * strokeScale, linePaint)
                drawPolyline(canvas, listOf(pt(417), pt(351), pt(419), pt(439)), colorContour, 8f * strokeScale, linePaint)
                linePaint.alpha = 215
                drawPolyline(canvas, listOf(pt(168), pt(6), pt(197), pt(195), pt(5), pt(4)), colorHighlight, 7f * strokeScale, linePaint)
            }

            if (shadingStep == ShadingStep.ALL || shadingStep == ShadingStep.FRAME) {
                drawZone(listOf(pt(54), pt(103), pt(67), pt(68), pt(21)), true)
                drawZone(listOf(pt(284), pt(332), pt(297), pt(298), pt(251)), true)
                drawPolyline(canvas, intArrayOf(132, 58, 172, 136, 150).map { pt(it) }, colorContour, 10f * strokeScale, linePaint)
                drawPolyline(canvas, intArrayOf(361, 288, 397, 365, 379).map { pt(it) }, colorContour, 10f * strokeScale, linePaint)
                canvas.drawCircle(pt(151).x, pt(151).y, faceH * 0.055f, highlightFill)
                canvas.drawCircle(pt(199).x, pt(199).y, faceH * 0.038f, highlightFill)
            }
        }

        // 6. Live Earring & Jewelry Anchors
        if (mode == GuideMode.EARRINGS && abs(yawRatio) < 0.24f) {
            val earL = pt(132)
            val earR = pt(361)
            val lobeL = PointF(earL.x - uXx * (cheekW * 0.06f), earL.y + uYy * (faceH * 0.02f))
            val lobeR = PointF(earR.x + uXx * (cheekW * 0.06f), earR.y + uYy * (faceH * 0.02f))

            val goldFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = colorGold
            }
            val goldStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = colorGold
                strokeWidth = 5f * strokeScale
            }
            val gemFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = colorWhite
            }

            fun drawEarring(anchor: PointF) {
                when (earringStyle) {
                    EarringStyle.STUDS -> {
                        canvas.drawCircle(anchor.x, anchor.y, 11f * strokeScale, goldFill)
                        canvas.drawCircle(anchor.x, anchor.y, 6.5f * strokeScale, gemFill)
                    }
                    EarringStyle.HOOPS -> {
                        val r = faceH * 0.075f
                        canvas.drawCircle(anchor.x, anchor.y + r * 0.85f, r, goldStroke)
                    }
                    EarringStyle.DROPS -> {
                        val dropLen = faceH * 0.16f
                        canvas.drawCircle(anchor.x, anchor.y, 6f * strokeScale, goldFill)
                        canvas.drawLine(anchor.x, anchor.y, anchor.x, anchor.y + dropLen, goldStroke)
                        canvas.drawCircle(anchor.x, anchor.y + dropLen, 11f * strokeScale, goldFill)
                        canvas.drawCircle(anchor.x, anchor.y + dropLen, 6f * strokeScale, gemFill)
                    }
                    EarringStyle.TEARDROP -> {
                        val hDrop = faceH * 0.15f
                        val wDrop = faceH * 0.055f
                        val path = Path().apply {
                            moveTo(anchor.x, anchor.y)
                            cubicTo(
                                anchor.x - wDrop, anchor.y + hDrop * 0.65f,
                                anchor.x - wDrop * 0.9f, anchor.y + hDrop,
                                anchor.x, anchor.y + hDrop
                            )
                            cubicTo(
                                anchor.x + wDrop * 0.9f, anchor.y + hDrop,
                                anchor.x + wDrop, anchor.y + hDrop * 0.65f,
                                anchor.x, anchor.y
                            )
                            close()
                        }
                        canvas.drawPath(path, goldFill)
                        canvas.drawCircle(anchor.x, anchor.y + hDrop * 0.68f, 6f * strokeScale, gemFill)
                    }
                }
            }
            drawEarring(lobeL)
            drawEarring(lobeR)
        }

        dotPaint.color = levelColor
        dotPaint.alpha = 200
        canvas.drawCircle(glabella.x, glabella.y, 4f * strokeScale, dotPaint)

        if (drawCaptureStamp) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorWhite
                textSize = 28f * strokeScale
                isFakeBoldText = true
            }
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(185, 11, 17, 32)
                style = Paint.Style.FILL
            }
            val label = String.format(
                Locale.US,
                "Camera CoPilot  |  %s  |  Head %.1f°",
                mode.label,
                trueHeadRollDegrees
            )
            val padH = 24f * strokeScale
            val padV = 16f * strokeScale
            val textW = textPaint.measureText(label)
            val rect = RectF(
                28f * strokeScale,
                height - (92f * strokeScale),
                28f * strokeScale + textW + padH * 2f,
                height - (28f * strokeScale)
            )
            canvas.drawRoundRect(rect, 18f * strokeScale, 18f * strokeScale, badgePaint)
            canvas.drawText(label, rect.left + padH, rect.bottom - padV, textPaint)
        }
    }

    private fun drawHairlineAndFadeShaveZones(
        canvas: Canvas,
        leftCorner: PointF,
        rightCorner: PointF,
        uXx: Float,
        uXy: Float,
        uYx: Float,
        uYy: Float,
        faceH: Float,
        cheekW: Float,
        strokeScale: Float,
        hairStyle: HairStyle,
        showLeft: Boolean,
        showRight: Boolean,
        includeFrontLine: Boolean = true
    ) {
        if (includeFrontLine) {
            val upper = listOf(leftCorner, rightCorner)
            val lower = shiftList(upper, uYx * (faceH * 0.044f), uYy * (faceH * 0.044f))
            drawShaveZone(canvas, buildBandPath(upper, lower, smooth = false), strokeScale, "SHAVE", false)
        }

        if (hairStyle == HairStyle.NONE) return

        val hsName = hairStyle.name.uppercase(Locale.US)
        val isHighFade = hsName.contains("HIGH") || hsName.contains("UNDER") || hsName.contains("SKIN")
        val isMidFade = hsName.contains("MID")
        val isFade = isHighFade || isMidFade || hsName.contains("FADE") || hsName.contains("TAPER")
        val bandTopOffset = when {
            isHighFade -> -faceH * 0.08f
            isMidFade -> 0f
            else -> faceH * 0.05f
        }
        val bandBottomOffset = when {
            isHighFade -> faceH * 0.24f
            isMidFade -> faceH * 0.22f
            else -> faceH * 0.20f
        }
        val sideWidth = cheekW * (if (isHighFade) 0.14f else 0.11f)
        val label = if (isFade) "FADE" else "SHAVE"

        fun drawSideBand(corner: PointF, dir: Float) {
            val innerTop = PointF(corner.x + uYx * bandTopOffset, corner.y + uYy * bandTopOffset)
            val innerBot = PointF(corner.x + uYx * bandBottomOffset, corner.y + uYy * bandBottomOffset)
            val outerTop = PointF(innerTop.x + uXx * sideWidth * dir, innerTop.y + uXy * sideWidth * dir)
            val outerBot = PointF(innerBot.x + uXx * sideWidth * dir, innerBot.y + uXy * sideWidth * dir)
            val path = buildBandPath(listOf(innerTop, outerTop), listOf(innerBot, outerBot), smooth = false)
            drawShaveZone(canvas, path, strokeScale, label, isFadeZone = isFade)
        }

        if (showLeft) drawSideBand(leftCorner, -1f)
        if (showRight) drawSideBand(rightCorner, 1f)
    }

    private fun buildSideBeardArea(
        jaw: List<PointF>,
        lip: List<PointF>,
        cheek: List<PointF>,
        smooth: Boolean
    ): Path = Path().apply {
        moveTo(jaw.first().x, jaw.first().y)
        if (smooth) {
            appendSmooth(this, jaw)
            lineTo(lip.first().x, lip.first().y)
            appendSmooth(this, lip)
            appendSmooth(this, cheek.asReversed())
        } else {
            jaw.drop(1).forEach { lineTo(it.x, it.y) }
            lip.forEach { lineTo(it.x, it.y) }
            cheek.asReversed().forEach { lineTo(it.x, it.y) }
        }
        close()
    }

    private fun buildMustachePath(
        upper: List<PointF>,
        lower: List<PointF>,
        uXx: Float,
        uXy: Float,
        uYx: Float,
        uYy: Float,
        flareOut: Float,
        flareDown: Float
    ): Path {
        val flaredUpper = upper.mapIndexed { i, p ->
            when (i) {
                0 -> PointF(p.x - uXx * flareOut + uYx * flareDown, p.y - uXy * flareOut + uYy * flareDown)
                upper.lastIndex -> PointF(p.x + uXx * flareOut + uYx * flareDown, p.y + uXy * flareOut + uYy * flareDown)
                else -> p
            }
        }
        return buildBandPath(flaredUpper, lower, smooth = true)
    }

    private fun drawBeardKeepZone(
        canvas: Canvas,
        area: Path,
        jawPath: Path,
        cheekPath: Path,
        edgeColor: Int,
        cheekColor: Int,
        topAlpha: Int,
        bottomAlpha: Int,
        strokeWidth: Float,
        sharp: Boolean
    ) {
        softFill(canvas, area, colorHairDark, topAlpha, bottomAlpha)
        if (sharp) {
            val crispPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.SQUARE
                strokeJoin = Paint.Join.MITER
                this.strokeWidth = strokeWidth
            }
            crispPaint.color = edgeColor
            crispPaint.alpha = 235
            canvas.drawPath(jawPath, crispPaint)
            crispPaint.color = cheekColor
            canvas.drawPath(cheekPath, crispPaint)
        } else {
            glowStroke(canvas, jawPath, edgeColor, strokeWidth)
            glowStroke(canvas, cheekPath, cheekColor, strokeWidth)
        }
    }

    private fun drawFadeKeepZone(
        canvas: Canvas,
        area: Path,
        jawPath: Path,
        cheekPath: Path,
        strokeScale: Float
    ) {
        val box = RectF()
        area.computeBounds(box, true)
        val rgb = colorHairDark and 0x00FFFFFF
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = android.graphics.LinearGradient(
                0f, box.top, 0f, box.bottom + 1f,
                intArrayOf((10 shl 24) or rgb, (65 shl 24) or rgb, (150 shl 24) or rgb),
                floatArrayOf(0f, 0.45f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(area, paint)
        glowStroke(canvas, jawPath, colorCyan, 3.6f * strokeScale)
        glowStroke(canvas, cheekPath, colorAmber, 2.2f * strokeScale)
    }

    private fun drawShaveZone(
        canvas: Canvas,
        path: Path,
        strokeScale: Float,
        label: String?,
        isFadeZone: Boolean
    ) {
        if (path.isEmpty) return
        val box = RectF()
        path.computeBounds(box, true)
        if (box.width() <= 1f || box.height() <= 1f || box.width() > 4000f || box.height() > 4000f) return

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colorShaveRed
            alpha = if (isFadeZone) 38 else 64
        }
        val hatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * strokeScale
            color = colorShaveRed
            alpha = if (isFadeZone) 48 else 86
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f * strokeScale
            color = colorShaveRed
            alpha = if (isFadeZone) 155 else 215
            pathEffect = DashPathEffect(floatArrayOf(12f * strokeScale, 8f * strokeScale), 0f)
        }

        canvas.drawPath(path, fillPaint)
        val step = (18f * strokeScale).coerceAtLeast(10f)
        val diag = box.height()
        canvas.save()
        canvas.clipPath(path)
        var x = box.left - diag
        while (x < box.right + diag) {
            canvas.drawLine(x, box.bottom, x + diag, box.top, hatchPaint)
            x += step
        }
        canvas.restore()
        canvas.drawPath(path, strokePaint)

        if (!label.isNullOrEmpty() && box.width() >= 76f * strokeScale && box.height() >= 30f * strokeScale) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorWhite
                textSize = 16f * strokeScale
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            val textW = textPaint.measureText(label)
            val padH = 9f * strokeScale
            val pillH = 22f * strokeScale
            val cx = box.centerX()
            val cy = box.centerY()
            val pill = RectF(cx - textW * 0.5f - padH, cy - pillH * 0.5f, cx + textW * 0.5f + padH, cy + pillH * 0.5f)
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = colorShaveRed
                alpha = if (isFadeZone) 145 else 190
            }
            canvas.drawRoundRect(pill, 8f * strokeScale, 8f * strokeScale, badgePaint)
            canvas.drawText(label, cx, cy + 5.5f * strokeScale, textPaint)
        }
    }

    private fun subtractKeep(target: Path, keep: Path) {
        if (!target.isEmpty && !keep.isEmpty) {
            target.op(keep, Path.Op.DIFFERENCE)
        }
    }

    private fun shiftList(points: List<PointF>, dx: Float, dy: Float): List<PointF> =
        points.map { PointF(it.x + dx, it.y + dy) }

    private fun buildBandPath(upper: List<PointF>, lower: List<PointF>, smooth: Boolean): Path = Path().apply {
        moveTo(upper.first().x, upper.first().y)
        if (smooth) appendSmooth(this, upper) else upper.drop(1).forEach { lineTo(it.x, it.y) }
        lineTo(lower.last().x, lower.last().y)
        if (smooth) appendSmooth(this, lower.asReversed()) else lower.asReversed().drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }

    private fun straightOpen(p: List<PointF>) = Path().apply {
        moveTo(p[0].x, p[0].y)
        p.drop(1).forEach { lineTo(it.x, it.y) }
    }

    // Catmull-Rom as cubics; the path must already be at p[0]
    private fun appendSmooth(path: Path, p: List<PointF>) {
        for (i in 0 until p.size - 1) {
            val a = p[maxOf(i - 1, 0)]
            val b = p[i]
            val c = p[i + 1]
            val d = p[minOf(i + 2, p.size - 1)]
            path.cubicTo(
                b.x + (c.x - a.x) / 6f, b.y + (c.y - a.y) / 6f,
                c.x - (d.x - b.x) / 6f, c.y - (d.y - b.y) / 6f,
                c.x, c.y
            )
        }
    }

    private fun smoothOpen(p: List<PointF>) = Path().apply {
        moveTo(p[0].x, p[0].y)
        appendSmooth(this, p)
    }

    private fun smoothClosed(p: List<PointF>) = Path().apply {
        val n = p.size
        moveTo(p[0].x, p[0].y)
        for (i in 0 until n) {
            val a = p[(i + n - 1) % n]
            val b = p[i]
            val c = p[(i + 1) % n]
            val d = p[(i + 2) % n]
            cubicTo(
                b.x + (c.x - a.x) / 6f, b.y + (c.y - a.y) / 6f,
                c.x - (d.x - b.x) / 6f, c.y - (d.y - b.y) / 6f,
                c.x, c.y
            )
        }
        close()
    }

    private fun softFill(canvas: Canvas, path: Path, color: Int, topAlpha: Int, bottomAlpha: Int) {
        val box = RectF()
        path.computeBounds(box, true)
        val rgb = color and 0x00FFFFFF
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = android.graphics.LinearGradient(
                0f, box.top, 0f, box.bottom + 1f,
                (topAlpha shl 24) or rgb,
                (bottomAlpha shl 24) or rgb,
                android.graphics.Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(path, paint)
    }

    // Wide faint blurred stroke for the feather, then a thin crisp edge
    private fun glowStroke(canvas: Canvas, path: Path, color: Int, width: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.color = color
        }
        paint.alpha = 60
        paint.strokeWidth = width * 3.5f
        paint.maskFilter = android.graphics.BlurMaskFilter(width * 2f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        canvas.drawPath(path, paint)
        paint.maskFilter = null
        paint.alpha = 220
        paint.strokeWidth = width
        canvas.drawPath(path, paint)
    }

    private fun drawPolyline(
        canvas: Canvas,
        points: List<PointF>,
        color: Int,
        strokeWidth: Float,
        paint: Paint
    ) {
        if (points.size < 2) return
        val path = Path().apply {
            moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
        }
        paint.color = color
        paint.strokeWidth = strokeWidth
        canvas.drawPath(path, paint)
    }
}
