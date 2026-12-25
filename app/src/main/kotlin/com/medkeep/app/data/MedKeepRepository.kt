package com.medkeep.app.data

import android.content.Context
import com.medkeep.app.model.Caregiver
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.StockTransaction
import com.medkeep.app.model.Vaccination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class MedKeepSnapshot(
    val members: List<FamilyMember> = emptyList(),
    val caregivers: List<Caregiver> = emptyList(),
    val medicines: List<Medicine> = emptyList(),
    val todayLogs: List<DoseLog> = emptyList(),
    val recentLogs: List<DoseLog> = emptyList(),
    val allLogs: List<DoseLog> = emptyList(),
    val stockTransactions: List<StockTransaction> = emptyList(),
    val prescriptions: List<Prescription> = emptyList(),
    val labReports: List<LabReport> = emptyList(),
    val vaccinations: List<Vaccination> = emptyList(),
    val todayIso: String = LocalDate.now().toString(),
    val loaded: Boolean = false
)

class MedKeepRepository(context: Context) {

    private val db = MedKeepDatabase(context.applicationContext)
    private val _snapshot = MutableStateFlow(MedKeepSnapshot())
    val snapshot: StateFlow<MedKeepSnapshot> = _snapshot.asStateFlow()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        val todayIso = today.toString()
        val weekStartIso = today.minusDays(6).toString()
        _snapshot.value = MedKeepSnapshot(
            members = db.listMembers(),
            caregivers = db.listCaregivers(),
            medicines = db.listMedicines(),
            todayLogs = db.listDoseLogsForDate(todayIso),
            recentLogs = db.listDoseLogsSince(weekStartIso),
            allLogs = db.listAllDoseLogs(),
            stockTransactions = db.listStockTransactions(),
            prescriptions = db.listPrescriptions(),
            labReports = db.listLabReports(),
            vaccinations = db.listVaccinations(),
            todayIso = todayIso,
            loaded = true
        )
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        MedKeepBackup.encodeToJson(db.exportBackup())
    }

    suspend fun restoreBackupJson(raw: String): Int {
        val payload = withContext(Dispatchers.IO) {
            val decoded = MedKeepBackup.decodeFromJson(raw)
            db.restoreFromBackup(decoded)
            decoded.members.size
        }
        refresh()
        return payload
    }

    suspend fun saveMember(member: FamilyMember): Long {
        val id = withContext(Dispatchers.IO) { db.saveMember(member) }
        refresh()
        return id
    }

    suspend fun deleteMember(memberId: Long) {
        withContext(Dispatchers.IO) { db.deleteMember(memberId) }
        refresh()
    }

    suspend fun saveMedicine(medicine: Medicine, actorName: String = "", stockReason: String? = null): Long {
        val id = withContext(Dispatchers.IO) { db.saveMedicine(medicine, actorName, stockReason) }
        refresh()
        return id
    }

    suspend fun deleteMedicine(medicineId: Long) {
        withContext(Dispatchers.IO) { db.deleteMedicine(medicineId) }
        refresh()
    }

    suspend fun refillMedicine(medicineId: Long, addedAmount: Double, actorName: String = "") {
        withContext(Dispatchers.IO) { db.refillMedicine(medicineId, addedAmount, actorName, "REFILL") }
        refresh()
    }

    suspend fun adjustMedicineStock(medicineId: Long, newStockCount: Double, reason: String, actorName: String = "") {
        withContext(Dispatchers.IO) { db.adjustMedicineStock(medicineId, newStockCount, reason, actorName) }
        refresh()
    }

    suspend fun listStockTransactions(memberId: Long? = null, medicineId: Long? = null): List<StockTransaction> =
        withContext(Dispatchers.IO) { db.listStockTransactions(memberId, medicineId) }

    suspend fun saveCaregiver(caregiver: Caregiver): Long {
        val id = withContext(Dispatchers.IO) { db.saveCaregiver(caregiver) }
        refresh()
        return id
    }

    suspend fun deleteCaregiver(caregiverId: Long) {
        withContext(Dispatchers.IO) { db.deleteCaregiver(caregiverId) }
        refresh()
    }

    suspend fun takeDose(medicine: Medicine, slot: DoseSlot, takenByName: String = ""): Boolean {
        val todayIso = LocalDate.now().toString()
        val recorded = withContext(Dispatchers.IO) { db.markDoseTaken(medicine, todayIso, slot, takenByName) }
        refresh()
        return recorded
    }

    suspend fun undoDose(log: DoseLog, actorName: String = ""): Boolean {
        val removed = withContext(Dispatchers.IO) { db.undoDoseLog(log, actorName) }
        refresh()
        return removed
    }

    suspend fun savePrescription(item: Prescription): Long {
        val id = withContext(Dispatchers.IO) { db.savePrescription(item) }
        refresh()
        return id
    }

    suspend fun savePrescriptionAndMedicinesAtomically(
        prescription: Prescription,
        medicines: List<Medicine>,
        actorName: String = ""
    ): Pair<Long, List<Long>> {
        val res = withContext(Dispatchers.IO) {
            db.savePrescriptionAndMedicinesAtomically(prescription, medicines, actorName)
        }
        refresh()
        return res
    }

    suspend fun deletePrescription(item: Prescription) {
        withContext(Dispatchers.IO) {
            DocumentStorage.deleteIfExists(item.attachmentPath)
            db.deletePrescription(item.id)
        }
        refresh()
    }

    suspend fun saveLabReport(item: LabReport): Long {
        val id = withContext(Dispatchers.IO) { db.saveLabReport(item) }
        refresh()
        return id
    }

    suspend fun deleteLabReport(item: LabReport) {
        withContext(Dispatchers.IO) {
            DocumentStorage.deleteIfExists(item.attachmentPath)
            db.deleteLabReport(item.id)
        }
        refresh()
    }

    suspend fun saveVaccination(item: Vaccination): Long {
        val id = withContext(Dispatchers.IO) { db.saveVaccination(item) }
        refresh()
        return id
    }

    suspend fun deleteVaccination(id: Long) {
        withContext(Dispatchers.IO) { db.deleteVaccination(id) }
        refresh()
    }
}
