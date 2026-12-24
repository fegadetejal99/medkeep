package com.medkeep.app.domain

import com.medkeep.app.model.BloodGroup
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

        val empty = critical.copy(stockCount = 0.0)
        assertEquals(StockStatus.EMPTY, MedKeepRules.stockStatus(empty))
        assertEquals("Out of stock", MedKeepRules.stockBadgeText(empty))

        val prn = critical.copy(slots = listOf(DoseSlot.AS_NEEDED), stockCount = 10.0)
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
}
