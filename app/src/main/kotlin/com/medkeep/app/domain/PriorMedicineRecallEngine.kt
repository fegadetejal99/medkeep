package com.medkeep.app.domain

import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription

data class RecallSuggestion(
    val medicine: Medicine,
    val memberName: String,
    val matchedSymptoms: List<String>,
    val totalQuerySymptoms: Int,
    val timesPrescribed: Int,
    val latestPrescription: Prescription?,
    val lastDoseIso: String?,
    val allergyWarning: String?,
    val score: Int
)

/**
 * Pure-Kotlin recall engine that surfaces previously recorded medicines matching
 * a user's selected symptoms or free-text query, ranked by symptom overlap,
 * prescription provenance, dose history, and recency.
 *
 * Strictly recall-only (never suggests unrecorded drugs) and flags allergy overlaps.
 */
object PriorMedicineRecallEngine {

    fun findMatches(
        members: List<FamilyMember>,
        selectedMemberId: Long?,
        selectedSymptoms: Set<String>,
        freeTextQuery: String,
        medicines: List<Medicine>,
        prescriptions: List<Prescription>,
        doseLogs: List<DoseLog>
    ): List<RecallSuggestion> {
        val authorizedMembers = members
            .filter { selectedMemberId == null || it.id == selectedMemberId }
            .associateBy { it.id }
        if (authorizedMembers.isEmpty()) return emptyList()

        val rxById = prescriptions.associateBy { it.id }
        val logsByMedId = doseLogs.groupBy { it.medicineId }
        val normalizedSymptoms = selectedSymptoms.map { MedicineHistory.normalize(it) }.filter { it.isNotBlank() }
        val queryTokens = MedicineHistory.normalize(freeTextQuery)
            .split(" ")
            .filter { it.length >= 2 }

        // Score every candidate medicine belonging to authorized member(s)
        data class Scored(
            val med: Medicine,
            val member: FamilyMember,
            val rx: Prescription?,
            val matched: List<String>,
            val lastDose: String?,
            val allergy: String?,
            val score: Int
        )

        val scoredList = medicines.mapNotNull { med ->
            val member = authorizedMembers[med.memberId] ?: return@mapNotNull null
            val rx = rxById[med.sourcePrescriptionId]?.takeIf { it.memberId == member.id }
            val medText = MedicineHistory.normalize(
                listOf(
                    med.name,
                    med.strength,
                    med.symptoms,
                    med.purpose,
                    med.diagnosis,
                    med.notes,
                    rx?.diagnosis.orEmpty(),
                    rx?.notes.orEmpty()
                ).joinToString(" ")
            )

            val matched = if (normalizedSymptoms.isEmpty()) {
                emptyList()
            } else {
                selectedSymptoms.filter { sym ->
                    val normSym = MedicineHistory.normalize(sym)
                    normSym.isNotBlank() && medText.contains(normSym)
                }
            }

            if (normalizedSymptoms.isNotEmpty() && matched.isEmpty()) {
                return@mapNotNull null
            }
            if (queryTokens.isNotEmpty() && queryTokens.any { !medText.contains(it) }) {
                return@mapNotNull null
            }

            val lastDose = logsByMedId[med.id]
                .orEmpty()
                .filter { it.memberId == member.id }
                .map { it.dateIso }
                .maxOrNull()

            val allergy = detectAllergyWarning(member.allergies, med)

            val score = (matched.size * 100) +
                (if (rx != null || med.origin == "Prescribed") 25 else 0) +
                (if (lastDose != null) 15 else 0) +
                (if (queryTokens.isNotEmpty()) 20 else 0)

            Scored(
                med = med,
                member = member,
                rx = rx,
                matched = matched,
                lastDose = lastDose,
                allergy = allergy,
                score = score
            )
        }

        // Group identical medicine entries (same name + strength) per member so repeats show counts
        return scoredList
            .groupBy { "${it.member.id}|${it.med.name.trim().lowercase()}|${it.med.strength.trim().lowercase()}" }
            .values
            .map { group ->
                val best = group.sortedWith(
                    compareByDescending<Scored> { it.score }
                        .thenByDescending { it.lastDose ?: it.rx?.dateIso ?: it.med.startDateIso }
                ).first()
                val latestRx = group.mapNotNull { it.rx }.maxByOrNull { it.dateIso }
                val latestDose = group.mapNotNull { it.lastDose }.maxOrNull()
                val unionMatched = group.flatMap { it.matched }.distinct()
                RecallSuggestion(
                    medicine = best.med,
                    memberName = best.member.name,
                    matchedSymptoms = unionMatched,
                    totalQuerySymptoms = selectedSymptoms.size,
                    timesPrescribed = group.size,
                    latestPrescription = latestRx,
                    lastDoseIso = latestDose,
                    allergyWarning = best.allergy,
                    score = best.score + (group.size - 1) * 10
                )
            }
            .sortedWith(
                compareByDescending<RecallSuggestion> { it.matchedSymptoms.size }
                    .thenByDescending { it.score }
                    .thenByDescending { it.lastDoseIso ?: it.latestPrescription?.dateIso ?: it.medicine.startDateIso }
            )
    }

    internal fun detectAllergyWarning(rawAllergies: String, med: Medicine): String? {
        val cleaned = rawAllergies.trim()
        if (cleaned.isBlank() || cleaned.equals("None known", ignoreCase = true)) return null
        val medLower = "${med.name} ${med.strength} ${med.productJson}".lowercase()
        val tokens = cleaned.split(Regex("[,;/|\n]+"))
            .map { it.trim() }
            .filter { it.length >= 3 }
        val hit = tokens.firstOrNull { medLower.contains(it.lowercase()) }
        return hit?.let { "Recorded allergy match: $it" }
    }
}
