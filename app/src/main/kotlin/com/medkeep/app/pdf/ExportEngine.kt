package com.medkeep.app.pdf

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.medkeep.app.data.local.BpReadingEntity
import com.medkeep.app.domain.BpAnalyzer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportEngine {
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

    fun exportBpCsv(context: Context, patientName: String, readings: List<BpReadingEntity>): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safe = patientName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "patient" }
        val file = File(dir, "medkeep-bp-$safe.csv")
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

        var y = 100f
        readings.take(36).forEach { r ->
            val ts = dateFmt.format(Date(r.measuredAtMs))
            val cat = BpAnalyzer.categoryLabel(r.systolic, r.diastolic)
            c.drawText("$ts   ${r.systolic}/${r.diastolic} mmHg   Pulse: ${r.pulse ?: "—"}   $cat   ${r.context.label}", 36f, y, body)
            y += 18f
        }
        pdf.finishPage(page)

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safe = patientName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "patient" }
        val file = File(dir, "medkeep-bp-$safe.pdf")
        file.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return file
    }
}
