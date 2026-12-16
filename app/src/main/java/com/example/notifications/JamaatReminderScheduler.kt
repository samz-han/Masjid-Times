package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.MasjidDatabase
import com.example.data.local.RoomModelMapper.toDomain
import com.example.data.local.UserPreferencesRepository
import com.example.domain.model.PrayerName
import com.example.i18n.AppLanguage
import com.example.i18n.stringsFor
import com.example.util.MosqueTimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object JamaatReminderScheduler {

    suspend fun rescheduleAll(context: Context) {
        val prefs = UserPreferencesRepository(context).preferencesFlow.first()
        val dao = MasjidDatabase.getInstance(context).masjidDao()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        // Cancel existing reminder slots first
        cancelAllSlots(context, alarmManager)

        if (!prefs.jamaatRemindersEnabled || !NotificationHelper.hasNotificationPermission(context)) {
            return
        }

        val favourites = dao.getFavouritesOnce().filter { it.notificationsEnabled }
        if (favourites.isEmpty()) return

        val strings = stringsFor(prefs.language)
        val now = System.currentTimeMillis()
        var slotIndex = 100

        for (fav in favourites.take(5)) {
            val mosque = dao.getCachedMosque(fav.mosqueId)?.toDomain() ?: continue
            val schedules = dao.getSchedulesForMosqueOnce(fav.mosqueId).map { it.toDomain() }
            val activeSchedule = MosqueTimeUtils.resolveScheduleForToday(schedules, mosque.timezone, now)
            val resolved = MosqueTimeUtils.resolveDailyTimes(activeSchedule, mosque.timezone, now) ?: continue

            for (prayer in PrayerName.entries) {
                val jamaat = resolved.pairFor(prayer).jamaat
                val offset = prefs.offsetFor(prayer)
                val triggerAt = MosqueTimeUtils.nextOccurrenceMillisInTimezone(
                    timezoneId = mosque.timezone,
                    hhMm = jamaat,
                    offsetMinutesBefore = offset,
                    nowMillis = now
                ) ?: continue

                val intent = Intent(context, JamaatReminderReceiver::class.java).apply {
                    putExtra(EXTRA_MOSQUE_ID, mosque.id)
                    putExtra(EXTRA_MOSQUE_NAME, mosque.name)
                    putExtra(EXTRA_PRAYER_LABEL, prayer.label(strings))
                    putExtra(EXTRA_OFFSET_MIN, offset)
                    putExtra(EXTRA_NOTIFICATION_ID, slotIndex)
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    slotIndex,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                slotIndex++
            }
        }
    }

    private fun cancelAllSlots(context: Context, alarmManager: AlarmManager) {
        for (code in 100..130) {
            val intent = Intent(context, JamaatReminderReceiver::class.java)
            val existing = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (existing != null) {
                alarmManager.cancel(existing)
                existing.cancel()
            }
        }
    }

    const val EXTRA_MOSQUE_ID = "extra_mosque_id"
    const val EXTRA_MOSQUE_NAME = "extra_mosque_name"
    const val EXTRA_PRAYER_LABEL = "extra_prayer_label"
    const val EXTRA_OFFSET_MIN = "extra_offset_min"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
}

class JamaatReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferencesRepository(context).preferencesFlow.first()
                val strings = stringsFor(prefs.language)
                val mosqueId = intent.getStringExtra(JamaatReminderScheduler.EXTRA_MOSQUE_ID)
                val mosqueName = intent.getStringExtra(JamaatReminderScheduler.EXTRA_MOSQUE_NAME) ?: strings.appName
                val prayerLabel = intent.getStringExtra(JamaatReminderScheduler.EXTRA_PRAYER_LABEL) ?: ""
                val offset = intent.getIntExtra(JamaatReminderScheduler.EXTRA_OFFSET_MIN, 15)
                val notifId = intent.getIntExtra(JamaatReminderScheduler.EXTRA_NOTIFICATION_ID, 100)

                val body = if (prefs.language == AppLanguage.URDU) {
                    "$mosqueName میں $prayerLabel کی جماعت $offset منٹ میں ہے۔"
                } else {
                    "$prayerLabel Jamaat at $mosqueName starts in $offset minutes."
                }

                NotificationHelper.showNotification(
                    context = context,
                    channelId = NotificationHelper.CHANNEL_JAMAAT_REMINDERS,
                    notificationId = notifId,
                    title = strings.reminderNotificationTitle,
                    body = body,
                    mosqueId = mosqueId
                )
                JamaatReminderScheduler.rescheduleAll(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_TIMEZONE_CHANGED) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    JamaatReminderScheduler.rescheduleAll(context)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
