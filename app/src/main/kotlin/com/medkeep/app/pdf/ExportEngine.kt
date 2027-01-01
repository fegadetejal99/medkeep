package com.medkeep.app.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.medkeep.app.data.local.BpReadingEntity
import com.medkeep.app.domain.AdherencePeriodReport
import com.medkeep.app.domain.BpAnalyzer
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.StockTransaction
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportEngine {
    private val dateFmt get() = SimpleDateFormat("dd MMM yy, HH:mm", Locale.US)
    private val csvDateFmt get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    private val shortDateFmt get() = SimpleDateFormat("dd MMM", Locale.US)

    fun exportBpCsv(context: Context, patientName: String, readings: List<BpReadingEntity>): File {
        val file = outFile(context, "medkeep-bp-${safeName(patientName)}.csv")
        val content = buildString {
            appendLine("Measured At,Systolic,Diastolic,Pulse,Category,Context,Notes")
            readings.forEach { r ->
                val ts = csvDateFmt.format(Date(r.measuredAtMs))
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
        return Report("Blood pressure report", patientName, badgeText = "CLINICAL BP LOG").use { doc ->
            if (stats.count == 0) {
                doc.callout("No readings", "No blood pressure readings have been recorded yet.", doc.rowAlt, doc.divider, doc.muted)
            } else {
                val avgCat = BpAnalyzer.categoryLabel(stats.avgSystolic, stats.avgDiastolic)
                val avgBadge = doc.bpCategoryBadge(avgCat)
                doc.statCards(
                    listOf(
                        PdfStatCard(
                            label = "Average BP",
                            value = "${stats.avgSystolic}/${stats.avgDiastolic}",
                            sub = "mmHg",
                            bg = avgBadge.bg,
                            accent = avgBadge.fg,
                            border = avgBadge.border
                        ),
                        PdfStatCard(
                            label = "Overall Status",
                            value = avgCat.replace("High (", "").removeSuffix(")"),
                            sub = avgCat,
                            bg = avgBadge.bg,
                            accent = avgBadge.fg,
                            border = avgBadge.border
                        ),
                        PdfStatCard(
                            label = "Systolic Range",
                            value = "${stats.minSystolic}–${stats.maxSystolic}",
                            sub = "${stats.count} readings",
                            bg = doc.tealSoft,
                            accent = doc.teal,
                            border = doc.tealBorder
                        ),
                        PdfStatCard(
                            label = "Average Pulse",
                            value = stats.avgPulse?.let { "$it bpm" } ?: "—",
                            sub = "Heart rate",
                            bg = doc.blueBg,
                            accent = doc.blueFg,
                            border = doc.blueBorder
                        )
                    )
                )

                val ordered = readings.sortedBy { it.measuredAtMs }
                val counts = ordered.groupingBy { BpAnalyzer.categoryLabel(it.systolic, it.diastolic) }.eachCount()
                doc.section("Reading distribution", "${ordered.size} total")
                doc.graphic(34f) { c, y -> drawBpDistributionBar(c, doc, counts, ordered.size, 36f, y, 523f) }

                if (ordered.size > 1) {
                    doc.section("Blood pressure trend", "with clinical zones")
                    doc.graphic(168f) { c, y -> drawBpTrendChart(c, doc, ordered, 36f, y, 523f, 132f) }
                }

                doc.section("Reading history", "${ordered.size} entries")
                val cols = listOf(
                    "Date & Time" to 112f,
                    "BP (mmHg)" to 78f,
                    "Pulse" to 52f,
                    "Status" to 96f,
                    "Context & Notes" to 185f
                )
                doc.tableHeader(cols)
                ordered.asReversed().forEachIndexed { idx, r ->
                    val cat = BpAnalyzer.categoryLabel(r.systolic, r.diastolic)
                    val badge = doc.bpCategoryBadge(cat)
                    val notes = listOf(r.context.label, r.notes).filter { it.isNotBlank() }.joinToString(" · ")
                    doc.tableRow(
                        index = idx,
                        cells = listOf(
                            dateFmt.format(Date(r.measuredAtMs)) to 112f,
                            "${r.systolic}/${r.diastolic}" to 78f,
                            (r.pulse?.toString() ?: "—") to 52f,
                            cat to 96f,
                            notes to 185f
                        ),
                        badgeColumnIndex = 3,
                        badge = badge,
                        accentColor = doc.ink
                    )
                }
            }
            doc.save(outFile(context, "medkeep-bp-${safeName(patientName)}.pdf"))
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
        return Report("Medicine inventory", patientName, badgeText = "MEDICATION LIST").use { doc ->
            val activeCount = medicines.count { it.courseStatus() == "Active" }
            val lowCount = medicines.count { it.archivedOn.isBlank() && MedKeepRules.isLowStock(it) }
            val archivedOrDone = medicines.count { it.courseStatus() in listOf("Completed", "Archived", "Paused") }
            doc.statCards(
                listOf(
                    PdfStatCard("Total", "${medicines.size}", "Recorded", doc.tealSoft, doc.teal, doc.tealBorder),
                    PdfStatCard("Active", "$activeCount", "Current", doc.greenBg, doc.greenFg, doc.greenBorder),
                    PdfStatCard(
                        "Low Stock",
                        "$lowCount",
                        if (lowCount > 0) "Needs refill" else "All stocked",
                        if (lowCount > 0) doc.amberBg else doc.rowAlt,
                        if (lowCount > 0) doc.amberFg else doc.muted,
                        if (lowCount > 0) doc.amberBorder else doc.divider
                    ),
                    PdfStatCard("Past / Paused", "$archivedOrDone", "History", doc.blueBg, doc.blueFg, doc.blueBorder)
                )
            )
            medicines.groupBy { it.courseStatus() }.forEach { (state, items) ->
                val b = doc.medStatusBadge(state)
                doc.section(state, "${items.size} items", accent = b.fg, badgeBg = b.bg)
                val cols = listOf(
                    "Medicine & Form" to 160f,
                    "Dose & Schedule" to 145f,
                    "Stock" to 72f,
                    "Status" to 74f,
                    "Doctor / Notes" to 72f
                )
                doc.tableHeader(cols)
                items.forEachIndexed { idx, m ->
                    val medTitle = listOf(m.name, m.strength).filter(String::isNotBlank).joinToString(" ")
                    val doseInfo = listOf(
                        "${MedKeepRules.formatAmount(m.doseAmount)} ${m.unit}",
                        m.slots.joinToString("/") { it.label }
                    ).filter(String::isNotBlank).joinToString(" · ")
                    val stockText = "${MedKeepRules.formatAmount(m.stockCount)} left"
                    val isLow = m.archivedOn.isBlank() && MedKeepRules.isLowStock(m)
                    doc.tableRow(
                        index = idx,
                        cells = listOf(
                            medTitle to 160f,
                            doseInfo to 145f,
                            stockText to 72f,
                            state to 74f,
                            m.prescribedBy.ifBlank { m.instructions }.ifBlank { "—" } to 72f
                        ),
                        badgeColumnIndex = 3,
                        badge = b,
                        accentColor = if (isLow) doc.amberFg else doc.ink
                    )
                }
            }
            doc.save(outFile(context, "medkeep-meds-${safeName(patientName)}.pdf"))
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
                val ts = csvDateFmt.format(Date(tx.createdAtMs))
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
        return Report("Adherence & stock", patientName, badgeText = rangeLabel.uppercase()).use { doc ->
            val pct = report.adherencePercent
            val (pBg, pFg, pBorder) = when {
                pct >= 80 -> Triple(doc.greenBg, doc.greenFg, doc.greenBorder)
                pct >= 50 -> Triple(doc.amberBg, doc.amberFg, doc.amberBorder)
                else -> Triple(doc.redBg, doc.redFg, doc.redBorder)
            }
            doc.statCards(
                listOf(
                    PdfStatCard("Adherence", "$pct%", rangeLabel, pBg, pFg, pBorder),
                    PdfStatCard("Taken", "${report.totalTaken}", "Doses logged", doc.greenBg, doc.greenFg, doc.greenBorder),
                    PdfStatCard("Scheduled", "${report.totalScheduled}", "Total doses", doc.tealSoft, doc.teal, doc.tealBorder),
                    PdfStatCard(
                        "Missed",
                        "${report.totalMissed}",
                        "Not logged",
                        if (report.totalMissed > 0) doc.redBg else doc.rowAlt,
                        if (report.totalMissed > 0) doc.redFg else doc.muted,
                        if (report.totalMissed > 0) doc.redBorder else doc.divider
                    )
                )
            )
            if (report.totalScheduled > 0) {
                doc.progress(report.totalTaken.toFloat() / report.totalScheduled)
            }
            if (report.frequentlyMissed.isNotEmpty()) {
                doc.section("Frequently missed doses", "${report.frequentlyMissed.size}", accent = doc.redFg, badgeBg = doc.redBg)
                report.frequentlyMissed.forEach { (name, count) ->
                    doc.row(name, "Missed $count time(s) during $rangeLabel", alert = true)
                }
            }
            val names = medicines.associateBy({ it.id }, { it.name })
            doc.section("Stock & dose movements", "${stockTransactions.size} entries")
            val cols = listOf(
                "Timestamp" to 108f,
                "Medicine" to 132f,
                "Change" to 64f,
                "Balance" to 58f,
                "Reason & By" to 161f
            )
            doc.tableHeader(cols)
            stockTransactions.forEachIndexed { idx, t ->
                val isAdd = t.deltaAmount >= 0
                val deltaText = if (isAdd) "+${MedKeepRules.formatAmount(t.deltaAmount)}" else MedKeepRules.formatAmount(t.deltaAmount)
                val badge = PdfBadge(
                    text = deltaText,
                    bg = if (isAdd) doc.greenBg else doc.amberBg,
                    fg = if (isAdd) doc.greenFg else doc.amberFg,
                    border = if (isAdd) doc.greenBorder else doc.amberBorder
                )
                doc.tableRow(
                    index = idx,
                    cells = listOf(
                        dateFmt.format(Date(t.createdAtMs)) to 108f,
                        (names[t.medicineId] ?: "#${t.medicineId}") to 132f,
                        deltaText to 64f,
                        MedKeepRules.formatAmount(t.balanceAfter) to 58f,
                        listOf(t.reason.replace('_', ' '), t.actorName).filter { it.isNotBlank() }.joinToString(" · ") to 161f
                    ),
                    badgeColumnIndex = 2,
                    badge = badge
                )
            }
            doc.save(outFile(context, "medkeep-adherence-${safeName(patientName)}.pdf"))
        }
    }

    private fun drawBpDistributionBar(
        c: Canvas,
        doc: Report,
        counts: Map<String, Int>,
        total: Int,
        left: Float,
        top: Float,
        width: Float
    ) {
        val buckets = listOf(
            Triple("Normal", counts["Normal"] ?: 0, doc.greenFg),
            Triple("Elevated", counts["Elevated"] ?: 0, doc.amberFg),
            Triple("High (Stage 1)", counts["High (Stage 1)"] ?: 0, doc.orangeFg),
            Triple("High (Stage 2)", (counts["High (Stage 2)"] ?: 0) + (counts["Crisis"] ?: 0), doc.redFg)
        )
        var x = left
        val barH = 12f
        buckets.forEach { (_, cnt, color) ->
            if (cnt > 0) {
                val segW = (cnt.toFloat() / total.coerceAtLeast(1)) * width
                c.drawRoundRect(
                    RectF(x, top, (x + segW).coerceAtMost(left + width), top + barH),
                    3f, 3f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
                )
                x += segW
            }
        }
        // Legend pills beneath the bar
        var lx = left
        val ly = top + 28f
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        buckets.forEach { (label, cnt, color) ->
            val short = label.replace("High (", "").removeSuffix(")")
            val entry = "$short: $cnt"
            c.drawCircle(lx + 4f, ly - 3f, 3.2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
            textPaint.color = doc.secondary
            c.drawText(entry, lx + 11f, ly, textPaint)
            lx += textPaint.measureText(entry) + 28f
        }
    }

    private fun drawBpTrendChart(
        c: Canvas,
        doc: Report,
        readings: List<BpReadingEntity>,
        left: Float,
        top: Float,
        width: Float,
        height: Float
    ) {
        val plotLeft = left + 30f
        val plotRight = left + width - 10f
        val plotW = plotRight - plotLeft
        val plotTop = top + 6f
        val plotBottom = top + height - 6f
        val plotH = plotBottom - plotTop

        val minVal = minOf(50f, (readings.minOf { it.diastolic } - 12).toFloat())
        val maxVal = maxOf(155f, (readings.maxOf { it.systolic } + 12).toFloat())
        val span = (maxVal - minVal).coerceAtLeast(30f)
        fun yFor(v: Float) = plotBottom - ((v - minVal) / span) * plotH

        // Clip to chart area for colored clinical risk zones
        val chartRect = RectF(plotLeft, plotTop, plotRight, plotBottom)
        c.save()
        c.clipRect(chartRect)
        fun zone(lo: Float, hi: Float, color: Int) {
            val zTop = yFor(hi).coerceIn(plotTop, plotBottom)
            val zBot = yFor(lo).coerceIn(plotTop, plotBottom)
            if (zBot > zTop) {
                c.drawRect(plotLeft, zTop, plotRight, zBot, Paint().apply { this.color = color })
            }
        }
        zone(minVal, 120f, Color.argb(65, 167, 243, 208))  // Green: Normal
        zone(120f, 130f, Color.argb(75, 253, 230, 138))    // Amber: Elevated
        zone(130f, 140f, Color.argb(75, 254, 215, 170))    // Orange: Stage 1
        zone(140f, maxVal, Color.argb(65, 254, 202, 202))  // Red: Stage 2+
        c.restore()

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 100, 116, 139)
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        val axisLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = doc.muted
            textSize = 7.5f
            textAlign = Paint.Align.RIGHT
        }
        listOf(60, 80, 100, 120, 140, 160, 180).filter { it >= minVal && it <= maxVal }.forEach { tick ->
            val ty = yFor(tick.toFloat())
            c.drawLine(plotLeft, ty, plotRight, ty, gridPaint)
            c.drawText("$tick", plotLeft - 5f, ty + 2.5f, axisLabel)
        }

        // Outer border
        c.drawRect(chartRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = doc.divider; style = Paint.Style.STROKE; strokeWidth = 1f
        })

        val sysPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = doc.teal; strokeWidth = 2.4f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        }
        val diaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = doc.blueFg; strokeWidth = 2f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        }
        val whiteFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        val dotSys = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = doc.teal; style = Paint.Style.FILL }
        val dotDia = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = doc.blueFg; style = Paint.Style.FILL }

        val stepX = if (readings.size > 1) (plotW - 16f) / (readings.size - 1) else 0f
        var prevX = 0f; var prevSysY = 0f; var prevDiaY = 0f
        val xs = FloatArray(readings.size)
        val sysYs = FloatArray(readings.size)
        val diaYs = FloatArray(readings.size)
        readings.forEachIndexed { idx, r ->
            val x = plotLeft + 8f + idx * stepX
            val sy = yFor(r.systolic.toFloat())
            val dy = yFor(r.diastolic.toFloat())
            xs[idx] = x; sysYs[idx] = sy; diaYs[idx] = dy
            if (idx > 0) {
                c.drawLine(prevX, prevSysY, x, sy, sysPaint)
                c.drawLine(prevX, prevDiaY, x, dy, diaPaint)
            }
            prevX = x; prevSysY = sy; prevDiaY = dy
        }
        for (idx in readings.indices) {
            c.drawCircle(xs[idx], sysYs[idx], 4f, whiteFill)
            c.drawCircle(xs[idx], sysYs[idx], 2.8f, dotSys)
            c.drawCircle(xs[idx], diaYs[idx], 3.5f, whiteFill)
            c.drawCircle(xs[idx], diaYs[idx], 2.3f, dotDia)
        }

        // First / last date labels under chart
        val dateLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = doc.muted; textSize = 7.4f }
        c.drawText(shortDateFmt.format(Date(readings.first().measuredAtMs)), plotLeft, plotBottom + 11f, dateLabel)
        dateLabel.textAlign = Paint.Align.RIGHT
        c.drawText(shortDateFmt.format(Date(readings.last().measuredAtMs)), plotRight, plotBottom + 11f, dateLabel)

        // Legend row
        val ly = plotBottom + 24f
        c.drawLine(plotLeft, ly - 3f, plotLeft + 14f, ly - 3f, sysPaint)
        c.drawCircle(plotLeft + 7f, ly - 3f, 2.5f, dotSys)
        dateLabel.textAlign = Paint.Align.LEFT
        dateLabel.color = doc.secondary
        c.drawText("Systolic (top)", plotLeft + 19f, ly, dateLabel)

        c.drawLine(plotLeft + 92f, ly - 3f, plotLeft + 106f, ly - 3f, diaPaint)
        c.drawCircle(plotLeft + 99f, ly - 3f, 2.2f, dotDia)
        c.drawText("Diastolic (bottom)", plotLeft + 111f, ly, dateLabel)

        dateLabel.textAlign = Paint.Align.RIGHT
        dateLabel.color = doc.muted
        c.drawText("Zones: Green <120 · Amber 120–129 · Orange 130–139 · Red 140+", plotRight, ly, dateLabel)
    }

    private fun outFile(context: Context, name: String): File =
        File(File(context.cacheDir, "exports").apply { mkdirs() }, name)

    private fun safeName(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "patient" }

    private fun esc(s: String): String = s.replace("\"", "\"\"")
}
