package com.medkeep.app.data.cloud

import android.content.Context
import com.medkeep.app.BuildConfig
import com.medkeep.app.security.LocalVaultKeyStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class SupabaseConfig(
    val projectUrl: String = BuildConfig.SUPABASE_URL.trimEnd('/'),
    val anonKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim(),
    val accessToken: String = "",
    val refreshToken: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val activeFamilyId: String = "",
    val activeFamilyName: String = "",
    val userRole: String = "",
    val displayName: String = "",
    val lastSyncedAtMs: Long = 0L
) {
    val hasServerConfig: Boolean get() = projectUrl.startsWith("https://") && anonKey.isNotBlank()
    val isSignedIn: Boolean get() = hasServerConfig && accessToken.isNotBlank() && userId.isNotBlank()
    val isConfigured: Boolean get() = isSignedIn && activeFamilyId.isNotBlank()
}

data class AuthResult(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val confirmationRequired: Boolean = false
)

object SupabaseConfigStore {
    private const val PREFS = "medkeep_supabase_cfg"

    fun load(context: Context): SupabaseConfig {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val storedUrl = p.getString("project_url", "").orEmpty().trimEnd('/')
        val storedKey = p.getString("anon_key", "").orEmpty().trim()
        return SupabaseConfig(
            projectUrl = storedUrl.ifBlank { BuildConfig.SUPABASE_URL.trimEnd('/') },
            anonKey = storedKey.ifBlank { BuildConfig.SUPABASE_PUBLISHABLE_KEY.trim() },
            accessToken = LocalVaultKeyStore.decryptDeviceSecret(p.getString("access_token", "").orEmpty()),
            refreshToken = LocalVaultKeyStore.decryptDeviceSecret(p.getString("refresh_token", "").orEmpty()),
            userId = p.getString("user_id", "").orEmpty(),
            userEmail = p.getString("user_email", "").orEmpty(),
            activeFamilyId = p.getString("active_family_id", "").orEmpty(),
            activeFamilyName = p.getString("active_family_name", "").orEmpty(),
            userRole = p.getString("user_role", "").orEmpty(),
            displayName = p.getString("display_name", "").orEmpty(),
            lastSyncedAtMs = p.getLong("last_synced_at_ms", 0L)
        )
    }

    fun save(context: Context, cfg: SupabaseConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("project_url", cfg.projectUrl.trimEnd('/'))
            .putString("anon_key", cfg.anonKey.trim())
            .putString("access_token", LocalVaultKeyStore.encryptDeviceSecret(cfg.accessToken.trim()))
            .putString("refresh_token", LocalVaultKeyStore.encryptDeviceSecret(cfg.refreshToken.trim()))
            .putString("user_id", cfg.userId.trim())
            .putString("user_email", cfg.userEmail.trim())
            .putString("active_family_id", cfg.activeFamilyId.trim())
            .putString("active_family_name", cfg.activeFamilyName.trim())
            .putString("user_role", cfg.userRole.trim())
            .putString("display_name", cfg.displayName.trim())
            .putLong("last_synced_at_ms", cfg.lastSyncedAtMs)
            .apply()
    }

    fun clearSession(context: Context) {
        val prev = load(context)
        save(
            context,
            SupabaseConfig(
                projectUrl = prev.projectUrl,
                anonKey = prev.anonKey
            )
        )
    }
}

/**
 * Lightweight Supabase Auth client (Email/Password) using publishable/anon key only.
 */
object SupabaseAuthClient {
    fun signUp(projectUrl: String, publishableKey: String, email: String, password: String): AuthResult {
        val body = JSONObject().put("email", email.trim()).put("password", password)
        val res = postAuth(projectUrl, publishableKey, "/auth/v1/signup", body)
        val access = res.optString("access_token", "")
        val refresh = res.optString("refresh_token", "")
        val userObj = res.optJSONObject("user") ?: res
        return AuthResult(
            accessToken = access,
            refreshToken = refresh,
            userId = userObj.optString("id", ""),
            email = userObj.optString("email", email.trim()),
            confirmationRequired = access.isBlank()
        )
    }

    fun signIn(projectUrl: String, publishableKey: String, email: String, password: String): AuthResult {
        val body = JSONObject().put("email", email.trim()).put("password", password)
        val res = postAuth(projectUrl, publishableKey, "/auth/v1/token?grant_type=password", body)
        val userObj = res.optJSONObject("user")
        return AuthResult(
            accessToken = res.getString("access_token"),
            refreshToken = res.optString("refresh_token", ""),
            userId = userObj?.optString("id", "").orEmpty(),
            email = userObj?.optString("email", email.trim()).orEmpty()
        )
    }

    fun refreshSession(cfg: SupabaseConfig): AuthResult {
        val body = JSONObject().put("refresh_token", cfg.refreshToken)
        val res = postAuth(cfg.projectUrl, cfg.anonKey, "/auth/v1/token?grant_type=refresh_token", body)
        val userObj = res.optJSONObject("user")
        return AuthResult(
            accessToken = res.getString("access_token"),
            refreshToken = res.optString("refresh_token", cfg.refreshToken),
            userId = userObj?.optString("id", cfg.userId).orEmpty(),
            email = userObj?.optString("email", cfg.userEmail).orEmpty()
        )
    }

    fun signOut(cfg: SupabaseConfig) {
        if (!cfg.isSignedIn) return
        val conn = (URL("${cfg.projectUrl}/auth/v1/logout").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("apikey", cfg.anonKey)
            setRequestProperty("Authorization", "Bearer ${cfg.accessToken}")
        }
        runCatching { conn.responseCode }
    }

    private fun postAuth(projectUrl: String, publishableKey: String, path: String, body: JSONObject): JSONObject {
        val url = URL("${projectUrl.trimEnd('/')}$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("apikey", publishableKey.trim())
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val msg = runCatching {
                val j = JSONObject(text)
                j.optString("msg").ifBlank { j.optString("error_description").ifBlank { j.optString("message", text) } }
            }.getOrDefault(text)
            error(msg.ifBlank { "Auth error (HTTP $code)" })
        }
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }
}

/**
 * Lightweight Supabase REST / RPC / Storage client using only JDK HttpURLConnection.
 * Never stores or accepts service-role keys; uses user JWT + publishable/anon key only.
 */
object SupabaseRestClient {

    fun getRows(cfg: SupabaseConfig, table: String, query: String = ""): JSONArray {
        val suffix = if (query.isBlank()) "" else "?$query"
        val url = URL("${cfg.projectUrl}/rest/v1/$table$suffix")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("apikey", cfg.anonKey)
            setRequestProperty("Authorization", "Bearer ${cfg.accessToken}")
            setRequestProperty("Accept", "application/json")
        }
        val text = expectSuccess(conn)
        return if (text.isBlank()) JSONArray() else JSONArray(text)
    }

    fun upsertRow(cfg: SupabaseConfig, table: String, payloadJson: String) {
        val url = URL("${cfg.projectUrl}/rest/v1/$table")
        val conn = open(url, "POST", cfg, "application/json").apply {
            setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
        }
        conn.outputStream.use { it.write(payloadJson.toByteArray(Charsets.UTF_8)) }
        expectSuccess(conn)
    }

    fun callRpc(cfg: SupabaseConfig, fnName: String, body: JSONObject): JSONObject {
        val text = callRpcRaw(cfg, fnName, body)
        return if (text.isBlank() || text == "null") JSONObject() else JSONObject(text)
    }

    fun callRpcRaw(cfg: SupabaseConfig, fnName: String, body: JSONObject): String {
        val url = URL("${cfg.projectUrl}/rest/v1/rpc/$fnName")
        val conn = open(url, "POST", cfg, "application/json")
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        return expectSuccess(conn)
    }

    fun callRpcArray(cfg: SupabaseConfig, fnName: String, body: JSONObject = JSONObject()): JSONArray {
        val text = callRpcRaw(cfg, fnName, body)
        return if (text.isBlank() || text == "null") JSONArray() else JSONArray(text)
    }

    fun callEdgeFunction(cfg: SupabaseConfig, fnName: String, body: JSONObject): JSONObject {
        val url = URL("${cfg.projectUrl}/functions/v1/$fnName")
        val conn = open(url, "POST", cfg, "application/json")
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val text = expectSuccess(conn)
        if (text.isBlank()) error("Supabase function $fnName returned an empty response.")
        return JSONObject(text)
    }

    fun downloadPrivateDocument(cfg: SupabaseConfig, storagePath: String): ByteArray {
        val url = URL("${cfg.projectUrl}/storage/v1/object/medical-documents/$storagePath")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("apikey", cfg.anonKey)
            setRequestProperty("Authorization", "Bearer ${cfg.accessToken}")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            val err = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            error("Supabase download HTTP $code: $err")
        }
        return conn.inputStream.use { it.readBytes() }
    }

    fun uploadPrivateDocument(cfg: SupabaseConfig, storagePath: String, file: File, mimeType: String) {
        val url = URL("${cfg.projectUrl}/storage/v1/object/medical-documents/$storagePath")
        val conn = open(url, "POST", cfg, mimeType.ifBlank { "application/octet-stream" }).apply {
            setRequestProperty("x-upsert", "true")
        }
        file.inputStream().use { input -> conn.outputStream.use { out -> input.copyTo(out) } }
        expectSuccess(conn)
    }

    private fun open(url: URL, method: String, cfg: SupabaseConfig, contentType: String): HttpURLConnection =
        (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("apikey", cfg.anonKey)
            setRequestProperty("Authorization", "Bearer ${cfg.accessToken}")
            setRequestProperty("Content-Type", contentType)
        }

    private fun expectSuccess(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) error("Supabase HTTP $code: $body")
        return body
    }
}
