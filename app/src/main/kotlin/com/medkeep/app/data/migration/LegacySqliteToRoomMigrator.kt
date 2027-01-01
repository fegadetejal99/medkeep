package com.medkeep.app.data.migration

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.withTransaction
import com.medkeep.app.data.local.DocumentEntity
import com.medkeep.app.data.local.DoseLogEntity
import com.medkeep.app.data.local.EmergencyInfoEntity
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.data.local.MedicineEntity
import com.medkeep.app.data.local.PatientEntity
import com.medkeep.app.data.local.SyncOutboxEntity
import com.medkeep.app.data.local.VaccinationEntity
import com.medkeep.app.model.DocumentType
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.MedicineStatus
import com.medkeep.app.model.OutboxOperation
import com.medkeep.app.model.ReminderMode
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.model.TreatmentType
import com.medkeep.app.security.LocalVaultKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

object LegacySqliteToRoomMigrator {
    private const val PREFS = "medkeep_migration"
    private const val KEY_MIGRATED_FAMILY = "migrated_to_family_id"

    suspend fun migrateIfNeeded(
        context: Context,
        roomDb: MedKeepRoomDatabase,
        familyId: String,
        currentUserId: String?
    ): Boolean = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_MIGRATED_FAMILY, null) != null) return@withContext false
        val legacyFile = context.getDatabasePath("medkeep.db")
        if (!legacyFile.exists()) {
            prefs.edit().putString(KEY_MIGRATED_FAMILY, familyId).apply()
            return@withContext false
        }

        val now = System.currentTimeMillis()
        val todayIso = LocalDate.now().toString()
        val patientMap = mutableMapOf<Long, String>()
        val medMap = mutableMapOf<Long, String>()
        val patients = mutableListOf<PatientEntity>()
        val emergencies = mutableListOf<EmergencyInfoEntity>()
        val medicines = mutableListOf<MedicineEntity>()
        val logs = mutableListOf<DoseLogEntity>()
        val docs = mutableListOf<DocumentEntity>()
        val vaxes = mutableListOf<VaccinationEntity>()
        val outbox = mutableListOf<SyncOutboxEntity>()

        fun enc(v: String): String = LocalVaultKeyStore.encryptIfEnabled(context, v)

        fun enqueue(type: String, id: String, op: OutboxOperation, payload: JSONObject) {
            outbox += SyncOutboxEntity(
                UUID.randomUUID().toString(),
                familyId,
                type,
                id,
                op,
                payload.toString(),
                UUID.randomUUID().toString(),
                createdAtMs = now
            )
        }

        SQLiteDatabase.openDatabase(legacyFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT * FROM family_members", null).use { c ->
                while (c.moveToNext()) {
                    val newId = UUID.randomUUID().toString()
                    patientMap[c.getLong(c.getColumnIndexOrThrow("id"))] = newId
                    val rel = c.getString(c.getColumnIndexOrThrow("relationship")).ifBlank { "OTHER" }
                    val bg = c.getString(c.getColumnIndexOrThrow("blood_group")).ifBlank { "Unknown" }
                    val age = c.getColumnIndexOrThrow("age").let { if (c.isNull(it)) null else c.getInt(it) }
                    val p = PatientEntity(
                        id = newId, familyId = familyId, name = c.getString(c.getColumnIndexOrThrow("name")),
                        relationship = rel,
                        age = age,
                        bloodGroup = bg,
                        notes = c.getString(c.getColumnIndexOrThrow("notes")),
                        createdBy = currentUserId, updatedAtMs = now, syncStatus = SyncStatus.PENDING
                    )
                    patients += p
                    enqueue(
                        "patients", p.id, OutboxOperation.UPSERT,
                        JSONObject()
                            .put("id", p.id)
                            .put("family_id", familyId)
                            .put("name", enc(p.name))
                            .put("relationship", rel)
                            .put("age", age ?: JSONObject.NULL)
                            .put("blood_group", bg)
                            .put("notes", enc(p.notes))
                            .put("created_by", currentUserId ?: JSONObject.NULL)
                    )

                    val e = EmergencyInfoEntity(
                        id = UUID.randomUUID().toString(), familyId = familyId, patientId = newId,
                        allergies = c.getString(c.getColumnIndexOrThrow("allergies")),
                        chronicConditions = c.getString(c.getColumnIndexOrThrow("chronic_conditions")),
                        primaryDoctor = c.getString(c.getColumnIndexOrThrow("primary_doctor")),
                        doctorPhone = c.getString(c.getColumnIndexOrThrow("doctor_phone")),
                        emergencyContactName = c.getString(c.getColumnIndexOrThrow("emergency_contact_name")),
                        emergencyContactPhone = c.getString(c.getColumnIndexOrThrow("emergency_contact_phone")),
                        createdBy = currentUserId, updatedAtMs = now, syncStatus = SyncStatus.PENDING
                    )
                    emergencies += e
                    enqueue(
                        "emergency_info", e.id, OutboxOperation.UPSERT,
                        JSONObject()
                            .put("id", e.id)
                            .put("family_id", familyId)
                            .put("patient_id", newId)
                            .put("allergies", enc(e.allergies))
                            .put("chronic_conditions", enc(e.chronicConditions))
                            .put("primary_doctor", enc(e.primaryDoctor))
                            .put("doctor_phone", enc(e.doctorPhone))
                            .put("emergency_contact_name", enc(e.emergencyContactName))
                            .put("emergency_contact_phone", enc(e.emergencyContactPhone))
                            .put("created_by", currentUserId ?: JSONObject.NULL)
                    )
                }
            }
            db.rawQuery("SELECT * FROM medicines", null).use { c ->
                while (c.moveToNext()) {
                    val pId = patientMap[c.getLong(c.getColumnIndexOrThrow("member_id"))] ?: continue
                    val newId = UUID.randomUUID().toString()
                    medMap[c.getLong(c.getColumnIndexOrThrow("id"))] = newId
                    val slotsCsv = c.getString(c.getColumnIndexOrThrow("slots_csv"))
                    val slotsList = DoseSlot.parseList(slotsCsv).ifEmpty { listOf(DoseSlot.MORNING) }
                    val active = c.getInt(c.getColumnIndexOrThrow("active")) == 1 &&
                        listOf("archivedOn","completedOn").none { field ->
                            val index = c.getColumnIndex(field)
                            index >= 0 && !c.getString(index).isNullOrBlank()
                        }
                    val prn = slotsCsv.trim() == DoseSlot.AS_NEEDED.name
                    val m = MedicineEntity(
                        id = newId, familyId = familyId, patientId = pId,
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        strength = c.getString(c.getColumnIndexOrThrow("strength")),
                        form = c.getString(c.getColumnIndexOrThrow("form")),
                        doseAmount = c.getDouble(c.getColumnIndexOrThrow("dose_amount")),
                        unit = c.getString(c.getColumnIndexOrThrow("unit")),
                        slotsCsv = slotsCsv,
                        instructions = c.getString(c.getColumnIndexOrThrow("instructions")),
                        prescribedBy = c.getString(c.getColumnIndexOrThrow("prescribed_by")),
                        treatmentType = if (prn) TreatmentType.PRN else TreatmentType.REGULAR,
                        status = if (active) MedicineStatus.ACTIVE else MedicineStatus.PAUSED,
                        startDateIso = todayIso,
                        stockCount = c.getDouble(c.getColumnIndexOrThrow("stock_count")),
                        refillThreshold = c.getDouble(c.getColumnIndexOrThrow("refill_threshold")),
                        reminderEnabled = active && !prn,
                        reminderMode = ReminderMode.NOTIFICATION,
                        notes = c.getString(c.getColumnIndexOrThrow("notes")),
                        createdBy = currentUserId, updatedAtMs = now, syncStatus = SyncStatus.PENDING
                    )
                    medicines += m
                    enqueue(
                        "medicines", m.id, OutboxOperation.UPSERT,
                        JSONObject()
                            .put("id", m.id)
                            .put("family_id", familyId)
                            .put("patient_id", pId)
                            .put("name", enc(m.name))
                            .put("strength", m.strength)
                            .put("form", m.form)
                            .put("dose_amount", m.doseAmount)
                            .put("unit", m.unit)
                            .put("slots", JSONArray(slotsList.map { it.name }))
                            .put("instructions", enc(m.instructions))
                            .put("prescribed_by", enc(m.prescribedBy))
                            .put("treatment_type", m.treatmentType.name)
                            .put("status", m.status.name)
                            .put("start_date", m.startDateIso)
                            .put("stock_count", m.stockCount)
                            .put("refill_threshold", m.refillThreshold)
                            .put("reminder_enabled", m.reminderEnabled)
                            .put("reminder_mode", m.reminderMode.name)
                            .put("notes", enc(m.notes))
                            .put("created_by", currentUserId ?: JSONObject.NULL)
                    )
                }
            }
            val seenSlots = mutableSetOf<String>()
            db.rawQuery("SELECT * FROM dose_logs", null).use { c ->
                val byIdx = c.getColumnIndex("taken_by_name")
                while (c.moveToNext()) {
                    val mId = medMap[c.getLong(c.getColumnIndexOrThrow("medicine_id"))] ?: continue
                    val pId = patientMap[c.getLong(c.getColumnIndexOrThrow("member_id"))] ?: continue
                    val dIso = c.getString(c.getColumnIndexOrThrow("date_iso"))
                    val slot = DoseSlot.parseList(c.getString(c.getColumnIndexOrThrow("slot"))).firstOrNull() ?: DoseSlot.MORNING
                    val newId = UUID.randomUUID().toString()
                    val slotId = DoseLogEntity.deterministicSlotId(mId, dIso, slot, newId)
                    if (!seenSlots.add(slotId)) continue
                    val log = DoseLogEntity(
                        id = newId, familyId = familyId, patientId = pId, medicineId = mId,
                        doseSlotId = slotId, doseDateIso = dIso, slot = slot,
                        doseAmount = c.getDouble(c.getColumnIndexOrThrow("dose_amount")),
                        takenAtMs = c.getLong(c.getColumnIndexOrThrow("taken_at_ms")),
                        takenByUserId = currentUserId,
                        takenByName = if (byIdx >= 0 && !c.isNull(byIdx)) c.getString(byIdx) else "",
                        createdBy = currentUserId, updatedAtMs = now, syncStatus = SyncStatus.PENDING
                    )
                    logs += log
                    enqueue(
                        "dose_logs", log.id, OutboxOperation.RECORD_DOSE,
                        JSONObject()
                            .put("family_id", familyId).put("patient_id", pId).put("medicine_id", mId)
                            .put("dose_slot_id", slotId).put("dose_date", dIso).put("slot", slot.name)
                            .put("dose_amount", log.doseAmount).put("taken_by_name", log.takenByName)
                    )
                }
            }
            db.rawQuery("SELECT * FROM prescriptions", null).use { c ->
                while (c.moveToNext()) {
                    val pId = patientMap[c.getLong(c.getColumnIndexOrThrow("member_id"))] ?: continue
                    val path = c.getString(c.getColumnIndexOrThrow("attachment_path"))
                    val doc = DocumentEntity(
                        id = UUID.randomUUID().toString(), familyId = familyId, patientId = pId,
                        docType = DocumentType.PRESCRIPTION,
                        title = c.getString(c.getColumnIndexOrThrow("diagnosis")).ifBlank { "Dr. ${c.getString(c.getColumnIndexOrThrow("doctor_name"))}" },
                        providerName = c.getString(c.getColumnIndexOrThrow("doctor_name")),
                        facilityName = c.getString(c.getColumnIndexOrThrow("clinic_name")),
                        documentDateIso = c.getString(c.getColumnIndexOrThrow("date_iso")),
                        notes = c.getString(c.getColumnIndexOrThrow("notes")),
                        localCachePath = path.takeIf { it.isNotBlank() },
                        originalFilename = c.getString(c.getColumnIndexOrThrow("attachment_name")),
                        createdBy = currentUserId, updatedAtMs = now, syncStatus = SyncStatus.PENDING
                    )
                    docs += doc
                    val docPayload = JSONObject()
                        .put("id", doc.id).put("family_id", familyId).put("patient_id", pId)
                        .put("doc_type", doc.docType.name).put("title", enc(doc.title))
                        .put("provider_name", enc(doc.providerName)).put("facility_name", enc(doc.facilityName))
                        .put("document_date", doc.documentDateIso).put("notes", enc(doc.notes))
                        .put("original_filename", enc(doc.originalFilename))
                        .put("created_by", currentUserId ?: JSONObject.NULL)
                    enqueue("documents", doc.id, if (doc.localCachePath != null) OutboxOperation.UPLOAD_DOC else OutboxOperation.UPSERT, docPayload)
                }
            }
            db.rawQuery("SELECT * FROM lab_reports", null).use { c ->
                while (c.moveToNext()) {
                    val pId = patientMap[c.getLong(c.getColumnIndexOrThrow("member_id"))] ?: continue
                    val path = c.getString(c.getColumnIndexOrThrow("attachment_path"))
                    val doc = DocumentEntity(
                        id = UUID.randomUUID().toString(), familyId = familyId, patientId = pId,
                        docType = DocumentType.LAB_REPORT,
                        title = c.getString(c.getColumnIndexOrThrow("test_name")),
                        facilityName = c.getString(c.getColumnIndexOrThrow("lab_name")),
                        documentDateIso = c.getString(c.getColumnIndexOrThrow("date_iso")),
                        summaryNotes = c.getString(c.getColumnIndexOrThrow("key_findings")),
                        localCachePath = path.takeIf { it.isNotBlank() },
                        originalFilename = c.getString(c.getColumnIndexOrThrow("attachment_name")),
                        createdBy = currentUserId, updatedAtMs = now, syncStatus = SyncStatus.PENDING
                    )
                    docs += doc
                    val docPayload = JSONObject()
                        .put("id", doc.id).put("family_id", familyId).put("patient_id", pId)
                        .put("doc_type", doc.docType.name).put("title", enc(doc.title))
                        .put("facility_name", enc(doc.facilityName)).put("document_date", doc.documentDateIso)
                        .put("summary_notes", enc(doc.summaryNotes)).put("original_filename", enc(doc.originalFilename))
                        .put("created_by", currentUserId ?: JSONObject.NULL)
                    enqueue("documents", doc.id, if (doc.localCachePath != null) OutboxOperation.UPLOAD_DOC else OutboxOperation.UPSERT, docPayload)
                }
            }
            db.rawQuery("SELECT * FROM vaccinations", null).use { c ->
                while (c.moveToNext()) {
                    val pId = patientMap[c.getLong(c.getColumnIndexOrThrow("member_id"))] ?: continue
                    val v = VaccinationEntity(
                        id = UUID.randomUUID().toString(), familyId = familyId, patientId = pId,
                        vaccineName = c.getString(c.getColumnIndexOrThrow("vaccine_name")),
                        doseLabel = c.getString(c.getColumnIndexOrThrow("dose_label")),
                        givenDateIso = c.getString(c.getColumnIndexOrThrow("given_date_iso")),
                        nextDueDateIso = c.getString(c.getColumnIndexOrThrow("next_due_date_iso")).takeIf { it.isNotBlank() },
                        facility = c.getString(c.getColumnIndexOrThrow("facility")),
                        notes = c.getString(c.getColumnIndexOrThrow("notes")),
                        createdBy = currentUserId, updatedAtMs = now, syncStatus = SyncStatus.PENDING
                    )
                    vaxes += v
                    enqueue(
                        "vaccinations", v.id, OutboxOperation.UPSERT,
                        JSONObject()
                            .put("id", v.id).put("family_id", familyId).put("patient_id", pId)
                            .put("vaccine_name", enc(v.vaccineName)).put("dose_label", v.doseLabel)
                            .put("given_date", v.givenDateIso)
                            .put("next_due_date", v.nextDueDateIso ?: JSONObject.NULL)
                            .put("facility", enc(v.facility)).put("notes", enc(v.notes))
                            .put("created_by", currentUserId ?: JSONObject.NULL)
                    )
                }
            }
        }

        roomDb.withTransaction {
            roomDb.medKeepDao().upsertPatients(patients)
            roomDb.medKeepDao().upsertEmergencyInfos(emergencies)
            roomDb.medKeepDao().upsertMedicines(medicines)
            roomDb.medKeepDao().upsertDoseLogs(logs)
            roomDb.medKeepDao().upsertDocuments(docs)
            roomDb.medKeepDao().upsertVaccinations(vaxes)
            roomDb.syncOutboxDao().enqueueAll(outbox)
        }
        prefs.edit().putString(KEY_MIGRATED_FAMILY, familyId).apply()
        true
    }
}
