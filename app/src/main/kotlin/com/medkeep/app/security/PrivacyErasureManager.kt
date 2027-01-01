package com.medkeep.app.security

import android.content.Context
import androidx.work.WorkManager
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.data.cloud.SupabaseRestClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.UUID

data class ErasureReceipt(
    val requestId: String,
    val scope: String,
    val status: String,
    val summary: String,
    val completedAtIso: String
) {
    fun toShareableText(): String = buildString {
        appendLine("MedKeep Data Erasure Receipt")
        appendLine("----------------------------")
        appendLine("Request ID: $requestId")
        appendLine("Scope: $scope")
        appendLine("Status: $status")
        appendLine("Completed: $completedAtIso")
        appendLine("Details: $summary")
    }
}

object PrivacyErasureManager {

    suspend fun requestCloudAndLocalErasure(
        context: Context,
        eraseOwnedFamilies: Boolean
    ): ErasureReceipt = withContext(Dispatchers.IO) {
        if (LocalVaultKeyStore.isOfflineOnlyMode(context)) {
            error("Offline-only mode is enabled. Disable it to send a cloud erasure request, or use Erase Local Data Only.")
        }
        val cfg = SupabaseConfigStore.load(context)
        if (!cfg.isSignedIn) {
            error("Not signed in to a cloud account.")
        }
        val response = SupabaseRestClient.callEdgeFunction(
            cfg,
            "delete-account",
            JSONObject().put("erase_owned_families", eraseOwnedFamilies)
        )
        if (!response.optBoolean("ok") || !response.optBoolean("account_deleted")) {
            error(response.optString("error").ifBlank { "Cloud account erasure did not complete." })
        }
        val res = response.optJSONObject("receipt")
            ?: error("Cloud erasure completed without a receipt.")
        val reqId = res.optString("request_id").takeIf { it.isNotBlank() }
            ?: error("Cloud erasure receipt is missing its request ID.")
        val scope = res.optString("scope").takeIf { it.isNotBlank() }
            ?: error("Cloud erasure receipt is missing its scope.")
        val completed = res.optString("completed_at").takeIf { it.isNotBlank() }
            ?: error("Cloud erasure receipt is missing its completion time.")
        val counts = res.optJSONObject("deleted_counts")
        val detail = if (counts != null) {
            "Cloud families deleted: ${counts.optInt("families_deleted")}, memberships removed: ${counts.optInt("memberships_removed")}, logs anonymized: ${counts.optInt("activity_logs_anonymized")}. Local device data and encryption key shredded."
        } else {
            "Cloud data erased and local device data/encryption key shredded."
        }
        eraseAllLocalData(context)
        ErasureReceipt(reqId, scope, "COMPLETED", detail, completed)
    }

    suspend fun eraseAllLocalData(context: Context): ErasureReceipt = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        runCatching {
            val wm = WorkManager.getInstance(app)
            wm.cancelUniqueWork("medkeep_cloud_sync")
            wm.cancelUniqueWork("medkeep_temp_medicine_expiry")
        }

        // Delete Room & legacy SQLite databases (including WAL/SHM)
        listOf("medkeep_cloud.db", "medkeep.db").forEach { name ->
            val dbFile = app.getDatabasePath(name)
            listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
                val f = File(dbFile.absolutePath + suffix)
                check(!f.exists() || f.delete())
            }
        }

        // Delete local documents, exported PDFs/CSVs
        listOf(
            File(app.filesDir, "documents"),
            File(app.filesDir, "docs"),
            File(app.cacheDir, "exports"),
            File(app.cacheDir, "pdfs")
        ).forEach { dir ->
            check(!dir.exists() || dir.deleteRecursively())
        }

        // Cryptographic shred of encryption key + clear preferences
        app.getSystemService(android.app.NotificationManager::class.java)?.cancelAll()
        LocalVaultKeyStore.shredKey(app)
        listOf(
            "medkeep_supabase_cfg",
            "medkeep_migration",
            "medkeep_reminders",
            "medkeep_snooze_state",
            "medkeep_vault_prefs"
        ).forEach { pref ->
            app.getSharedPreferences(pref, Context.MODE_PRIVATE).edit().clear().commit()
        }

        ErasureReceipt(
            requestId = UUID.randomUUID().toString(),
            scope = "LOCAL_DEVICE",
            status = "COMPLETED",
            summary = "Local databases, cached medical files, reminders, session tokens, and Android Keystore encryption key permanently erased.",
            completedAtIso = Instant.now().toString()
        )
    }
}
