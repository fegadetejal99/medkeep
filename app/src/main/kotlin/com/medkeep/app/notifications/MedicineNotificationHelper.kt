package com.medkeep.app.notifications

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
import com.medkeep.app.MainActivity
import com.medkeep.app.R
import com.medkeep.app.data.local.MedicineEntity
import com.medkeep.app.data.local.PatientEntity
import com.medkeep.app.model.DoseSlot

object MedicineNotificationHelper {
    const val CHANNEL_REMINDERS = "medkeep_dose_notifications"
    const val CHANNEL_ALARMS = "medkeep_dose_alarms"

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Medicine Dose Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Scheduled notifications for daily and temporary medicines."
                enableVibration(true)
            }
        )
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARMS, "Medicine Alarm Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Persistent alarm-mode reminders with full-screen acknowledgement."
                setSound(
                    alarmSound,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                enableVibration(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
        )
    }

    fun hasNotificationPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

    fun showGroupedDoseNotification(
        context: Context, patient: PatientEntity, medicine: MedicineEntity,
        slot: DoseSlot, dateIso: String, pendingLinesForPatient: List<String>
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val groupKey = "medkeep_patient_${patient.id}"
        val notifId = MedicineAlarmScheduler.requestCode(medicine.id, slot, "NOTIF")
        val summaryId = (patient.id.hashCode() and 0x3FFFFFFF) + 0x10000000

        val openPending = PendingIntent.getActivity(
            context, MedicineAlarmScheduler.requestCode(medicine.id, slot, "OPEN"),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("extra_patient_id", patient.id)
                putExtra("extra_medicine_id", medicine.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val takenPending = MedicineAlarmScheduler.buildPendingIntent(context, MedicineAlarmScheduler.ACTION_MARK_TAKEN, medicine.id, patient.id, slot, dateIso, tag = "TAKEN")
        val snoozePending = MedicineAlarmScheduler.buildPendingIntent(context, MedicineAlarmScheduler.ACTION_SNOOZE, medicine.id, patient.id, slot, dateIso, tag = "SNOOZE")

        val body = "${slot.label} dose (${medicine.doseAmount} ${medicine.unit}) — ${medicine.instructions}"
        val child = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${patient.name}: ${medicine.name} ${medicine.strength}".trim())
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setGroup(groupKey)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(0, "MARK TAKEN", takenPending)
            .addAction(0, "SNOOZE (${medicine.snoozeMinutes}m)", snoozePending)
            .build()

        val inbox = NotificationCompat.InboxStyle()
            .setBigContentTitle("${patient.name} — ${pendingLinesForPatient.size} dose(s) due")
        pendingLinesForPatient.forEach { inbox.addLine(it) }

        val summary = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${patient.name} — Pending medicines")
            .setContentText("${pendingLinesForPatient.size} dose(s) waiting")
            .setStyle(inbox)
            .setGroup(groupKey)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = NotificationManagerCompat.from(context)
        nm.notify(notifId, child)
        nm.notify(summaryId, summary)
    }

    fun cancelDoseNotification(context: Context, medicineId: String, slot: DoseSlot) {
        NotificationManagerCompat.from(context).cancel(MedicineAlarmScheduler.requestCode(medicineId, slot, "NOTIF"))
    }
}
