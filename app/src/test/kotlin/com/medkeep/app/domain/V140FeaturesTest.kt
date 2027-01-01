package com.medkeep.app.domain

import com.medkeep.app.data.MedKeepSnapshot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.Vaccination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V140FeaturesTest {

    @Test
    fun inventoryMetaComputesTotalSupplyAndExpiry() {
        val meta = InventoryMeta(strips = 3, unitsPerStrip = 10, batchNumber = "B123", expiryDateIso = "2027-01-15")
        assertEquals(30, meta.computedTotalUnits)
        assertEquals("B123", meta.batchNumber)
        assertEquals(15, InventoryMetaCodec.estimatedSupplyDays(30.0, 1.0, 2))
        assertEquals(ExpiryAlert.EXPIRING_SOON, InventoryMetaCodec.expiryAlert("2027-01-15", "2027-01-01"))
        assertEquals(ExpiryAlert.EXPIRED, InventoryMetaCodec.expiryAlert("2026-12-01", "2027-01-01"))
        assertEquals(ExpiryAlert.NONE, InventoryMetaCodec.expiryAlert("2028-06-01", "2027-01-01"))
    }

    @Test
    fun globalSearchGroupsAuthorizedRecordsOnly() {
        val self = FamilyMember(id = 1, name = "Tejal")
        val snap = MedKeepSnapshot(
            members = listOf(self),
            medicines = listOf(
                Medicine(id = 1, memberId = 1, name = "Dolo 650", symptoms = "Fever"),
                Medicine(id = 2, memberId = 99, name = "Secret Fever Med", symptoms = "Fever")
            ),
            prescriptions = listOf(
                Prescription(id = 1, memberId = 1, doctorName = "Sharma", dateIso = "2027-01-01", diagnosis = "Fever")
            ),
            labReports = listOf(
                LabReport(id = 1, memberId = 1, testName = "CBC", dateIso = "2027-01-02", keyFindings = "Fever panel")
            )
        )
        val res = GlobalSearchEngine.search(snap, listOf(self), "fever")
        assertEquals(1, res[SearchSection.MEDICINES]?.size)
        assertEquals(1, res[SearchSection.PRESCRIPTIONS]?.size)
        assertEquals(1, res[SearchSection.LAB_REPORTS]?.size)
    }

    @Test
    fun healthTimelineOrdersEventsReverseChronologically() {
        val snap = MedKeepSnapshot(
            members = listOf(FamilyMember(id = 1, name = "Tejal")),
            medicines = listOf(Medicine(id = 1, memberId = 1, name = "Dolo", startDateIso = "2026-12-13")),
            prescriptions = listOf(Prescription(id = 1, memberId = 1, doctorName = "Rao", dateIso = "2026-12-12")),
            vaccinations = listOf(Vaccination(id = 1, memberId = 1, vaccineName = "Flu", givenDateIso = "2026-12-20"))
        )
        val events = HealthTimelineEngine.buildForMember(snap, 1L)
        assertTrue(events.size >= 3)
        assertEquals("2026-12-20", events.first().dateIso)
        assertEquals("2026-12-12", events.last().dateIso)
    }
}
