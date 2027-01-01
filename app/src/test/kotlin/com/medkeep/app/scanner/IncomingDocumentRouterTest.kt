package com.medkeep.app.scanner

import org.junit.Assert.assertEquals
import org.junit.Test

class IncomingDocumentRouterTest {

    @Test
    fun classifiesLabReport() {
        val res = IncomingDocumentRouter.classify(
            rawText = "City Pathology Laboratory\nCBC Report\nHemoglobin: 13.4\nReference Range: 12-16\n2027-01-01",
            fileName = "report.pdf"
        )
        assertEquals(IncomingRecordType.LAB_REPORT, res.type)
        assertEquals("CBC", res.suggestedTitle)
        assertEquals("2027-01-01", res.detectedDateIso)
    }

    @Test
    fun classifiesPrescription() {
        val res = IncomingDocumentRouter.classify(
            rawText = "Dr. Sharma Clinic\nRx\nTab Paracetamol 500mg BD after food",
            fileName = "rx.jpg"
        )
        assertEquals(IncomingRecordType.PRESCRIPTION, res.type)
    }

    @Test
    fun classifiesVaccinationRecord() {
        val res = IncomingDocumentRouter.classify(
            rawText = "Immunization Certificate\nCovishield Dose 2\nVaccination completed on 2026-11-12",
            fileName = "cert.pdf"
        )
        assertEquals(IncomingRecordType.VACCINATION, res.type)
        assertEquals("Covishield Vaccine", res.suggestedTitle)
    }
}
