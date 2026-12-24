package com.cameracopilot.app

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

object KioskPrefs {
    private const val PREFS_NAME = "camera_copilot_pin_prefs"
    private const val KEY_PINNED = "is_screen_pinned"
    private const val KEY_SALT = "pin_salt_b64"
    private const val KEY_HASH = "pin_hash_b64"

    fun isPinned(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_PINNED, false) &&
            !prefs.getString(KEY_HASH, null).isNullOrEmpty()
    }

    fun enablePin(context: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPin(salt, pin)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PINNED, true)
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
    }

    fun verifyAndDisablePin(context: Context, pin: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saltB64 = prefs.getString(KEY_SALT, null) ?: return false
        val hashB64 = prefs.getString(KEY_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = hashPin(salt, pin)
        if (!MessageDigest.isEqual(expected, actual)) return false
        prefs.edit()
            .putBoolean(KEY_PINNED, false)
            .remove(KEY_SALT)
            .remove(KEY_HASH)
            .apply()
        return true
    }

    private fun hashPin(salt: ByteArray, pin: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(pin.toByteArray(Charsets.UTF_8))
        return md.digest()
    }
}
