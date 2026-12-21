package com.stillpoint.wuwei.receiver

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.stillpoint.wuwei.MainActivity
import com.stillpoint.wuwei.audio.ChimeSynthesizer
import com.stillpoint.wuwei.audio.HapticPulse
import com.stillpoint.wuwei.model.StillpointConfig
import com.stillpoint.wuwei.model.StillpointPrefs
import com.stillpoint.wuwei.schedule.ChimeScheduler
import kotlin.concurrent.thread

class ChimeAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "oasis_chime_channel"
        const val CHANNEL_WATCH_HAPTIC_ID = "oasis_watch_haptic_channel"
        private const val NOTIFICATION_ID = 10801

        // Distinct bell-strike + two fading echoes cadence for Wear OS / Galaxy Watch 6
        val WATCH_VIBRATION_PATTERN = longArrayOf(0L, 120L, 180L, 70L, 140L, 45L)

        private val FALLBACK_BREATH_CUES = listOf(
            "Wu Wei — Drop your shoulders and let the exhale last twice as long as the inhale.",
            "Return to center — Feel your feet on the floor and soften your jaw.",
            "One unhurried breath — Inhale gently… exhale twice as long.",
            "Soften & notice — Rest in the quiet space between thoughts."
        )

        fun postMindfulnessNotification(
            context: Context,
            config: StillpointConfig,
            promptText: String?,
            forceWatchHaptic: Boolean = false
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val useWatchHaptic = config.watchHapticEnabled || forceWatchHaptic
            val targetChannelId = if (useWatchHaptic) CHANNEL_WATCH_HAPTIC_ID else CHANNEL_ID

            if (useWatchHaptic) {
                val watchChannel = NotificationChannel(
                    CHANNEL_WATCH_HAPTIC_ID,
                    "Mindfulness Chimes (Watch Haptic)",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Silent on-screen cue with a distinct wrist vibration for Galaxy Watch / Wear OS"
                    setSound(null, null)
                    enableVibration(true)
                    vibrationPattern = WATCH_VIBRATION_PATTERN
                }
                nm.createNotificationChannel(watchChannel)
            } else {
                val silentChannel = NotificationChannel(
                    CHANNEL_ID,
                    "Mindfulness Chimes",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Gentle mindfulness reminders when Oasis chimes"
                    setSound(null, null)
                    enableVibration(false)
                }
                nm.createNotificationChannel(silentChannel)
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_FROM_CHIME, true)
                if (promptText != null) {
                    putExtra(MainActivity.EXTRA_PROMPT_TEXT, promptText)
                }
            }
            val contentPi = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val displayBody = promptText ?: FALLBACK_BREATH_CUES.random()
            val title = when {
                forceWatchHaptic -> "Oasis 無為 · Wrist Pulse"
                config.hapticOnlyMode -> "Oasis 無為 · Pocket Pulse"
                else -> "Oasis 無為 · Tap to breathe 2:1"
            }

            val builder = NotificationCompat.Builder(context, targetChannelId)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(displayBody)
                .setStyle(NotificationCompat.BigTextStyle().bigText(displayBody))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setOnlyAlertOnce(false)
                .setLocalOnly(false)
                .setContentIntent(contentPi)
                .extend(NotificationCompat.WearableExtender())

            if (useWatchHaptic) {
                builder
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setVibrate(WATCH_VIBRATION_PATTERN)
                    .setSilent(false)
            } else {
                builder
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setSilent(true)
            }

            // Cancel any stale notification first so Wear OS always delivers a fresh wrist pulse
            nm.cancel(NOTIFICATION_ID)
            nm.notify(NOTIFICATION_ID, builder.build())
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        var config = StillpointPrefs.load(context)
        if (!config.enabled) return

        val pendingResult = goAsync()
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Oasis:ChimeWakeLock")
        wakeLock.acquire(18_000L)

        thread(name = "OasisChimeThread") {
            try {
                val suppressedByDnd = config.respectDnd && isDndActive(context)
                if (!suppressedByDnd) {
                    val promptText: String? = if (config.promptCardsEnabled) {
                        val (nextPrompt, nextIdx) = config.nextPromptAndIndex()
                        config = config.copy(lastPromptIndex = nextIdx)
                        StillpointPrefs.save(context, config)
                        nextPrompt
                    } else {
                        null
                    }

                    if (config.breathCue || config.promptCardsEnabled || config.watchHapticEnabled) {
                        postMindfulnessNotification(
                            context = context,
                            config = config,
                            promptText = promptText,
                            forceWatchHaptic = false
                        )
                    }

                    if (config.hapticOnlyMode) {
                        HapticPulse.playPocketPulse(
                            context = context,
                            doubleEcho = config.doubleChime,
                            respectCalls = true
                        )
                    } else {
                        ChimeSynthesizer.playWithMasterVolume(
                            context = context,
                            sound = config.sound,
                            masterVolume = config.volume,
                            decaySeconds = config.decaySeconds,
                            softAttack = config.softAttack,
                            doubleChime = config.doubleChime,
                            respectCalls = true,
                            duckMedia = config.isDuckingEnabled(config.sound)
                        )
                    }
                }
            } finally {
                ChimeScheduler.scheduleNext(context, config, forceRecompute = true)
                if (wakeLock.isHeld) {
                    wakeLock.release()
                }
                pendingResult.finish()
            }
        }
    }

    private fun isDndActive(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val filter = nm.currentInterruptionFilter
        return filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
               filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }
}
