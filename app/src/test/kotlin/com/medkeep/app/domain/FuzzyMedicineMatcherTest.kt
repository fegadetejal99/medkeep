package com.medkeep.app.domain

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzyMedicineMatcherTest {

    @Test
    fun matchesCommonIndianAndEnglishMisspellings() {
        assertNotNull(FuzzyMedicineMatcher.scoreMatch("paracitamol", "Paracetamol", "Paracetamol", "500 mg"))
        assertNotNull(FuzzyMedicineMatcher.scoreMatch("cetrizin", "Cetirizine", "Cetirizine", "10 mg"))
        assertNotNull(FuzzyMedicineMatcher.scoreMatch("citrizine", "Cetirizine", "Cetirizine", "10 mg"))
        assertNotNull(FuzzyMedicineMatcher.scoreMatch("amoxycilin", "Amoxicillin", "Amoxicillin", "500 mg"))
        assertNotNull(FuzzyMedicineMatcher.scoreMatch("azithromicin", "Azithromycin", "Azithromycin", "500 mg"))
        assertNotNull(FuzzyMedicineMatcher.scoreMatch("crosin", "Crocin", "Paracetamol", "500 mg"))
        assertNotNull(FuzzyMedicineMatcher.scoreMatch("dlo 650", "Dolo 650", "Paracetamol", "650 mg"))
        assertNotNull(FuzzyMedicineMatcher.scoreMatch("ibuprufen", "Ibuprofen", "Ibuprofen", "400 mg"))
        assertNotNull(FuzzyMedicineMatcher.scoreMatch("omiprazole", "Omeprazole", "Omeprazole", "20 mg"))
    }

    @Test
    fun rejectsUnrelatedGarbageQueries() {
        assertNull(FuzzyMedicineMatcher.scoreMatch("xyzqwert", "Paracetamol", "Paracetamol", "500 mg"))
        assertNull(FuzzyMedicineMatcher.scoreMatch("bananapizza", "Dolo 650", "Paracetamol", "650 mg"))
    }

    @Test
    fun protectsStrengthNumbersWhenRanking() {
        val exact500 = FuzzyMedicineMatcher.scoreMatch("dlo 500", "Dolo 500", "Paracetamol", "500 mg")
        val wrong650 = FuzzyMedicineMatcher.scoreMatch("dlo 500", "Dolo 650", "Paracetamol", "650 mg")
        assertNotNull("Expected Dolo 500 to match", exact500)
        assertTrue("Expected 500 to outrank or exclude 650", wrong650 == null || exact500!!.score > wrong650.score)
    }

    @Test
    fun detectsLikelySymptomQueries() {
        assertTrue(FuzzyMedicineMatcher.isLikelySymptomQuery("fever"))
        assertTrue(FuzzyMedicineMatcher.isLikelySymptomQuery("cold cough"))
        assertTrue(!FuzzyMedicineMatcher.isLikelySymptomQuery("dolo 650"))
    }
}
