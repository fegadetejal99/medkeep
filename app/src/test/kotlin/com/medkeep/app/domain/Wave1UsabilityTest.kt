package com.medkeep.app.domain

import com.medkeep.app.model.Medicine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Wave1UsabilityTest {

    @Test
    fun decodesCommonPrescriptionShorthand() {
        assertEquals("Twice daily After food", PrescriptionDecoder.decodeInstructions("BD PC"))
        assertEquals("3 times a day Before food", PrescriptionDecoder.decodeInstructions("TDS AC"))
        assertEquals("Only when needed", PrescriptionDecoder.decodeInstructions("SOS"))
        assertTrue(PrescriptionDecoder.hasShorthand("1 tab OD HS"))
        assertTrue(!PrescriptionDecoder.hasShorthand("After breakfast"))
    }

    @Test
    fun formatsRefillListForLowStockOnly() {
        val low = Medicine(id = 1, memberId = 1, name = "Dolo", strength = "650 mg", form = "Tablet", unit = "tablet", stockCount = 2.0, refillThreshold = 5.0)
        val ok = Medicine(id = 2, memberId = 1, name = "Pantop", strength = "40 mg", form = "Tablet", unit = "tablet", stockCount = 20.0, refillThreshold = 5.0)
        val text = RefillListFormatter.formatForShare("Tejal", listOf(low, ok))
        assertTrue(text.contains("MedKeep Refill List (Tejal)"))
        assertTrue(text.contains("Dolo 650 mg"))
        assertTrue(!text.contains("Pantop"))
    }
}
