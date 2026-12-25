package com.medkeep.app.domain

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
import com.medkeep.app.model.StockStatus
import com.medkeep.app.model.Vaccination
import com.medkeep.app.model.VaccineStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MedKeepRulesTest {

    @Test
    fun formatAmount_stripsTrailingZeros() {
        assertEquals("1", MedKeepRules.formatAmount(1.0))
        assertEquals("0.5", MedKeepRules.formatAmount(0.5))
        assertEquals("0", MedKeepRules.formatAmount(-3.0))
    }

    @Test
    fun stockCountdown_detectsLowCriticalEmptyAndOk() {
        val critical = Medicine(
            id = 1, memberId = 1, name = "Paracetamol", doseAmount = 1.0,
            slots = listOf(DoseSlot.MORNING, DoseSlot.NIGHT), stockCount = 4.0, refillThreshold = 6.0
        )
        assertEquals(2, MedKeepRules.estimatedDaysRemaining(critical))
        assertEquals(StockStatus.CRITICAL, MedKeepRules.stockStatus(critical))
        assertEquals("4 left - refill soon", MedKeepRules.stockBadgeText(critical))
        assertTrue(MedKeepRules.isLowStock(critical))

        val ok = critical.copy(stockCount = 24.0, refillThreshold = 6.0)
        assertEquals(12, MedKeepRules.estimatedDaysRemaining(ok))
        assertEquals(StockStatus.OK, MedKeepRules.stockStatus(ok))
        assertEquals("24 left (~12d)", MedKeepRules.stockBadgeText(ok))
        assertFalse(MedKeepRules.isLowStock(ok))

        val empty = critical.copy(stockCount = 0.0, refillThreshold = 5.0)
        assertEquals(StockStatus.EMPTY, MedKeepRules.stockStatus(empty))
        assertEquals("Out of stock - refill now", MedKeepRules.stockBadgeText(empty))

        val refillOff = critical.copy(stockCount = 0.0, refillThreshold = 0.0)
        assertEquals(StockStatus.OK, MedKeepRules.stockStatus(refillOff))
        assertFalse(MedKeepRules.isLowStock(refillOff))
        assertEquals("0 left", MedKeepRules.stockBadgeText(refillOff))

        val prn = critical.copy(slots = listOf(DoseSlot.AS_NEEDED), stockCount = 10.0, refillThreshold = 0.0)
        assertNull(MedKeepRules.estimatedDaysRemaining(prn))
        assertEquals("10 left", MedKeepRules.stockBadgeText(prn))
    }

    @Test
    fun vaccineStatus_classifiesOverdueDueSoonUpcomingAndCompleted() {
        val today = LocalDate.of(2026, 12, 24)
        val base = Vaccination(id = 1, memberId = 1, vaccineName = "Flu", givenDateIso = "2026-01-01")
        assertEquals(VaccineStatus.COMPLETED, MedKeepRules.vaccineStatus(base, today))
        assertEquals(VaccineStatus.OVERDUE, MedKeepRules.vaccineStatus(base.copy(nextDueDateIso = "2026-12-20"), today))
        assertEquals(VaccineStatus.DUE_SOON, MedKeepRules.vaccineStatus(base.copy(nextDueDateIso = "2027-01-10"), today))
        assertEquals(VaccineStatus.UPCOMING, MedKeepRules.vaccineStatus(base.copy(nextDueDateIso = "2027-05-01"), today))
    }

    @Test
    fun initials_handlesSingleAndMultiWordNames() {
        assertEquals("SM", MedKeepRules.initials("Sunita Mom"))
        assertEquals("AA", MedKeepRules.initials("Aarav"))
        assertEquals("?", MedKeepRules.initials("   "))
    }

    @Test
    fun emergencySummary_containsAllCriticalSections() {
        val member = FamilyMember(
            id = 1,
            name = "Sunita (Mom)",
            relationship = Relationship.MOTHER,
            age = 62,
            bloodGroup = BloodGroup.B_POS,
            allergies = "Penicillin",
            chronicConditions = "Type 2 Diabetes",
            primaryDoctor = "Meera Kulkarni",
            doctorPhone = "+91 98200 11223",
            emergencyContactName = "Aarav",
            emergencyContactPhone = "+91 98765 43210"
        )
        val meds = listOf(
            Medicine(1, 1, "Metformin", "500 mg", doseAmount = 1.0, slots = listOf(DoseSlot.MORNING, DoseSlot.NIGHT), stockCount = 24.0)
        )
        val text = MedKeepRules.buildEmergencySummaryText(
            member = member,
            activeMedicines = meds,
            vaccinations = listOf(Vaccination(1, 1, "Influenza", "Annual", "2026-01-10", "2027-01-10")),
            prescriptions = listOf(Prescription(1, 1, "Meera Kulkarni", "City Clinic", "2026-12-06", "Review")),
            labReports = listOf(LabReport(1, 1, "HbA1c", "HealthLine", "2026-12-02", "6.8%")),
            today = LocalDate.of(2026, 12, 24)
        )
        assertTrue(text.contains("Blood Group: B+"))
        assertTrue(text.contains("Allergies: Penicillin"))
        assertTrue(text.contains("Metformin 500 mg"))
        assertTrue(text.contains("Dr. Meera Kulkarni"))
        assertTrue(text.contains("HbA1c"))
        assertTrue(text.contains("Influenza"))
    }

    @Test
    fun formatReminderTime_renders12HourClock() {
        assertEquals("12:00 AM", MedKeepRules.formatReminderTime(0, 0))
        assertEquals("8:05 AM", MedKeepRules.formatReminderTime(8, 5))
        assertEquals("12:30 PM", MedKeepRules.formatReminderTime(12, 30))
        assertEquals("9:00 PM", MedKeepRules.formatReminderTime(21, 0))
    }

    @Test
    fun weeklyAdherenceAndStreak_countsCompletedDaysAccurately() {
        val today = LocalDate.of(2026, 12, 24)
        val med = Medicine(
            id = 1, memberId = 1, name = "Amlodipine", doseAmount = 1.0,
            slots = listOf(DoseSlot.MORNING), stockCount = 20.0
        )
        val logs = listOf(
            DoseLog(1, 1, 1, "2026-12-23", DoseSlot.MORNING, 1.0, 0L),
            DoseLog(2, 1, 1, "2026-12-22", DoseSlot.MORNING, 1.0, 0L),
            DoseLog(3, 1, 1, "2026-12-21", DoseSlot.MORNING, 1.0, 0L),
            // Duplicate log same day/slot should not double-count
            DoseLog(4, 1, 1, "2026-12-23", DoseSlot.MORNING, 1.0, 1L)
        )
        val days = MedKeepRules.computeWeeklyAdherence(listOf(med), logs, today)
        assertEquals(7, days.size)
        assertEquals("Today", days.last().label)
        assertEquals(0, days.last().taken)
        assertEquals(1, days[days.size - 2].taken)
        // Today is still in progress so streak preserves the 3 completed prior days
        assertEquals(3, MedKeepRules.computeStreakDays(days))

        val withToday = days.dropLast(1) + days.last().copy(taken = 1)
        assertEquals(4, MedKeepRules.computeStreakDays(withToday))
    }

    @Test
    fun caregivers_scopeVisibleMembersAndBuildHandoffText() {
        val mom = FamilyMember(1, "Sunita (Mom)", Relationship.MOTHER)
        val dad = FamilyMember(2, "Rajesh (Dad)", Relationship.FATHER)
        val owner = Caregiver(1, "Aarav (Me)", CaregiverRole.OWNER)
        val nurse = Caregiver(2, "Nurse Asha", CaregiverRole.HELPER, assignedMemberIds = setOf(1L))

        assertEquals(listOf(mom, dad), MedKeepRules.visibleMembersFor(owner, listOf(mom, dad)))
        assertEquals(listOf(mom), MedKeepRules.visibleMembersFor(nurse, listOf(mom, dad)))

        val med1 = Medicine(1, 1, "Metformin", "500 mg", doseAmount = 1.0, slots = listOf(DoseSlot.MORNING, DoseSlot.NIGHT), stockCount = 4.0, refillThreshold = 6.0)
        val logs = listOf(DoseLog(1, 1, 1, "2026-12-24", DoseSlot.MORNING, 1.0, 0L, "Nurse Asha"))
        val handoff = MedKeepRules.buildCareHandoffText(nurse, mom, listOf(med1), logs, LocalDate.of(2026, 12, 24))
        assertTrue(handoff.contains("Shared by: Nurse Asha (Helper)"))
        assertTrue(handoff.contains("Morning: Metformin (by Nurse Asha)"))
        assertTrue(handoff.contains("Night: Metformin"))
        assertTrue(handoff.contains("LOW STOCK REFILLS"))
    }
}
