package com.medkeep.app.scanner

/**
 * Auto-classifies incoming shared documents (WhatsApp/Email/Gallery) into
 * Prescription, Lab Report, or Vaccination and extracts lightweight starter fields.
 */
enum class IncomingRecordType(val label: String) {
    PRESCRIPTION("Prescription"),
    LAB_REPORT("Lab Report"),
    VACCINATION("Vaccination")
}

data class IncomingClassification(
    val type: IncomingRecordType,
    val suggestedTitle: String,
    val detectedDateIso: String? = null,
    val summaryHint: String = ""
)

object IncomingDocumentRouter {

    private val vaccineKeywords = listOf(
        "vaccine", "vaccination", "immunization", "immunisation", "booster",
        "dose 1", "dose 2", "covishield", "covaxin", "pfizer", "moderna", "flu shot", "tetanus", "hepatitis"
    )
    private val labKeywords = listOf(
        "pathology", "laboratory", "lab report", "reference range", "hemoglobin", "haemoglobin",
        "hba1c", "cholesterol", "triglycerides", "creatinine", "tsh", "cbc", "wbc", "platelet",
        "fasting blood", "glucose", "lipid profile", "urine analysis", "sample collected", "biochemistry"
    )
    private val rxKeywords = listOf(
        "rx", "prescription", "tablet", "capsule", "syrup", "mg", "bd", "tds", "od",
        "after food", "before food", "dr.", "clinic", "hospital", "follow up", "follow-up"
    )

    fun classify(rawText: String, fileName: String = ""): IncomingClassification {
        val combined = "$fileName\n$rawText".lowercase()
        val vaxScore = vaccineKeywords.count { combined.contains(it) }
        val labScore = labKeywords.count { combined.contains(it) }
        val rxScore = rxKeywords.count { combined.contains(it) }

        val type = when {
            vaxScore >= 2 && vaxScore >= labScore && vaxScore >= rxScore -> IncomingRecordType.VACCINATION
            labScore >= 2 && labScore >= rxScore -> IncomingRecordType.LAB_REPORT
            rxScore >= 1 -> IncomingRecordType.PRESCRIPTION
            labScore >= 1 -> IncomingRecordType.LAB_REPORT
            vaxScore >= 1 -> IncomingRecordType.VACCINATION
            else -> IncomingRecordType.PRESCRIPTION
        }

        val dateIso = Regex("""\b(20\d{2})[-/](0[1-9]|1[0-2])[-/](0[1-9]|[12]\d|3[01])\b""")
            .find(rawText)
            ?.let { "${it.groupValues[1]}-${it.groupValues[2]}-${it.groupValues[3]}" }

        val suggestedTitle = when (type) {
            IncomingRecordType.PRESCRIPTION -> Regex("""Dr\.?\s*[A-Za-z][A-Za-z.\s]{2,28}""")
                .find(rawText)?.value?.trim() ?: fileName.substringBeforeLast('.').ifBlank { "Shared Prescription" }
            IncomingRecordType.LAB_REPORT -> Regex("""(?i)(CBC|Lipid Profile|HbA1c|Thyroid Profile|KFT|LFT|Blood Test|X-Ray|MRI|CT Scan)""")
                .find(rawText)?.value?.trim() ?: fileName.substringBeforeLast('.').ifBlank { "Lab Report" }
            IncomingRecordType.VACCINATION -> Regex("""(?i)(Covishield|Covaxin|Pfizer|Moderna|Flu|Tetanus|Hepatitis|MMR|BCG|Polio)""")
                .find(rawText)?.value?.trim()?.let { "$it Vaccine" }
                ?: fileName.substringBeforeLast('.').ifBlank { "Vaccination Record" }
        }

        val hint = rawText.lines()
            .map { it.trim() }
            .firstOrNull { it.length in 10..90 }
            .orEmpty()

        return IncomingClassification(
            type = type,
            suggestedTitle = suggestedTitle,
            detectedDateIso = dateIso,
            summaryHint = hint
        )
    }
}
