package com.cameracopilot.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas

@Composable
fun ArOutlinerOverlay(
    frame: FaceOverlayFrame,
    mode: GuideMode,
    hairlineOffset: Float,
    asymFlipRight: Boolean,
    trueHeadRollDegrees: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        ArGuideRenderer.drawGuides(
            canvas = drawContext.canvas.nativeCanvas,
            width = size.width,
            height = size.height,
            frame = frame,
            mode = mode,
            hairlineOffset = hairlineOffset,
            asymFlipRight = asymFlipRight,
            trueHeadRollDegrees = trueHeadRollDegrees,
            drawCaptureStamp = false
        )
    }
}
