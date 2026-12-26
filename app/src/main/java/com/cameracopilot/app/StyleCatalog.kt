package com.cameracopilot.app

data class StylePreset(
    val id: String,
    val label: String,
    val category: String,
    val bestForShapes: List<String>,
    val prompt: String
)

object StyleCatalog {
    val allPresets: List<StylePreset> = listOf(
        StylePreset("low_taper_coils_beard", "Low Taper + Coils & Beard", "4C & Beard", listOf("DIAMOND", "OVAL", "SQUARE", "HEART"), "Crisp low taper fade with soft 4C coils on top, razor-sharp hairline, and a sculpted full beard with faded sideburns"),
        StylePreset("mid_taper_afro", "Mid Taper Afro", "4C Classic", listOf("ROUND", "DIAMOND", "OVAL"), "Clean mid taper afro adding height on top to slim the face, with tapered temples and nape, sharp lineup, and neat beard"),
        StylePreset("sponge_twist_fade", "Sponge Twist Fade", "4C Fade", listOf("ROUND", "SQUARE", "OVAL", "DIAMOND"), "Defined 4C sponge twist top with a clean mid skin fade on the sides, crisp C-cup lineup, and neatly faded short beard"),
        StylePreset("waves_mid_fade", "Waves + Mid Fade", "Fade & Beard", listOf("OVAL", "DIAMOND", "HEART", "SQUARE"), "Clean 360 waves on top with a smooth mid skin fade, razor-sharp lineup, and a dense faded full beard"),
        StylePreset("buzz_cut_lineup", "Buzz Cut + Sharp Lineup", "Short", listOf("SQUARE", "OVAL", "DIAMOND"), "Clean #1.5 buzz cut highlighting a strong jawline, with skin-faded temples, crisp front lineup, and short boxed beard"),
        StylePreset("textured_crop_fade", "Textured Crop + Mid Fade", "Crop", listOf("DIAMOND", "SQUARE", "HEART", "OVAL"), "Modern textured crop with choppy forward fringe on top and a clean mid skin fade on the sides"),
        StylePreset("faded_chin_strap", "Faded Chin Strap", "Beard", listOf("DIAMOND", "ROUND", "SQUARE", "OBLONG"), "Sharp faded chin strap beard tapering cleanly from the sideburns along the jawline into a defined chin and thin mustache"),
        StylePreset("low_taper_goatee", "Low Taper + Goatee", "Goatee", listOf("DIAMOND", "ROUND", "SQUARE", "OVAL"), "Clean low taper fade with short textured top, sharp lineup, and a neat disconnected goatee with clean-shaven cheeks"),
        StylePreset("balbo_goatee", "Balbo Goatee", "Goatee", listOf("ROUND", "SQUARE", "DIAMOND", "TRIANGLE"), "Sharp Balbo beard style with a trimmed floating mustache, clean soul patch, and contoured chin beard with no sideburns"),
        StylePreset("bald_full_beard", "Bald + Sculpted Beard", "Beard", listOf("OVAL", "DIAMOND", "ROUND", "SQUARE"), "Smooth clean-shaven bald head with a seamlessly faded sideburn transition into a thick sculpted full beard")
    )

    fun rankedForFaceShape(faceShapeLabel: String): List<StylePreset> {
        val key = faceShapeLabel.uppercase()
        val matched = allPresets.filter { preset -> preset.bestForShapes.any { key.contains(it) } }
        return matched + allPresets.filterNot { it in matched }
    }
}
