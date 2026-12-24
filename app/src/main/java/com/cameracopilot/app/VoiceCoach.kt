package com.cameracopilot.app

import android.content.Context
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import java.util.Locale

class VoiceCoach(context: Context) {
    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    private var lastSpokenText = ""
    private var lastSpokenAtMs = 0L

    init {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.US
                    tts?.setSpeechRate(1.05f)
                    ready = true
                }
            }
        } catch (_: Throwable) {
            ready = false
        }
    }

    fun speakIfEnabled(enabled: Boolean, message: String) {
        if (!enabled || !ready || message.isBlank()) return
        val now = SystemClock.uptimeMillis()
        if (message == lastSpokenText && (now - lastSpokenAtMs) < 8000L) return
        if ((now - lastSpokenAtMs) < 4200L) return
        lastSpokenText = message
        lastSpokenAtMs = now
        try {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "coach_$now")
        } catch (_: Throwable) {
        }
    }

    fun stop() {
        try { tts?.stop() } catch (_: Throwable) {}
    }

    fun shutdown() {
        ready = false
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
    }
}
