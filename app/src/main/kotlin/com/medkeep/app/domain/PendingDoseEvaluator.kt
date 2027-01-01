package com.medkeep.app.domain

import com.medkeep.app.data.ReminderPreferences
import com.medkeep.app.model.DoseLog
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.Medicine
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

enum class DoseDueCategory(val label: String) {
    OVERDUE("Overdue"),
    DUE_NOW("Due now"),
    UPCOMING("Upcoming"),
    COMPLETED("Completed")
}

data class PendingDoseItem(
    val medicine: Medicine,
    val slot: DoseSlot,
    val scheduledTime: LocalTime,
    val scheduledTimeLabel: String,
    val category: DoseDueCategory,
    val isSnoozed: Boolean,
    val snoozedUntilMs: Long?,
    val completedLog: DoseLog?
)

data class PendingDoseSummary(
    val items: List<PendingDoseItem>,
    val totalScheduled: Int,
    val completedCount: Int,
    val pendingCount: Int,
    val overdueCount: Int,
    val dueNowCount: Int,
    val upcomingCount: Int
)

/**
 * Pure-Kotlin evaluator for a member's daily scheduled doses.
 * Respects active status, treatment [startDateIso, endDateIso], snooze state, and completion logs.
 */
object PendingDoseEvaluator {

    private val TIME_FMT = DateTimeFormatter.ofPattern("h:mm a")

    fun evaluate(
        medicines: List<Medicine>,
        todayLogs: List<DoseLog>,
        prefs: ReminderPreferences,
        dateIso: String,
        nowTime: LocalTime = LocalTime.now(),
        activeSnoozes: Map<Pair<Long, DoseSlot>, Long> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ): PendingDoseSummary {
        val items = mutableListOf<PendingDoseItem>()

        medicines.filter { med ->
            med.current(dateIso)
        }.forEach { med ->
            med.slots.filter { it != DoseSlot.AS_NEEDED }.forEach { slot ->
                val cfg = prefs.forSlot(slot)
                val schedTime = LocalTime.of(cfg.hour.coerceIn(0, 23), cfg.minute.coerceIn(0, 59))
                val log = todayLogs.firstOrNull { it.medicineId == med.id && it.slot == slot }
                val snoozeUntil = activeSnoozes[med.id to slot]?.takeIf { it > nowMs }

                val category = when {
                    log != null -> DoseDueCategory.COMPLETED
                    nowTime.isAfter(schedTime.plusMinutes(60)) -> DoseDueCategory.OVERDUE
                    !nowTime.isBefore(schedTime.minusMinutes(30)) -> DoseDueCategory.DUE_NOW
                    else -> DoseDueCategory.UPCOMING
                }

                items += PendingDoseItem(
                    medicine = med,
                    slot = slot,
                    scheduledTime = schedTime,
                    scheduledTimeLabel = schedTime.format(TIME_FMT),
                    category = category,
                    isSnoozed = log == null && snoozeUntil != null,
                    snoozedUntilMs = snoozeUntil,
                    completedLog = log
                )
            }
        }

        val sorted = items.sortedWith(
            compareBy<PendingDoseItem> {
                when (it.category) {
                    DoseDueCategory.OVERDUE -> 0
                    DoseDueCategory.DUE_NOW -> 1
                    DoseDueCategory.UPCOMING -> 2
                    DoseDueCategory.COMPLETED -> 3
                }
            }.thenBy { it.scheduledTime }
                .thenBy { it.medicine.name }
        )

        val completedCount = sorted.count { it.category == DoseDueCategory.COMPLETED }
        val overdueCount = sorted.count { it.category == DoseDueCategory.OVERDUE }
        val dueNowCount = sorted.count { it.category == DoseDueCategory.DUE_NOW }
        val upcomingCount = sorted.count { it.category == DoseDueCategory.UPCOMING }

        return PendingDoseSummary(
            items = sorted,
            totalScheduled = sorted.size,
            completedCount = completedCount,
            pendingCount = sorted.size - completedCount,
            overdueCount = overdueCount,
            dueNowCount = dueNowCount,
            upcomingCount = upcomingCount
        )
    }

    fun isWithinTreatmentWindow(medicine: Medicine, dateIso: String): Boolean {
        if (medicine.archivedOn.isNotBlank() && dateIso >= medicine.archivedOn) return false
        if (!medicine.active || (medicine.completedOn.isNotBlank() && dateIso > medicine.completedOn)) return false
        if (medicine.startDateIso.isNotBlank() && dateIso < medicine.startDateIso) return false
        if (medicine.endDateIso.isNotBlank() && dateIso > medicine.endDateIso) return false
        return true
    }

    fun computeAdherenceStats(
        medicines: List<Medicine>,
        logs: List<DoseLog>,
        fromDate: LocalDate,
        toDate: LocalDate
    ): AdherencePeriodReport {
        var totalScheduled = 0
        var totalTaken = 0
        val missedByMed = mutableMapOf<String, Int>()

        var d = fromDate
        while (!d.isAfter(toDate)) {
            val dateIso = d.toString()
            val dayLogs = logs.filter { it.dateIso == dateIso }
            medicines.filter { isWithinTreatmentWindow(it, dateIso) }.forEach { med ->
                val scheduledSlots = med.slots.filter { it != DoseSlot.AS_NEEDED }
                totalScheduled += scheduledSlots.size
                scheduledSlots.forEach { slot ->
                    val taken = dayLogs.any { it.medicineId == med.id && it.slot == slot }
                    if (taken) {
                        totalTaken++
                    } else {
                        missedByMed[med.name] = (missedByMed[med.name] ?: 0) + 1
                    }
                }
            }
            d = d.plusDays(1)
        }

        val missed = (totalScheduled - totalTaken).coerceAtLeast(0)
        val pct = if (totalScheduled == 0) 100 else ((totalTaken * 100.0) / totalScheduled).toInt().coerceIn(0, 100)
        val topMissed = missedByMed.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
        return AdherencePeriodReport(
            totalScheduled = totalScheduled,
            totalTaken = totalTaken,
            totalMissed = missed,
            adherencePercent = pct,
            frequentlyMissed = topMissed
        )
    }
}

data class AdherencePeriodReport(
    val totalScheduled: Int,
    val totalTaken: Int,
    val totalMissed: Int,
    val adherencePercent: Int,
    val frequentlyMissed: List<Pair<String, Int>>
)
