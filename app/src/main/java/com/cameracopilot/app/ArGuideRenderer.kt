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
        drawCaptureStamp: Boolean
    ) {
        if (!frame.hasFace || frame.points.size < 455) return

        val scale = maxOf(
            width / frame.frameWidth.toFloat(),
            height / frame.frameHeight.toFloat()
        )
        val scaledW = frame.frameWidth * scale
        val scaledH = frame.frameHeight * scale
        val offsetX = (width - scaledW) / 2f
        val offsetY = (height - scaledH) / 2f

        fun pt(idx: Int): PointF {
            val p = frame.points[idx]
            return PointF(p.x * scaledW + offsetX, p.y * scaledH + offsetY)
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

        // 1. Symmetrical Line-Up & C-Cups (tightened + adjustable Width slider)
        if (mode == GuideMode.SYMMETRICAL_HAIRLINE || mode == GuideMode.FULL_BARBER_GRID) {
            val ax = foreheadTop.x + uYx * (faceH * hairlineOffset)
            val ay = foreheadTop.y + uYy * (faceH * hairlineOffset)
            val leftScale = (1f + yawRatio * 0.65f).coerceIn(0.65f, 1.15f)
            val rightScale = (1f - yawRatio * 0.65f).coerceIn(0.65f, 1.15f)

            val lcx = ax - uXx * (templeHalfW * leftScale)
            val lcy = ay - uXy * (templeHalfW * leftScale)
            val rcx = ax + uXx * (templeHalfW * rightScale)
            val rcy = ay + uXy * (templeHalfW * rightScale)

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
            // Foreshorten far-side anchor smoothly when head turns 3/4
            val highClamp = (1f - dir * yawRatio * 1.15f).coerceIn(0.38f, 1.05f)
            val lowClamp = (1f + dir * yawRatio * 1.15f).coerceIn(0.45f, 1.08f)

            val hx = foreheadTop.x + uYx * (faceH * (hairlineOffset - 0.05f)) + uXx * (templeHalfW * 0.64f * dir * highClamp)
            val hy = foreheadTop.y + uYy * (faceH * (hairlineOffset - 0.05f)) + uXy * (templeHalfW * 0.64f * dir * highClamp)
            val lx = foreheadTop.x + uYx * (faceH * (hairlineOffset + 0.10f)) - uXx * (templeHalfW * 0.98f * dir * lowClamp)
            val ly = foreheadTop.y + uYy * (faceH * (hairlineOffset + 0.10f)) - uXy * (templeHalfW * 0.98f * dir * lowClamp)
            val sx = lx + uYx * (faceH * 0.40f) - uXx * (templeHalfW * 0.08f * dir * lowClamp)
            val sy = ly + uYy * (faceH * 0.40f) - uXy * (templeHalfW * 0.08f * dir * lowClamp)
            val px = hx - uYx * (faceH * 0.18f) - uXx * (templeHalfW * 0.12f * dir * highClamp)
            val py = hy - uYy * (faceH * 0.18f) - uXy * (templeHalfW * 0.12f * dir * highClamp)

            val path = Path().apply {
                moveTo(hx, hy)
                quadTo((hx + lx) * 0.5f, (hy + ly) * 0.5f - faceH * 0.04f, lx, ly)
                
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

        // 3. Men's Beard Trim Guide (Full Box / Thin Jaw / Clean Goatee)
        if (mode == GuideMode.BEARD_JAWLINE || mode == GuideMode.FULL_BARBER_GRID) {
            val activeBeard = if (mode == GuideMode.FULL_BARBER_GRID) BeardStyle.FULL_BOX else beardStyle
            val aIsLeft = cheekA.x <= cheekB.x
            val hideLeft = yawRatio < -0.14f
            val hideRight = yawRatio > 0.14f
            val showA = !(if (aIsLeft) hideLeft else hideRight)
            val showB = !(if (aIsLeft) hideRight else hideLeft)
            fun line(color: Int, width: Float, vararg ids: Int) =
                drawPolyline(canvas, ids.map { pt(it) }, color, width * strokeScale, linePaint)

            when (activeBeard) {
                BeardStyle.FULL_BOX -> {
                    if (showA) {
                        line(colorCyan, 5f, 234, 93, 132, 58, 172, 136, 150, 149, 176, 148, 152)
                        line(colorEmerald, 5f, 234, 123, 205, 61)
                    }
                    if (showB) {
                        line(colorCyan, 5f, 152, 377, 400, 378, 379, 365, 397, 288, 361, 323, 454)
                        line(colorEmerald, 5f, 454, 352, 425, 291)
                    }
                }
                BeardStyle.THIN_JAW -> {
                    if (showA) {
                        line(colorCyan, 5f, 234, 132, 172, 136, 150, 149, 176, 148, 152)
                        line(colorEmerald, 4.5f, 234, 132, 58, 138, 212, 61)
                    }
                    if (showB) {
                        line(colorCyan, 5f, 152, 377, 400, 378, 379, 365, 397, 361, 454)
                        line(colorEmerald, 4.5f, 454, 361, 288, 367, 432, 291)
                    }
                }
                BeardStyle.GOATEE -> {
                    // Clean connected mustache + sharp chin box
                    val box = listOf(
                        pt(61), pt(185), pt(0), pt(409), pt(291),
                        pt(432), pt(378), pt(377), pt(152), pt(148), pt(149), pt(212), pt(61)
                    )
                    drawPolyline(canvas, box, colorEmerald, 5.5f * strokeScale, linePaint)
                    val innerLip = listOf(pt(61), pt(17), pt(291))
                    drawPolyline(canvas, innerLip, colorCyan, 3.5f * strokeScale, linePaint)
                }
            }
        }

        // 4. 4 Live Eyebrow Shapes (Soft Arch / High Arch / Straight / Feathered)
        if (mode == GuideMode.BROW_ARCH || mode == GuideMode.FULL_BARBER_GRID) {
            val activeBrow = if (mode == GuideMode.FULL_BARBER_GRID) BrowStyle.SOFT_ARCH else browStyle
            val liftFactor = when (activeBrow) {
                BrowStyle.SOFT_ARCH -> 0.0f
                BrowStyle.HIGH_ARCH -> -0.028f
                BrowStyle.STRAIGHT -> 0.014f
                BrowStyle.FEATHERED -> -0.012f
            }
            fun drawStyledBrow(indices: IntArray, lower: IntArray) {
                val rawPts = indices.indices.map { i ->
                    val u = pt(indices[i])
                    val l = pt(lower[i])
                    PointF(u.x * 0.65f + l.x * 0.35f, u.y * 0.65f + l.y * 0.35f)
                }
                val adjusted = rawPts.mapIndexed { idx, p ->
                    val archBoost = if (idx == 2) liftFactor * faceH else if (idx == 1 || idx == 3) liftFactor * 0.5f * faceH else 0f
                    PointF(p.x + uYx * archBoost, p.y + uYy * archBoost)
                }
                val browColor = when (activeBrow) {
                    BrowStyle.HIGH_ARCH -> colorMagenta
                    BrowStyle.STRAIGHT -> colorCyan
                    BrowStyle.FEATHERED -> colorGold
                    BrowStyle.SOFT_ARCH -> colorAmber
                }
                drawPolyline(canvas, adjusted, browColor, 5.5f * strokeScale, linePaint)
                if (activeBrow == BrowStyle.FEATHERED) {
                    // Subtle feathered upward hair-stroke ticks
                    linePaint.strokeWidth = 2.4f * strokeScale
                    for (p in adjusted) {
                        canvas.drawLine(p.x, p.y, p.x - uYx * (faceH * 0.025f), p.y - uYy * (faceH * 0.025f), linePaint)
                    }
                }
                dotPaint.color = colorWhite
                canvas.drawCircle(adjusted.first().x, adjusted.first().y, 4.5f * strokeScale, dotPaint)
                canvas.drawCircle(adjusted[2].x, adjusted[2].y, 5f * strokeScale, dotPaint)
                canvas.drawCircle(adjusted.last().x, adjusted.last().y, 4.5f * strokeScale, dotPaint)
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
                // Cheekbone contour hollows
                drawZone(listOf(pt(234), pt(123), pt(205), pt(207), pt(132)), true)
                drawZone(listOf(pt(454), pt(352), pt(425), pt(427), pt(361)), true)
                // Upper cheekbone highlights
                drawZone(listOf(pt(116), pt(117), pt(118), pt(101), pt(123)), false)
                drawZone(listOf(pt(345), pt(346), pt(347), pt(330), pt(352)), false)
            }

            if (shadingStep == ShadingStep.ALL || shadingStep == ShadingStep.NOSE) {
                // Nose bridge side shading lines + bright center ridge
                linePaint.color = colorContour
                linePaint.alpha = 190
                linePaint.strokeWidth = 9f * strokeScale
                drawPolyline(canvas, listOf(pt(193), pt(122), pt(196), pt(219)), colorContour, 8f * strokeScale, linePaint)
                drawPolyline(canvas, listOf(pt(417), pt(351), pt(419), pt(439)), colorContour, 8f * strokeScale, linePaint)
                linePaint.alpha = 215
                drawPolyline(canvas, listOf(pt(168), pt(6), pt(197), pt(195), pt(5), pt(4)), colorHighlight, 7f * strokeScale, linePaint)
            }

            if (shadingStep == ShadingStep.ALL || shadingStep == ShadingStep.FRAME) {
                // Temple contour + jawline contour + forehead/chin highlight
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
