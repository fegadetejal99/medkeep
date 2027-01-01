package com.medkeep.app.domain

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class MatchTier(val rank: Int) {
    EXACT(0),
    PREFIX(1),
    PHONETIC(2),
    FUZZY(3),
    PARTIAL(4)
}

data class MatchScore(
    val tier: MatchTier,
    val score: Float,
    val fuzzyMatched: Boolean
)

/**
 * Pure-Kotlin offline fuzzy & phonetic matcher tuned for everyday Indian/English medicine spellings.
 * Handles common vowel confusions (paracitamol/paracetamol, cetrizin/cetirizine), consonant swaps
 * (crosin/crocin, ph/f, z/s), transpositions (dlo/dolo), and preserves numeric strength tokens.
 */
object FuzzyMedicineMatcher {
    private val nonAlnum = Regex("[^a-z0-9]+")
    private val doubleLetters = Regex("([a-z])\\1+")
    private val digitToken = Regex("\\d+")

    val symptomWords = setOf(
        "fever", "cold", "cough", "acidity", "gas", "headache", "pain", "allergy",
        "bodypain", "nausea", "vomiting", "loose", "motion", "diarrhea", "bp", "sugar",
        "thyroid", "asthma", "migraine", "flu", "sore", "throat"
    )

    fun isLikelySymptomQuery(rawQuery: String): Boolean {
        val norm = normalize(rawQuery)
        if (norm.isEmpty()) return false
        val tokens = norm.split(' ').filter { it.isNotBlank() }
        return tokens.isNotEmpty() && tokens.all { it in symptomWords }
    }

    fun normalize(text: String): String =
        text.lowercase().replace(nonAlnum, " ").trim()

    fun phoneticKey(text: String): String {
        val base = normalize(text).replace(" ", "")
        if (base.isEmpty()) return ""
        val sb = StringBuilder(base.length)
        var s = base
            .replace("ph", "f")
            .replace("ck", "k")
            .replace("qu", "k")
            .replace("q", "k")
            .replace("x", "ks")
            .replace("w", "v")
            .replace("z", "s")
            .replace("ee", "i")
            .replace("ea", "i")
            .replace("oo", "u")
            .replace("y", "i")
            .replace("e", "i")
            .replace("o", "a")
            .replace("u", "a")

        for (i in s.indices) {
            val ch = s[i]
            if (ch == 'c') {
                val next = s.getOrNull(i + 1)
                sb.append(if (next == 'e' || next == 'i') 's' else 'k')
            } else if (ch == 'h' && i > 0 && s[i - 1] in charArrayOf('t', 'c', 's', 'k', 'g', 'p', 'd')) {
                // Fold silent 'h' after common consonants (azithromicin -> asitromisin)
                continue
            } else {
                sb.append(ch)
            }
        }
        return sb.toString().replace(doubleLetters, "$1")
    }

    fun damerauLevenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        val lenA = a.length
        val lenB = b.length
        val d = Array(lenA + 1) { IntArray(lenB + 1) }

        for (i in 0..lenA) d[i][0] = i
        for (j in 0..lenB) d[0][j] = j

        for (i in 1..lenA) {
            for (j in 1..lenB) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var value = min(
                    min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                    d[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    value = min(value, d[i - 2][j - 2] + 1)
                }
                d[i][j] = value
            }
        }
        return d[lenA][lenB]
    }

    fun maxAllowedDistance(length: Int): Int = when {
        length < 4 -> 0
        length <= 5 -> 1
        length <= 9 -> 2
        else -> 3
    }

    fun trigramSimilarity(a: String, b: String): Float {
        if (a.length < 3 || b.length < 3) return 0f
        val triA = (0..a.length - 3).mapTo(HashSet()) { a.substring(it, it + 3) }
        val triB = (0..b.length - 3).mapTo(HashSet()) { b.substring(it, it + 3) }
        if (triA.isEmpty() || triB.isEmpty()) return 0f
        val overlap = triA.count { it in triB }
        return (2f * overlap) / (triA.size + triB.size)
    }

    /**
     * Generates a small bounded set of B-tree safe prefixes for SQLite index lookups
     * so we never perform full table scans over the 246k Indian medicine directory.
     */
    fun candidatePrefixes(rawQuery: String): List<String> {
        val norm = normalize(rawQuery)
        val firstWord = norm.substringBefore(' ').filter { it.isLetterOrDigit() }
        if (firstWord.length < 3) return emptyList()

        val prefixes = LinkedHashSet<String>()
        val p3 = firstWord.take(3)
        prefixes.add(p3)
        if (firstWord.length >= 4) {
            prefixes.add(firstWord.take(2))
        }
        // Adjacent transposition of first 2 or 3 letters (e.g. dlo -> dol)
        if (p3.length == 3) {
            prefixes.add("${p3[0]}${p3[2]}${p3[1]}")
            prefixes.add("${p3[1]}${p3[0]}${p3[2]}")
        }
        // Common phonetic initial swaps
        when (p3[0]) {
            'c' -> prefixes.add("k" + p3.drop(1))
            'k' -> prefixes.add("c" + p3.drop(1))
            'f' -> prefixes.add("ph" + p3.drop(1))
            's' -> prefixes.add("c" + p3.drop(1))
            'z' -> prefixes.add("s" + p3.drop(1))
        }
        if (p3.startsWith("ph")) prefixes.add("f" + p3.drop(2))
        // Swap second-char vowels (e.g. cro -> cra, cit -> cet)
        val vowelSwaps = mapOf('i' to 'e', 'e' to 'i', 'o' to 'a', 'a' to 'o', 'u' to 'a')
        vowelSwaps[p3[1]]?.let { v -> prefixes.add("${p3[0]}$v${p3[2]}") }
        return prefixes.filter { it.length >= 2 }.take(6)
    }

    fun scoreMatch(
        rawQuery: String,
        candidateName: String,
        candidateGeneric: String = "",
        candidateStrength: String = ""
    ): MatchScore? {
        val qNorm = normalize(rawQuery)
        if (qNorm.length < 3) return null

        val nameNorm = normalize(candidateName)
        val genNorm = normalize(candidateGeneric)
        val strNorm = normalize(candidateStrength)

        val qDigits = digitToken.findAll(qNorm).map { it.value }.toSet()
        val cDigits = digitToken.findAll("$nameNorm $genNorm $strNorm").map { it.value }.toSet()
        val digitPenalty = when {
            qDigits.isEmpty() -> 0f
            qDigits.all { it in cDigits } -> 0f
            qDigits.any { it in cDigits } -> 0.15f
            else -> 0.45f
        }

        // Exact & prefix checks first
        if (nameNorm == qNorm || genNorm == qNorm) {
            return MatchScore(MatchTier.EXACT, 1.0f - digitPenalty, fuzzyMatched = false)
        }
        if (nameNorm.startsWith(qNorm) || genNorm.startsWith(qNorm)) {
            return MatchScore(MatchTier.PREFIX, 0.92f - digitPenalty, fuzzyMatched = false)
        }

        val qWords = qNorm.split(' ').filter { it.isNotBlank() && it.any(Char::isLetter) }
        if (qWords.isEmpty()) return null
        val qPrimary = qWords.first()
        val minPrimaryLen = if (qDigits.isNotEmpty()) 3 else 4
        if (qPrimary.length < minPrimaryLen) return null

        val candidateTokens = ("$nameNorm $genNorm").split(' ')
            .filter { it.length >= 3 && it.any(Char::isLetter) }
            .distinct()
        if (candidateTokens.isEmpty()) return null

        val qPhonetic = phoneticKey(qPrimary)
        var bestScore = -1f
        var bestTier: MatchTier? = null

        for (tok in candidateTokens) {
            // Exact phonetic match (paracitamol <-> paracetamol, crosin <-> crocin, etc.)
            val tokPhonetic = phoneticKey(tok)
            if (qPhonetic.length >= 4 && tokPhonetic == qPhonetic) {
                val sc = 0.86f - digitPenalty
                if (sc > bestScore) {
                    bestScore = sc
                    bestTier = MatchTier.PHONETIC
                }
                continue
            }
            if (abs(tok.length - qPrimary.length) > 3) {
                // Also allow phonetic prefix match for truncated user queries (e.g. "azithrom" -> "azithromycin")
                if (qPhonetic.length >= 5 && tokPhonetic.startsWith(qPhonetic)) {
                    val sc = 0.78f - digitPenalty
                    if (sc > bestScore) {
                        bestScore = sc
                        bestTier = MatchTier.PHONETIC
                    }
                }
                continue
            }

            val dl = damerauLevenshtein(qPrimary, tok)
            val maxDist = if (qDigits.isNotEmpty() && max(qPrimary.length, tok.length) <= 4) 1 else maxAllowedDistance(max(qPrimary.length, tok.length))
            val dlPhon = damerauLevenshtein(qPhonetic, tokPhonetic)
            val maxPhonDist = maxAllowedDistance(max(qPhonetic.length, tokPhonetic.length))
            val tri = trigramSimilarity(qPrimary, tok)

            if (dl <= maxDist || (qPhonetic.length >= 5 && dlPhon <= 1) || tri >= 0.52f) {
                val normDl = 1f - (dl.toFloat() / max(qPrimary.length, tok.length).coerceAtLeast(1))
                val combined = (0.55f * normDl + 0.45f * tri) - digitPenalty
                if (combined > bestScore && combined >= 0.35f) {
                    bestScore = combined
                    bestTier = if (dl <= maxDist) MatchTier.FUZZY else MatchTier.PARTIAL
                }
            }
        }

        // Strict strength guard: if query specifies a numeric strength (e.g. "500") and candidate
        // has a *conflicting* strength only (e.g. "650"), still allow as lower-ranked partial match
        return bestTier?.let { MatchScore(it, bestScore.coerceIn(0f, 1f), fuzzyMatched = true) }
    }
}
