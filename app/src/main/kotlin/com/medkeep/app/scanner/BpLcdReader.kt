package com.medkeep.app.scanner

/**
 * Pure-Kotlin parser that extracts Systolic, Diastolic, and optional Pulse
 * from ML Kit OCR text captured from a digital blood pressure monitor screen.
 */
data class BpLcdReading(
    val systolic: Int,
    val diastolic: Int,
    val pulse: Int?
)

object BpLcdReader {

    fun parse(rawText: String): BpLcdReading? {
        if (rawText.isBlank()) return null

        // First try explicit "120/80" slash pattern
        val slashMatch = Regex("""\b(\d{2,3})\s*/\s*(\d{2,3})\b""").find(rawText)
        if (slashMatch != null) {
            val s = slashMatch.groupValues[1].toIntOrNull()
            val d = slashMatch.groupValues[2].toIntOrNull()
            if (s != null && d != null && s in 60..280 && d in 30..180 && s > d) {
                val pulse = extractPulse(rawText, exclude = listOf(s, d))
                return BpLcdReading(systolic = s, diastolic = d, pulse = pulse)
            }
        }

        // Next try labeled lines (SYS / DIA / PUL)
        val sysLabeled = Regex("""(?:SYS|SYSTOLIC)[^0-9]{0,8}(\d{2,3})""", RegexOption.IGNORE_CASE)
            .find(rawText)?.groupValues?.get(1)?.toIntOrNull()
        val diaLabeled = Regex("""(?:DIA|DIASTOLIC)[^0-9]{0,8}(\d{2,3})""", RegexOption.IGNORE_CASE)
            .find(rawText)?.groupValues?.get(1)?.toIntOrNull()
        val pulLabeled = Regex("""(?:PUL|PULSE|BPM|HR)[^0-9]{0,8}(\d{2,3})""", RegexOption.IGNORE_CASE)
            .find(rawText)?.groupValues?.get(1)?.toIntOrNull()

        if (sysLabeled != null && diaLabeled != null &&
            sysLabeled in 60..280 && diaLabeled in 30..180 && sysLabeled > diaLabeled
        ) {
            val validPulse = pulLabeled?.takeIf { it in 30..220 }
                ?: extractPulse(rawText, exclude = listOf(sysLabeled, diaLabeled))
            return BpLcdReading(systolic = sysLabeled, diastolic = diaLabeled, pulse = validPulse)
        }

        // Fallback: vertical LCD display numbers top-to-bottom (Systolic, Diastolic, Pulse)
        val candidates = Regex("""\b(\d{2,3})\b""").findAll(rawText)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it in 35..260 }
            .toList()

        if (candidates.size >= 2) {
            val s = candidates[0]
            val d = candidates[1]
            if (s in 70..260 && d in 35..170 && s > d + 10) {
                val p = candidates.getOrNull(2)?.takeIf { it in 35..210 && it != s && it != d }
                return BpLcdReading(systolic = s, diastolic = d, pulse = p)
            }
        }
        return null
    }

    private fun extractPulse(text: String, exclude: List<Int>): Int? {
        val labeled = Regex("""(?:PUL|PULSE|BPM|HR)[^0-9]{0,8}(\d{2,3})""", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toIntOrNull()
        if (labeled != null && labeled in 35..220) return labeled
        return Regex("""\b(\d{2,3})\b""").findAll(text)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .firstOrNull { it in 40..200 && it !in exclude }
    }
}
