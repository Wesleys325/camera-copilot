package com.cameracopilot.app

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

private val Context.profileDataStore by preferencesDataStore(name = "camera_copilot_profiles")

object ProfileManager {
    private val ACTIVE_PROFILE_KEY = stringPreferencesKey("active_profile_id")
    const val DEFAULT_PROFILE_ID = "default"

    fun activeProfileFlow(context: Context): Flow<String> =
        context.profileDataStore.data.map { it[ACTIVE_PROFILE_KEY] ?: DEFAULT_PROFILE_ID }

    suspend fun setActiveProfile(context: Context, profileId: String) {
        val safeId = profileId.trim().ifEmpty { DEFAULT_PROFILE_ID }
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        context.profileDataStore.edit { it[ACTIVE_PROFILE_KEY] = safeId }
        ensureProfileDirs(context, safeId)
    }

    fun profileRoot(context: Context, profileId: String): File =
        File(context.filesDir, "profiles/$profileId").apply { mkdirs() }

    fun stylingDir(context: Context, profileId: String): File =
        File(profileRoot(context, profileId), "styling").apply { mkdirs() }

    fun fitnessDir(context: Context, profileId: String): File =
        File(profileRoot(context, profileId), "fitness").apply { mkdirs() }

    fun groomingDir(context: Context, profileId: String): File =
        File(profileRoot(context, profileId), "grooming").apply { mkdirs() }

    fun ensureProfileDirs(context: Context, profileId: String) {
        stylingDir(context, profileId)
        fitnessDir(context, profileId)
        groomingDir(context, profileId)
    }

    fun migrateLegacyStylingIfNeeded(context: Context) {
        val legacy = File(context.filesDir, "styling")
        val target = File(context.filesDir, "profiles/$DEFAULT_PROFILE_ID/styling")
        if (legacy.exists() && legacy.isDirectory && !target.exists()) {
            target.parentFile?.mkdirs()
            legacy.copyRecursively(target, overwrite = false)
        }
    }
}
