package com.medkeep.app.domain

import com.medkeep.app.data.local.BpReadingEntity
import com.medkeep.app.data.local.DoseLogEntity
import com.medkeep.app.data.local.MedicineEntity
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.MedicineStatus
import com.medkeep.app.model.TreatmentType
import com.medkeep.app.notifications.MedicineAlarmScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudArchitectureTest {

    @Test
    fun requestCode_isDeterministicAndDistinctPerMedicineAndSlot() {
        val aMorn = MedicineAlarmScheduler.requestCode("med-1", DoseSlot.MORNING)
        val aMornAgain = MedicineAlarmScheduler.requestCode("med-1", DoseSlot.MORNING)
        val aNight = MedicineAlarmScheduler.requestCode("med-1", DoseSlot.NIGHT)
        val bMorn = MedicineAlarmScheduler.requestCode("med-2", DoseSlot.MORNING)

        assertTrue(aMorn >= 0)
        assertEquals(aMorn, aMornAgain)
        assertNotEquals(aMorn, aNight)
        assertNotEquals(aMorn, bMorn)
    }

    @Test
    fun decoupledSchedulerAndRefillRules_workIndependently() {
        val tempMed = MedicineEntity(
            id = "m1", familyId = "f1", patientId = "p1", name = "Antibiotic",
            treatmentType = TreatmentType.TEMPORARY, status = MedicineStatus.ACTIVE,
            startDateIso = "2026-12-20", endDateIso = "2026-12-26",
            trackStock = false, refillEnabled = false, stockCount = 0.0, refillThreshold = 5.0,
            reminderEnabled = true, updatedAtMs = 0L
        )
        assertTrue(tempMed.shouldScheduleReminders("2026-12-25"))
        assertFalse(tempMed.shouldScheduleReminders("2026-12-27"))
        assertFalse(tempMed.shouldEvaluateRefill())

        val trackedLow = tempMed.copy(trackStock = true, refillEnabled = true, stockCount = 3.0, refillThreshold = 5.0)
        assertTrue(trackedLow.shouldEvaluateRefill())
    }

    @Test
    fun deterministicSlotId_isStableForScheduledAndUniqueForPrn() {
        assertEquals("m1:2026-12-25:MORNING", DoseLogEntity.deterministicSlotId("m1", "2026-12-25", DoseSlot.MORNING))
        val p1 = DoseLogEntity.deterministicSlotId("m1", "2026-12-25", DoseSlot.AS_NEEDED, "e1")
        val p2 = DoseLogEntity.deterministicSlotId("m1", "2026-12-25", DoseSlot.AS_NEEDED, "e2")
        assertNotEquals(p1, p2)
    }

    @Test
    fun bpAnalyzer_summarizesAndCategorizesReadings() {
        val r1 = BpReadingEntity("1", "f1", "p1", 118, 76, 68, 1000L, updatedAtMs = 1000L)
        val r2 = BpReadingEntity("2", "f1", "p1", 136, 86, 74, 2000L, updatedAtMs = 2000L)
        val stats = BpAnalyzer.summarize(listOf(r1, r2))
        assertEquals(2, stats.count)
        assertEquals("2", stats.latest?.id)
        assertEquals(127, stats.avgSystolic)
        assertEquals(81, stats.avgDiastolic)
        assertEquals(136, stats.maxSystolic)
        assertEquals(118, stats.minSystolic)
        assertEquals(71, stats.avgPulse)
        assertEquals("Normal", BpAnalyzer.categoryLabel(118, 76))
        assertEquals("High (Stage 1)", BpAnalyzer.categoryLabel(136, 86))
    }
}
