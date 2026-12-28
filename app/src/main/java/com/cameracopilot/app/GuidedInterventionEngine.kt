package com.cameracopilot.app

import kotlin.math.abs

enum class InterventionTier { SOFT_GUIDE_CYAN, WARNING_NUDGE_AMBER, HARD_STOP_RED }

data class GuardBandSpec(
    val guardLabel: String,
    val zoneName: String,
    val colorHex: Long
)

data class InterventionState(
    val tier: InterventionTier,
    val message: String,
    val overlayPausedForOcclusion: Boolean = false,
    val asymmetryMm: Float = 0f,
    val lockedFrames: Int = 0
)

object GuidedInterventionEngine {
    const val LOCK_FRAME_THRESHOLD = 30
    const val AMBER_VARIANCE_MM = 4.0f

    val defaultFadeBands = listOf(
        GuardBandSpec("#0 Trimmer", "Neckline / Edge", 0xFF38BDF8),
        GuardBandSpec("#0.5 Open", "Low Fade", 0xFF34D399),
        GuardBandSpec("#1", "Mid Taper", 0xFFFBBF24),
        GuardBandSpec("#2", "Bulk Blend", 0xFFF97316),
        GuardBandSpec("#3", "Crown Transition", 0xFFA78BFA)
    )

    fun evaluateSymmetry(
        leftHeightMm: Float,
        rightHeightMm: Float,
        stableFrames: Int,
        handOrClipperOccluded: Boolean
    ): InterventionState {
        if (handOrClipperOccluded) {
            return InterventionState(
                tier = InterventionTier.SOFT_GUIDE_CYAN,
                message = "Hand/clipper detected — guides paused cleanly.",
                overlayPausedForOcclusion = true,
                lockedFrames = stableFrames
            )
        }
        val diff = abs(leftHeightMm - rightHeightMm)
        return when {
            stableFrames < LOCK_FRAME_THRESHOLD -> InterventionState(
                tier = InterventionTier.SOFT_GUIDE_CYAN,
                message = "Hold steady to lock splines ($stableFrames/$LOCK_FRAME_THRESHOLD frames)",
                lockedFrames = stableFrames
            )
            diff > AMBER_VARIANCE_MM -> InterventionState(
                tier = InterventionTier.WARNING_NUDGE_AMBER,
                message = "Check symmetry: ${"%.1f".format(diff)} mm variance between sides.",
                asymmetryMm = diff,
                lockedFrames = stableFrames
            )
            else -> InterventionState(
                tier = InterventionTier.SOFT_GUIDE_CYAN,
                message = "Splines locked — follow directional pass arrows.",
                asymmetryMm = diff,
                lockedFrames = stableFrames
            )
        }
    }
}
