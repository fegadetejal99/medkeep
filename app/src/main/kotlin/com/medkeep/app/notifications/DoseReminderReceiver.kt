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
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            ReminderScheduler.scheduleAll(context)
            return
        }
        if (intent.action != ReminderScheduler.ACTION_DOSE_REMINDER) return

        val slotName = intent.getStringExtra(ReminderScheduler.EXTRA_SLOT) ?: return
        val slot = DoseSlot.entries.firstOrNull { it.name == slotName } ?: return

        val db = MedKeepDatabase(context.applicationContext)
        val todayIso = LocalDate.now().toString()
        val members = db.listMembers().associateBy { it.id }
        val meds = db.listMedicines().filter {
            it.current(todayIso) &&
                slot in it.slots &&
                (it.endDateIso.isBlank() || todayIso <= it.endDateIso)
        }
        val takenKeys = db.listDoseLogsForDate(todayIso)
            .filter { it.slot == slot }
            .map { it.medicineId }
            .toSet()

        val pendingMeds = meds.filter { it.id !in takenKeys }
        if (pendingMeds.isNotEmpty()) {
            val grouped = pendingMeds.groupBy { it.memberId }
            grouped.forEach { (memberId, list) ->
                val member = members[memberId] ?: return@forEach
                MedicineNotificationHelper.showLocalGroupedPendingNotifications(
                    context = context,
                    member = member,
                    pendingMedicines = list,
                    slot = slot,
                    dateIso = todayIso
                )
            }

            val lowCount = db.listMedicines().count { MedKeepRules.isLowStock(it) }
            if (lowCount > 0) {
                ReminderScheduler.postNotification(
                    context = context,
                    notificationId = 5900 + slot.ordinal,
                    title = "Refill alert: $lowCount medicine(s) running low",
                    message = "Open MedKeep to review stock and refill soon."
                )
            }
        }
        ReminderScheduler.scheduleSingle(context, slot)
    }
}
