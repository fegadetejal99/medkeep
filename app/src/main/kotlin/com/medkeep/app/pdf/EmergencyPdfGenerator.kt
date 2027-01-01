package com.medkeep.app.pdf

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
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
        val file = File(File(context.cacheDir, "exports").apply { mkdirs() },
            "medkeep-summary-${member.id}-$today.pdf")
        return Report("Doctor visit summary", member.name, today).use { report ->
            with(report) {
                text(listOfNotNull(member.relationship.label, member.age?.let { "$it yrs" },
                    "Blood group ${member.bloodGroup.label}").joinToString("   ·   "))
                section("Emergency information")
                row("Allergies", member.allergies.ifBlank { "None recorded" }, member.allergies.isNotBlank())
                if (member.chronicConditions.isNotBlank()) row("Conditions", member.chronicConditions)
                row("Primary doctor", "${member.primaryDoctor}  ${member.doctorPhone}".trim().ifEmpty { "Not recorded" })
                row("Emergency contact", "${member.emergencyContactName}  ${member.emergencyContactPhone}".trim().ifEmpty { "Not recorded" })
                section("Active medications   /   ${activeMedicines.size}")
                activeMedicines.forEach { medicine(it) }
                section("Prescriptions   /   ${prescriptions.size}")
                prescriptions.forEach { row("${it.dateIso}   ${it.doctorName}", listOf(it.clinicName,it.diagnosis,it.notes,
                    it.followUpDateIso.takeIf(String::isNotBlank)?.let { d -> "Follow-up $d" }.orEmpty()).filter(String::isNotBlank).joinToString(" · ")) }
                section("Lab reports   /   ${labReports.size}")
                labReports.forEach { row("${it.dateIso}   ${it.testName}", "${it.labName}  ${it.keyFindings}") }
                section("Vaccinations   /   ${vaccinations.size}")
                vaccinations.forEach { row("${it.givenDateIso}   ${it.vaccineName}", "${it.doseLabel}  ${it.facility}  ${it.notes} " +
                    it.nextDueDateIso.takeIf(String::isNotBlank)?.let { d -> "Next due $d" }.orEmpty()) }
                save(file)
            }
        }
    }
}
