package com.medkeep.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.withTransaction
import com.medkeep.app.data.MedKeepDatabase
import com.medkeep.app.data.ReminderSettingsStore
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.data.local.DoseLogEntity
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.data.local.SyncOutboxEntity
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.OutboxOperation
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.security.LocalVaultKeyStore
import com.medkeep.app.workers.MedKeepSyncWorker
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

object DoseConfirmationEvents {
    private val _refreshed = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val refreshed = _refreshed.asSharedFlow()

    fun notifyChanged() {
        _refreshed.tryEmit(Unit)
    }
}

data class DoseActionOutcome(
    val recorded: Boolean,
    val alreadyRecorded: Boolean,
    val caregiverLabel: String
)

/**
 * Coordinates idempotent, atomic dose confirmation and snooze across both
 * MedKeepDatabase (local UI store) and MedKeepRoomDatabase (alarms & cloud sync),
 * safe when invoked from background BroadcastReceivers with no running UI process.
 */
object DoseConfirmationManager {

    fun resolveCaregiverLabel(
        context: Context,
        explicitCaregiver: String = "",
        defaultFallback: String = "Notification"
    ): String {
        if (explicitCaregiver.isNotBlank()) return explicitCaregiver.trim()
        val saved = ReminderSettingsStore.getActiveCaregiverLabel(context)
        if (saved.isNotBlank()) return saved
        val cloudUser = SupabaseConfigStore.load(context).userEmail
        if (cloudUser.isNotBlank()) return cloudUser.substringBefore("@")
        return defaultFallback
    }

    suspend fun confirmDoseFromNotification(
        context: Context,
        rawMedicineId: String,
        slot: DoseSlot,
        dateIso: String = LocalDate.now().toString(),
        explicitCaregiver: String = "",
        defaultCaregiverFallback: String = "Notification"
    ): DoseActionOutcome {
        val caregiver = resolveCaregiverLabel(context, explicitCaregiver, defaultCaregiverFallback)
        if (dateIso != java.time.LocalDate.now().toString()) return DoseActionOutcome(false,false,caregiver)
        val localDb = MedKeepDatabase(context.applicationContext)
        val roomDb = MedKeepRoomDatabase.getInstance(context.applicationContext)

        // 1. Resolve & atomically record in MedKeepDatabase (primary UI DB) when numeric or rx_med_<id>
        val numericMedId = rawMedicineId.removePrefix("rx_med_").toLongOrNull()
        var recordedLocally = false
        var alreadyRecordedLocally = false
        var resolvedMemberId: Long? = null

        if (numericMedId != null) {
            val localMed = localDb.listMedicines().firstOrNull { it.id == numericMedId }
            if (localMed != null) {
                if (!localMed.current(dateIso) || slot !in localMed.slots) return DoseActionOutcome(false,false,caregiver)
                resolvedMemberId = localMed.memberId
                recordedLocally = localDb.markDoseTaken(localMed, dateIso, slot, caregiver)
                alreadyRecordedLocally = !recordedLocally
            }
        }

        // 2. Also record idempotently in Room (for Room-backed alarms & cloud sync)
        val roomMed = roomDb.medKeepDao().getMedicineById(rawMedicineId)
            ?: numericMedId?.let { roomDb.medKeepDao().getMedicineById("rx_med_$it") }
        var recordedInRoom = false
        var alreadyRecordedInRoom = false

        if (roomMed != null && numericMedId == null && roomMed.shouldScheduleReminders(dateIso)) {
            val slotId = DoseLogEntity.deterministicSlotId(roomMed.id, dateIso, slot)
            val now = System.currentTimeMillis()
            val logId = UUID.randomUUID().toString()
            roomDb.withTransaction {
                if (roomDb.medKeepDao().isDoseSlotConfirmed(roomMed.familyId, slotId)) {
                    alreadyRecordedInRoom = true
                } else {
                    recordedInRoom = true
                    roomDb.medKeepDao().upsertDoseLogs(
                        listOf(
                            DoseLogEntity(
                                id = logId,
                                familyId = roomMed.familyId,
                                patientId = roomMed.patientId,
                                medicineId = roomMed.id,
                                doseSlotId = slotId,
                                doseDateIso = dateIso,
                                slot = slot,
                                doseAmount = roomMed.doseAmount,
                                takenAtMs = now,
                                takenByName = caregiver,
                                updatedAtMs = now,
                                syncStatus = SyncStatus.PENDING
                            )
                        )
                    )
                    if (roomMed.trackStock) {
                        roomDb.medKeepDao().decrementStock(roomMed.id, roomMed.doseAmount, now)
                    }
                    if (!LocalVaultKeyStore.isOfflineOnlyMode(context) && roomMed.familyId != "local") {
                        roomDb.syncOutboxDao().enqueue(
                            SyncOutboxEntity(
                                id = UUID.randomUUID().toString(),
                                familyId = roomMed.familyId,
                                entityType = "dose_logs",
                                entityId = logId,
                                operation = OutboxOperation.RECORD_DOSE,
                                payloadJson = JSONObject()
                                    .put("family_id", roomMed.familyId)
                                    .put("patient_id", roomMed.patientId)
                                    .put("medicine_id", roomMed.id)
                                    .put("dose_slot_id", slotId)
                                    .put("dose_date", dateIso)
                                    .put("slot", slot.name)
                                    .put("dose_amount", roomMed.doseAmount)
                                    .put("taken_by_name", caregiver)
                                    .toString(),
                                clientEventId = UUID.randomUUID().toString(),
                                createdAtMs = now
                            )
                        )
                    }
                }
            }
            if (recordedInRoom && !LocalVaultKeyStore.isOfflineOnlyMode(context) && roomMed.familyId != "local") {
                MedKeepSyncWorker.enqueue(context)
            }
            MedicineAlarmScheduler.cancelSlot(context, roomMed.id, slot, roomMed.maxRepeats)
            MedicineAlarmScheduler.scheduleForMedicine(context, roomMed)
        }

        // 3. Clear snooze, cancel individual child notification, and refresh grouped summary
        SnoozeStateStore.clearSnooze(context, rawMedicineId, dateIso, slot)
        numericMedId?.let { SnoozeStateStore.clearSnooze(context, it.toString(), dateIso, slot) }
        MedicineNotificationHelper.cancelDoseNotification(context, rawMedicineId, slot)
        numericMedId?.let { MedicineNotificationHelper.cancelDoseNotification(context, it.toString(), slot) }

        if (resolvedMemberId != null) {
            MedicineNotificationHelper.refreshLocalGroupedNotificationsForMember(
                context = context,
                memberId = resolvedMemberId,
                slot = slot,
                dateIso = dateIso
            )
        }

        DoseConfirmationEvents.notifyChanged()

        val recorded = recordedLocally || recordedInRoom
        val already = !recorded && (alreadyRecordedLocally || alreadyRecordedInRoom)
        return DoseActionOutcome(
            recorded = recorded,
            alreadyRecorded = already,
            caregiverLabel = caregiver
        )
    }

    suspend fun snoozeDose(
        context: Context,
        rawMedicineId: String,
        slot: DoseSlot,
        dateIso: String = LocalDate.now().toString(),
        customMinutes: Int? = null,
        repeatIndex: Int = 0
    ) {
        val prefs = ReminderSettingsStore.load(context)
        val roomDb = MedKeepRoomDatabase.getInstance(context)
        val roomMed = roomDb.medKeepDao().getMedicineById(rawMedicineId)
            ?: rawMedicineId.toLongOrNull()?.let { roomDb.medKeepDao().getMedicineById("rx_med_$it") }

        val delayMinutes = (customMinutes ?: roomMed?.snoozeMinutes ?: prefs.snoozeMinutes).coerceIn(1, 120)
        val triggerAtMs = System.currentTimeMillis() + delayMinutes * 60_000L

        MedicineNotificationHelper.cancelDoseNotification(context, rawMedicineId, slot)
        SnoozeStateStore.markSnoozed(context, rawMedicineId, dateIso, slot, triggerAtMs)

        // Schedule a single stable snooze PendingIntent (overwrites any previous snooze for same med+slot)
        val snoozeIntent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = MedicineAlarmScheduler.ACTION_FIRE_REMINDER
            data = Uri.parse("medkeep://snooze/$rawMedicineId/${slot.name}")
            putExtra(MedicineAlarmScheduler.EXTRA_MEDICINE_ID, rawMedicineId)
            putExtra(MedicineAlarmScheduler.EXTRA_SLOT, slot.name)
            putExtra(MedicineAlarmScheduler.EXTRA_DATE_ISO, dateIso)
            putExtra(MedicineAlarmScheduler.EXTRA_REPEAT_INDEX, repeatIndex)
        }
        val reqCode = MedicineAlarmScheduler.requestCode(rawMedicineId, slot, "SNOOZE_SINGLE")
        val pending = PendingIntent.getBroadcast(
            context,
            reqCode,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = context.getSystemService(AlarmManager::class.java)
        if (am != null) {
            am.cancel(pending)
            if (MedicineAlarmScheduler.canScheduleExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
            }
        }

        val numericMedId = rawMedicineId.removePrefix("rx_med_").toLongOrNull()
        if (numericMedId != null) {
            val localMed = MedKeepDatabase(context).listMedicines().firstOrNull { it.id == numericMedId }
            if (localMed != null) {
                MedicineNotificationHelper.refreshLocalGroupedNotificationsForMember(
                    context = context,
                    memberId = localMed.memberId,
                    slot = slot,
                    dateIso = dateIso
                )
            }
        }
        DoseConfirmationEvents.notifyChanged()
    }
}
