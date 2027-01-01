package com.medkeep.app.data

import android.content.Context
import com.medkeep.app.model.DoseSlot

enum class ReminderSoundMode(val label: String) {
    CHIME("Notification chime"),
    ALARM("Alarm tone (louder)"),
    VIBRATE_ONLY("Vibrate only");

    companion object {
        fun fromStored(value: String?): ReminderSoundMode =
            entries.firstOrNull { it.name == value } ?: CHIME
    }
}

enum class NotificationPrivacyMode(val label: String, val description: String) {
    FULL_DETAILS("Full details", "Show medicine name, strength, dose & instructions"),
    NAMES_ONLY("Medicine names only", "Hide dosage and food instructions"),
    PRIVATE_GENERIC("Private reminder", "Hide medicine names on lock screen & shade");

    companion object {
        fun fromStored(value: String?): NotificationPrivacyMode =
            entries.firstOrNull { it.name == value } ?: FULL_DETAILS
    }
}

data class SlotReminderConfig(
    val slot: DoseSlot,
    val enabled: Boolean,
    val hour: Int,
    val minute: Int
)

data class ReminderPreferences(
    val globalEnabled: Boolean = true,
    val slots: List<SlotReminderConfig> = defaultSlots(),
    val snoozeMinutes: Int = 10,
    val privacyMode: NotificationPrivacyMode = NotificationPrivacyMode.FULL_DETAILS,
    val soundMode: ReminderSoundMode = ReminderSoundMode.CHIME
) {
    fun forSlot(slot: DoseSlot): SlotReminderConfig =
        slots.firstOrNull { it.slot == slot } ?: defaultSlot(slot)

    companion object {
        val SNOOZE_OPTIONS = listOf(10, 15, 30)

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
    private const val KEY_SNOOZE_MINUTES = "snooze_minutes"
    private const val KEY_PRIVACY_MODE = "privacy_mode"
    private const val KEY_SOUND_MODE = "sound_mode"
    private const val KEY_ACTIVE_CAREGIVER = "active_caregiver_label"

    fun load(context: Context): ReminderPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val global = prefs.getBoolean(KEY_GLOBAL_ENABLED, true)
        val snooze = prefs.getInt(KEY_SNOOZE_MINUTES, 10).coerceIn(5, 60)
        val privacy = NotificationPrivacyMode.fromStored(prefs.getString(KEY_PRIVACY_MODE, null))
        val sound = ReminderSoundMode.fromStored(prefs.getString(KEY_SOUND_MODE, null))
        val slots = listOf(DoseSlot.MORNING, DoseSlot.AFTERNOON, DoseSlot.EVENING, DoseSlot.NIGHT).map { slot ->
            val def = ReminderPreferences.defaultSlot(slot)
            SlotReminderConfig(
                slot = slot,
                enabled = prefs.getBoolean("${slot.name}_enabled", def.enabled),
                hour = prefs.getInt("${slot.name}_hour", def.hour).coerceIn(0, 23),
                minute = prefs.getInt("${slot.name}_minute", def.minute).coerceIn(0, 59)
            )
        }
        return ReminderPreferences(
            globalEnabled = global,
            slots = slots,
            snoozeMinutes = snooze,
            privacyMode = privacy,
            soundMode = sound
        )
    }

    fun save(context: Context, prefsData: ReminderPreferences) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            putBoolean(KEY_GLOBAL_ENABLED, prefsData.globalEnabled)
            putInt(KEY_SNOOZE_MINUTES, prefsData.snoozeMinutes.coerceIn(5, 60))
            putString(KEY_PRIVACY_MODE, prefsData.privacyMode.name)
            putString(KEY_SOUND_MODE, prefsData.soundMode.name)
            prefsData.slots.forEach { cfg ->
                putBoolean("${cfg.slot.name}_enabled", cfg.enabled)
                putInt("${cfg.slot.name}_hour", cfg.hour.coerceIn(0, 23))
                putInt("${cfg.slot.name}_minute", cfg.minute.coerceIn(0, 59))
            }
            apply()
        }
    }

    fun setActiveCaregiverLabel(context: Context, label: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_ACTIVE_CAREGIVER, label.trim())
            .apply()
    }

    fun getActiveCaregiverLabel(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_CAREGIVER, "")
            .orEmpty()
}
