package com.example

import com.example.domain.model.PrayerName
import com.example.domain.model.PrayerSchedule
import com.example.domain.model.PrayerTimePair
import com.example.domain.model.ScheduleType
import com.example.util.GeohashUtil
import com.example.util.MosqueTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MasjidTimesUnitTests {

    @Test
    fun `geohash encoding and distance calculation work worldwide`() {
        val lahoreHash = GeohashUtil.encode(31.5204, 74.3587, precision = 5)
        val londonHash = GeohashUtil.encode(51.5072, -0.1276, precision = 5)
        assertEquals(5, lahoreHash.length)
        assertEquals(5, londonHash.length)
        assertTrue(lahoreHash != londonHash)

        val prefixes = GeohashUtil.boundsAndNeighbors(31.5204, 74.3587, precision = 5)
        assertTrue(prefixes.contains(lahoreHash))
        assertTrue(prefixes.size <= 9)

        val distKm = GeohashUtil.distanceKm(31.5204, 74.3587, 31.5820, 74.3294)
        assertTrue(distKm in 5.0..12.0)
    }

    @Test
    fun `prayer schedule resolves daily, monthly overrides, and excludes sunrise from prayer rows`() {
        val tz = "Asia/Karachi"
        val cal = Calendar.getInstance(TimeZone.getTimeZone(tz)).apply {
            set(2026, Calendar.MARCH, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = cal.timeInMillis

        val monthlySchedule = PrayerSchedule(
            id = "sch_monthly",
            mosqueId = "msq_1",
            scheduleType = ScheduleType.MONTHLY.name,
            label = "March Timetable",
            effectiveStartDate = "2026-03-01",
            effectiveEndDate = "2026-03-31",
            timezone = tz,
            dailyPrayerTimes = mapOf(
                "fajr" to PrayerTimePair("05:00", "05:30"),
                "dhuhr" to PrayerTimePair("12:15", "13:15"),
                "asr" to PrayerTimePair("16:00", "16:30"),
                "maghrib" to PrayerTimePair("18:10", "18:13"),
                "isha" to PrayerTimePair("19:30", "20:00")
            ),
            monthlyOverrides = mapOf(
                "15" to mapOf(
                    "fajr" to PrayerTimePair("04:50", "05:20")
                )
            ),
            sunriseTime = "06:18"
        )

        val picked = MosqueTimeUtils.resolveScheduleForToday(listOf(monthlySchedule), tz, nowMillis)
        assertNotNull(picked)
        val resolved = MosqueTimeUtils.resolveDailyTimes(picked, tz, nowMillis)
        assertNotNull(resolved)

        // Day 15 override applied for Fajr while other prayers keep base monthly schedule
        assertEquals("05:20", resolved?.fajr?.jamaat)
        assertEquals("13:15", resolved?.dhuhr?.jamaat)
        assertEquals("06:18", resolved?.sunriseTime)

        // Next prayer at 10:00 AM is Dhuhr (not Sunrise)
        val next = MosqueTimeUtils.computeNextJamaat(resolved, nowMillis)
        assertEquals(PrayerName.DHUHR, next?.prayer)
        assertEquals(false, next?.isTomorrow)
    }

    @Test
    fun `next jamaat rolls over to tomorrow fajr after isha`() {
        val tz = "Europe/London"
        val cal = Calendar.getInstance(TimeZone.getTimeZone(tz)).apply {
            set(2026, Calendar.MARCH, 15, 22, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val schedule = PrayerSchedule(
            id = "sch_daily",
            mosqueId = "msq_uk",
            scheduleType = ScheduleType.DAILY.name,
            label = "Daily",
            effectiveStartDate = "2026-01-01",
            effectiveEndDate = "2026-12-31",
            timezone = tz,
            dailyPrayerTimes = mapOf(
                "fajr" to PrayerTimePair("04:30", "05:00"),
                "dhuhr" to PrayerTimePair("12:30", "13:00"),
                "asr" to PrayerTimePair("16:00", "16:30"),
                "maghrib" to PrayerTimePair("18:20", "18:25"),
                "isha" to PrayerTimePair("20:00", "20:15")
            ),
            sunriseTime = "06:15"
        )
        val resolved = MosqueTimeUtils.resolveDailyTimes(schedule, tz, cal.timeInMillis)
        val next = MosqueTimeUtils.computeNextJamaat(resolved, cal.timeInMillis)
        assertEquals(PrayerName.FAJR, next?.prayer)
        assertEquals(true, next?.isTomorrow)
    }
}
