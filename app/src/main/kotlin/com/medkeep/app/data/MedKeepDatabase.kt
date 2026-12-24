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
import com.medkeep.app.model.Vaccination
import java.time.LocalDate

class MedKeepDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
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
        seedSampleFamily(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createCaregiversTable(db)
            runCatching {
                db.execSQL("ALTER TABLE dose_logs ADD COLUMN taken_by_name TEXT NOT NULL DEFAULT ''")
            }
            seedDefaultCaregiversIfEmpty(db)
        }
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

    private fun seedDefaultCaregiversIfEmpty(db: SQLiteDatabase) {
        val count = db.rawQuery("SELECT COUNT(*) FROM caregivers", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
        if (count > 0) return
        insertCaregiverInternal(
            db,
            Caregiver(name = "Aarav (Me)", role = CaregiverRole.OWNER)
        )
        insertCaregiverInternal(
            db,
            Caregiver(
                name = "Priya (Sister)",
                role = CaregiverRole.CO_CAREGIVER,
                phone = "+91 98200 77889"
            )
        )
    }

    private fun seedSampleFamily(db: SQLiteDatabase) {
        val today = LocalDate.now()
        val momId = insertMemberInternal(
            db,
            FamilyMember(
                name = "Sunita (Mom)",
                relationship = Relationship.MOTHER,
                age = 62,
                bloodGroup = BloodGroup.B_POS,
                allergies = "Penicillin, Sulfa drugs",
                chronicConditions = "Type 2 Diabetes, Mild Hypertension",
                primaryDoctor = "Meera Kulkarni",
                doctorPhone = "+91 98200 11223",
                emergencyContactName = "Aarav (Son)",
                emergencyContactPhone = "+91 98765 43210",
                notes = "Keep BP log updated before quarterly review."
            )
        )
        val dadId = insertMemberInternal(
            db,
            FamilyMember(
                name = "Rajesh (Dad)",
                relationship = Relationship.FATHER,
                age = 66,
                bloodGroup = BloodGroup.O_POS,
                allergies = "None known",
                chronicConditions = "Cholesterol management",
                primaryDoctor = "Anil Deshmukh",
                doctorPhone = "+91 98200 44556",
                emergencyContactName = "Aarav (Son)",
                emergencyContactPhone = "+91 98765 43210"
            )
        )
        val selfId = insertMemberInternal(
            db,
            FamilyMember(
                name = "Aarav (Me)",
                relationship = Relationship.SELF,
                age = 31,
                bloodGroup = BloodGroup.O_POS,
                allergies = "Dust mites",
                emergencyContactName = "Sunita (Mom)",
                emergencyContactPhone = "+91 98765 11111"
            )
        )

        insertMedicineInternal(
            db,
            Medicine(
                memberId = momId,
                name = "Paracetamol",
                strength = "500 mg",
                form = "Tablet",
                doseAmount = 1.0,
                unit = "tablets",
                slots = listOf(DoseSlot.MORNING, DoseSlot.NIGHT),
                instructions = "After food",
                stockCount = 4.0,
                refillThreshold = 6.0,
                prescribedBy = "Dr. Meera Kulkarni",
                notes = "Low strip - buy refill this week."
            )
        )
        insertMedicineInternal(
            db,
            Medicine(
                memberId = momId,
                name = "Metformin",
                strength = "500 mg",
                form = "Tablet",
                doseAmount = 1.0,
                unit = "tablets",
                slots = listOf(DoseSlot.MORNING, DoseSlot.NIGHT),
                instructions = "With meals",
                stockCount = 24.0,
                refillThreshold = 8.0,
                prescribedBy = "Dr. Meera Kulkarni"
            )
        )
        insertMedicineInternal(
            db,
            Medicine(
                memberId = momId,
                name = "Amlodipine",
                strength = "5 mg",
                form = "Tablet",
                doseAmount = 1.0,
                unit = "tablets",
                slots = listOf(DoseSlot.MORNING),
                instructions = "Before breakfast",
                stockCount = 18.0,
                refillThreshold = 5.0,
                prescribedBy = "Dr. Meera Kulkarni"
            )
        )
        insertMedicineInternal(
            db,
            Medicine(
                memberId = dadId,
                name = "Atorvastatin",
                strength = "10 mg",
                form = "Tablet",
                doseAmount = 1.0,
                unit = "tablets",
                slots = listOf(DoseSlot.NIGHT),
                instructions = "After dinner",
                stockCount = 15.0,
                refillThreshold = 5.0,
                prescribedBy = "Dr. Anil Deshmukh"
            )
        )
        insertMedicineInternal(
            db,
            Medicine(
                memberId = selfId,
                name = "Vitamin D3",
                strength = "60,000 IU",
                form = "Capsule",
                doseAmount = 1.0,
                unit = "capsules",
                slots = listOf(DoseSlot.AS_NEEDED),
                instructions = "Weekly with milk",
                stockCount = 3.0,
                refillThreshold = 2.0
            )
        )

        insertPrescriptionInternal(
            db,
            Prescription(
                memberId = momId,
                doctorName = "Meera Kulkarni",
                clinicName = "City Care Clinic",
                dateIso = today.minusDays(18).toString(),
                diagnosis = "Quarterly Diabetes & BP review",
                notes = "Continue current doses; repeat HbA1c after 3 months."
            )
        )
        insertLabReportInternal(
            db,
            LabReport(
                memberId = momId,
                testName = "HbA1c & Fasting Glucose",
                labName = "HealthLine Diagnostics",
                dateIso = today.minusDays(22).toString(),
                keyFindings = "HbA1c 6.8% | Fasting 118 mg/dL | BP 126/80"
            )
        )
        insertVaccinationInternal(
            db,
            Vaccination(
                memberId = momId,
                vaccineName = "Influenza (Annual Flu)",
                doseLabel = "2026 Shot",
                givenDateIso = today.minusMonths(11).toString(),
                nextDueDateIso = today.plusDays(14).toString(),
                facility = "City Care Clinic",
                notes = "Schedule annual booster soon."
            )
        )
        insertVaccinationInternal(
            db,
            Vaccination(
                memberId = dadId,
                vaccineName = "Pneumococcal",
                doseLabel = "Dose 1",
                givenDateIso = today.minusMonths(6).toString(),
                nextDueDateIso = "",
                facility = "Metro Hospital"
            )
        )
        seedDefaultCaregiversIfEmpty(db)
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

    fun saveMedicine(medicine: Medicine): Long {
        val db = writableDatabase
        return if (medicine.id == 0L) {
            insertMedicineInternal(db, medicine)
        } else {
            db.update("medicines", medicine.toValues(), "id = ?", arrayOf(medicine.id.toString()))
            medicine.id
        }
    }

    fun deleteMedicine(medicineId: Long) {
        writableDatabase.delete("medicines", "id = ?", arrayOf(medicineId.toString()))
    }

    fun refillMedicine(medicineId: Long, addedAmount: Double) {
        if (addedAmount <= 0.0) return
        writableDatabase.execSQL(
            "UPDATE medicines SET stock_count = stock_count + ? WHERE id = ?",
            arrayOf<Any>(addedAmount, medicineId)
        )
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
        caregivers = listCaregivers()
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
                db.insert("family_members", null, m.toValues().apply { put("id", m.id) })
            }
            payload.medicines.forEach { m ->
                db.insert("medicines", null, m.toValues().apply { put("id", m.id) })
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
                }
                db.insert("dose_logs", null, v)
            }
            payload.prescriptions.forEach { p ->
                db.insert("prescriptions", null, p.toValues().apply { if (p.id > 0L) put("id", p.id) })
            }
            payload.labReports.forEach { l ->
                db.insert("lab_reports", null, l.toValues().apply { if (l.id > 0L) put("id", l.id) })
            }
            payload.vaccinations.forEach { v ->
                db.insert("vaccinations", null, v.toValues().apply { if (v.id > 0L) put("id", v.id) })
            }
            payload.caregivers.forEach { c ->
                db.insert("caregivers", null, c.toValues().apply { if (c.id > 0L) put("id", c.id) })
            }
            seedDefaultCaregiversIfEmpty(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun markDoseTaken(medicine: Medicine, dateIso: String, slot: DoseSlot, takenByName: String = "") {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("medicine_id", medicine.id)
                put("member_id", medicine.memberId)
                put("date_iso", dateIso)
                put("slot", slot.name)
                put("dose_amount", medicine.doseAmount)
                put("taken_at_ms", System.currentTimeMillis())
                put("taken_by_name", takenByName.trim())
            }
            db.insert("dose_logs", null, values)
            db.execSQL(
                "UPDATE medicines SET stock_count = MAX(0, stock_count - ?) WHERE id = ?",
                arrayOf<Any>(medicine.doseAmount, medicine.id)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun undoDoseLog(log: DoseLog) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val removed = db.delete("dose_logs", "id = ?", arrayOf(log.id.toString()))
            if (removed > 0) {
                db.execSQL(
                    "UPDATE medicines SET stock_count = stock_count + ? WHERE id = ?",
                    arrayOf<Any>(log.doseAmount, log.medicineId)
                )
            }
            db.setTransactionSuccessful()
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
        put("dose_amount", doseAmount.coerceAtLeast(0.1))
        put("unit", unit.trim().ifBlank { "tablets" })
        put("slots_csv", DoseSlot.toCsv(slots.ifEmpty { listOf(DoseSlot.MORNING) }))
        put("instructions", instructions.trim())
        put("stock_count", stockCount.coerceAtLeast(0.0))
        put("refill_threshold", refillThreshold.coerceAtLeast(0.0))
        put("prescribed_by", prescribedBy.trim())
        put("active", if (active) 1 else 0)
        put("notes", notes.trim())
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
        notes = getString(getColumnIndexOrThrow("notes"))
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
        attachmentName = getString(getColumnIndexOrThrow("attachment_name"))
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
        private const val DB_VERSION = 2
    }
}
