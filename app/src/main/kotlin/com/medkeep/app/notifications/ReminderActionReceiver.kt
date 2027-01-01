package com.medkeep.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.medkeep.app.data.MedKeepDatabase
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.ReminderMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(context.applicationContext, intent)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, intent: Intent) {
        val db = MedKeepRoomDatabase.getInstance(context)
        val todayIso = LocalDate.now().toString()
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                ReminderScheduler.scheduleAll(context)
                MedicineAlarmScheduler.rescheduleAll(context, db.medKeepDao().getActiveMedicinesForScheduling(todayIso))
                val localDb = MedKeepDatabase(context)
                localDb.listPrescriptions().forEach { SmartEventReminderScheduler.scheduleForPrescription(context, it) }
                localDb.listVaccinations().forEach { SmartEventReminderScheduler.scheduleForVaccination(context, it) }
            }

            SmartEventReminderScheduler.ACTION_SMART_EVENT -> {
                val title = intent.getStringExtra(SmartEventReminderScheduler.EXTRA_TITLE) ?: "MedKeep Reminder"
                val body = intent.getStringExtra(SmartEventReminderScheduler.EXTRA_BODY).orEmpty()
                val notifId = intent.getIntExtra(SmartEventReminderScheduler.EXTRA_NOTIF_ID, 9001)
                SmartEventReminderScheduler.showImmediate(context, notifId, title, body)
            }

            MedicineAlarmScheduler.ACTION_STOP_ALARM -> Unit

            MedicineAlarmScheduler.ACTION_FIRE_REMINDER -> {
                val medId = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_MEDICINE_ID) ?: return
                val slot = DoseSlot.parseList(intent.getStringExtra(MedicineAlarmScheduler.EXTRA_SLOT).orEmpty()).firstOrNull() ?: return
                val dateIso = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_DATE_ISO) ?: todayIso

                // Handle local numeric medicine IDs (e.g., from Snooze on local medicines)
                val numericMedId = medId.removePrefix("rx_med_").toLongOrNull()
                val roomMed = db.medKeepDao().getMedicineById(medId)
                if (numericMedId != null) {
                    val localDb = MedKeepDatabase(context)
                    val localMed = localDb.listMedicines().firstOrNull { it.id == numericMedId } ?: return
                    if (!localMed.current(todayIso) || dateIso != todayIso || slot !in localMed.slots || localDb.isDoseTaken(localMed.id, localMed.memberId, dateIso, slot)) {
                        MedicineNotificationHelper.cancelDoseNotification(context, medId, slot)
                        return
                    }
                    SnoozeStateStore.clearSnooze(context, medId, dateIso, slot)
                    val member = localDb.listMembers().firstOrNull { it.id == localMed.memberId } ?: return
                    MedicineNotificationHelper.showLocalGroupedPendingNotifications(
                        context = context,
                        member = member,
                        pendingMedicines = listOf(localMed),
                        slot = slot,
                        dateIso = dateIso
                    )
                    return
                }

                val med = roomMed ?: return
                if (!med.shouldScheduleReminders(dateIso)) {
                    MedicineAlarmScheduler.cancelForMedicine(context, medId)
                    return
                }
                val slotId = com.medkeep.app.data.local.DoseLogEntity.deterministicSlotId(med.id, dateIso, slot)
                if (db.medKeepDao().isDoseSlotConfirmed(med.familyId, slotId)) {
                    MedicineAlarmScheduler.cancelSlot(context, med.id, slot, med.maxRepeats)
                    MedicineAlarmScheduler.scheduleForMedicine(context, med)
                    return
                }
                SnoozeStateStore.clearSnooze(context, med.id, dateIso, slot)
                val patient = db.medKeepDao().getPatientById(med.patientId) ?: return
                val pendingLines = db.medKeepDao().getPendingMedicineLabelsForPatient(med.patientId, dateIso)
                MedicineNotificationHelper.showGroupedDoseNotification(context, patient, med, slot, dateIso, pendingLines)
                MedicineAlarmScheduler.scheduleForMedicine(context, med)
            }

            MedicineAlarmScheduler.ACTION_MARK_TAKEN -> {
                val medId = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_MEDICINE_ID) ?: return
                val slot = DoseSlot.parseList(intent.getStringExtra(MedicineAlarmScheduler.EXTRA_SLOT).orEmpty()).firstOrNull() ?: return
                val dateIso = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_DATE_ISO) ?: todayIso
                DoseConfirmationManager.confirmDoseFromNotification(
                    context = context,
                    rawMedicineId = medId,
                    slot = slot,
                    dateIso = dateIso
                )
            }

            MedicineAlarmScheduler.ACTION_SNOOZE -> {
                val medId = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_MEDICINE_ID) ?: return
                val slot = DoseSlot.parseList(intent.getStringExtra(MedicineAlarmScheduler.EXTRA_SLOT).orEmpty()).firstOrNull() ?: return
                val dateIso = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_DATE_ISO) ?: todayIso
                val repeat = intent.getIntExtra(MedicineAlarmScheduler.EXTRA_REPEAT_INDEX, 0)
                DoseConfirmationManager.snoozeDose(
                    context = context,
                    rawMedicineId = medId,
                    slot = slot,
                    dateIso = dateIso,
                    repeatIndex = repeat + 1
                )
            }
        }
    }
}
