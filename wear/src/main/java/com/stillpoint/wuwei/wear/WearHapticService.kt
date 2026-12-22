package com.stillpoint.wuwei.wear

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/**
 * Receives direct haptic pulse messages from the Oasis 無為 phone app over
 * Google Play Services Wear Data Layer and fires the EXACT waveform + amplitude
 * envelope directly on the Galaxy Watch 6 vibration motor — zero Samsung filtering.
 *
 * Payload format (UTF-8):
 *   title|t0,t1,t2,...|a0,a1,a2,...|promptText
 */
class WearHapticService : WearableListenerService() {

    companion object {
        const val PATH_HAPTIC = "/oasis/haptic"
        const val PREFS_NAME = "oasis_wear_prefs"
        val DEFAULT_TIMINGS = longArrayOf(0L, 280L, 260L, 160L, 260L, 110L, 240L, 75L, 220L, 55L)
        val DEFAULT_AMPLITUDES = intArrayOf(0, 255, 0, 195, 0, 145, 0, 100, 0, 65)

        fun playWaveform(context: Context, timings: LongArray, amplitudes: IntArray?) {
            if (timings.size < 2) return
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return

            val effect = if (
                vibrator.hasAmplitudeControl() &&
                amplitudes != null &&
                amplitudes.size == timings.size
            ) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }

            try {
                vibrator.vibrate(effect)
            } catch (_: Exception) {}
        }

        @Suppress("DEPRECATION")
        private fun getVibrator(context: Context): Vibrator? {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != PATH_HAPTIC) return

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OasisWear:HapticWake")
        wakeLock.acquire(5_000L)

        try {
            val raw = String(messageEvent.data, Charsets.UTF_8)
            val parts = raw.split("|", limit = 4)

            val title = parts.getOrNull(0)?.trim().takeUnless { it.isNullOrEmpty() } ?: "Gong & Ripples"
            val timings = parts.getOrNull(1)
                ?.split(",")
                ?.mapNotNull { it.trim().toLongOrNull()?.coerceIn(0L, 2000L) }
                ?.toLongArray()
                ?.takeIf { it.size >= 2 }
                ?: DEFAULT_TIMINGS

            val amplitudes = parts.getOrNull(2)
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull()?.coerceIn(0, 255) }
                ?.toIntArray()
                ?.takeIf { it.size == timings.size }

            val prompt = parts.getOrNull(3)?.trim().orEmpty()

            // Save last received prompt/pattern so the watch face app reflects it
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString("last_title", title)
                .putString("last_prompt", prompt)
                .putLong("last_received_at", System.currentTimeMillis())
                .apply()

            playWaveform(this, timings, amplitudes)
        } finally {
            if (wakeLock.isHeld) {
                try {
                    wakeLock.release()
                } catch (_: Exception) {}
            }
        }
    }
}
