package com.example.util

import com.example.domain.model.NextPrayerInfo
import com.example.domain.model.PrayerName
import com.example.domain.model.PrayerSchedule
import com.example.domain.model.PrayerTimePair
import com.example.domain.model.ResolvedDailySchedule
import com.example.domain.model.ScheduleType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object MosqueTimeUtils {

    fun safeTimeZone(timezoneId: String?): TimeZone {
        if (timezoneId.isNullOrBlank()) return TimeZone.getDefault()
        val tz = TimeZone.getTimeZone(timezoneId)
        return if (tz.id == "GMT" && timezoneId != "GMT" && timezoneId != "UTC") {
            TimeZone.getDefault()
        } else {
            tz
        }
    }

    fun todayDateInTimezone(timezoneId: String, nowMillis: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = safeTimeZone(timezoneId)
        return fmt.format(Date(nowMillis))
    }

    fun dayOfMonthInTimezone(timezoneId: String, nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(safeTimeZone(timezoneId))
        cal.timeInMillis = nowMillis
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%02d", day)
    }

    fun currentMinutesOfDayInTimezone(timezoneId: String, nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance(safeTimeZone(timezoneId))
        cal.timeInMillis = nowMillis
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun parseHhMmToMinutes(timeStr: String?): Int? {
        if (timeStr.isNullOrBlank()) return null
        val parts = timeStr.trim().split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    fun isValidHhMm(timeStr: String): Boolean = parseHhMmToMinutes(timeStr) != null

    fun isValidIsoDate(dateStr: String): Boolean =
        Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateStr.trim())

    fun formatHhMmDisplay(timeStr: String, use24Hour: Boolean = false): String {
        val mins = parseHhMmToMinutes(timeStr) ?: return timeStr.ifBlank { "--:--" }
        val h = mins / 60
        val m = mins % 60
        if (use24Hour) {
            return String.format(Locale.US, "%02d:%02d", h, m)
        }
        val amPm = if (h < 12) "AM" else "PM"
        val h12 = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
    }

    fun formatTimestamp(millis: Long?, locale: Locale = Locale.getDefault()): String {
        if (millis == null || millis <= 0L) return "—"
        val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm", locale)
        return fmt.format(Date(millis))
    }

    fun resolveScheduleForToday(
        schedules: List<PrayerSchedule>,
        mosqueTimezone: String,
        nowMillis: Long = System.currentTimeMillis()
    ): PrayerSchedule? {
        if (schedules.isEmpty()) return null
        val today = todayDateInTimezone(mosqueTimezone, nowMillis)
        val active = schedules.filter { s ->
            today >= s.effectiveStartDate && today <= s.effectiveEndDate
        }
        val priority = listOf(
            ScheduleType.DAILY,
            ScheduleType.MONTHLY,
            ScheduleType.CUSTOM_RANGE,
            ScheduleType.SEASONAL
        )
        for (type in priority) {
            val match = active
                .filter { it.scheduleTypeEnum == type }
                .maxByOrNull { it.updatedAtMillis }
            if (match != null) return match
        }
        return schedules.maxByOrNull { it.updatedAtMillis }
    }

    fun resolveDailyTimes(
        schedule: PrayerSchedule?,
        mosqueTimezone: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ResolvedDailySchedule? {
        if (schedule == null) return null
        val dayKey = dayOfMonthInTimezone(mosqueTimezone, nowMillis)
        val base = schedule.dailyPrayerTimes
        val dayOverride = if (schedule.scheduleTypeEnum == ScheduleType.MONTHLY) {
            schedule.monthlyOverrides[dayKey]
        } else {
            null
        }

        fun pickPrayer(key: String): PrayerTimePair {
            val overridePair = dayOverride?.get(key)
            val basePair = base[key]
            val azan = overridePair?.azan?.takeIf { it.isNotBlank() } ?: basePair?.azan.orEmpty()
            val jamaat = overridePair?.jamaat?.takeIf { it.isNotBlank() } ?: basePair?.jamaat.orEmpty()
            return PrayerTimePair(azan = azan, jamaat = jamaat)
        }

        return ResolvedDailySchedule(
            scheduleId = schedule.id,
            scheduleType = schedule.scheduleTypeEnum,
            label = schedule.label,
            effectiveStartDate = schedule.effectiveStartDate,
            effectiveEndDate = schedule.effectiveEndDate,
            timezone = schedule.timezone.ifBlank { mosqueTimezone },
            fajr = pickPrayer("fajr"),
            dhuhr = pickPrayer("dhuhr"),
            asr = pickPrayer("asr"),
            maghrib = pickPrayer("maghrib"),
            isha = pickPrayer("isha"),
            sunriseTime = schedule.sunriseTime,
            jummahSessions = schedule.jummahSessions,
            eidSessions = schedule.eidSessions,
            updatedAtMillis = schedule.updatedAtMillis
        )
    }

    fun computeNextJamaat(
        resolved: ResolvedDailySchedule?,
        nowMillis: Long = System.currentTimeMillis()
    ): NextPrayerInfo? {
        if (resolved == null) return null
        val nowMins = currentMinutesOfDayInTimezone(resolved.timezone, nowMillis)
        val ordered = listOf(
            PrayerName.FAJR to resolved.fajr.jamaat,
            PrayerName.DHUHR to resolved.dhuhr.jamaat,
            PrayerName.ASR to resolved.asr.jamaat,
            PrayerName.MAGHRIB to resolved.maghrib.jamaat,
            PrayerName.ISHA to resolved.isha.jamaat
        )
        for ((prayer, jamaatStr) in ordered) {
            val mins = parseHhMmToMinutes(jamaatStr) ?: continue
            if (mins > nowMins) {
                return NextPrayerInfo(
                    prayer = prayer,
                    jamaatTime = jamaatStr,
                    minutesRemaining = mins - nowMins,
                    isTomorrow = false
                )
            }
        }
        val fajrMins = parseHhMmToMinutes(resolved.fajr.jamaat)
        if (fajrMins != null) {
            return NextPrayerInfo(
                prayer = PrayerName.FAJR,
                jamaatTime = resolved.fajr.jamaat,
                minutesRemaining = (24 * 60 - nowMins) + fajrMins,
                isTomorrow = true
            )
        }
        return null
    }

    fun nextOccurrenceMillisInTimezone(
        timezoneId: String,
        hhMm: String,
        offsetMinutesBefore: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        val targetMinutes = parseHhMmToMinutes(hhMm) ?: return null
        val tz = safeTimeZone(timezoneId)
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = nowMillis
        cal.set(Calendar.HOUR_OF_DAY, targetMinutes / 60)
        cal.set(Calendar.MINUTE, targetMinutes % 60)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.MINUTE, -offsetMinutesBefore)
        if (cal.timeInMillis <= nowMillis + 5000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
