package com.medkeep.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.medkeep.app.data.local.MedicineEntity
import com.medkeep.app.model.DoseSlot
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object MedicineAlarmScheduler {
    const val ACTION_FIRE_REMINDER = "com.medkeep.app.ACTION_FIRE_REMINDER"
    const val ACTION_MARK_TAKEN = "com.medkeep.app.ACTION_MARK_TAKEN"
    const val ACTION_SNOOZE = "com.medkeep.app.ACTION_SNOOZE"
    const val ACTION_STOP_ALARM = "com.medkeep.app.ACTION_STOP_ALARM"

    const val EXTRA_MEDICINE_ID = "extra_medicine_id"
    const val EXTRA_PATIENT_ID = "extra_patient_id"
    const val EXTRA_SLOT = "extra_slot"
    const val EXTRA_DATE_ISO = "extra_date_iso"
    const val EXTRA_REPEAT_INDEX = "extra_repeat_index"

    fun requestCode(medicineId: String, slot: DoseSlot, tag: String = "FIRE"): Int {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$medicineId|${slot.name}|$tag".toByteArray(Charsets.UTF_8))
        return ByteBuffer.wrap(digest, 0, 4).int and 0x7FFFFFFF
    }

    fun canScheduleExact(context: Context): Boolean =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) true
        else context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    fun createExactAlarmSettingsIntent(context: Context): Intent =
        Intent(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
            else Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        ).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun scheduleForMedicine(context: Context, medicine: MedicineEntity, today: LocalDate = LocalDate.now()) {
        cancelForMedicine(context, medicine.id)
        if (!medicine.shouldScheduleReminders(today.toString())) return
        val times = parseSlotTimes(medicine.slotTimesJson)
        DoseSlot.parseList(medicine.slotsCsv)
            .filter { it != DoseSlot.AS_NEEDED }
            .forEach { slot ->
                val triggerMs = nextTriggerMs(times[slot] ?: defaultTime(slot), medicine.startDateIso, medicine.endDateIso, today)
                    ?: return@forEach
                val triggerDate = LocalDateTime.ofInstant(Instant.ofEpochMilli(triggerMs), ZoneId.systemDefault()).toLocalDate().toString()
                scheduleExactOrFallback(
                    context, triggerMs,
                    buildPendingIntent(context, ACTION_FIRE_REMINDER, medicine.id, medicine.patientId, slot, triggerDate, 0)
                )
            }
    }

    fun scheduleSnoozeOrRepeat(context: Context, medicine: MedicineEntity, slot: DoseSlot, dateIso: String, delayMinutes: Int, repeatIndex: Int) {
        val triggerMs = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
        scheduleExactOrFallback(
            context, triggerMs,
            buildPendingIntent(context, ACTION_FIRE_REMINDER, medicine.id, medicine.patientId, slot, dateIso, repeatIndex, "RETRY_$repeatIndex")
        )
    }

    fun cancelSlot(context: Context, medicineId: String, slot: DoseSlot, maxRepeats: Int = 10) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        (listOf("FIRE") + (0..maxRepeats).map { "RETRY_$it" }).forEach { tag ->
            val pending = buildPendingIntent(context, ACTION_FIRE_REMINDER, medicineId, "", slot, "", 0, tag)
            am.cancel(pending)
            pending.cancel()
        }
        MedicineNotificationHelper.cancelDoseNotification(context, medicineId, slot)
    }

    fun cancelForMedicine(context: Context, medicineId: String) {
        DoseSlot.entries.filter { it != DoseSlot.AS_NEEDED }.forEach { cancelSlot(context, medicineId, it) }
    }

    fun rescheduleAll(context: Context, medicines: List<MedicineEntity>) {
        val today = LocalDate.now()
        medicines.forEach { scheduleForMedicine(context, it, today) }
    }

    fun buildPendingIntent(
        context: Context, action: String, medicineId: String, patientId: String,
        slot: DoseSlot, dateIso: String, repeatIndex: Int = 0, tag: String = "FIRE"
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("medkeep://reminder/$medicineId/${slot.name}/$tag")
            putExtra(EXTRA_MEDICINE_ID, medicineId)
            putExtra(EXTRA_PATIENT_ID, patientId)
            putExtra(EXTRA_SLOT, slot.name)
            putExtra(EXTRA_DATE_ISO, dateIso)
            putExtra(EXTRA_REPEAT_INDEX, repeatIndex)
        }
        return PendingIntent.getBroadcast(
            context, requestCode(medicineId, slot, tag), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleExactOrFallback(context: Context, triggerMs: Long, pending: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        if (canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pending)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pending)
        }
    }

    private fun parseSlotTimes(json: String): Map<DoseSlot, LocalTime> {
        val out = mutableMapOf<DoseSlot, LocalTime>()
        runCatching {
            val obj = JSONObject(json)
            DoseSlot.entries.forEach { s ->
                val raw = obj.optString(s.name, "")
                if (raw.contains(":")) {
                    val (h, m) = raw.split(":")
                    out[s] = LocalTime.of(h.toInt().coerceIn(0, 23), m.toInt().coerceIn(0, 59))
                }
            }
        }
        return out
    }

    private fun defaultTime(slot: DoseSlot): LocalTime = when (slot) {
        DoseSlot.MORNING -> LocalTime.of(8, 0)
        DoseSlot.AFTERNOON -> LocalTime.of(13, 30)
        DoseSlot.EVENING -> LocalTime.of(18, 0)
        DoseSlot.NIGHT -> LocalTime.of(21, 0)
        DoseSlot.AS_NEEDED -> LocalTime.of(12, 0)
    }

    private fun nextTriggerMs(time: LocalTime, startIso: String, endIso: String?, today: LocalDate): Long? {
        val start = runCatching { LocalDate.parse(startIso) }.getOrDefault(today)
        val end = endIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        var d = if (start.isAfter(today)) start else today
        var dt = LocalDateTime.of(d, time)
        if (!dt.isAfter(now.plusSeconds(2))) {
            d = d.plusDays(1)
            dt = LocalDateTime.of(d, time)
        }
        if (end != null && d.isAfter(end)) return null
        return dt.atZone(zone).toInstant().toEpochMilli()
    }
}
