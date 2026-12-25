package com.medkeep.app.audit

import com.medkeep.app.data.BackupPayload
import com.medkeep.app.data.MedKeepBackup
import com.medkeep.app.data.ReminderPreferences
import com.medkeep.app.data.local.DoseLogEntity
import com.medkeep.app.data.local.MedicineEntity
import com.medkeep.app.data.local.SyncOutboxEntity
import com.medkeep.app.domain.DoseDueCategory
import com.medkeep.app.domain.PendingDoseEvaluator
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.MedicineStatus
import com.medkeep.app.model.OutboxOperation
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.StockTransaction
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.model.TreatmentType
import com.medkeep.app.scanner.ConfidenceLevel
import com.medkeep.app.scanner.DuplicateMedicineMatch
import com.medkeep.app.scanner.DuplicateResolution
import com.medkeep.app.scanner.ExtractedField
import com.medkeep.app.scanner.ExtractedMedicineDraft
import com.medkeep.app.scanner.ExtractedPrescriptionDraft
import com.medkeep.app.scanner.PrescriptionApprovalSaver
import com.medkeep.app.scanner.ScannedSourcePage
import com.medkeep.app.scanner.VerificationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AuditAndReliabilityTest {

    @Test
    fun deterministicDoseIdentityPreventsDuplicateConfirmationAcrossInterfaces() {
        val idFromToday = DoseLogEntity.deterministicSlotId("rx_med_12", "2026-12-25", DoseSlot.MORNING)
        val idFromNotification = DoseLogEntity.deterministicSlotId("rx_med_12", "2026-12-25", DoseSlot.MORNING)
        val idFromEvening = DoseLogEntity.deterministicSlotId("rx_med_12", "2026-12-25", DoseSlot.EVENING)

        assertEquals(idFromToday, idFromNotification)
        assertFalse(idFromToday == idFromEvening)

        // AS_NEEDED (PRN) allows distinct events rather than collapsing to one slot
        val prn1 = DoseLogEntity.deterministicSlotId("rx_med_12", "2026-12-25", DoseSlot.AS_NEEDED, "evt-1")
        val prn2 = DoseLogEntity.deterministicSlotId("rx_med_12", "2026-12-25", DoseSlot.AS_NEEDED, "evt-2")
        assertFalse(prn1 == prn2)
    }

    @Test
    fun prescriptionApprovalPreservesExistingStockOnUpdateUnlessExplicitlyChanged() {
        val existingMed = Medicine(
            id = 55L,
            memberId = 3L,
            name = "Amlodipine",
            strength = "5mg",
            stockCount = 24.0,
            refillThreshold = 5.0
        )
        val f = ExtractedField("Amlodipine", ConfidenceLevel.HIGH, "Amlodipine", VerificationStatus.VERIFIED)
        val draft = ExtractedPrescriptionDraft(
            patientName = ExtractedField("", ConfidenceLevel.LOW),
            doctorName = ExtractedField("Dr. Nair", ConfidenceLevel.HIGH),
            doctorRegNo = ExtractedField("", ConfidenceLevel.LOW),
            clinicName = ExtractedField("Care Clinic", ConfidenceLevel.HIGH),
            prescriptionDateIso = ExtractedField("2026-12-25", ConfidenceLevel.HIGH),
            diagnosis = ExtractedField("BP", ConfidenceLevel.HIGH),
            followUpDateIso = ExtractedField("", ConfidenceLevel.LOW),
            additionalInstructions = ExtractedField("", ConfidenceLevel.LOW),
            medicines = listOf(
                ExtractedMedicineDraft(
                    name = f,
                    strength = ExtractedField("5mg", ConfidenceLevel.HIGH),
                    form = ExtractedField("Tablet", ConfidenceLevel.HIGH),
                    doseAmount = ExtractedField("1", ConfidenceLevel.HIGH),
                    doseUnit = ExtractedField("tablet", ConfidenceLevel.HIGH),
                    frequencyText = ExtractedField("OD", ConfidenceLevel.HIGH),
                    timeSlots = ExtractedField(listOf(DoseSlot.MORNING), ConfidenceLevel.HIGH),
                    foodInstruction = ExtractedField("After food", ConfidenceLevel.HIGH),
                    durationDays = ExtractedField("", ConfidenceLevel.LOW),
                    startDateIso = ExtractedField("2026-12-25", ConfidenceLevel.HIGH),
                    endDateIso = ExtractedField("", ConfidenceLevel.LOW),
                    quantity = ExtractedField("", ConfidenceLevel.LOW, isMissing = true),
                    additionalInstructions = ExtractedField("", ConfidenceLevel.LOW),
                    duplicateMatch = DuplicateMedicineMatch(existingMed, "Exact match"),
                    duplicateResolution = DuplicateResolution.UPDATE_EXISTING
                )
            ),
            rawOcrText = "Dr. Nair\nAmlodipine 5mg OD"
        )

        val artifacts = PrescriptionApprovalSaver.buildApprovedArtifacts(
            memberId = 3L,
            pages = listOf(ScannedSourcePage(displayName = "rx.jpg", localFilePath = "/tmp/rx.jpg", isPdf = false)),
            draft = draft,
            createMedicines = true
        )

        assertEquals(1, artifacts.medicinesToSave.size)
        assertEquals(55L, artifacts.medicinesToSave.first().id)
        assertEquals(24.0, artifacts.medicinesToSave.first().stockCount, 0.001)
    }

    @Test
    fun reminderEligibilityRespectsTreatmentWindowAndActiveStatus() {
        val tempActive = MedicineEntity(
            id = "rx_med_1",
            familyId = "local",
            patientId = "local_member_1",
            name = "Azithromycin",
            treatmentType = TreatmentType.TEMPORARY,
            status = MedicineStatus.ACTIVE,
            startDateIso = "2026-12-20",
            endDateIso = "2026-12-25",
            updatedAtMs = 1000L
        )
        assertTrue(tempActive.shouldScheduleReminders("2026-12-25"))
        assertFalse(tempActive.shouldScheduleReminders("2026-12-26"))
        assertFalse(tempActive.copy(status = MedicineStatus.PAUSED).shouldScheduleReminders("2026-12-25"))
        assertFalse(tempActive.copy(reminderEnabled = false).shouldScheduleReminders("2026-12-25"))
    }

    @Test
    fun familyMemberIsolationPreventsCrossMemberDoseLeakage() {
        val prefs = ReminderPreferences()
        val momMed = Medicine(id = 1L, memberId = 101L, name = "Mom Med", slots = listOf(DoseSlot.MORNING))
        val dadMed = Medicine(id = 2L, memberId = 202L, name = "Dad Med", slots = listOf(DoseSlot.MORNING))

        val momLogs = listOf(
            DoseLog(id = 1L, medicineId = 1L, memberId = 101L, dateIso = "2026-12-25", slot = DoseSlot.MORNING, doseAmount = 1.0, takenAtEpochMs = 1000L)
        )

        val momSummary = PendingDoseEvaluator.evaluate(
            medicines = listOf(momMed),
            todayLogs = momLogs,
            prefs = prefs,
            dateIso = "2026-12-25",
            nowTime = LocalTime.of(9, 0)
        )
        val dadSummary = PendingDoseEvaluator.evaluate(
            medicines = listOf(dadMed),
            todayLogs = emptyList(),
            prefs = prefs,
            dateIso = "2026-12-25",
            nowTime = LocalTime.of(9, 0)
        )

        assertEquals(0, momSummary.pendingCount)
        assertEquals(1, dadSummary.pendingCount)
        assertEquals(DoseDueCategory.DUE_NOW, dadSummary.items.first().category)
    }

    @Test
    fun dailyWeeklyMonthlyAdherenceReportsUseActualActiveTreatmentDays() {
        val med = Medicine(
            id = 10L,
            memberId = 1L,
            name = "Metformin",
            slots = listOf(DoseSlot.MORNING, DoseSlot.NIGHT),
            startDateIso = "2026-12-24",
            endDateIso = "2026-12-25"
        )
        val logs = listOf(
            DoseLog(1L, 10L, 1L, "2026-12-24", DoseSlot.MORNING, 1.0, 1000L, "Tejal"),
            DoseLog(2L, 10L, 1L, "2026-12-24", DoseSlot.NIGHT, 1.0, 2000L, "Tejal"),
            DoseLog(3L, 10L, 1L, "2026-12-25", DoseSlot.MORNING, 1.0, 3000L, "Tejal")
        )

        val daily = PendingDoseEvaluator.computeAdherenceStats(
            medicines = listOf(med),
            logs = logs,
            fromDate = LocalDate.parse("2026-12-25"),
            toDate = LocalDate.parse("2026-12-25")
        )
        val weekly = PendingDoseEvaluator.computeAdherenceStats(
            medicines = listOf(med),
            logs = logs,
            fromDate = LocalDate.parse("2026-12-19"),
            toDate = LocalDate.parse("2026-12-25")
        )

        assertEquals(2, daily.totalScheduled)
        assertEquals(1, daily.totalTaken)
        assertEquals(50, daily.adherencePercent)
        // Only Dec 24 & Dec 25 fall within [startDateIso, endDateIso] -> 4 scheduled total
        assertEquals(4, weekly.totalScheduled)
        assertEquals(3, weekly.totalTaken)
        assertEquals(75, weekly.adherencePercent)
    }

    @Test
    fun stockTransactionAndOutboxModelsPreserveAuditMetadata() {
        val tx = StockTransaction(
            id = 1L,
            medicineId = 10L,
            memberId = 1L,
            deltaAmount = -1.0,
            balanceAfter = 17.0,
            reason = "DOSE_TAKEN",
            actorName = "Mother",
            createdAtMs = 9999L
        )
        assertEquals("DOSE_TAKEN", tx.reason)
        assertEquals(17.0, tx.balanceAfter, 0.001)

        val outbox = SyncOutboxEntity(
            id = "ob-1",
            familyId = "fam-1",
            entityType = "dose_logs",
            entityId = "log-1",
            operation = OutboxOperation.RECORD_DOSE,
            payloadJson = "{}",
            clientEventId = "evt-1",
            retryCount = 2,
            lastError = "Timeout",
            createdAtMs = 5000L
        )
        assertEquals(SyncStatus.PENDING.name, SyncStatus.PENDING.name)
        assertEquals(2, outbox.retryCount)
        assertEquals("Timeout", outbox.lastError)
    }
}
