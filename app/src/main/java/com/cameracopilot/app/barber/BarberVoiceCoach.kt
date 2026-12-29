package com.cameracopilot.app.barber

import android.content.ClipData
import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class BarberVoiceCoach(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isReady: Boolean = false
    private var lastSpokenText: String = ""
    private var lastSpokenAtMs: Long = 0L

    @Volatile
    var isEnabled: Boolean = true

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale.UK)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.US)
            }
            tts?.setSpeechRate(1.04f)
            isReady = true
        }
    }

    fun speak(
        message: String,
        force: Boolean = false,
        cooldownMs: Long = 1800L
    ) {
        if (!isEnabled || !isReady || message.isBlank()) return
        val now = System.currentTimeMillis()
        val sameMessage = message == lastSpokenText
        if (!force && sameMessage && (now - lastSpokenAtMs) < cooldownMs * 2) return
        if (!force && (now - lastSpokenAtMs) < cooldownMs) return

        lastSpokenText = message
        lastSpokenAtMs = now
        val queueMode = if (force) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_FLUSH
        tts?.speak(message, queueMode, null, "barber_cue_$now")
    }

    fun stop() {
        tts?.stop()
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isReady = false
    }
}
