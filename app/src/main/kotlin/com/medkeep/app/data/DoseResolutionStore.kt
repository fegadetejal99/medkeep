package com.medkeep.app.data

import android.content.Context
import com.medkeep.app.model.DoseSlot

enum class MissedDoseResolution(val label: String) {
    TAKEN_LATE("Taken late"),
    SKIPPED("Skipped"),
    MISSED("Missed"),
    NOT_REQUIRED("Not required")
}

data class DoseResolutionRecord(
    val resolution: MissedDoseResolution,
    val resolvedAtMs: Long,
    val reason: String = ""
)

/**
 * Persists explicit overdue-dose resolutions without modifying the core SQLite dose_logs schema.
 * Keeps scheduled slot/date separate from the actual resolution timestamp.
 */
object DoseResolutionStore {
    private const val PREFS = "medkeep_dose_resolutions"

    private fun key(memberId: Long, medicineId: Long, slot: DoseSlot, dateIso: String): String =
        "$memberId|$medicineId|${slot.name}|$dateIso"

    fun save(
        context: Context,
        memberId: Long,
        medicineId: Long,
        slot: DoseSlot,
        dateIso: String,
        resolution: MissedDoseResolution,
        reason: String = "",
        resolvedAtMs: Long = System.currentTimeMillis()
    ) {
        val encoded = "${resolution.name}|$resolvedAtMs|${reason.replace("|", " ")}"
        prefs(context).edit().putString(key(memberId, medicineId, slot, dateIso), encoded).apply()
    }

    fun get(
        context: Context,
        memberId: Long,
        medicineId: Long,
        slot: DoseSlot,
        dateIso: String
    ): DoseResolutionRecord? {
        val raw = prefs(context).getString(key(memberId, medicineId, slot, dateIso), null) ?: return null
        val parts = raw.split("|", limit = 3)
        val res = MissedDoseResolution.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: return null
        val ts = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        val reason = parts.getOrNull(2).orEmpty()
        return DoseResolutionRecord(res, ts, reason)
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
