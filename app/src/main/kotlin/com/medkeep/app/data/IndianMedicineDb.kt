package com.medkeep.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Process
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.LinkedHashMap
import java.util.zip.GZIPInputStream

/**
 * Fast offline SQLite reader for the bundled Indian medicine directory (~246k active products).
 * Decompresses `assets/indian_medicines.db.gz` once to private app storage (pre-warmed on launch)
 * and uses B-tree range scans (`>= prefix AND < upperBound`) + an in-memory LRU cache for `<5ms` lookups.
 */
object IndianMedicineDb {
    private const val ASSET_GZ = "indian_medicines.db.gz"
    private const val DB_FILE = "indian_medicines_v1.db"
    private const val MAX_RESULTS = 30
    private const val FALLBACK_THRESHOLD = 8
    private const val LRU_CACHE_SIZE = 32

    @Volatile
    private var dbInstance: SQLiteDatabase? = null

    @Volatile
    private var warmUpStarted = false

    private val queryCache = object : LinkedHashMap<String, List<JSONObject>>(LRU_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<JSONObject>>?): Boolean =
            size > LRU_CACHE_SIZE
    }

    /**
     * Unpacks and opens the SQLite directory silently on a low-priority background thread
     * so the user's very first keystroke inside Add Medicine never waits on decompression.
     */
    fun warmUpAsync(context: Context) {
        if (warmUpStarted) return
        warmUpStarted = true
        val appCtx = context.applicationContext
        Thread {
            runCatching {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                openDb(appCtx)
            }
        }.apply {
            isDaemon = true
            name = "medkeep-india-db-warmup"
            start()
        }
    }

    internal fun upperBoundForPrefix(prefix: String): String {
        if (prefix.isEmpty()) return ""
        val last = prefix.last()
        return prefix.dropLast(1) + (last + 1)
    }

    @Synchronized
    private fun openDb(context: Context): SQLiteDatabase? {
        dbInstance?.let { if (it.isOpen) return it }
        return runCatching {
            val outFile = File(context.applicationContext.filesDir, DB_FILE)
            if (!outFile.exists() || outFile.length() < 1024L) {
                val tmp = File(context.applicationContext.filesDir, "$DB_FILE.tmp")
                context.assets.open(ASSET_GZ).use { raw ->
                    GZIPInputStream(raw).use { gz ->
                        FileOutputStream(tmp).use { out -> gz.copyTo(out) }
                    }
                }
                if (outFile.exists()) outFile.delete()
                tmp.renameTo(outFile)
            }
            SQLiteDatabase.openDatabase(outFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                .also { dbInstance = it }
        }.getOrNull()
    }

    fun search(context: Context, rawQuery: String, limit: Int = MAX_RESULTS): List<JSONObject> {
        val norm = rawQuery.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
        if (norm.length < 3) return emptyList()

        val cacheKey = "$norm|$limit"
        synchronized(queryCache) {
            queryCache[cacheKey]?.let { return it }
        }

        val db = openDb(context) ?: return emptyList()
        val upper = upperBoundForPrefix(norm)
        val altNorm = when {
            norm.contains("paracetamol") -> norm.replace("paracetamol", "acetaminophen")
            norm.contains("acetaminophen") -> norm.replace("acetaminophen", "paracetamol")
            else -> null
        }

        val results = mutableListOf<JSONObject>()
        val seenIds = mutableSetOf<Int>()

        fun collect(sql: String, args: Array<String>) {
            if (results.size >= limit) return
            runCatching {
                db.rawQuery(sql, args).use { c ->
                    while (c.moveToNext() && results.size < limit) {
                        val id = c.getInt(0)
                        if (!seenIds.add(id)) continue
                        val name = c.getString(1)
                        val generic = c.getString(2)
                        val strength = c.getString(3)
                        val form = c.getString(4)
                        val mfg = c.getString(5)
                        val pack = c.getString(6)

                        val ingArr = JSONArray()
                        if (generic.isNotBlank()) {
                            val gParts = generic.split(" + ")
                            val sParts = strength.split(" + ")
                            gParts.forEachIndexed { i, g ->
                                ingArr.put(
                                    JSONObject()
                                        .put("name", g.trim().uppercase())
                                        .put("strength", sParts.getOrNull(i)?.trim().orEmpty())
                                )
                            }
                        }

                        val obj = JSONObject()
                            .put("id", "in-db-$id")
                            .put("source", "India Directory")
                            .put("country", "India")
                            .put("externalId", "IN-$id")
                            .put("name", name)
                            .put("generic", generic)
                            .put("strength", strength)
                            .put("form", form)
                            .put("route", inferRoute(form))
                            .put("manufacturer", mfg)
                            .put("packSize", pack)
                            .put("ingredients", ingArr)
                        results.add(obj)
                    }
                }
            }
        }

        val selectCols = "SELECT id, name, generic, strength, form, manufacturer, pack_size FROM medicines_in"
        val lim = limit.toString()

        // 1. Direct B-tree range scan on brand name (hits idx_in_name_key in <2ms)
        collect("$selectCols WHERE name_key >= ? AND name_key < ? LIMIT ?", arrayOf(norm, upper, lim))

        // 2. Direct B-tree range scan on generic salt composition (hits idx_in_generic_key in <2ms)
        if (results.size < limit) {
            collect("$selectCols WHERE generic_key >= ? AND generic_key < ? LIMIT ?", arrayOf(norm, upper, lim))
        }

        // 3. Synonym range scan (e.g. paracetamol <-> acetaminophen)
        if (altNorm != null && results.size < limit) {
            val altUpper = upperBoundForPrefix(altNorm)
            collect("$selectCols WHERE generic_key >= ? AND generic_key < ? LIMIT ?", arrayOf(altNorm, altUpper, lim))
            if (results.size < limit) {
                collect("$selectCols WHERE name_key >= ? AND name_key < ? LIMIT ?", arrayOf(altNorm, altUpper, lim))
            }
        }

        // 4. Multi-token contains fallback ONLY when prefix matches are sparse (<8 results)
        if (results.size < FALLBACK_THRESHOLD) {
            val tokens = norm.split(" ").filter { it.isNotBlank() }
            if (tokens.isNotEmpty()) {
                val where = tokens.joinToString(" AND ") { "(name_key LIKE ? OR generic_key LIKE ?)" }
                val args = tokens.flatMap { listOf("%$it%", "%$it%") }.toMutableList().apply { add(lim) }.toTypedArray()
                collect("$selectCols WHERE $where LIMIT ?", args)
            }
        }

        // 5. Bounded phonetic & fuzzy fallback for everyday misspellings (4+ chars, <5 hits)
        if (results.size < 5 && norm.length >= 4) {
            val prefixes = com.medkeep.app.domain.FuzzyMedicineMatcher.candidatePrefixes(norm)
            val fuzzyPool = mutableListOf<Pair<com.medkeep.app.domain.MatchScore, JSONObject>>()
            val seenFuzzyIds = HashSet<Int>(seenIds)
            for (prefix in prefixes) {
                val pUpper = upperBoundForPrefix(prefix)
                runCatching {
                    db.rawQuery(
                        "$selectCols WHERE name_key >= ? AND name_key < ? LIMIT 60",
                        arrayOf(prefix, pUpper)
                    ).use { c ->
                        while (c.moveToNext()) {
                            val id = c.getInt(0)
                            if (!seenFuzzyIds.add(id)) continue
                            val name = c.getString(1)
                            val generic = c.getString(2)
                            val strength = c.getString(3)
                            val score = com.medkeep.app.domain.FuzzyMedicineMatcher.scoreMatch(norm, name, generic, strength)
                                ?: continue
                            val form = c.getString(4)
                            val mfg = c.getString(5)
                            val pack = c.getString(6)
                            val ingArr = JSONArray()
                            if (generic.isNotBlank()) {
                                val gParts = generic.split(" + ")
                                val sParts = strength.split(" + ")
                                gParts.forEachIndexed { i, g ->
                                    ingArr.put(JSONObject().put("name", g.trim().uppercase()).put("strength", sParts.getOrNull(i)?.trim().orEmpty()))
                                }
                            }
                            val obj = JSONObject()
                                .put("id", "in-db-$id")
                                .put("source", "India Directory")
                                .put("country", "India")
                                .put("externalId", "IN-$id")
                                .put("name", name)
                                .put("generic", generic)
                                .put("strength", strength)
                                .put("form", form)
                                .put("route", inferRoute(form))
                                .put("manufacturer", mfg)
                                .put("packSize", pack)
                                .put("ingredients", ingArr)
                                .put("fuzzyMatch", score.fuzzyMatched)
                            fuzzyPool.add(score to obj)
                        }
                    }
                }
            }
            fuzzyPool
                .sortedWith(compareBy<Pair<com.medkeep.app.domain.MatchScore, JSONObject>> { it.first.tier.rank }.thenByDescending { it.first.score })
                .take((limit - results.size).coerceAtLeast(0))
                .forEach { (_, obj) -> results.add(obj) }
        }

        synchronized(queryCache) {
            queryCache[cacheKey] = results
        }
        return results
    }

    private fun inferRoute(form: String): String = when (form) {
        "CREAM", "OINTMENT", "GEL", "LOTION", "SOAP", "POWDER" -> "TOPICAL"
        "EYE DROPS" -> "OPHTHALMIC"
        "EAR DROPS" -> "OTIC"
        "NASAL SPRAY", "NASAL DROPS" -> "NASAL"
        "INHALER" -> "INHALATION"
        "INJECTION" -> "PARENTERAL"
        else -> "ORAL"
    }
}
