package com.diana.companion

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object DianaNotificationHelper {
    private const val NOTIFY_CHANNEL_ID = "diana_notify_channel"
    private const val NOTIFY_CHANNEL_NAME = "Diana 一般提醒"
    private const val ALARM_CHANNEL_ID = "diana_alarm_channel"
    private const val ALARM_CHANNEL_NAME = "Diana 強提醒鬧鐘"
    private const val KEEPALIVE_CHANNEL_ID = "diana_keepalive_channel"
    private const val KEEPALIVE_CHANNEL_NAME = "Diana 背景連線守護"
    const val ALARM_NOTIFICATION_ID = 7001
    const val KEEPALIVE_NOTIFICATION_ID = 7002

    @Volatile
    private var lastAlertKey: String = ""
    @Volatile
    private var lastAlertAtMs: Long = 0L

    @Synchronized
    private fun shouldSkipDuplicate(type: String, title: String, body: String): Boolean {
        val now = System.currentTimeMillis()
        val key = "$type|$title|$body"
        if (key == lastAlertKey && (now - lastAlertAtMs) < 3500L) {
            return true
        }
        lastAlertKey = key
        lastAlertAtMs = now
        return false
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val notifyChannel = NotificationChannel(
                NOTIFY_CHANNEL_ID,
                NOTIFY_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Diana 一般訊息與提醒通知"
            }
            manager.createNotificationChannel(notifyChannel)

            val alarmChannel = NotificationChannel(
                ALARM_CHANNEL_ID,
                ALARM_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Diana 全螢幕鬧鐘與緊急提醒"
                enableVibration(true)
                val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                if (alarmUri != null) {
                    setSound(
                        alarmUri,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
            }
            manager.createNotificationChannel(alarmChannel)

            val keepAliveChannel = NotificationChannel(
                KEEPALIVE_CHANNEL_ID,
                KEEPALIVE_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "遠端 Bot 運行時維持背景連線以即時接收提醒與鬧鐘"
                setShowBadge(false)
            }
            manager.createNotificationChannel(keepAliveChannel)
        }
    }

    fun buildKeepAliveNotification(context: Context, statusText: String): android.app.Notification {
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            KEEPALIVE_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, KEEPALIVE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Diana Companion 連線守護中")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun showNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
    ) {
        if (!hasNotificationPermission(context)) return
        if (shouldSkipDuplicate("notify", title, body)) return
        ensureChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NOTIFY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun triggerAlarm(
        context: Context,
        title: String,
        body: String,
        notificationId: Int = ALARM_NOTIFICATION_ID
    ) {
        if (shouldSkipDuplicate("alarm", title, body)) return
        ensureChannels(context)
        val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmActivity.EXTRA_TITLE, title)
            putExtra(AlarmActivity.EXTRA_BODY, body)
            putExtra(AlarmActivity.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (hasNotificationPermission(context)) {
            val notification = NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setOngoing(true)
                .setFullScreenIntent(fullScreenPendingIntent, true)
                .setContentIntent(fullScreenPendingIntent)
                .build()
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }

        runCatching { context.startActivity(alarmIntent) }
    }
}
