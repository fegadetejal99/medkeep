package com.medkeep.app.notifications

import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.Vaccination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SmartEventReminderPlannerTest {

    @Test
    fun plansDayBeforeAndDayOfPrescriptionFollowUp() {
        val today = LocalDate.of(2027, 1, 1)
        val rx = Prescription(
            id = 7,
            memberId = 1,
            doctorName = "Dr. Kale",
            clinicName = "Care Clinic",
            dateIso = "2027-01-01",
            diagnosis = "Checkup",
            notes = "",
            followUpDateIso = "2027-01-10"
        )
        val plans = SmartEventReminderPlanner.planForPrescription(rx, today)
        assertEquals(2, plans.size)
        assertEquals(LocalDate.of(2027, 1, 9), plans[0].triggerDate)
        assertEquals(LocalDate.of(2027, 1, 10), plans[1].triggerDate)
    }

    @Test
    fun plansWeekBeforeAndDayOfVaccinationDueDate() {
        val today = LocalDate.of(2027, 1, 1)
        val vax = Vaccination(
            id = 4,
            memberId = 1,
            vaccineName = "Flu Shot",
            doseLabel = "Annual",
            givenDateIso = "2026-01-15",
            nextDueDateIso = "2027-01-15",
            facility = "Clinic",
            notes = ""
        )
        val plans = SmartEventReminderPlanner.planForVaccination(vax, today)
        assertEquals(2, plans.size)
        assertEquals(LocalDate.of(2027, 1, 8), plans[0].triggerDate)
        assertEquals(LocalDate.of(2027, 1, 15), plans[1].triggerDate)
    }

    @Test
    fun plansLowStockRefillAlertOnlyWhenActiveAndLow() {
        val lowMed = Medicine(
            id = 1, memberId = 1, name = "Cetrizin", strength = "10mg", form = "Tablet",
            doseAmount = 1.0, unit = "tablet", slots = listOf(DoseSlot.NIGHT),
            instructions = "", stockCount = 2.0, refillThreshold = 5.0,
            prescribedBy = "", notes = ""
        )
        assertNotNull(SmartEventReminderPlanner.planLowStockAlert(lowMed))

        val archived = lowMed.copy(archivedOn = "2027-01-01")
        assertNull(SmartEventReminderPlanner.planLowStockAlert(archived))
    }
}
