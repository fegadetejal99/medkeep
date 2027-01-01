package com.medkeep.app.domain

import com.medkeep.app.data.MedKeepSnapshot
import com.medkeep.app.model.AppTab
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.RecordFilter

enum class SearchSection(val label: String) {
    MEDICINES("Medicines"),
    PRESCRIPTIONS("Prescriptions"),
    LAB_REPORTS("Lab reports"),
    VACCINATIONS("Vaccinations"),
    FAMILY("Family")
}

data class GlobalSearchHit(
    val section: SearchSection,
    val id: String,
    val title: String,
    val subtitle: String,
    val memberId: Long,
    val targetTab: AppTab,
    val recordFilter: RecordFilter? = null
)

object GlobalSearchEngine {
    fun search(
        snapshot: MedKeepSnapshot,
        authorizedMembers: List<FamilyMember>,
        rawQuery: String
    ): Map<SearchSection, List<GlobalSearchHit>> {
        val q = rawQuery.trim().lowercase()
        if (q.length < 2) return emptyMap()
        val memberMap = authorizedMembers.associateBy { it.id }

        val meds = snapshot.medicines.mapNotNull { med ->
            val owner = memberMap[med.memberId] ?: return@mapNotNull null
            val haystack = listOf(med.name, med.strength, med.form, med.symptoms, med.purpose, med.diagnosis, med.notes, med.prescribedBy)
                .joinToString(" ").lowercase()
            val fuzzyHit = q.length >= 4 && FuzzyMedicineMatcher.scoreMatch(q, med.name, med.symptoms, med.strength) != null
            if (!haystack.contains(q) && !fuzzyHit) return@mapNotNull null
            GlobalSearchHit(
                section = SearchSection.MEDICINES,
                id = "med_${med.id}",
                title = listOf(med.name, med.strength).filter(String::isNotBlank).joinToString(" "),
                subtitle = listOf(owner.name, med.courseStatus(), med.symptoms.replace("|", ", "))
                    .filter(String::isNotBlank).joinToString(" · "),
                memberId = owner.id,
                targetTab = AppTab.MEDS
            )
        }

        val prescriptions = snapshot.prescriptions.mapNotNull { rx ->
            val owner = memberMap[rx.memberId] ?: return@mapNotNull null
            val haystack = listOf(rx.doctorName, rx.clinicName, rx.diagnosis, rx.notes, rx.dateIso)
                .joinToString(" ").lowercase()
            if (!haystack.contains(q)) return@mapNotNull null
            GlobalSearchHit(
                section = SearchSection.PRESCRIPTIONS,
                id = "rx_${rx.id}",
                title = if (rx.doctorName.startsWith("Dr.", true)) rx.doctorName else "Dr. ${rx.doctorName}",
                subtitle = listOf(owner.name, rx.dateIso, rx.diagnosis).filter(String::isNotBlank).joinToString(" · "),
                memberId = owner.id,
                targetTab = AppTab.RECORDS,
                recordFilter = RecordFilter.PRESCRIPTIONS
            )
        }

        val labs = snapshot.labReports.mapNotNull { lab ->
            val owner = memberMap[lab.memberId] ?: return@mapNotNull null
            val haystack = listOf(lab.testName, lab.labName, lab.keyFindings, lab.dateIso)
                .joinToString(" ").lowercase()
            if (!haystack.contains(q)) return@mapNotNull null
            GlobalSearchHit(
                section = SearchSection.LAB_REPORTS,
                id = "lab_${lab.id}",
                title = lab.testName,
                subtitle = listOf(owner.name, lab.dateIso, lab.labName).filter(String::isNotBlank).joinToString(" · "),
                memberId = owner.id,
                targetTab = AppTab.RECORDS,
                recordFilter = RecordFilter.LAB_REPORTS
            )
        }

        val vaccines = snapshot.vaccinations.mapNotNull { vax ->
            val owner = memberMap[vax.memberId] ?: return@mapNotNull null
            val haystack = listOf(vax.vaccineName, vax.doseLabel, vax.facility, vax.notes)
                .joinToString(" ").lowercase()
            if (!haystack.contains(q)) return@mapNotNull null
            GlobalSearchHit(
                section = SearchSection.VACCINATIONS,
                id = "vax_${vax.id}",
                title = vax.vaccineName,
                subtitle = listOf(owner.name, vax.doseLabel, vax.givenDateIso).filter(String::isNotBlank).joinToString(" · "),
                memberId = owner.id,
                targetTab = AppTab.RECORDS,
                recordFilter = RecordFilter.VACCINES
            )
        }

        val family = authorizedMembers.filter { m ->
            listOf(m.name, m.relationship.label, m.allergies, m.chronicConditions, m.primaryDoctor)
                .joinToString(" ").lowercase().contains(q)
        }.map { m ->
            GlobalSearchHit(
                section = SearchSection.FAMILY,
                id = "mem_${m.id}",
                title = m.name,
                subtitle = listOf(m.relationship.label, m.bloodGroup.label).filter { it.isNotBlank() && it != "Unknown" }.joinToString(" · "),
                memberId = m.id,
                targetTab = AppTab.TODAY
            )
        }

        return linkedMapOf<SearchSection, List<GlobalSearchHit>>().apply {
            if (meds.isNotEmpty()) put(SearchSection.MEDICINES, meds)
            if (prescriptions.isNotEmpty()) put(SearchSection.PRESCRIPTIONS, prescriptions)
            if (labs.isNotEmpty()) put(SearchSection.LAB_REPORTS, labs)
            if (vaccines.isNotEmpty()) put(SearchSection.VACCINATIONS, vaccines)
            if (family.isNotEmpty()) put(SearchSection.FAMILY, family)
        }
    }
}
