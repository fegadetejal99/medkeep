package com.medkeep.app.ui.dialogs

import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.security.LocalVaultKeyStore
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Composable
fun Catalog(query: String, select: (JSONObject) -> Unit) {
    val context = LocalContext.current
    var products by remember(query) { mutableStateOf(emptyList<JSONObject>()) }
    var message by remember(query) { mutableStateOf("") }
    var page by remember(query) { mutableIntStateOf(0) }
    val offline = LocalVaultKeyStore.isOfflineOnlyMode(context)
    LaunchedEffect(query,page,offline) {
        if (offline || query.trim().length < 3) return@LaunchedEffect
        delay(300)
        message = "Searching catalog…"
        try {
            products = withContext(Dispatchers.IO) {
                val cfg = SupabaseConfigStore.load(context)
                check(cfg.hasServerConfig)
                val q = URLEncoder.encode(query.trim(),"UTF-8")
                val conn = URL("${cfg.projectUrl}/functions/v1/api/medicines/search?q=$q&page=$page").openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 4000
                    conn.readTimeout = 8000
                    conn.instanceFollowRedirects = false
                    conn.setRequestProperty("apikey",cfg.anonKey)
                    if (!cfg.isSignedIn && cfg.anonKey.startsWith("eyJ")) conn.setRequestProperty("Authorization","Bearer ${cfg.anonKey}")
                    if (cfg.isSignedIn) conn.setRequestProperty("Authorization","Bearer ${cfg.accessToken}")
                    val rows = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getJSONArray("results")
                    List(rows.length()) { rows.getJSONObject(it) }
                } finally { conn.disconnect() }
            }
            message = if (products.isEmpty()) "No match. Enter details manually." else "Review strength and form before selecting."
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { message = "Catalog unavailable. Manual entry is available." }
    }
    Text(if (offline) "Offline · Enter medicine manually" else message.ifBlank { "Enter at least 3 letters to search or add manually." },style=MaterialTheme.typography.bodySmall)
    products.forEach { item ->
        TextButton(onClick={select(item)}) {
            Text(listOf(item.getString("name"),item.optString("strength").ifBlank { "Strength unknown" },
                item.optString("form").ifBlank { "Form unknown" },item.optString("route"),item.optString("source"))
                .filter(String::isNotBlank).joinToString(" · "))
        }
    }
    if (page > 0) TextButton(onClick={page--}) { Text("Previous matches") }
    if (products.size == 6) TextButton(onClick={page++}) { Text("More matches") }
}
