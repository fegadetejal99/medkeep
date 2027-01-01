package com.medkeep.app.domain

import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PriorMedicineRecallEngineTest {

    private val memberA = FamilyMember(id = 1, name = "Tejal", allergies = "Sulfa, Amoxicillin")
    private val memberB = FamilyMember(id = 2, name = "Sayali", allergies = "None known")

    private fun med(
        id: Long,
        memberId: Long,
        name: String,
        strength: String = "500mg",
        symptoms: String = "",
        rxId: Long? = null,
        startDate: String = "2026-11-01"
    ) = Medicine(
        id = id,
        memberId = memberId,
        name = name,
        strength = strength,
        form = "Tablet",
        doseAmount = 1.0,
        unit = "tablet",
        slots = listOf(DoseSlot.MORNING),
        instructions = "",
        stockCount = 0.0,
        refillThreshold = 0.0,
        prescribedBy = "Dr. Kale",
        notes = "",
        symptoms = symptoms,
        sourcePrescriptionId = rxId,
        origin = "Prescribed",
        startDateIso = startDate
    )

    @Test
    fun ranksTwoSymptomMatchAboveOneSymptomMatch() {
        val meds = listOf(
            med(1, 1, "Cetrizin", "10mg", symptoms = "Cold"),
            med(2, 1, "Paracetamol", "500mg", symptoms = "Fever|Headache")
        )
        val results = PriorMedicineRecallEngine.findMatches(
            members = listOf(memberA),
            selectedMemberId = 1,
            selectedSymptoms = setOf("Fever", "Headache"),
            freeTextQuery = "",
            medicines = meds,
            prescriptions = emptyList(),
            doseLogs = emptyList()
        )
        assertEquals(1, results.size)
        assertEquals("Paracetamol", results.first().medicine.name)
        assertEquals(2, results.first().matchedSymptoms.size)
    }

    @Test
    fun groupsRepeatedPrescriptionsAndCountsOccurrences() {
        val rx1 = Prescription(id = 10, memberId = 1, doctorName = "Dr. A", dateIso = "2026-09-01", diagnosis = "Fever")
        val rx2 = Prescription(id = 11, memberId = 1, doctorName = "Dr. B", dateIso = "2026-12-15", diagnosis = "Fever")
        val meds = listOf(
            med(1, 1, "Paracetamol", "500mg", symptoms = "Fever", rxId = 10, startDate = "2026-09-01"),
            med(2, 1, "Paracetamol", "500mg", symptoms = "Fever", rxId = 11, startDate = "2026-12-15")
        )
        val logs = listOf(
            DoseLog(id = 1, medicineId = 2, memberId = 1, dateIso = "2026-12-16", slot = DoseSlot.MORNING, doseAmount = 1.0, takenAtEpochMs = 1L)
        )
        val results = PriorMedicineRecallEngine.findMatches(
            members = listOf(memberA),
            selectedMemberId = 1,
            selectedSymptoms = setOf("Fever"),
            freeTextQuery = "",
            medicines = meds,
            prescriptions = listOf(rx1, rx2),
            doseLogs = logs
        )
        assertEquals(1, results.size)
        assertEquals(2, results.first().timesPrescribed)
        assertEquals("Dr. B", results.first().latestPrescription?.doctorName)
        assertEquals("2026-12-16", results.first().lastDoseIso)
    }

    @Test
    fun flagsAllergyConflictWarning() {
        val meds = listOf(
            med(1, 1, "Amoxicillin", "500mg", symptoms = "Sore throat"),
            med(2, 1, "Azithromycin", "500mg", symptoms = "Sore throat")
        )
        val results = PriorMedicineRecallEngine.findMatches(
            members = listOf(memberA),
            selectedMemberId = 1,
            selectedSymptoms = setOf("Sore throat"),
            freeTextQuery = "",
            medicines = meds,
            prescriptions = emptyList(),
            doseLogs = emptyList()
        )
        val amox = results.first { it.medicine.name == "Amoxicillin" }
        val azith = results.first { it.medicine.name == "Azithromycin" }
        assertNotNull(amox.allergyWarning)
        assertTrue(amox.allergyWarning!!.contains("Amoxicillin"))
        assertNull(azith.allergyWarning)
    }

    @Test
    fun isolatesBySelectedMemberUnlessFamilyMode() {
        val meds = listOf(
            med(1, 1, "Dolo", "650mg", symptoms = "Fever"),
            med(2, 2, "Crocin", "500mg", symptoms = "Fever")
        )
        val onlyA = PriorMedicineRecallEngine.findMatches(
            members = listOf(memberA, memberB),
            selectedMemberId = 1,
            selectedSymptoms = setOf("Fever"),
            freeTextQuery = "",
            medicines = meds,
            prescriptions = emptyList(),
            doseLogs = emptyList()
        )
        assertEquals(1, onlyA.size)
        assertEquals("Dolo", onlyA.first().medicine.name)

        val family = PriorMedicineRecallEngine.findMatches(
            members = listOf(memberA, memberB),
            selectedMemberId = null,
            selectedSymptoms = setOf("Fever"),
            freeTextQuery = "",
            medicines = meds,
            prescriptions = emptyList(),
            doseLogs = emptyList()
        )
        assertEquals(2, family.size)
    }
}
