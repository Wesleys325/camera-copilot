package com.cameracopilot.app

enum class GuideMode(val label: String) {
    SYMMETRICAL_HAIRLINE("Line-Up"),
    ASYMMETRICAL_CONTOUR("Asym Cut"),
    BEARD_JAWLINE("Beard"),
    BROW_ARCH("Brows"),
    FULL_BARBER_GRID("Full Grid")
}

data class FacePoint(val x: Float, val y: Float)

data class FaceOverlayFrame(
    val points: List<FacePoint> = emptyList(),
    val frameWidth: Int = 1,
    val frameHeight: Int = 1,
    val headScreenRollDegrees: Float = 0f,
    val hasFace: Boolean = false
)
