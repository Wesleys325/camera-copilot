package com.cameracopilot.app

import android.content.Context

object SettingsPrefs {
    private const val PREFS = "camera_copilot_studio_settings"

    fun load(context: Context): StudioSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val track = runCatching {
            UserTrack.valueOf(p.getString("track", UserTrack.MEN.name) ?: UserTrack.MEN.name)
        }.getOrDefault(UserTrack.MEN)
        val texture = runCatching {
            HairTexture.valueOf(p.getString("texture", HairTexture.COILY.name) ?: HairTexture.COILY.name)
        }.getOrDefault(HairTexture.COILY)

        return StudioSettings(
            onboardingDone = p.getBoolean("onboarding_done", false),
            track = track,
            hairTexture = texture,
            enableLineUp = p.getBoolean("en_lineup", true),
            enableAsym = p.getBoolean("en_asym", true),
            enableBeard = p.getBoolean("en_beard", true),
            enableBrows = p.getBoolean("en_brows", true),
            enableShading = p.getBoolean("en_shading", true),
            enableEarrings = p.getBoolean("en_earrings", true),
            enableNails = p.getBoolean("en_nails", true),
            enableFullGrid = p.getBoolean("en_fullgrid", true),
            guidedHudEnabled = p.getBoolean("guided_hud", true),
            voiceCoachEnabled = p.getBoolean("voice_coach", false),
            standCompensationEnabled = p.getBoolean("stand_comp", true),
            burnGuidesDefault = p.getBoolean("burn_guides", true),
            aiApiKey = p.getString("ai_api_key", "") ?: "",
            aiModelId = p.getString("ai_model_id", "gemini-2.5-flash-image") ?: "gemini-2.5-flash-image",
            aiBackendUrl = p.getString("ai_backend_url", "") ?: "",
            manualVideoBaseUrl = p.getString("manual_video_url", "") ?: ""
        )
    }

    fun save(context: Context, s: StudioSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("onboarding_done", s.onboardingDone)
            .putString("track", s.track.name)
            .putString("texture", s.hairTexture.name)
            .putBoolean("en_lineup", s.enableLineUp)
            .putBoolean("en_asym", s.enableAsym)
            .putBoolean("en_beard", s.enableBeard)
            .putBoolean("en_brows", s.enableBrows)
            .putBoolean("en_shading", s.enableShading)
            .putBoolean("en_earrings", s.enableEarrings)
            .putBoolean("en_nails", s.enableNails)
            .putBoolean("en_fullgrid", s.enableFullGrid)
            .putBoolean("guided_hud", s.guidedHudEnabled)
            .putBoolean("voice_coach", s.voiceCoachEnabled)
            .putBoolean("stand_comp", s.standCompensationEnabled)
            .putBoolean("burn_guides", s.burnGuidesDefault)
            .putString("ai_api_key", s.aiApiKey.trim())
            .putString("ai_model_id", s.aiModelId.trim().ifEmpty { "gemini-2.5-flash-image" })
            .putString("ai_backend_url", s.aiBackendUrl.trim())
            .putString("manual_video_url", s.manualVideoBaseUrl.trim())
            .apply()
    }
}
