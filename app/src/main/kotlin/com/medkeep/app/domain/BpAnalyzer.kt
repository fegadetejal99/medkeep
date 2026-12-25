package com.medkeep.app.domain

import com.medkeep.app.data.local.BpReadingEntity

data class BpStats(
    val count: Int,
    val latest: BpReadingEntity?,
    val avgSystolic: Int,
    val avgDiastolic: Int,
    val maxSystolic: Int,
    val minSystolic: Int,
    val avgPulse: Int?
)

object BpAnalyzer {
    fun summarize(readings: List<BpReadingEntity>): BpStats {
        if (readings.isEmpty()) return BpStats(0, null, 0, 0, 0, 0, null)
        val sorted = readings.sortedByDescending { it.measuredAtMs }
        val pulses = sorted.mapNotNull { it.pulse }
        return BpStats(
            count = sorted.size,
            latest = sorted.first(),
            avgSystolic = sorted.map { it.systolic }.average().toInt(),
            avgDiastolic = sorted.map { it.diastolic }.average().toInt(),
            maxSystolic = sorted.maxOf { it.systolic },
            minSystolic = sorted.minOf { it.systolic },
            avgPulse = if (pulses.isEmpty()) null else pulses.average().toInt()
        )
    }

    fun categoryLabel(systolic: Int, diastolic: Int): String = when {
        systolic >= 180 || diastolic >= 120 -> "Crisis"
        systolic >= 140 || diastolic >= 90 -> "High (Stage 2)"
        systolic >= 130 || diastolic >= 80 -> "High (Stage 1)"
        systolic >= 120 && diastolic < 80 -> "Elevated"
        else -> "Normal"
    }
}
