package com.medkeep.app.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.medkeep.app.data.MedKeepDatabase
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.model.MedicineStatus
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.notifications.MedicineAlarmScheduler
import com.medkeep.app.notifications.SmartEventReminderScheduler
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class TemporaryMedicineExpiryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = MedKeepRoomDatabase.getInstance(applicationContext)
        val localDb = MedKeepDatabase(applicationContext)
        val todayIso = LocalDate.now().toString()
        val nowMs = System.currentTimeMillis()
        val completedNames = mutableListOf<String>()

        // 1. Complete expired Room medicines
        val expiredRoom = db.medKeepDao().getExpiredTemporaryMedicines(todayIso)
        expiredRoom.forEach { med ->
            db.medKeepDao().updateMedicineStatus(med.id, MedicineStatus.COMPLETED, nowMs, SyncStatus.PENDING)
            MedicineAlarmScheduler.cancelForMedicine(applicationContext, med.id)
            completedNames.add(med.name)
        }

        // 2. Also complete expired local MedKeepDatabase medicines (keeps Today & Meds in sync)
        localDb.listMedicines()
            .filter {
                it.archivedOn.isBlank() &&
                    it.completedOn.isBlank() &&
                    it.endDateIso.isNotBlank() &&
                    it.endDateIso < todayIso
            }
            .forEach { med ->
                localDb.saveMedicine(med.copy(completedOn = todayIso))
                MedicineAlarmScheduler.cancelForMedicine(applicationContext, "rx_med_${med.id}")
                if (med.name !in completedNames) completedNames.add(med.name)
            }

        if (completedNames.isNotEmpty()) {
            val summary = if (completedNames.size == 1) {
                "${completedNames.first()} has finished its course and moved to Completed."
            } else {
                "${completedNames.size} medicines finished their course: ${completedNames.take(3).joinToString(", ")}"
            }
            SmartEventReminderScheduler.showImmediate(
                applicationContext,
                notifId = 8842,
                title = "Course completed",
                body = summary
            )
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "medkeep_temp_medicine_expiry"

        fun scheduleDaily(context: Context) {
            val req = PeriodicWorkRequestBuilder<TemporaryMedicineExpiryWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}
