package com.stillpoint.wuwei.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.stillpoint.wuwei.model.StillpointPrefs
import com.stillpoint.wuwei.schedule.ChimeScheduler

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val config = StillpointPrefs.load(context)
        if (config.enabled) {
            ChimeScheduler.scheduleNext(context, config, forceRecompute = false)
        }
    }
}
