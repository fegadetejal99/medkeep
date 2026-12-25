package com.medkeep.app.notifications

import com.medkeep.app.data.NotificationPrivacyMode
import com.medkeep.app.data.ReminderPreferences
import com.medkeep.app.data.local.DoseLogEntity
import com.medkeep.app.domain.DoseDueCategory
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.domain.PendingDoseEvaluator
import com.medkeep.app.model.Caregiver
import com.medkeep.app.model.CaregiverRole
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class SmartNotificationAndWorkflowTest {

    @Test
    fun evaluatesOverdueDueNowUpcomingCompletedAndSnoozedCorrectly() {
        val prefs = ReminderPreferences() // Morning 08:00, Afternoon 13:30, Evening 18:00, Night 21:00
        val meds = listOf(
            Medicine(
                id = 1L,
                memberId = 10L,
                name = "Metformin",
                strength = "500mg",
                slots = listOf(DoseSlot.MORNING, DoseSlot.NIGHT),
                startDateIso = "2026-12-01",
                endDateIso = "2026-12-31"
            ),
            Medicine(
                id = 2L,
                memberId = 10L,
                name = "Atorvastatin",
                strength = "10mg",
                slots = listOf(DoseSlot.AFTERNOON),
                startDateIso = "2026-12-01"
            ),
            Medicine(
                id = 3L,
                memberId = 10L,
                name = "Expired Course",
                slots = listOf(DoseSlot.MORNING),
                startDateIso = "2026-12-01",
                endDateIso = "2026-12-10"
            ),
            Medicine(
                id = 4L,
                memberId = 10L,
                name = "Paused Med",
                slots = listOf(DoseSlot.MORNING),
                active = false
            )
        )

        val logs = listOf(
            DoseLog(
                id = 100L,
                medicineId = 1L,
                memberId = 10L,
                dateIso = "2026-12-25",
                slot = DoseSlot.MORNING,
                doseAmount = 1.0,
                takenAtEpochMs = 1_000L,
                takenByName = "Caregiver Priya"
            )
        )
        val nowMs = 50_000L
        val snoozes = mapOf((2L to DoseSlot.AFTERNOON) to (nowMs + 600_000L))

        val summary = PendingDoseEvaluator.evaluate(
            medicines = meds,
            todayLogs = logs,
            prefs = prefs,
            dateIso = "2026-12-25",
            nowTime = LocalTime.of(15, 0), // 3:00 PM -> Afternoon (13:30) is >60m overdue; Night (21:00) is upcoming
            activeSnoozes = snoozes,
            nowMs = nowMs
        )

        assertEquals(3, summary.totalScheduled)
        assertEquals(1, summary.completedCount)
        assertEquals(2, summary.pendingCount)
        assertEquals(1, summary.overdueCount)
        assertEquals(1, summary.upcomingCount)

        val afternoon = summary.items.first { it.medicine.id == 2L }
        assertEquals(DoseDueCategory.OVERDUE, afternoon.category)
        assertTrue(afternoon.isSnoozed)
    }

    @Test
    fun formatsNotificationsAcrossAllPrivacyModes() {
        val full = MedicineNotificationHelper.formatCopy(
            privacyMode = NotificationPrivacyMode.FULL_DETAILS,
            memberName = "Mother",
            medicineName = "Amlodipine",
            strength = "5mg",
            doseText = "1 tablet",
            slotLabel = "Morning",
            instructions = "After food",
            pendingCount = 3
        )
        assertEquals("Mother: Amlodipine 5mg", full.title)
        assertTrue(full.body.contains("1 tablet"))
        assertTrue(full.body.contains("After food"))
        assertEquals("Mother — 3 medicines pending", full.summaryTitle)

        val namesOnly = MedicineNotificationHelper.formatCopy(
            privacyMode = NotificationPrivacyMode.NAMES_ONLY,
            memberName = "Mother",
            medicineName = "Amlodipine",
            strength = "5mg",
            doseText = "1 tablet",
            slotLabel = "Morning",
            instructions = "After food",
            pendingCount = 3
        )
        assertEquals("Mother: Amlodipine", namesOnly.title)
        assertFalse(namesOnly.body.contains("5mg"))
        assertFalse(namesOnly.body.contains("After food"))

        val generic = MedicineNotificationHelper.formatCopy(
            privacyMode = NotificationPrivacyMode.PRIVATE_GENERIC,
            memberName = "Mother",
            medicineName = "Amlodipine",
            strength = "5mg",
            doseText = "1 tablet",
            slotLabel = "Morning",
            instructions = "After food",
            pendingCount = 3
        )
        assertEquals("MedKeep Reminder", generic.title)
        assertFalse(generic.title.contains("Amlodipine"))
        assertFalse(generic.body.contains("Mother"))
    }

    @Test
    fun adherenceReportExcludesInactiveAndOutOfWindowMedicinesAndTracksMissed() {
        val meds = listOf(
            Medicine(
                id = 1L,
                memberId = 1L,
                name = "Paracetamol",
                slots = listOf(DoseSlot.MORNING, DoseSlot.NIGHT),
                startDateIso = "2026-12-20",
                endDateIso = "2026-12-21"
            ),
            Medicine(
                id = 2L,
                memberId = 1L,
                name = "Discontinued Med",
                slots = listOf(DoseSlot.MORNING),
                active = false
            )
        )
        val logs = listOf(
            DoseLog(1L, 1L, 1L, "2026-12-20", DoseSlot.MORNING, 1.0, 1000L),
            DoseLog(2L, 1L, 1L, "2026-12-20", DoseSlot.NIGHT, 1.0, 2000L),
            DoseLog(3L, 1L, 1L, "2026-12-21", DoseSlot.MORNING, 1.0, 3000L)
        )

        val report = PendingDoseEvaluator.computeAdherenceStats(
            medicines = meds,
            logs = logs,
            fromDate = LocalDate.parse("2026-12-20"),
            toDate = LocalDate.parse("2026-12-22") // 22nd is outside endDateIso
        )

        assertEquals(4, report.totalScheduled)
        assertEquals(3, report.totalTaken)
        assertEquals(1, report.totalMissed)
        assertEquals(75, report.adherencePercent)
        assertEquals("Paracetamol", report.frequentlyMissed.first().first)
        assertEquals(1, report.frequentlyMissed.first().second)
    }

    @Test
    fun enforcesCaregiverMemberAuthorizationAndStableDoseSlotIdentity() {
        val members = listOf(
            FamilyMember(id = 1L, name = "Mother"),
            FamilyMember(id = 2L, name = "Father")
        )
        val restrictedCaregiver = Caregiver(
            id = 5L,
            name = "Nurse Asha",
            role = CaregiverRole.HELPER,
            assignedMemberIds = setOf(1L)
        )
        val visible = MedKeepRules.visibleMembersFor(restrictedCaregiver, members)
        assertEquals(listOf(1L), visible.map { it.id })

        val id1 = DoseLogEntity.deterministicSlotId("rx_med_1", "2026-12-25", DoseSlot.MORNING)
        val id2 = DoseLogEntity.deterministicSlotId("rx_med_1", "2026-12-25", DoseSlot.MORNING)
        assertEquals(id1, id2)
    }
}
