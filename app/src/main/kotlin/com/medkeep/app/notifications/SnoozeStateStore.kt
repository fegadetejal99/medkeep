package com.medkeep.app.notifications

import android.content.Context
import com.medkeep.app.model.DoseSlot

/**
 * Tracks active snooze expiry timestamps per (medicineKey, dateIso, slot)
 * so Pending Medicines UI can show "Snoozed" state and repeated snoozes never duplicate.
 */
object SnoozeStateStore {
    private const val PREFS = "medkeep_snooze_state"

    private fun key(medicineKey: String, dateIso: String, slot: DoseSlot): String =
        "${medicineKey}_${dateIso}_${slot.name}"

    fun markSnoozed(context: Context, medicineKey: String, dateIso: String, slot: DoseSlot, triggerAtMs: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(key(medicineKey, dateIso, slot), triggerAtMs)
            .apply()
    }

    fun clearSnooze(context: Context, medicineKey: String, dateIso: String, slot: DoseSlot) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(key(medicineKey, dateIso, slot))
            .apply()
    }

    fun getSnoozedUntilMs(context: Context, medicineKey: String, dateIso: String, slot: DoseSlot, nowMs: Long = System.currentTimeMillis()): Long? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ts = prefs.getLong(key(medicineKey, dateIso, slot), 0L)
        return if (ts > nowMs) ts else null
    }

    fun getAllActiveSnoozesForDate(context: Context, dateIso: String, nowMs: Long = System.currentTimeMillis()): Map<Pair<Long, DoseSlot>, Long> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val result = mutableMapOf<Pair<Long, DoseSlot>, Long>()
        prefs.all.forEach { (k, v) ->
            val ts = (v as? Long) ?: return@forEach
            if (ts <= nowMs) return@forEach
            val parts = k.split("_")
            if (parts.size >= 3 && parts[1] == dateIso) {
                val medId = parts[0].removePrefix("rx_med_").toLongOrNull() ?: return@forEach
                val slot = DoseSlot.entries.firstOrNull { it.name == parts[2] } ?: return@forEach
                result[medId to slot] = ts
            }
        }
        return result
    }
}
