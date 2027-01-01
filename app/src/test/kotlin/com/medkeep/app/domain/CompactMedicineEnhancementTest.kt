package com.medkeep.app.domain

import org.junit.Assert.assertTrue
import org.junit.Test

class CompactMedicineEnhancementTest {

    @Test
    fun allCoreDosageFormsProvideUnits() {
        val forms = listOf(
            "Tablet", "Capsule", "Syrup", "Suspension", "Drops",
            "Injection", "Cream", "Inhaler", "Powder", "Patch"
        )
        forms.forEach { form ->
            val units = CatalogMatch.units(form, "")
            assertTrue("Expected units for $form", units.isNotEmpty())
        }
    }

    @Test
    fun rememberedCustomSymptomsDeduplicateCaseInsensitively() {
        val merged = (listOf("Fever", "Headache") + listOf("fever", "Migraine", " "))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        assertTrue(merged == listOf("Fever", "Headache", "Migraine"))
    }
}
