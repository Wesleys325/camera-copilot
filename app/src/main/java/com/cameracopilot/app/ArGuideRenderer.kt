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
    private val colorWhite = Color.WHITE

    fun drawGuides(
        canvas: Canvas,
        width: Float,
        height: Float,
        frame: FaceOverlayFrame,
        mode: GuideMode,
        hairlineOffset: Float,
        asymFlipRight: Boolean,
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
        val faceH = hypot(chin.x - foreheadTop.x, chin.y - foreheadTop.y).coerceAtLeast(1f)
        val templeA = pt(54)
        val templeB = pt(284)
        val templeHalfW = hypot(templeB.x - templeA.x, templeB.y - templeA.y) * 0.56f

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

        if (mode == GuideMode.SYMMETRICAL_HAIRLINE || mode == GuideMode.FULL_BARBER_GRID) {
            val ax = foreheadTop.x + uYx * (faceH * hairlineOffset)
            val ay = foreheadTop.y + uYy * (faceH * hairlineOffset)
            val lcx = ax - uXx * templeHalfW
            val lcy = ay - uXy * templeHalfW
            val rcx = ax + uXx * templeHalfW
            val rcy = ay + uXy * templeHalfW

            linePaint.color = levelColor
            linePaint.strokeWidth = 6f * strokeScale
            canvas.drawLine(lcx, lcy, rcx, rcy, linePaint)

            linePaint.strokeWidth = 5f * strokeScale
            canvas.drawLine(lcx, lcy, lcx + uYx * (faceH * 0.19f), lcy + uYy * (faceH * 0.19f), linePaint)
            canvas.drawLine(rcx, rcy, rcx + uYx * (faceH * 0.19f), rcy + uYy * (faceH * 0.19f), linePaint)

            dotPaint.color = colorWhite
            canvas.drawCircle(ax, ay, 6f * strokeScale, dotPaint)
            dotPaint.color = levelColor
            canvas.drawCircle(lcx, lcy, 7f * strokeScale, dotPaint)
            canvas.drawCircle(rcx, rcy, 7f * strokeScale, dotPaint)
        }

        if (mode == GuideMode.ASYMMETRICAL_CONTOUR) {
            val dir = if (asymFlipRight) 1f else -1f
            val hx = foreheadTop.x + uYx * (faceH * (hairlineOffset - 0.06f)) + uXx * (templeHalfW * 0.65f * dir)
            val hy = foreheadTop.y + uYy * (faceH * (hairlineOffset - 0.06f)) + uXy * (templeHalfW * 0.65f * dir)
            val lx = foreheadTop.x + uYx * (faceH * (hairlineOffset + 0.11f)) - uXx * (templeHalfW * 1.05f * dir)
            val ly = foreheadTop.y + uYy * (faceH * (hairlineOffset + 0.11f)) - uXy * (templeHalfW * 1.05f * dir)
            val sx = lx + uYx * (faceH * 0.42f) - uXx * (templeHalfW * 0.12f * dir)
            val sy = ly + uYy * (faceH * 0.42f) - uXy * (templeHalfW * 0.12f * dir)
            val px = hx - uYx * (faceH * 0.20f) - uXx * (templeHalfW * 0.15f * dir)
            val py = hy - uYy * (faceH * 0.20f) - uXy * (templeHalfW * 0.15f * dir)

            val path = Path().apply {
                moveTo(hx, hy)
                quadTo((hx + lx) * 0.5f, (hy + ly) * 0.5f - faceH * 0.05f, lx, ly)
                lineTo(sx, sy)
            }
            linePaint.color = colorMagenta
            linePaint.strokeWidth = 6f * strokeScale
            canvas.drawPath(path, linePaint)

            dashedPaint.color = colorCyan
            dashedPaint.alpha = 255
            dashedPaint.strokeWidth = 5f * strokeScale
            canvas.drawLine(hx, hy, px, py, dashedPaint)

            dotPaint.color = colorWhite
            canvas.drawCircle(hx, hy, 8f * strokeScale, dotPaint)
            dotPaint.color = colorMagenta
            canvas.drawCircle(lx, ly, 7f * strokeScale, dotPaint)
        }

        if (mode == GuideMode.BEARD_JAWLINE || mode == GuideMode.FULL_BARBER_GRID) {
            val jawIndices = intArrayOf(
                234, 93, 132, 58, 172, 136, 150, 149, 176, 148,
                152, 377, 400, 378, 379, 365, 397, 288, 361, 323, 454
            )
            drawPolyline(canvas, jawIndices.map { pt(it) }, colorCyan, 5f * strokeScale, linePaint)
            drawPolyline(canvas, listOf(pt(234), pt(123), pt(205), pt(61)), colorEmerald, 5f * strokeScale, linePaint)
            drawPolyline(canvas, listOf(pt(454), pt(352), pt(425), pt(291)), colorEmerald, 5f * strokeScale, linePaint)
        }

        if (mode == GuideMode.BROW_ARCH || mode == GuideMode.FULL_BARBER_GRID) {
            drawPolyline(canvas, intArrayOf(70, 63, 105, 66, 107).map { pt(it) }, colorAmber, 5f * strokeScale, linePaint)
            drawPolyline(canvas, intArrayOf(300, 293, 334, 296, 336).map { pt(it) }, colorAmber, 5f * strokeScale, linePaint)
            dotPaint.color = colorWhite
            listOf(107, 105, 70, 336, 334, 300).forEach { idx ->
                val p = pt(idx)
                canvas.drawCircle(p.x, p.y, 5f * strokeScale, dotPaint)
            }
            val bStart = pt(70)
            val bEnd = pt(300)
            dashedPaint.color = levelColor
            dashedPaint.alpha = 185
            dashedPaint.strokeWidth = 2.5f * strokeScale
            canvas.drawLine(bStart.x, bStart.y, bEnd.x, bEnd.y, dashedPaint)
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
