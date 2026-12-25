package com.medkeep.app.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.model.MedicineStatus
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.notifications.MedicineAlarmScheduler
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class TemporaryMedicineExpiryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = MedKeepRoomDatabase.getInstance(applicationContext)
        val todayIso = LocalDate.now().toString()
        val nowMs = System.currentTimeMillis()
        val expired = db.medKeepDao().getExpiredTemporaryMedicines(todayIso)
        expired.forEach { med ->
            db.medKeepDao().updateMedicineStatus(med.id, MedicineStatus.COMPLETED, nowMs, SyncStatus.PENDING)
            MedicineAlarmScheduler.cancelForMedicine(applicationContext, med.id)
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
