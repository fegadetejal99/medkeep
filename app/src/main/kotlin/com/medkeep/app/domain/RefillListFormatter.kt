package com.medkeep.app.domain

import com.medkeep.app.model.Medicine

/**
 * Formats low-stock medicines into a clean, chemist/WhatsApp-ready shopping list.
 */
object RefillListFormatter {
    fun formatForShare(memberName: String, medicines: List<Medicine>): String {
        val low = medicines.filter { it.archivedOn.isBlank() && MedKeepRules.isLowStock(it) }
        if (low.isEmpty()) return ""
        val lines = buildList {
            add("MedKeep Refill List ($memberName)")
            low.forEach { med ->
                val title = listOf(med.name, med.strength).filter { it.isNotBlank() }.joinToString(" ")
                val stock = "${MedKeepRules.formatAmount(med.stockCount)} ${med.unit}".trim()
                val form = med.form.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                add("• $title$form ($stock left)")
            }
        }
        return lines.joinToString("\n")
    }
}
