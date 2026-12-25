package com.medkeep.app.scanner

import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.TreatmentType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Clinical-safe structured prescription parser.
 *
 * Strictly avoids fabricating missing values or guessing/substituting medicine names.
 * Uncertain or unreadable fields are flagged with LOW confidence and NEEDS_VERIFICATION.
 */
object PrescriptionParser {

    private val STRENGTH_REGEX = Regex(
        """\b\d+(?:\.\d+)?(?:/\d+(?:\.\d+)?)?\s*(?:mg|mcg|ug|g|gm|ml|iu|%|w/v|w/w)\b""",
        RegexOption.IGNORE_CASE
    )
    private val FORM_PREFIX_REGEX = Regex(
        """^(?:\d+[.)]\s*)?(tab\.?|tablet|tablets|cap\.?|capsule|capsules|syp\.?|syrup|susp\.?|suspension|inj\.?|injection|drop|drops|oint\.?|ointment|cream|gel|inhaler|respules?|powder|sachet|patch)\b""",
        RegexOption.IGNORE_CASE
    )
    private val PATTERN_DASH_FREQ = Regex("""\b([0-9](?:\s*[-/]\s*[0-9]){2,3})\b""")
    private val DURATION_REGEX = Regex(
        """\b(?:for|x|×)?\s*(\d{1,3})\s*(days?|d|weeks?|wks?|w|months?|mos?|m)\b""",
        RegexOption.IGNORE_CASE
    )
    private val QUANTITY_REGEX = Regex(
        """\b(?:qty|quantity|disp|#)\s*[:.]?\s*(\d{1,3})\b|\b(\d{1,3})\s*(?:tabs?|tablets|caps?|capsules|bottles?|strips?|vials?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val DOSE_AMOUNT_REGEX = Regex(
        """\b(\d+(?:\.\d+)?|half|1/2)\s*(tablets?|tabs?|capsules?|caps?|ml|drops?|puffs?|teaspoons?|tsp|units?|sachets?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val REG_NO_REGEX = Regex(
        """(?:reg(?:istration)?\.?\s*(?:no\.?|#)?|mci|nmc|lic(?:ense)?\.?\s*(?:no\.?)?)\s*[:.\-]?\s*([A-Z0-9\-/]{3,20})""",
        RegexOption.IGNORE_CASE
    )

    fun parse(
        rawText: String,
        pageTexts: List<String> = listOf(rawText),
        imageWarnings: List<String> = emptyList()
    ): ExtractedPrescriptionDraft {
        val cleanedLines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }
        val warnings = imageWarnings.toMutableList()
        val handwritten = detectHandwritingOrNoise(cleanedLines)
        if (handwritten) {
            warnings += "Handwriting or low clarity detected — verify all medicine names and dosages carefully."
        }
        if (cleanedLines.isEmpty()) {
            warnings += "No readable text was detected. You can retry with a clearer photo or enter details manually."
        }

        val patientField = extractLabeledField(
            cleanedLines,
            listOf("patient name", "patient", "pt name", "pt.", "name")
        )
        val doctorField = extractDoctorField(cleanedLines)
        val regNoField = extractRegNoField(cleanedLines)
        val clinicField = extractClinicField(cleanedLines, doctorField.sourceText)
        val rxDateField = extractDateField(
            cleanedLines,
            listOf("date", "dt", "rx date", "visit date"),
            fallbackScanAnyDate = true
        )
        val diagnosisField = extractLabeledField(
            cleanedLines,
            listOf("diagnosis", "provisional diagnosis", "dx", "c/o", "complaints", "impression")
        )
        val followUpField = extractDateField(
            cleanedLines,
            listOf("follow up", "follow-up", "f/u", "review", "next visit"),
            fallbackScanAnyDate = false
        )
        val instructionsField = extractLabeledField(
            cleanedLines,
            listOf("advice", "general instructions", "instructions", "notes", "precautions")
        )

        val parsedMeds = extractMedicines(
            lines = cleanedLines,
            rxDateIso = rxDateField.value,
            handwritten = handwritten
        )

        if (parsedMeds.isEmpty() && cleanedLines.isNotEmpty()) {
            warnings += "No structured medicine lines were recognized automatically. Add medicines manually below if needed."
        }

        val overall = computeOverallConfidence(
            cleanedLines = cleanedLines,
            doctor = doctorField,
            medicines = parsedMeds,
            handwritten = handwritten,
            hasImageWarnings = imageWarnings.isNotEmpty()
        )

        return ExtractedPrescriptionDraft(
            patientName = patientField,
            doctorName = doctorField,
            doctorRegNo = regNoField,
            clinicName = clinicField,
            prescriptionDateIso = rxDateField,
            diagnosis = diagnosisField,
            followUpDateIso = followUpField,
            additionalInstructions = instructionsField,
            medicines = parsedMeds,
            rawOcrText = rawText,
            pageTexts = pageTexts,
            overallConfidence = overall,
            warnings = warnings.distinct(),
            isHandwrittenSuspected = handwritten
        )
    }

    fun detectDuplicates(
        drafts: List<ExtractedMedicineDraft>,
        existingMedicines: List<Medicine>
    ): List<ExtractedMedicineDraft> {
        return drafts.map { draft ->
            val candidateName = normalizeMedName(draft.name.value)
            if (candidateName.isBlank() || candidateName == "needs verification") {
                draft.copy(duplicateMatch = null)
            } else {
                val match = existingMedicines.firstOrNull { existing ->
                    normalizeMedName(existing.name) == candidateName
                }
                if (match != null) {
                    val strengthInfo = if (match.strength.isNotBlank()) " (${match.strength})" else ""
                    draft.copy(
                        duplicateMatch = DuplicateMedicineMatch(
                            existingMedicine = match,
                            reason = "Matches existing medicine \"${match.name}$strengthInfo\""
                        )
                    )
                } else {
                    draft.copy(duplicateMatch = null)
                }
            }
        }
    }

    private fun normalizeMedName(name: String): String =
        name.lowercase(Locale.US)
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun detectHandwritingOrNoise(lines: List<String>): Boolean {
        if (lines.isEmpty()) return false
        val joined = lines.joinToString(" ")
        val nonSpace = joined.filterNot { it.isWhitespace() }
        if (nonSpace.isEmpty()) return false
        val junkCount = nonSpace.count { !it.isLetterOrDigit() && it !in ".,:/()-+%" }
        val junkRatio = junkCount.toDouble() / nonSpace.length
        val singleCharWords = joined.split(Regex("\\s+")).count { it.length == 1 && it[0].isLetter() }
        val totalWords = joined.split(Regex("\\s+")).size.coerceAtLeast(1)
        return junkRatio > 0.14 || (singleCharWords.toDouble() / totalWords) > 0.35
    }

    private fun extractLabeledField(lines: List<String>, labels: List<String>): ExtractedField<String> {
        for (line in lines) {
            val lower = line.lowercase(Locale.US)
            for (label in labels) {
                val match = Regex("""^${Regex.escape(label)}\s*[:.\-]\s*(.+)$""", RegexOption.IGNORE_CASE).find(line)
                if (match != null) {
                    val value = match.groupValues[1].trim()
                    if (value.isNotBlank()) {
                        return ExtractedField(
                            value = value,
                            confidence = ConfidenceLevel.HIGH,
                            sourceText = line,
                            verificationStatus = VerificationStatus.VERIFIED,
                            isMissing = false
                        )
                    }
                }
                if (lower.startsWith("$label ") && line.length > label.length + 2) {
                    val value = line.substring(label.length).trim(' ', ':', '-', '.')
                    if (value.isNotBlank()) {
                        return ExtractedField(
                            value = value,
                            confidence = ConfidenceLevel.MEDIUM,
                            sourceText = line,
                            verificationStatus = VerificationStatus.NEEDS_VERIFICATION,
                            isMissing = false
                        )
                    }
                }
            }
        }
        return missingField()
    }

    private fun extractDoctorField(lines: List<String>): ExtractedField<String> {
        val labeled = extractLabeledField(lines, listOf("doctor", "dr name", "prescribed by", "consultant", "physician"))
        if (!labeled.isMissing) return labeled

        for (line in lines) {
            val drMatch = Regex("""\b(Dr\.?\s+[A-Z][A-Za-z.\s]{2,40})""").find(line)
                ?: Regex("""\b(Dr\.?\s+[a-z][a-z.\s]{2,40})""", RegexOption.IGNORE_CASE).find(line)
            if (drMatch != null) {
                val rawDoc = drMatch.groupValues[1]
                    .split(",", "|", "MBBS", "MD", "MS", "BDS", "Reg")[0]
                    .trim()
                if (rawDoc.length >= 4) {
                    return ExtractedField(
                        value = rawDoc,
                        confidence = ConfidenceLevel.HIGH,
                        sourceText = line,
                        verificationStatus = VerificationStatus.VERIFIED
                    )
                }
            }
        }
        return missingField()
    }

    private fun extractRegNoField(lines: List<String>): ExtractedField<String> {
        for (line in lines) {
            val m = REG_NO_REGEX.find(line)
            if (m != null) {
                val reg = m.groupValues[1].trim()
                if (reg.isNotBlank()) {
                    return ExtractedField(
                        value = reg,
                        confidence = ConfidenceLevel.HIGH,
                        sourceText = line,
                        verificationStatus = VerificationStatus.VERIFIED
                    )
                }
            }
        }
        return missingField()
    }

    private fun extractClinicField(lines: List<String>, doctorLine: String): ExtractedField<String> {
        val labeled = extractLabeledField(lines, listOf("clinic", "hospital", "medical centre", "medical center", "centre"))
        if (!labeled.isMissing) return labeled

        val clinicKeyword = Regex("""\b(clinic|hospital|polyclinic|healthcare|medical\s+cent(?:re|er)|nursing\s+home|dispensary)\b""", RegexOption.IGNORE_CASE)
        for (line in lines.take(8)) {
            if (line == doctorLine) continue
            if (clinicKeyword.containsMatchIn(line) && line.length in 5..80) {
                return ExtractedField(
                    value = line.trim(),
                    confidence = ConfidenceLevel.MEDIUM,
                    sourceText = line,
                    verificationStatus = VerificationStatus.NEEDS_VERIFICATION
                )
            }
        }
        return missingField()
    }

    private fun extractDateField(
        lines: List<String>,
        labels: List<String>,
        fallbackScanAnyDate: Boolean
    ): ExtractedField<String> {
        for (line in lines) {
            for (label in labels) {
                if (Regex("""\b${Regex.escape(label)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(line)) {
                    val parsed = parseDateToken(line)
                    if (parsed != null) {
                        return ExtractedField(
                            value = parsed,
                            confidence = ConfidenceLevel.HIGH,
                            sourceText = line,
                            verificationStatus = VerificationStatus.VERIFIED
                        )
                    }
                }
            }
        }
        if (fallbackScanAnyDate) {
            for (line in lines.take(10)) {
                val parsed = parseDateToken(line)
                if (parsed != null) {
                    return ExtractedField(
                        value = parsed,
                        confidence = ConfidenceLevel.MEDIUM,
                        sourceText = line,
                        verificationStatus = VerificationStatus.NEEDS_VERIFICATION
                    )
                }
            }
        }
        return missingField()
    }

    internal fun parseDateToken(text: String): String? {
        // YYYY-MM-DD
        Regex("""\b(20\d{2})[-/](\d{1,2})[-/](\d{1,2})\b""").find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            val d = m.groupValues[3].toIntOrNull() ?: return@let
            return safeIsoDate(y, mo, d)
        }
        // DD/MM/YYYY or DD-MM-YYYY
        Regex("""\b(\d{1,2})[-/.](\d{1,2})[-/.](20\d{2}|\d{2})\b""").find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull() ?: return@let
            val mo = m.groupValues[2].toIntOrNull() ?: return@let
            val rawY = m.groupValues[3].toIntOrNull() ?: return@let
            val y = if (rawY < 100) 2000 + rawY else rawY
            return safeIsoDate(y, mo, d)
        }
        // DD MMM YYYY
        Regex("""\b(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*\s+(20\d{2})\b""", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val day = m.groupValues[1].padStart(2, '0')
            val mon = m.groupValues[2].take(3).lowercase(Locale.US).replaceFirstChar { it.uppercaseChar() }
            val yr = m.groupValues[3]
            return runCatching {
                LocalDate.parse("$day $mon $yr", DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US)).toString()
            }.getOrNull()
        }
        return null
    }

    private fun safeIsoDate(y: Int, m: Int, d: Int): String? =
        runCatching { LocalDate.of(y, m, d).toString() }.getOrNull()

    private fun extractMedicines(
        lines: List<String>,
        rxDateIso: String,
        handwritten: Boolean
    ): List<ExtractedMedicineDraft> {
        val results = mutableListOf<ExtractedMedicineDraft>()
        val rxStartIndex = lines.indexOfFirst {
            it.equals("Rx", ignoreCase = true) ||
                it.startsWith("Rx ", ignoreCase = true) ||
                it.startsWith("Rx:", ignoreCase = true) ||
                it.contains("Prescribed Medicines", ignoreCase = true)
        }
        val candidateLines = if (rxStartIndex >= 0) lines.drop(rxStartIndex + 1) else lines

        var i = 0
        while (i < candidateLines.size) {
            val line = candidateLines[i]
            if (isSectionFooterOrHeader(line)) {
                i++
                continue
            }
            if (looksLikeMedicineLine(line, inRxSection = rxStartIndex >= 0)) {
                val combined = buildString {
                    append(line)
                    // Attach at most 1 continuation line if it carries dosage/frequency/food cues and isn't a new medicine
                    if (i + 1 < candidateLines.size) {
                        val next = candidateLines[i + 1]
                        if (!looksLikeNewMedicineStart(next) && hasDosageOrScheduleCue(next)) {
                            append(" | ").append(next)
                            i++
                        }
                    }
                }
                parseMedicineLine(combined, rxDateIso, handwritten)?.let { results += it }
            }
            i++
        }
        return results
    }

    private fun isSectionFooterOrHeader(line: String): Boolean {
        val l = line.lowercase(Locale.US)
        return l.startsWith("follow up") || l.startsWith("follow-up") ||
            l.startsWith("next visit") || l.startsWith("signature") ||
            l.startsWith("doctor") || l.startsWith("dr.") ||
            l.startsWith("patient") || l.startsWith("diagnosis") ||
            l.startsWith("reg") || l.startsWith("date") ||
            l.startsWith("advice") || l.startsWith("instructions")
    }

    private fun looksLikeNewMedicineStart(line: String): Boolean =
        FORM_PREFIX_REGEX.containsMatchIn(line) || Regex("""^(?:\d+[.)]|[•*\-])\s+[A-Za-z]""").containsMatchIn(line)

    private fun hasDosageOrScheduleCue(line: String): Boolean =
        PATTERN_DASH_FREQ.containsMatchIn(line) ||
            DURATION_REGEX.containsMatchIn(line) ||
            Regex("""\b(od|bd|bid|tds|tid|qid|hs|sos|prn|stat|before food|after food|with meals|empty stomach|morning|night|daily)\b""", RegexOption.IGNORE_CASE)
                .containsMatchIn(line)

    private fun looksLikeMedicineLine(line: String, inRxSection: Boolean): Boolean {
        if (line.length < 3) return false
        if (FORM_PREFIX_REGEX.containsMatchIn(line)) return true
        if (Regex("""^(?:\d+[.)]|[•*\-])\s+[A-Za-z].+""").containsMatchIn(line)) return true
        if (STRENGTH_REGEX.containsMatchIn(line) && !line.contains("BP", ignoreCase = true)) return true
        if (hasDosageOrScheduleCue(line) && line.any { it.isLetter() }) return true
        if (inRxSection && line.count { it.isLetter() } >= 4 && !isSectionFooterOrHeader(line)) return true
        return false
    }

    internal fun parseMedicineLine(
        line: String,
        rxDateIso: String,
        handwritten: Boolean
    ): ExtractedMedicineDraft? {
        val working = line.replace(Regex("""^(?:\d+[.)]|[•*\-])\s*"""), "").trim()
        if (working.isBlank()) return null

        val formMatch = FORM_PREFIX_REGEX.find(working)
        val rawForm = formMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val normalizedForm = normalizeForm(rawForm)
        val afterForm = if (formMatch != null) working.removeRange(formMatch.range).trim() else working

        val strengthMatch = STRENGTH_REGEX.find(afterForm)
        val strengthValue = strengthMatch?.value?.replace(Regex("""\s+"""), "")?.trim().orEmpty()

        // Medicine name: substring before strength or before schedule/frequency cues, never auto-corrected!
        val cutoffTokens = listOfNotNull(
            strengthMatch?.range?.first,
            PATTERN_DASH_FREQ.find(afterForm)?.range?.first,
            DURATION_REGEX.find(afterForm)?.range?.first,
            Regex("""\b(od|bd|bid|tds|tid|qid|hs|sos|prn|stat|before|after|with|once|twice|thrice|daily)\b""", RegexOption.IGNORE_CASE)
                .find(afterForm)?.range?.first,
            afterForm.indexOf('|').takeIf { it >= 0 },
            afterForm.indexOf('-').takeIf { it > 2 }
        ).minOrNull() ?: afterForm.length

        val candidateName = afterForm.substring(0, cutoffTokens)
            .trim(' ', '-', ',', ':', '|', '.')
        val nameValid = candidateName.length >= 2 &&
            candidateName.count { it.isLetter() } >= 2 &&
            !isGarbledToken(candidateName)

        val nameField = if (!nameValid) {
            ExtractedField(
                value = "Needs verification",
                confidence = ConfidenceLevel.LOW,
                sourceText = line,
                verificationStatus = VerificationStatus.NEEDS_VERIFICATION,
                isMissing = true
            )
        } else {
            ExtractedField(
                value = candidateName,
                confidence = if (handwritten) ConfidenceLevel.MEDIUM else ConfidenceLevel.HIGH,
                sourceText = line,
                verificationStatus = if (handwritten) VerificationStatus.NEEDS_VERIFICATION else VerificationStatus.VERIFIED
            )
        }

        val formField = if (normalizedForm.isNotBlank()) {
            ExtractedField(normalizedForm, ConfidenceLevel.HIGH, rawForm, VerificationStatus.VERIFIED)
        } else {
            missingField()
        }

        val strengthField = if (strengthValue.isNotBlank()) {
            ExtractedField(strengthValue, ConfidenceLevel.HIGH, strengthValue, VerificationStatus.VERIFIED)
        } else {
            missingField()
        }

        // Frequency & Slots (never fabricate!)
        val (freqText, slots, freqConf, inferredType) = extractFrequencyAndSlots(working)
        val freqField = if (freqText.isNotBlank()) {
            ExtractedField(freqText, freqConf, freqText, if (freqConf == ConfidenceLevel.HIGH) VerificationStatus.VERIFIED else VerificationStatus.NEEDS_VERIFICATION)
        } else {
            missingField()
        }
        val slotsField = if (slots.isNotEmpty()) {
            ExtractedField(slots, freqConf, freqText, if (freqConf == ConfidenceLevel.HIGH) VerificationStatus.VERIFIED else VerificationStatus.NEEDS_VERIFICATION)
        } else {
            ExtractedField(emptyList(), ConfidenceLevel.LOW, "", VerificationStatus.NEEDS_VERIFICATION, isMissing = true)
        }

        // Dose amount & unit
        val doseMatch = DOSE_AMOUNT_REGEX.find(working)
        val doseAmtVal = doseMatch?.groupValues?.getOrNull(1)?.let {
            if (it.equals("half", true) || it == "1/2") "0.5" else it
        }.orEmpty()
        val doseUnitVal = doseMatch?.groupValues?.getOrNull(2)?.lowercase(Locale.US).orEmpty()
        val doseAmountField = if (doseAmtVal.isNotBlank()) {
            ExtractedField(doseAmtVal, ConfidenceLevel.HIGH, doseMatch!!.value, VerificationStatus.VERIFIED)
        } else {
            missingField()
        }
        val doseUnitField = if (doseUnitVal.isNotBlank()) {
            ExtractedField(doseUnitVal, ConfidenceLevel.HIGH, doseMatch!!.value, VerificationStatus.VERIFIED)
        } else {
            missingField()
        }

        // Food instruction
        val foodValue = extractFoodInstruction(working)
        val foodField = if (foodValue.isNotBlank()) {
            ExtractedField(foodValue, ConfidenceLevel.HIGH, foodValue, VerificationStatus.VERIFIED)
        } else {
            missingField()
        }

        // Duration & Dates
        val durMatch = DURATION_REGEX.find(working)
        val durDays = durMatch?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: return@let null
            val unit = m.groupValues[2].lowercase(Locale.US)
            when {
                unit.startsWith("w") -> n * 7
                unit.startsWith("m") -> n * 30
                else -> n
            }
        }
        val durationField = if (durDays != null && durDays > 0) {
            ExtractedField(durDays.toString(), ConfidenceLevel.HIGH, durMatch.value, VerificationStatus.VERIFIED)
        } else {
            missingField()
        }

        val startIso = if (durDays != null && rxDateIso.isNotBlank()) rxDateIso else ""
        val endIso = if (durDays != null && rxDateIso.isNotBlank()) {
            runCatching { LocalDate.parse(rxDateIso).plusDays((durDays - 1).coerceAtLeast(0).toLong()).toString() }.getOrDefault("")
        } else ""
        val startField = if (startIso.isNotBlank()) ExtractedField(startIso, ConfidenceLevel.MEDIUM, rxDateIso, VerificationStatus.NEEDS_VERIFICATION) else missingField()
        val endField = if (endIso.isNotBlank()) ExtractedField(endIso, ConfidenceLevel.MEDIUM, durMatch?.value.orEmpty(), VerificationStatus.NEEDS_VERIFICATION) else missingField()

        // Quantity
        val qtyMatch = QUANTITY_REGEX.find(working)
        val qtyStr = qtyMatch?.let { m -> m.groupValues[1].ifBlank { m.groupValues[2] } }.orEmpty()
        val qtyField = if (qtyStr.isNotBlank()) {
            ExtractedField(qtyStr, ConfidenceLevel.HIGH, qtyMatch!!.value, VerificationStatus.VERIFIED)
        } else {
            missingField()
        }

        val finalTreatmentType = when {
            inferredType == TreatmentType.PRN -> TreatmentType.PRN
            inferredType == TreatmentType.ONE_TIME -> TreatmentType.ONE_TIME
            durDays != null -> TreatmentType.TEMPORARY
            else -> TreatmentType.REGULAR
        }

        return ExtractedMedicineDraft(
            name = nameField,
            strength = strengthField,
            form = formField,
            doseAmount = doseAmountField,
            doseUnit = doseUnitField,
            frequencyText = freqField,
            timeSlots = slotsField,
            foodInstruction = foodField,
            durationDays = durationField,
            startDateIso = startField,
            endDateIso = endField,
            quantity = qtyField,
            additionalInstructions = missingField(),
            treatmentType = finalTreatmentType,
            rawLineText = line
        )
    }

    private fun isGarbledToken(token: String): Boolean {
        val letters = token.count { it.isLetter() }
        val weird = token.count { !it.isLetterOrDigit() && it !in " -./()+%" }
        return letters == 0 || weird > token.length / 3
    }

    private fun normalizeForm(raw: String): String = when (raw.lowercase(Locale.US).trimEnd('.')) {
        "tab", "tablet", "tablets" -> "Tablet"
        "cap", "capsule", "capsules" -> "Capsule"
        "syp", "syrup", "susp", "suspension" -> "Syrup"
        "inj", "injection" -> "Injection"
        "drop", "drops" -> "Drops"
        "oint", "ointment", "cream", "gel" -> "Topical"
        "inhaler", "respule", "respules" -> "Inhaler"
        "powder", "sachet" -> "Powder"
        "patch" -> "Patch"
        else -> ""
    }

    private data class FreqParseResult(
        val label: String,
        val slots: List<DoseSlot>,
        val confidence: ConfidenceLevel,
        val treatmentType: TreatmentType
    )

    private fun extractFrequencyAndSlots(text: String): FreqParseResult {
        PATTERN_DASH_FREQ.find(text)?.let { m ->
            val raw = m.groupValues[1].replace(" ", "")
            val parts = raw.split('-', '/').mapNotNull { it.toIntOrNull() }
            if (parts.size == 3) {
                val slots = buildList {
                    if (parts[0] > 0) add(DoseSlot.MORNING)
                    if (parts[1] > 0) add(DoseSlot.AFTERNOON)
                    if (parts[2] > 0) add(DoseSlot.NIGHT)
                }
                if (slots.isNotEmpty()) return FreqParseResult(raw, slots, ConfidenceLevel.HIGH, TreatmentType.REGULAR)
            } else if (parts.size == 4) {
                val slots = buildList {
                    if (parts[0] > 0) add(DoseSlot.MORNING)
                    if (parts[1] > 0) add(DoseSlot.AFTERNOON)
                    if (parts[2] > 0) add(DoseSlot.EVENING)
                    if (parts[3] > 0) add(DoseSlot.NIGHT)
                }
                if (slots.isNotEmpty()) return FreqParseResult(raw, slots, ConfidenceLevel.HIGH, TreatmentType.REGULAR)
            }
        }

        val lower = text.lowercase(Locale.US)
        return when {
            Regex("""\b(sos|prn|as needed|when required)\b""").containsMatchIn(lower) ->
                FreqParseResult("As needed (SOS)", listOf(DoseSlot.AS_NEEDED), ConfidenceLevel.HIGH, TreatmentType.PRN)
            Regex("""\bstat\b|\bonce only\b""").containsMatchIn(lower) ->
                FreqParseResult("Once (STAT)", listOf(DoseSlot.MORNING), ConfidenceLevel.MEDIUM, TreatmentType.ONE_TIME)
            Regex("""\b(qid|four times)\b""").containsMatchIn(lower) ->
                FreqParseResult("4 times daily (QID)", listOf(DoseSlot.MORNING, DoseSlot.AFTERNOON, DoseSlot.EVENING, DoseSlot.NIGHT), ConfidenceLevel.HIGH, TreatmentType.REGULAR)
            Regex("""\b(tds|tid|thrice daily|3 times)\b""").containsMatchIn(lower) ->
                FreqParseResult("3 times daily (TDS)", listOf(DoseSlot.MORNING, DoseSlot.AFTERNOON, DoseSlot.NIGHT), ConfidenceLevel.HIGH, TreatmentType.REGULAR)
            Regex("""\b(bd|bid|twice daily|2 times)\b""").containsMatchIn(lower) ->
                FreqParseResult("Twice daily (BD)", listOf(DoseSlot.MORNING, DoseSlot.NIGHT), ConfidenceLevel.HIGH, TreatmentType.REGULAR)
            Regex("""\b(hs|bedtime|at night|night only)\b""").containsMatchIn(lower) ->
                FreqParseResult("At night (HS)", listOf(DoseSlot.NIGHT), ConfidenceLevel.HIGH, TreatmentType.REGULAR)
            Regex("""\b(od|once daily|once a day|daily)\b""").containsMatchIn(lower) ->
                FreqParseResult("Once daily (OD)", listOf(DoseSlot.MORNING), ConfidenceLevel.MEDIUM, TreatmentType.REGULAR)
            else -> FreqParseResult("", emptyList(), ConfidenceLevel.LOW, TreatmentType.REGULAR)
        }
    }

    private fun extractFoodInstruction(text: String): String {
        val lower = text.lowercase(Locale.US)
        return when {
            Regex("""\b(before food|before meals?|ac|empty stomach)\b""").containsMatchIn(lower) ->
                if (lower.contains("empty stomach")) "Empty stomach" else "Before food"
            Regex("""\b(after food|after meals?|pc)\b""").containsMatchIn(lower) -> "After food"
            Regex("""\bwith meals?\b|\bwith food\b""").containsMatchIn(lower) -> "With meals"
            else -> ""
        }
    }

    private fun computeOverallConfidence(
        cleanedLines: List<String>,
        doctor: ExtractedField<String>,
        medicines: List<ExtractedMedicineDraft>,
        handwritten: Boolean,
        hasImageWarnings: Boolean
    ): ConfidenceLevel {
        if (cleanedLines.isEmpty() || handwritten || hasImageWarnings) return ConfidenceLevel.LOW
        if (medicines.isEmpty()) return ConfidenceLevel.LOW
        val lowMedCount = medicines.count { it.hasLowConfidence }
        return when {
            lowMedCount == 0 && !doctor.isMissing -> ConfidenceLevel.HIGH
            lowMedCount <= medicines.size / 2 -> ConfidenceLevel.MEDIUM
            else -> ConfidenceLevel.LOW
        }
    }

    private fun missingField(): ExtractedField<String> = ExtractedField(
        value = "",
        confidence = ConfidenceLevel.LOW,
        sourceText = "",
        verificationStatus = VerificationStatus.NEEDS_VERIFICATION,
        isMissing = true
    )
}
