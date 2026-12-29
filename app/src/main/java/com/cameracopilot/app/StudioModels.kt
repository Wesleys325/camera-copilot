package com.cameracopilot.app

enum class UserTrack(val label: String) {
    MEN("Barber"),
    WOMEN("Beauty"),
    ALL("All Tools")
}

enum class HairTexture(val code: String, val label: String, val detail: String) {
    STRAIGHT("1A–1C", "Straight", "Sleek strands, low natural curl"),
    WAVY("2A–2C", "Wavy", "S-bend wave, medium volume"),
    CURLY("3A–3C", "Curly", "Defined spirals, springy bounce"),
    COILY("4A–4C", "Coily / Coarse", "Tight coils, high density")
}

enum class FaceShape(val label: String, val summary: String) {
    OVAL("Oval", "Balanced proportions — suits almost every cut, brow, and beard contour."),
    SQUARE("Square", "Strong jawline & wide forehead — soften corners or sharpen with crisp fades."),
    ROUND("Round", "Soft cheeks with equal width & length — add crown height and angular lines."),
    HEART("Heart", "Wider forehead tapering to chin — balance with volume lower down."),
    DIAMOND("Diamond", "Prominent cheekbones with narrower forehead/chin — add fullness at temples & jaw."),
    OBLONG("Oblong", "Longer vertical profile — keep top height moderate and add side balance.")
}

enum class GuideMode(val label: String) {
    SYMMETRICAL_HAIRLINE("Line-Up"),
    ASYMMETRICAL_CONTOUR("Asym Cut"),
    BEARD_JAWLINE("Beard"),
    BROW_ARCH("Brows"),
    MAKEUP_SHADING("Contour"),
    EARRINGS("Earrings"),
    NAILS("Nails"),
    FULL_BARBER_GRID("Full Grid")
}

enum class BeardStyle(val label: String) {
    FULL_BOX("Full Box"),
    THIN_JAW("Thin Jaw"),
    GOATEE("Clean Goatee"),
    SHARP_THIN_BOX("Sharp Thin Box"),
    HEAVY_STUBBLE("Heavy Stubble"),
    TAPERED_FADE_IN("Tapered Fade-In"),
    BEARDSTACHE("Beardstache")
}

enum class HairStyle(val label: String) {
    NONE("None"),
    LOW_FADE("Low Fade"),
    MID_FADE("Mid Fade"),
    HIGH_FADE("High Fade"),
    BURST_FADE("Burst Fade"),
    LINE_UP("Line-Up")
}

enum class BrowStyle(val label: String) {
    SOFT_ARCH("Soft Arch"),
    HIGH_ARCH("High Arch"),
    STRAIGHT("Straight"),
    FEATHERED("Feathered")
}

enum class ShadingStep(val label: String, val coachTip: String) {
    ALL("All Zones", "Bronze = dark contour shadow. Gold = bright highlight lift."),
    CHEEKS("1. Cheeks", "Shade under cheekbone hollows; highlight upper cheekbones."),
    NOSE("2. Nose", "Blend thin dark contour along nose sides; highlight center bridge."),
    FRAME("3. Frame", "Shade outer temples and jawline edge; highlight forehead & chin.")
}

enum class EarringStyle(val label: String) {
    STUDS("Studs"),
    HOOPS("Hoops"),
    DROPS("Drops"),
    TEARDROP("Teardrop")
}

enum class NailShape(val label: String) {
    ALMOND("Almond"),
    COFFIN("Coffin"),
    STILETTO("Stiletto"),
    SQUARE("Square")
}

enum class NailPattern(val label: String, val baseHex: String, val accentHex: String) {
    FRENCH("French Tip", "#F5D0D0", "#FFFFFF"),
    RUBY("Ruby Red", "#B91C1C", "#FCA5A5"),
    CHROME("Rose Chrome", "#DB2777", "#FBCFE8"),
    MARBLE("Gold Marble", "#F8FAFC", "#D97706"),
    FLORAL("Midnight Art", "#1E1B4B", "#F472B6")
}

data class FacePoint(val x: Float, val y: Float)

data class FaceOverlayFrame(
    val points: List<FacePoint> = emptyList(),
    val frameWidth: Int = 1,
    val frameHeight: Int = 1,
    val headScreenRollDegrees: Float = 0f,
    val hasFace: Boolean = false
)

data class HandOverlayFrame(
    val hands: List<List<FacePoint>> = emptyList(),
    val frameWidth: Int = 1,
    val frameHeight: Int = 1,
    val hasHand: Boolean = false
)

data class FaceStructureReport(
    val shape: FaceShape,
    val yawRatio: Float,
    val isCentered: Boolean,
    val faceWidthRatio: Float,
    val lengthToWidth: Float
)

data class StyleRecommendation(
    val title: String,
    val detail: String,
    val guardOrTip: String
)

data class StudioSettings(
    val onboardingDone: Boolean = false,
    val track: UserTrack = UserTrack.MEN,
    val hairTexture: HairTexture = HairTexture.COILY,
    val enableLineUp: Boolean = true,
    val enableAsym: Boolean = true,
    val enableBeard: Boolean = true,
    val enableBrows: Boolean = true,
    val enableShading: Boolean = true,
    val enableEarrings: Boolean = true,
    val enableNails: Boolean = true,
    val enableFullGrid: Boolean = true,
    val guidedHudEnabled: Boolean = true,
    val voiceCoachEnabled: Boolean = false,
    val standCompensationEnabled: Boolean = true,
    val burnGuidesDefault: Boolean = true,
    val aiModelId: String = "gemini-3.1-flash-image",
    val aiBackendUrl: String = "",
    val manualVideoBaseUrl: String = ""
)
