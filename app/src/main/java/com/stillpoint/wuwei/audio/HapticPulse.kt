package com.stillpoint.wuwei.audio

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Silent Haptic "Pocket Pulse" and custom vibration preview helper.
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
                val timings = longArrayOf(
                    0L, 180L, 180L, 110L, 180L, 70L, 180L, 45L,
                    550L, 120L, 160L, 65L
                )
                val amplitudes = intArrayOf(
                    0, 220, 0, 160, 0, 110, 0, 65,
                    0, 165, 0, 85
                )
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                val timings = longArrayOf(0L, 220L, 200L, 120L, 200L, 75L, 200L, 45L)
                val amplitudes = intArrayOf(0, 225, 0, 165, 0, 110, 0, 65)
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            }
        } else {
            val timings = if (doubleEcho) {
                longArrayOf(0L, 220L, 200L, 120L, 200L, 75L, 500L, 120L, 180L, 65L)
            } else {
                longArrayOf(0L, 220L, 200L, 120L, 200L, 75L, 200L, 45L)
            }
            VibrationEffect.createWaveform(timings, -1)
        }

        try {
            vibrator.vibrate(effect)
        } catch (_: Exception) {}
    }

    fun playPattern(context: Context, pattern: LongArray) {
        if (pattern.size < 2) return
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        try {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (_: Exception) {}
    }

    fun playGentleTick(context: Context, durationMs: Long = 35L) {
        val vibrator = getVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        try {
            val clamped = durationMs.coerceIn(25L, 120L)
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createOneShot(clamped, 110)
            } else {
                VibrationEffect.createOneShot(clamped, VibrationEffect.DEFAULT_AMPLITUDE)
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
