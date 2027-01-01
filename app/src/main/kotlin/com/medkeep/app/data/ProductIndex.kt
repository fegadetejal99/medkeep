package com.medkeep.app.data

import android.content.Context
import com.medkeep.app.domain.CatalogMatch
import com.medkeep.app.model.Medicine
import org.json.JSONArray
import org.json.JSONObject

object ProductIndex {
    private class Product(val item: JSONObject, val priority: Int) {
        val searchable = CatalogMatch.Index(
            listOf(item.optString("name"), item.optString("generic")) +
                stringList(item, "aliases") +
                ingredientNames(item),
            listOf("strength", "form", "route", "manufacturer", "category")
                .joinToString(" ") { item.optString(it) }
        )
    }

    private var entries: List<Product>? = null

    private fun stringList(item: JSONObject, field: String): List<String> {
        val arr = item.optJSONArray(field) ?: return listOfNotNull(item.optString(field).takeIf(String::isNotBlank))
        return List(arr.length()) { arr.optString(it) }.filter(String::isNotBlank)
    }

    private fun ingredientNames(item: JSONObject): List<String> {
        val list = item.optJSONArray("ingredients") ?: return emptyList()
        return List(list.length()) { list.optJSONObject(it)?.optString("name").orEmpty() }
    }

    private fun loadAsset(context: Context, assetName: String, priority: Int): List<Product> =
        runCatching {
            val raw = context.assets.open(assetName).bufferedReader().use { it.readText() }
            val array = JSONArray(raw)
            List(array.length()) { Product(array.getJSONObject(it), priority) }
        }.getOrDefault(emptyList())

    @Synchronized
    private fun products(context: Context): List<Product> {
        entries?.let { return it }
        // Indian fallback catalog loads first (priority 1), then global openFDA catalog (priority 2).
        val india = loadAsset(context, "catalog_india.json", priority = 1)
        val global = loadAsset(context, "catalog.json", priority = 2)
        return (india + global).also { entries = it }
    }

    fun matches(context: Context, query: String, saved: List<Medicine>): List<JSONObject> {
        val key = CatalogMatch.key(query)
        if (key.length < 3) return emptyList()
        val local = saved.map { med ->
            val item = decode(med.productJson)
            item.put("name", med.name).put("form", med.form).put("strength", med.strength)
            if (!item.has("source")) item.put("source", "Manual")
            Product(item, priority = 0)
        }
        val curatedAndGlobal = (local + products(context))
            .mapNotNull { product ->
                product.searchable.rank(key)?.let { rank -> Triple(rank, product.priority, product.item) }
            }
            .sortedWith(compareBy<Triple<Int, Int, JSONObject>> { it.first }.thenBy { it.second })
            .map { it.third }

        // Append matches from the full ~246k offline Indian medicine SQLite directory.
        val fullIndia = IndianMedicineDb.search(context, query, limit = 30)
        val seenKeys = mutableSetOf<String>()
        return (curatedAndGlobal + fullIndia).filter { obj ->
            val k = "${obj.optString("name").lowercase()}|${obj.optString("strength").lowercase()}|${obj.optString("manufacturer").lowercase()}"
            seenKeys.add(k)
        }
    }

    fun decode(raw: String) = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }

    fun display(item: JSONObject, field: String): String {
        item.optJSONObject("review")?.let { if (it.has(field)) return it.optString(field) }
        val rows = item.optJSONArray(field) ?: return item.optString(field)
        return List(rows.length()) { index ->
            val obj = rows.optJSONObject(index)
            if (obj == null) rows.optString(index)
            else listOf(obj.optString("name"), obj.optString("strength")).filter(String::isNotBlank).joinToString(" ")
        }.joinToString(", ")
    }
}
