package com.stillpoint.wuwei.receiver

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.stillpoint.wuwei.MainActivity
import com.stillpoint.wuwei.audio.ChimeSynthesizer
import com.stillpoint.wuwei.model.StillpointPrefs
import com.stillpoint.wuwei.schedule.ChimeScheduler
import kotlin.concurrent.thread

class ChimeAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "stillpoint_chime_channel"
        private const val NOTIFICATION_ID = 10801
        private val BREATH_CUES = listOf(
            "Wu Wei — Drop your shoulders and let the exhale last twice as long as the inhale.",
            "Return to center — Feel your feet on the floor and soften your jaw.",
            "One unhurried breath — Inhale gently for 3… exhale slowly for 6.",
            "Soften & notice — Rest in the quiet space between thoughts."
        )
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val config = StillpointPrefs.load(context)
        if (!config.enabled) return

        val pendingResult = goAsync()
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Stillpoint:ChimeWakeLock")
        wakeLock.acquire(15_000L)

        thread(name = "StillpointChimeThread") {
            try {
                val suppressedByDnd = config.respectDnd && isPhoneMutedOrDnd(context)
                if (!suppressedByDnd) {
                    if (config.breathCue) {
                        postBreathNotification(context)
                    }
                    ChimeSynthesizer.playBlocking(
                        sound = config.sound,
                        volume = config.volume,
                        decaySeconds = config.decaySeconds,
                        softAttack = config.softAttack,
                        doubleChime = config.doubleChime
                    )
                }
            } finally {
                // Always schedule the next random chime
                ChimeScheduler.scheduleNext(context, config, forceRecompute = true)
                if (wakeLock.isHeld) {
                    wakeLock.release()
                }
                pendingResult.finish()
            }
        }
    }

    private fun isPhoneMutedOrDnd(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return true

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val filter = nm.currentInterruptionFilter
        return filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
               filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    private fun postBreathNotification(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Mindfulness Chimes",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Gentle mindfulness reminders when Stillpoint chimes"
            setSound(null, null) // Audio is synthesized directly by ChimeSynthesizer
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)

        val openIntent = Intent(context, MainActivity::class.java)
        val contentPi = PendingIntent.getActivity(
            context, 0, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val cue = BREATH_CUES.random()
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Stillpoint 無為")
            .setContentText(cue)
            .setStyle(NotificationCompat.BigTextStyle().bigText(cue))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()

        nm.notify(NOTIFICATION_ID, notif)
    }
}
