package com.stillpoint.wuwei.audio

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Silent Haptic "Pocket Pulse" — a gentle tapered vibration (brief initial tap
 * followed by a slow resonant fade) designed for meetings, lectures, and quiet spaces.
 */
object HapticPulse {

    fun playPocketPulse(
        context: Context,
        doubleEcho: Boolean = false,
        respectCalls: Boolean = true
    ) {
        if (respectCalls && isCallActive(context)) return

        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return

        val effect = if (vibrator.hasAmplitudeControl()) {
            if (doubleEcho) {
                // Initial tap -> brief breath -> tapered slow fade -> quiet pause -> softer second echo
                val timings = longArrayOf(
                    0L, 55L, 110L, 90L, 110L, 130L, 150L, 170L,
                    750L, 45L, 95L, 95L, 120L, 140L
                )
                val amplitudes = intArrayOf(
                    0, 165, 0, 125, 90, 58, 34, 16,
                    0, 115, 0, 75, 42, 18
                )
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                // Brief tap -> short breath -> gentle tapered decay
                val timings = longArrayOf(0L, 55L, 110L, 90L, 110L, 130L, 150L, 180L)
                val amplitudes = intArrayOf(0, 165, 0, 125, 90, 58, 34, 16)
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            }
        } else {
            // Fallback for devices without amplitude modulation
            val timings = if (doubleEcho) {
                longArrayOf(0L, 55L, 140L, 180L, 650L, 45L, 140L, 110L)
            } else {
                longArrayOf(0L, 55L, 140L, 190L)
            }
            VibrationEffect.createWaveform(timings, -1)
        }

        try {
            vibrator.vibrate(effect)
        } catch (_: Exception) {
            // Ignore vibration failures on restricted hardware
        }
    }

    fun playGentleTick(context: Context) {
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        try {
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createOneShot(35L, 70)
            } else {
                VibrationEffect.createOneShot(35L, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vibrator.vibrate(effect)
        } catch (_: Exception) {}
    }

    private fun isCallActive(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val mode = am.mode
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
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
