package com.medkeep.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.medkeep.app.model.MedicineStatus
import com.medkeep.app.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface MedKeepDao {
    // Patients
    @Query("SELECT * FROM patients WHERE deleted_at_ms IS NULL ORDER BY name COLLATE NOCASE ASC")
    fun observePatients(): Flow<List<PatientEntity>>

    @Query("SELECT * FROM patients WHERE deleted_at_ms IS NULL ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllPatients(): List<PatientEntity>

    @Query("SELECT * FROM patients WHERE id = :id LIMIT 1")
    suspend fun getPatientById(id: String): PatientEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPatients(items: List<PatientEntity>)

    // Emergency info
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEmergencyInfos(items: List<EmergencyInfoEntity>)

    // Medicines
    @Query("SELECT * FROM medicines WHERE id = :id LIMIT 1")
    suspend fun getMedicineById(id: String): MedicineEntity?

    @Query(
        "SELECT * FROM medicines WHERE deleted_at_ms IS NULL AND status = 'ACTIVE' " +
            "AND reminder_enabled = 1 AND (end_date_iso IS NULL OR end_date_iso >= :todayIso)"
    )
    suspend fun getActiveMedicinesForScheduling(todayIso: String): List<MedicineEntity>

    @Query(
        "SELECT * FROM medicines WHERE deleted_at_ms IS NULL AND status = 'ACTIVE' " +
            "AND treatment_type = 'TEMPORARY' AND end_date_iso IS NOT NULL AND end_date_iso < :todayIso"
    )
    suspend fun getExpiredTemporaryMedicines(todayIso: String): List<MedicineEntity>

    @Query("UPDATE medicines SET status = :status, updated_at_ms = :nowMs, sync_status = :syncStatus WHERE id = :id")
    suspend fun updateMedicineStatus(id: String, status: MedicineStatus, nowMs: Long, syncStatus: SyncStatus)

    @Query("UPDATE medicines SET stock_count = MAX(0, stock_count - :amount), updated_at_ms = :nowMs WHERE id = :id")
    suspend fun decrementStock(id: String, amount: Double, nowMs: Long)

    @Query("UPDATE medicines SET stock_count = :stock, sync_status = :syncStatus, updated_at_ms = :nowMs WHERE id = :id")
    suspend fun setStockAndStatus(id: String, stock: Double, syncStatus: SyncStatus, nowMs: Long)

    @Query(
        "SELECT name FROM medicines WHERE patient_id = :patientId AND deleted_at_ms IS NULL AND status = 'ACTIVE' " +
            "AND id NOT IN (SELECT medicine_id FROM dose_logs WHERE patient_id = :patientId AND dose_date_iso = :dateIso AND status = 'CONFIRMED' AND deleted_at_ms IS NULL)"
    )
    suspend fun getPendingMedicineLabelsForPatient(patientId: String, dateIso: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMedicines(items: List<MedicineEntity>)

    // Dose logs & events
    @Query(
        "SELECT EXISTS(SELECT 1 FROM dose_logs WHERE family_id = :familyId AND dose_slot_id = :slotId " +
            "AND status = 'CONFIRMED' AND deleted_at_ms IS NULL)"
    )
    suspend fun isDoseSlotConfirmed(familyId: String, slotId: String): Boolean

    @Query("UPDATE dose_logs SET sync_status = :syncStatus, updated_at_ms = :nowMs WHERE id = :id")
    suspend fun updateDoseLogSyncStatus(id: String, syncStatus: SyncStatus, nowMs: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDoseLogs(items: List<DoseLogEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDoseEvents(items: List<DoseEventEntity>)

    // BP Readings
    @Query("SELECT * FROM bp_readings WHERE patient_id = :patientId AND deleted_at_ms IS NULL ORDER BY measured_at_ms DESC")
    fun observeBpReadings(patientId: String): Flow<List<BpReadingEntity>>

    @Query("SELECT measured_at_ms FROM bp_readings WHERE id = :id AND patient_id = :patient AND deleted_at_ms IS NULL")
    suspend fun readingTime(id: String, patient: String): Long?

    @Query("SELECT * FROM bp_readings WHERE patient_id = :patientId AND deleted_at_ms IS NULL ORDER BY measured_at_ms DESC LIMIT 1")
    suspend fun getLatestBpReading(patientId: String): BpReadingEntity?

    @Query("SELECT * FROM bp_readings WHERE patient_id = :patientId AND deleted_at_ms IS NULL AND measured_at_ms BETWEEN :fromMs AND :toMs ORDER BY measured_at_ms DESC")
    suspend fun getBpReadingsInRange(patientId: String, fromMs: Long, toMs: Long): List<BpReadingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBpReading(item: BpReadingEntity)

    @Query("UPDATE bp_readings SET deleted_at_ms = :nowMs, updated_at_ms = :nowMs, sync_status = 'PENDING' WHERE id = :id")
    suspend fun softDeleteBpReading(id: String, nowMs: Long)

    // Vaccinations & Documents & Activity
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVaccinations(items: List<VaccinationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocuments(items: List<DocumentEntity>)

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: String): DocumentEntity?

    @Query("SELECT * FROM activity_logs WHERE family_id = :familyId ORDER BY created_at_ms DESC LIMIT :limit")
    fun observeActivityLogs(familyId: String, limit: Int = 100): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActivityLogs(items: List<ActivityLogEntity>)
}

@Dao
interface SyncOutboxDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: SyncOutboxEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueAll(items: List<SyncOutboxEntity>)

    @Query("SELECT * FROM sync_outbox WHERE next_attempt_at_ms <= :nowMs ORDER BY created_at_ms ASC LIMIT :limit")
    suspend fun getReadyBatch(nowMs: Long, limit: Int = 50): List<SyncOutboxEntity>

    @Query("DELETE FROM sync_outbox WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE sync_outbox SET retry_count = :retries, next_attempt_at_ms = :nextAttemptAtMs, last_error = :error WHERE id = :id")
    suspend fun markFailed(id: String, retries: Int, nextAttemptAtMs: Long, error: String?)

    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun observePendingCount(): Flow<Int>

    @Query("UPDATE sync_outbox SET next_attempt_at_ms = 0")
    suspend fun resetAllBackoffs()

    @Query("SELECT last_error FROM sync_outbox WHERE last_error IS NOT NULL ORDER BY next_attempt_at_ms DESC LIMIT 1")
    suspend fun getLatestError(): String?
}
