package com.medkeep.app.data

import com.medkeep.app.domain.CatalogMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IndianCatalogTest {

    @Test
    fun bundledIndianCatalogIsValidAndHasCommonBrands() {
        val file = File("src/main/assets/catalog_india.json")
        assertTrue("Expected catalog_india.json at ${file.absolutePath}", file.exists())
        val raw = file.readText()
        val ids = Regex(""""id"\s*:\s*"([^"]+)"""").findAll(raw).map { it.groupValues[1] }.toList()
        assertTrue("Expected at least 200 Indian medicines, got ${ids.size}", ids.size >= 200)
        assertEquals("Duplicate IDs found in catalog_india.json", ids.size, ids.toSet().size)

        val countries = Regex(""""country"\s*:\s*"([^"]+)"""").findAll(raw).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("India"), countries)

        val names = Regex(""""name"\s*:\s*"([^"]+)"""").findAll(raw)
            .map { CatalogMatch.key(it.groupValues[1]) }
            .toList()
        val mustFind = listOf(
            "dolo 650", "crocin advance", "pan d", "augmentin 625 duo",
            "azithral 500", "combiflam", "telma 40", "glycomet 500",
            "shelcal 500", "zincovit", "becosules", "montair lc", "thyronorm 50"
        )
        mustFind.forEach { expected ->
            assertTrue("Missing Indian brand: $expected", names.any { it.contains(expected) })
        }
    }

    @Test
    fun normalizesIndianAndInnSynonyms() {
        assertEquals(CatalogMatch.key("paracetamol"), CatalogMatch.key("acetaminophen"))
        assertEquals(CatalogMatch.key("salbutamol"), CatalogMatch.key("albuterol"))
        assertEquals(CatalogMatch.key("frusemide"), CatalogMatch.key("furosemide"))
        assertEquals(CatalogMatch.key("lignocaine"), CatalogMatch.key("lidocaine"))
        assertEquals(CatalogMatch.key("adrenaline"), CatalogMatch.key("epinephrine"))
    }

    @Test
    fun computesCorrectBTreeRangeUpperBound() {
        assertEquals("dolp", IndianMedicineDb.upperBoundForPrefix("dolo"))
        assertEquals("azithram", IndianMedicineDb.upperBoundForPrefix("azithral"))
        assertEquals("{", IndianMedicineDb.upperBoundForPrefix("z"))
        assertEquals("", IndianMedicineDb.upperBoundForPrefix(""))
    }
}
