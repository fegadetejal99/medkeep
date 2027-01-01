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
    private val dateFmt get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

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
        return Report("Blood pressure", patientName).use { doc ->
            if (stats.count == 0) doc.text("No readings recorded.") else {
                doc.row("Average   ${stats.avgSystolic}/${stats.avgDiastolic} mmHg",
                    "${stats.count} readings   ·   Systolic range ${stats.minSystolic}–${stats.maxSystolic}   ·   Average pulse ${stats.avgPulse ?: "—"}")
                val ordered = readings.sortedBy { it.measuredAtMs }
                if (ordered.size > 1) {
                    doc.section("Blood pressure trend")
                    doc.graphic(155f) { c,y -> drawBpTrendChart(c, ordered,42f,y,511f,125f) }
                }
                doc.section("Reading history")
                ordered.asReversed().forEach { r ->
                    doc.row("${dateFmt.format(Date(r.measuredAtMs))}     ${r.systolic}/${r.diastolic} mmHg    ·    Pulse ${r.pulse ?: "—"}",
                        "${r.context.label}   ·   ${BpAnalyzer.categoryLabel(r.systolic,r.diastolic)}   ${r.notes}")
                }
            }
            doc.save(outFile(context,"medkeep-bp-${safeName(patientName)}.pdf"))
        }
    }

    fun exportMedicinesCsv(context: Context, patientName: String, medicines: List<Medicine>): File {
        val file = outFile(context, "medkeep-meds-${safeName(patientName)}.csv")
        val content = buildString {
            appendLine("Name,Strength,Form,Dose,Unit,Slots,Instructions,Stock,Refill Threshold,Prescribed By,Status,Start date,Last day,Completed on,Archived on")
            medicines.forEach { m ->
                val slots = m.slots.joinToString("|") { it.name }
                appendLine("\"${esc(m.name)}\",\"${esc(m.strength)}\",\"${esc(m.form)}\",${m.doseAmount},\"${esc(m.unit)}\",\"$slots\",\"${esc(m.instructions)}\",${m.stockCount},${m.refillThreshold},\"${esc(m.prescribedBy)}\",${m.courseStatus()},${m.startDateIso},${m.endDateIso},${m.completedOn},${m.archivedOn}")
            }
        }
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    fun exportMedicinesPdf(context: Context, patientName: String, medicines: List<Medicine>): File {
        return Report("Medicine list",patientName).use { doc ->
            doc.text("${medicines.size} medicines recorded")
            medicines.groupBy { it.courseStatus() }.forEach { (state,items) ->
                doc.section("$state   /   ${items.size}")
                items.forEach(doc::medicine)
            }
            doc.save(outFile(context,"medkeep-meds-${safeName(patientName)}.pdf"))
        }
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
        return Report("Adherence & stock",patientName).use { doc ->
            doc.row("$rangeLabel   ·   ${report.adherencePercent}% adherence",
                "${report.totalTaken} taken   ·   ${report.totalScheduled} scheduled   ·   ${report.totalMissed} missed")
            if (report.totalScheduled > 0) doc.progress(report.totalTaken.toFloat()/report.totalScheduled)
            if (report.frequentlyMissed.isNotEmpty()) doc.section("Missed doses")
            report.frequentlyMissed.forEach { (name,count) -> doc.row(name,"$count missed") }
            val names = medicines.associateBy({it.id},{it.name})
            doc.section("Stock and dose movements   /   ${stockTransactions.size}")
            stockTransactions.forEach { t ->
                doc.row("${dateFmt.format(Date(t.createdAtMs))}    ${names[t.medicineId] ?: "#${t.medicineId}"}",
                    "${t.reason.replace('_',' ')}   ·   Change ${t.deltaAmount}   ·   Balance ${t.balanceAfter}   ${t.actorName}")
            }
            doc.save(outFile(context,"medkeep-adherence-${safeName(patientName)}.pdf"))
        }
    }

    private fun drawBpTrendChart(c: Canvas, readings: List<BpReadingEntity>, left: Float, top: Float, width: Float, height: Float) {
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CBD5E1"); style = Paint.Style.STROKE; strokeWidth = 1f }
        val sysPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F766E"); strokeWidth = 2.5f; style = Paint.Style.STROKE }
        val diaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#64748B"); strokeWidth = 2f; style = Paint.Style.STROKE }
        val dotSys = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F766E"); style = Paint.Style.FILL }
        val dotDia = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#64748B"); style = Paint.Style.FILL }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#475569"); textSize = 8f }

        for (i in 0..4) c.drawLine(left, top + i*height/4, left+width, top+i*height/4, border)
        val minVal = (readings.minOf { it.diastolic } - 10).toFloat()
        val maxVal = (readings.maxOf { it.systolic } + 10).toFloat()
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
