package com.diana.companion

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.diana.companion.data.DianaReminderItem
import com.diana.companion.data.LocalDianaStore
import java.time.LocalDateTime
import java.time.ZoneId

class DianaAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Diana 提醒"
        val pushType = intent.getStringExtra(EXTRA_PUSH_TYPE) ?: "notify"

        val notifTitle = if (pushType == "alarm") "Diana 鬧鐘" else "Diana 提醒"
        if (pushType == "alarm") {
            DianaNotificationHelper.triggerAlarm(context, notifTitle, title)
        } else {
            DianaNotificationHelper.showNotification(context, notifTitle, title)
        }

        if (reminderId.isNotBlank()) {
            val store = LocalDianaStore(context)
            val current = store.load()
            val updated = current.reminders.filterNot { it.id == reminderId }
            if (updated.size != current.reminders.size) {
                store.save(current.copy(reminders = updated))
            }
        }
    }

    companion object {
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_PUSH_TYPE = "extra_push_type"
    }
}

object AlarmScheduler {
    fun schedule(context: Context, item: DianaReminderItem) {
        val triggerMs = parseTriggerMillis(item.triggerAt) ?: return
        if (triggerMs <= System.currentTimeMillis()) return

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, DianaAlarmReceiver::class.java).apply {
            putExtra(DianaAlarmReceiver.EXTRA_REMINDER_ID, item.id)
            putExtra(DianaAlarmReceiver.EXTRA_TITLE, item.title)
            putExtra(DianaAlarmReceiver.EXTRA_PUSH_TYPE, item.pushType)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            item.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }

    fun cancel(context: Context, reminderId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, DianaAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            reminderId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pi)
        pi.cancel()
    }

    private fun parseTriggerMillis(raw: String): Long? {
        val s = raw.trim().replace("/", "-")
        if (s.isBlank()) return null
        return runCatching {
            val normalized = if (s.contains(" ")) s.replace(" ", "T") else s
            val ldt = if (normalized.length == 16) LocalDateTime.parse("$normalized:00") else LocalDateTime.parse(normalized)
            ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()
    }
}
