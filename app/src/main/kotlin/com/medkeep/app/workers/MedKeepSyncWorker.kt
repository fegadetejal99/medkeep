package com.medkeep.app.workers

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.medkeep.app.data.cloud.SupabaseAuthClient
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.data.cloud.SupabaseRestClient
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.model.OutboxOperation
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.security.LocalVaultKeyStore
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class MedKeepSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (LocalVaultKeyStore.isCloudSyncPaused(applicationContext)) return Result.success()
        var cfg = SupabaseConfigStore.load(applicationContext)
        if (!cfg.isConfigured) return Result.success()
        var refreshedOnce = false

        val db = MedKeepRoomDatabase.getInstance(applicationContext)
        val batch = db.syncOutboxDao().getReadyBatch(System.currentTimeMillis(), limit = 40)
        if (batch.isEmpty()) return Result.success()

        var anyRetryableFailure = false
        for (item in batch) {
            if (LocalVaultKeyStore.isCloudSyncPaused(applicationContext)) return Result.success()
            runCatching {
                when (item.operation) {
                    OutboxOperation.RECORD_DOSE -> {
                        val payload = JSONObject(item.payloadJson)
                        val rpcBody = JSONObject()
                            .put("p_family_id", payload.getString("family_id"))
                            .put("p_patient_id", payload.getString("patient_id"))
                            .put("p_medicine_id", payload.getString("medicine_id"))
                            .put("p_dose_slot_id", payload.getString("dose_slot_id"))
                            .put("p_dose_date", payload.getString("dose_date"))
                            .put("p_slot", payload.getString("slot"))
                            .put("p_dose_amount", payload.getDouble("dose_amount"))
                            .put("p_client_event_id", item.clientEventId)
                            .put("p_taken_by_name", payload.optString("taken_by_name", ""))
                        val res = SupabaseRestClient.callRpc(cfg, "record_confirmed_dose", rpcBody)
                        val now = System.currentTimeMillis()
                        val status = if (res.optString("status") == "CONFLICT") SyncStatus.CONFLICT else SyncStatus.SYNCED
                        db.medKeepDao().updateDoseLogSyncStatus(item.entityId, status, now)
                        if (res.has("stock_count") && !res.isNull("stock_count")) {
                            db.medKeepDao().setStockAndStatus(
                                payload.getString("medicine_id"),
                                res.getDouble("stock_count"),
                                SyncStatus.SYNCED,
                                now
                            )
                        }
                    }

                    OutboxOperation.UNDO_DOSE -> {
                        val payload = JSONObject(item.payloadJson)
                        val body = JSONObject()
                            .put("p_family_id", payload.getString("family_id"))
                            .put("p_dose_log_id", item.entityId)
                            .put("p_client_event_id", item.clientEventId)
                        SupabaseRestClient.callRpc(cfg, "undo_confirmed_dose", body)
                    }

                    OutboxOperation.UPLOAD_DOC -> {
                        val doc = db.medKeepDao().getDocumentById(item.entityId)
                        if (doc == null) error("Document ${item.entityId} is missing locally; cannot sync its attachment.")
                        val localPath = doc.localCachePath
                        if (localPath.isNullOrBlank()) {
                            SupabaseRestClient.upsertRow(cfg, "documents", item.payloadJson)
                            error("Document metadata synced, but its attachment has no local file path.")
                        }
                        val file = File(localPath)
                        if (!file.isFile) {
                            SupabaseRestClient.upsertRow(cfg, "documents", item.payloadJson)
                            error("Document metadata synced, but its attachment is missing locally: ${file.name}")
                        }
                        val ext = file.extension.lowercase().ifBlank { "pdf" }
                        val path = "${doc.familyId}/${doc.patientId}/${doc.id}.$ext"
                        val resolvedMime = doc.mimeType.ifBlank {
                            when (ext) {
                                "jpg", "jpeg" -> "image/jpeg"
                                "png" -> "image/png"
                                "webp" -> "image/webp"
                                else -> "application/pdf"
                            }
                        }
                        val uploadFile = if (LocalVaultKeyStore.isEncryptionEnabled(applicationContext)) {
                            val encBytes = com.medkeep.app.security.VaultCryptoEngine.encryptBytes(
                                file.readBytes(),
                                LocalVaultKeyStore.getOrCreateKey(applicationContext)
                            )
                            File(applicationContext.cacheDir, "enc_${doc.id}.bin").apply { writeBytes(encBytes) }
                        } else file
                        try {
                            SupabaseRestClient.uploadPrivateDocument(cfg, path, uploadFile, resolvedMime)
                        } finally {
                            if (uploadFile != file) uploadFile.delete()
                        }
                        SupabaseRestClient.upsertRow(
                            cfg,
                            "documents",
                            JSONObject(item.payloadJson)
                                .put("storage_path", path)
                                .put("mime_type", resolvedMime)
                                .toString()
                        )
                    }

                    OutboxOperation.UPSERT, OutboxOperation.DELETE, OutboxOperation.DELETE_DOC -> {
                        SupabaseRestClient.upsertRow(cfg, item.entityType, item.payloadJson)
                    }
                }
                db.syncOutboxDao().deleteById(item.id)
            }.onFailure { err ->
                if (!refreshedOnce && err.message?.contains("HTTP 401") == true && cfg.refreshToken.isNotBlank()) {
                    refreshedOnce = true
                    runCatching {
                        val auth = SupabaseAuthClient.refreshSession(cfg)
                        cfg = cfg.copy(
                            accessToken = auth.accessToken,
                            refreshToken = auth.refreshToken,
                            userId = auth.userId.ifBlank { cfg.userId },
                            userEmail = auth.email.ifBlank { cfg.userEmail }
                        )
                        SupabaseConfigStore.save(applicationContext, cfg)
                    }
                }
                anyRetryableFailure = true
                val nextRetries = item.retryCount + 1
                val delayMs = (15_000L * (1L shl nextRetries.coerceAtMost(6)))
                db.syncOutboxDao().markFailed(
                    item.id,
                    nextRetries,
                    System.currentTimeMillis() + delayMs,
                    err.message?.take(240)
                )
            }
        }

        if (!anyRetryableFailure) {
            SupabaseConfigStore.save(applicationContext, cfg.copy(lastSyncedAtMs = System.currentTimeMillis()))
        }
        return if (anyRetryableFailure) Result.retry() else Result.success()
    }

    companion object {
        private const val WORK_NAME = "medkeep_cloud_sync"

        fun enqueue(context: Context) {
            if (LocalVaultKeyStore.isCloudSyncPaused(context)) return
            val request = OneTimeWorkRequestBuilder<MedKeepSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
