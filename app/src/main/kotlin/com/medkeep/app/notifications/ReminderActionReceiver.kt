package com.medkeep.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.room.withTransaction
import com.medkeep.app.data.local.DoseLogEntity
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.data.local.SyncOutboxEntity
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.OutboxOperation
import com.medkeep.app.model.ReminderMode
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.workers.MedKeepSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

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
                MedicineAlarmScheduler.rescheduleAll(context, db.medKeepDao().getActiveMedicinesForScheduling(todayIso))
            }

            MedicineAlarmScheduler.ACTION_STOP_ALARM -> MedicineAlarmService.stop(context)

            MedicineAlarmScheduler.ACTION_FIRE_REMINDER -> {
                val medId = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_MEDICINE_ID) ?: return
                val slot = DoseSlot.parseList(intent.getStringExtra(MedicineAlarmScheduler.EXTRA_SLOT).orEmpty()).firstOrNull() ?: return
                val dateIso = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_DATE_ISO) ?: todayIso
                val med = db.medKeepDao().getMedicineById(medId) ?: return
                if (!med.shouldScheduleReminders(dateIso)) {
                    MedicineAlarmScheduler.cancelForMedicine(context, medId); return
                }
                val slotId = DoseLogEntity.deterministicSlotId(med.id, dateIso, slot)
                if (db.medKeepDao().isDoseSlotConfirmed(med.familyId, slotId)) {
                    MedicineAlarmScheduler.cancelSlot(context, med.id, slot, med.maxRepeats)
                    MedicineAlarmScheduler.scheduleForMedicine(context, med)
                    return
                }
                val patient = db.medKeepDao().getPatientById(med.patientId) ?: return
                val pendingLines = db.medKeepDao().getPendingMedicineLabelsForPatient(med.patientId, dateIso)
                if (med.reminderMode == ReminderMode.NOTIFICATION || med.reminderMode == ReminderMode.NOTIFICATION_AND_ALARM) {
                    MedicineNotificationHelper.showGroupedDoseNotification(context, patient, med, slot, dateIso, pendingLines)
                }
                if (med.reminderMode == ReminderMode.ALARM || med.reminderMode == ReminderMode.NOTIFICATION_AND_ALARM) {
                    MedicineAlarmService.start(context, intent)
                }
                MedicineAlarmScheduler.scheduleForMedicine(context, med)
            }

            MedicineAlarmScheduler.ACTION_MARK_TAKEN -> {
                val medId = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_MEDICINE_ID) ?: return
                val slot = DoseSlot.parseList(intent.getStringExtra(MedicineAlarmScheduler.EXTRA_SLOT).orEmpty()).firstOrNull() ?: return
                val dateIso = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_DATE_ISO) ?: todayIso
                MedicineAlarmService.stop(context)
                MedicineAlarmScheduler.cancelSlot(context, medId, slot)
                val med = db.medKeepDao().getMedicineById(medId) ?: return
                val slotId = DoseLogEntity.deterministicSlotId(med.id, dateIso, slot)
                val now = System.currentTimeMillis()
                val logId = UUID.randomUUID().toString()
                db.withTransaction {
                    if (!db.medKeepDao().isDoseSlotConfirmed(med.familyId, slotId)) {
                        db.medKeepDao().upsertDoseLogs(
                            listOf(DoseLogEntity(logId, med.familyId, med.patientId, med.id, slotId, dateIso, slot, med.doseAmount, takenAtMs = now, updatedAtMs = now, syncStatus = SyncStatus.PENDING))
                        )
                        if (med.trackStock) db.medKeepDao().decrementStock(med.id, med.doseAmount, now)
                        db.syncOutboxDao().enqueue(
                            SyncOutboxEntity(
                                UUID.randomUUID().toString(), med.familyId, "dose_logs", logId, OutboxOperation.RECORD_DOSE,
                                JSONObject().put("family_id", med.familyId).put("patient_id", med.patientId)
                                    .put("medicine_id", med.id).put("dose_slot_id", slotId).put("dose_date", dateIso)
                                    .put("slot", slot.name).put("dose_amount", med.doseAmount).toString(),
                                UUID.randomUUID().toString(), createdAtMs = now
                            )
                        )
                    }
                }
                MedKeepSyncWorker.enqueue(context)
                MedicineAlarmScheduler.scheduleForMedicine(context, med)
            }

            MedicineAlarmScheduler.ACTION_SNOOZE -> {
                val medId = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_MEDICINE_ID) ?: return
                val slot = DoseSlot.parseList(intent.getStringExtra(MedicineAlarmScheduler.EXTRA_SLOT).orEmpty()).firstOrNull() ?: return
                val dateIso = intent.getStringExtra(MedicineAlarmScheduler.EXTRA_DATE_ISO) ?: todayIso
                val repeat = intent.getIntExtra(MedicineAlarmScheduler.EXTRA_REPEAT_INDEX, 0)
                MedicineAlarmService.stop(context)
                MedicineNotificationHelper.cancelDoseNotification(context, medId, slot)
                val med = db.medKeepDao().getMedicineById(medId) ?: return
                MedicineAlarmScheduler.scheduleSnoozeOrRepeat(context, med, slot, dateIso, med.snoozeMinutes, repeat + 1)
            }
        }
    }
}
