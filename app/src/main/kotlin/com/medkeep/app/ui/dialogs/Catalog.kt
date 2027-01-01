package com.medkeep.app.ui.dialogs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medkeep.app.data.ProductIndex
import com.medkeep.app.data.cloud.SupabaseConfigStore
import com.medkeep.app.domain.CatalogMatch
import com.medkeep.app.model.Medicine
import com.medkeep.app.ui.theme.BorderSubtle
import com.medkeep.app.ui.theme.GreenBg
import com.medkeep.app.ui.theme.GreenOk
import com.medkeep.app.ui.theme.SlateInk
import com.medkeep.app.ui.theme.SlateMuted
import com.medkeep.app.ui.theme.SurfaceMuted
import com.medkeep.app.ui.theme.TealDark
import com.medkeep.app.ui.theme.TealPrimary
import com.medkeep.app.ui.theme.TealSoft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val PAGE_SIZE = 6

@Composable
fun Catalog(
    query: String,
    saved: List<Medicine> = emptyList(),
    onManualEntry: (() -> Unit)? = null,
    select: (JSONObject) -> Unit
) {
    val context = LocalContext.current
    var local by remember(query, saved) { mutableStateOf(emptyList<JSONObject>()) }
    var products by remember(query) { mutableStateOf(emptyList<JSONObject>()) }
    var page by remember(query) { mutableIntStateOf(0) }
    var more by remember(query) { mutableStateOf(false) }
    var remotePage by remember(query) { mutableIntStateOf(0) }
    var message by remember(query) { mutableStateOf("") }
    val key = CatalogMatch.key(query)

    LaunchedEffect(query, saved) {
        if (key.length < 3) return@LaunchedEffect
        delay(60)
        local = withContext(Dispatchers.Default) { ProductIndex.matches(context, key, saved) }
    }
    LaunchedEffect(query, remotePage) {
        if (key.length < 3) return@LaunchedEffect
        val cfg = SupabaseConfigStore.load(context)
        if (!cfg.hasServerConfig) {
            more = false
            message = "Offline directory ready (246k+ Indian medicines)"
            return@LaunchedEffect
        }
        delay(300)
        message = "Searching online…"
        try {
            val result = withContext(Dispatchers.IO) {
                val q = URLEncoder.encode(query.trim(), "UTF-8")
                val conn = URL("${cfg.projectUrl}/functions/v1/api/medicines/search?q=$q&page=$remotePage").openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 4000
                    conn.readTimeout = 8000
                    conn.instanceFollowRedirects = false
                    conn.setRequestProperty("apikey", cfg.anonKey)
                    if (!cfg.isSignedIn && cfg.anonKey.startsWith("eyJ")) conn.setRequestProperty("Authorization", "Bearer ${cfg.anonKey}")
                    if (cfg.isSignedIn) conn.setRequestProperty("Authorization", "Bearer ${cfg.accessToken}")
                    val response = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    val rows = response.getJSONArray("results")
                    List(rows.length()) { rows.getJSONObject(it) } to response.getInt("total")
                } finally {
                    conn.disconnect()
                }
            }
            products = products + result.first
            more = (remotePage + 1) * PAGE_SIZE < result.second
            message = ""
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            more = false
            message = "Showing local matches only."
        }
    }

    val matches = remember(local, products, key) {
        (products + local).distinctBy { row ->
            listOf("source", "id", "name", "strength", "route", "form", "manufacturer", "ingredients", "release", "review")
                .map { row.optString(it) }
        }.sortedBy { item ->
            CatalogMatch.Index(listOf(item.optString("name"), item.optString("generic")), item.optString("strength")).rank(key) ?: 4
        }
    }
    val hasFuzzyTop = remember(matches) { matches.firstOrNull()?.optBoolean("fuzzyMatch", false) == true }
    val isSymptomQuery = remember(query) { com.medkeep.app.domain.FuzzyMedicineMatcher.isLikelySymptomQuery(query) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = androidx.compose.ui.graphics.Color.White,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = when {
                    key.length < 3 -> "Type 3+ letters to search 246k+ Indian & global medicines"
                    message == "Searching online…" && matches.isEmpty() -> "Searching catalog…"
                    isSymptomQuery && matches.isEmpty() -> "Tip: To find past medicines by symptom, open Meds → Medicine history."
                    matches.isEmpty() -> "No catalog match found — tap '+ Add custom medicine' below"
                    hasFuzzyTop -> "Did you mean \"${matches.first().optString("name")}\"? · Verify strength & form"
                    else -> "${matches.size} match(es) · ${message.ifBlank { "Tap to autofill" }}"
                },
                fontSize = 11.sp,
                color = if (hasFuzzyTop) TealDark else SlateMuted,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
            HorizontalDivider(color = BorderSubtle)

            if (message == "Searching online…" && matches.isEmpty()) {
                repeat(3) { idx ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(48.dp)
                                .height(18.dp)
                                .background(SurfaceMuted, RoundedCornerShape(6.dp))
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(12.dp)
                                    .background(SurfaceMuted, RoundedCornerShape(4.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.45f)
                                    .height(10.dp)
                                    .background(SurfaceMuted.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                            )
                        }
                    }
                    if (idx < 2) HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                }
            } else {
                matches.drop(page * PAGE_SIZE).take(PAGE_SIZE).forEachIndexed { idx, item ->
                    val country = item.optString("country")
                    val source = item.optString("source")
                    val isIndia = country.equals("India", true) || source.contains("India", true)
                    val formRaw = item.optString("form").trim()
                    val formBadge = formRaw.ifBlank { "Med" }.lowercase().replaceFirstChar { it.uppercase() }.take(8)
                    val title = listOf(item.getString("name"), item.optString("strength").takeIf(String::isNotBlank))
                        .filterNotNull().joinToString(" ")
                    val sub = listOfNotNull(
                        ProductIndex.display(item, "generic").takeIf(String::isNotBlank),
                        ProductIndex.display(item, "route").takeIf(String::isNotBlank),
                        ProductIndex.display(item, "manufacturer").takeIf(String::isNotBlank)
                    ).joinToString(" · ")

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { select(item) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isIndia) TealSoft else SurfaceMuted,
                            modifier = Modifier.width(52.dp)
                        ) {
                            Text(
                                text = formBadge,
                                color = if (isIndia) TealDark else SlateMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                color = SlateInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    fontSize = 11.sp,
                                    color = SlateMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        val isFuzzy = item.optBoolean("fuzzyMatch", false)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isFuzzy) com.medkeep.app.ui.theme.AmberBg else if (isIndia) GreenBg else SurfaceMuted
                        ) {
                            Text(
                                text = if (isFuzzy) "Close match" else if (isIndia) "India" else source.ifBlank { "Global" },
                                color = if (isFuzzy) com.medkeep.app.ui.theme.AmberWarning else if (isIndia) GreenOk else SlateMuted,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = BorderSubtle.copy(alpha = 0.65f))
                }
            }

            if (page > 0 || (page + 1) * PAGE_SIZE < matches.size || more) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (page > 0) TextButton(onClick = { page-- }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Prev", fontSize = 12.sp) } else Text("")
                    if ((page + 1) * PAGE_SIZE < matches.size) TextButton(onClick = { page++ }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("More matches", fontSize = 12.sp) }
                    if (more) TextButton(onClick = { more = false; remotePage++ }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Load online", fontSize = 12.sp) }
                }
                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.65f))
            }

            if (onManualEntry != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onManualEntry)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "+ Add custom medicine",
                        color = TealDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun ProductReview(raw: String, update: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val item = remember(raw) { ProductIndex.decode(raw) }
    val fields = linkedMapOf(
        "generic" to "Generic name",
        "aliases" to "Other names",
        "ingredients" to "Ingredients and strengths",
        "route" to "Route",
        "manufacturer" to "Manufacturer or labeler",
        "release" to "Release type",
        "country" to "Country",
        "category" to "Category",
        "concentration" to "Concentration"
    )
    if (item.has("source")) {
        Text(
            listOf(item.optString("source"), item.optString("externalId"), item.optString("syncedAt").take(10))
                .filter(String::isNotBlank).joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = TealDark
        )
        if (!expanded) fields.forEach { (field, label) ->
            ProductIndex.display(item, field).takeIf(String::isNotBlank)?.let {
                Text("$label · $it", style = MaterialTheme.typography.bodySmall, color = SlateMuted)
            }
        }
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Hide product details" else "Review product details")
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                fields.forEach { (field, label) ->
                    OutlinedTextField(
                        ProductIndex.display(item, field),
                        { value ->
                            val review = item.optJSONObject("review") ?: JSONObject()
                            update(item.put("review", review.put(field, value)).toString())
                        },
                        label = { Text(label) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
