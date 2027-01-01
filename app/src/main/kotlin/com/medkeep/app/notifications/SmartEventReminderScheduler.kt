package com.medkeep.app.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.medkeep.app.MainActivity
import com.medkeep.app.R
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.Vaccination
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Pure date-trigger calculator for automatic follow-up, vaccine, and refill reminders.
 */
object SmartEventReminderPlanner {
    data class PlannedTrigger(val key: String, val triggerDate: LocalDate, val hour: Int, val minute: Int, val title: String, val body: String)

    fun planForPrescription(rx: Prescription, today: LocalDate = LocalDate.now()): List<PlannedTrigger> {
        val followUp = MedKeepRules.parseDateOrNull(rx.followUpDateIso) ?: return emptyList()
        val doctor = if (rx.doctorName.startsWith("Dr.", true)) rx.doctorName else "Dr. ${rx.doctorName}"
        return buildList {
            val dayBefore = followUp.minusDays(1)
            if (!dayBefore.isBefore(today)) {
                add(PlannedTrigger("rx_prev_${rx.id}", dayBefore, 9, 0, "Follow-up tomorrow", "Appointment with $doctor on ${MedKeepRules.formatDisplayDate(rx.followUpDateIso)}"))
            }
            if (!followUp.isBefore(today)) {
                add(PlannedTrigger("rx_day_${rx.id}", followUp, 8, 0, "Follow-up today", "Visit $doctor today"))
            }
        }
    }

    fun planForVaccination(vax: Vaccination, today: LocalDate = LocalDate.now()): List<PlannedTrigger> {
        val due = MedKeepRules.parseDateOrNull(vax.nextDueDateIso) ?: return emptyList()
        return buildList {
            val weekBefore = due.minusDays(7)
            if (!weekBefore.isBefore(today)) {
                add(PlannedTrigger("vax_wk_${vax.id}", weekBefore, 9, 0, "Vaccine due in 7 days", "${vax.vaccineName} (${vax.doseLabel}) due ${MedKeepRules.formatDisplayDate(vax.nextDueDateIso)}"))
            }
            if (!due.isBefore(today)) {
                add(PlannedTrigger("vax_day_${vax.id}", due, 9, 0, "Vaccine due today", "${vax.vaccineName} (${vax.doseLabel}) is due today"))
            }
        }
    }

    fun planLowStockAlert(med: Medicine, today: LocalDate = LocalDate.now()): PlannedTrigger? {
        if (med.archivedOn.isNotBlank() || !MedKeepRules.isLowStock(med)) return null
        val days = MedKeepRules.estimatedDaysRemaining(med)
        val msg = if (days != null) "Only ~${days}d left (${MedKeepRules.formatAmount(med.stockCount)} ${med.unit})" else "${MedKeepRules.formatAmount(med.stockCount)} ${med.unit} left"
        return PlannedTrigger("refill_${med.id}", today, 10, 0, "Refill soon: ${med.name}", msg)
    }
}

/**
 * Schedules automatic local notifications for follow-ups, vaccinations, refills, and BP rechecks.
 */
object SmartEventReminderScheduler {
    const val CHANNEL_ID = "medkeep_smart_events"
    const val ACTION_SMART_EVENT = "com.medkeep.app.ACTION_SMART_EVENT"
    const val EXTRA_TITLE = "extra_smart_title"
    const val EXTRA_BODY = "extra_smart_body"
    const val EXTRA_NOTIF_ID = "extra_smart_notif_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Appointments, Vaccines & Refills", NotificationManager.IMPORTANCE_DEFAULT)
                        .apply { description = "Automatic reminders for follow-ups, due vaccines, refills, and BP rechecks" }
                )
            }
        }
    }

    fun scheduleBpRecheckIn15Minutes(context: Context, memberName: String) {
        val triggerMs = System.currentTimeMillis() + 15 * 60 * 1000L
        scheduleAt(
            context = context,
            requestCode = "bp_recheck_${memberName}".hashCode(),
            triggerAtMs = triggerMs,
            title = "Time to recheck BP",
            body = "Please take a calm resting BP reading for $memberName."
        )
    }

    fun scheduleForPrescription(context: Context, rx: Prescription) {
        SmartEventReminderPlanner.planForPrescription(rx).forEach { plan ->
            val triggerMs = LocalDateTime.of(plan.triggerDate, LocalTime.of(plan.hour, plan.minute))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (triggerMs > System.currentTimeMillis()) {
                scheduleAt(context, plan.key.hashCode(), triggerMs, plan.title, plan.body)
            }
        }
    }

    fun scheduleForVaccination(context: Context, vax: Vaccination) {
        SmartEventReminderPlanner.planForVaccination(vax).forEach { plan ->
            val triggerMs = LocalDateTime.of(plan.triggerDate, LocalTime.of(plan.hour, plan.minute))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (triggerMs > System.currentTimeMillis()) {
                scheduleAt(context, plan.key.hashCode(), triggerMs, plan.title, plan.body)
            }
        }
    }

    fun showImmediate(context: Context, notifId: Int, title: String, body: String) {
        ensureChannel(context)
        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(notifId, notif) }
    }

    private fun scheduleAt(context: Context, requestCode: Int, triggerAtMs: Long, title: String, body: String) {
        ensureChannel(context)
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ACTION_SMART_EVENT
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, requestCode)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }
}
