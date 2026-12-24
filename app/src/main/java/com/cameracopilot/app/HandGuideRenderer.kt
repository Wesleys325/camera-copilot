package com.cameracopilot.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import kotlin.math.hypot

object HandGuideRenderer {

    private val fingerPairs = listOf(
        Triple(3, 4, true),    // Thumb
        Triple(7, 8, false),   // Index
        Triple(11, 12, false), // Middle
        Triple(15, 16, false), // Ring
        Triple(19, 20, false)  // Pinky
    )

    fun drawNails(
        canvas: Canvas,
        width: Float,
        height: Float,
        frame: HandOverlayFrame,
        shape: NailShape,
        pattern: NailPattern,
        drawCaptureStamp: Boolean
    ) {
        if (!frame.hasHand || frame.hands.isEmpty()) return

        val scale = maxOf(
            width / frame.frameWidth.toFloat(),
            height / frame.frameHeight.toFloat()
        )
        val scaledW = frame.frameWidth * scale
        val scaledH = frame.frameHeight * scale
        val offsetX = (width - scaledW) / 2f
        val offsetY = (height - scaledH) / 2f
        val strokeScale = (minOf(width, height) / 1080f).coerceIn(0.85f, 2.0f)

        val baseColor = Color.parseColor(pattern.baseHex)
        val accentColor = Color.parseColor(pattern.accentHex)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = baseColor
            alpha = 225
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
            alpha = 235
        }
        val accentStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accentColor
            strokeCap = Paint.Cap.ROUND
        }
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(170, 255, 255, 255)
            strokeWidth = 2.4f * strokeScale
        }
        val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(145, 255, 255, 255)
            strokeCap = Paint.Cap.ROUND
        }

        for (hand in frame.hands) {
            if (hand.size < 21) continue
            fun pt(idx: Int): PointF {
                val p = hand[idx]
                return PointF(p.x * scaledW + offsetX, p.y * scaledH + offsetY)
            }

            for ((dipIdx, tipIdx, isThumb) in fingerPairs) {
                val dip = pt(dipIdx)
                val tip = pt(tipIdx)
                val dx = tip.x - dip.x
                val dy = tip.y - dip.y
                val segLen = hypot(dx, dy).coerceAtLeast(10f)
                val ux = dx / segLen
                val uy = dy / segLen
                val px = -uy
                val py = ux

                val nailBaseOffset = segLen * 0.36f
                val nailLen = segLen * if (shape == NailShape.STILETTO) 0.92f else 0.78f
                val halfW = segLen * if (isThumb) 0.32f else 0.24f

                val bx = tip.x - ux * nailBaseOffset
                val by = tip.y - uy * nailBaseOffset
                val tx = bx + ux * nailLen
                val ty = by + uy * nailLen

                val blX = bx - px * halfW
                val blY = by - py * halfW
                val brX = bx + px * halfW
                val brY = by + py * halfW

                val nailPath = Path()
                when (shape) {
                    NailShape.SQUARE -> {
                        val tlX = tx - px * (halfW * 0.96f)
                        val tlY = ty - py * (halfW * 0.96f)
                        val trX = tx + px * (halfW * 0.96f)
                        val trY = ty + py * (halfW * 0.96f)
                        nailPath.moveTo(blX, blY)
                        nailPath.lineTo(tlX, tlY)
                        nailPath.lineTo(trX, trY)
                        nailPath.lineTo(brX, brY)
                        nailPath.quadTo(bx - ux * (halfW * 0.35f), by - uy * (halfW * 0.35f), blX, blY)
                    }
                    NailShape.COFFIN -> {
                        val tlX = tx - px * (halfW * 0.56f)
                        val tlY = ty - py * (halfW * 0.56f)
                        val trX = tx + px * (halfW * 0.56f)
                        val trY = ty + py * (halfW * 0.56f)
                        nailPath.moveTo(blX, blY)
                        nailPath.lineTo(tlX, tlY)
                        nailPath.lineTo(trX, trY)
                        nailPath.lineTo(brX, brY)
                        nailPath.quadTo(bx - ux * (halfW * 0.35f), by - uy * (halfW * 0.35f), blX, blY)
                    }
                    NailShape.STILETTO -> {
                        val midLX = bx + ux * (nailLen * 0.45f) - px * (halfW * 0.85f)
                        val midLY = by + uy * (nailLen * 0.45f) - py * (halfW * 0.85f)
                        val midRX = bx + ux * (nailLen * 0.45f) + px * (halfW * 0.85f)
                        val midRY = by + uy * (nailLen * 0.45f) + py * (halfW * 0.85f)
                        nailPath.moveTo(blX, blY)
                        nailPath.quadTo(midLX, midLY, tx, ty)
                        nailPath.quadTo(midRX, midRY, brX, brY)
                        nailPath.quadTo(bx - ux * (halfW * 0.35f), by - uy * (halfW * 0.35f), blX, blY)
                    }
                    NailShape.ALMOND -> {
                        val midLX = bx + ux * (nailLen * 0.72f) - px * (halfW * 0.92f)
                        val midLY = by + uy * (nailLen * 0.72f) - py * (halfW * 0.92f)
                        val midRX = bx + ux * (nailLen * 0.72f) + px * (halfW * 0.92f)
                        val midRY = by + uy * (nailLen * 0.72f) + py * (halfW * 0.92f)
                        nailPath.moveTo(blX, blY)
                        nailPath.quadTo(midLX, midLY, tx, ty)
                        nailPath.quadTo(midRX, midRY, brX, brY)
                        nailPath.quadTo(bx - ux * (halfW * 0.35f), by - uy * (halfW * 0.35f), blX, blY)
                    }
                }
                nailPath.close()

                canvas.save()
                canvas.clipPath(nailPath)
                canvas.drawPath(nailPath, fillPaint)

                // Pattern accents clipped neatly inside the nail silhouette
                when (pattern) {
                    NailPattern.FRENCH -> {
                        val bandStart = nailLen * 0.68f
                        val fx1 = bx + ux * bandStart - px * (halfW * 1.2f)
                        val fy1 = by + uy * bandStart - py * (halfW * 1.2f)
                        val fx2 = bx + ux * bandStart + px * (halfW * 1.2f)
                        val fy2 = by + uy * bandStart + py * (halfW * 1.2f)
                        val tipPath = Path().apply {
                            moveTo(fx1, fy1)
                            quadTo(
                                bx + ux * (bandStart - halfW * 0.25f),
                                by + uy * (bandStart - halfW * 0.25f),
                                fx2, fy2
                            )
                            lineTo(tx + px * (halfW * 1.2f), ty + py * (halfW * 1.2f))
                            lineTo(tx - px * (halfW * 1.2f), ty - py * (halfW * 1.2f))
                            close()
                        }
                        canvas.drawPath(tipPath, accentPaint)
                    }
                    NailPattern.MARBLE -> {
                        accentStroke.strokeWidth = 2.6f * strokeScale
                        canvas.drawLine(
                            bx - px * halfW * 0.6f, by - py * halfW * 0.6f,
                            bx + ux * nailLen * 0.85f + px * halfW * 0.55f,
                            by + uy * nailLen * 0.85f + py * halfW * 0.55f,
                            accentStroke
                        )
                        canvas.drawLine(
                            bx + ux * nailLen * 0.3f + px * halfW * 0.6f,
                            by + uy * nailLen * 0.3f + py * halfW * 0.6f,
                            bx + ux * nailLen * 0.72f - px * halfW * 0.45f,
                            by + uy * nailLen * 0.72f - py * halfW * 0.45f,
                            accentStroke
                        )
                    }
                    NailPattern.FLORAL -> {
                        val cx = bx + ux * (nailLen * 0.52f)
                        val cy = by + uy * (nailLen * 0.52f)
                        val r = (halfW * 0.26f).coerceAtLeast(3f)
                        canvas.drawCircle(cx - px * r, cy - py * r, r, accentPaint)
                        canvas.drawCircle(cx + px * r, cy + py * r, r, accentPaint)
                        canvas.drawCircle(cx + ux * r, cy + uy * r, r, accentPaint)
                        canvas.drawCircle(cx - ux * r, cy - uy * r, r, accentPaint)
                    }
                    NailPattern.CHROME, NailPattern.RUBY -> {
                        glossPaint.strokeWidth = (halfW * 0.28f).coerceAtLeast(2.5f)
                        canvas.drawLine(
                            bx + ux * (nailLen * 0.18f) - px * (halfW * 0.35f),
                            by + uy * (nailLen * 0.18f) - py * (halfW * 0.35f),
                            bx + ux * (nailLen * 0.82f) - px * (halfW * 0.25f),
                            by + uy * (nailLen * 0.82f) - py * (halfW * 0.25f),
                            glossPaint
                        )
                    }
                }
                canvas.restore()
                canvas.drawPath(nailPath, rimPaint)
            }
        }

        if (drawCaptureStamp) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 28f * strokeScale
                isFakeBoldText = true
            }
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(185, 11, 17, 32)
                style = Paint.Style.FILL
            }
            val label = "Camera CoPilot  |  Nails: ${shape.label} • ${pattern.label}"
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
}
