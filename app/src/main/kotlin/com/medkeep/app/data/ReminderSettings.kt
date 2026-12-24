package com.medkeep.app.data

import android.content.Context
import com.medkeep.app.model.DoseSlot

data class SlotReminderConfig(
    val slot: DoseSlot,
    val enabled: Boolean,
    val hour: Int,
    val minute: Int
)

data class ReminderPreferences(
    val globalEnabled: Boolean = true,
    val slots: List<SlotReminderConfig> = defaultSlots()
) {
    fun forSlot(slot: DoseSlot): SlotReminderConfig =
        slots.firstOrNull { it.slot == slot } ?: defaultSlot(slot)

    companion object {
        fun defaultSlot(slot: DoseSlot): SlotReminderConfig = when (slot) {
            DoseSlot.MORNING -> SlotReminderConfig(slot, true, 8, 0)
            DoseSlot.AFTERNOON -> SlotReminderConfig(slot, true, 13, 30)
            DoseSlot.EVENING -> SlotReminderConfig(slot, true, 18, 0)
            DoseSlot.NIGHT -> SlotReminderConfig(slot, true, 21, 0)
            DoseSlot.AS_NEEDED -> SlotReminderConfig(slot, false, 12, 0)
        }

        fun defaultSlots(): List<SlotReminderConfig> =
            listOf(DoseSlot.MORNING, DoseSlot.AFTERNOON, DoseSlot.EVENING, DoseSlot.NIGHT)
                .map(::defaultSlot)
    }
}

object ReminderSettingsStore {
    private const val PREFS_NAME = "medkeep_reminders"
    private const val KEY_GLOBAL_ENABLED = "global_enabled"

    fun load(context: Context): ReminderPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val global = prefs.getBoolean(KEY_GLOBAL_ENABLED, true)
        val slots = listOf(DoseSlot.MORNING, DoseSlot.AFTERNOON, DoseSlot.EVENING, DoseSlot.NIGHT).map { slot ->
            val def = ReminderPreferences.defaultSlot(slot)
            SlotReminderConfig(
                slot = slot,
                enabled = prefs.getBoolean("${slot.name}_enabled", def.enabled),
                hour = prefs.getInt("${slot.name}_hour", def.hour).coerceIn(0, 23),
                minute = prefs.getInt("${slot.name}_minute", def.minute).coerceIn(0, 59)
            )
        }
        return ReminderPreferences(globalEnabled = global, slots = slots)
    }

    fun save(context: Context, prefsData: ReminderPreferences) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            putBoolean(KEY_GLOBAL_ENABLED, prefsData.globalEnabled)
            prefsData.slots.forEach { cfg ->
                putBoolean("${cfg.slot.name}_enabled", cfg.enabled)
                putInt("${cfg.slot.name}_hour", cfg.hour.coerceIn(0, 23))
                putInt("${cfg.slot.name}_minute", cfg.minute.coerceIn(0, 59))
            }
            apply()
        }
    }
}
