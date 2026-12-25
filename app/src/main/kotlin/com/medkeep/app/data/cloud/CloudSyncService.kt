package com.medkeep.app.data.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.glance.appwidget.updateAll
import androidx.room.withTransaction
import com.medkeep.app.data.local.ActivityLogEntity
import com.medkeep.app.data.local.BpReadingEntity
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.data.local.PatientEntity
import com.medkeep.app.data.local.SyncOutboxEntity
import com.medkeep.app.data.migration.LegacySqliteToRoomMigrator
import com.medkeep.app.model.BpContext
import com.medkeep.app.model.OutboxOperation
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.security.LocalVaultKeyStore
import com.medkeep.app.widget.BpGlanceWidget
import com.medkeep.app.workers.MedKeepSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID

object CloudSyncService {

    fun isOnline(context: Context): Boolean {
        if (LocalVaultKeyStore.isOfflineOnlyMode(context)) return false
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun requireCloudAllowed(context: Context) {
        if (LocalVaultKeyStore.isOfflineOnlyMode(context)) {
            error("Offline-Only Mode is enabled. Turn it off in Settings to connect to the cloud.")
        }
    }

    suspend fun signIn(context: Context, url: String, publishableKey: String, email: String, password: String): SupabaseConfig =
        withContext(Dispatchers.IO) {
            requireCloudAllowed(context)
            val auth = SupabaseAuthClient.signIn(url, publishableKey, email, password)
            val base = SupabaseConfig(
                projectUrl = url.trimEnd('/'),
                anonKey = publishableKey.trim(),
                accessToken = auth.accessToken,
                refreshToken = auth.refreshToken,
                userId = auth.userId,
                userEmail = auth.email
            )
            val enriched = loadExistingWorkspace(base)
            SupabaseConfigStore.save(context, enriched)
            if (enriched.isConfigured) {
                pullFamilyWorkspace(context, enriched)
                MedKeepSyncWorker.enqueue(context)
            }
            enriched
        }

    suspend fun signUp(context: Context, url: String, publishableKey: String, email: String, password: String): Pair<SupabaseConfig, Boolean> =
        withContext(Dispatchers.IO) {
            requireCloudAllowed(context)
            val auth = SupabaseAuthClient.signUp(url, publishableKey, email, password)
            val cfg = SupabaseConfig(
                projectUrl = url.trimEnd('/'),
                anonKey = publishableKey.trim(),
                accessToken = auth.accessToken,
                refreshToken = auth.refreshToken,
                userId = auth.userId,
                userEmail = auth.email
            )
            if (!auth.confirmationRequired) {
                SupabaseConfigStore.save(context, cfg)
            }
            cfg to auth.confirmationRequired
        }

    suspend fun signOut(context: Context) = withContext(Dispatchers.IO) {
        val cfg = SupabaseConfigStore.load(context)
        runCatching { SupabaseAuthClient.signOut(cfg) }
        SupabaseConfigStore.clearSession(context)
    }

    suspend fun createFamilyWorkspace(
        context: Context,
        familyName: String,
        displayName: String,
        phone: String = ""
    ): SupabaseConfig = withContext(Dispatchers.IO) {
        requireCloudAllowed(context)
        var cfg = ensureFreshSession(context, SupabaseConfigStore.load(context))
        val body = JSONObject()
            .put("p_name", familyName.trim())
            .put("p_display_name", displayName.trim())
            .put("p_phone", phone.trim())
        val raw = SupabaseRestClient.callRpcRaw(cfg, "create_family_workspace", body)
        val familyId = raw.trim().trim('"')
        cfg = cfg.copy(
            activeFamilyId = familyId,
            activeFamilyName = familyName.trim(),
            userRole = "OWNER",
            displayName = displayName.trim()
        )
        SupabaseConfigStore.save(context, cfg)
        val db = MedKeepRoomDatabase.getInstance(context)
        LegacySqliteToRoomMigrator.migrateIfNeeded(context, db, familyId, cfg.userId)
        MedKeepSyncWorker.enqueue(context)
        pullFamilyWorkspace(context, cfg)
        cfg
    }

    suspend fun joinFamilyWorkspace(
        context: Context,
        inviteCode: String,
        displayName: String,
        phone: String = ""
    ): SupabaseConfig = withContext(Dispatchers.IO) {
        requireCloudAllowed(context)
        var cfg = ensureFreshSession(context, SupabaseConfigStore.load(context))
        val body = JSONObject()
            .put("p_invite_code", inviteCode.trim().uppercase())
            .put("p_display_name", displayName.trim())
            .put("p_phone", phone.trim())
        val raw = SupabaseRestClient.callRpcRaw(cfg, "accept_family_invitation", body)
        val familyId = raw.trim().trim('"')
        cfg = loadExistingWorkspace(cfg.copy(activeFamilyId = familyId, displayName = displayName.trim()))
        SupabaseConfigStore.save(context, cfg)
        pullFamilyWorkspace(context, cfg)
        MedKeepSyncWorker.enqueue(context)
        cfg
    }

    suspend fun createInviteCode(context: Context, expiresHours: Int = 72): Pair<String, String> =
        withContext(Dispatchers.IO) {
            requireCloudAllowed(context)
            val cfg = ensureFreshSession(context, SupabaseConfigStore.load(context))
            val res = SupabaseRestClient.callRpc(
                cfg,
                "create_family_invitation",
                JSONObject()
                    .put("p_family_id", cfg.activeFamilyId)
                    .put("p_expires_hours", expiresHours)
            )
            res.getString("code") to res.optString("expires_at", "")
        }

    suspend fun syncNow(context: Context): SupabaseConfig = withContext(Dispatchers.IO) {
        if (LocalVaultKeyStore.isOfflineOnlyMode(context)) return@withContext SupabaseConfigStore.load(context)
        var cfg = ensureFreshSession(context, SupabaseConfigStore.load(context))
        if (!cfg.isSignedIn) return@withContext cfg
        if (cfg.activeFamilyId.isBlank()) {
            cfg = loadExistingWorkspace(cfg)
            SupabaseConfigStore.save(context, cfg)
        }
        if (cfg.isConfigured) {
            MedKeepSyncWorker.enqueue(context)
            pullFamilyWorkspace(context, cfg)
            cfg = cfg.copy(lastSyncedAtMs = System.currentTimeMillis())
            SupabaseConfigStore.save(context, cfg)
        }
        cfg
    }

    private fun ensureFreshSession(context: Context, cfg: SupabaseConfig): SupabaseConfig {
        if (cfg.refreshToken.isBlank()) return cfg
        return runCatching {
            // Try refreshing only if token looks close to needing it or let callers pass through;
            // we keep refresh lightweight on explicit cloud actions.
            val refreshed = SupabaseAuthClient.refreshSession(cfg)
            cfg.copy(
                accessToken = refreshed.accessToken,
                refreshToken = refreshed.refreshToken,
                userId = refreshed.userId.ifBlank { cfg.userId },
                userEmail = refreshed.email.ifBlank { cfg.userEmail }
            ).also { SupabaseConfigStore.save(context, it) }
        }.getOrDefault(cfg)
    }

    private fun loadExistingWorkspace(cfg: SupabaseConfig): SupabaseConfig {
        return runCatching {
            val encodedUid = URLEncoder.encode(cfg.userId, "UTF-8")
            val memberships = SupabaseRestClient.getRows(
                cfg,
                "family_members",
                "user_id=eq.$encodedUid&deleted_at=is.null&select=family_id,role,display_name&limit=1"
            )
            if (memberships.length() == 0) return cfg
            val m = memberships.getJSONObject(0)
            val famId = m.getString("family_id")
            val fams = SupabaseRestClient.getRows(
                cfg,
                "families",
                "id=eq.${URLEncoder.encode(famId, "UTF-8")}&select=name&limit=1"
            )
            val famName = if (fams.length() > 0) fams.getJSONObject(0).optString("name", "") else ""
            cfg.copy(
                activeFamilyId = famId,
                activeFamilyName = famName,
                userRole = m.optString("role", "MEMBER"),
                displayName = m.optString("display_name", cfg.displayName)
            )
        }.getOrDefault(cfg)
    }

    suspend fun pullFamilyWorkspace(context: Context, cfg: SupabaseConfig) = withContext(Dispatchers.IO) {
        if (LocalVaultKeyStore.isOfflineOnlyMode(context) || !cfg.isConfigured) return@withContext
        val famEncoded = URLEncoder.encode(cfg.activeFamilyId, "UTF-8")
        val db = MedKeepRoomDatabase.getInstance(context)

        val patientsJson = runCatching {
            SupabaseRestClient.getRows(cfg, "patients", "family_id=eq.$famEncoded&deleted_at=is.null")
        }.getOrDefault(JSONArray())
        val patients = (0 until patientsJson.length()).map { i ->
            val o = patientsJson.getJSONObject(i)
            PatientEntity(
                id = o.getString("id"),
                familyId = o.getString("family_id"),
                linkedUserId = o.optString("linked_user_id").takeIf { it.isNotBlank() && it != "null" },
                name = LocalVaultKeyStore.decryptIfEncrypted(context, o.getString("name")),
                relationship = o.optString("relationship", "OTHER"),
                age = if (o.isNull("age")) null else o.optInt("age"),
                bloodGroup = o.optString("blood_group", "Unknown"),
                notes = LocalVaultKeyStore.decryptIfEncrypted(context, o.optString("notes", "")),
                updatedAtMs = parseIsoMs(o.optString("updated_at")),
                syncStatus = SyncStatus.SYNCED
            )
        }

        val bpJson = runCatching {
            SupabaseRestClient.getRows(cfg, "bp_readings", "family_id=eq.$famEncoded&deleted_at=is.null&order=measured_at.desc&limit=250")
        }.getOrDefault(JSONArray())
        val bps = (0 until bpJson.length()).map { i ->
            val o = bpJson.getJSONObject(i)
            BpReadingEntity(
                id = o.getString("id"),
                familyId = o.getString("family_id"),
                patientId = o.getString("patient_id"),
                systolic = o.getInt("systolic"),
                diastolic = o.getInt("diastolic"),
                pulse = if (o.isNull("pulse")) null else o.optInt("pulse"),
                measuredAtMs = parseIsoMs(o.optString("measured_at")),
                context = runCatching { BpContext.valueOf(o.optString("context", "RESTING")) }.getOrDefault(BpContext.RESTING),
                notes = LocalVaultKeyStore.decryptIfEncrypted(context, o.optString("notes", "")),
                recordedBy = o.optString("recorded_by").takeIf { it.isNotBlank() && it != "null" },
                updatedAtMs = parseIsoMs(o.optString("updated_at")),
                syncStatus = SyncStatus.SYNCED
            )
        }

        val logsJson = runCatching {
            SupabaseRestClient.getRows(cfg, "activity_logs", "family_id=eq.$famEncoded&order=created_at.desc&limit=100")
        }.getOrDefault(JSONArray())
        val logs = (0 until logsJson.length()).map { i ->
            val o = logsJson.getJSONObject(i)
            ActivityLogEntity(
                id = o.getString("id"),
                familyId = o.getString("family_id"),
                actorUserId = o.optString("actor_user_id").takeIf { it.isNotBlank() && it != "null" },
                actorName = o.optString("actor_name", ""),
                entityType = o.optString("entity_type", ""),
                entityId = o.optString("entity_id", ""),
                action = o.optString("action", ""),
                summary = o.optString("summary", ""),
                createdAtMs = parseIsoMs(o.optString("created_at"))
            )
        }

        db.withTransaction {
            if (patients.isNotEmpty()) db.medKeepDao().upsertPatients(patients)
            bps.forEach { db.medKeepDao().upsertBpReading(it) }
            if (logs.isNotEmpty()) db.medKeepDao().upsertActivityLogs(logs)
        }
        runCatching { BpGlanceWidget().updateAll(context) }
    }

    suspend fun saveBpReading(
        context: Context,
        patientId: String,
        patientName: String,
        systolic: Int,
        diastolic: Int,
        pulse: Int?,
        bpContext: BpContext,
        notes: String,
        existingId: String? = null
    ) = withContext(Dispatchers.IO) {
        val cfg = SupabaseConfigStore.load(context)
        val db = MedKeepRoomDatabase.getInstance(context)
        val familyId = cfg.activeFamilyId.ifBlank { "local-family" }
        val now = System.currentTimeMillis()

        val resolvedPatientId = resolveOrCreateLocalPatient(db, familyId, patientId, patientName, now)
        val id = existingId ?: UUID.randomUUID().toString()
        val reading = BpReadingEntity(
            id = id,
            familyId = familyId,
            patientId = resolvedPatientId,
            systolic = systolic,
            diastolic = diastolic,
            pulse = pulse,
            measuredAtMs = now,
            context = bpContext,
            notes = notes.trim(),
            recordedBy = cfg.userId.takeIf { it.isNotBlank() },
            createdBy = cfg.userId.takeIf { it.isNotBlank() },
            updatedAtMs = now,
            syncStatus = if (cfg.isConfigured) SyncStatus.PENDING else SyncStatus.SYNCED
        )

        val offlineOnly = LocalVaultKeyStore.isOfflineOnlyMode(context)
        val shouldQueueCloud = cfg.isConfigured && !offlineOnly

        db.withTransaction {
            db.medKeepDao().upsertBpReading(reading)
            if (shouldQueueCloud) {
                val encNotes = LocalVaultKeyStore.encryptIfEnabled(context, notes.trim())
                val payload = JSONObject()
                    .put("id", id)
                    .put("family_id", familyId)
                    .put("patient_id", resolvedPatientId)
                    .put("systolic", systolic)
                    .put("diastolic", diastolic)
                    .put("pulse", pulse ?: JSONObject.NULL)
                    .put("measured_at", Instant.ofEpochMilli(now).toString())
                    .put("context", bpContext.name)
                    .put("notes", encNotes)
                    .put("recorded_by", cfg.userId.ifBlank { JSONObject.NULL })
                    .put("created_by", cfg.userId.ifBlank { JSONObject.NULL })
                db.syncOutboxDao().enqueue(
                    SyncOutboxEntity(
                        id = UUID.randomUUID().toString(),
                        familyId = familyId,
                        entityType = "bp_readings",
                        entityId = id,
                        operation = OutboxOperation.UPSERT,
                        payloadJson = payload.toString(),
                        clientEventId = UUID.randomUUID().toString(),
                        createdAtMs = now
                    )
                )
            }
        }
        runCatching { BpGlanceWidget().updateAll(context) }
        if (shouldQueueCloud) MedKeepSyncWorker.enqueue(context)
    }

    suspend fun deleteBpReading(context: Context, reading: BpReadingEntity) = withContext(Dispatchers.IO) {
        val cfg = SupabaseConfigStore.load(context)
        val db = MedKeepRoomDatabase.getInstance(context)
        val now = System.currentTimeMillis()
        val shouldQueueCloud = cfg.isConfigured && !LocalVaultKeyStore.isOfflineOnlyMode(context)
        db.withTransaction {
            db.medKeepDao().softDeleteBpReading(reading.id, now)
            if (shouldQueueCloud) {
                val payload = JSONObject()
                    .put("id", reading.id)
                    .put("family_id", reading.familyId)
                    .put("patient_id", reading.patientId)
                    .put("systolic", reading.systolic)
                    .put("diastolic", reading.diastolic)
                    .put("deleted_at", Instant.ofEpochMilli(now).toString())
                db.syncOutboxDao().enqueue(
                    SyncOutboxEntity(
                        id = UUID.randomUUID().toString(),
                        familyId = reading.familyId,
                        entityType = "bp_readings",
                        entityId = reading.id,
                        operation = OutboxOperation.DELETE,
                        payloadJson = payload.toString(),
                        clientEventId = UUID.randomUUID().toString(),
                        createdAtMs = now
                    )
                )
            }
        }
        runCatching { BpGlanceWidget().updateAll(context) }
        if (shouldQueueCloud) MedKeepSyncWorker.enqueue(context)
    }

    private suspend fun resolveOrCreateLocalPatient(
        db: MedKeepRoomDatabase,
        familyId: String,
        preferredId: String,
        name: String,
        now: Long
    ): String {
        val existingById = db.medKeepDao().getPatientById(preferredId)
        if (existingById != null) return existingById.id
        val byName = db.medKeepDao().getAllPatients().firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (byName != null) return byName.id
        val created = PatientEntity(
            id = preferredId,
            familyId = familyId,
            name = name,
            updatedAtMs = now,
            syncStatus = SyncStatus.PENDING
        )
        db.medKeepDao().upsertPatients(listOf(created))
        return created.id
    }

    private fun parseIsoMs(iso: String): Long =
        runCatching { Instant.parse(iso).toEpochMilli() }.getOrElse { System.currentTimeMillis() }
}
