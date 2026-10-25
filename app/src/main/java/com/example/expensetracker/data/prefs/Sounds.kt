package com.example.expensetracker.data.prefs

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Short confirmation tones (entry saved, payment settled, backup done). Off unless the user turns
 * them on; never plays when the phone is on silent or vibrate. No sound files, no music.
 */
class Sounds(private val context: Context, private val enabled: () -> Boolean) {

    fun success() {
        if (!enabled()) return
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 150)
            // Release once the tone has finished, so no player is left open.
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 400)
        }
    }
}
