package com.medkeep.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.medkeep.app.data.MedKeepDatabase
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.DoseSlot
import java.time.LocalDate

class DoseReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            ReminderScheduler.scheduleAll(context)
            return
        }
        if (intent.action != ReminderScheduler.ACTION_DOSE_REMINDER) return

        val slotName = intent.getStringExtra(ReminderScheduler.EXTRA_SLOT) ?: return
        val slot = DoseSlot.entries.firstOrNull { it.name == slotName } ?: return

        val db = MedKeepDatabase(context.applicationContext)
        val todayIso = LocalDate.now().toString()
        val members = db.listMembers().associateBy { it.id }
        val meds = db.listMedicines().filter { it.active && slot in it.slots }
        val takenKeys = db.listDoseLogsForDate(todayIso)
            .filter { it.slot == slot }
            .map { it.medicineId }
            .toSet()

        val pendingMeds = meds.filter { it.id !in takenKeys }
        if (pendingMeds.isNotEmpty()) {
            val grouped = pendingMeds.groupBy { it.memberId }
            val lines = grouped.entries.take(3).map { (memberId, list) ->
                val who = members[memberId]?.name ?: "Family"
                "$who: ${list.joinToString(", ") { it.name }}"
            }
            val lowCount = db.listMedicines().count { MedKeepRules.isLowStock(it) }
            val suffix = if (lowCount > 0) "\nRefill alert: $lowCount medicine(s) running low." else ""
            ReminderScheduler.postNotification(
                context = context,
                notificationId = 5000 + slot.ordinal,
                title = "${slot.label} medicines pending (${pendingMeds.size})",
                message = lines.joinToString("\n") + suffix
            )
        }
        ReminderScheduler.scheduleSingle(context, slot)
    }
}
