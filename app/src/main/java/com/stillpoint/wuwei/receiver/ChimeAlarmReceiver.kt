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
import com.stillpoint.wuwei.audio.WearHapticSender
import com.stillpoint.wuwei.model.StillpointConfig
import com.stillpoint.wuwei.model.StillpointPrefs
import com.stillpoint.wuwei.schedule.ChimeScheduler
import com.stillpoint.wuwei.sync.SheetPromptSync
import kotlin.concurrent.thread

class ChimeAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "oasis_chime_channel"
        private const val WATCH_CHANNEL_PREFIX = "oasis_watch_haptic_v"
        private const val NOTIFICATION_ID = 10801

        private val FALLBACK_BREATH_CUES = listOf(
            "Wu Wei — Drop your shoulders and let the exhale last twice as long as the inhale.",
            "Return to center — Feel your feet on the floor and soften your jaw.",
            "One unhurried breath — Inhale gently… exhale twice as long.",
            "Soften & notice — Rest in the quiet space between thoughts."
        )

        fun watchChannelId(version: Int): String = "${WATCH_CHANNEL_PREFIX}${version.coerceAtLeast(2)}"

        /**
         * Deletes old watch haptic channels so Android & Galaxy Watch 6 stay clean
         * and immediately apply the newly selected or tap-recorded vibration pattern.
         */
        fun cleanupOldWatchChannels(context: Context, keepVersion: Int) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val keepId = watchChannelId(keepVersion)
            nm.notificationChannels
                .map { it.id }
                .filter { it.startsWith(WATCH_CHANNEL_PREFIX) && it != keepId }
                .forEach { oldId ->
                    try {
                        nm.deleteNotificationChannel(oldId)
                    } catch (_: Exception) {}
                }
            // Also retire legacy v1 channel if present
            try {
                nm.deleteNotificationChannel("oasis_watch_haptic_channel")
            } catch (_: Exception) {}
        }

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
            val pattern = config.activeWatchPattern()
            val targetChannelId = if (useWatchHaptic) {
                watchChannelId(config.watchChannelVersion)
            } else {
                CHANNEL_ID
            }

            if (useWatchHaptic) {
                cleanupOldWatchChannels(context, config.watchChannelVersion)
                val watchChannel = NotificationChannel(
                    targetChannelId,
                    "Mindfulness Chimes (Watch: ${config.watchHapticPreset.title})",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Distinct wrist vibration pattern bridged to Galaxy Watch / Wear OS"
                    setSound(null, null)
                    enableVibration(true)
                    vibrationPattern = pattern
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
                forceWatchHaptic -> "Oasis 無為 · ${config.watchHapticPreset.title}"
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
                    .setVibrate(pattern)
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
        wakeLock.acquire(22_000L)

        thread(name = "OasisChimeThread") {
            try {
                // Daily silent sync from Google Sheets (if configured)
                if (config.autoSyncSheet && config.promptSheetUrl.isNotBlank()) {
                    val now = System.currentTimeMillis()
                    if (now - config.lastSheetSyncMillis >= SheetPromptSync.AUTO_SYNC_INTERVAL_MS) {
                        when (val res = SheetPromptSync.fetchPrompts(config.promptSheetUrl)) {
                            is SheetPromptSync.SyncResult.Success -> {
                                config = config.copy(
                                    personalPrompts = res.prompts,
                                    lastSheetSyncMillis = now,
                                    lastSheetSyncStatus = "Synced ${res.prompts.size} prompts"
                                )
                                StillpointPrefs.save(context, config)
                            }
                            is SheetPromptSync.SyncResult.Error -> {
                                config = config.copy(
                                    lastSheetSyncMillis = now,
                                    lastSheetSyncStatus = res.message
                                )
                                StillpointPrefs.save(context, config)
                            }
                        }
                    }
                }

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

                    var deliveredToWearCompanion = false
                    if (config.watchHapticEnabled) {
                        val wearResult = WearHapticSender.sendPulse(context, config, promptText)
                        deliveredToWearCompanion = wearResult is WearHapticSender.SendResult.Sent
                    }

                    if (config.breathCue || config.promptCardsEnabled || (config.watchHapticEnabled && !deliveredToWearCompanion)) {
                        // When the Wear OS companion handled the exact motor waveform,
                        // keep the phone notification silent to prevent double-buzzing.
                        val notifConfig = if (deliveredToWearCompanion) {
                            config.copy(watchHapticEnabled = false)
                        } else {
                            config
                        }
                        postMindfulnessNotification(
                            context = context,
                            config = notifConfig,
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
