package com.medkeep.app.domain

import com.medkeep.app.model.*
import java.time.LocalDate

object MedicineHistory {
    val units = linkedMapOf(
        "Tablet" to "tablets|half tablet", "Capsule" to "capsules", "Syrup" to "mL|teaspoon",
        "Oral suspension" to "mL", "Oral solution" to "mL", "Drops" to "drops|mL",
        "Injection" to "mL|vial|ampoule", "Cream" to "application|grams", "Ointment" to "application|grams",
        "Gel" to "application|grams", "Inhaler" to "puff", "Nebulizer solution" to "mL|nebule",
        "Powder" to "grams|sachet", "Sachet" to "sachet", "Suppository" to "suppository",
        "Transdermal patch" to "patch", "Nasal spray" to "spray", "Eye drops" to "drops",
        "Ear drops" to "drops", "Lotion" to "application|mL", "Other" to ""
    )
    val symptoms = "Fever|Headache|Cough|Cold|Sore throat|Body pain|Back pain|Joint pain|Acidity|Stomach pain|Nausea|Vomiting|Diarrhea|Allergy|Skin irritation|Itching|Fatigue|Other".split('|')
    private val synonyms = mapOf("high temperature" to "fever", "head pain" to "headache",
        "heartburn" to "acidity","body ache" to "body pain","common cold" to "cold",
        "acetaminophen" to "paracetamol")
    private val ignored = "what which medicine medicines did i take took taken for show previously my child's child previous was prescribed last month me in".split(' ')
    fun normalize(raw: String): String {
        val clean = raw.lowercase().replace(Regex("[^\\p{L}\\p{N}']+")," ").trim()
        return synonyms.entries.fold(clean) { text, pair -> text.replace(pair.key,pair.value) }
    }
    fun matches(m: Medicine, member: FamilyMember, query: String, rx: Prescription?, dates: List<String>,
                from: String, to: String, today: LocalDate = LocalDate.now()): Boolean {
        if (m.memberId != member.id) return false
        if (rx != null && (rx.memberId != member.id || rx.id != m.sourcePrescriptionId)) return false
        val q = normalize(query)
        if (q.split(" ").any { it == "child" || it == "child's" } && member.relationship != Relationship.CHILD) return false
        if ("prescribed" in q && m.origin != "Prescribed" && m.prescribedBy.isBlank() && rx == null) return false
        val last = "last month" in q
        val first = today.withDayOfMonth(1)
        val start = if (last) maxOf(from,first.minusMonths(1).toString()) else from
        val end = if (last) minOf(to.ifBlank { "9999" }, first.minusDays(1).toString()) else to
        val actual = q.split(" ").any { it in listOf("take","took","taken") }
        val recorded = if (actual) dates else dates + listOf(m.startDateIso,rx?.dateIso.orEmpty())
        if ((actual || start.isNotBlank() || end.isNotBlank()) &&
            recorded.none { it.isNotBlank() && it >= start && (end.isBlank() || it <= end) }) return false
        val text = normalize(listOf(m.name,m.strength,m.productJson,m.symptoms,m.purpose,m.diagnosis,m.notes,
            rx?.notes.orEmpty(),rx?.diagnosis.orEmpty(),recorded.joinToString(" ")).joinToString(" "))
        return q.split(" ").filterNot { it in ignored }.all { it in text }
    }
}
