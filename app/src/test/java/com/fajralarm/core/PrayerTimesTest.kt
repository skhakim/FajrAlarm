package com.fajralarm.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class PrayerTimesTest {
    private fun hm(ms: Long, zone: String): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.of(zone)).toLocalTime().toString().take(5)

    private fun minutes(hhmm: String): Int = hhmm.substring(0, 2).toInt() * 60 + hhmm.substring(3, 5).toInt()

    private fun assertClose(expected: String, actual: String, tolMin: Int = 2) {
        val d = Math.abs(minutes(expected) - minutes(actual))
        assertTrue("expected ~$expected but was $actual", d <= tolMin)
    }

    // Reference values from the independent `astral` astronomy library (18 degrees, +/- 2 min).
    @Test fun newYork_dec6() {
        val t = PrayerTimes.compute(LocalDate.of(2026, 12, 6), 40.7128, -74.0060, 18.0)!!
        assertClose("05:27", hm(t.fajr, "America/New_York"))
        assertClose("07:05", hm(t.sunrise, "America/New_York"))
    }

    @Test fun dhaka_dec6() {
        val t = PrayerTimes.compute(LocalDate.of(2026, 12, 6), 23.8103, 90.4125, 18.0)!!
        assertClose("05:07", hm(t.fajr, "Asia/Dhaka"))
        assertClose("06:27", hm(t.sunrise, "Asia/Dhaka"))
    }

    @Test fun sydney_dec6_eastOfUtcDate() {
        val t = PrayerTimes.compute(LocalDate.of(2026, 12, 6), -33.8688, 151.2093, 18.0)!!
        assertClose("03:54", hm(t.fajr, "Australia/Sydney"))
        assertClose("05:37", hm(t.sunrise, "Australia/Sydney"))
    }

    @Test fun londonSummer_fajrFallsBackWhenSunNeverReachesAngle() {
        val t = PrayerTimes.compute(LocalDate.of(2026, 6, 21), 51.5072, -0.1276, 18.0)!!
        assertTrue(t.fajr < t.sunrise)
        assertClose("04:43", hm(t.sunrise, "Europe/London"))
    }

    @Test fun polarNight_hasNoSunrise() {
        assertNull(PrayerTimes.compute(LocalDate.of(2026, 12, 21), 78.0, 15.0, 18.0))
    }

    @Test fun largerAngleMeansEarlierFajr() {
        val d = LocalDate.of(2026, 12, 6)
        val a15 = PrayerTimes.compute(d, 40.7128, -74.0060, 15.0)!!
        val a19 = PrayerTimes.compute(d, 40.7128, -74.0060, 19.5)!!
        assertTrue(a19.fajr < a15.fajr)
        assertEquals(a15.sunrise, a19.sunrise)
    }

    @Test fun alarms_areEvenlySpaced_andInsideTheWindow() {
        val t = PrayerTimes.compute(LocalDate.of(2026, 12, 6), 40.7128, -74.0060, 18.0)!!
        val alarms = FajrPlan.alarmTimes(t.fajr, t.sunrise, 10)
        assertEquals(10, alarms.size)
        // first = Fajr + 5 min, last = sunrise - 5 min (rounded to the minute)
        assertTrue(Math.abs(alarms.first() - (t.fajr + 5 * 60_000)) <= 30_000)
        assertTrue(Math.abs(alarms.last() - (t.sunrise - 5 * 60_000)) <= 30_000)
        val gaps = alarms.zipWithNext { a, b -> b - a }
        assertTrue("gaps differ by more than a minute: $gaps", gaps.max() - gaps.min() <= 60_000)
    }

    @Test fun oneAlarm_isAtFajrPlusFive() {
        val alarms = FajrPlan.alarmTimes(1_000_000_000L, 1_000_000_000L + 3_600_000, 1)
        assertEquals(1, alarms.size)
        assertTrue(Math.abs(alarms[0] - (1_000_000_000L + 300_000)) <= 30_000)
    }

    @Test fun tinyWindow_givesSingleMidpointAlarm() {
        val fajr = 1_000_000_000L
        val alarms = FajrPlan.alarmTimes(fajr, fajr + 8 * 60_000, 10)
        assertEquals(1, alarms.size)
    }

    @Test fun scramble_neverReturnsTheOriginalOrder_andKeepsAllWords() {
        repeat(200) {
            Sentences.pool.forEach { s ->
                val words = s.split(" ")
                val sc = Sentences.scramble(s)
                assertNotNull(sc)
                assertTrue(sc != words)
                assertEquals(words.sorted(), sc.sorted())
            }
        }
    }
}
