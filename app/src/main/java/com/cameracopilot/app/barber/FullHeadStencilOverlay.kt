package com.cameracopilot.app.barber

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp

@Composable
fun FullHeadStencilOverlay(
    angle: HeadAngle,
    template: StyleTemplate,
    transform: TemplateTransform,
    faceAnchor: FaceAnchor,
    selectedZoneId: String?,
    onGesture: (panX: Float, panY: Float, zoom: Float, rotation: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val dash = PathEffect.dashPathEffect(floatArrayOf(16f, 10f), 0f)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(transform.isLocked) {
                if (!transform.isLocked) {
                    detectTransformGestures { _, pan, zoom, rotation ->
                        onGesture(pan.x, pan.y, zoom, rotation)
                    }
                }
            }
    ) {
        val useAnchor = angle.usesFaceTracking && transform.trackFace && faceAnchor.isDetected && faceAnchor.faceWidth > 40f
        val baseCx = if (useAnchor) {
            if (transform.isMirrored) size.width - faceAnchor.centerX else faceAnchor.centerX
        } else size.width * 0.5f
        val baseCy = if (useAnchor) faceAnchor.centerY else size.height * 0.43f
        val baseW = if (useAnchor) faceAnchor.faceWidth else size.width * 0.50f
        val baseH = if (useAnchor) faceAnchor.faceHeight else baseW * 1.28f
        val baseRoll = if (useAnchor) {
            if (transform.isMirrored) -faceAnchor.rollDeg else faceAnchor.rollDeg
        } else 0f

        val cx = baseCx + transform.offsetX
        val cy = baseCy + transform.offsetY
        val w = baseW * transform.scale
        val h = baseH * transform.scale
        val top = cy - h * 0.5f
        val left = cx - w * 0.5f
        val right = cx + w * 0.5f
        val a = transform.opacity

        withTransform({
            rotate(degrees = baseRoll + transform.rotationDeg, pivot = Offset(cx, cy))
        }) {
            // Vertical center symmetry line
            drawLine(
                color = Color.White.copy(alpha = 0.45f * a),
                start = Offset(cx, top - h * 0.60f),
                end = Offset(cx, top + h * 1.15f),
                strokeWidth = 2f,
                pathEffect = dash
            )

            when (angle) {
                HeadAngle.BACK_NAPE -> {
                    // Full-Head Back / Nape Stencil: Crown curve + Drop Fade + Crisp Neckline Arch
                    val crownY = top - h * 0.45f
                    val fadeY = top + h * (template.fadeHeightNorm + 0.16f)
                    val napeY = top + h * 0.84f

                    val backHead = Path().apply {
                        moveTo(left - w * 0.08f, napeY)
                        cubicTo(
                            left - w * 0.18f, crownY,
                            right + w * 0.18f, crownY,
                            right + w * 0.08f, napeY
                        )
                    }
                    drawPath(backHead, Color(0xFF38BDF8).copy(alpha = 0.9f * a), style = Stroke(4f, cap = StrokeCap.Round))

                    // Drop-fade arc across occipital bone
                    val fadeArc = Path().apply {
                        moveTo(left - w * 0.06f, fadeY + h * 0.06f)
                        cubicTo(cx - w * 0.25f, fadeY - h * 0.08f, cx + w * 0.25f, fadeY - h * 0.08f, right + w * 0.06f, fadeY + h * 0.06f)
                    }
                    drawPath(fadeArc, Color(0xFFFBBF24).copy(alpha = 0.95f * a), style = Stroke(4f, pathEffect = dash))

                    // Blocked / Tapered Neckline guide
                    drawLine(
                        color = Color(0xFF4ADE80).copy(alpha = 0.95f * a),
                        start = Offset(left + w * 0.12f, napeY),
                        end = Offset(right - w * 0.12f, napeY),
                        strokeWidth = 4.5f,
                        cap = StrokeCap.Round
                    )
                }

                HeadAngle.LEFT_SIDE, HeadAngle.RIGHT_SIDE -> {
                    // Side Profile Stencil: C-Cup Temple + Ear Arc + Drop Fade
                    val fadeY = top + h * (template.fadeHeightNorm + 0.06f)
                    val sideArc = Path().apply {
                        moveTo(left - w * 0.05f, fadeY + h * 0.20f)
                        cubicTo(cx - w * 0.2f, fadeY - h * 0.12f, cx + w * 0.2f, fadeY - h * 0.12f, right + w * 0.05f, fadeY + h * 0.28f)
                    }
                    drawPath(sideArc, Color(0xFFFBBF24).copy(alpha = 0.95f * a), style = Stroke(4.5f, pathEffect = dash))

                    // C-Cup / Sideburn crisp vertical guide
                    val cCupX = if (angle == HeadAngle.LEFT_SIDE) left + w * 0.22f else right - w * 0.22f
                    drawLine(
                        color = Color.Cyan.copy(alpha = 0.9f * a),
                        start = Offset(cCupX, top + h * 0.05f),
                        end = Offset(cCupX, top + h * 0.56f),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )
                }

                HeadAngle.FRONT -> {
                    // Front Hairline + Crown + Fade Curve
                    if (template.hasHairGuide) {
                        val crownY = top - h * 0.52f
                        val hairlineY = top + h * 0.02f
                        val fadeY = top + h * template.fadeHeightNorm

                        val crownPath = Path().apply {
                            moveTo(left - w * 0.06f, fadeY + h * 0.22f)
                            cubicTo(
                                left - w * 0.14f, crownY + h * 0.10f,
                                right + w * 0.14f, crownY + h * 0.10f,
                                right + w * 0.06f, fadeY + h * 0.22f
                            )
                        }
                        drawPath(crownPath, Color(0xFF38BDF8).copy(alpha = 0.85f * a), style = Stroke(4f, cap = StrokeCap.Round))

                        drawLine(
                            color = Color.Cyan.copy(alpha = 0.95f * a),
                            start = Offset(left + w * 0.12f, hairlineY),
                            end = Offset(right - w * 0.12f, hairlineY),
                            strokeWidth = 3.5f,
                            cap = StrokeCap.Round
                        )

                        val fadePath = Path().apply {
                            moveTo(left - w * 0.08f, fadeY + h * 0.06f)
                            cubicTo(cx - w * 0.2f, fadeY - h * 0.06f, cx + w * 0.2f, fadeY - h * 0.06f, right + w * 0.08f, fadeY + h * 0.06f)
                        }
                        drawPath(fadePath, Color(0xFFFBBF24).copy(alpha = 0.95f * a), style = Stroke(4f, pathEffect = dash))
                    }

                    // Beard Cheek-Line & Neck-Line Stencil
                    if (template.hasBeardGuide) {
                        val cheekY = top + h * template.cheekLineNorm
                        val neckY = top + h * template.neckLineNorm
                        val chinY = top + h * 0.97f
                        val beard = Path().apply {
                            moveTo(left + w * 0.02f, cheekY - h * 0.10f)
                            cubicTo(left + w * 0.14f, cheekY + h * 0.06f, cx - w * 0.24f, cheekY + h * 0.14f, cx - w * 0.16f, cheekY + h * 0.15f)
                            lineTo(cx + w * 0.16f, cheekY + h * 0.15f)
                            cubicTo(cx + w * 0.24f, cheekY + h * 0.14f, right - w * 0.14f, cheekY + h * 0.06f, right - w * 0.02f, cheekY - h * 0.10f)
                            cubicTo(right + w * 0.02f, chinY, cx + w * 0.24f, neckY, cx, neckY)
                            cubicTo(cx - w * 0.24f, neckY, left - w * 0.02f, chinY, left + w * 0.02f, cheekY - h * 0.10f)
                        }
                        drawPath(beard, Color(0xFFC084FC).copy(alpha = 0.18f * a))
                        drawPath(beard, Color(0xFFD8B4FE).copy(alpha = 0.95f * a), style = Stroke(4f, cap = StrokeCap.Round))
                    }
                }
            }

            // Guard-Comb Zone Bands + Right-Edge Callout Pills
            template.zones.forEach { zone ->
                val isSel = zone.id == selectedZoneId
                val yTop = top + h * zone.topNorm
                val yBot = top + h * zone.bottomNorm
                val yMid = (yTop + yBot) * 0.5f
                val bandW = w * 0.13f
                val bandAlpha = if (isSel) 0.44f * a else 0.18f * a

                drawRoundRect(
                    color = zone.color.copy(alpha = bandAlpha),
                    topLeft = Offset(left - bandW * 0.6f, yTop),
                    size = Size(bandW, (yBot - yTop).coerceAtLeast(14f)),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                drawRoundRect(
                    color = zone.color.copy(alpha = bandAlpha),
                    topLeft = Offset(right - bandW * 0.4f, yTop),
                    size = Size(bandW, (yBot - yTop).coerceAtLeast(14f)),
                    cornerRadius = CornerRadius(10f, 10f)
                )

                val badge = "${zone.guard.code} ${zone.lever.shortLabel}"
                val textRes = textMeasurer.measure(
                    text = badge,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = if (isSel) 12.sp else 11.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                    )
                )
                val pillX = (right + w * 0.12f).coerceAtMost(size.width - textRes.size.width - 24f)
                val pillY = yMid - textRes.size.height * 0.5f
                val pillRect = Rect(pillX - 9f, pillY - 5f, pillX + textRes.size.width + 9f, pillY + textRes.size.height + 5f)

                drawLine(
                    color = zone.color.copy(alpha = 0.85f * a),
                    start = Offset(right + bandW * 0.5f, yMid),
                    end = Offset(pillRect.left, yMid),
                    strokeWidth = if (isSel) 3f else 1.8f
                )
                drawRoundRect(
                    color = Color(0xCC0D1117),
                    topLeft = Offset(pillRect.left, pillRect.top),
                    size = pillRect.size,
                    cornerRadius = CornerRadius(12f, 12f)
                )
                drawRoundRect(
                    color = zone.color.copy(alpha = if (isSel) 1f else 0.7f),
                    topLeft = Offset(pillRect.left, pillRect.top),
                    size = pillRect.size,
                    cornerRadius = CornerRadius(12f, 12f),
                    style = Stroke(if (isSel) 3f else 1.5f)
                )
                drawText(textRes, topLeft = Offset(pillX, pillY))
            }
        }
    }
}
