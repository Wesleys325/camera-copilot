package com.cameracopilot.app

data class StylePreset(
    val id: String,
    val label: String,
    val category: String,
    val bestForShapes: List<String>,
    val prompt: String,
    val track: UserTrack = UserTrack.MEN
)

object StyleCatalog {
    val allPresets: List<StylePreset> = listOf(
        // --- MEN: HAIR & FADES ---
        StylePreset("low_taper_coils_beard", "Low Taper + Coils & Beard", "4C & Beard", listOf("DIAMOND", "OVAL", "SQUARE", "HEART"), "Crisp low taper fade with soft 4C coils on top, razor-sharp hairline, and a sculpted full beard with faded sideburns", UserTrack.MEN),
        StylePreset("mid_taper_afro", "Mid Taper Afro", "4C Classic", listOf("ROUND", "DIAMOND", "OVAL"), "Clean mid taper afro adding height on top to slim the face, with tapered temples and nape, sharp lineup, and neat beard", UserTrack.MEN),
        StylePreset("sponge_twist_fade", "Sponge Twist Fade", "4C Fade", listOf("ROUND", "SQUARE", "OVAL", "DIAMOND"), "Defined 4C sponge twist top with a clean mid skin fade on the sides, crisp C-cup lineup, and neatly faded short beard", UserTrack.MEN),
        StylePreset("waves_mid_fade", "Waves + Mid Fade", "Fade & Beard", listOf("OVAL", "DIAMOND", "HEART", "SQUARE"), "Clean 360 waves on top with a smooth mid skin fade, razor-sharp lineup, and a dense faded full beard", UserTrack.MEN),
        StylePreset("buzz_cut_lineup", "Buzz Cut + Sharp Lineup", "Short", listOf("SQUARE", "OVAL", "DIAMOND"), "Clean #1.5 buzz cut highlighting a strong jawline, with skin-faded temples, crisp front lineup, and short boxed beard", UserTrack.MEN),
        StylePreset("textured_crop_fade", "Textured Crop + Mid Fade", "Crop", listOf("DIAMOND", "SQUARE", "HEART", "OVAL"), "Modern textured crop with choppy forward fringe on top and a clean mid skin fade on the sides", UserTrack.MEN),
        StylePreset("burst_fade_mohawk", "Burst Fade Mohawk", "Fade", listOf("ROUND", "OVAL", "SQUARE"), "Clean burst fade around the ears flowing into a textured South of France mohawk with sharp front lineup", UserTrack.MEN),
        StylePreset("drop_fade_curls", "Drop Fade + Defined Curls", "Fade", listOf("HEART", "DIAMOND", "OVAL"), "Curved low drop fade contouring behind the ear with defined natural curls on top and clean tapered nape", UserTrack.MEN),
        StylePreset("high_top_fade", "High Top Fade + Lineup", "4C Classic", listOf("ROUND", "SQUARE", "OVAL"), "Crisp architectural high top fade with razor-sharp hairline geometry and smooth skin-faded sides", UserTrack.MEN),
        StylePreset("cornrows_taper", "Cornrows + Taper Fade", "Braids", listOf("OVAL", "DIAMOND", "HEART", "SQUARE"), "Neat straight-back stitch cornrows on top with a crisp temple and nape taper fade and sharp lineup", UserTrack.MEN),
        StylePreset("short_locs_fade", "Short Locs + Skin Fade", "Locs", listOf("ROUND", "OVAL", "DIAMOND"), "Neat short starter locs on top with a clean high skin fade on the sides, crisp lineup, and trimmed beard", UserTrack.MEN),
        StylePreset("classic_pompadour", "Classic Pompadour + Taper", "Classic", listOf("ROUND", "SQUARE", "DIAMOND"), "Voluminous brushed-back pompadour with neat tapered sides and clean natural finish", UserTrack.MEN),
        StylePreset("slick_back_undercut", "Slick Back Undercut", "Classic", listOf("OVAL", "SQUARE", "HEART"), "Sleek combed-back top with a disconnected skin undercut and sharp temple lines", UserTrack.MEN),
        StylePreset("modern_mullet_taper", "Modern Mullet + Taper", "Trend", listOf("DIAMOND", "HEART", "OVAL"), "Modern textured mullet with tapered temples, choppy crown volume, and clean tapered back", UserTrack.MEN),
        StylePreset("executive_side_part", "Executive Side Part", "Classic", listOf("OVAL", "SQUARE", "ROUND", "OBLONG"), "Sharp comb-over side part with a subtle hard part line, low scissor taper, and groomed short beard", UserTrack.MEN),

        // --- MEN: BEARDS & GOATEES ---
        StylePreset("faded_chin_strap", "Faded Chin Strap", "Beard", listOf("DIAMOND", "ROUND", "SQUARE", "OBLONG"), "Sharp faded chin strap beard tapering cleanly from the sideburns along the jawline into a defined chin and thin mustache", UserTrack.MEN),
        StylePreset("low_taper_goatee", "Low Taper + Goatee", "Goatee", listOf("DIAMOND", "ROUND", "SQUARE", "OVAL"), "Clean low taper fade with short textured top, sharp lineup, and a neat disconnected goatee with clean-shaven cheeks", UserTrack.MEN),
        StylePreset("balbo_goatee", "Balbo Goatee", "Goatee", listOf("ROUND", "SQUARE", "DIAMOND", "TRIANGLE"), "Sharp Balbo beard style with a trimmed floating mustache, clean soul patch, and contoured chin beard with no sideburns", UserTrack.MEN),
        StylePreset("bald_full_beard", "Bald + Sculpted Beard", "Beard", listOf("OVAL", "DIAMOND", "ROUND", "SQUARE"), "Smooth clean-shaven bald head with a seamlessly faded sideburn transition into a thick sculpted full beard", UserTrack.MEN),
        StylePreset("full_boxed_beard", "Full Boxed Beard", "Beard", listOf("ROUND", "OVAL", "HEART", "TRIANGLE"), "Dense structured full boxed beard with razor-sharp cheek lines, defined jaw angle, and clean neckline", UserTrack.MEN),
        StylePreset("ducktail_beard", "Ducktail Beard", "Beard", listOf("ROUND", "SQUARE", "OVAL"), "Pointed sculpted ducktail beard that elongates the chin with tightly faded cheeks and clean mustache", UserTrack.MEN),
        StylePreset("designer_stubble", "Heavy Designer Stubble", "Beard", listOf("SQUARE", "DIAMOND", "OVAL", "OBLONG"), "Even 3mm heavy designer stubble with crisp razor-lined cheeks and sharp jawline contour", UserTrack.MEN),

        // --- WOMEN: BRAIDS, LOCS & NATURAL (3B-4C) ---
        StylePreset("knotless_box_braids", "Knotless Box Braids", "Braids", listOf("OVAL", "ROUND", "HEART", "DIAMOND"), "Neat waist-length medium knotless box braids with clean square parting and softly laid baby hairs", UserTrack.WOMEN),
        StylePreset("stitch_cornrows", "Stitch Cornrows", "Braids", listOf("OVAL", "SQUARE", "DIAMOND", "HEART"), "Precision straight-back stitch cornrows with crisp clean parts, glossy finish, and sleek laid edges", UserTrack.WOMEN),
        StylePreset("tapered_twa_4c", "Tapered 4C TWA", "Natural 4C", listOf("OVAL", "DIAMOND", "HEART", "SQUARE"), "Chic tapered natural 4C teeny weeny afro with defined coils on top, close-cropped tapered sides, and soft hairline", UserTrack.WOMEN),
        StylePreset("defined_wash_and_go", "Defined 4A-4C Curls", "Natural", listOf("ROUND", "OVAL", "HEART", "SQUARE"), "Voluminous hydrated wash-and-go defined natural curls framing the face with balanced crown height", UserTrack.WOMEN),
        StylePreset("butterfly_locs", "Butterfly Locs", "Locs", listOf("OVAL", "HEART", "DIAMOND", "ROUND"), "Lightweight shoulder-length distressed butterfly locs with soft bohemian loops and clean natural hairline", UserTrack.WOMEN),
        StylePreset("bantu_knots", "Sculpted Bantu Knots", "Natural 4C", listOf("OVAL", "DIAMOND", "SQUARE"), "Clean geometric-parted Bantu knots with glossy moisturized coils and softly sculpted edges", UserTrack.WOMEN),

        // --- WOMEN: BOBS, CUTS, SILK PRESS & WIGS ---
        StylePreset("sleek_blunt_bob", "Sleek Middle-Part Bob", "Bob", listOf("ROUND", "OVAL", "HEART", "OBLONG"), "Glass-hair chin-length blunt bob with razor-sharp middle part and silky straight finish", UserTrack.WOMEN),
        StylePreset("frontal_body_wave", "Frontal Body-Wave Wig", "Install", listOf("ROUND", "SQUARE", "OVAL", "DIAMOND"), "Seamless HD lace frontal install with voluminous glossy body waves, melted hairline, and soft side sweep", UserTrack.WOMEN),
        StylePreset("silk_press_layers", "Silk Press + Layers", "Straight", listOf("ROUND", "SQUARE", "OVAL", "HEART"), "Glossy bouncy silk press with face-framing feathered layers and healthy movement", UserTrack.WOMEN),
        StylePreset("pixie_tapered_nape", "Pixie Cut + Tapered Nape", "Short", listOf("OVAL", "HEART", "DIAMOND", "SQUARE"), "Chic sleek side-swept pixie cut with feathery textured crown and close-tapered nape", UserTrack.WOMEN),
        StylePreset("french_bob_bangs", "French Bob + Curtain Bangs", "Bob", listOf("OVAL", "HEART", "OBLONG", "DIAMOND"), "Jaw-grazing Parisian French bob with airy wispy curtain bangs and natural soft texture", UserTrack.WOMEN),
        StylePreset("layered_blowout", "Layered Blowout + Bangs", "Blowout", listOf("SQUARE", "ROUND", "OVAL", "OBLONG"), "Bouncy 90s salon blowout with voluminous face-framing layers and sweeping curtain bangs", UserTrack.WOMEN),
        StylePreset("textured_wolf_cut", "Textured Wolf Cut", "Trend", listOf("ROUND", "HEART", "DIAMOND", "OVAL"), "Modern shaggy layered wolf cut with airy crown volume, feathered ends, and wispy fringe", UserTrack.WOMEN),
        StylePreset("sleek_high_ponytail", "Sleek High Ponytail", "Updo", listOf("ROUND", "OVAL", "SQUARE", "HEART"), "Snatched glossy high sleek ponytail with wrapped base, smooth crown, and sculpted edges", UserTrack.WOMEN),
        StylePreset("hollywood_waves", "Side-Part Soft Waves", "Waves", listOf("SQUARE", "DIAMOND", "OVAL", "OBLONG"), "Glamorous deep side-part soft Hollywood waves cascading smoothly over the shoulders", UserTrack.WOMEN),
        StylePreset("curly_bob_3b", "Short Curly Bob", "Curly", listOf("HEART", "OVAL", "OBLONG", "DIAMOND"), "Bouncy chin-length layered curly bob with defined ringlets and airy side volume", UserTrack.WOMEN)
    )

    fun rankedForFaceShape(
        faceShapeLabel: String,
        track: UserTrack? = null
    ): List<StylePreset> {
        val pool = when (track) {
            UserTrack.MEN -> allPresets.filter { it.track == UserTrack.MEN }
            UserTrack.WOMEN -> allPresets.filter { it.track == UserTrack.WOMEN }
            else -> allPresets
        }
        val key = faceShapeLabel.uppercase()
        val matched = pool.filter { preset -> preset.bestForShapes.any { key.contains(it) } }
        return matched + pool.filterNot { it in matched }
    }
}
