package com.medkeep.app.domain

/**
 * Translates common medical prescription shorthand into everyday language
 * for non-medical users. Never invents dosages or alters numeric values.
 */
object PrescriptionDecoder {
    private val replacements = listOf(
        Regex("\\bOD\\b", RegexOption.IGNORE_CASE) to "Once daily",
        Regex("\\bBD\\b|\\bBID\\b", RegexOption.IGNORE_CASE) to "Twice daily",
        Regex("\\bTDS\\b|\\bTID\\b", RegexOption.IGNORE_CASE) to "3 times a day",
        Regex("\\bQID\\b", RegexOption.IGNORE_CASE) to "4 times a day",
        Regex("\\bHS\\b|\\bBT\\b", RegexOption.IGNORE_CASE) to "At bedtime",
        Regex("\\bAC\\b", RegexOption.IGNORE_CASE) to "Before food",
        Regex("\\bPC\\b", RegexOption.IGNORE_CASE) to "After food",
        Regex("\\bSOS\\b|\\bPRN\\b", RegexOption.IGNORE_CASE) to "Only when needed",
        Regex("\\bSTAT\\b", RegexOption.IGNORE_CASE) to "Immediately (once)",
        Regex("\\bQOD\\b", RegexOption.IGNORE_CASE) to "Every other day"
    )

    fun decodeInstructions(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return replacements.fold(trimmed) { acc, (pattern, label) ->
            pattern.replace(acc, label)
        }
    }

    fun hasShorthand(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return replacements.any { (pattern, _) -> pattern.containsMatchIn(trimmed) }
    }
}
