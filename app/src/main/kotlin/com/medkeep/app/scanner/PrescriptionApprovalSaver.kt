package com.medkeep.app.scanner

import android.content.Context
import com.medkeep.app.data.MedKeepRepository
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.data.local.MedicineEntity
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.MedicineStatus
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.TreatmentType
import com.medkeep.app.notifications.MedicineAlarmScheduler
import com.medkeep.app.notifications.ReminderScheduler
import java.time.LocalDate
import java.util.UUID

data class ApprovedScanArtifacts(
    val prescription: Prescription,
    val medicinesToSave: List<Medicine>
)

data class ApprovalSaveResult(
    val prescriptionId: Long,
    val savedMedicinesCount: Int,
    val scheduledRemindersCount: Int
)

/**
 * Converts a user-approved [ExtractedPrescriptionDraft] into persisted [Prescription]
 * and [Medicine] records using the existing [MedKeepRepository] and alarm schedulers.
 */
object PrescriptionApprovalSaver {

    fun buildApprovedArtifacts(
        memberId: Long,
        pages: List<ScannedSourcePage>,
        draft: ExtractedPrescriptionDraft,
        createMedicines: Boolean,
        todayIso: String = LocalDate.now().toString()
    ): ApprovedScanArtifacts {
        val primaryPage = pages.firstOrNull()
        val allPaths = pages.map { it.localFilePath }.filter { it.isNotBlank() }
        val rxDate = draft.prescriptionDateIso.value.trim().ifBlank { todayIso }
        val doctor = draft.doctorName.value.trim()

        val notesParts = buildList {
            if (draft.additionalInstructions.value.isNotBlank()) add(draft.additionalInstructions.value.trim())
            if (draft.patientName.value.isNotBlank()) add("Rx Patient: ${draft.patientName.value.trim()}")
        }

        val prescription = Prescription(
            id = 0L,
            memberId = memberId,
            doctorName = doctor,
            clinicName = draft.clinicName.value.trim(),
            dateIso = rxDate,
            diagnosis = draft.diagnosis.value.trim(),
            notes = notesParts.joinToString("\n"),
            attachmentPath = primaryPage?.localFilePath.orEmpty(),
            attachmentName = primaryPage?.displayName.orEmpty(),
            doctorRegNo = draft.doctorRegNo.value.trim(),
            followUpDateIso = draft.followUpDateIso.value.trim(),
            ocrRawText = draft.rawOcrText,
            ocrConfidenceSummary = draft.overallConfidence.name,
            attachmentPathsCsv = allPaths.joinToString("|")
        )

        if (!createMedicines) {
            return ApprovedScanArtifacts(prescription = prescription, medicinesToSave = emptyList())
        }

        val meds = draft.medicines
            .filter { it.included && it.name.value.isNotBlank() }
            .map { medDraft ->
                val existing = if (medDraft.duplicateResolution == DuplicateResolution.UPDATE_EXISTING) {
                    medDraft.duplicateMatch?.existingMedicine
                } else {
                    null
                }
                val parsedDose = medDraft.doseAmount.value.toDoubleOrNull()?.takeIf { it > 0.0 }
                    ?: existing?.doseAmount
                    ?: 1.0
                val parsedQty = if (existing != null) {
                    medDraft.quantity.value.toDoubleOrNull()?.takeIf { it > 0.0 } ?: existing.stockCount
                } else {
                    medDraft.quantity.value.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                }
                val resolvedSlots = medDraft.timeSlots.value.ifEmpty {
                    existing?.slots ?: listOf(DoseSlot.AS_NEEDED)
                }
                val resolvedForm = medDraft.form.value.trim().ifBlank { existing?.form ?: "Tablet" }
                val resolvedUnit = medDraft.doseUnit.value.trim().ifBlank { existing?.unit ?: "tablets" }
                val resolvedFood = medDraft.foodInstruction.value.trim().ifBlank { existing?.instructions.orEmpty() }
                val resolvedStart = medDraft.startDateIso.value.trim().ifBlank { rxDate }
                val resolvedEnd = medDraft.endDateIso.value.trim()
                val resolvedType = when {
                    medDraft.treatmentType != TreatmentType.REGULAR -> medDraft.treatmentType
                    resolvedEnd.isNotBlank() -> TreatmentType.TEMPORARY
                    else -> TreatmentType.REGULAR
                }

                (existing ?: Medicine(memberId=memberId,name="")).copy(
                    origin = "Prescribed",
                    productJson = medDraft.productJson.ifBlank { existing?.productJson.orEmpty() },
                    diagnosis = draft.diagnosis.value.trim().ifBlank { existing?.diagnosis.orEmpty() },
                    id = existing?.id ?: 0L,
                    memberId = memberId,
                    name = medDraft.name.value.trim(),
                    strength = medDraft.strength.value.trim().ifBlank { existing?.strength.orEmpty() },
                    form = resolvedForm,
                    doseAmount = parsedDose,
                    unit = resolvedUnit,
                    slots = resolvedSlots,
                    instructions = resolvedFood,
                    stockCount = parsedQty,
                    refillThreshold = existing?.refillThreshold ?: 0.0,
                    prescribedBy = doctor.ifBlank { existing?.prescribedBy.orEmpty() },
                    active = true,
                    notes = medDraft.additionalInstructions.value.trim().ifBlank { existing?.notes.orEmpty() },
                    treatmentType = resolvedType,
                    startDateIso = resolvedStart,
                    endDateIso = resolvedEnd,
                    sourcePrescriptionId = null // populated after prescription is saved
                )
            }

        return ApprovedScanArtifacts(prescription = prescription, medicinesToSave = meds)
    }

    suspend fun commitApprovedScan(
        context: Context,
        repo: MedKeepRepository,
        member: FamilyMember,
        pages: List<ScannedSourcePage>,
        draft: ExtractedPrescriptionDraft,
        createMedicinesAndReminders: Boolean,
        actorName: String = ""
    ): ApprovalSaveResult {
        val todayIso = LocalDate.now().toString()
        val artifacts = buildApprovedArtifacts(
            memberId = member.id,
            pages = pages,
            draft = draft,
            createMedicines = createMedicinesAndReminders,
            todayIso = todayIso
        )

        if (!createMedicinesAndReminders || artifacts.medicinesToSave.isEmpty()) {
            val savedRxId = repo.savePrescription(artifacts.prescription)
            return ApprovalSaveResult(
                prescriptionId = savedRxId,
                savedMedicinesCount = 0,
                scheduledRemindersCount = 0
            )
        }

        val (savedRxId, savedMedIds) = repo.savePrescriptionAndMedicinesAtomically(
            prescription = artifacts.prescription,
            medicines = artifacts.medicinesToSave,
            actorName = actorName
        )

        val roomDb = MedKeepRoomDatabase.getInstance(context)
        val nowMs = System.currentTimeMillis()
        val roomEntities = mutableListOf<MedicineEntity>()
        var reminderCount = 0

        artifacts.medicinesToSave.forEachIndexed { index, med ->
            val savedMedId = savedMedIds[index]
            val withRxRef = med.copy(id = savedMedId, sourcePrescriptionId = savedRxId)
            val hasScheduledSlots = withRxRef.active && withRxRef.slots.any { it != DoseSlot.AS_NEEDED }
            if (hasScheduledSlots) {
                roomEntities += MedicineEntity(
                    id = "rx_med_$savedMedId",
                    familyId = "local",
                    patientId = "local_member_${member.id}",
                    name = withRxRef.name,
                    strength = withRxRef.strength,
                    form = withRxRef.form,
                    doseAmount = withRxRef.doseAmount,
                    unit = withRxRef.unit,
                    slotsCsv = DoseSlot.toCsv(withRxRef.slots),
                    instructions = withRxRef.instructions,
                    prescribedBy = withRxRef.prescribedBy,
                    treatmentType = withRxRef.treatmentType,
                    status = MedicineStatus.ACTIVE,
                    startDateIso = withRxRef.startDateIso.ifBlank { todayIso },
                    endDateIso = withRxRef.endDateIso.ifBlank { null },
                    stockCount = withRxRef.stockCount,
                    refillThreshold = withRxRef.refillThreshold,
                    reminderEnabled = true,
                    notes = withRxRef.notes,
                    updatedAtMs = nowMs
                )
                reminderCount += withRxRef.slots.count { it != DoseSlot.AS_NEEDED }
            }
        }

        // Persist Room medicine entities BEFORE scheduling alarms; never swallow DB errors silently.
        if (roomEntities.isNotEmpty()) {
            roomDb.medKeepDao().upsertMedicines(roomEntities)
            roomEntities.forEach { MedicineAlarmScheduler.scheduleForMedicine(context, it) }
            ReminderScheduler.scheduleAll(context)
        }

        return ApprovalSaveResult(
            prescriptionId = savedRxId,
            savedMedicinesCount = savedMedIds.size,
            scheduledRemindersCount = reminderCount
        )
    }
}
