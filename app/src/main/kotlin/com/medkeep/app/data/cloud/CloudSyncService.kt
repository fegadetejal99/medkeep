package com.medkeep.app.data.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.glance.appwidget.updateAll
import androidx.room.withTransaction
import com.medkeep.app.data.local.ActivityLogEntity
import com.medkeep.app.data.local.BpReadingEntity
import com.medkeep.app.data.local.DocumentEntity
import com.medkeep.app.data.local.DoseLogEntity
import com.medkeep.app.data.local.EmergencyInfoEntity
import com.medkeep.app.data.local.MedKeepRoomDatabase
import com.medkeep.app.data.local.MedicineEntity
import com.medkeep.app.data.local.PatientEntity
import com.medkeep.app.data.local.SyncOutboxEntity
import com.medkeep.app.data.local.VaccinationEntity
import com.medkeep.app.data.migration.LegacySqliteToRoomMigrator
import com.medkeep.app.model.BpContext
import com.medkeep.app.model.DocumentType
import com.medkeep.app.model.DoseLogStatus
import com.medkeep.app.model.DoseSlot
import com.medkeep.app.model.MedicineStatus
import com.medkeep.app.model.OutboxOperation
import com.medkeep.app.model.ReminderMode
import com.medkeep.app.model.SyncStatus
import com.medkeep.app.model.TreatmentType
import com.medkeep.app.security.LocalVaultKeyStore
import com.medkeep.app.security.VaultCryptoEngine
import com.medkeep.app.widget.BpGlanceWidget
import com.medkeep.app.workers.MedKeepSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID

data class WorkspaceSummary(
    val familyId: String,
    val familyName: String,
    val role: String,
    val displayName: String,
    val vaultFingerprint: String = ""
)

data class InvitationSummary(
    val id: String,
    val expiresAt: String,
    val revokedAt: String?,
    val acceptedAt: String?
)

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
            if (!auth.confirmationRequired) SupabaseConfigStore.save(context, cfg)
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
        val raw = SupabaseRestClient.callRpcRaw(
            cfg,
            "create_family_workspace",
            JSONObject().put("p_name", familyName.trim()).put("p_display_name", displayName.trim()).put("p_phone", phone.trim())
        )
        val familyId = raw.trim().trim('"')
        val fp = LocalVaultKeyStore.getFingerprint(context)
        runCatching {
            SupabaseRestClient.callRpcRaw(
                cfg,
                "set_family_vault_fingerprint",
                JSONObject().put("p_family_id", familyId).put("p_fingerprint", fp)
            )
        }
        cfg = cfg.copy(activeFamilyId = familyId, activeFamilyName = familyName.trim(), userRole = "OWNER", displayName = displayName.trim())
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
        val raw = SupabaseRestClient.callRpcRaw(
            cfg,
            "accept_family_invitation",
            JSONObject().put("p_invite_code", inviteCode.trim().uppercase()).put("p_display_name", displayName.trim()).put("p_phone", phone.trim())
        )
        val familyId = raw.trim().trim('"')
        cfg = loadWorkspaceById(cfg, familyId, displayName.trim())
        SupabaseConfigStore.save(context, cfg)
        pullFamilyWorkspace(context, cfg)
        MedKeepSyncWorker.enqueue(context)
        cfg
    }

    suspend fun listMyWorkspaces(context: Context): List<WorkspaceSummary> = withContext(Dispatchers.IO) {
        requireCloudAllowed(context)
        val cfg = ensureFreshSession(context, SupabaseConfigStore.load(context))
        if (!cfg.isSignedIn) return@withContext emptyList()
        val encodedUid = URLEncoder.encode(cfg.userId, "UTF-8")
        val memberships = SupabaseRestClient.getRows(
            cfg,
            "family_members",
            "user_id=eq.$encodedUid&deleted_at=is.null&select=family_id,role,display_name"
        )
        (0 until memberships.length()).map { i ->
            val m = memberships.getJSONObject(i)
            val famId = m.getString("family_id")
            val famArr = SupabaseRestClient.getRows(
                cfg,
                "families",
                "id=eq.${URLEncoder.encode(famId, "UTF-8")}&select=name,vault_fingerprint&limit=1"
            )
            val famObj = if (famArr.length() > 0) famArr.getJSONObject(0) else JSONObject()
            WorkspaceSummary(
                familyId = famId,
                familyName = famObj.optString("name", "Family Workspace"),
                role = m.optString("role", "MEMBER"),
                displayName = m.optString("display_name", ""),
                vaultFingerprint = famObj.optString("vault_fingerprint", "").takeIf { it != "null" }.orEmpty()
            )
        }
    }

    suspend fun switchWorkspace(context: Context, workspace: WorkspaceSummary): SupabaseConfig = withContext(Dispatchers.IO) {
        requireCloudAllowed(context)
        val cfg = ensureFreshSession(context, SupabaseConfigStore.load(context)).copy(
            activeFamilyId = workspace.familyId,
            activeFamilyName = workspace.familyName,
            userRole = workspace.role,
            displayName = workspace.displayName
        )
        SupabaseConfigStore.save(context, cfg)
        pullFamilyWorkspace(context, cfg)
        cfg
    }

    suspend fun createInviteCode(context: Context, expiresHours: Int = 72): Pair<String, String> =
        withContext(Dispatchers.IO) {
            requireCloudAllowed(context)
            val cfg = ensureFreshSession(context, SupabaseConfigStore.load(context))
            val res = SupabaseRestClient.callRpc(
                cfg,
                "create_family_invitation",
                JSONObject().put("p_family_id", cfg.activeFamilyId).put("p_expires_hours", expiresHours)
            )
            res.getString("code") to res.optString("expires_at", "")
        }

    suspend fun listInvitations(context: Context): List<InvitationSummary> = withContext(Dispatchers.IO) {
        requireCloudAllowed(context)
        val cfg = ensureFreshSession(context, SupabaseConfigStore.load(context))
        val arr = SupabaseRestClient.callRpcArray(cfg, "list_family_invitations", JSONObject().put("p_family_id", cfg.activeFamilyId))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            InvitationSummary(
                id = o.getString("id"),
                expiresAt = o.optString("expires_at", ""),
                revokedAt = o.optString("revoked_at").takeIf { it.isNotBlank() && it != "null" },
                acceptedAt = o.optString("accepted_at").takeIf { it.isNotBlank() && it != "null" }
            )
        }
    }

    suspend fun revokeInvitation(context: Context, invitationId: String) = withContext(Dispatchers.IO) {
        requireCloudAllowed(context)
        val cfg = ensureFreshSession(context, SupabaseConfigStore.load(context))
        SupabaseRestClient.callRpcRaw(cfg, "revoke_family_invitation", JSONObject().put("p_invitation_id", invitationId))
    }

    suspend fun downloadAndDecryptDocument(context: Context, doc: DocumentEntity): File = withContext(Dispatchers.IO) {
        requireCloudAllowed(context)
        val path = doc.storagePath ?: error("No cloud file attached.")
        val cfg = ensureFreshSession(context, SupabaseConfigStore.load(context))
        val rawBytes = SupabaseRestClient.downloadPrivateDocument(cfg, path)
        val plainBytes = runCatching {
            VaultCryptoEngine.decryptBytes(rawBytes, LocalVaultKeyStore.getOrCreateKey(context))
        }.getOrElse {
            throw SecurityException("Could not open this document. Check that this device has the family's recovery bundle.")
        }
        val dir = File(context.filesDir, "documents").apply { mkdirs() }
        val ext = path.substringAfterLast('.', "pdf")
        File(dir, "${doc.id}.$ext").apply { writeBytes(plainBytes) }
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
            // Reset backoff so user-initiated "Sync Now" immediately retries stuck outbox rows
            MedKeepRoomDatabase.getInstance(context).syncOutboxDao().resetAllBackoffs()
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
            val refreshed = SupabaseAuthClient.refreshSession(cfg)
            cfg.copy(
                accessToken = refreshed.accessToken,
                refreshToken = refreshed.refreshToken,
                userId = refreshed.userId.ifBlank { cfg.userId },
                userEmail = refreshed.email.ifBlank { cfg.userEmail }
            ).also { SupabaseConfigStore.save(context, it) }
        }.getOrDefault(cfg)
    }

    private fun loadExistingWorkspace(cfg: SupabaseConfig): SupabaseConfig =
        runCatching {
            val encodedUid = URLEncoder.encode(cfg.userId, "UTF-8")
            val memberships = SupabaseRestClient.getRows(
                cfg, "family_members", "user_id=eq.$encodedUid&deleted_at=is.null&select=family_id,role,display_name&limit=1"
            )
            if (memberships.length() == 0) return cfg
            val m = memberships.getJSONObject(0)
            loadWorkspaceById(cfg, m.getString("family_id"), m.optString("display_name", cfg.displayName), m.optString("role", "MEMBER"))
        }.getOrDefault(cfg)

    private fun loadWorkspaceById(cfg: SupabaseConfig, famId: String, fallbackName: String, fallbackRole: String = "MEMBER"): SupabaseConfig =
        runCatching {
            val fams = SupabaseRestClient.getRows(cfg, "families", "id=eq.${URLEncoder.encode(famId, "UTF-8")}&select=name&limit=1")
            val famName = if (fams.length() > 0) fams.getJSONObject(0).optString("name", "") else ""
            cfg.copy(activeFamilyId = famId, activeFamilyName = famName, userRole = fallbackRole, displayName = fallbackName)
        }.getOrDefault(cfg.copy(activeFamilyId = famId, displayName = fallbackName, userRole = fallbackRole))

    suspend fun pullFamilyWorkspace(context: Context, cfg: SupabaseConfig) = withContext(Dispatchers.IO) {
        if (LocalVaultKeyStore.isOfflineOnlyMode(context) || !cfg.isConfigured) return@withContext
        val famEncoded = URLEncoder.encode(cfg.activeFamilyId, "UTF-8")
        val db = MedKeepRoomDatabase.getInstance(context)
        fun dec(v: String): String = LocalVaultKeyStore.decryptIfEncrypted(context, v)
        fun fetch(table: String, q: String, includeTombstones: Boolean = true): JSONArray {
            val currentRows = SupabaseRestClient.getRows(cfg, table, q)
            if (!includeTombstones || !q.contains("deleted_at=is.null")) return currentRows

            val tombstoneQuery = q
                .replace("deleted_at=is.null", "deleted_at=not.is.null")
                .replace(Regex("&limit=\\d+"), "")
            val deletedRows = JSONArray()
            var offset = 0
            while (true) {
                val page = SupabaseRestClient.getRows(cfg, table, "$tombstoneQuery&limit=500&offset=$offset")
                for (i in 0 until page.length()) deletedRows.put(page.getJSONObject(i))
                if (page.length() < 500) break
                offset += 500
            }
            return JSONArray().apply {
                for (i in 0 until currentRows.length()) put(currentRows.getJSONObject(i))
                for (i in 0 until deletedRows.length()) put(deletedRows.getJSONObject(i))
            }
        }

        val patientsJson = fetch("patients", "family_id=eq.$famEncoded&deleted_at=is.null")
        val patients = (0 until patientsJson.length()).map { i ->
            val o = patientsJson.getJSONObject(i)
            PatientEntity(
                id = o.getString("id"), familyId = o.getString("family_id"),
                linkedUserId = o.optString("linked_user_id").takeIf { it.isNotBlank() && it != "null" },
                name = dec(o.getString("name")), relationship = o.optString("relationship", "OTHER"),
                age = if (o.isNull("age")) null else o.optInt("age"),
                bloodGroup = o.optString("blood_group", "Unknown"), notes = dec(o.optString("notes", "")),
                updatedAtMs = parseIsoMs(o.optString("updated_at")),
                deletedAtMs = o.optString("deleted_at").takeIf { it.isNotBlank() && it != "null" }?.let(::parseIsoMs),
                syncStatus = SyncStatus.SYNCED
            )
        }

        val emergJson = fetch("emergency_info", "family_id=eq.$famEncoded&deleted_at=is.null")
        val emergencies = (0 until emergJson.length()).map { i ->
            val o = emergJson.getJSONObject(i)
            EmergencyInfoEntity(
                id = o.getString("id"), familyId = o.getString("family_id"), patientId = o.getString("patient_id"),
                allergies = dec(o.optString("allergies", "")), chronicConditions = dec(o.optString("chronic_conditions", "")),
                primaryDoctor = dec(o.optString("primary_doctor", "")), doctorPhone = dec(o.optString("doctor_phone", "")),
                emergencyContactName = dec(o.optString("emergency_contact_name", "")),
                emergencyContactPhone = dec(o.optString("emergency_contact_phone", "")),
                insuranceInfo = dec(o.optString("insurance_info", "")), notes = dec(o.optString("notes", "")),
                updatedAtMs = parseIsoMs(o.optString("updated_at")),
                deletedAtMs = o.optString("deleted_at").takeIf { it.isNotBlank() && it != "null" }?.let(::parseIsoMs),
                syncStatus = SyncStatus.SYNCED
            )
        }

        val medsJson = fetch("medicines", "family_id=eq.$famEncoded&deleted_at=is.null")
        val meds = (0 until medsJson.length()).map { i ->
            val o = medsJson.getJSONObject(i)
            val slotsArr = o.optJSONArray("slots") ?: JSONArray()
            val slotsCsv = (0 until slotsArr.length()).joinToString(",") { slotsArr.getString(it) }.ifBlank { "MORNING" }
            MedicineEntity(
                id = o.getString("id"), familyId = o.getString("family_id"), patientId = o.getString("patient_id"),
                name = dec(o.getString("name")), strength = o.optString("strength", ""), form = o.optString("form", "Tablet"),
                doseAmount = o.optDouble("dose_amount", 1.0), unit = o.optString("unit", "tablets"),
                slotsCsv = slotsCsv, slotTimesJson = o.optJSONObject("slot_times")?.toString() ?: """{"MORNING":"08:00"}""",
                instructions = dec(o.optString("instructions", "After food")), prescribedBy = dec(o.optString("prescribed_by", "")),
                treatmentType = runCatching { TreatmentType.valueOf(o.optString("treatment_type", "REGULAR")) }.getOrDefault(TreatmentType.REGULAR),
                status = runCatching { MedicineStatus.valueOf(o.optString("status", "ACTIVE")) }.getOrDefault(MedicineStatus.ACTIVE),
                startDateIso = o.optString("start_date", ""), endDateIso = o.optString("end_date").takeIf { it.isNotBlank() && it != "null" },
                trackStock = o.optBoolean("track_stock", true), refillEnabled = o.optBoolean("refill_enabled", true),
                stockCount = o.optDouble("stock_count", 0.0), refillThreshold = o.optDouble("refill_threshold", 5.0),
                reminderEnabled = o.optBoolean("reminder_enabled", true),
                reminderMode = runCatching { ReminderMode.valueOf(o.optString("reminder_mode", "NOTIFICATION")) }.getOrDefault(ReminderMode.NOTIFICATION),
                vibrate = o.optBoolean("vibrate", true), snoozeMinutes = o.optInt("snooze_minutes", 10),
                repeatUnacked = o.optBoolean("repeat_unacked", false), maxRepeats = o.optInt("max_repeats", 3),
                notes = dec(o.optString("notes", "")), updatedAtMs = parseIsoMs(o.optString("updated_at")),
                deletedAtMs = o.optString("deleted_at").takeIf { it.isNotBlank() && it != "null" }?.let(::parseIsoMs),
                syncStatus = SyncStatus.SYNCED
            )
        }

        val dosesJson = fetch("dose_logs", "family_id=eq.$famEncoded&deleted_at=is.null&order=taken_at.desc&limit=300")
        val doses = (0 until dosesJson.length()).map { i ->
            val o = dosesJson.getJSONObject(i)
            DoseLogEntity(
                id = o.getString("id"), familyId = o.getString("family_id"), patientId = o.getString("patient_id"),
                medicineId = o.getString("medicine_id"), doseSlotId = o.getString("dose_slot_id"),
                doseDateIso = o.getString("dose_date"),
                slot = runCatching { DoseSlot.valueOf(o.optString("slot", "MORNING")) }.getOrDefault(DoseSlot.MORNING),
                doseAmount = o.optDouble("dose_amount", 1.0),
                status = runCatching { DoseLogStatus.valueOf(o.optString("status", "CONFIRMED")) }.getOrDefault(DoseLogStatus.CONFIRMED),
                takenAtMs = parseIsoMs(o.optString("taken_at")),
                takenByUserId = o.optString("taken_by_user_id").takeIf { it.isNotBlank() && it != "null" },
                takenByName = o.optString("taken_by_name", ""),
                updatedAtMs = parseIsoMs(o.optString("updated_at")),
                deletedAtMs = o.optString("deleted_at").takeIf { it.isNotBlank() && it != "null" }?.let(::parseIsoMs),
                syncStatus = SyncStatus.SYNCED
            )
        }

        val vaxJson = fetch("vaccinations", "family_id=eq.$famEncoded&deleted_at=is.null")
        val vaxes = (0 until vaxJson.length()).map { i ->
            val o = vaxJson.getJSONObject(i)
            VaccinationEntity(
                id = o.getString("id"), familyId = o.getString("family_id"), patientId = o.getString("patient_id"),
                vaccineName = dec(o.getString("vaccine_name")), doseLabel = o.optString("dose_label", "Dose 1"),
                givenDateIso = o.getString("given_date"),
                nextDueDateIso = o.optString("next_due_date").takeIf { it.isNotBlank() && it != "null" },
                facility = dec(o.optString("facility", "")), notes = dec(o.optString("notes", "")),
                updatedAtMs = parseIsoMs(o.optString("updated_at")),
                deletedAtMs = o.optString("deleted_at").takeIf { it.isNotBlank() && it != "null" }?.let(::parseIsoMs),
                syncStatus = SyncStatus.SYNCED
            )
        }

        val docsJson = fetch("documents", "family_id=eq.$famEncoded&deleted_at=is.null")
        val docs = (0 until docsJson.length()).map { i ->
            val o = docsJson.getJSONObject(i)
            DocumentEntity(
                id = o.getString("id"), familyId = o.getString("family_id"), patientId = o.getString("patient_id"),
                docType = runCatching { DocumentType.valueOf(o.optString("doc_type", "OTHER")) }.getOrDefault(DocumentType.OTHER),
                title = dec(o.getString("title")), providerName = dec(o.optString("provider_name", "")),
                facilityName = dec(o.optString("facility_name", "")), documentDateIso = o.getString("document_date"),
                summaryNotes = dec(o.optString("summary_notes", "")), notes = dec(o.optString("notes", "")),
                storagePath = o.optString("storage_path").takeIf { it.isNotBlank() && it != "null" },
                originalFilename = dec(o.optString("original_filename", "")),
                mimeType = o.optString("mime_type", ""),
                fileSizeBytes = if (o.isNull("file_size_bytes")) null else o.optLong("file_size_bytes"),
                sha256Hash = o.optString("sha256_hash").takeIf { it.isNotBlank() && it != "null" },
                updatedAtMs = parseIsoMs(o.optString("updated_at")),
                deletedAtMs = o.optString("deleted_at").takeIf { it.isNotBlank() && it != "null" }?.let(::parseIsoMs),
                syncStatus = SyncStatus.SYNCED
            )
        }

        val bpJson = fetch("bp_readings", "family_id=eq.$famEncoded&deleted_at=is.null&order=measured_at.desc&limit=250")
        val bps = (0 until bpJson.length()).map { i ->
            val o = bpJson.getJSONObject(i)
            BpReadingEntity(
                id = o.getString("id"), familyId = o.getString("family_id"), patientId = o.getString("patient_id"),
                systolic = o.getInt("systolic"), diastolic = o.getInt("diastolic"),
                pulse = if (o.isNull("pulse")) null else o.optInt("pulse"),
                measuredAtMs = parseIsoMs(o.optString("measured_at")),
                context = runCatching { BpContext.valueOf(o.optString("context", "RESTING")) }.getOrDefault(BpContext.RESTING),
                notes = dec(o.optString("notes", "")),
                recordedBy = o.optString("recorded_by").takeIf { it.isNotBlank() && it != "null" },
                updatedAtMs = parseIsoMs(o.optString("updated_at")),
                deletedAtMs = o.optString("deleted_at").takeIf { it.isNotBlank() && it != "null" }?.let(::parseIsoMs),
                syncStatus = SyncStatus.SYNCED
            )
        }

        val logsJson = fetch("activity_logs", "family_id=eq.$famEncoded&order=created_at.desc&limit=100", includeTombstones = false)
        val logs = (0 until logsJson.length()).map { i ->
            val o = logsJson.getJSONObject(i)
            ActivityLogEntity(
                id = o.getString("id"), familyId = o.getString("family_id"),
                actorUserId = o.optString("actor_user_id").takeIf { it.isNotBlank() && it != "null" },
                actorName = o.optString("actor_name", ""), entityType = o.optString("entity_type", ""),
                entityId = o.optString("entity_id", ""), action = o.optString("action", ""),
                summary = o.optString("summary", ""), createdAtMs = parseIsoMs(o.optString("created_at"))
            )
        }

        db.withTransaction {
            if (patients.isNotEmpty()) db.medKeepDao().upsertPatients(patients)
            if (emergencies.isNotEmpty()) db.medKeepDao().upsertEmergencyInfos(emergencies)
            if (meds.isNotEmpty()) db.medKeepDao().upsertMedicines(meds)
            if (doses.isNotEmpty()) db.medKeepDao().upsertDoseLogs(doses)
            if (vaxes.isNotEmpty()) db.medKeepDao().upsertVaccinations(vaxes)
            if (docs.isNotEmpty()) db.medKeepDao().upsertDocuments(docs)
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
            id = id, familyId = familyId, patientId = resolvedPatientId,
            systolic = systolic, diastolic = diastolic, pulse = pulse, measuredAtMs = now,
            context = bpContext, notes = notes.trim(),
            recordedBy = cfg.userId.takeIf { it.isNotBlank() }, createdBy = cfg.userId.takeIf { it.isNotBlank() },
            updatedAtMs = now, syncStatus = if (cfg.isConfigured) SyncStatus.PENDING else SyncStatus.SYNCED
        )
        val shouldQueueCloud = cfg.isConfigured && !LocalVaultKeyStore.isOfflineOnlyMode(context)
        db.withTransaction {
            db.medKeepDao().upsertBpReading(reading)
            if (shouldQueueCloud) {
                val payload = JSONObject()
                    .put("id", id).put("family_id", familyId).put("patient_id", resolvedPatientId)
                    .put("systolic", systolic).put("diastolic", diastolic).put("pulse", pulse ?: JSONObject.NULL)
                    .put("measured_at", Instant.ofEpochMilli(now).toString()).put("context", bpContext.name)
                    .put("notes", LocalVaultKeyStore.encryptIfEnabled(context, notes.trim()))
                    .put("recorded_by", cfg.userId.ifBlank { JSONObject.NULL })
                    .put("created_by", cfg.userId.ifBlank { JSONObject.NULL })
                db.syncOutboxDao().enqueue(
                    SyncOutboxEntity(UUID.randomUUID().toString(), familyId, "bp_readings", id, OutboxOperation.UPSERT, payload.toString(), UUID.randomUUID().toString(), createdAtMs = now)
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
                    .put("id", reading.id).put("family_id", reading.familyId).put("patient_id", reading.patientId)
                    .put("systolic", reading.systolic).put("diastolic", reading.diastolic)
                    .put("deleted_at", Instant.ofEpochMilli(now).toString())
                db.syncOutboxDao().enqueue(
                    SyncOutboxEntity(UUID.randomUUID().toString(), reading.familyId, "bp_readings", reading.id, OutboxOperation.DELETE, payload.toString(), UUID.randomUUID().toString(), createdAtMs = now)
                )
            }
        }
        runCatching { BpGlanceWidget().updateAll(context) }
        if (shouldQueueCloud) MedKeepSyncWorker.enqueue(context)
    }

    private suspend fun resolveOrCreateLocalPatient(db: MedKeepRoomDatabase, familyId: String, preferredId: String, name: String, now: Long): String {
        db.medKeepDao().getPatientById(preferredId)?.let { return it.id }
        db.medKeepDao().getAllPatients().firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { return it.id }
        val created = PatientEntity(id = preferredId, familyId = familyId, name = name, updatedAtMs = now, syncStatus = SyncStatus.PENDING)
        db.medKeepDao().upsertPatients(listOf(created))
        return created.id
    }

    private fun parseIsoMs(iso: String): Long =
        runCatching { Instant.parse(iso).toEpochMilli() }.getOrElse { System.currentTimeMillis() }
}
