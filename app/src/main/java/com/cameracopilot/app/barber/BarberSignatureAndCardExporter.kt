package com.cameracopilot.app.barber

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Path as APath
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SignatureStroke(val points: List<Offset>)

@Composable
fun BarberSignaturePad(
    strokes: List<SignatureStroke>,
    onStartStroke: (Offset) -> Unit,
    onDragStroke: (Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    ComposeCanvas(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF141922))
            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset -> onStartStroke(offset) },
                    onDrag = { change, _ ->
                        change.consume()
                        onDragStroke(change.position)
                    }
                )
            }
    ) {
        // Subtle signature baseline
        drawLine(
            color = Color(0xFF334155),
            start = Offset(24f, size.height * 0.78f),
            end = Offset(size.width - 24f, size.height * 0.78f),
            strokeWidth = 2f
        )

        strokes.forEach { stroke ->
            if (stroke.points.size >= 2) {
                val p = Path().apply {
                    moveTo(stroke.points.first().x, stroke.points.first().y)
                    for (i in 1 until stroke.points.size) {
                        lineTo(stroke.points[i].x, stroke.points[i].y)
                    }
                }
                drawPath(
                    path = p,
                    color = Color(0xFF38BDF8),
                    style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

object ClientCutCardExporter {

    fun renderBeforeAfterCard(
        before: Bitmap?,
        after: Bitmap?,
        template: StyleTemplate,
        faceShape: FaceShape,
        shopName: String,
        barberName: String,
        signatureStrokes: List<SignatureStroke>
    ): Bitmap {
        val width = 1080
        val height = 1350
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Dark luxury barber card background
        canvas.drawColor(AColor.parseColor("#0B0F17"))

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.parseColor("#94A3B8")
            textSize = 26f
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.parseColor("#38BDF8")
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.parseColor("#161D29")
        }

        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        canvas.drawText(shopName.ifBlank { "Camera CoPilot Barber" }, 48f, 76f, titlePaint)
        canvas.drawText("${template.name}  •  ${faceShape.label} Face  •  $dateStr", 48f, 118f, subPaint)

        // Before & After image slots
        val slotTop = 152f
        val slotHeight = 620f
        val leftSlot = RectF(48f, slotTop, 524f, slotTop + slotHeight)
        val rightSlot = RectF(556f, slotTop, 1032f, slotTop + slotHeight)

        drawPhotoSlot(canvas, leftSlot, before, "BEFORE", boxPaint, accentPaint)
        drawPhotoSlot(canvas, rightSlot, after, "AFTER", boxPaint, accentPaint)

        // Guard-Comb Cut Recipe Summary
        val recipeTop = 804f
        canvas.drawRoundRect(RectF(48f, recipeTop, 1032f, 1066f), 24f, 24f, boxPaint)
        canvas.drawText("CUT SPECS & GUARD COMBS", 76f, recipeTop + 48f, accentPaint)

        val zonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AColor.parseColor("#E2E8F0")
            textSize = 25f
        }
        template.zones.sortedBy { it.stepOrder }.take(6).forEachIndexed { idx, z ->
            val col = idx % 2
            val row = idx / 2
            val x = if (col == 0) 76f else 560f
            val y = recipeTop + 98f + (row * 54f)
            canvas.drawText("${z.stepOrder}. ${z.name}: ${z.guard.code} (${z.lever.shortLabel})", x, y, zonePaint)
        }

        // Barber Signature Box at bottom
        val sigTop = 1094f
        val sigRect = RectF(48f, sigTop, 1032f, 1304f)
        canvas.drawRoundRect(sigRect, 24f, 24f, boxPaint)
        canvas.drawText("SIGNED BY: ${barberName.ifBlank { "Master Barber" }}", 76f, sigTop + 46f, subPaint)

        if (signatureStrokes.isNotEmpty()) {
            // Normalize drawn pad strokes neatly into signature area
            val allPts = signatureStrokes.flatMap { it.points }
            val minX = allPts.minOfOrNull { it.x } ?: 0f
            val maxX = (allPts.maxOfOrNull { it.x } ?: 1f).coerceAtLeast(minX + 1f)
            val minY = allPts.minOfOrNull { it.y } ?: 0f
            val maxY = (allPts.maxOfOrNull { it.y } ?: 1f).coerceAtLeast(minY + 1f)

            val targetW = 460f
            val targetH = 115f
            val scale = minOf(targetW / (maxX - minX), targetH / (maxY - minY))
            val startX = 520f
            val startY = sigTop + 62f

            val sigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AColor.parseColor("#38BDF8")
                style = Paint.Style.STROKE
                strokeWidth = 7f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            signatureStrokes.forEach { stroke ->
                if (stroke.points.size >= 2) {
                    val path = APath()
                    val first = stroke.points.first()
                    path.moveTo(startX + (first.x - minX) * scale, startY + (first.y - minY) * scale)
                    for (i in 1 until stroke.points.size) {
                        val pt = stroke.points[i]
                        path.lineTo(startX + (pt.x - minX) * scale, startY + (pt.y - minY) * scale)
                    }
                    canvas.drawPath(path, sigPaint)
                }
            }
        } else {
            canvas.drawText(barberName.ifBlank { "Master Barber" }, 560f, sigTop + 135f, accentPaint)
        }

        canvas.drawText("Verified on test pass • Camera CoPilot", 76f, sigTop + 180f, subPaint)
        return out
    }

    private fun drawPhotoSlot(
        canvas: Canvas,
        slot: RectF,
        bmp: Bitmap?,
        label: String,
        bgPaint: Paint,
        labelPaint: Paint
    ) {
        canvas.drawRoundRect(slot, 22f, 22f, bgPaint)
        if (bmp != null) {
            // Center-crop bitmap into slot
            val srcRatio = bmp.width.toFloat() / bmp.height.toFloat()
            val dstRatio = slot.width() / slot.height()
            val srcRect = if (srcRatio > dstRatio) {
                val cropW = (bmp.height * dstRatio).toInt()
                val left = (bmp.width - cropW) / 2
                Rect(left, 0, left + cropW, bmp.height)
            } else {
                val cropH = (bmp.width / dstRatio).toInt()
                val top = (bmp.height - cropH) / 2
                Rect(0, top, bmp.width, top + cropH)
            }
            canvas.drawBitmap(bmp, srcRect, slot, null)
        } else {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AColor.parseColor("#64748B")
                textSize = 32f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("No $label Photo", slot.centerX(), slot.centerY(), emptyPaint)
        }

        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AColor.parseColor("#CC0B0F17") }
        canvas.drawRoundRect(RectF(slot.left + 18f, slot.top + 18f, slot.left + 190f, slot.top + 68f), 14f, 14f, pillBg)
        canvas.drawText(label, slot.left + 38f, slot.top + 54f, labelPaint)
    }

    fun shareCardToClient(context: Context, cardBitmap: Bitmap, shopName: String) {
        val dir = File(context.cacheDir, "cut_cards").apply { mkdirs() }
        val outFile = File(dir, "cut_card_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            cardBitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Fresh cut from $shopName — Before & After + your comb specs!")
            clipData = ClipData.newRawUri("Cut Card", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Send Cut Card to Client"))
    }
}
