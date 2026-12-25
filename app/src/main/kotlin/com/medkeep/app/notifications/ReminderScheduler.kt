package com.medkeep.app.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.medkeep.app.MainActivity
import com.medkeep.app.R
import com.medkeep.app.data.ReminderSettingsStore
import com.medkeep.app.model.DoseSlot
import java.util.Calendar

object ReminderScheduler {
    const val CHANNEL_ID = "medkeep_dose_reminders"
    const val ACTION_DOSE_REMINDER = "com.medkeep.app.ACTION_DOSE_REMINDER"
    const val EXTRA_SLOT = "extra_slot"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Daily Dose & Refill Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Reminds your family about pending daily medicines and low-stock refills."
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun scheduleAll(context: Context) {
        ensureChannel(context)
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = ReminderSettingsStore.load(context)
        prefs.slots.forEach { cfg ->
            val intent = Intent(context, DoseReminderReceiver::class.java).apply {
                action = ACTION_DOSE_REMINDER
                putExtra(EXTRA_SLOT, cfg.slot.name)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                requestCodeFor(cfg.slot),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pending)
            if (prefs.globalEnabled && cfg.enabled) {
                val triggerAt = nextTriggerTimeMs(cfg.hour, cfg.minute)
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }
    }

    fun scheduleSingle(context: Context, slot: DoseSlot) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = ReminderSettingsStore.load(context)
        val cfg = prefs.forSlot(slot)
        if (!prefs.globalEnabled || !cfg.enabled) return
        val intent = Intent(context, DoseReminderReceiver::class.java).apply {
            action = ACTION_DOSE_REMINDER
            putExtra(EXTRA_SLOT, slot.name)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCodeFor(slot),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            nextTriggerTimeMs(cfg.hour, cfg.minute, forceTomorrow = true),
            pending
        )
    }

    fun postNotification(context: Context, notificationId: Int, title: String, message: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun postTestNotification(context: Context) {
        postNotification(
            context = context,
            notificationId = 9099,
            title = "MedKeep reminders are active",
            message = "You'll receive timely alerts for pending daily doses and low-stock medicines."
        )
    }

    private fun requestCodeFor(slot: DoseSlot): Int = 4000 + slot.ordinal

    private fun nextTriggerTimeMs(hour: Int, minute: Int, forceTomorrow: Boolean = false): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (forceTomorrow || target.timeInMillis <= now.timeInMillis + 1_000L) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis
    }
}
