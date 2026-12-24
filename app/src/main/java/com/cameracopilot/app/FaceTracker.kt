package com.cameracopilot.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.atan2

class FaceTracker(
    context: Context,
    private val onResult: (FaceOverlayFrame) -> Unit,
    private val onError: (String) -> Unit
) {
    private var landmarker: FaceLandmarker? = null
    private val closed = AtomicBoolean(false)
    private val inFlight = AtomicBoolean(false)
    private val lastSubmittedMs = AtomicLong(0L)
    private var lastTimestampMs = 0L

    init {
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("face_landmarker.task")
                .build()

            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setMinFaceDetectionConfidence(0.5f)
                .setMinFacePresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setNumFaces(1)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setResultListener { result: FaceLandmarkerResult, input: MPImage ->
                    inFlight.set(false)
                    handleResult(result, input.width, input.height)
                }
                .setErrorListener { err: RuntimeException ->
                    inFlight.set(false)
                    onError(err.message ?: "Tracker runtime error")
                }
                .build()

            landmarker = FaceLandmarker.createFromOptions(context, options)
        } catch (t: Throwable) {
            onError("Model load failed: ${t.message ?: "unknown error"}")
        }
    }

    fun analyzeFrame(imageProxy: ImageProxy, mirrorHorizontally: Boolean) {
        if (closed.get() || landmarker == null) {
            imageProxy.close()
            return
        }
        val now = SystemClock.uptimeMillis()
        if (inFlight.get() && (now - lastSubmittedMs.get()) < 500L) {
            imageProxy.close()
            return
        }

        var rawBitmap: Bitmap? = null
        var uprightBitmap: Bitmap? = null
        var mpImage: MPImage? = null
        var submitted = false

        try {
            rawBitmap = imageProxy.toBitmap()
            val crop = imageProxy.cropRect
            val left = crop.left.coerceIn(0, (rawBitmap.width - 1).coerceAtLeast(0))
            val top = crop.top.coerceIn(0, (rawBitmap.height - 1).coerceAtLeast(0))
            val cropW = crop.width().coerceIn(1, (rawBitmap.width - left).coerceAtLeast(1))
            val cropH = crop.height().coerceIn(1, (rawBitmap.height - top).coerceAtLeast(1))

            val rotation = imageProxy.imageInfo.rotationDegrees.toFloat()
            val matrix = Matrix().apply {
                if (rotation != 0f) postRotate(rotation)
                if (mirrorHorizontally) postScale(-1f, 1f)
            }
            uprightBitmap = Bitmap.createBitmap(
                rawBitmap, left, top, cropW, cropH, matrix, false
            )

            mpImage = BitmapImageBuilder(uprightBitmap).build()
            val ts = if (now <= lastTimestampMs) lastTimestampMs + 1L else now
            lastTimestampMs = ts
            lastSubmittedMs.set(now)
            inFlight.set(true)
            landmarker?.detectAsync(mpImage, ts)
            submitted = true
        } catch (t: Throwable) {
            inFlight.set(false)
            try { mpImage?.close() } catch (_: Throwable) {}
            if (!submitted && uprightBitmap != null && uprightBitmap !== rawBitmap && !uprightBitmap.isRecycled) {
                uprightBitmap.recycle()
            }
            onError(t.message ?: "Frame error")
        } finally {
            if (rawBitmap != null && rawBitmap !== uprightBitmap && !rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }
            imageProxy.close()
        }
    }

    private fun handleResult(result: FaceLandmarkerResult, width: Int, height: Int) {
        val faces = result.faceLandmarks()
        if (faces.isEmpty()) {
            onResult(FaceOverlayFrame(frameWidth = width, frameHeight = height, hasFace = false))
            return
        }
        val lm = faces[0]
        val pts = ArrayList<FacePoint>(lm.size)
        for (p in lm) {
            pts.add(FacePoint(p.x(), p.y()))
        }
        val roll = if (pts.size > 263) {
            val e1 = pts[33]
            val e2 = pts[263]
            val screenLeft = if (e1.x <= e2.x) e1 else e2
            val screenRight = if (e1.x <= e2.x) e2 else e1
            val dx = (screenRight.x - screenLeft.x) * width
            val dy = (screenRight.y - screenLeft.y) * height
            Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        } else 0f

        onResult(
            FaceOverlayFrame(
                points = pts,
                frameWidth = width.coerceAtLeast(1),
                frameHeight = height.coerceAtLeast(1),
                headScreenRollDegrees = roll,
                hasFace = true
            )
        )
    }

    fun close() {
        if (closed.compareAndSet(false, true)) {
            inFlight.set(false)
            try { landmarker?.close() } catch (_: Throwable) {}
            landmarker = null
        }
    }
}
