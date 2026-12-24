package com.cameracopilot.app

import kotlin.math.abs
import kotlin.math.hypot

object FaceShapeAnalyzer {

    fun analyze(frame: FaceOverlayFrame): FaceStructureReport? {
        if (!frame.hasFace || frame.points.size < 455) return null
        val w = frame.frameWidth.toFloat().coerceAtLeast(1f)
        val h = frame.frameHeight.toFloat().coerceAtLeast(1f)

        fun dist(a: Int, b: Int): Float {
            val pa = frame.points[a]
            val pb = frame.points[b]
            return hypot((pb.x - pa.x) * w, (pb.y - pa.y) * h)
        }

        val foreheadW = dist(54, 284).coerceAtLeast(1f)
        val cheekW = dist(234, 454).coerceAtLeast(1f)
        val jawW = dist(172, 397).coerceAtLeast(1f)
        val faceLen = dist(10, 152).coerceAtLeast(1f)

        val midCheekX = (frame.points[234].x + frame.points[454].x) * 0.5f * w
        val noseX = frame.points[1].x * w
        val yawRatio = ((noseX - midCheekX) / cheekW).coerceIn(-0.6f, 0.6f)
        val lengthToWidth = faceLen / cheekW
        val foreheadToJaw = foreheadW / jawW
        val cheekToJaw = cheekW / jawW
        val cheekToForehead = cheekW / foreheadW

        val shape = when {
            lengthToWidth >= 1.44f -> FaceShape.OBLONG
            lengthToWidth <= 1.15f && cheekToJaw > 1.14f -> FaceShape.ROUND
            foreheadToJaw >= 1.14f && cheekToJaw >= 1.16f -> FaceShape.HEART
            cheekToForehead >= 1.14f && cheekToJaw >= 1.16f -> FaceShape.DIAMOND
            foreheadToJaw in 0.92f..1.10f && cheekToJaw <= 1.13f -> FaceShape.SQUARE
            else -> FaceShape.OVAL
        }

        return FaceStructureReport(
            shape = shape,
            yawRatio = yawRatio,
            isCentered = abs(yawRatio) < 0.14f,
            faceWidthRatio = (cheekW / w).coerceIn(0f, 1f),
            lengthToWidth = lengthToWidth
        )
    }

    fun buildRecommendations(
        track: UserTrack,
        texture: HairTexture,
        shape: FaceShape
    ): List<StyleRecommendation> {
        return if (track == UserTrack.MEN) {
            val cut = when (texture) {
                HairTexture.COILY -> when (shape) {
                    FaceShape.ROUND, FaceShape.SQUARE -> StyleRecommendation(
                        "High Skin Fade + Crisp Box-Up",
                        "Tight sides add vertical length while keeping sharp C-cups for ${shape.label} structure.",
                        "Guard: #0 skin fade -> #1.5 blend -> #2/#3 top + sponge texture"
                    )
                    FaceShape.OBLONG -> StyleRecommendation(
                        "Low Taper + 360 Waves / Low Fro",
                        "Keeps natural side fullness so your ${shape.label} profile stays balanced.",
                        "Guard: #1.5 WTG wave trim + low temple taper"
                    )
                    else -> StyleRecommendation(
                        "Mid Drop Fade + Tapered Sponge Top",
                        "Follows natural crown contour for effortless ${texture.code} definition.",
                        "Guard: #0.5 drop fade -> #2 transition + twist sponge"
                    )
                }
                HairTexture.CURLY -> StyleRecommendation(
                    "Mid Taper + Defined Curly Fringe",
                    "Preserves ${texture.code} curl clumps while tightening temple lines for ${shape.label} faces.",
                    "Guard: #1 low/mid taper; scissor-layer crown 4–6 cm + curl cream"
                )
                HairTexture.WAVY -> StyleRecommendation(
                    "Textured Quiff / Side-Swept Taper",
                    "Uses natural ${texture.code} movement to balance ${shape.label} angles.",
                    "Guard: #1.5 -> #3 scissor-over-comb; matte clay finish"
                )
                HairTexture.STRAIGHT -> StyleRecommendation(
                    "Clean Side Part or Textured Crop",
                    "Sharp directional layering tailored for ${texture.code} straight hair.",
                    "Guard: #1 -> #2 fade; point-cut crown for texture without bulk"
                )
            }

            val beard = when (shape) {
                FaceShape.ROUND, FaceShape.OVAL -> StyleRecommendation(
                    "Sharp Thin Jaw & Connected Box Goatee",
                    "Crisp cheek drop with clean jawline edge lengthens and chisels the chin.",
                    "Beard Mode: Thin Jaw or Clean Goatee (#1 cheeks, #2.5 chin)"
                )
                FaceShape.OBLONG -> StyleRecommendation(
                    "Full Boxed Beard (Short Chin)",
                    "Keep cheeks fuller (#2.5) and chin tighter (#1.5) to add horizontal width.",
                    "Beard Mode: Full Box with crisp upper-cheek line"
                )
                else -> StyleRecommendation(
                    "Tapered Fade-In Beard + Sharp Cheek Line",
                    "Blends cleanly from sideburns into a defined jaw contour.",
                    "Beard Mode: Full Box (#1 sideburn blend -> #2 jaw)"
                )
            }

            val bonus = StyleRecommendation(
                "AI Makeover Lab (Next: Slice 2B)",
                "Ready for texture-locked hairstyle try-ons, Fake Beard, Fake Muscles, Slim/Fuller & Age Lab.",
                "Tip: Set your API key or shop backend in Settings -> AI Engine."
            )
            listOf(cut, beard, bonus)
        } else {
            val hair = when (texture) {
                HairTexture.COILY -> StyleRecommendation(
                    "Asymmetrical Tapered Cut / Sculpted Silk Press",
                    "Celebrates ${texture.code} density with diagonal volume matched to ${shape.label} balance.",
                    "Use Asym Cut (Part L/R) to preview diagonal sweep before cutting."
                )
                HairTexture.CURLY -> StyleRecommendation(
                    "Asymmetrical Deva-Layer Bob",
                    "Diagonal side part lifts curls cleanly without triangle bulk on ${shape.label} faces.",
                    "Use Asym Cut guide + Height/Width sliders for part placement."
                )
                HairTexture.WAVY -> StyleRecommendation(
                    "Side-Swept Lob & Face-Framing Curtain Layers",
                    "Soft ${texture.code} waves frame cheekbones cleanly for ${shape.label} geometry.",
                    "Use Asym Cut guide to check sweep angle."
                )
                HairTexture.STRAIGHT -> StyleRecommendation(
                    "Sharp Asymmetrical Blunt Bob",
                    "Sleek diagonal line tailored for ${texture.code} straight strands.",
                    "Use Asym Cut + Head Level 0° for razor-clean symmetry."
                )
            }

            val browAndShading = when (shape) {
                FaceShape.ROUND -> StyleRecommendation(
                    "High Arch Brows + Cheekbone Hollow Shading",
                    "Lifted arch and angled cheekbone contour sculpt vertical definition.",
                    "Try: Brows -> High Arch, then Shading -> Step 1 Cheeks"
                )
                FaceShape.SQUARE -> StyleRecommendation(
                    "Soft Arch Brows + Jaw-Corner Contour",
                    "Softened brow peaks and subtle jaw-edge shading round sharp angles.",
                    "Try: Brows -> Soft Arch, then Shading -> Step 3 Frame"
                )
                FaceShape.OBLONG -> StyleRecommendation(
                    "Straight / Feathered Brows + Forehead/Chin Shade",
                    "Flatter brow line visually balances vertical face length.",
                    "Try: Brows -> Straight, then Shading -> Step 3 Frame"
                )
                else -> StyleRecommendation(
                    "Soft / Feathered Brows + Balanced Nose & Cheek Shading",
                    "Enhances natural ${shape.label} symmetry with luminous center highlight.",
                    "Try: Brows -> Feathered + Shading -> All Zones"
                )
            }

            val accessoriesAndNails = StyleRecommendation(
                "Earrings & Nail Salon Pairing",
                when (shape) {
                    FaceShape.ROUND, FaceShape.SQUARE -> "Long Drops or Teardrop earrings elongate; Almond or Coffin nails slenderize hands."
                    FaceShape.OBLONG -> "Classic Hoops or Studs add width balance; Square or Almond nails look crisp."
                    else -> "Hoops, Drops, or Studs all flatter ${shape.label}; test French Tip or Rose Chrome live."
                },
                "Open Earrings or Nails in the bottom dock to try live on camera."
            )
            listOf(hair, browAndShading, accessoriesAndNails)
        }
    }
}
