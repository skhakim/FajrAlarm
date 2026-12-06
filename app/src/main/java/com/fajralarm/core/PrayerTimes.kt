package com.fajralarm.core

import java.time.LocalDate
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

/** Fajr and sunrise as epoch milliseconds. */
data class SunTimes(val fajr: Long, val sunrise: Long)

/**
 * Offline astronomical Fajr/sunrise calculation (no network, no libraries).
 * Pure Kotlin so it can be unit-tested on the JVM.
 */
object PrayerTimes {
    private const val SUNRISE_ALTITUDE = 0.833 // refraction + solar radius, degrees below horizon

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun fixAngle(a: Double) = ((a % 360) + 360) % 360

    private class Sun(val declination: Double, val equationOfTime: Double)

    private fun sunAt(jd: Double): Sun {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)))
        val e = 23.439 - 0.00000036 * d
        var ra = deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15.0
        ra = (ra + 24) % 24
        var eqt = q / 15.0 - ra
        if (eqt > 12) eqt -= 24
        if (eqt < -12) eqt += 24
        return Sun(deg(asin(sin(rad(e)) * sin(rad(l)))), eqt)
    }

    /** Hours between solar noon and the sun reaching [altitudeBelowHorizon] degrees below the horizon. */
    private fun hourAngle(lat: Double, declination: Double, altitudeBelowHorizon: Double): Double? {
        val c = (sin(rad(-altitudeBelowHorizon)) - sin(rad(lat)) * sin(rad(declination))) /
            (cos(rad(lat)) * cos(rad(declination)))
        return if (c < -1.0 || c > 1.0) null else deg(acos(c)) / 15.0
    }

    /**
     * @param date calendar date of the Fajr you want
     * @param lat degrees north, @param lng degrees east
     * @param fajrAngle sun depression angle for Fajr (e.g. 18.0)
     * @return null when the sun never rises/sets that day (polar regions)
     */
    fun compute(date: LocalDate, lat: Double, lng: Double, fajrAngle: Double): SunTimes? {
        val la = lat.coerceIn(-89.5, 89.5)
        val jd0 = date.toEpochDay() + 2440587.5 // Julian day at 00:00 UT
        val noonSun = sunAt(jd0 + 0.5 - lng / 360.0)
        val transit = 12.0 - lng / 15.0 - noonSun.equationOfTime // UT hours of solar noon

        fun event(altitude: Double, beforeNoon: Boolean): Double? {
            var t = transit
            repeat(3) {
                val s = sunAt(jd0 + t / 24.0)
                val h = hourAngle(la, s.declination, altitude) ?: return null
                t = transit + if (beforeNoon) -h else h
            }
            return t
        }

        val sunrise = event(SUNRISE_ALTITUDE, true) ?: return null
        val sunset = event(SUNRISE_ALTITUDE, false) ?: return null
        // At high latitudes the sun may never reach the Fajr angle: use the angle-based night fraction.
        val fajr = event(fajrAngle, true) ?: run {
            val night = 24.0 - (sunset - sunrise)
            sunrise - night * (fajrAngle / 60.0)
        }

        val dayStart = date.toEpochDay() * 86_400_000L
        return SunTimes(dayStart + (fajr * 3_600_000.0).toLong(), dayStart + (sunrise * 3_600_000.0).toLong())
    }
}

/** Turns one day's Fajr/sunrise into the list of alarm instants. */
object FajrPlan {
    const val MARGIN_MS = 5 * 60_000L
    const val MAX_ALARMS = 40
    const val DEFAULT_ALARMS = 10

    /**
     * [n] alarms spaced evenly from (Fajr + 5 min) to (sunrise - 5 min), both ends included.
     * Times are rounded to the nearest minute.
     */
    fun alarmTimes(fajr: Long, sunrise: Long, n: Int): List<Long> {
        val start = fajr + MARGIN_MS
        val end = sunrise - MARGIN_MS
        if (end <= start) return listOf(roundToMinute((fajr + sunrise) / 2)) // window too short: one alarm mid-way
        val count = n.coerceIn(1, MAX_ALARMS)
        if (count == 1) return listOf(roundToMinute(start))
        val step = (end - start).toDouble() / (count - 1)
        return List(count) { roundToMinute(start + (it * step).toLong()) }.distinct()
    }

    fun forDate(date: LocalDate, lat: Double, lng: Double, fajrAngle: Double, n: Int): List<Long> {
        val st = PrayerTimes.compute(date, lat, lng, fajrAngle) ?: return emptyList()
        return alarmTimes(st.fajr, st.sunrise, n)
    }

    private fun roundToMinute(ms: Long) = round(ms / 60_000.0).toLong() * 60_000L
}
