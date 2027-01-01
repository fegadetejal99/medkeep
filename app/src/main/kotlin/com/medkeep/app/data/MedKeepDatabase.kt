package com.medkeep.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.medkeep.app.model.BloodGroup
import com.medkeep.app.model.Caregiver
import com.medkeep.app.model.CaregiverRole
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.Relationship
import com.medkeep.app.model.StockTransaction
import com.medkeep.app.model.TreatmentType
import com.medkeep.app.model.Vaccination

class MedKeepDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE family_members (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                relationship TEXT NOT NULL,
                age INTEGER,
                blood_group TEXT NOT NULL,
                allergies TEXT NOT NULL DEFAULT '',
                chronic_conditions TEXT NOT NULL DEFAULT '',
                primary_doctor TEXT NOT NULL DEFAULT '',
                doctor_phone TEXT NOT NULL DEFAULT '',
                emergency_contact_name TEXT NOT NULL DEFAULT '',
                emergency_contact_phone TEXT NOT NULL DEFAULT '',
                notes TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE medicines (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                member_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                strength TEXT NOT NULL DEFAULT '',
                form TEXT NOT NULL DEFAULT 'Tablet',
                dose_amount REAL NOT NULL DEFAULT 1.0,
                unit TEXT NOT NULL DEFAULT 'tablets',
                slots_csv TEXT NOT NULL DEFAULT 'MORNING',
                instructions TEXT NOT NULL DEFAULT 'After food',
                stock_count REAL NOT NULL DEFAULT 0.0,
                refill_threshold REAL NOT NULL DEFAULT 5.0,
                prescribed_by TEXT NOT NULL DEFAULT '',
                active INTEGER NOT NULL DEFAULT 1,
                notes TEXT NOT NULL DEFAULT '',
                treatment_type TEXT NOT NULL DEFAULT 'REGULAR',
                start_date_iso TEXT NOT NULL DEFAULT '',
                end_date_iso TEXT NOT NULL DEFAULT '',
                source_prescription_id INTEGER,
                productJson TEXT NOT NULL DEFAULT '',
                symptoms TEXT NOT NULL DEFAULT '',
                purpose TEXT NOT NULL DEFAULT '',
                diagnosis TEXT NOT NULL DEFAULT '',
                origin TEXT NOT NULL DEFAULT '',
                completedOn TEXT NOT NULL DEFAULT '',
                archivedOn TEXT NOT NULL DEFAULT '',

                FOREIGN KEY(member_id) REFERENCES family_members(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE dose_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                medicine_id INTEGER NOT NULL,
                member_id INTEGER NOT NULL,
                date_iso TEXT NOT NULL,
                slot TEXT NOT NULL,
                dose_amount REAL NOT NULL,
                taken_at_ms INTEGER NOT NULL,
                deducted REAL,
                taken_by_name TEXT NOT NULL DEFAULT '',
                FOREIGN KEY(medicine_id) REFERENCES medicines(id) ON DELETE CASCADE,
                FOREIGN KEY(member_id) REFERENCES family_members(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_dose_logs_date ON dose_logs(date_iso, member_id)")
        createCaregiversTable(db)
        db.execSQL(
            """
            CREATE TABLE prescriptions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                member_id INTEGER NOT NULL,
                doctor_name TEXT NOT NULL,
                clinic_name TEXT NOT NULL DEFAULT '',
                date_iso TEXT NOT NULL,
                diagnosis TEXT NOT NULL DEFAULT '',
                notes TEXT NOT NULL DEFAULT '',
                attachment_path TEXT NOT NULL DEFAULT '',
                attachment_name TEXT NOT NULL DEFAULT '',
                doctor_reg_no TEXT NOT NULL DEFAULT '',
                follow_up_date_iso TEXT NOT NULL DEFAULT '',
                ocr_raw_text TEXT NOT NULL DEFAULT '',
                ocr_confidence_summary TEXT NOT NULL DEFAULT '',
                attachment_paths_csv TEXT NOT NULL DEFAULT '',
                FOREIGN KEY(member_id) REFERENCES family_members(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE lab_reports (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                member_id INTEGER NOT NULL,
                test_name TEXT NOT NULL,
                lab_name TEXT NOT NULL DEFAULT '',
                date_iso TEXT NOT NULL,
                key_findings TEXT NOT NULL DEFAULT '',
                attachment_path TEXT NOT NULL DEFAULT '',
                attachment_name TEXT NOT NULL DEFAULT '',
                doctor_reg_no TEXT NOT NULL DEFAULT '',
                follow_up_date_iso TEXT NOT NULL DEFAULT '',
                ocr_raw_text TEXT NOT NULL DEFAULT '',
                ocr_confidence_summary TEXT NOT NULL DEFAULT '',
                attachment_paths_csv TEXT NOT NULL DEFAULT '',
                FOREIGN KEY(member_id) REFERENCES family_members(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE vaccinations (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                member_id INTEGER NOT NULL,
                vaccine_name TEXT NOT NULL,
                dose_label TEXT NOT NULL DEFAULT 'Dose 1',
                given_date_iso TEXT NOT NULL,
                next_due_date_iso TEXT NOT NULL DEFAULT '',
                facility TEXT NOT NULL DEFAULT '',
                notes TEXT NOT NULL DEFAULT '',
                FOREIGN KEY(member_id) REFERENCES family_members(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE stock_transactions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                medicine_id INTEGER NOT NULL,
                member_id INTEGER NOT NULL,
                delta_amount REAL NOT NULL,
                balance_after REAL NOT NULL,
                reason TEXT NOT NULL,
                actor_name TEXT NOT NULL DEFAULT '',
                created_at_ms INTEGER NOT NULL,
                FOREIGN KEY(medicine_id) REFERENCES medicines(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createCaregiversTable(db)
            runCatching {
                db.execSQL("ALTER TABLE dose_logs ADD COLUMN taken_by_name TEXT NOT NULL DEFAULT ''")
            }
        }
        if (oldVersion < 3) {
            runCatching { db.execSQL("ALTER TABLE medicines ADD COLUMN treatment_type TEXT NOT NULL DEFAULT 'REGULAR'") }
            runCatching { db.execSQL("ALTER TABLE medicines ADD COLUMN start_date_iso TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE medicines ADD COLUMN end_date_iso TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE medicines ADD COLUMN source_prescription_id INTEGER") }
            runCatching { db.execSQL("ALTER TABLE prescriptions ADD COLUMN doctor_reg_no TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE prescriptions ADD COLUMN follow_up_date_iso TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE prescriptions ADD COLUMN ocr_raw_text TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE prescriptions ADD COLUMN ocr_confidence_summary TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE prescriptions ADD COLUMN attachment_paths_csv TEXT NOT NULL DEFAULT ''") }
        }
        if (oldVersion < 4) {
            runCatching {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS stock_transactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        medicine_id INTEGER NOT NULL,
                        member_id INTEGER NOT NULL,
                        delta_amount REAL NOT NULL,
                        balance_after REAL NOT NULL,
                        reason TEXT NOT NULL,
                        actor_name TEXT NOT NULL DEFAULT '',
                        created_at_ms INTEGER NOT NULL,
                        FOREIGN KEY(medicine_id) REFERENCES medicines(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
            }
        }
        if (oldVersion < 5) {
            listOf("productJson","symptoms","purpose","diagnosis","origin","completedOn").forEach {
                db.execSQL("ALTER TABLE medicines ADD COLUMN $it TEXT NOT NULL DEFAULT ''")
            }
            db.execSQL("ALTER TABLE dose_logs ADD COLUMN deducted REAL")
        }
        if (oldVersion < 6) db.execSQL("ALTER TABLE medicines ADD COLUMN archivedOn TEXT NOT NULL DEFAULT ''")
    }

    private fun createCaregiversTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS caregivers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                role TEXT NOT NULL,
                phone TEXT NOT NULL DEFAULT '',
                email TEXT NOT NULL DEFAULT '',
                assigned_member_ids_csv TEXT NOT NULL DEFAULT '',
                active INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
    }

    // --- Caregivers (Shared Family Helpers) ---
    fun listCaregivers(): List<Caregiver> = readableDatabase.rawQuery(
        "SELECT * FROM caregivers ORDER BY CASE role WHEN 'OWNER' THEN 0 WHEN 'CO_CAREGIVER' THEN 1 ELSE 2 END, id ASC",
        null
    ).use { c -> generateSequence { if (c.moveToNext()) c.toCaregiver() else null }.toList() }

    fun saveCaregiver(caregiver: Caregiver): Long {
        val db = writableDatabase
        return if (caregiver.id == 0L) {
            insertCaregiverInternal(db, caregiver)
        } else {
            db.update("caregivers", caregiver.toValues(), "id = ?", arrayOf(caregiver.id.toString()))
            caregiver.id
        }
    }

    fun deleteCaregiver(caregiverId: Long) {
        writableDatabase.delete("caregivers", "id = ?", arrayOf(caregiverId.toString()))
    }

    // --- Family Members ---
    fun listMembers(): List<FamilyMember> = readableDatabase.rawQuery(
        "SELECT * FROM family_members ORDER BY id ASC", null
    ).use { c -> generateSequence { if (c.moveToNext()) c.toMember() else null }.toList() }

    fun saveMember(member: FamilyMember): Long {
        val db = writableDatabase
        return if (member.id == 0L) {
            insertMemberInternal(db, member)
        } else {
            db.update("family_members", member.toValues(), "id = ?", arrayOf(member.id.toString()))
            member.id
        }
    }

    fun deleteMember(memberId: Long) {
        writableDatabase.delete("family_members", "id = ?", arrayOf(memberId.toString()))
    }

    // --- Medicines ---
    fun listMedicines(): List<Medicine> = readableDatabase.rawQuery(
        "SELECT * FROM medicines ORDER BY active DESC, stock_count ASC, name COLLATE NOCASE ASC", null
    ).use { c -> generateSequence { if (c.moveToNext()) c.toMedicine() else null }.toList() }

    fun saveMedicine(medicine: Medicine, actorName: String = "", stockReason: String? = null): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val savedId = saveMedicineInternal(db, medicine, actorName, stockReason)
            db.setTransactionSuccessful()
            return savedId
        } finally {
            db.endTransaction()
        }
    }

    private fun saveMedicineInternal(
        db: SQLiteDatabase,
        medicine: Medicine,
        actorName: String,
        stockReason: String?
    ): Long {
        if (medicine.id == 0L) {
            val newId = insertMedicineInternal(db, medicine)
            if (newId <= 0L) error("Failed to insert medicine ${medicine.name}")
            if (medicine.stockCount > 0.0) {
                recordStockTransactionInternal(
                    db, newId, medicine.memberId, medicine.stockCount,
                    stockReason ?: "INITIAL_STOCK", actorName
                )
            }
            return newId
        } else {
            var prevStock = 0.0
            db.rawQuery("SELECT stock_count FROM medicines WHERE id = ? LIMIT 1", arrayOf(medicine.id.toString())).use { c ->
                if (c.moveToFirst()) prevStock = c.getDouble(0)
            }
            val updatedRows = db.update("medicines", medicine.toValues(), "id = ?", arrayOf(medicine.id.toString()))
            if (updatedRows <= 0) error("Failed to update medicine ${medicine.name}")
            val delta = medicine.stockCount - prevStock
            if (kotlin.math.abs(delta) > 1e-6) {
                recordStockTransactionInternal(
                    db, medicine.id, medicine.memberId, delta,
                    stockReason ?: "MANUAL_ADJUSTMENT", actorName
                )
            }
            return medicine.id
        }
    }

    fun adjustMedicineStock(medicineId: Long, newStockCount: Double, reason: String, actorName: String = "") {
        val clamped = newStockCount.coerceAtLeast(0.0)
        val db = writableDatabase
        db.beginTransaction()
        try {
            var memberId = 0L
            var prevStock = 0.0
            db.rawQuery("SELECT member_id, stock_count FROM medicines WHERE id = ? LIMIT 1", arrayOf(medicineId.toString())).use { c ->
                if (!c.moveToFirst()) error("Medicine $medicineId not found")
                memberId = c.getLong(0)
                prevStock = c.getDouble(1)
            }
            db.execSQL("UPDATE medicines SET stock_count = ? WHERE id = ?", arrayOf<Any>(clamped, medicineId))
            val delta = clamped - prevStock
            if (kotlin.math.abs(delta) > 1e-6) {
                recordStockTransactionInternal(
                    db, medicineId, memberId, delta,
                    reason.trim().ifBlank { "MANUAL_ADJUSTMENT" }, actorName
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun listStockTransactions(memberId: Long? = null, medicineId: Long? = null): List<StockTransaction> {
        val where = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (memberId != null) {
            where += "member_id = ?"
            args += memberId.toString()
        }
        if (medicineId != null) {
            where += "medicine_id = ?"
            args += medicineId.toString()
        }
        val whereClause = if (where.isEmpty()) "" else "WHERE ${where.joinToString(" AND ")}"
        return readableDatabase.rawQuery(
            "SELECT * FROM stock_transactions $whereClause ORDER BY created_at_ms DESC, id DESC",
            args.toTypedArray()
        ).use { c ->
            generateSequence {
                if (c.moveToNext()) {
                    StockTransaction(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        medicineId = c.getLong(c.getColumnIndexOrThrow("medicine_id")),
                        memberId = c.getLong(c.getColumnIndexOrThrow("member_id")),
                        deltaAmount = c.getDouble(c.getColumnIndexOrThrow("delta_amount")),
                        balanceAfter = c.getDouble(c.getColumnIndexOrThrow("balance_after")),
                        reason = c.getString(c.getColumnIndexOrThrow("reason")),
                        actorName = c.getString(c.getColumnIndexOrThrow("actor_name")),
                        createdAtMs = c.getLong(c.getColumnIndexOrThrow("created_at_ms"))
                    )
                } else null
            }.toList()
        }
    }

    fun deleteMedicine(medicineId: Long) {
        writableDatabase.delete("medicines", "id = ?", arrayOf(medicineId.toString()))
    }

    fun refillMedicine(medicineId: Long, addedAmount: Double, actorName: String = "", reason: String = "REFILL") {
        if (addedAmount <= 0.0) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.execSQL(
                "UPDATE medicines SET stock_count = stock_count + ? WHERE id = ?",
                arrayOf<Any>(addedAmount, medicineId)
            )
            recordStockTransactionInternal(db, medicineId, 0L, addedAmount, reason, actorName)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun recordStockTransactionInternal(
        db: SQLiteDatabase,
        medicineId: Long,
        memberId: Long,
        deltaAmount: Double,
        reason: String,
        actorName: String
    ) {
        var resolvedMemberId = memberId
        var balanceAfter = 0.0
        db.rawQuery("SELECT member_id, stock_count FROM medicines WHERE id = ? LIMIT 1", arrayOf(medicineId.toString())).use { c ->
            if (c.moveToFirst()) {
                resolvedMemberId = c.getLong(0)
                balanceAfter = c.getDouble(1)
            }
        }
        val tx = ContentValues().apply {
            put("medicine_id", medicineId)
            put("member_id", resolvedMemberId)
            put("delta_amount", deltaAmount)
            put("balance_after", balanceAfter)
            put("reason", reason)
            put("actor_name", actorName.trim())
            put("created_at_ms", System.currentTimeMillis())
        }
        db.insertOrThrow("stock_transactions", null, tx)
    }

    // --- Dose Logs (atomic take / undo with stock updates) ---
    fun listDoseLogsForDate(dateIso: String): List<DoseLog> = readableDatabase.rawQuery(
        "SELECT * FROM dose_logs WHERE date_iso = ? ORDER BY taken_at_ms DESC",
        arrayOf(dateIso)
    ).use { c -> generateSequence { if (c.moveToNext()) c.toDoseLog() else null }.toList() }

    fun listDoseLogsSince(fromDateIso: String): List<DoseLog> = readableDatabase.rawQuery(
        "SELECT * FROM dose_logs WHERE date_iso >= ? ORDER BY date_iso DESC, taken_at_ms DESC",
        arrayOf(fromDateIso)
    ).use { c -> generateSequence { if (c.moveToNext()) c.toDoseLog() else null }.toList() }

    fun listAllDoseLogs(): List<DoseLog> = readableDatabase.rawQuery(
        "SELECT * FROM dose_logs ORDER BY date_iso DESC, taken_at_ms DESC",
        null
    ).use { c -> generateSequence { if (c.moveToNext()) c.toDoseLog() else null }.toList() }

    fun exportBackup(): BackupPayload = BackupPayload(
        members = listMembers(),
        medicines = listMedicines(),
        doseLogs = listAllDoseLogs(),
        prescriptions = listPrescriptions(),
        labReports = listLabReports(),
        vaccinations = listVaccinations(),
        caregivers = listCaregivers(),
        ledger = listStockTransactions()
    )

    fun restoreFromBackup(payload: BackupPayload) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("dose_logs", null, null)
            db.delete("prescriptions", null, null)
            db.delete("lab_reports", null, null)
            db.delete("vaccinations", null, null)
            db.delete("medicines", null, null)
            db.delete("family_members", null, null)
            db.delete("caregivers", null, null)

            payload.members.forEach { m ->
                db.insertOrThrow("family_members", null, m.toValues().apply { put("id", m.id) })
            }
            payload.medicines.forEach { m ->
                db.insertOrThrow("medicines", null, m.toValues().apply { put("id", m.id) })
            }
            payload.doseLogs.forEach { l ->
                val v = ContentValues().apply {
                    if (l.id > 0L) put("id", l.id)
                    put("medicine_id", l.medicineId)
                    put("member_id", l.memberId)
                    put("date_iso", l.dateIso)
                    put("slot", l.slot.name)
                    put("dose_amount", l.doseAmount)
                    put("taken_at_ms", l.takenAtEpochMs)
                    put("taken_by_name", l.takenByName)
                    put("deducted",l.deducted)
                }
                db.insertOrThrow("dose_logs", null, v)
            }
            payload.prescriptions.forEach { p ->
                db.insertOrThrow("prescriptions", null, p.toValues().apply { if (p.id > 0L) put("id", p.id) })
            }
            payload.labReports.forEach { l ->
                db.insertOrThrow("lab_reports", null, l.toValues().apply { if (l.id > 0L) put("id", l.id) })
            }
            payload.vaccinations.forEach { v ->
                db.insertOrThrow("vaccinations", null, v.toValues().apply { if (v.id > 0L) put("id", v.id) })
            }
            payload.ledger.forEach { t ->
                db.insertOrThrow("stock_transactions", null, ContentValues().apply {
                    put("id", t.id)
                    put("medicine_id", t.medicineId)
                    put("member_id", t.memberId)
                    put("delta_amount", t.deltaAmount)
                    put("balance_after", t.balanceAfter)
                    put("reason", t.reason)
                    put("actor_name", t.actorName)
                    put("created_at_ms", t.createdAtMs)
                })
            }
            payload.caregivers.forEach { c ->
                db.insertOrThrow("caregivers", null, c.toValues().apply { if (c.id > 0L) put("id", c.id) })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun isDoseTaken(medicineId: Long, memberId: Long, dateIso: String, slot: DoseSlot): Boolean {
        if (slot == DoseSlot.AS_NEEDED) return false
        return readableDatabase.rawQuery(
            "SELECT 1 FROM dose_logs WHERE medicine_id = ? AND member_id = ? AND date_iso = ? AND slot = ? LIMIT 1",
            arrayOf(medicineId.toString(), memberId.toString(), dateIso, slot.name)
        ).use { c -> c.moveToFirst() }
    }

    /**
     * Atomically records a dose and decrements stock once.
     * Returns true if newly recorded, false if already recorded for (medicine, member, date, slot).
     */
    fun markDoseTaken(medicine: Medicine, dateIso: String, slot: DoseSlot, takenByName: String = ""): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stored = db.rawQuery("SELECT * FROM medicines WHERE id=?", arrayOf(medicine.id.toString())).use {
                if (!it.moveToFirst()) return false
                it.toMedicine()
            }
            if (!stored.current(dateIso) || slot !in stored.slots || stored.memberId != medicine.memberId ||
                stored.doseAmount != medicine.doseAmount || stored.doseAmount <= 0 || !stored.doseAmount.isFinite()) return false
            val deducted = minOf(stored.stockCount, stored.doseAmount)
            if (slot != DoseSlot.AS_NEEDED) {
                db.rawQuery(
                    "SELECT 1 FROM dose_logs WHERE medicine_id = ? AND member_id = ? AND date_iso = ? AND slot = ? LIMIT 1",
                    arrayOf(medicine.id.toString(), medicine.memberId.toString(), dateIso, slot.name)
                ).use { c ->
                    if (c.moveToFirst()) {
                        db.setTransactionSuccessful()
                        return false
                    }
                }
            }
            val values = ContentValues().apply {
                put("medicine_id", medicine.id)
                put("member_id", medicine.memberId)
                put("date_iso", dateIso)
                put("slot", slot.name)
                put("dose_amount", medicine.doseAmount)
                put("taken_at_ms", System.currentTimeMillis())
                put("taken_by_name", takenByName.trim())
                put("deducted",deducted)
            }
            db.insertOrThrow("dose_logs", null, values)
            db.execSQL(
                "UPDATE medicines SET stock_count = MAX(0, stock_count - ?) WHERE id = ?",
                arrayOf<Any>(medicine.doseAmount, medicine.id)
            )
            recordStockTransactionInternal(db, medicine.id, medicine.memberId, -deducted, "DOSE_TAKEN", takenByName)
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    fun undoDoseLog(log: DoseLog, actorName: String = ""): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val removed = db.delete("dose_logs", "id = ?", arrayOf(log.id.toString()))
            if (removed > 0) {
                db.execSQL(
                    "UPDATE medicines SET stock_count = stock_count + ? WHERE id = ?",
                    arrayOf<Any>((log.deducted ?: log.doseAmount), log.medicineId)
                )
                recordStockTransactionInternal(
                    db, log.medicineId, log.memberId, (log.deducted ?: log.doseAmount),
                    "DOSE_UNDONE", actorName.ifBlank { log.takenByName }
                )
            }
            db.setTransactionSuccessful()
            return removed > 0
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Atomically saves a prescription and all its approved medicines in a single transaction.
     * Rolls back completely if any insert or update fails.
     */
    fun savePrescriptionAndMedicinesAtomically(
        prescription: Prescription,
        medicines: List<Medicine>,
        actorName: String = ""
    ): Pair<Long, List<Long>> {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val rxId = if (prescription.id == 0L) {
                insertPrescriptionInternal(db, prescription).also {
                    if (it <= 0L) error("Failed to save prescription")
                }
            } else {
                val updated = db.update("prescriptions", prescription.toValues(), "id = ?", arrayOf(prescription.id.toString()))
                if (updated <= 0) error("Failed to update prescription ${prescription.id}")
                prescription.id
            }

            val savedMedIds = medicines.map { med ->
                saveMedicineInternal(db, med.copy(sourcePrescriptionId = rxId), actorName, "PRESCRIPTION_APPROVED")
            }
            db.setTransactionSuccessful()
            return rxId to savedMedIds
        } finally {
            db.endTransaction()
        }
    }

    // --- Prescriptions ---
    fun listPrescriptions(): List<Prescription> = readableDatabase.rawQuery(
        "SELECT * FROM prescriptions ORDER BY date_iso DESC, id DESC", null
    ).use { c -> generateSequence { if (c.moveToNext()) c.toPrescription() else null }.toList() }

    fun savePrescription(item: Prescription): Long {
        val db = writableDatabase
        return if (item.id == 0L) {
            insertPrescriptionInternal(db, item)
        } else {
            db.update("prescriptions", item.toValues(), "id = ?", arrayOf(item.id.toString()))
            item.id
        }
    }

    fun deletePrescription(id: Long) {
        writableDatabase.delete("prescriptions", "id = ?", arrayOf(id.toString()))
    }

    // --- Lab Reports ---
    fun listLabReports(): List<LabReport> = readableDatabase.rawQuery(
        "SELECT * FROM lab_reports ORDER BY date_iso DESC, id DESC", null
    ).use { c -> generateSequence { if (c.moveToNext()) c.toLabReport() else null }.toList() }

    fun saveLabReport(item: LabReport): Long {
        val db = writableDatabase
        return if (item.id == 0L) {
            insertLabReportInternal(db, item)
        } else {
            db.update("lab_reports", item.toValues(), "id = ?", arrayOf(item.id.toString()))
            item.id
        }
    }

    fun deleteLabReport(id: Long) {
        writableDatabase.delete("lab_reports", "id = ?", arrayOf(id.toString()))
    }

    // --- Vaccinations ---
    fun listVaccinations(): List<Vaccination> = readableDatabase.rawQuery(
        "SELECT * FROM vaccinations ORDER BY CASE WHEN next_due_date_iso = '' THEN 1 ELSE 0 END, next_due_date_iso ASC, given_date_iso DESC",
        null
    ).use { c -> generateSequence { if (c.moveToNext()) c.toVaccination() else null }.toList() }

    fun saveVaccination(item: Vaccination): Long {
        val db = writableDatabase
        return if (item.id == 0L) {
            insertVaccinationInternal(db, item)
        } else {
            db.update("vaccinations", item.toValues(), "id = ?", arrayOf(item.id.toString()))
            item.id
        }
    }

    fun deleteVaccination(id: Long) {
        writableDatabase.delete("vaccinations", "id = ?", arrayOf(id.toString()))
    }

    // --- Helpers ---
    private fun insertMemberInternal(db: SQLiteDatabase, m: FamilyMember): Long =
        db.insert("family_members", null, m.toValues())

    private fun insertMedicineInternal(db: SQLiteDatabase, m: Medicine): Long =
        db.insert("medicines", null, m.toValues())

    private fun insertPrescriptionInternal(db: SQLiteDatabase, p: Prescription): Long =
        db.insert("prescriptions", null, p.toValues())

    private fun insertLabReportInternal(db: SQLiteDatabase, l: LabReport): Long =
        db.insert("lab_reports", null, l.toValues())

    private fun insertVaccinationInternal(db: SQLiteDatabase, v: Vaccination): Long =
        db.insert("vaccinations", null, v.toValues())

    private fun FamilyMember.toValues() = ContentValues().apply {
        put("name", name.trim())
        put("relationship", relationship.name)
        if (age != null) put("age", age) else putNull("age")
        put("blood_group", bloodGroup.label)
        put("allergies", allergies.trim())
        put("chronic_conditions", chronicConditions.trim())
        put("primary_doctor", primaryDoctor.trim())
        put("doctor_phone", doctorPhone.trim())
        put("emergency_contact_name", emergencyContactName.trim())
        put("emergency_contact_phone", emergencyContactPhone.trim())
        put("notes", notes.trim())
    }

    private fun Medicine.toValues() = ContentValues().apply {
        put("member_id", memberId)
        put("name", name.trim())
        put("strength", strength.trim())
        put("form", form.trim().ifBlank { "Tablet" })
        put("dose_amount", doseAmount)
        put("unit", unit.trim().ifBlank { "tablets" })
        put("slots_csv", DoseSlot.toCsv(slots.ifEmpty { listOf(DoseSlot.MORNING) }))
        put("instructions", instructions.trim())
        put("stock_count", stockCount.coerceAtLeast(0.0))
        put("refill_threshold", refillThreshold.coerceAtLeast(0.0))
        put("prescribed_by", prescribedBy.trim())
        put("active", if (active) 1 else 0)
        put("notes", notes.trim())
        put("treatment_type", treatmentType.name)
        put("start_date_iso", startDateIso.trim())
        put("productJson", productJson)
        put("symptoms", symptoms)
        put("purpose", purpose)
        put("diagnosis", diagnosis)
        put("origin", origin)
        put("completedOn",completedOn)
        put("archivedOn",archivedOn)
        put("end_date_iso", endDateIso.trim())
        if (sourcePrescriptionId != null) put("source_prescription_id", sourcePrescriptionId) else putNull("source_prescription_id")
    }

    private fun Prescription.toValues() = ContentValues().apply {
        put("member_id", memberId)
        put("doctor_name", doctorName.trim())
        put("clinic_name", clinicName.trim())
        put("date_iso", dateIso.trim())
        put("diagnosis", diagnosis.trim())
        put("notes", notes.trim())
        put("attachment_path", attachmentPath)
        put("attachment_name", attachmentName)
        put("doctor_reg_no", doctorRegNo.trim())
        put("follow_up_date_iso", followUpDateIso.trim())
        put("ocr_raw_text", ocrRawText)
        put("ocr_confidence_summary", ocrConfidenceSummary)
        put("attachment_paths_csv", attachmentPathsCsv)
    }

    private fun LabReport.toValues() = ContentValues().apply {
        put("member_id", memberId)
        put("test_name", testName.trim())
        put("lab_name", labName.trim())
        put("date_iso", dateIso.trim())
        put("key_findings", keyFindings.trim())
        put("attachment_path", attachmentPath)
        put("attachment_name", attachmentName)
    }

    private fun Vaccination.toValues() = ContentValues().apply {
        put("member_id", memberId)
        put("vaccine_name", vaccineName.trim())
        put("dose_label", doseLabel.trim().ifBlank { "Dose 1" })
        put("given_date_iso", givenDateIso.trim())
        put("next_due_date_iso", nextDueDateIso.trim())
        put("facility", facility.trim())
        put("notes", notes.trim())
    }

    private fun Cursor.toMember() = FamilyMember(
        id = getLong(getColumnIndexOrThrow("id")),
        name = getString(getColumnIndexOrThrow("name")),
        relationship = Relationship.fromStored(getString(getColumnIndexOrThrow("relationship"))),
        age = getColumnIndexOrThrow("age").let { if (isNull(it)) null else getInt(it) },
        bloodGroup = BloodGroup.fromStored(getString(getColumnIndexOrThrow("blood_group"))),
        allergies = getString(getColumnIndexOrThrow("allergies")),
        chronicConditions = getString(getColumnIndexOrThrow("chronic_conditions")),
        primaryDoctor = getString(getColumnIndexOrThrow("primary_doctor")),
        doctorPhone = getString(getColumnIndexOrThrow("doctor_phone")),
        emergencyContactName = getString(getColumnIndexOrThrow("emergency_contact_name")),
        emergencyContactPhone = getString(getColumnIndexOrThrow("emergency_contact_phone")),
        notes = getString(getColumnIndexOrThrow("notes"))
    )

    private fun Cursor.optString(col: String): String {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getString(idx) else ""
    }

    private fun Cursor.optLongOrNull(col: String): Long? {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else null
    }

    private fun Cursor.toMedicine() = Medicine(
        id = getLong(getColumnIndexOrThrow("id")),
        memberId = getLong(getColumnIndexOrThrow("member_id")),
        name = getString(getColumnIndexOrThrow("name")),
        strength = getString(getColumnIndexOrThrow("strength")),
        form = getString(getColumnIndexOrThrow("form")),
        doseAmount = getDouble(getColumnIndexOrThrow("dose_amount")),
        unit = getString(getColumnIndexOrThrow("unit")),
        slots = DoseSlot.parseList(getString(getColumnIndexOrThrow("slots_csv"))),
        instructions = getString(getColumnIndexOrThrow("instructions")),
        stockCount = getDouble(getColumnIndexOrThrow("stock_count")),
        refillThreshold = getDouble(getColumnIndexOrThrow("refill_threshold")),
        prescribedBy = getString(getColumnIndexOrThrow("prescribed_by")),
        active = getInt(getColumnIndexOrThrow("active")) == 1,
        notes = getString(getColumnIndexOrThrow("notes")),
        treatmentType = runCatching { TreatmentType.valueOf(optString("treatment_type")) }.getOrDefault(TreatmentType.REGULAR),
        startDateIso = optString("start_date_iso"),
        endDateIso = optString("end_date_iso"),
        productJson = optString("productJson"),
        symptoms = optString("symptoms"),
        purpose = optString("purpose"),
        diagnosis = optString("diagnosis"),
        origin = optString("origin"),
        completedOn = optString("completedOn"),
        archivedOn = optString("archivedOn"),
        sourcePrescriptionId = optLongOrNull("source_prescription_id")
    )

    private fun insertCaregiverInternal(db: SQLiteDatabase, c: Caregiver): Long =
        db.insert("caregivers", null, c.toValues())

    private fun Caregiver.toValues() = ContentValues().apply {
        put("name", name.trim())
        put("role", role.name)
        put("phone", phone.trim())
        put("email", email.trim())
        put("assigned_member_ids_csv", assignedMemberIds.sorted().joinToString(","))
        put("active", if (active) 1 else 0)
    }

    private fun Cursor.toCaregiver(): Caregiver {
        val csv = getString(getColumnIndexOrThrow("assigned_member_ids_csv"))
        val assigned = csv.split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
        return Caregiver(
            id = getLong(getColumnIndexOrThrow("id")),
            name = getString(getColumnIndexOrThrow("name")),
            role = CaregiverRole.fromStored(getString(getColumnIndexOrThrow("role"))),
            phone = getString(getColumnIndexOrThrow("phone")),
            email = getString(getColumnIndexOrThrow("email")),
            assignedMemberIds = assigned,
            active = getInt(getColumnIndexOrThrow("active")) == 1
        )
    }

    private fun Cursor.toDoseLog() = DoseLog(
        id = getLong(getColumnIndexOrThrow("id")),
        medicineId = getLong(getColumnIndexOrThrow("medicine_id")),
        memberId = getLong(getColumnIndexOrThrow("member_id")),
        dateIso = getString(getColumnIndexOrThrow("date_iso")),
        slot = DoseSlot.parseList(getString(getColumnIndexOrThrow("slot"))).firstOrNull() ?: DoseSlot.MORNING,
        doseAmount = getDouble(getColumnIndexOrThrow("dose_amount")),
        takenAtEpochMs = getLong(getColumnIndexOrThrow("taken_at_ms")),
        deducted = getColumnIndexOrThrow("deducted").let { if (isNull(it)) null else getDouble(it) },
        takenByName = getColumnIndex("taken_by_name").let { if (it >= 0 && !isNull(it)) getString(it) else "" }
    )

    private fun Cursor.toPrescription() = Prescription(
        id = getLong(getColumnIndexOrThrow("id")),
        memberId = getLong(getColumnIndexOrThrow("member_id")),
        doctorName = getString(getColumnIndexOrThrow("doctor_name")),
        clinicName = getString(getColumnIndexOrThrow("clinic_name")),
        dateIso = getString(getColumnIndexOrThrow("date_iso")),
        diagnosis = getString(getColumnIndexOrThrow("diagnosis")),
        notes = getString(getColumnIndexOrThrow("notes")),
        attachmentPath = getString(getColumnIndexOrThrow("attachment_path")),
        attachmentName = getString(getColumnIndexOrThrow("attachment_name")),
        doctorRegNo = optString("doctor_reg_no"),
        followUpDateIso = optString("follow_up_date_iso"),
        ocrRawText = optString("ocr_raw_text"),
        ocrConfidenceSummary = optString("ocr_confidence_summary"),
        attachmentPathsCsv = optString("attachment_paths_csv")
    )

    private fun Cursor.toLabReport() = LabReport(
        id = getLong(getColumnIndexOrThrow("id")),
        memberId = getLong(getColumnIndexOrThrow("member_id")),
        testName = getString(getColumnIndexOrThrow("test_name")),
        labName = getString(getColumnIndexOrThrow("lab_name")),
        dateIso = getString(getColumnIndexOrThrow("date_iso")),
        keyFindings = getString(getColumnIndexOrThrow("key_findings")),
        attachmentPath = getString(getColumnIndexOrThrow("attachment_path")),
        attachmentName = getString(getColumnIndexOrThrow("attachment_name"))
    )

    private fun Cursor.toVaccination() = Vaccination(
        id = getLong(getColumnIndexOrThrow("id")),
        memberId = getLong(getColumnIndexOrThrow("member_id")),
        vaccineName = getString(getColumnIndexOrThrow("vaccine_name")),
        doseLabel = getString(getColumnIndexOrThrow("dose_label")),
        givenDateIso = getString(getColumnIndexOrThrow("given_date_iso")),
        nextDueDateIso = getString(getColumnIndexOrThrow("next_due_date_iso")),
        facility = getString(getColumnIndexOrThrow("facility")),
        notes = getString(getColumnIndexOrThrow("notes"))
    )

    companion object {
        private const val DB_NAME = "medkeep.db"
        private const val DB_VERSION = 6
    }
}
