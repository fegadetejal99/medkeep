package com.medkeep.app.ui.dialogs

import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import com.medkeep.app.data.ProductIndex
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.domain.CatalogMatch
import com.medkeep.app.model.Medicine
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val PAGE_SIZE=6

@Composable
fun Catalog(query: String, saved: List<Medicine> = emptyList(), select: (JSONObject) -> Unit) {
    val context = LocalContext.current
    var local by remember(query,saved) { mutableStateOf(emptyList<JSONObject>()) }
    var products by remember(query) { mutableStateOf(emptyList<JSONObject>()) }
    var page by remember(query) { mutableIntStateOf(0) }
    var more by remember(query) { mutableStateOf(false) }
    var remotePage by remember(query) { mutableIntStateOf(0) }
    var message by remember(query) { mutableStateOf("") }
    val key=CatalogMatch.key(query)
    LaunchedEffect(query,saved) {
        if(key.length<3) return@LaunchedEffect
        delay(300)
        local=withContext(Dispatchers.Default) { ProductIndex.matches(context,key,saved) }
    }
    LaunchedEffect(query,remotePage) {
        if (key.length < 3) return@LaunchedEffect
        delay(300)
        message = "Searching online…"
        try {
            val result = withContext(Dispatchers.IO) {
                val cfg = SupabaseConfigStore.load(context)
                check(cfg.hasServerConfig)
                val q = URLEncoder.encode(query.trim(),"UTF-8")
                val conn = URL("${cfg.projectUrl}/functions/v1/api/medicines/search?q=$q&page=$remotePage").openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 4000
                    conn.readTimeout = 8000
                    conn.instanceFollowRedirects = false
                    conn.setRequestProperty("apikey",cfg.anonKey)
                    if (!cfg.isSignedIn && cfg.anonKey.startsWith("eyJ")) conn.setRequestProperty("Authorization","Bearer ${cfg.anonKey}")
                    if (cfg.isSignedIn) conn.setRequestProperty("Authorization","Bearer ${cfg.accessToken}")
                    val response=JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val rows=response.getJSONArray("results")
                    List(rows.length()) { rows.getJSONObject(it) } to response.getInt("total")
                } finally { conn.disconnect() }
            }
            products=products+result.first
            more=(remotePage+1)*PAGE_SIZE < result.second
            message=""
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { more=false; message="Showing local matches only." }
    }
    val matches=remember(local,products,key) {
        (products+local).distinctBy { row ->
            listOf("source","id","name","strength","route","form","manufacturer","ingredients","release","review")
                .map { row.optString(it) }
        }.sortedBy { item ->
            CatalogMatch.Index(listOf(item.optString("name"),item.optString("generic")),item.optString("strength")).rank(key) ?: 4
        }
    }
    Text(when {
        key.length<3 -> "Type 3 letters to search, or enter manually."
        message=="Searching online…" && matches.isEmpty() -> message
        matches.isEmpty() -> "No match. Enter details manually."
        else -> "Check the exact product, strength and form. " + message
    },style=MaterialTheme.typography.bodySmall)
    matches.drop(page*PAGE_SIZE).take(PAGE_SIZE).forEach { item ->
        TextButton(onClick={select(item)}) {
            Text(listOf(item.getString("name"),item.optString("strength").ifBlank { "Strength unknown" },
                item.optString("form").ifBlank { "Form unknown" },ProductIndex.display(item,"route"),
                ProductIndex.display(item,"manufacturer"),item.optString("source"),item.optString("externalId"))
                .filter(String::isNotBlank).joinToString(" · "))
        }
    }
    if (page > 0) TextButton(onClick={page--}) { Text("Previous matches") }
    if ((page+1)*PAGE_SIZE<matches.size) TextButton(onClick={page++}) { Text("More matches") }
    if (more) TextButton(onClick={more=false;remotePage++}) { Text("Load more online") }
}

@Composable
fun ProductReview(raw: String, update: (String)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    val item=remember(raw) { ProductIndex.decode(raw) }
    val fields=linkedMapOf("generic" to "Generic name","aliases" to "Other names","ingredients" to "Ingredients and strengths",
        "route" to "Route","manufacturer" to "Manufacturer or labeler","release" to "Release type",
        "country" to "Country","category" to "Category","concentration" to "Concentration")
    if(item.has("source")) {
        Text(listOf(item.optString("source"),item.optString("externalId"),item.optString("syncedAt").take(10))
            .filter(String::isNotBlank).joinToString(" · "),style=MaterialTheme.typography.labelMedium)
        if (!expanded) fields.forEach { (field,label) ->
            ProductIndex.display(item,field).takeIf(String::isNotBlank)?.let { Text("$label · $it",style=MaterialTheme.typography.bodySmall) }
        }
    }
    TextButton(onClick={expanded=!expanded}) { Text(if(expanded) "Hide product details" else "Review product details") }
    if (expanded) fields.forEach { (field,label) ->
        OutlinedTextField(ProductIndex.display(item,field),{ value ->
            val review=item.optJSONObject("review") ?: JSONObject()
            update(item.put("review",review.put(field,value)).toString())
        },label={Text(label)})
    }
}
