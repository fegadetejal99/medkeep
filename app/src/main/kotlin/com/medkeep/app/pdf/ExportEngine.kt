package com.medkeep.app.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.medkeep.app.data.local.BpReadingEntity
import com.medkeep.app.domain.AdherencePeriodReport
import com.medkeep.app.domain.BpAnalyzer
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.StockTransaction
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportEngine {
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    fun exportBpCsv(context: Context, patientName: String, readings: List<BpReadingEntity>): File {
        val file = outFile(context, "medkeep-bp-${safeName(patientName)}.csv")
        val content = buildString {
            appendLine("Measured At,Systolic,Diastolic,Pulse,Category,Context,Notes")
            readings.forEach { r ->
                val ts = dateFmt.format(Date(r.measuredAtMs))
                val cat = BpAnalyzer.categoryLabel(r.systolic, r.diastolic)
                val note = r.notes.replace("\"", "\"\"")
                appendLine("$ts,${r.systolic},${r.diastolic},${r.pulse ?: ""},\"$cat\",${r.context.name},\"$note\"")
            }
        }
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    fun exportBpPdf(context: Context, patientName: String, readings: List<BpReadingEntity>): File {
        val stats = BpAnalyzer.summarize(readings)
        val pdf = PdfDocument()
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val c = page.canvas
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F766E"); textSize = 18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 10f }
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

        c.drawText("MedKeep Blood Pressure Report — $patientName", 36f, 48f, title)
        val summary = if (stats.count == 0) "No readings recorded."
        else "Readings: ${stats.count}  |  Avg: ${stats.avgSystolic}/${stats.avgDiastolic}  |  Range: ${stats.minSystolic}–${stats.maxSystolic} sys  |  Avg Pulse: ${stats.avgPulse ?: "—"}"
        c.drawText(summary, 36f, 70f, bold)

        var y = 96f
        val chronological = readings.sortedBy { it.measuredAtMs }
        if (chronological.size >= 2) {
            drawBpTrendChart(c, chronological, left = 36f, top = y, width = 523f, height = 110f)
            y += 134f
        }

        readings.take(30).forEach { r ->
            if (y > 800f) return@forEach
            val ts = dateFmt.format(Date(r.measuredAtMs))
            val cat = BpAnalyzer.categoryLabel(r.systolic, r.diastolic)
            c.drawText("$ts   ${r.systolic}/${r.diastolic} mmHg   Pulse: ${r.pulse ?: "—"}   $cat   ${r.context.label}", 36f, y, body)
            y += 18f
        }
        pdf.finishPage(page)

        val file = outFile(context, "medkeep-bp-${safeName(patientName)}.pdf")
        file.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    fun exportMedicinesCsv(context: Context, patientName: String, medicines: List<Medicine>): File {
        val file = outFile(context, "medkeep-meds-${safeName(patientName)}.csv")
        val content = buildString {
            appendLine("Name,Strength,Form,Dose,Unit,Slots,Instructions,Stock,Refill Threshold,Prescribed By,Active")
            medicines.forEach { m ->
                val slots = m.slots.joinToString("|") { it.name }
                appendLine("\"${esc(m.name)}\",\"${esc(m.strength)}\",\"${esc(m.form)}\",${m.doseAmount},\"${esc(m.unit)}\",\"$slots\",\"${esc(m.instructions)}\",${m.stockCount},${m.refillThreshold},\"${esc(m.prescribedBy)}\",${m.active}")
            }
        }
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    fun exportMedicinesPdf(context: Context, patientName: String, medicines: List<Medicine>): File {
        val pdf = PdfDocument()
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val c = page.canvas
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F766E"); textSize = 18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#334155"); textSize = 9.5f }

        c.drawText("MedKeep Medicines List — $patientName", 36f, 48f, title)
        c.drawText("Total medicines: ${medicines.size}  |  Generated: ${dateFmt.format(Date())}", 36f, 68f, bold)

        var y = 100f
        medicines.forEach { m ->
            if (y > 790f) return@forEach
            val state = if (m.active) "Active" else "Paused"
            c.drawText("${m.name} ${m.strength}  (${m.form})  —  $state", 36f, y, bold)
            y += 14f
            c.drawText("Dose: ${m.doseAmount} ${m.unit}  |  Slots: ${m.slots.joinToString(", ") { it.label }}  |  Stock: ${m.stockCount}  |  ${m.instructions}", 44f, y, body)
            y += 22f
        }
        pdf.finishPage(page)

        val file = outFile(context, "medkeep-meds-${safeName(patientName)}.pdf")
        file.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    fun exportAdherenceCsv(
        context: Context,
        patientName: String,
        rangeLabel: String,
        report: AdherencePeriodReport,
        medicines: List<Medicine>,
        stockTransactions: List<StockTransaction>
    ): File {
        val file = outFile(context, "medkeep-adherence-${safeName(patientName)}.csv")
        val medNames = medicines.associateBy({ it.id }, { it.name })
        val content = buildString {
            appendLine("Adherence Report ($rangeLabel) - $patientName")
            appendLine("Scheduled,${report.totalScheduled}")
            appendLine("Taken,${report.totalTaken}")
            appendLine("Missed,${report.totalMissed}")
            appendLine("Adherence %,${report.adherencePercent}%")
            appendLine()
            appendLine("Frequently Missed Medicine,Missed Count")
            report.frequentlyMissed.forEach { (name, count) ->
                appendLine("\"${esc(name)}\",$count")
            }
            appendLine()
            appendLine("Timestamp,Medicine,Delta,Balance After,Reason,Actor")
            stockTransactions.forEach { tx ->
                val ts = dateFmt.format(Date(tx.createdAtMs))
                val mName = medNames[tx.medicineId] ?: "#${tx.medicineId}"
                appendLine("$ts,\"${esc(mName)}\",${tx.deltaAmount},${tx.balanceAfter},\"${esc(tx.reason)}\",\"${esc(tx.actorName)}\"")
            }
        }
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    fun exportAdherencePdf(
        context: Context,
        patientName: String,
        rangeLabel: String,
        report: AdherencePeriodReport,
        medicines: List<Medicine>,
        stockTransactions: List<StockTransaction>
    ): File {
        val pdf = PdfDocument()
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val c = page.canvas
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F766E"); textSize = 18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val bold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#334155"); textSize = 9.5f }
        val medNames = medicines.associateBy({ it.id }, { it.name })

        c.drawText("MedKeep Adherence & Stock Report — $patientName", 36f, 48f, title)
        c.drawText("Period: $rangeLabel  |  Generated: ${dateFmt.format(Date())}", 36f, 68f, body)
        c.drawText(
            "Adherence: ${report.adherencePercent}%  (${report.totalTaken}/${report.totalScheduled} taken, ${report.totalMissed} missed)",
            36f, 90f, bold
        )

        var y = 118f
        if (report.frequentlyMissed.isNotEmpty()) {
            c.drawText("Frequently Missed Medicines:", 36f, y, bold)
            y += 16f
            report.frequentlyMissed.forEach { (name, count) ->
                c.drawText("• $name: $count missed dose(s)", 44f, y, body)
                y += 15f
            }
            y += 8f
        }

        c.drawText("Recent Stock & Dose Movements:", 36f, y, bold)
        y += 16f
        stockTransactions.take(25).forEach { tx ->
            if (y > 800f) return@forEach
            val ts = dateFmt.format(Date(tx.createdAtMs))
            val mName = medNames[tx.medicineId] ?: "#${tx.medicineId}"
            val actor = if (tx.actorName.isNotBlank()) " by ${tx.actorName}" else ""
            c.drawText("$ts  |  $mName  |  ${tx.reason} (${tx.deltaAmount}, bal ${tx.balanceAfter})$actor", 36f, y, body)
            y += 15f
        }
        pdf.finishPage(page)

        val file = outFile(context, "medkeep-adherence-${safeName(patientName)}.pdf")
        file.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    private fun drawBpTrendChart(c: Canvas, readings: List<BpReadingEntity>, left: Float, top: Float, width: Float, height: Float) {
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CBD5E1"); style = Paint.Style.STROKE; strokeWidth = 1f }
        val sysPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F766E"); strokeWidth = 2.5f; style = Paint.Style.STROKE }
        val diaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#64748B"); strokeWidth = 2f; style = Paint.Style.STROKE }
        val dotSys = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F766E"); style = Paint.Style.FILL }
        val dotDia = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#64748B"); style = Paint.Style.FILL }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#475569"); textSize = 8f }

        c.drawRect(left, top, left + width, top + height, border)
        val minVal = (readings.minOf { it.diastolic } - 10).coerceAtLeast(40).toFloat()
        val maxVal = (readings.maxOf { it.systolic } + 10).coerceAtMost(240).toFloat()
        val span = (maxVal - minVal).coerceAtLeast(20f)
        val innerW = width - 24f
        val innerH = height - 20f
        val stepX = if (readings.size > 1) innerW / (readings.size - 1) else innerW

        var prevX = 0f; var prevSysY = 0f; var prevDiaY = 0f
        readings.forEachIndexed { idx, r ->
            val x = left + 12f + idx * stepX
            val sysY = top + 10f + innerH - ((r.systolic - minVal) / span) * innerH
            val diaY = top + 10f + innerH - ((r.diastolic - minVal) / span) * innerH
            if (idx > 0) {
                c.drawLine(prevX, prevSysY, x, sysY, sysPaint)
                c.drawLine(prevX, prevDiaY, x, diaY, diaPaint)
            }
            c.drawCircle(x, sysY, 2.8f, dotSys)
            c.drawCircle(x, diaY, 2.2f, dotDia)
            prevX = x; prevSysY = sysY; prevDiaY = diaY
        }
        c.drawText("Systolic (teal) / Diastolic (slate)  —  Range ${minVal.toInt()}–${maxVal.toInt()} mmHg", left + 8f, top + height + 12f, label)
    }

    private fun outFile(context: Context, name: String): File =
        File(File(context.cacheDir, "exports").apply { mkdirs() }, name)

    private fun safeName(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "patient" }

    private fun esc(s: String): String = s.replace("\"", "\"\"")
}
