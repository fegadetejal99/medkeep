package com.medkeep.app.domain

import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class ExpiryAlert {
    NONE,
    EXPIRING_SOON,
    EXPIRED
}

/**
 * Packaging & expiry metadata stored inside `Medicine.productJson["inventory"]`
 * so existing SQLite schemas and JSON backups stay 100% compatible.
 */
data class InventoryMeta(
    val strips: Int = 0,
    val unitsPerStrip: Int = 0,
    val batchNumber: String = "",
    val expiryDateIso: String = "",
    val openedOnIso: String = ""
) {
    val computedTotalUnits: Int get() = if (strips > 0 && unitsPerStrip > 0) strips * unitsPerStrip else 0
}

object InventoryMetaCodec {
    private const val KEY = "inventory"

    fun read(productJson: String): InventoryMeta {
        if (productJson.isBlank()) return InventoryMeta()
        return runCatching {
            val inv = JSONObject(productJson).optJSONObject(KEY) ?: return InventoryMeta()
            InventoryMeta(
                strips = inv.optInt("strips", 0),
                unitsPerStrip = inv.optInt("unitsPerStrip", 0),
                batchNumber = inv.optString("batchNumber", ""),
                expiryDateIso = inv.optString("expiryDateIso", ""),
                openedOnIso = inv.optString("openedOnIso", "")
            )
        }.getOrDefault(InventoryMeta())
    }

    fun write(productJson: String, meta: InventoryMeta): String {
        val root = runCatching {
            if (productJson.isBlank()) JSONObject() else JSONObject(productJson)
        }.getOrElse { JSONObject() }

        val hasData = meta.strips > 0 || meta.unitsPerStrip > 0 ||
            meta.batchNumber.isNotBlank() || meta.expiryDateIso.isNotBlank() || meta.openedOnIso.isNotBlank()
        if (!hasData) {
            root.remove(KEY)
        } else {
            root.put(
                KEY,
                JSONObject()
                    .put("strips", meta.strips.coerceAtLeast(0))
                    .put("unitsPerStrip", meta.unitsPerStrip.coerceAtLeast(0))
                    .put("batchNumber", meta.batchNumber.trim())
                    .put("expiryDateIso", meta.expiryDateIso.trim())
                    .put("openedOnIso", meta.openedOnIso.trim())
            )
        }
        return root.toString()
    }

    fun estimatedSupplyDays(stockCount: Double, doseAmount: Double, scheduledSlotsPerDay: Int): Int? {
        if (stockCount <= 0.0 || doseAmount <= 0.0 || scheduledSlotsPerDay <= 0) return null
        val dailyUse = doseAmount * scheduledSlotsPerDay
        return kotlin.math.floor(stockCount / dailyUse).toInt().coerceAtLeast(0)
    }

    fun expiryAlert(expiryDateIso: String, todayIso: String = LocalDate.now().toString()): ExpiryAlert {
        val raw = expiryDateIso.trim()
        if (raw.isEmpty()) return ExpiryAlert.NONE
        val exp = runCatching { LocalDate.parse(raw) }.getOrNull() ?: return ExpiryAlert.NONE
        val today = runCatching { LocalDate.parse(todayIso) }.getOrElse { LocalDate.now() }
        val daysLeft = ChronoUnit.DAYS.between(today, exp)
        return when {
            daysLeft < 0 -> ExpiryAlert.EXPIRED
            daysLeft <= 30 -> ExpiryAlert.EXPIRING_SOON
            else -> ExpiryAlert.NONE
        }
    }
}
