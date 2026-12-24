package com.medkeep.app.domain

import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.StockStatus
import com.medkeep.app.model.Vaccination
import com.medkeep.app.model.VaccineStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import kotlin.math.floor
import kotlin.math.roundToInt

object MedKeepRules {

    private val DISPLAY_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy")

    fun formatAmount(value: Double): String {
        val safe = if (value < 0.0) 0.0 else value
        return if (safe % 1.0 == 0.0) {
            safe.roundToInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.1f", safe).trimEnd('0').trimEnd('.')
        }
    }

    fun formatDisplayDate(isoDate: String): String {
        val parsed = parseDateOrNull(isoDate) ?: return isoDate
        return parsed.format(DISPLAY_DATE)
    }

    fun parseDateOrNull(isoDate: String): LocalDate? =
        if (isoDate.isBlank()) null
        else try {
            LocalDate.parse(isoDate.trim())
        } catch (_: DateTimeParseException) {
            null
        }

    fun scheduledDosesPerDay(medicine: Medicine): Int =
        medicine.slots.count { it != DoseSlot.AS_NEEDED }

    fun dailyConsumption(medicine: Medicine): Double =
        scheduledDosesPerDay(medicine) * medicine.doseAmount.coerceAtLeast(0.0)

    fun estimatedDaysRemaining(medicine: Medicine): Int? {
        if (medicine.stockCount <= 0.0) return 0
        val daily = dailyConsumption(medicine)
        if (daily <= 0.0) return null
        return floor(medicine.stockCount / daily).toInt()
    }

    fun stockStatus(medicine: Medicine): StockStatus {
        if (medicine.stockCount <= 0.0) return StockStatus.EMPTY
        val daysLeft = estimatedDaysRemaining(medicine)
        if (medicine.stockCount <= medicine.doseAmount || (daysLeft != null && daysLeft <= 2)) {
            return StockStatus.CRITICAL
        }
        if (medicine.stockCount <= medicine.refillThreshold || (daysLeft != null && daysLeft <= 5)) {
            return StockStatus.LOW
        }
        return StockStatus.OK
    }

    fun stockBadgeText(medicine: Medicine): String {
        val qty = formatAmount(medicine.stockCount)
        val days = estimatedDaysRemaining(medicine)
        return when (stockStatus(medicine)) {
            StockStatus.EMPTY -> "Out of stock"
            StockStatus.CRITICAL, StockStatus.LOW -> "$qty left - refill soon"
            StockStatus.OK -> if (days != null) "$qty left (~${days}d)" else "$qty left"
        }
    }

    fun isLowStock(medicine: Medicine): Boolean =
        medicine.active && stockStatus(medicine) != StockStatus.OK

    fun vaccineStatus(vaccination: Vaccination, today: LocalDate = LocalDate.now()): VaccineStatus {
        val nextDue = parseDateOrNull(vaccination.nextDueDateIso) ?: return VaccineStatus.COMPLETED
        val days = ChronoUnit.DAYS.between(today, nextDue)
        return when {
            days < 0 -> VaccineStatus.OVERDUE
            days <= 30 -> VaccineStatus.DUE_SOON
            else -> VaccineStatus.UPCOMING
        }
    }

    fun initials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return "?"
        return if (parts.size == 1) {
            parts[0].take(2).uppercase()
        } else {
            "${parts.first().first()}${parts.last().first()}".uppercase()
        }
    }

    fun buildEmergencySummaryText(
        member: FamilyMember,
        activeMedicines: List<Medicine>,
        vaccinations: List<Vaccination>,
        prescriptions: List<Prescription>,
        labReports: List<LabReport>,
        today: LocalDate = LocalDate.now()
    ): String = buildString {
        appendLine("EMERGENCY MEDICAL SUMMARY")
        appendLine("-------------------------")
        appendLine("Name: ${member.name} (${member.relationship.label})")
        if (member.age != null) appendLine("Age: ${member.age} yrs")
        appendLine("Blood Group: ${member.bloodGroup.label}")
        appendLine("Allergies: ${member.allergies.ifBlank { "None recorded" }}")
        if (member.chronicConditions.isNotBlank()) {
            appendLine("Conditions: ${member.chronicConditions}")
        }
        appendLine()
        appendLine("ACTIVE MEDICATIONS (${activeMedicines.size})")
        if (activeMedicines.isEmpty()) {
            appendLine("- None recorded")
        } else {
            activeMedicines.forEach { med ->
                val title = listOf(med.name, med.strength).filter { it.isNotBlank() }.joinToString(" ")
                val slots = med.slots.joinToString(", ") { it.label }
                val dose = "${formatAmount(med.doseAmount)} ${med.unit}"
                val note = if (med.instructions.isNotBlank()) " | ${med.instructions}" else ""
                appendLine("- $title ($dose) - $slots$note")
            }
        }
        if (prescriptions.isNotEmpty()) {
            appendLine()
            appendLine("RECENT PRESCRIPTIONS")
            prescriptions.take(3).forEach { rx ->
                val diag = if (rx.diagnosis.isNotBlank()) " - ${rx.diagnosis}" else ""
                appendLine("- ${formatDisplayDate(rx.dateIso)}: Dr. ${rx.doctorName}$diag")
            }
        }
        if (labReports.isNotEmpty()) {
            appendLine()
            appendLine("RECENT LAB REPORTS")
            labReports.take(3).forEach { lab ->
                val finding = if (lab.keyFindings.isNotBlank()) " - ${lab.keyFindings}" else ""
                appendLine("- ${formatDisplayDate(lab.dateIso)}: ${lab.testName}$finding")
            }
        }
        if (vaccinations.isNotEmpty()) {
            appendLine()
            appendLine("VACCINATIONS")
            vaccinations.take(4).forEach { vax ->
                val next = if (vax.nextDueDateIso.isNotBlank()) " (Next: ${formatDisplayDate(vax.nextDueDateIso)})" else ""
                appendLine("- ${vax.vaccineName} ${vax.doseLabel} (${formatDisplayDate(vax.givenDateIso)})$next")
            }
        }
        if (member.primaryDoctor.isNotBlank() || member.doctorPhone.isNotBlank()) {
            appendLine()
            val doc = listOf(member.primaryDoctor.takeIf { it.isNotBlank() }?.let { "Dr. $it" }, member.doctorPhone.takeIf { it.isNotBlank() })
                .filterNotNull().joinToString(" | ")
            appendLine("Primary Doctor: $doc")
        }
        if (member.emergencyContactName.isNotBlank() || member.emergencyContactPhone.isNotBlank()) {
            val contact = listOf(member.emergencyContactName.takeIf { it.isNotBlank() }, member.emergencyContactPhone.takeIf { it.isNotBlank() })
                .filterNotNull().joinToString(" | ")
            appendLine("Emergency Contact: $contact")
        }
        appendLine()
        appendLine("Generated via MedKeep on ${today.format(DISPLAY_DATE)}")
    }.trimEnd()
}
