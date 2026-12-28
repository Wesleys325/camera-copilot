package com.cameracopilot.app

import android.graphics.Bitmap
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

data class CropResult(
    val croppedFile: File,
    val usedAutoMask: Boolean
)

object GarmentCropper {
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
            val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.PNG
            scaled.compress(fmt, 95, out)
        }
        CropResult(destFile, usedAutoMask = foundForeground)
    }
}
