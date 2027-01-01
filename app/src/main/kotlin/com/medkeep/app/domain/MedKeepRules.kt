package com.medkeep.app.domain

import com.medkeep.app.model.Caregiver
import com.medkeep.app.model.CaregiverRole
import com.medkeep.app.model.DoseLog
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

data class AdherenceDay(
    val date: LocalDate,
    val label: String,
    val scheduled: Int,
    val taken: Int
) {
    val ratio: Float get() = if (scheduled <= 0) 0f else (taken.toFloat() / scheduled.toFloat()).coerceIn(0f, 1f)
    val isComplete: Boolean get() = scheduled > 0 && taken >= scheduled
}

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

    fun isRefillAlertEnabled(medicine: Medicine): Boolean = medicine.refillThreshold > 0.0

    fun stockStatus(medicine: Medicine): StockStatus {
        if (!isRefillAlertEnabled(medicine)) return StockStatus.OK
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
        if (!isRefillAlertEnabled(medicine)) {
            return if (days != null && medicine.stockCount > 0.0) "$qty left (~${days}d)" else "$qty left"
        }
        return when (stockStatus(medicine)) {
            StockStatus.EMPTY -> "Out of stock - refill now"
            StockStatus.CRITICAL, StockStatus.LOW -> "$qty left - refill soon"
            StockStatus.OK -> if (days != null) "$qty left (~${days}d)" else "$qty left"
        }
    }

    fun isLowStock(medicine: Medicine): Boolean =
        medicine.current() && isRefillAlertEnabled(medicine) && stockStatus(medicine) != StockStatus.OK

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

    fun formatReminderTime(hour: Int, minute: Int): String {
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val period = if (hour < 12) "AM" else "PM"
        return String.format(java.util.Locale.US, "%d:%02d %s", h12, minute, period)
    }

    fun computeWeeklyAdherence(
        activeMedicines: List<Medicine>,
        logs: List<DoseLog>,
        today: LocalDate = LocalDate.now()
    ): List<AdherenceDay> {
        val dayFmt = DateTimeFormatter.ofPattern("EEE")
        return (6L downTo 0L).map { offset ->
            val date = today.minusDays(offset)
            val dateIso = date.toString()
            val scheduledSlots = activeMedicines.filter { PendingDoseEvaluator.isWithinTreatmentWindow(it,dateIso) }.flatMap { med ->
                med.slots.filter { it != DoseSlot.AS_NEEDED }.map { med.id to it }
            }
            val totalScheduled = scheduledSlots.size
            val scheduledSet = scheduledSlots.toSet()
            val takenCount = logs
                .asSequence()
                .filter { it.dateIso == dateIso && (it.medicineId to it.slot) in scheduledSet }
                .map { it.medicineId to it.slot }
                .distinct()
                .count()
            AdherenceDay(
                date = date,
                label = if (offset == 0L) "Today" else date.format(dayFmt).take(1),
                scheduled = totalScheduled,
                taken = takenCount
            )
        }
    }

    fun computeStreakDays(days: List<AdherenceDay>): Int {
        var streak = 0
        for (i in days.indices.reversed()) {
            val day = days[i]
            if (day.isComplete) {
                streak += 1
            } else if (i == days.lastIndex) {
                // Today is still in progress; keep counting yesterday's completed streak.
                continue
            } else {
                break
            }
        }
        return streak
    }

    fun visibleMembersFor(caregiver: Caregiver?, allMembers: List<FamilyMember>): List<FamilyMember> {
        if (caregiver == null || caregiver.role == CaregiverRole.OWNER || caregiver.assignedMemberIds.isEmpty()) {
            return allMembers
        }
        return allMembers.filter { it.id in caregiver.assignedMemberIds }
    }

    fun buildCareHandoffText(
        caregiver: Caregiver?,
        member: FamilyMember,
        activeMedicines: List<Medicine>,
        todayLogs: List<DoseLog>,
        today: LocalDate = LocalDate.now()
    ): String = buildString {
        appendLine("MEDKEEP CARE HANDOFF")
        appendLine("--------------------")
        appendLine("Patient: ${member.name} (${member.relationship.label})")
        appendLine("Date: ${today.format(DISPLAY_DATE)}")
        if (caregiver != null) appendLine("Shared by: ${caregiver.name} (${caregiver.role.label})")
        appendLine()
        val scheduled = activeMedicines.flatMap { med ->
            med.slots.filter { it != DoseSlot.AS_NEEDED }.map { med to it }
        }
        val taken = scheduled.filter { (med, slot) -> todayLogs.any { it.medicineId == med.id && it.slot == slot } }
        val pending = scheduled.filterNot { (med, slot) -> todayLogs.any { it.medicineId == med.id && it.slot == slot } }
        appendLine("TAKEN TODAY (${taken.size})")
        if (taken.isEmpty()) {
            appendLine("- None logged yet")
        } else {
            taken.forEach { (med, slot) ->
                val log = todayLogs.firstOrNull { it.medicineId == med.id && it.slot == slot }
                val by = log?.takenByName?.takeIf { it.isNotBlank() }?.let { " (by $it)" } ?: ""
                appendLine("- ${slot.label}: ${med.name}$by")
            }
        }
        appendLine()
        appendLine("STILL PENDING (${pending.size})")
        if (pending.isEmpty()) {
            appendLine("- All scheduled doses complete!")
        } else {
            pending.forEach { (med, slot) ->
                appendLine("- ${slot.label}: ${med.name} (${formatAmount(med.doseAmount)} ${med.unit})")
            }
        }
        val low = activeMedicines.filter { isLowStock(it) }
        if (low.isNotEmpty()) {
            appendLine()
            appendLine("LOW STOCK REFILLS")
            low.forEach { appendLine("- ${it.name}: ${stockBadgeText(it)}") }
        }
        appendLine()
        appendLine("Tip: Share the JSON backup from MedKeep Settings to sync records to another phone.")
    }.trimEnd()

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
