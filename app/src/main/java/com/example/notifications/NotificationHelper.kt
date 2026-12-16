package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    const val CHANNEL_JAMAAT_REMINDERS = "jamaat_reminders"
    const val CHANNEL_SCHEDULE_UPDATES = "schedule_updates"
    const val CHANNEL_NEARBY_MOSQUES = "nearby_mosques"
    const val CHANNEL_JUMMAH_UPDATES = "jummah_updates"

    fun ensureChannels(context: Context, isUrdu: Boolean = true) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channels = listOf(
            NotificationChannel(
                CHANNEL_JAMAAT_REMINDERS,
                if (isUrdu) "جماعت کی یاددہانی" else "Jamaat Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = if (isUrdu) "جماعت سے پہلے مقررہ وقت پر یاددہانی" else "Custom reminders before Jamaat"
            },
            NotificationChannel(
                CHANNEL_SCHEDULE_UPDATES,
                if (isUrdu) "شیڈول کی تبدیلیاں" else "Schedule Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = if (isUrdu) "پسندیدہ مساجد کے نماز اوقات میں تبدیلی" else "Updates when followed mosque timetables change"
            },
            NotificationChannel(
                CHANNEL_NEARBY_MOSQUES,
                if (isUrdu) "قریبی نئی مساجد" else "Nearby Mosques",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = if (isUrdu) "قریب نئی رجسٹرڈ مساجد کی اطلاع" else "Alerts when a nearby mosque is registered or verified"
            },
            NotificationChannel(
                CHANNEL_JUMMAH_UPDATES,
                if (isUrdu) "جمعہ کی تبدیلیاں" else "Jummah Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = if (isUrdu) "جمعہ کے خطبہ اور جماعت کی تبدیلی" else "Friday prayer timing updates"
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        mosqueId: String? = null
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (mosqueId != null) putExtra("mosqueId", mosqueId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) { }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            } catch (_: Exception) { }
        }
    }
}
