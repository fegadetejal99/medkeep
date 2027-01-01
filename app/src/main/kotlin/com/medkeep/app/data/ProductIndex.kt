package com.medkeep.app.data

import android.content.Context
import com.medkeep.app.domain.CatalogMatch
import com.medkeep.app.model.Medicine
import org.json.JSONArray
import org.json.JSONObject

object ProductIndex {
    private class Product(val item: JSONObject) {
        val searchable = CatalogMatch.Index(
            listOf(item.optString("name"),item.optString("generic"),item.optString("aliases")) +
                ingredientNames(item), listOf("strength","form","route","manufacturer").joinToString(" ") { item.optString(it) }
        )
    }
    private var entries: List<Product>? = null

    private fun ingredientNames(item: JSONObject): List<String> {
        val list=item.optJSONArray("ingredients") ?: return emptyList()
        return List(list.length()) { list.optJSONObject(it)?.optString("name").orEmpty() }
    }

    @Synchronized
    private fun products(context: Context): List<Product> {
        entries?.let { return it }
        val raw=context.assets.open("catalog.json").bufferedReader().use { it.readText() }
        val array=JSONArray(raw)
        return List(array.length()) { Product(array.getJSONObject(it)) }.also { entries=it }
    }

    fun matches(context: Context, query: String, saved: List<Medicine>): List<JSONObject> {
        val key=CatalogMatch.key(query)
        if(key.length<3) return emptyList()
        val local=saved.map { med ->
            val item=decode(med.productJson)
            item.put("name",med.name).put("form",med.form).put("strength",med.strength)
            if (!item.has("source")) item.put("source","Manual")
            Product(item)
        }
        return (local+products(context)).mapNotNull { product ->
            product.searchable.rank(key)?.let { it to product.item }
        }.sortedBy { it.first }.map { it.second }
    }

    fun decode(raw: String) = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }

    fun display(item: JSONObject, field: String): String {
        item.optJSONObject("review")?.let { if (it.has(field)) return it.optString(field) }
        val rows=item.optJSONArray(field) ?: return item.optString(field)
        return List(rows.length()) { index ->
            val obj=rows.optJSONObject(index)
            if (obj==null) rows.optString(index)
            else listOf(obj.optString("name"),obj.optString("strength")).filter(String::isNotBlank).joinToString(" ")
        }.joinToString(", ")
    }
}
