package com.example.notifications

import com.example.R
import com.example.data.local.MasjidDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.MosqueRepository
import com.example.i18n.stringsFor
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MasjidMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        CoroutineScope(Dispatchers.IO).launch {
            val prefsRepo = UserPreferencesRepository(applicationContext)
            prefsRepo.saveFcmToken(token)
            val prefs = prefsRepo.preferencesFlow.first()
            val dao = MasjidDatabase.getInstance(applicationContext).masjidDao()
            val favIds = dao.getFavouritesOnce().filter { it.notificationsEnabled }.map { it.mosqueId }
            val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
            MosqueRepository(db, dao).updateNotificationToken(
                fcmToken = token,
                subscribedMosqueIds = favIds,
                nearbyAlertsEnabled = prefs.nearbyMosqueAlerts,
                scheduleChangeAlerts = prefs.scheduleChangeAlerts,
                jummahAlerts = prefs.jummahAlerts,
                latitude = prefs.selectedLat,
                longitude = prefs.selectedLng
            )
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        CoroutineScope(Dispatchers.IO).launch {
            val prefs = UserPreferencesRepository(applicationContext).preferencesFlow.first()
            val strings = stringsFor(prefs.language)
            val type = message.data["type"] ?: "schedule_changed"
            val mosqueId = message.data["mosqueId"]

            val (allowed, channelId) = when (type) {
                "new_mosque" -> prefs.nearbyMosqueAlerts to NotificationHelper.CHANNEL_NEARBY_MOSQUES
                "jummah_update" -> prefs.jummahAlerts to NotificationHelper.CHANNEL_JUMMAH_UPDATES
                else -> prefs.scheduleChangeAlerts to NotificationHelper.CHANNEL_SCHEDULE_UPDATES
            }
            if (!allowed) return@launch

            val title = message.notification?.title
                ?: message.data["title"]
                ?: strings.appName
            val body = message.notification?.body
                ?: message.data["body"]
                ?: strings.notifyScheduleChanged

            NotificationHelper.showNotification(
                context = applicationContext,
                channelId = channelId,
                notificationId = (System.currentTimeMillis() % 100000).toInt(),
                title = title,
                body = body,
                mosqueId = mosqueId
            )

            // Refresh cached schedule if mosqueId provided
            if (!mosqueId.isNullOrBlank()) {
                val dao = MasjidDatabase.getInstance(applicationContext).masjidDao()
                val db = FirebaseFirestore.getInstance(applicationContext.getString(R.string.firestore_database_id))
                MosqueRepository(db, dao).loadMosqueDetails(mosqueId)
                JamaatReminderScheduler.rescheduleAll(applicationContext)
            }
        }
    }
}
