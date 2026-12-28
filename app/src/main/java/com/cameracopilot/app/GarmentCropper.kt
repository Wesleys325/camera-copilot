package com.cameracopilot.app

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class CropResult(
    val croppedFile: File,
    val usedAutoMask: Boolean
)

object GarmentCropper {
    suspend fun autoCutoutAndCrop(
        source: Bitmap,
        destFile: File,
        paddingRatio: Float = 0.05f,
        maxEdgePx: Int = 1080,
        colorTolerance: Int = 52
    ): CropResult = withContext(Dispatchers.IO) {
        val workMax = 1280
        val longestIn = max(source.width, source.height)
        val working = if (longestIn > workMax) {
            val r = workMax.toFloat() / longestIn.toFloat()
            Bitmap.createScaledBitmap(
                source,
                (source.width * r).toInt().coerceAtLeast(1),
                (source.height * r).toInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }

        val argb = if (working.config == Bitmap.Config.ARGB_8888 && working.isMutable) {
            working
        } else {
            working.copy(Bitmap.Config.ARGB_8888, true)
        }

        val w = argb.width
        val h = argb.height
        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)

        var alreadyHasTransparency = false
        for (i in pixels.indices) {
            if (((pixels[i] ushr 24) and 0xFF) < 240) {
                alreadyHasTransparency = true
                break
            }
        }

        if (!alreadyHasTransparency && w > 8 && h > 8) {
            val corners = intArrayOf(
                pixels[0],
                pixels[w - 1],
                pixels[(h - 1) * w],
                pixels[(h - 1) * w + (w - 1)]
            )
            var bgR = 0; var bgG = 0; var bgB = 0
            for (c in corners) {
                bgR += Color.red(c)
                bgG += Color.green(c)
                bgB += Color.blue(c)
            }
            bgR /= 4; bgG /= 4; bgB /= 4

            val visited = BooleanArray(w * h)
            val queue = IntArray(w * h)
            var head = 0
            var tail = 0

            fun isBg(color: Int): Boolean {
                val dr = Color.red(color) - bgR
                val dg = Color.green(color) - bgG
                val db = Color.blue(color) - bgB
                return sqrt((dr * dr + dg * dg + db * db).toDouble()) <= colorTolerance
            }

            fun enqueueIfBg(x: Int, y: Int) {
                val idx = y * w + x
                if (!visited[idx] && isBg(pixels[idx])) {
                    visited[idx] = true
                    queue[tail++] = idx
                }
            }

            for (x in 0 until w) {
                enqueueIfBg(x, 0)
                enqueueIfBg(x, h - 1)
            }
            for (y in 0 until h) {
                enqueueIfBg(0, y)
                enqueueIfBg(w - 1, y)
            }

            var removed = 0
            while (head < tail) {
                val idx = queue[head++]
                pixels[idx] = pixels[idx] and 0x00FFFFFF
                removed++
                val cx = idx % w
                val cy = idx / w
                if (cx > 0) enqueueIfBg(cx - 1, cy)
                if (cx + 1 < w) enqueueIfBg(cx + 1, cy)
                if (cy > 0) enqueueIfBg(cx, cy - 1)
                if (cy + 1 < h) enqueueIfBg(cx, cy + 1)
            }

            val keptRatio = 1f - (removed.toFloat() / (w * h).toFloat())
            if (keptRatio in 0.04f..0.95f) {
                argb.setPixels(pixels, 0, w, 0, 0, w, h)
            }
        }

        cropTightWithPadding(argb, destFile, paddingRatio, maxEdgePx)
    }

    suspend fun cropTightWithPadding(
        source: Bitmap,
        destFile: File,
        paddingRatio: Float = 0.05f,
        maxEdgePx: Int = 1080
    ): CropResult = withContext(Dispatchers.IO) {
        val w = source.width
        val h = source.height
        val hasAlpha = source.hasAlpha()

        var minX = w
        var minY = h
        var maxX = 0
        var maxY = 0
        var foundForeground = false

        if (hasAlpha) {
            val row = IntArray(w)
            for (y in 0 until h) {
                source.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    val alpha = (row[x] ushr 24) and 0xFF
                    if (alpha > 16) {
                        foundForeground = true
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
        }

        val cropped = if (foundForeground && maxX > minX && maxY > minY) {
            val bw = maxX - minX + 1
            val bh = maxY - minY + 1
            val padX = (bw * paddingRatio).toInt()
            val padY = (bh * paddingRatio).toInt()
            val left = max(0, minX - padX)
            val top = max(0, minY - padY)
            val right = min(w, maxX + padX + 1)
            val bottom = min(h, maxY + padY + 1)
            Bitmap.createBitmap(source, left, top, right - left, bottom - top)
        } else {
            source
        }

        val longest = max(cropped.width, cropped.height)
        val scaled = if (longest > maxEdgePx) {
            val ratio = maxEdgePx.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                cropped,
                (cropped.width * ratio).toInt().coerceAtLeast(1),
                (cropped.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            cropped
        }

        destFile.parentFile?.mkdirs()
        FileOutputStream(destFile).use { out ->
            val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSLESS
            } else {
                Bitmap.CompressFormat.PNG
            }
            scaled.compress(fmt, 95, out)
        }
        CropResult(destFile, usedAutoMask = foundForeground && (maxX - minX < w - 2 || maxY - minY < h - 2))
    }
}
