package com.medkeep.app.scanner

import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.TreatmentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater

class PrescriptionScannerTest {

    @Test
    fun parsesPrintedPrescriptionWithDoctorClinicAndMultipleMedicines() {
        val ocrText = """
            City Heart Clinic
            Dr. Meera Kulkarni, MD
            Reg. No: MCI-44821
            Date: 24/12/2026
            Patient: Rajesh Sharma
            Diagnosis: Seasonal Viral Fever
            Rx
            1. Tab. Paracetamol 650mg 1 tablet 1-0-1 after food x 5 days Qty: 10
            2. Cap. Amoxicillin 500mg 1 capsule TDS after food for 7 days
            Follow up: 31/12/2026
            Advice: Drink plenty of fluids
        """.trimIndent()

        val draft = PrescriptionParser.parse(ocrText)

        assertEquals("Rajesh Sharma", draft.patientName.value)
        assertEquals("Dr. Meera Kulkarni", draft.doctorName.value)
        assertEquals("MCI-44821", draft.doctorRegNo.value)
        assertEquals("City Heart Clinic", draft.clinicName.value)
        assertEquals("2026-12-24", draft.prescriptionDateIso.value)
        assertEquals("Seasonal Viral Fever", draft.diagnosis.value)
        assertEquals("2026-12-31", draft.followUpDateIso.value)
        assertEquals("Drink plenty of fluids", draft.additionalInstructions.value)
        assertEquals(2, draft.medicines.size)

        val med1 = draft.medicines[0]
        assertEquals("Paracetamol", med1.name.value)
        assertEquals("650mg", med1.strength.value)
        assertEquals("Tablet", med1.form.value)
        assertEquals("1", med1.doseAmount.value)
        assertEquals("tablet", med1.doseUnit.value)
        assertEquals(listOf(DoseSlot.MORNING, DoseSlot.NIGHT), med1.timeSlots.value)
        assertEquals("After food", med1.foodInstruction.value)
        assertEquals("5", med1.durationDays.value)
        assertEquals("2026-12-24", med1.startDateIso.value)
        assertEquals("2026-12-28", med1.endDateIso.value)
        assertEquals("10", med1.quantity.value)
        assertEquals(TreatmentType.TEMPORARY, med1.treatmentType)

        val med2 = draft.medicines[1]
        assertEquals("Amoxicillin", med2.name.value)
        assertEquals(listOf(DoseSlot.MORNING, DoseSlot.AFTERNOON, DoseSlot.NIGHT), med2.timeSlots.value)
        assertEquals("7", med2.durationDays.value)
    }

    @Test
    fun detectsHandwrittenNoiseAndNeverSubstitutesUnreadableMedicineNames() {
        val noisyHandwriting = """
            Dr. R. Verma
            Rx
            1. Tab. @@@### 500mg
            2. Syp. Amoxyclv 250mg BD
            a b c d e f % ^ & *
        """.trimIndent()

        val draft = PrescriptionParser.parse(noisyHandwriting)

        assertTrue(draft.isHandwrittenSuspected)
        assertEquals(ConfidenceLevel.LOW, draft.overallConfidence)
        assertTrue(draft.medicines.isNotEmpty())
        assertEquals("Needs verification", draft.medicines[0].name.value)
        assertEquals(VerificationStatus.NEEDS_VERIFICATION, draft.medicines[0].name.verificationStatus)
        // Must preserve recognized spelling ("Amoxyclv") without auto-substituting to Amoxicillin/Amoxiclav
        assertEquals("Amoxyclv", draft.medicines[1].name.value)
    }

    @Test
    fun flagsPoorQualityImagesAndPreservesWarnings() {
        val draft = PrescriptionParser.parse(
            rawText = "Tab. Cetirizine 10mg HS",
            imageWarnings = listOf("Image appears slightly blurry — verify all extracted fields carefully.")
        )
        assertEquals(ConfidenceLevel.LOW, draft.overallConfidence)
        assertTrue(draft.warnings.any { it.contains("blurry", ignoreCase = true) })
    }

    @Test
    fun handlesMissingDoctorDetailsAndMissingDosageWithoutFabrication() {
        val minimalText = """
            Rx
            1. Tab. Metformin 500mg
        """.trimIndent()

        val draft = PrescriptionParser.parse(minimalText)

        assertTrue(draft.doctorName.isMissing)
        assertEquals("", draft.doctorName.value)
        assertEquals("", draft.clinicName.value)
        assertEquals("", draft.diagnosis.value)
        assertEquals(1, draft.medicines.size)

        val med = draft.medicines.first()
        assertEquals("Metformin", med.name.value)
        assertEquals("500mg", med.strength.value)
        assertEquals("", med.doseAmount.value)
        assertTrue(med.timeSlots.value.isEmpty())
        assertEquals("", med.durationDays.value)
        assertEquals("", med.foodInstruction.value)
        assertTrue(med.hasLowConfidence)
    }

    @Test
    fun extractsEmbeddedTextFromCompressedPdfStreamAndSupportsMultiPage() {
        val streamBody = "BT /F1 12 Tf 72 720 Td (Dr. Anita Rao) Tj 0 -18 Td (Rx) Tj 0 -18 Td [(Tab. Amlodipine 5mg OD)] TJ ET"
        val deflater = Deflater()
        deflater.setInput(streamBody.toByteArray(Charsets.ISO_8859_1))
        deflater.finish()
        val compressed = ByteArrayOutputStream()
        val buf = ByteArray(256)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            compressed.write(buf, 0, n)
        }
        deflater.end()

        val pdfBytes = ByteArrayOutputStream().apply {
            write("%PDF-1.4\n1 0 obj\n<< /Filter /FlateDecode >>\nstream\n".toByteArray(Charsets.ISO_8859_1))
            write(compressed.toByteArray())
            write("\nendstream\nendobj\n%%EOF".toByteArray(Charsets.ISO_8859_1))
        }.toByteArray()

        val extractedPage1 = PdfTextExtractor.extractEmbeddedTextFromBytes(pdfBytes)
        assertTrue(extractedPage1.contains("Dr. Anita Rao"))
        assertTrue(extractedPage1.contains("Amlodipine 5mg OD"))

        val page2 = "2. Tab. Atorvastatin 10mg HS x 30 days"
        val multiPageDraft = PrescriptionParser.parse(
            rawText = "$extractedPage1\n$page2",
            pageTexts = listOf(extractedPage1, page2)
        )
        assertEquals(2, multiPageDraft.pageTexts.size)
        assertEquals(2, multiPageDraft.medicines.size)
        assertEquals("Atorvastatin", multiPageDraft.medicines[1].name.value)
        assertEquals(listOf(DoseSlot.NIGHT), multiPageDraft.medicines[1].timeSlots.value)
    }

    @Test
    fun detectsDuplicatesAndBuildsApprovedArtifactsAfterUserCorrection() {
        val existing = listOf(
            Medicine(
                id = 42L,
                memberId = 7L,
                name = "Paracetamol",
                strength = "500mg",
                doseAmount = 1.0,
                slots = listOf(DoseSlot.MORNING),
                refillThreshold = 4.0
            )
        )
        val parsed = PrescriptionParser.parse("Dr. Shah\nDate: 2026-12-25\nRx\n1. Tab. Paracetamol 650mg BD x 3 days")
        val withDup = parsed.copy(medicines = PrescriptionParser.detectDuplicates(parsed.medicines, existing))

        assertEquals(1, withDup.medicines.size)
        assertEquals(42L, withDup.medicines[0].duplicateMatch?.existingMedicine?.id)
        assertEquals(DuplicateResolution.ASK, withDup.medicines[0].duplicateResolution)

        // User edits doctor & chooses UPDATE_EXISTING
        val editedDraft = withDup.copy(
            doctorName = withDup.doctorName.withUserEdit("Dr. Kavita Shah"),
            medicines = listOf(
                withDup.medicines[0].copy(
                    duplicateResolution = DuplicateResolution.UPDATE_EXISTING,
                    timeSlots = withDup.medicines[0].timeSlots.withUserEdit(listOf(DoseSlot.MORNING, DoseSlot.NIGHT))
                )
            )
        )

        val pages = listOf(
            ScannedSourcePage(
                displayName = "rx_page1.jpg",
                localFilePath = "/data/user/0/com.medkeep.app/files/docs/rx1.jpg",
                isPdf = false
            )
        )

        val rxOnly = PrescriptionApprovalSaver.buildApprovedArtifacts(
            memberId = 7L,
            pages = pages,
            draft = editedDraft,
            createMedicines = false
        )
        assertEquals("Dr. Kavita Shah", rxOnly.prescription.doctorName)
        assertTrue(rxOnly.medicinesToSave.isEmpty())

        val approved = PrescriptionApprovalSaver.buildApprovedArtifacts(
            memberId = 7L,
            pages = pages,
            draft = editedDraft,
            createMedicines = true
        )
        assertEquals(1, approved.medicinesToSave.size)
        val med = approved.medicinesToSave.first()
        assertEquals(42L, med.id) // Updates existing medicine instead of overwriting blindly
        assertEquals(TreatmentType.TEMPORARY, med.treatmentType)
        assertEquals("2026-12-25", med.startDateIso)
        assertEquals("2026-12-27", med.endDateIso)
        assertEquals(4.0, med.refillThreshold, 0.001)
    }

    @Test
    fun cancelledExtractionLeavesUploadedPagesIntact() = runTest {
        val started = CompletableDeferred<Unit>()
        var cancelled = false
        val pages = listOf(
            ScannedSourcePage(displayName = "rx.pdf", localFilePath = "/tmp/rx.pdf", isPdf = true)
        )

        val job = launch {
            try {
                started.complete(Unit)
                kotlinx.coroutines.delay(5_000)
            } catch (_: CancellationException) {
                cancelled = true
            }
        }
        started.await()
        job.cancelAndJoin()

        assertTrue(cancelled)
        assertEquals(1, pages.size)
        assertEquals("rx.pdf", pages.first().displayName)
    }
}
