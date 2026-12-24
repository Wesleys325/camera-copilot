package com.cameracopilot.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Locale

object CaptureUtils {
    fun saveBitmapToPublicGallery(context: Context, bitmap: Bitmap): String {
        val resolver = context.contentResolver
        var insertedUri: Uri? = null
        return try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                .format(System.currentTimeMillis())
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "CameraCoPilot_$stamp.jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CameraCoPilot")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return "Gallery save failed: MediaStore rejected entry"
            insertedUri = uri

            val wrote = resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            } ?: false

            if (!wrote) {
                resolver.delete(uri, null, null)
                return "Gallery save failed: could not write image"
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, done, null, null)
            }
            "Saved look to Pictures/CameraCoPilot"
        } catch (t: Throwable) {
            insertedUri?.let {
                try { resolver.delete(it, null, null) } catch (_: Throwable) {}
            }
            "Save failed: ${t.message ?: "unknown error"}"
        }
    }
}
