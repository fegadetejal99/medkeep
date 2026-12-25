package com.medkeep.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.medkeep.app.model.BpContext
import com.medkeep.app.model.DocumentType
import com.medkeep.app.model.DoseEventType
import com.medkeep.app.model.DoseLogStatus
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyRole
import com.medkeep.app.model.MedicineStatus
import com.medkeep.app.model.OutboxOperation
import com.medkeep.app.model.ReminderMode
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.model.TreatmentType
import java.util.UUID

@Entity(tableName = "families", indices = [Index("owner_id")])
data class FamilyEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "owner_id") val ownerId: String,
    @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING
)

@Entity(tableName = "family_members", indices = [Index("family_id"), Index(value = ["family_id", "user_id"], unique = true)])
data class FamilyMemberEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "user_id") val userId: String,
    val role: FamilyRole = FamilyRole.MEMBER,
    @ColumnInfo(name = "display_name") val displayName: String,
    val phone: String = "",
    @ColumnInfo(name = "assigned_patient_ids_csv") val assignedPatientIdsCsv: String = "",
    @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING
)

@Entity(tableName = "patients", indices = [Index("family_id"), Index(value = ["family_id", "updated_at_ms"])])
data class PatientEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "linked_user_id") val linkedUserId: String? = null,
    val name: String,
    val relationship: String = "OTHER",
    val age: Int? = null,
    @ColumnInfo(name = "date_of_birth_iso") val dateOfBirthIso: String? = null,
    @ColumnInfo(name = "blood_group") val bloodGroup: String = "Unknown",
    val notes: String = "",
    @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING
)

@Entity(
    tableName = "emergency_info",
    foreignKeys = [ForeignKey(entity = PatientEntity::class, parentColumns = ["id"], childColumns = ["patient_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("family_id"), Index(value = ["patient_id"], unique = true)]
)
data class EmergencyInfoEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "patient_id") val patientId: String,
    val allergies: String = "",
    @ColumnInfo(name = "chronic_conditions") val chronicConditions: String = "",
    @ColumnInfo(name = "primary_doctor") val primaryDoctor: String = "",
    @ColumnInfo(name = "doctor_phone") val doctorPhone: String = "",
    @ColumnInfo(name = "emergency_contact_name") val emergencyContactName: String = "",
    @ColumnInfo(name = "emergency_contact_phone") val emergencyContactPhone: String = "",
    @ColumnInfo(name = "insurance_info") val insuranceInfo: String = "",
    val notes: String = "",
    @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING
)

@Entity(
    tableName = "medicines",
    foreignKeys = [ForeignKey(entity = PatientEntity::class, parentColumns = ["id"], childColumns = ["patient_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("family_id"), Index("patient_id"), Index(value = ["family_id", "patient_id"])]
)
data class MedicineEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "patient_id") val patientId: String,
    val name: String,
    val strength: String = "",
    val form: String = "Tablet",
    @ColumnInfo(name = "dose_amount") val doseAmount: Double = 1.0,
    val unit: String = "tablets",
    @ColumnInfo(name = "slots_csv") val slotsCsv: String = "MORNING",
    @ColumnInfo(name = "slot_times_json") val slotTimesJson: String = """{"MORNING":"08:00","AFTERNOON":"13:30","EVENING":"18:00","NIGHT":"21:00"}""",
    val instructions: String = "After food",
    @ColumnInfo(name = "prescribed_by") val prescribedBy: String = "",
    @ColumnInfo(name = "treatment_type") val treatmentType: TreatmentType = TreatmentType.REGULAR,
    val status: MedicineStatus = MedicineStatus.ACTIVE,
    @ColumnInfo(name = "start_date_iso") val startDateIso: String,
    @ColumnInfo(name = "end_date_iso") val endDateIso: String? = null,
    @ColumnInfo(name = "track_stock") val trackStock: Boolean = true,
    @ColumnInfo(name = "refill_enabled") val refillEnabled: Boolean = true,
    @ColumnInfo(name = "stock_count") val stockCount: Double = 0.0,
    @ColumnInfo(name = "refill_threshold") val refillThreshold: Double = 5.0,
    @ColumnInfo(name = "reminder_enabled") val reminderEnabled: Boolean = true,
    @ColumnInfo(name = "reminder_mode") val reminderMode: ReminderMode = ReminderMode.NOTIFICATION,
    @ColumnInfo(name = "alarm_sound_uri") val alarmSoundUri: String? = null,
    val vibrate: Boolean = true,
    @ColumnInfo(name = "snooze_minutes") val snoozeMinutes: Int = 10,
    @ColumnInfo(name = "repeat_unacked") val repeatUnacked: Boolean = false,
    @ColumnInfo(name = "max_repeats") val maxRepeats: Int = 3,
    val notes: String = "",
    @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING
) {
    fun shouldScheduleReminders(todayIso: String): Boolean =
        deletedAtMs == null && status == MedicineStatus.ACTIVE && reminderEnabled && (endDateIso == null || todayIso <= endDateIso)

    fun shouldEvaluateRefill(): Boolean =
        deletedAtMs == null && status == MedicineStatus.ACTIVE && trackStock && refillEnabled && refillThreshold > 0.0 && stockCount <= refillThreshold
}

@Entity(
    tableName = "dose_logs",
    foreignKeys = [ForeignKey(entity = MedicineEntity::class, parentColumns = ["id"], childColumns = ["medicine_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("family_id"), Index("medicine_id"), Index(value = ["family_id", "dose_slot_id"], unique = true), Index(value = ["family_id", "patient_id", "dose_date_iso"])]
)
data class DoseLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "patient_id") val patientId: String,
    @ColumnInfo(name = "medicine_id") val medicineId: String,
    @ColumnInfo(name = "dose_slot_id") val doseSlotId: String,
    @ColumnInfo(name = "dose_date_iso") val doseDateIso: String,
    val slot: DoseSlot,
    @ColumnInfo(name = "dose_amount") val doseAmount: Double,
    val status: DoseLogStatus = DoseLogStatus.CONFIRMED,
    @ColumnInfo(name = "taken_at_ms") val takenAtMs: Long,
    @ColumnInfo(name = "taken_by_user_id") val takenByUserId: String? = null,
    @ColumnInfo(name = "taken_by_name") val takenByName: String = "",
    @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING
) {
    companion object {
        fun deterministicSlotId(medicineId: String, dateIso: String, slot: DoseSlot, eventUuid: String? = null): String =
            if (slot == DoseSlot.AS_NEEDED) "$medicineId:$dateIso:AS_NEEDED:${eventUuid ?: UUID.randomUUID()}"
            else "$medicineId:$dateIso:${slot.name}"
    }
}

@Entity(
    tableName = "dose_events",
    indices = [Index("family_id"), Index(value = ["client_event_id"], unique = true), Index(value = ["family_id", "dose_slot_id"])]
)
data class DoseEventEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "patient_id") val patientId: String,
    @ColumnInfo(name = "medicine_id") val medicineId: String,
    @ColumnInfo(name = "dose_log_id") val doseLogId: String? = null,
    @ColumnInfo(name = "client_event_id") val clientEventId: String,
    @ColumnInfo(name = "dose_slot_id") val doseSlotId: String,
    @ColumnInfo(name = "event_type") val eventType: DoseEventType,
    @ColumnInfo(name = "dose_amount") val doseAmount: Double,
    @ColumnInfo(name = "recorded_by_user_id") val recordedByUserId: String? = null,
    @ColumnInfo(name = "recorded_by_name") val recordedByName: String = "",
    @ColumnInfo(name = "occurred_at_ms") val occurredAtMs: Long,
    @ColumnInfo(name = "metadata_json") val metadataJson: String = "{}",
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.SYNCED
)

@Entity(
    tableName = "bp_readings",
    foreignKeys = [ForeignKey(entity = PatientEntity::class, parentColumns = ["id"], childColumns = ["patient_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("family_id"), Index("patient_id"), Index(value = ["family_id", "patient_id", "measured_at_ms"])]
)
data class BpReadingEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "patient_id") val patientId: String,
    val systolic: Int,
    val diastolic: Int,
    val pulse: Int? = null,
    @ColumnInfo(name = "measured_at_ms") val measuredAtMs: Long,
    val context: BpContext = BpContext.RESTING,
    val notes: String = "",
    @ColumnInfo(name = "recorded_by") val recordedBy: String? = null,
    @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING
)

@Entity(
    tableName = "vaccinations",
    foreignKeys = [ForeignKey(entity = PatientEntity::class, parentColumns = ["id"], childColumns = ["patient_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("family_id"), Index("patient_id"), Index(value = ["family_id", "patient_id", "next_due_date_iso"])]
)
data class VaccinationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "patient_id") val patientId: String,
    @ColumnInfo(name = "vaccine_name") val vaccineName: String,
    @ColumnInfo(name = "dose_label") val doseLabel: String = "Dose 1",
    @ColumnInfo(name = "given_date_iso") val givenDateIso: String,
    @ColumnInfo(name = "next_due_date_iso") val nextDueDateIso: String? = null,
    val facility: String = "",
    val notes: String = "",
    @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING
)

@Entity(
    tableName = "documents",
    foreignKeys = [ForeignKey(entity = PatientEntity::class, parentColumns = ["id"], childColumns = ["patient_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("family_id"), Index("patient_id"), Index(value = ["family_id", "patient_id", "doc_type"])]
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "patient_id") val patientId: String,
    @ColumnInfo(name = "doc_type") val docType: DocumentType,
    val title: String,
    @ColumnInfo(name = "provider_name") val providerName: String = "",
    @ColumnInfo(name = "facility_name") val facilityName: String = "",
    @ColumnInfo(name = "document_date_iso") val documentDateIso: String,
    @ColumnInfo(name = "summary_notes") val summaryNotes: String = "",
    val notes: String = "",
    @ColumnInfo(name = "local_cache_path") val localCachePath: String? = null,
    @ColumnInfo(name = "storage_path") val storagePath: String? = null,
    @ColumnInfo(name = "original_filename") val originalFilename: String = "",
    @ColumnInfo(name = "mime_type") val mimeType: String = "",
    @ColumnInfo(name = "file_size_bytes") val fileSizeBytes: Long? = null,
    @ColumnInfo(name = "sha256_hash") val sha256Hash: String? = null,
    @ColumnInfo(name = "created_by") val createdBy: String? = null,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "deleted_at_ms") val deletedAtMs: Long? = null,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING
)

@Entity(tableName = "activity_logs", indices = [Index("family_id"), Index(value = ["family_id", "created_at_ms"])])
data class ActivityLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "actor_user_id") val actorUserId: String? = null,
    @ColumnInfo(name = "actor_name") val actorName: String = "",
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val action: String,
    val summary: String,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long
)

@Entity(
    tableName = "sync_outbox",
    indices = [Index(value = ["family_id", "next_attempt_at_ms"]), Index(value = ["entity_type", "entity_id"])]
)
data class SyncOutboxEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "family_id") val familyId: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val operation: OutboxOperation,
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    @ColumnInfo(name = "client_event_id") val clientEventId: String,
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "next_attempt_at_ms") val nextAttemptAtMs: Long = 0L,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long
)
