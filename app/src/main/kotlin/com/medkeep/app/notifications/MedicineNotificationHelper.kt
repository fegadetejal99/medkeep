package com.medkeep.app.notifications

import android.Manifest
import android.app.Notification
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
import com.medkeep.app.data.MedKeepDatabase
import com.medkeep.app.data.NotificationPrivacyMode
import com.medkeep.app.data.ReminderSettingsStore
import com.medkeep.app.data.ReminderSoundMode
import com.medkeep.app.data.local.MedicineEntity
import com.medkeep.app.data.local.PatientEntity
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine

data class FormattedNotificationCopy(
    val title: String,
    val body: String,
    val summaryTitle: String,
    val summaryBody: String,
    val visibility: Int
)

object MedicineNotificationHelper {
    private const val LEGACY_CHANNEL_REMINDERS = "medkeep_dose_notifications"
    const val CHANNEL_CHIME = "medkeep_dose_chime_v2"
    const val CHANNEL_ALARM = "medkeep_dose_alarm_v2"
    const val CHANNEL_VIBRATE = "medkeep_dose_vibrate_v2"
    const val EXTRA_OPEN_PENDING_SHEET = "extra_open_pending_sheet"
    const val EXTRA_MEMBER_ID_LONG = "extra_member_id_long"

    fun activeChannelId(context: Context): String = when (ReminderSettingsStore.load(context).soundMode) {
        ReminderSoundMode.CHIME -> CHANNEL_CHIME
        ReminderSoundMode.ALARM -> CHANNEL_ALARM
        ReminderSoundMode.VIBRATE_ONLY -> CHANNEL_VIBRATE
    }

    fun formatCopy(
        privacyMode: NotificationPrivacyMode,
        memberName: String,
        medicineName: String,
        strength: String,
        doseText: String,
        slotLabel: String,
        instructions: String,
        pendingCount: Int
    ): FormattedNotificationCopy = when (privacyMode) {
        NotificationPrivacyMode.FULL_DETAILS -> {
            val title = buildString {
                append(memberName).append(": ").append(medicineName)
                if (strength.isNotBlank()) append(" ").append(strength)
            }
            val body = buildString {
                append("$slotLabel dose")
                if (doseText.isNotBlank()) append(" ($doseText)")
                if (instructions.isNotBlank()) append(" — $instructions")
            }
            FormattedNotificationCopy(
                title = title,
                body = body,
                summaryTitle = "$memberName — $pendingCount medicine${if (pendingCount == 1) "" else "s"} pending",
                summaryBody = "$pendingCount pending for $slotLabel",
                visibility = NotificationCompat.VISIBILITY_PRIVATE
            )
        }
        NotificationPrivacyMode.NAMES_ONLY -> {
            FormattedNotificationCopy(
                title = "$memberName: $medicineName",
                body = "$slotLabel dose due",
                summaryTitle = "$memberName — $pendingCount pending",
                summaryBody = "Tap to review pending medicines",
                visibility = NotificationCompat.VISIBILITY_PRIVATE
            )
        }
        NotificationPrivacyMode.PRIVATE_GENERIC -> {
            FormattedNotificationCopy(
                title = "MedKeep Reminder",
                body = "You have a scheduled health reminder",
                summaryTitle = "MedKeep Reminders",
                summaryBody = "$pendingCount scheduled reminder${if (pendingCount == 1) "" else "s"}",
                visibility = NotificationCompat.VISIBILITY_PRIVATE
            )
        }
    }

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_REMINDERS) }

        val pattern = longArrayOf(0, 300, 150, 300)
        val chimeUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val chimeAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_CHIME, "Medicine Reminders (Chime)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Audible chime notifications for scheduled medicine doses."
                setSound(chimeUri, chimeAttrs)
                enableVibration(true)
                vibrationPattern = pattern
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARM, "Medicine Reminders (Alarm)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Louder alarm-volume alerts for scheduled medicine doses."
                setSound(alarmUri, alarmAttrs)
                enableVibration(true)
                vibrationPattern = pattern
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_VIBRATE, "Medicine Reminders (Vibrate)", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Silent vibrate-only notifications for scheduled medicine doses."
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = pattern
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
        )
    }

    fun sendTestNotification(context: Context) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return
        val prefs = ReminderSettingsStore.load(context)
        val channelId = activeChannelId(context)
        val openApp = PendingIntent.getActivity(
            context,
            9991,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("MedKeep Test Reminder")
            .setContentText("Sound mode: ${prefs.soundMode.label}")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (prefs.soundMode == ReminderSoundMode.ALARM) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        post(context, NotificationManagerCompat.from(context), 99991, notif)
    }

    private fun post(context: Context, manager: NotificationManagerCompat, id: Int, notification: Notification) {
        if (!hasNotificationPermission(context)) return
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // Permission may be revoked between the check and posting.
        }
    }

    fun hasNotificationPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else true

    fun showLocalGroupedPendingNotifications(
        context: Context,
        member: FamilyMember,
        pendingMedicines: List<Medicine>,
        slot: DoseSlot,
        dateIso: String
    ) {
        if (!hasNotificationPermission(context) || pendingMedicines.isEmpty()) return
        ensureChannels(context)
        val prefs = ReminderSettingsStore.load(context)
        val nm = NotificationManagerCompat.from(context)
        val groupKey = "medkeep_local_member_${member.id}_${slot.name}"
        val summaryId = (("local_${member.id}_${slot.name}".hashCode()) and 0x3FFFFFFF) + 0x10000000

        val openPendingSheet = PendingIntent.getActivity(
            context,
            (("open_${member.id}_${slot.name}".hashCode()) and 0x3FFFFFFF) + 0x20000000,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_MEMBER_ID_LONG, member.id)
                putExtra(EXTRA_OPEN_PENDING_SHEET, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicFallback = NotificationCompat.Builder(context, activeChannelId(context))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("MedKeep Reminder")
            .setContentText("Scheduled health reminder")
            .build()

        val summaryLines = mutableListOf<String>()

        pendingMedicines.forEach { med ->
            val medKey = med.id.toString()
            val notifId = MedicineAlarmScheduler.requestCode(medKey, slot, "NOTIF")
            val doseText = "${MedKeepRules.formatAmount(med.doseAmount)} ${med.unit}".trim()
            val copy = formatCopy(
                privacyMode = prefs.privacyMode,
                memberName = member.name,
                medicineName = med.name,
                strength = med.strength,
                doseText = doseText,
                slotLabel = slot.label,
                instructions = med.instructions,
                pendingCount = pendingMedicines.size
            )
            summaryLines += when (prefs.privacyMode) {
                NotificationPrivacyMode.FULL_DETAILS -> "${med.name} ${med.strength} • $doseText (${med.instructions})".trim()
                NotificationPrivacyMode.NAMES_ONLY -> med.name
                NotificationPrivacyMode.PRIVATE_GENERIC -> "Scheduled reminder"
            }

            val takenPending = MedicineAlarmScheduler.buildPendingIntent(
                context, MedicineAlarmScheduler.ACTION_MARK_TAKEN, medKey, member.id.toString(), slot, dateIso, tag = "TAKEN"
            )
            val snoozePending = MedicineAlarmScheduler.buildPendingIntent(
                context, MedicineAlarmScheduler.ACTION_SNOOZE, medKey, member.id.toString(), slot, dateIso, tag = "SNOOZE"
            )

            val child = NotificationCompat.Builder(context, activeChannelId(context))
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(copy.title)
                .setContentText(copy.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(copy.body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(copy.visibility)
                .setPublicVersion(publicFallback)
                .setGroup(groupKey)
                .setAutoCancel(true)
                .setContentIntent(openPendingSheet)
                .addAction(0, "MARK TAKEN", takenPending)
                .addAction(0, "SNOOZE (${prefs.snoozeMinutes}m)", snoozePending)
                .build()

            if (hasNotificationPermission(context)) {
                post(context, nm, notifId, child)
            }
        }

        val firstMed = pendingMedicines.first()
        val summaryCopy = formatCopy(
            privacyMode = prefs.privacyMode,
            memberName = member.name,
            medicineName = firstMed.name,
            strength = firstMed.strength,
            doseText = "",
            slotLabel = slot.label,
            instructions = "",
            pendingCount = pendingMedicines.size
        )

        val inbox = NotificationCompat.InboxStyle().setBigContentTitle(summaryCopy.summaryTitle)
        summaryLines.forEach { inbox.addLine(it) }

        val summary = NotificationCompat.Builder(context, activeChannelId(context))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(summaryCopy.summaryTitle)
            .setContentText(summaryCopy.summaryBody)
            .setStyle(inbox)
            .setVisibility(summaryCopy.visibility)
            .setPublicVersion(publicFallback)
            .setGroup(groupKey)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(openPendingSheet)
            .build()

        if (hasNotificationPermission(context)) {
            post(context, nm, summaryId, summary)
        }
    }

    fun refreshExistingSummary(context: Context, memberId: Long, slot: DoseSlot, dateIso: String) {
        val summaryId = (("local_${memberId}_${slot.name}".hashCode()) and 0x3FFFFFFF) + 0x10000000
        if (context.getSystemService(NotificationManager::class.java)?.activeNotifications?.any { it.id == summaryId } == true) {
            refreshLocalGroupedNotificationsForMember(context,memberId,slot,dateIso)
        }
    }

    fun refreshLocalGroupedNotificationsForMember(
        context: Context,
        memberId: Long,
        slot: DoseSlot,
        dateIso: String
    ) {
        val db = MedKeepDatabase(context.applicationContext)
        val member = db.listMembers().firstOrNull { it.id == memberId } ?: return
        val takenIds = db.listDoseLogsForDate(dateIso)
            .filter { it.memberId == memberId && it.slot == slot }
            .map { it.medicineId }
            .toSet()
        val activeSnoozes = SnoozeStateStore.getAllActiveSnoozesForDate(context, dateIso)

        val remaining = db.listMedicines().filter { med ->
            med.memberId == memberId &&
                med.current(dateIso) &&
                slot in med.slots &&
                med.id !in takenIds &&
                (med.id to slot) !in activeSnoozes
        }

        val summaryId = (("local_${member.id}_${slot.name}".hashCode()) and 0x3FFFFFFF) + 0x10000000
        if (remaining.isEmpty()) {
            NotificationManagerCompat.from(context).cancel(summaryId)
        } else {
            showLocalGroupedPendingNotifications(context, member, remaining, slot, dateIso)
        }
    }

    fun showGroupedDoseNotification(
        context: Context, patient: PatientEntity, medicine: MedicineEntity,
        slot: DoseSlot, dateIso: String, pendingLinesForPatient: List<String>
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val prefs = ReminderSettingsStore.load(context)
        val groupKey = "medkeep_patient_${patient.id}"
        val notifId = MedicineAlarmScheduler.requestCode(medicine.id, slot, "NOTIF")
        val summaryId = (patient.id.hashCode() and 0x3FFFFFFF) + 0x10000000

        val openPending = PendingIntent.getActivity(
            context, MedicineAlarmScheduler.requestCode(medicine.id, slot, "OPEN"),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("extra_patient_id", patient.id)
                putExtra("extra_medicine_id", medicine.id)
                putExtra(EXTRA_OPEN_PENDING_SHEET, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val takenPending = MedicineAlarmScheduler.buildPendingIntent(
            context, MedicineAlarmScheduler.ACTION_MARK_TAKEN, medicine.id, patient.id, slot, dateIso, tag = "TAKEN"
        )
        val snoozePending = MedicineAlarmScheduler.buildPendingIntent(
            context, MedicineAlarmScheduler.ACTION_SNOOZE, medicine.id, patient.id, slot, dateIso, tag = "SNOOZE"
        )

        val doseText = "${MedKeepRules.formatAmount(medicine.doseAmount)} ${medicine.unit}".trim()
        val copy = formatCopy(
            privacyMode = prefs.privacyMode,
            memberName = patient.name,
            medicineName = medicine.name,
            strength = medicine.strength,
            doseText = doseText,
            slotLabel = slot.label,
            instructions = medicine.instructions,
            pendingCount = pendingLinesForPatient.size.coerceAtLeast(1)
        )
        val publicFallback = NotificationCompat.Builder(context, activeChannelId(context))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("MedKeep Reminder")
            .setContentText("Scheduled health reminder")
            .build()

        val child = NotificationCompat.Builder(context, activeChannelId(context))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(copy.title)
            .setContentText(copy.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(copy.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(copy.visibility)
            .setPublicVersion(publicFallback)
            .setGroup(groupKey)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(0, "MARK TAKEN", takenPending)
            .addAction(0, "SNOOZE (${prefs.snoozeMinutes}m)", snoozePending)
            .build()

        val inbox = NotificationCompat.InboxStyle().setBigContentTitle(copy.summaryTitle)
        if (prefs.privacyMode == NotificationPrivacyMode.PRIVATE_GENERIC) {
            inbox.addLine("Tap to view pending health reminders")
        } else {
            pendingLinesForPatient.forEach { inbox.addLine(it) }
        }

        val summary = NotificationCompat.Builder(context, activeChannelId(context))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(copy.summaryTitle)
            .setContentText(copy.summaryBody)
            .setStyle(inbox)
            .setVisibility(copy.visibility)
            .setPublicVersion(publicFallback)
            .setGroup(groupKey)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()

        if (!hasNotificationPermission(context)) return
        val nm = NotificationManagerCompat.from(context)
        post(context, nm, notifId, child)
        post(context, nm, summaryId, summary)
    }

    fun cancelDoseNotification(context: Context, medicineId: String, slot: DoseSlot) {
        NotificationManagerCompat.from(context).cancel(MedicineAlarmScheduler.requestCode(medicineId, slot, "NOTIF"))
    }
}
