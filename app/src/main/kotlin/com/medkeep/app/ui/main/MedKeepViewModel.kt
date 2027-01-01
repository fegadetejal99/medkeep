package com.medkeep.app.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.medkeep.app.data.MedKeepRepository
import com.medkeep.app.data.MedKeepSnapshot
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.AppTab
import com.medkeep.app.model.Caregiver
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.RecordFilter
import com.medkeep.app.model.StockTransaction
import com.medkeep.app.model.Vaccination
import com.medkeep.app.data.ReminderSettingsStore
import com.medkeep.app.notifications.DoseConfirmationEvents
import com.medkeep.app.notifications.DoseConfirmationManager
import com.medkeep.app.notifications.MedicineAlarmScheduler
import com.medkeep.app.notifications.MedicineNotificationHelper
import com.medkeep.app.notifications.ReminderScheduler
import com.medkeep.app.notifications.SnoozeStateStore
import com.medkeep.app.scanner.ExtractedPrescriptionDraft
import com.medkeep.app.scanner.PrescriptionApprovalSaver
import com.medkeep.app.scanner.ScannedSourcePage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MedKeepUiState(
    val snapshot: MedKeepSnapshot = MedKeepSnapshot(),
    val selectedMemberId: Long? = null,
    val activeCaregiverId: Long? = null,
    val selectedTab: AppTab = AppTab.TODAY,
    val recordFilter: RecordFilter = RecordFilter.PRESCRIPTIONS,
    val toastMessage: String? = null
) {
    val activeCaregiver: Caregiver?
        get() = snapshot.caregivers.firstOrNull { it.id == activeCaregiverId } ?: snapshot.caregivers.firstOrNull()

    val visibleMembers: List<FamilyMember>
        get() = MedKeepRules.visibleMembersFor(activeCaregiver, snapshot.members)

    val activeMember: FamilyMember?
        get() {
            val pool = visibleMembers
            return pool.firstOrNull { it.id == selectedMemberId } ?: pool.firstOrNull()
        }

    val memberMedicines: List<Medicine>
        get() {
            val id = activeMember?.id ?: return emptyList()
            return snapshot.medicines.filter { it.memberId == id }
        }

    val memberTodayLogs: List<DoseLog>
        get() {
            val id = activeMember?.id ?: return emptyList()
            return snapshot.todayLogs.filter { it.memberId == id }
        }

    val memberRecentLogs: List<DoseLog>
        get() {
            val id = activeMember?.id ?: return emptyList()
            return snapshot.recentLogs.filter { it.memberId == id }
        }

    val memberAllLogs: List<DoseLog>
        get() {
            val id = activeMember?.id ?: return emptyList()
            return snapshot.allLogs.filter { it.memberId == id }
        }

    val memberStockTransactions: List<StockTransaction>
        get() {
            val id = activeMember?.id ?: return emptyList()
            return snapshot.stockTransactions.filter { it.memberId == id }
        }

    val memberPrescriptions: List<Prescription>
        get() {
            val id = activeMember?.id ?: return emptyList()
            return snapshot.prescriptions.filter { it.memberId == id }
        }

    val memberLabReports: List<LabReport>
        get() {
            val id = activeMember?.id ?: return emptyList()
            return snapshot.labReports.filter { it.memberId == id }
        }

    val memberVaccinations: List<Vaccination>
        get() {
            val id = activeMember?.id ?: return emptyList()
            return snapshot.vaccinations.filter { it.memberId == id }
        }
}

class MedKeepViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = MedKeepRepository(application)
    private val selectedMemberId = MutableStateFlow<Long?>(null)
    private val activeCaregiverId = MutableStateFlow<Long?>(null)
    private val selectedTab = MutableStateFlow(AppTab.TODAY)
    private val recordFilter = MutableStateFlow(RecordFilter.PRESCRIPTIONS)
    private val toastMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<MedKeepUiState> = combine(
        combine(repo.snapshot, selectedMemberId, activeCaregiverId) { s, mid, cid -> Triple(s, mid, cid) },
        combine(selectedTab, recordFilter, toastMessage) { t, rf, msg -> Triple(t, rf, msg) }
    ) { (snapshot, memberId, cgId), (tab, recFilter, toast) ->
        val resolvedCg = snapshot.caregivers.firstOrNull { it.id == cgId } ?: snapshot.caregivers.firstOrNull()
        val visible = MedKeepRules.visibleMembersFor(resolvedCg, snapshot.members)
        val resolvedMemberId = when {
            visible.isEmpty() -> null
            memberId != null && visible.any { it.id == memberId } -> memberId
            else -> visible.first().id
        }
        MedKeepUiState(
            snapshot = snapshot,
            selectedMemberId = resolvedMemberId,
            activeCaregiverId = resolvedCg?.id,
            selectedTab = tab,
            recordFilter = recFilter,
            toastMessage = toast
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MedKeepUiState())

    init {
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(30_000)
                if (uiState.value.snapshot.todayIso != java.time.LocalDate.now().toString()) repo.refresh()
            }
        }
        viewModelScope.launch {
            repo.refresh()
            uiState.value.activeCaregiver?.let {
                ReminderSettingsStore.setActiveCaregiverLabel(getApplication(), it.name)
            }
        }
        viewModelScope.launch {
            DoseConfirmationEvents.refreshed.collect {
                repo.refresh()
            }
        }
    }

    fun refreshData() = viewModelScope.launch {
        repo.refresh()
    }

    fun selectMember(memberId: Long) {
        selectedMemberId.value = memberId
    }

    fun selectCaregiver(caregiverId: Long) {
        activeCaregiverId.value = caregiverId
        val cg = uiState.value.snapshot.caregivers.firstOrNull { it.id == caregiverId }
        if (cg != null) {
            ReminderSettingsStore.setActiveCaregiverLabel(getApplication(), cg.name)
            toastMessage.value = "Logging as ${cg.name}"
        }
    }

    fun saveCaregiver(caregiver: Caregiver) = viewModelScope.launch {
        val id = repo.saveCaregiver(caregiver)
        if (activeCaregiverId.value == null || activeCaregiverId.value == id) {
            activeCaregiverId.value = id
            ReminderSettingsStore.setActiveCaregiverLabel(getApplication(), caregiver.name)
        }
        toastMessage.value = if (caregiver.id == 0L) "Added caregiver ${caregiver.name}" else "Updated ${caregiver.name}"
    }

    fun deleteCaregiver(caregiver: Caregiver) = viewModelScope.launch {
        repo.deleteCaregiver(caregiver.id)
        if (activeCaregiverId.value == caregiver.id) activeCaregiverId.value = null
        toastMessage.value = "Removed ${caregiver.name}"
    }

    fun selectTab(tab: AppTab) {
        selectedTab.value = tab
    }

    fun selectRecordFilter(filter: RecordFilter) {
        recordFilter.value = filter
    }

    fun showToast(message: String) {
        toastMessage.value = message
    }

    fun clearToast() {
        toastMessage.value = null
    }

    fun saveMember(member: FamilyMember) = viewModelScope.launch {
        val id = repo.saveMember(member)
        selectedMemberId.value = id
        toastMessage.value = if (member.id == 0L) "Added ${member.name}" else "Updated ${member.name}"
    }

    fun deleteMember(member: FamilyMember) = viewModelScope.launch {
        repo.deleteMember(member.id)
        if (selectedMemberId.value == member.id) selectedMemberId.value = null
        toastMessage.value = "Removed ${member.name}"
    }

    fun saveMedicine(medicine: Medicine) = viewModelScope.launch {
        val savedId = repo.saveMedicine(medicine)
        if (!medicine.current()) {
            MedicineAlarmScheduler.cancelForMedicine(getApplication(), "rx_med_$savedId")
            MedicineAlarmScheduler.cancelForMedicine(getApplication(), savedId.toString())
            for (slot in DoseSlot.entries) {
                for (key in listOf(savedId.toString(),"rx_med_$savedId")) {
                    MedicineNotificationHelper.cancelDoseNotification(getApplication(),key,slot)
                    SnoozeStateStore.clearSnooze(getApplication(),key,uiState.value.snapshot.todayIso,slot)
                }
                MedicineNotificationHelper.refreshExistingSummary(getApplication(),medicine.memberId,slot,uiState.value.snapshot.todayIso)
            }
        }
        ReminderScheduler.scheduleAll(getApplication())
        toastMessage.value = if (medicine.archivedOn.isNotBlank()) "Archived ${medicine.name}" else if (medicine.id == 0L) "Added ${medicine.name}" else "Updated ${medicine.name}"
    }

    fun deleteMedicine(medicine: Medicine) = viewModelScope.launch {
        repo.deleteMedicine(medicine.id)
        MedicineAlarmScheduler.cancelForMedicine(getApplication(), "rx_med_${medicine.id}")
        MedicineAlarmScheduler.cancelForMedicine(getApplication(), medicine.id.toString())
        ReminderScheduler.scheduleAll(getApplication())
        toastMessage.value = "Removed ${medicine.name}"
    }

    fun refillMedicine(medicine: Medicine, added: Double) = viewModelScope.launch {
        val actor = uiState.value.activeCaregiver?.name ?: ""
        repo.refillMedicine(medicine.id, added, actor)
        toastMessage.value = "Refilled ${medicine.name}"
    }

    fun takeDose(medicine: Medicine, slot: DoseSlot) = viewModelScope.launch {
        val activeCg = uiState.value.activeCaregiver
        val allowed = MedKeepRules.visibleMembersFor(activeCg, uiState.value.snapshot.members).any { it.id == medicine.memberId }
        if (!allowed) {
            toastMessage.value = "Caregiver is not assigned to this family member."
            return@launch
        }
        val actor = activeCg?.name ?: ""
        val todayIso = uiState.value.snapshot.todayIso
        val outcome = DoseConfirmationManager.confirmDoseFromNotification(
            context = getApplication(),
            rawMedicineId = medicine.id.toString(),
            slot = slot,
            dateIso = todayIso,
            explicitCaregiver = actor,
            defaultCaregiverFallback = ""
        )
        repo.refresh()
        if (outcome.alreadyRecorded) {
            toastMessage.value = "Already recorded ${medicine.name} (${slot.label})"
            return@launch
        }

        if (!outcome.recorded) {
            toastMessage.value = "Dose unavailable. Review the current schedule."
            return@launch
        }
        val remaining = (medicine.stockCount - medicine.doseAmount).coerceAtLeast(0.0)
        val by = if (outcome.caregiverLabel.isNotBlank()) " by ${outcome.caregiverLabel}" else ""
        if (medicine.refillThreshold > 0.0 && remaining <= medicine.refillThreshold) {
            val qtyText = MedKeepRules.formatAmount(remaining)
            ReminderScheduler.postNotification(
                context = getApplication(),
                notificationId = (7000 + (medicine.id % 900)).toInt(),
                title = "Refill Reminder: ${medicine.name}",
                message = "$qtyText ${medicine.unit} remaining — refill pending."
            )
            toastMessage.value = "Logged ${medicine.name} ($qtyText left — refill reminder sent)"
        } else {
            toastMessage.value = "Logged ${medicine.name} (${slot.label})$by"
        }
    }

    fun snoozeDose(medicine: Medicine, slot: DoseSlot, customMinutes: Int? = null) = viewModelScope.launch {
        val todayIso = uiState.value.snapshot.todayIso
        DoseConfirmationManager.snoozeDose(
            context = getApplication(),
            rawMedicineId = medicine.id.toString(),
            slot = slot,
            dateIso = todayIso,
            customMinutes = customMinutes
        )
        val mins = customMinutes ?: ReminderSettingsStore.load(getApplication()).snoozeMinutes
        toastMessage.value = "Snoozed ${medicine.name} for $mins min"
    }

    fun undoDose(log: DoseLog, medName: String) = viewModelScope.launch {
        val actor = uiState.value.activeCaregiver?.name ?: ""
        repo.undoDose(log, actor)
        MedicineNotificationHelper.refreshLocalGroupedNotificationsForMember(
            context = getApplication(),
            memberId = log.memberId,
            slot = log.slot,
            dateIso = log.dateIso
        )
        toastMessage.value = "Undid $medName dose"
    }

    fun savePrescription(item: Prescription) = viewModelScope.launch {
        repo.savePrescription(item)
        com.medkeep.app.notifications.SmartEventReminderScheduler.scheduleForPrescription(getApplication(), item)
        toastMessage.value = if (item.followUpDateIso.isNotBlank()) "Saved prescription & follow-up alert" else "Saved prescription"
    }

    fun savePrescriptionWithMedicines(item: Prescription, linkedMedicines: List<Medicine>) = viewModelScope.launch {
        repo.savePrescriptionAndMedicinesAtomically(
            prescription = item,
            medicines = linkedMedicines,
            actorName = uiState.value.activeCaregiver?.name.orEmpty()
        )
        com.medkeep.app.notifications.SmartEventReminderScheduler.scheduleForPrescription(getApplication(), item)
        toastMessage.value = "Saved prescription & ${linkedMedicines.size} medicine(s)"
    }

    fun deletePrescription(item: Prescription) = viewModelScope.launch {
        repo.deletePrescription(item)
        toastMessage.value = "Deleted prescription"
    }

    fun saveLabReport(item: LabReport) = viewModelScope.launch {
        repo.saveLabReport(item)
        toastMessage.value = "Saved lab report"
    }

    fun deleteLabReport(item: LabReport) = viewModelScope.launch {
        repo.deleteLabReport(item)
        toastMessage.value = "Deleted lab report"
    }

    fun saveVaccination(item: Vaccination) = viewModelScope.launch {
        repo.saveVaccination(item)
        com.medkeep.app.notifications.SmartEventReminderScheduler.scheduleForVaccination(getApplication(), item)
        toastMessage.value = if (item.nextDueDateIso.isNotBlank()) "Saved vaccination & due-date alert" else "Saved vaccination"
    }

    fun deleteVaccination(item: Vaccination) = viewModelScope.launch {
        repo.deleteVaccination(item.id)
        toastMessage.value = "Deleted vaccination"
    }

    fun saveScannedPrescription(
        member: FamilyMember,
        pages: List<ScannedSourcePage>,
        draft: ExtractedPrescriptionDraft,
        createMedicinesAndReminders: Boolean
    ) = viewModelScope.launch {
        val actor = uiState.value.activeCaregiver?.name ?: ""
        runCatching {
            PrescriptionApprovalSaver.commitApprovedScan(
                context = getApplication(),
                repo = repo,
                member = member,
                pages = pages,
                draft = draft,
                createMedicinesAndReminders = createMedicinesAndReminders,
                actorName = actor
            )
        }.onSuccess { result ->
            toastMessage.value = if (createMedicinesAndReminders && result.savedMedicinesCount > 0) {
                "Saved prescription + ${result.savedMedicinesCount} medicine(s) (${result.scheduledRemindersCount} reminder slot(s))"
            } else {
                "Saved prescription to ${member.name}'s records"
            }
        }.onFailure { err ->
            toastMessage.value = err.message ?: "Failed to save prescription. Please retry."
        }
    }

    suspend fun exportBackupJson(): String = repo.exportBackupJson()

    fun restoreBackupJson(raw: String) = viewModelScope.launch {
        runCatching { repo.restoreBackupJson(raw) }
            .onSuccess { count ->
                selectedMemberId.value = null
                toastMessage.value = "Restored $count family profile(s)"
            }
            .onFailure { err ->
                toastMessage.value = err.message ?: "Invalid backup file."
            }
    }
}
