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
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class HandTracker(
    context: Context,
    private val onResult: (HandOverlayFrame) -> Unit,
    private val onError: (String) -> Unit
) {
    private var landmarker: HandLandmarker? = null
    private val closed = AtomicBoolean(false)
    private val inFlight = AtomicBoolean(false)
    private val lastSubmittedMs = AtomicLong(0L)
    private var lastTimestampMs = 0L

    init {
        try {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath("hand_landmarker.task")
                .build()

            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setMinHandDetectionConfidence(0.5f)
                .setMinHandPresenceConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setNumHands(2)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setResultListener { result: HandLandmarkerResult, input: MPImage ->
                    inFlight.set(false)
                    handleResult(result, input.width, input.height)
                }
                .setErrorListener { err: RuntimeException ->
                    inFlight.set(false)
                    onError(err.message ?: "Hand tracker runtime error")
                }
                .build()

            landmarker = HandLandmarker.createFromOptions(context, options)
        } catch (t: Throwable) {
            onError("Hand model load failed: ${t.message ?: "unknown error"}")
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
            onError(t.message ?: "Hand frame error")
        } finally {
            if (rawBitmap != null && rawBitmap !== uprightBitmap && !rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }
            imageProxy.close()
        }
    }

    private fun handleResult(result: HandLandmarkerResult, width: Int, height: Int) {
        val rawHands = result.landmarks()
        if (rawHands.isEmpty()) {
            onResult(HandOverlayFrame(frameWidth = width, frameHeight = height, hasHand = false))
            return
        }
        val mappedHands = rawHands.map { hand ->
            hand.map { lm -> FacePoint(lm.x(), lm.y()) }
        }
        onResult(
            HandOverlayFrame(
                hands = mappedHands,
                frameWidth = width.coerceAtLeast(1),
                frameHeight = height.coerceAtLeast(1),
                hasHand = true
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
