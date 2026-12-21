package com.stillpoint.wuwei.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.stillpoint.wuwei.model.RandomMode
import com.stillpoint.wuwei.model.StillpointConfig
import com.stillpoint.wuwei.model.StillpointPrefs
import com.stillpoint.wuwei.receiver.ChimeAlarmReceiver
import java.util.Calendar
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

object ChimeScheduler {
    private const val ALARM_REQUEST_CODE = 108108

    fun isMinuteAllowed(config: StillpointConfig, dayOfWeek: Int, minOfDay: Int): Boolean {
        if (!config.activeDays.contains(dayOfWeek)) return false

        val inWindow = if (config.startMin <= config.endMin) {
            minOfDay in config.startMin until config.endMin
        } else {
            minOfDay >= config.startMin || minOfDay < config.endMin
        }
        if (!inWindow) return false

        for (qb in config.quietBlocks) {
            if (!qb.enabled) continue
            val inQuiet = if (qb.startMin <= qb.endMin) {
                minOfDay in qb.startMin until qb.endMin
            } else {
                minOfDay >= qb.startMin || minOfDay < qb.endMin
            }
            if (inQuiet) return false
        }
        return true
    }

    fun sampleIntervalMinutes(config: StillpointConfig): Int {
        val avg = config.avgIntervalMin.toDouble().coerceIn(15.0, 120.0)
        return when (config.randomMode) {
            RandomMode.STEADY -> {
                val spread = avg * 0.10
                max(5, (avg + (Random.nextDouble() * 2.0 - 1.0) * spread).roundToInt())
            }
            RandomMode.NATURAL -> {
                val spread = avg * 0.25
                max(8, (avg + (Random.nextDouble() * 2.0 - 1.0) * spread).roundToInt())
            }
            RandomMode.ORGANIC -> {
                val spread = avg * 0.45
                max(10, (avg + (Random.nextDouble() * 2.0 - 1.0) * spread).roundToInt())
            }
            RandomMode.POISSON -> {
                val minGap = min(12.0, max(5.0, avg * 0.25))
                val remMean = max(5.0, avg - minGap)
                val u = max(0.01, Random.nextDouble())
                val draw = -ln(u) * remMean
                min(avg * 2.4, minGap + draw).roundToInt()
            }
        }
    }

    fun computeNextValidChime(config: StillpointConfig, fromMillis: Long = System.currentTimeMillis()): Long {
        if (!config.enabled || config.activeDays.isEmpty()) return 0L

        val baseMillis = max(fromMillis, config.pausedUntilMillis)
        val intervalMin = sampleIntervalMinutes(config)
        val cal = Calendar.getInstance().apply {
            timeInMillis = baseMillis + intervalMin * 60_000L
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // Walk forward up to 8 days to find the next allowed minute
        for (step in 0 until 8 * 24 * 60) {
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            val minOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            if (isMinuteAllowed(config, dow, minOfDay)) {
                return cal.timeInMillis
            }
            cal.add(Calendar.MINUTE, 1)
        }
        return 0L
    }

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleNext(context: Context, config: StillpointConfig, forceRecompute: Boolean = true): StillpointConfig {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildPendingIntent(context)

        if (!config.enabled || config.activeDays.isEmpty()) {
            am.cancel(pendingIntent)
            val updated = config.copy(nextChimeAtMillis = 0L)
            StillpointPrefs.save(context, updated)
            return updated
        }

        val now = System.currentTimeMillis()
        val triggerAt = if (!forceRecompute && config.nextChimeAtMillis > now) {
            config.nextChimeAtMillis
        } else {
            computeNextValidChime(config, now)
        }

        if (triggerAt <= 0L) {
            am.cancel(pendingIntent)
            val updated = config.copy(nextChimeAtMillis = 0L)
            StillpointPrefs.save(context, updated)
            return updated
        }

        scheduleAtExactMillis(context, am, pendingIntent, triggerAt)
        val updated = config.copy(nextChimeAtMillis = triggerAt)
        StillpointPrefs.save(context, updated)
        return updated
    }

    fun scheduleQuickTest(context: Context, delaySeconds: Int = 5) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = buildPendingIntent(context)
        val triggerAt = System.currentTimeMillis() + delaySeconds * 1000L
        scheduleAtExactMillis(context, am, pendingIntent, triggerAt)
    }

    private fun scheduleAtExactMillis(
        context: Context,
        am: AlarmManager,
        pendingIntent: PendingIntent,
        triggerAt: Long
    ) {
        am.cancel(pendingIntent)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ChimeAlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
