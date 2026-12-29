package com.cameracopilot.app.barber

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.hypot

enum class HeadAngle(val label: String, val voiceCue: String, val usesFaceTracking: Boolean) {
    FRONT("Front", "Face straight ahead for front alignment", true),
    LEFT_SIDE("Left Side", "Turn slightly to show the left temple and fade", true),
    RIGHT_SIDE("Right Side", "Turn slightly to show the right temple and fade", true),
    BACK_NAPE("Back / Nape", "Back and nape mode. Drag neckline guide and lock.", false)
}

enum class FaceShape(val label: String, val barberNote: String) {
    OVAL("Oval", "Balanced — suits almost any fade height or beard shape."),
    ROUND("Round", "Add crown height, keep sides tight, sharpen jaw edges."),
    SQUARE("Square", "Strong jaw — clean mid or low taper with softened corners."),
    OBLONG("Oblong", "Keep side fullness and avoid excessive height on top."),
    HEART("Heart", "Leave subtle temple weight and add chin beard fullness."),
    DIAMOND("Diamond", "Textured fringe and balanced chin anchor cheekbones.");

    fun next(): FaceShape = entries[(ordinal + 1) % entries.size]
}

enum class PickMode(val label: String) {
    COMBO("Hair + Beard"),
    HAIR("Hair Pick"),
    BEARD("Beard Pick")
}

enum class LeverPosition(val shortLabel: String) {
    CLOSED("Closed"),
    HALF("Half"),
    OPEN("Open"),
    FREEHAND("Freehand")
}

enum class GuardComb(val code: String, val mmLabel: String) {
    SKIN_ZERO("#0", "0.2 mm"),
    HALF("#0.5", "1.5 mm"),
    ONE("#1", "3 mm"),
    ONE_HALF("#1.5", "4.5 mm"),
    TWO("#2", "6 mm"),
    THREE("#3", "10 mm"),
    FOUR("#4", "13 mm"),
    SCISSORS("Scissor", "Over Comb");

    fun next(): GuardComb = entries[(ordinal + 1) % entries.size]
}

data class CutZone(
    val id: String,
    val name: String,
    val topNorm: Float,
    val bottomNorm: Float,
    val guard: GuardComb,
    val lever: LeverPosition,
    val color: Color,
    val stepOrder: Int,
    val tip: String
)

data class StyleTemplate(
    val id: String,
    val name: String,
    val hasHairGuide: Boolean,
    val hasBeardGuide: Boolean,
    val fadeHeightNorm: Float,
    val cheekLineNorm: Float,
    val neckLineNorm: Float,
    val zones: List<CutZone>
)

data class StyleRecommendation(
    val template: StyleTemplate,
    val matchScore: Int,
    val reason: String
)

data class FaceGeometrySample(
    val centerX: Float,
    val centerY: Float,
    val faceWidth: Float,
    val faceHeight: Float,
    val foreheadWidth: Float,
    val cheekboneWidth: Float,
    val jawWidth: Float,
    val leftHalfWidth: Float,
    val rightHalfWidth: Float,
    val rollDeg: Float,
    val yawDeg: Float,
    val pitchDeg: Float,
    val timestampMs: Long
)

data class FaceAnchor(
    val centerX: Float = 0f,
    val centerY: Float = 0f,
    val faceWidth: Float = 0f,
    val faceHeight: Float = 0f,
    val rollDeg: Float = 0f,
    val isDetected: Boolean = false
)

data class TemplateTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 0.78f,
    val isLocked: Boolean = false,
    val isMirrored: Boolean = true,
    val trackFace: Boolean = true
)

data class SymmetryMetrics(
    val isAligned: Boolean = false,
    val rollDeg: Float = 0f,
    val yawDeg: Float = 0f,
    val bilateralScorePct: Int = 0,
    val guidanceText: String = "Center head in frame",
    val voicePrompt: String = ""
)

data class AutoLockState(
    val enabled: Boolean = true,
    val progress: Float = 0f,
    val isAutoLocked: Boolean = false,
    val statusLabel: String = "Align head to auto-lock"
)

data class BarberSessionUiState(
    val activeAngle: HeadAngle = HeadAngle.FRONT,
    val useFrontCamera: Boolean = true,
    val voiceEnabled: Boolean = true,
    val pickMode: PickMode = PickMode.COMBO,
    val detectedShape: FaceShape = FaceShape.OVAL,
    val isManualShape: Boolean = false,
    val templates: List<StyleTemplate> = BuiltInBarberTemplates.all,
    val recommendations: List<StyleRecommendation> = emptyList(),
    val activeTemplate: StyleTemplate = BuiltInBarberTemplates.all.first(),
    val selectedZoneId: String? = BuiltInBarberTemplates.all.first().zones.firstOrNull()?.id,
    val faceAnchor: FaceAnchor = FaceAnchor(),
    val transform: TemplateTransform = TemplateTransform(),
    val symmetry: SymmetryMetrics = SymmetryMetrics(),
    val autoLock: AutoLockState = AutoLockState(),
    val beforePhoto: Bitmap? = null,
    val afterPhoto: Bitmap? = null,
    val angleSnapshots: Map<HeadAngle, Bitmap> = emptyMap(),
    val shopName: String = "Camera CoPilot Barber",
    val barberName: String = "Master Barber",
    val showCutStepsDialog: Boolean = false,
    val showFinishCardDialog: Boolean = false
)

object BuiltInBarberTemplates {
    val all: List<StyleTemplate> = listOf(
        StyleTemplate(
            id = "mid_skin_fade_boxed_beard",
            name = "Mid Skin Fade + Boxed Beard",
            hasHairGuide = true,
            hasBeardGuide = true,
            fadeHeightNorm = 0.06f,
            cheekLineNorm = 0.58f,
            neckLineNorm = 1.08f,
            zones = listOf(
                CutZone("top", "Crown / Top", -0.58f, -0.18f, GuardComb.THREE, LeverPosition.CLOSED, Color(0xFF38BDF8), 1, "Debulk crown cleanly with grain."),
                CutZone("base", "Skin Base", 0.22f, 0.36f, GuardComb.SKIN_ZERO, LeverPosition.CLOSED, Color(0xFFF87171), 2, "Set crisp full-head guideline around ears and nape."),
                CutZone("upper", "Upper Blend", -0.18f, 0.04f, GuardComb.ONE_HALF, LeverPosition.HALF, Color(0xFF4ADE80), 3, "Flick out at parietal ridge."),
                CutZone("fade", "Mid Fade", 0.04f, 0.22f, GuardComb.HALF, LeverPosition.OPEN, Color(0xFFFBBF24), 4, "C-motion flick to erase weight line."),
                CutZone("beard_bulk", "Beard Bulk", 0.58f, 0.92f, GuardComb.TWO, LeverPosition.CLOSED, Color(0xFFC084FC), 5, "Taper sideburn smoothly into #1.5."),
                CutZone("beard_neck", "Jaw & Neck", 0.92f, 1.08f, GuardComb.SKIN_ZERO, LeverPosition.CLOSED, Color(0xFFFB923C), 6, "Line two fingers above Adam's apple.")
            )
        ),
        StyleTemplate(
            id = "high_fade_sharp_goatee",
            name = "Mid-High Fade + Sharp Chin Box",
            hasHairGuide = true,
            hasBeardGuide = true,
            fadeHeightNorm = 0.00f,
            cheekLineNorm = 0.66f,
            neckLineNorm = 1.05f,
            zones = listOf(
                CutZone("top", "Crown / Top", -0.58f, -0.16f, GuardComb.TWO, LeverPosition.OPEN, Color(0xFF38BDF8), 1, "Keep top neat and compact."),
                CutZone("sides", "Tight Sides", 0.02f, 0.34f, GuardComb.SKIN_ZERO, LeverPosition.CLOSED, Color(0xFFF87171), 2, "Take sides tight around temples and back."),
                CutZone("blend", "High Blend", -0.16f, 0.02f, GuardComb.ONE, LeverPosition.HALF, Color(0xFF4ADE80), 3, "Soften ridge line cleanly."),
                CutZone("cheeks", "Clean Cheeks", 0.54f, 0.78f, GuardComb.SKIN_ZERO, LeverPosition.CLOSED, Color(0xFFFBBF24), 4, "Shave cheeks clean for sharp jawline."),
                CutZone("goatee", "Connected Goatee", 0.78f, 1.05f, GuardComb.ONE, LeverPosition.CLOSED, Color(0xFFC084FC), 5, "Crisp 3 mm outline around mouth and chin.")
            )
        ),
        StyleTemplate(
            id = "low_drop_taper_crop",
            name = "Low Drop Taper + Crop",
            hasHairGuide = true,
            hasBeardGuide = false,
            fadeHeightNorm = 0.20f,
            cheekLineNorm = 0.62f,
            neckLineNorm = 1.05f,
            zones = listOf(
                CutZone("top", "Textured Top", -0.58f, -0.10f, GuardComb.SCISSORS, LeverPosition.FREEHAND, Color(0xFF38BDF8), 1, "Point-cut fringe along brow guide."),
                CutZone("bulk", "Side & Back Bulk", -0.10f, 0.16f, GuardComb.TWO, LeverPosition.CLOSED, Color(0xFF4ADE80), 2, "Keep parietal weight square."),
                CutZone("drop", "Drop Taper", 0.16f, 0.30f, GuardComb.ONE, LeverPosition.OPEN, Color(0xFFFBBF24), 3, "Drop curve behind ears into nape."),
                CutZone("nape", "Nape & C-Cup", 0.30f, 0.42f, GuardComb.HALF, LeverPosition.CLOSED, Color(0xFFF87171), 4, "Crisp natural C-cup and tapered nape.")
            )
        ),
        StyleTemplate(
            id = "corporate_beard_sculpt",
            name = "Sharp Corporate Beard",
            hasHairGuide = false,
            hasBeardGuide = true,
            fadeHeightNorm = 0.15f,
            cheekLineNorm = 0.56f,
            neckLineNorm = 1.07f,
            zones = listOf(
                CutZone("sideburn", "Sideburn Fade", 0.36f, 0.56f, GuardComb.ONE, LeverPosition.OPEN, Color(0xFF38BDF8), 1, "Blend sideburn seamlessly into temple."),
                CutZone("cheek", "Cheek Line", 0.56f, 0.80f, GuardComb.TWO, LeverPosition.CLOSED, Color(0xFFC084FC), 2, "Straight diagonal cheek line to lip corner."),
                CutZone("chin", "Chin Fuller", 0.80f, 0.98f, GuardComb.THREE, LeverPosition.CLOSED, Color(0xFF4ADE80), 3, "Leave fuller chin to frame jaw."),
                CutZone("underjaw", "Under-Jaw Line", 0.98f, 1.08f, GuardComb.SKIN_ZERO, LeverPosition.CLOSED, Color(0xFFFB923C), 4, "Carve crisp neckline under jaw shadow.")
            )
        )
    )
}

class FullHeadBarberViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(BarberSessionUiState())
    val uiState: StateFlow<BarberSessionUiState> = _uiState.asStateFlow()

    private val emaAlpha = 0.25f
    private val shapeWindow = ArrayDeque<FaceShape>(15)
    private var steadyStartMs: Long? = null
    private var lastCenterX = 0f
    private var lastCenterY = 0f

    init {
        refreshRecommendations()
    }

    fun onGeometrySample(sample: FaceGeometrySample, onVoiceCue: (String, Boolean) -> Unit) {
        val state = _uiState.value
        if (!state.activeAngle.usesFaceTracking) return

        // 1. EMA smooth anchor
        val prev = state.faceAnchor
        val anchor = if (!prev.isDetected) {
            FaceAnchor(sample.centerX, sample.centerY, sample.faceWidth, sample.faceHeight, sample.rollDeg, true)
        } else {
            FaceAnchor(
                centerX = prev.centerX + emaAlpha * (sample.centerX - prev.centerX),
                centerY = prev.centerY + emaAlpha * (sample.centerY - prev.centerY),
                faceWidth = prev.faceWidth + emaAlpha * (sample.faceWidth - prev.faceWidth),
                faceHeight = prev.faceHeight + emaAlpha * (sample.faceHeight - prev.faceHeight),
                rollDeg = prev.rollDeg + emaAlpha * (sample.rollDeg - prev.rollDeg),
                isDetected = true
            )
        }

        // 2. Symmetry + voice direction cue (angle-aware)
        val symmetry = evaluateSymmetry(sample, state.activeAngle)

        // 3. Smoothed face shape (only update on front view unless manual)
        val shape = if (!state.isManualShape && state.activeAngle == HeadAngle.FRONT) {
            classifyShape(sample)
        } else state.detectedShape

        // 4. Hands-free Auto-Lock (850 ms steady)
        val wasLocked = state.transform.isLocked
        val autoLock = updateAutoLock(sample, symmetry, state.autoLock.enabled, wasLocked)
        val justAutoLocked = !wasLocked && autoLock.isAutoLocked

        if (justAutoLocked) {
            onVoiceCue("Locked! Ready to cut.", true)
        } else if (!wasLocked && symmetry.voicePrompt.isNotEmpty()) {
            onVoiceCue(symmetry.voicePrompt, false)
        }

        _uiState.update { cur ->
            val shapeChanged = shape != cur.detectedShape
            val recs = if (shapeChanged) computeRecommendations(shape, cur.pickMode, cur.templates) else cur.recommendations
            cur.copy(
                faceAnchor = anchor,
                symmetry = symmetry,
                detectedShape = shape,
                recommendations = recs,
                autoLock = autoLock,
                transform = if (justAutoLocked) cur.transform.copy(isLocked = true) else cur.transform
            )
        }
    }

    fun onFaceLost() {
        steadyStartMs = null
        _uiState.update { cur ->
            if (!cur.activeAngle.usesFaceTracking) return@update cur
            cur.copy(
                faceAnchor = cur.faceAnchor.copy(isDetected = false),
                autoLock = if (cur.transform.isLocked) cur.autoLock else cur.autoLock.copy(
                    progress = 0f,
                    statusLabel = "Position head inside frame"
                )
            )
        }
    }

    fun selectAngle(angle: HeadAngle, onVoiceCue: (String, Boolean) -> Unit) {
        steadyStartMs = null
        onVoiceCue(angle.voiceCue, true)
        _uiState.update { cur ->
            val switchToRear = angle == HeadAngle.BACK_NAPE
            cur.copy(
                activeAngle = angle,
                useFrontCamera = if (switchToRear) false else cur.useFrontCamera,
                transform = cur.transform.copy(
                    isLocked = false,
                    trackFace = angle.usesFaceTracking,
                    isMirrored = if (switchToRear) false else cur.useFrontCamera,
                    offsetX = 0f,
                    offsetY = 0f
                ),
                autoLock = cur.autoLock.copy(
                    progress = 0f,
                    isAutoLocked = false,
                    statusLabel = if (angle.usesFaceTracking) "Align head to auto-lock" else "Drag nape guide then tap Lock"
                )
            )
        }
    }

    fun toggleCameraLens() {
        _uiState.update { cur ->
            val nextFront = !cur.useFrontCamera
            cur.copy(
                useFrontCamera = nextFront,
                transform = cur.transform.copy(isMirrored = nextFront)
            )
        }
    }

    fun toggleVoice() {
        _uiState.update { it.copy(voiceEnabled = !it.voiceEnabled) }
    }

    fun toggleAutoLock() {
        steadyStartMs = null
        _uiState.update { cur ->
            val next = !cur.autoLock.enabled
            cur.copy(
                autoLock = cur.autoLock.copy(
                    enabled = next,
                    progress = 0f,
                    statusLabel = if (next) "Auto-Lock ON" else "Auto-Lock OFF"
                )
            )
        }
    }

    fun toggleLock() {
        steadyStartMs = null
        _uiState.update { cur ->
            val nextLocked = !cur.transform.isLocked
            cur.copy(
                transform = cur.transform.copy(isLocked = nextLocked),
                autoLock = cur.autoLock.copy(
                    isAutoLocked = nextLocked,
                    progress = if (nextLocked) 1f else 0f,
                    statusLabel = if (nextLocked) "LOCKED" else "Unlocked — drag or align"
                )
            )
        }
    }

    fun cycleFaceShape() {
        _uiState.update { cur ->
            val next = cur.detectedShape.next()
            cur.copy(
                detectedShape = next,
                isManualShape = true,
                recommendations = computeRecommendations(next, cur.pickMode, cur.templates)
            )
        }
    }

    fun setPickMode(mode: PickMode) {
        _uiState.update { cur ->
            val recs = computeRecommendations(cur.detectedShape, mode, cur.templates)
            val top = recs.firstOrNull()?.template ?: cur.activeTemplate
            cur.copy(
                pickMode = mode,
                recommendations = recs,
                activeTemplate = top,
                selectedZoneId = top.zones.firstOrNull()?.id
            )
        }
    }

    fun selectTemplate(template: StyleTemplate) {
        _uiState.update {
            it.copy(
                activeTemplate = template,
                selectedZoneId = template.zones.firstOrNull()?.id
            )
        }
    }

    fun applyGesture(panX: Float, panY: Float, zoom: Float, rotationDelta: Float) {
        _uiState.update { cur ->
            val t = cur.transform
            if (t.isLocked) return@update cur
            cur.copy(
                transform = t.copy(
                    offsetX = t.offsetX + panX,
                    offsetY = t.offsetY + panY,
                    scale = (t.scale * zoom).coerceIn(0.55f, 2.2f),
                    rotationDeg = (t.rotationDeg + rotationDelta).coerceIn(-35f, 35f)
                )
            )
        }
    }

    fun setOpacity(value: Float) {
        _uiState.update { it.copy(transform = it.transform.copy(opacity = value.coerceIn(0.18f, 1f))) }
    }

    fun resetTransform() {
        steadyStartMs = null
        _uiState.update { cur ->
            cur.copy(
                transform = cur.transform.copy(offsetX = 0f, offsetY = 0f, scale = 1f, rotationDeg = 0f, isLocked = false),
                autoLock = cur.autoLock.copy(progress = 0f, isAutoLocked = false, statusLabel = "Reset — ready")
            )
        }
    }

    fun selectOrCycleZone(zoneId: String) {
        _uiState.update { cur ->
            if (cur.selectedZoneId == zoneId) {
                val updated = cur.activeTemplate.zones.map { z ->
                    if (z.id == zoneId) z.copy(guard = z.guard.next()) else z
                }
                cur.copy(activeTemplate = cur.activeTemplate.copy(zones = updated))
            } else {
                cur.copy(selectedZoneId = zoneId)
            }
        }
    }

    fun cycleSelectedLever() {
        _uiState.update { cur ->
            val id = cur.selectedZoneId ?: return@update cur
            val levers = LeverPosition.entries
            val updated = cur.activeTemplate.zones.map { z ->
                if (z.id == id) z.copy(lever = levers[(z.lever.ordinal + 1) % levers.size]) else z
            }
            cur.copy(activeTemplate = cur.activeTemplate.copy(zones = updated))
        }
    }

    fun saveBeforePhoto(bitmap: Bitmap) {
        _uiState.update { cur ->
            cur.copy(
                beforePhoto = bitmap,
                angleSnapshots = cur.angleSnapshots + (cur.activeAngle to bitmap)
            )
        }
    }

    fun saveAfterPhoto(bitmap: Bitmap) {
        _uiState.update { cur ->
            cur.copy(
                afterPhoto = bitmap,
                angleSnapshots = cur.angleSnapshots + (cur.activeAngle to bitmap)
            )
        }
    }

    fun updateShopMeta(shop: String, barber: String) {
        _uiState.update { it.copy(shopName = shop, barberName = barber) }
    }

    fun showCutSteps(show: Boolean) {
        _uiState.update { it.copy(showCutStepsDialog = show) }
    }

    fun showFinishCard(show: Boolean) {
        _uiState.update { it.copy(showFinishCardDialog = show) }
    }

    private fun refreshRecommendations() {
        _uiState.update { cur ->
            cur.copy(recommendations = computeRecommendations(cur.detectedShape, cur.pickMode, cur.templates))
        }
    }

    private fun evaluateSymmetry(s: FaceGeometrySample, angle: HeadAngle): SymmetryMetrics {
        val targetYaw = when (angle) {
            HeadAngle.FRONT -> 0f
            HeadAngle.LEFT_SIDE -> 32f
            HeadAngle.RIGHT_SIDE -> -32f
            HeadAngle.BACK_NAPE -> 0f
        }
        val yawError = s.yawDeg - targetYaw
        val total = (s.leftHalfWidth + s.rightHalfWidth).coerceAtLeast(1f)
        val diffRatio = abs(s.leftHalfWidth - s.rightHalfWidth) / total
        val score = (1f - (diffRatio * 1.1f + (abs(s.rollDeg) / 22f) * 0.4f + (abs(yawError) / 30f) * 0.4f))
            .coerceIn(0f, 1f)
        val pct = (score * 100f).toInt()

        val (text, voice) = when {
            s.rollDeg > 4.0f -> "Tilt head slightly LEFT (${s.rollDeg.toInt()}°)" to "A little left"
            s.rollDeg < -4.0f -> "Tilt head slightly RIGHT (${abs(s.rollDeg).toInt()}°)" to "A little right"
            yawError > 8.5f -> "Turn face slightly LEFT" to "Turn a little left"
            yawError < -8.5f -> "Turn face slightly RIGHT" to "Turn a little right"
            s.pitchDeg > 11f -> "Lower chin slightly" to "Chin down a little"
            s.pitchDeg < -11f -> "Lift chin slightly" to "Chin up a little"
            else -> "Symmetry aligned • Hold steady" to "Hold steady"
        }

        val aligned = abs(s.rollDeg) <= 4.0f && abs(yawError) <= 8.5f && abs(s.pitchDeg) <= 11f
        return SymmetryMetrics(aligned, s.rollDeg, s.yawDeg, pct, text, voice)
    }

    private fun classifyShape(s: FaceGeometrySample): FaceShape {
        val cheek = s.cheekboneWidth.coerceAtLeast(1f)
        val lengthRatio = s.faceHeight / cheek
        val foreheadRatio = s.foreheadWidth / cheek
        val jawRatio = s.jawWidth / cheek

        val instant = when {
            lengthRatio >= 1.52f -> FaceShape.OBLONG
            foreheadRatio > 0.96f && jawRatio < 0.78f -> FaceShape.HEART
            foreheadRatio < 0.85f && jawRatio < 0.82f -> FaceShape.DIAMOND
            lengthRatio <= 1.24f && jawRatio >= 0.86f -> FaceShape.SQUARE
            lengthRatio <= 1.26f && jawRatio < 0.86f -> FaceShape.ROUND
            else -> FaceShape.OVAL
        }
        if (shapeWindow.size >= 15) shapeWindow.removeFirst()
        shapeWindow.addLast(instant)
        return shapeWindow.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: instant
    }

    private fun updateAutoLock(
        s: FaceGeometrySample,
        sym: SymmetryMetrics,
        enabled: Boolean,
        alreadyLocked: Boolean
    ): AutoLockState {
        if (!enabled) {
            steadyStartMs = null
            return AutoLockState(false, 0f, false, "Auto-Lock OFF")
        }
        if (alreadyLocked) return AutoLockState(true, 1f, true, "LOCKED")

        val move = if (steadyStartMs == null) 0f else hypot(s.centerX - lastCenterX, s.centerY - lastCenterY)
        lastCenterX = s.centerX
        lastCenterY = s.centerY

        return if (sym.isAligned && move <= 7.5f) {
            val start = steadyStartMs ?: s.timestampMs.also { steadyStartMs = it }
            val progress = ((s.timestampMs - start).coerceAtLeast(0L) / 850f).coerceIn(0f, 1f)
            val locked = progress >= 1f
            AutoLockState(true, progress, locked, if (locked) "AUTO-LOCKED" else "Hold steady...")
        } else {
            steadyStartMs = null
            AutoLockState(true, 0f, false, sym.guidanceText)
        }
    }

    private fun computeRecommendations(
        shape: FaceShape,
        mode: PickMode,
        templates: List<StyleTemplate>
    ): List<StyleRecommendation> {
        val pool = templates.filter { t ->
            when (mode) {
                PickMode.HAIR -> t.hasHairGuide
                PickMode.BEARD -> t.hasBeardGuide
                PickMode.COMBO -> t.hasHairGuide && t.hasBeardGuide
            }
        }.ifEmpty { templates }

        return pool.map { t ->
            val (score, reason) = when (shape) {
                FaceShape.OVAL -> 96 to "Balanced fit — clean fade and natural cheek lines."
                FaceShape.ROUND -> if (t.fadeHeightNorm <= 0.08f) 97 to "Tighter sides + sharp jaw adds vertical length."
                    else 85 to "Raise fade slightly for stronger definition."
                FaceShape.SQUARE -> if (t.fadeHeightNorm >= 0.15f) 96 to "Lower drop taper balances a strong jawline."
                    else 89 to "Soften upper ridge blend with #1.5 flick-out."
                FaceShape.OBLONG -> if (t.fadeHeightNorm >= 0.15f) 95 to "Low taper preserves side width cleanly."
                    else 84 to "Keep crown height modest."
                FaceShape.HEART -> if (t.hasBeardGuide) 96 to "Chin/jaw fullness balances wider forehead."
                    else 89 to "Keep subtle temple weight."
                FaceShape.DIAMOND -> 94 to "Structured crown & tidy beard anchor cheekbones."
            }
            StyleRecommendation(t, score, reason)
        }.sortedByDescending { it.matchScore }
    }
}
