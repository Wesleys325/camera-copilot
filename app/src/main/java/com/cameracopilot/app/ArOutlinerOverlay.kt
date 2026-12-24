package com.cameracopilot.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas

@Composable
fun ArOutlinerOverlay(
    faceFrame: FaceOverlayFrame,
    handFrame: HandOverlayFrame,
    mode: GuideMode,
    hairlineOffset: Float,
    templeWidthScale: Float,
    asymFlipRight: Boolean,
    beardStyle: BeardStyle,
    browStyle: BrowStyle,
    shadingStep: ShadingStep,
    earringStyle: EarringStyle,
    nailShape: NailShape,
    nailPattern: NailPattern,
    trueHeadRollDegrees: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        if (mode == GuideMode.NAILS) {
            HandGuideRenderer.drawNails(
                canvas = drawContext.canvas.nativeCanvas,
                width = size.width,
                height = size.height,
                frame = handFrame,
                shape = nailShape,
                pattern = nailPattern,
                drawCaptureStamp = false
            )
        } else {
            ArGuideRenderer.drawGuides(
                canvas = drawContext.canvas.nativeCanvas,
                width = size.width,
                height = size.height,
                frame = faceFrame,
                mode = mode,
                hairlineOffset = hairlineOffset,
                templeWidthScale = templeWidthScale,
                asymFlipRight = asymFlipRight,
                beardStyle = beardStyle,
                browStyle = browStyle,
                shadingStep = shadingStep,
                earringStyle = earringStyle,
                trueHeadRollDegrees = trueHeadRollDegrees,
                drawCaptureStamp = false
            )
        }
    }
}
