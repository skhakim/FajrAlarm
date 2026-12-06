package com.fajralarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.fajralarm.core.Settings

/** Fired by AlarmManager at each alarm instant. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmScheduler.ACTION_RING) return
        val date = intent.getStringExtra(AlarmScheduler.EXTRA_PLAN_DATE).orEmpty()
        val alreadySolved = date.isNotEmpty() && date <= Settings(context).solvedDay
        if (!alreadySolved) {
            ContextCompat.startForegroundService(
                context,
                RingService.startIntent(
                    context, date,
                    intent.getIntExtra(AlarmScheduler.EXTRA_INDEX, 0),
                    intent.getIntExtra(AlarmScheduler.EXTRA_TOTAL, 1),
                    test = false,
                ),
            )
        }
        // Keep the rest of today's alarms (or roll over to tomorrow after the last one).
        AlarmScheduler.reschedule(context)
    }
}

/** Alarms don't survive reboots, app updates or clock/timezone changes: put them back. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.reschedule(context)
    }
}
