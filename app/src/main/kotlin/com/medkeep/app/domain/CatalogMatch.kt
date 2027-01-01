package com.medkeep.app.domain

object CatalogMatch {
    private val punctuation = Regex("[^\\p{L}\\p{N}]+")
    private val gaps = Regex("(?<=\\d)(?=\\p{L})|(?<=\\p{L})(?=\\d)")
    private val synonyms = listOf(
        "paracetamol" to "acetaminophen",
        "paracitamol" to "acetaminophen",
        "salbutamol" to "albuterol",
        "frusemide" to "furosemide",
        "lignocaine" to "lidocaine",
        "adrenaline" to "epinephrine",
        "pantoprazol" to "pantoprazole",
        "cetrizine" to "cetirizine",
        "cetrizin" to "cetirizine",
        "amoxycillin" to "amoxicillin",
        "amoxycilin" to "amoxicillin",
        "omiprazole" to "omeprazole",
        "ibuprufen" to "ibuprofen",
        "azithromicin" to "azithromycin",
        "diclofinac" to "diclofenac",
        "ors" to "oral rehydration salts"
    )
    fun key(text: String): String {
        val base = text.lowercase().replace(punctuation, " ").trim().replace(gaps, " ")
        return synonyms.fold(base) { acc, (from, to) -> acc.replace(from, to) }
    }

    private fun near(a: String,b: String): Boolean {
        if (a.length < 5 || kotlin.math.abs(a.length-b.length)>1 || a.any(Char::isDigit)) return false
        var i=0
        var j=0
        var edits=0
        while(i<a.length && j<b.length) {
            if(a[i]==b[j]) { i++; j++; continue }
            if(++edits>1) return false
            if(a.length>=b.length) i++
            if(b.length>=a.length) j++
        }
        return edits+a.length-i+b.length-j<=1
    }

    data class Index(val names: List<String>,val details: String) {
        private val normalized = names.map(::key).filter(String::isNotEmpty)
        private val words = normalized.flatMap { it.split(' ') }
        private val attributes = key(details).split(' ')
        fun rank(query: String): Int? {
            if (query in normalized) return 0
            if (normalized.any { it.startsWith(query) }) return 1
            val tokens = query.split(' ')
            if (tokens.all { term ->
                    if (term.firstOrNull()?.isDigit() == true) term in words || term in attributes
                    else words.any { it.startsWith(term) || near(term, it) } || attributes.any { it.startsWith(term) }
                }
            ) {
                return if (tokens.all { term -> words.any { it.startsWith(term) } || attributes.any { it.startsWith(term) } || term in words || term in attributes }) 2 else 3
            }
            // Phonetic & Damerau-Levenshtein fallback for everyday misspellings (4+ chars)
            val missingDigit = tokens.any { it.firstOrNull()?.isDigit() == true && it !in words && it !in attributes }
            if (query.length >= 4 && !missingDigit) {
                val bestFuzzy = normalized.mapNotNull { candidate ->
                    FuzzyMedicineMatcher.scoreMatch(query, candidate, details)
                }.minByOrNull { it.tier.rank }
                if (bestFuzzy != null) return (bestFuzzy.tier.rank + 1).coerceAtMost(4)
            }
            return null
        }
    }

    fun units(form: String, route: String): List<String> {
        val name=form.substringBefore(',').trim().lowercase()
        val standard=when(name) {
            "solution","suspension","liquid" -> if (route.isBlank() || route.equals("ORAL",true)) "Oral solution" else form
            "patch" -> "Transdermal patch"
            "spray" -> if (route.isBlank() || route.equals("NASAL",true)) "Nasal spray" else form
            else -> name
        }
        return MedicineHistory.units.entries.firstOrNull { it.key.equals(standard,true) }
            ?.value.orEmpty().split('|').filter(String::isNotBlank)
    }
}
