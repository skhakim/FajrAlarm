package com.fajralarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.fajralarm.MainActivity
import com.fajralarm.core.FajrPlan
import com.fajralarm.core.PrayerTimes
import com.fajralarm.core.Settings
import com.fajralarm.core.SunTimes
import java.time.LocalDate
import java.time.ZoneId

/** One day's Fajr window and the alarm instants inside it. */
data class Plan(val date: LocalDate, val sun: SunTimes, val times: List<Long>)

object AlarmScheduler {
    const val ACTION_RING = "com.fajralarm.RING"
    const val EXTRA_PLAN_DATE = "plan_date"
    const val EXTRA_INDEX = "index"
    const val EXTRA_TOTAL = "total"
    const val EXTRA_TEST = "test"

    /** The first unsolved day (today, else tomorrow, ...) that still has an alarm in the future. */
    fun nextPlan(
        s: Settings,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Plan? {
        val place = s.place ?: return null
        var date = LocalDate.now(zone)
        repeat(4) {
            // Once a challenge is solved for a day, that day's remaining alarms are skipped.
            if (date.toString() > s.solvedDay) {
                PrayerTimes.compute(date, place.lat, place.lng, s.fajrAngle)?.let { sun ->
                    val times = FajrPlan.alarmTimes(sun.fajr, sun.sunrise, s.alarmCount)
                    if (times.any { it > now }) return Plan(date, sun, times)
                }
            }
            date = date.plusDays(1)
        }
        return null
    }

    /** Cancel everything and schedule the remaining alarms of the next unsolved day. Safe to call any time. */
    fun reschedule(ctx: Context) {
        val s = Settings(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        for (i in 0 until FajrPlan.MAX_ALARMS) {
            PendingIntent.getBroadcast(ctx, i, ringIntent(ctx), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                ?.let { am.cancel(it); it.cancel() }
        }
        if (!s.enabled) return

        val now = System.currentTimeMillis()
        val plan = nextPlan(s, now) ?: return
        val show = PendingIntent.getActivity(
            ctx, 100, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        try {
            plan.times.forEachIndexed { i, t ->
                if (t <= now) return@forEachIndexed
                val intent = ringIntent(ctx)
                    .putExtra(EXTRA_PLAN_DATE, plan.date.toString())
                    .putExtra(EXTRA_INDEX, i)
                    .putExtra(EXTRA_TOTAL, plan.times.size)
                val op = PendingIntent.getBroadcast(ctx, i, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                // setAlarmClock: exact and fires through Doze.
                am.setAlarmClock(AlarmManager.AlarmClockInfo(t, show), op)
            }
            s.alarmsBlocked = false
        } catch (e: SecurityException) {
            // The system refused exact alarms: remember it so the UI can ask for the permission instead of crashing.
            s.alarmsBlocked = true
        }
    }

    private fun ringIntent(ctx: Context) = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_RING)
}
