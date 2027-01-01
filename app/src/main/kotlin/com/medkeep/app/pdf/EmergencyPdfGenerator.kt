package com.medkeep.app.pdf

import android.content.Context
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.Vaccination
import java.io.File
import java.time.LocalDate

object EmergencyPdfGenerator {

    fun generate(
        context: Context,
        member: FamilyMember,
        activeMedicines: List<Medicine>,
        prescriptions: List<Prescription>,
        labReports: List<LabReport>,
        vaccinations: List<Vaccination>,
        today: LocalDate = LocalDate.now()
    ): File {
        val file = File(
            File(context.cacheDir, "exports").apply { mkdirs() },
            "medkeep-summary-${member.id}-$today.pdf"
        )
        return Report("Doctor visit summary", member.name, today, badgeText = "MEDICAL ID & SUMMARY").use { report ->
            with(report) {
                statCards(
                    listOf(
                        PdfStatCard("Blood Group", member.bloodGroup.label, member.relationship.label, redBg, redFg, redBorder),
                        PdfStatCard("Age", member.age?.let { "$it yrs" } ?: "—", "Profile", blueBg, blueFg, blueBorder),
                        PdfStatCard("Active Meds", "${activeMedicines.size}", "Current", greenBg, greenFg, greenBorder),
                        PdfStatCard("Records", "${prescriptions.size + labReports.size + vaccinations.size}", "Rx / Labs / Vax", tealSoft, teal, tealBorder)
                    )
                )

                val allergyMissing = member.allergies.isBlank()
                val hasAllergy = !allergyMissing && !member.allergies.equals("None known", ignoreCase = true)
                when {
                    hasAllergy -> callout("Known Allergies", member.allergies, redBg, redBorder, redFg)
                    allergyMissing -> callout("Allergy Information", "Not recorded — confirm with patient before prescribing.", amberBg, amberBorder, amberFg)
                    else -> callout("Allergies", "No known allergies recorded.", greenBg, greenBorder, greenFg)
                }

                if (member.chronicConditions.isNotBlank()) {
                    callout("Chronic Conditions", member.chronicConditions, blueBg, blueBorder, blueFg)
                }

                twoColumnCard(
                    leftTitle = "Primary Doctor",
                    leftBody = listOf(member.primaryDoctor, member.doctorPhone).filter(String::isNotBlank).joinToString("  •  ").ifBlank { "Not recorded" },
                    rightTitle = "Emergency Contact",
                    rightBody = listOf(member.emergencyContactName, member.emergencyContactPhone).filter(String::isNotBlank).joinToString("  •  ").ifBlank { "Not recorded" }
                )

                section("Active medications", "${activeMedicines.size}")
                if (activeMedicines.isEmpty()) {
                    text("No active medications recorded.", shade = muted)
                } else {
                    tableHeader(
                        listOf(
                            "Medicine & Form" to 170f,
                            "Dose & Schedule" to 165f,
                            "Stock" to 90f,
                            "Prescribed By" to 98f
                        )
                    )
                    activeMedicines.forEachIndexed { idx, m ->
                        tableRow(
                            index = idx,
                            cells = listOf(
                                listOf(m.name, m.strength).filter(String::isNotBlank).joinToString(" ") to 170f,
                                listOf("${MedKeepRules.formatAmount(m.doseAmount)} ${m.unit}", m.slots.joinToString("/") { it.label }).joinToString(" · ") to 165f,
                                "${MedKeepRules.formatAmount(m.stockCount)} left" to 90f,
                                m.prescribedBy.ifBlank { "—" } to 98f
                            ),
                            accentColor = ink
                        )
                    }
                }

                section("Prescriptions", "${prescriptions.size}", accent = blueFg, badgeBg = blueBg)
                if (prescriptions.isEmpty()) {
                    text("No prescriptions saved.", shade = muted)
                } else {
                    prescriptions.forEach { rx ->
                        val doctor = if (rx.doctorName.startsWith("Dr.", true)) rx.doctorName else "Dr. ${rx.doctorName}"
                        val details = listOf(rx.clinicName, rx.diagnosis, rx.notes)
                            .filter(String::isNotBlank).joinToString("  ·  ")
                        val followBadge = rx.followUpDateIso.takeIf(String::isNotBlank)?.let {
                            PdfBadge("F/U $it", blueBg, blueFg, blueBorder)
                        }
                        row("${rx.dateIso}   $doctor", details.ifBlank { "No diagnosis notes" }, badge = followBadge)
                    }
                }

                section("Lab reports", "${labReports.size}", accent = teal, badgeBg = tealSoft)
                if (labReports.isEmpty()) {
                    text("No lab reports saved.", shade = muted)
                } else {
                    labReports.forEach { lab ->
                        row(
                            "${lab.dateIso}   ${lab.testName}",
                            listOf(lab.labName, lab.keyFindings).filter(String::isNotBlank).joinToString("  ·  ").ifBlank { "No findings noted" }
                        )
                    }
                }

                section("Vaccinations", "${vaccinations.size}", accent = greenFg, badgeBg = greenBg)
                if (vaccinations.isEmpty()) {
                    text("No vaccinations recorded.", shade = muted)
                } else {
                    vaccinations.forEach { vax ->
                        val status = MedKeepRules.vaccineStatus(vax)
                        val details = listOf(
                            vax.doseLabel,
                            vax.facility,
                            vax.notes,
                            vax.nextDueDateIso.takeIf(String::isNotBlank)?.let { "Next due $it" }.orEmpty()
                        ).filter(String::isNotBlank).joinToString("  ·  ")
                        row("${vax.givenDateIso}   ${vax.vaccineName}", details, badge = vaccineBadge(status.label))
                    }
                }

                save(file)
            }
        }
    }
}
