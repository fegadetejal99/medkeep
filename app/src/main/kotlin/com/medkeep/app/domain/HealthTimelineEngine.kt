package com.medkeep.app.domain

import com.medkeep.app.data.MedKeepSnapshot

enum class TimelineCategory(val label: String) {
    PRESCRIPTION("Prescription"),
    MEDICINE("Medicine"),
    LAB("Lab Report"),
    VACCINE("Vaccination")
}

data class TimelineEvent(
    val id: String,
    val dateIso: String,
    val category: TimelineCategory,
    val title: String,
    val subtitle: String
)

object HealthTimelineEngine {
    fun buildForMember(snapshot: MedKeepSnapshot, memberId: Long): List<TimelineEvent> {
        val events = mutableListOf<TimelineEvent>()

        snapshot.prescriptions.filter { it.memberId == memberId }.forEach { rx ->
            val doc = if (rx.doctorName.startsWith("Dr.", true)) rx.doctorName else "Dr. ${rx.doctorName}"
            events.add(
                TimelineEvent(
                    id = "rx_${rx.id}",
                    dateIso = rx.dateIso,
                    category = TimelineCategory.PRESCRIPTION,
                    title = "Doctor consultation · $doc",
                    subtitle = listOf(rx.clinicName, rx.diagnosis).filter(String::isNotBlank).joinToString(" · ")
                )
            )
        }

        snapshot.medicines.filter { it.memberId == memberId }.forEach { med ->
            val label = listOf(med.name, med.strength).filter(String::isNotBlank).joinToString(" ")
            if (med.startDateIso.isNotBlank()) {
                events.add(
                    TimelineEvent(
                        id = "med_start_${med.id}",
                        dateIso = med.startDateIso,
                        category = TimelineCategory.MEDICINE,
                        title = "Started $label",
                        subtitle = listOf(med.form, med.symptoms.replace("|", ", ")).filter(String::isNotBlank).joinToString(" · ")
                    )
                )
            }
            val doneDate = med.completedOn.ifBlank { med.endDateIso }
            if (doneDate.isNotBlank() && doneDate != med.startDateIso && med.courseStatus() == "Completed") {
                events.add(
                    TimelineEvent(
                        id = "med_end_${med.id}",
                        dateIso = doneDate,
                        category = TimelineCategory.MEDICINE,
                        title = "Completed $label",
                        subtitle = med.diagnosis.ifBlank { "Course finished" }
                    )
                )
            }
        }

        snapshot.labReports.filter { it.memberId == memberId }.forEach { lab ->
            events.add(
                TimelineEvent(
                    id = "lab_${lab.id}",
                    dateIso = lab.dateIso,
                    category = TimelineCategory.LAB,
                    title = "Lab report · ${lab.testName}",
                    subtitle = listOf(lab.labName, lab.keyFindings).filter(String::isNotBlank).joinToString(" · ")
                )
            )
        }

        snapshot.vaccinations.filter { it.memberId == memberId }.forEach { vax ->
            events.add(
                TimelineEvent(
                    id = "vax_${vax.id}",
                    dateIso = vax.givenDateIso,
                    category = TimelineCategory.VACCINE,
                    title = "Vaccine · ${vax.vaccineName}",
                    subtitle = listOf(vax.doseLabel, vax.facility).filter(String::isNotBlank).joinToString(" · ")
                )
            )
        }

        return events
            .filter { it.dateIso.isNotBlank() }
            .sortedByDescending { it.dateIso }
    }
}
