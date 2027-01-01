package com.medkeep.app.pdf

import android.graphics.*
import android.graphics.pdf.PdfDocument
import com.medkeep.app.model.Medicine
import java.io.File
import java.time.LocalDate

internal data class PdfBadge(val text: String, val bg: Int, val fg: Int, val border: Int = bg)

internal data class PdfStatCard(
    val label: String,
    val value: String,
    val sub: String = "",
    val bg: Int = Color.rgb(240, 253, 250),
    val accent: Int = Color.rgb(15, 118, 110),
    val border: Int = Color.rgb(204, 251, 241)
)

internal class Report(
    private val title: String,
    patient: String,
    date: LocalDate = LocalDate.now(),
    private val badgeText: String = "PERSONAL HEALTH RECORD"
) : AutoCloseable {
    private val pdf = PdfDocument()
    private var number = 0
    private lateinit var page: PdfDocument.Page
    private val canvas get() = page.canvas
    private var y = 0f

    // Shared brand & clinical palette matching the MedKeep app theme
    val ink = Color.rgb(15, 23, 42)          // SlateInk
    val secondary = Color.rgb(51, 65, 85)    // SlateSecondary
    val muted = Color.rgb(100, 116, 139)     // SlateMuted
    val tealDeep = Color.rgb(10, 79, 74)     // TealDeep
    val teal = Color.rgb(15, 118, 110)       // TealPrimary
    val tealBright = Color.rgb(20, 184, 166) // TealBright
    val tealSoft = Color.rgb(240, 253, 250)  // TealSoft
    val tealBorder = Color.rgb(153, 246, 228)
    val rowAlt = Color.rgb(248, 250, 252)
    val divider = Color.rgb(226, 232, 240)
    val greenFg = Color.rgb(4, 120, 87)
    val greenBg = Color.rgb(236, 253, 245)
    val greenBorder = Color.rgb(167, 243, 208)
    val amberFg = Color.rgb(180, 83, 9)
    val amberBg = Color.rgb(255, 251, 235)
    val amberBorder = Color.rgb(253, 230, 138)
    val orangeFg = Color.rgb(194, 65, 12)
    val orangeBg = Color.rgb(255, 247, 237)
    val orangeBorder = Color.rgb(254, 215, 170)
    val redFg = Color.rgb(185, 28, 28)
    val redBg = Color.rgb(254, 242, 242)
    val redBorder = Color.rgb(254, 202, 202)
    val blueFg = Color.rgb(3, 105, 161)
    val blueBg = Color.rgb(224, 242, 254)
    val blueBorder = Color.rgb(186, 230, 253)

    private val leftX = 36f
    private val rightX = 559f
    private val contentW = rightX - leftX // 523f

    private fun pen(size: Float, shade: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = shade
        if (bold) typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        else typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    init {
        next(first = true, patient = patient, date = date)
    }

    private fun next(first: Boolean = false, patient: String = "", date: LocalDate = LocalDate.now()) {
        if (number > 0) pdf.finishPage(page)
        page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, ++number).create())
        canvas.drawColor(Color.WHITE)

        if (first) {
            // Rich teal gradient header banner
            val headerH = 122f
            val grad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 595f, headerH, intArrayOf(tealDeep, teal, tealBright), null, Shader.TileMode.CLAMP)
            }
            val banner = Path().apply {
                lineTo(595f, 0f)
                lineTo(595f, headerH - 18f)
                cubicTo(420f, headerH + 14f, 180f, headerH - 16f, 0f, headerH)
                close()
            }
            canvas.drawPath(banner, grad)

            // Decorative subtle glow circle
            canvas.save()
            canvas.clipPath(banner)
            canvas.drawCircle(545f, 20f, 95f, pen(1f, Color.argb(24, 255, 255, 255)))
            canvas.drawCircle(85f, 130f, 70f, pen(1f, Color.argb(16, 255, 255, 255)))
            canvas.restore()

            // MedKeep badge mark
            canvas.drawRoundRect(RectF(leftX, 24f, leftX + 26f, 50f), 7f, 7f, pen(1f, Color.argb(55, 255, 255, 255)))
            val cross = pen(1f, Color.WHITE).apply { strokeWidth = 2.8f; strokeCap = Paint.Cap.ROUND }
            canvas.drawLine(leftX + 8f, 37f, leftX + 18f, 37f, cross)
            canvas.drawLine(leftX + 13f, 32f, leftX + 13f, 42f, cross)
            canvas.drawText("MedKeep", leftX + 34f, 42f, pen(14f, Color.WHITE, true))

            val rightAlign = pen(8.5f, Color.rgb(204, 251, 241), true).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(badgeText, rightX, 40f, rightAlign)

            // Report title & patient pill
            canvas.drawText(title, leftX, 82f, pen(23f, Color.WHITE, true))
            val subText = "$patient   •   $date"
            val subPaint = pen(10.5f, Color.WHITE, true)
            val pillW = subPaint.measureText(subText) + 20f
            canvas.drawRoundRect(RectF(leftX, 92f, leftX + pillW, 111f), 99f, 99f, pen(1f, Color.argb(46, 255, 255, 255)))
            canvas.drawText(subText, leftX + 10f, 105f, subPaint)

            y = headerH + 22f
        } else {
            // Compact solid continuation header bar
            val h = 48f
            val grad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 595f, h, intArrayOf(tealDeep, teal), null, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, 595f, h, grad)
            canvas.drawText("MedKeep  ·  $title", leftX, 30f, pen(11.5f, Color.WHITE, true))
            val rightAlign = pen(8.5f, Color.rgb(204, 251, 241), true).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(badgeText, rightX, 29f, rightAlign)
            y = h + 18f
        }

        // Clean footer
        canvas.drawLine(leftX, 800f, rightX, 800f, pen(1f, divider).apply { strokeWidth = 0.8f })
        canvas.drawText("Private health record  •  Generated by MedKeep", leftX, 818f, pen(8.5f, muted))
        val rightFoot = pen(8.5f, muted, true).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Page $number", rightX, 818f, rightFoot)
    }

    private fun room(h: Float) {
        if (y + h > 786f) next()
    }

    fun text(value: String, size: Float = 10f, shade: Int = secondary, bold: Boolean = false) {
        val paint = pen(size, shade, bold)
        for (line in value.lines()) {
            var rest = line.trim()
            while (rest.isNotEmpty()) {
                val n = paint.breakText(rest, true, contentW, null).coerceAtLeast(1)
                val stop = if (n == rest.length) n else rest.lastIndexOf(' ', n).takeIf { it > 0 } ?: n
                room(size + 6f)
                canvas.drawText(rest.substring(0, stop), leftX, y + size, paint)
                y += size + 4.5f
                rest = rest.substring(stop).trimStart()
            }
        }
    }

    fun statCards(cards: List<PdfStatCard>) {
        if (cards.isEmpty()) return
        val cardH = 62f
        room(cardH + 10f)
        val gap = 9f
        val cardW = (contentW - gap * (cards.size - 1)) / cards.size
        cards.forEachIndexed { idx, card ->
            val x0 = leftX + idx * (cardW + gap)
            val rect = RectF(x0, y, x0 + cardW, y + cardH)
            canvas.drawRoundRect(rect, 10f, 10f, pen(1f, card.bg))
            val stroke = pen(1f, card.border).apply { style = Paint.Style.STROKE; strokeWidth = 1f }
            canvas.drawRoundRect(rect, 10f, 10f, stroke)
            // Top accent strip
            canvas.drawRoundRect(RectF(x0 + 10f, y + 6f, x0 + 30f, y + 9.5f), 2f, 2f, pen(1f, card.accent))
            canvas.drawText(card.label.uppercase(), x0 + 10f, y + 22f, pen(7.2f, muted, true))
            val valPaint = pen(15.5f, card.accent, true)
            val displayVal = fitText(card.value, valPaint, cardW - 20f)
            canvas.drawText(displayVal, x0 + 10f, y + 42f, valPaint)
            if (card.sub.isNotBlank()) {
                val subPaint = pen(7.8f, secondary)
                canvas.drawText(fitText(card.sub, subPaint, cardW - 20f), x0 + 10f, y + 54f, subPaint)
            }
        }
        y += cardH + 12f
    }

    fun callout(title: String, body: String, bg: Int, border: Int, accent: Int) {
        val bodyPaint = pen(9.5f, ink)
        val wrapped = wrapLines(body, bodyPaint, contentW - 28f)
        val h = 24f + wrapped.size * 13f + 8f
        room(h + 8f)
        val rect = RectF(leftX, y, rightX, y + h)
        canvas.drawRoundRect(rect, 9f, 9f, pen(1f, bg))
        canvas.drawRoundRect(rect, 9f, 9f, pen(1f, border).apply { style = Paint.Style.STROKE; strokeWidth = 1f })
        canvas.drawRoundRect(RectF(leftX, y, leftX + 4.5f, y + h), 3f, 3f, pen(1f, accent))
        canvas.drawText(title.uppercase(), leftX + 14f, y + 16f, pen(7.8f, accent, true))
        var ly = y + 30f
        wrapped.forEach { line ->
            canvas.drawText(line, leftX + 14f, ly, bodyPaint)
            ly += 13f
        }
        y += h + 10f
    }

    fun section(label: String, countBadge: String? = null, accent: Int = teal, badgeBg: Int = tealSoft) {
        room(56f)
        y += 12f
        canvas.drawRoundRect(RectF(leftX, y + 1f, leftX + 4f, y + 15f), 2f, 2f, pen(1f, accent))
        val titlePaint = pen(12f, ink, true)
        canvas.drawText(label, leftX + 11f, y + 13f, titlePaint)
        if (!countBadge.isNullOrBlank()) {
            val startX = leftX + 11f + titlePaint.measureText(label) + 9f
            drawBadge(countBadge, startX, y + 1f, badgeBg, accent, badgeBg)
        }
        canvas.drawLine(leftX, y + 21f, rightX, y + 21f, pen(1f, divider).apply { strokeWidth = 0.8f })
        y += 28f
    }

    fun tableHeader(columns: List<Pair<String, Float>>, bg: Int = Color.rgb(241, 245, 249)) {
        room(36f)
        val h = 21f
        canvas.drawRoundRect(RectF(leftX, y, rightX, y + h), 5f, 5f, pen(1f, bg))
        val paint = pen(7.6f, secondary, true)
        var cx = leftX + 8f
        columns.forEach { (title, width) ->
            canvas.drawText(title.uppercase(), cx, y + 13.5f, paint)
            cx += width
        }
        y += h + 3f
    }

    fun tableRow(
        index: Int,
        cells: List<Pair<String, Float>>,
        badgeColumnIndex: Int? = null,
        badge: PdfBadge? = null,
        boldFirstCol: Boolean = true,
        accentColor: Int? = null
    ) {
        val h = 26f
        room(h + 2f)
        if (index % 2 == 1) {
            canvas.drawRoundRect(RectF(leftX, y, rightX, y + h), 4f, 4f, pen(1f, rowAlt))
        }
        var cx = leftX + 8f
        cells.forEachIndexed { colIdx, (value, width) ->
            if (badgeColumnIndex == colIdx && badge != null) {
                drawBadge(badge.text, cx, y + 5f, badge.bg, badge.fg, badge.border, maxWidth = width - 8f)
            } else {
                val color = when {
                    colIdx == 0 && accentColor != null -> accentColor
                    colIdx == 0 -> ink
                    else -> secondary
                }
                val p = pen(8.6f, color, bold = boldFirstCol && colIdx == 0)
                canvas.drawText(fitText(value, p, width - 8f), cx, y + 16.5f, p)
            }
            cx += width
        }
        canvas.drawLine(leftX, y + h, rightX, y + h, pen(1f, Color.rgb(238, 242, 246)).apply { strokeWidth = 0.6f })
        y += h
    }

    fun row(name: String, details: String, alert: Boolean = false, badge: PdfBadge? = null) {
        val namePaint = pen(10.5f, if (alert) redFg else ink, true)
        val detailPaint = pen(8.8f, secondary)
        val maxTextW = if (badge != null) contentW - 110f else contentW - 16f
        val detailLines = wrapLines(details, detailPaint, maxTextW)
        val h = 18f + detailLines.size * 12f + 10f
        room(h + 4f)
        val rect = RectF(leftX, y, rightX, y + h)
        canvas.drawRoundRect(rect, 7f, 7f, pen(1f, if (alert) redBg else rowAlt))
        canvas.drawRoundRect(rect, 7f, 7f, pen(1f, if (alert) redBorder else divider).apply { style = Paint.Style.STROKE; strokeWidth = 0.7f })
        if (alert) {
            canvas.drawRoundRect(RectF(leftX, y, leftX + 4f, y + h), 2f, 2f, pen(1f, redFg))
        }
        val tx = leftX + if (alert) 12f else 10f
        canvas.drawText(fitText(name, namePaint, maxTextW), tx, y + 16f, namePaint)
        var dy = y + 29f
        detailLines.forEach { line ->
            canvas.drawText(line, tx, dy, detailPaint)
            dy += 12f
        }
        if (badge != null) {
            val bp = pen(7.5f, badge.fg, true)
            val bw = (bp.measureText(badge.text) + 14f).coerceAtMost(100f)
            drawBadge(badge.text, rightX - bw - 10f, y + 10f, badge.bg, badge.fg, badge.border, maxWidth = 100f)
        }
        y += h + 6f
    }

    fun twoColumnCard(leftTitle: String, leftBody: String, rightTitle: String, rightBody: String) {
        val h = 50f
        room(h + 10f)
        val gap = 10f
        val halfW = (contentW - gap) / 2f
        listOf(
            Triple(leftX, leftTitle, leftBody),
            Triple(leftX + halfW + gap, rightTitle, rightBody)
        ).forEach { (x0, ttl, body) ->
            val rect = RectF(x0, y, x0 + halfW, y + h)
            canvas.drawRoundRect(rect, 9f, 9f, pen(1f, rowAlt))
            canvas.drawRoundRect(rect, 9f, 9f, pen(1f, divider).apply { style = Paint.Style.STROKE; strokeWidth = 0.9f })
            canvas.drawText(ttl.uppercase(), x0 + 12f, y + 17f, pen(7.3f, teal, true))
            val bp = pen(9.5f, ink, true)
            canvas.drawText(fitText(body, bp, halfW - 24f), x0 + 12f, y + 36f, bp)
        }
        y += h + 10f
    }

    fun graphic(height: Float, draw: (Canvas, Float) -> Unit) {
        room(height + 8f)
        draw(canvas, y)
        y += height + 8f
    }

    fun progress(ratio: Float) {
        val clamped = ratio.coerceIn(0f, 1f)
        val barColor = when {
            clamped >= 0.8f -> greenFg
            clamped >= 0.5f -> amberFg
            else -> redFg
        }
        val trackColor = when {
            clamped >= 0.8f -> greenBg
            clamped >= 0.5f -> amberBg
            else -> redBg
        }
        graphic(18f) { c, top ->
            c.drawRoundRect(RectF(leftX, top + 3f, rightX, top + 12f), 5f, 5f, pen(1f, trackColor))
            if (clamped > 0f) {
                c.drawRoundRect(RectF(leftX, top + 3f, leftX + contentW * clamped, top + 12f), 5f, 5f, pen(1f, barColor))
            }
        }
    }

    fun bpCategoryBadge(category: String): PdfBadge = when {
        category.startsWith("Crisis", true) || category.contains("Stage 2", true) ->
            PdfBadge(category, redBg, redFg, redBorder)
        category.contains("Stage 1", true) ->
            PdfBadge(category, orangeBg, orangeFg, orangeBorder)
        category.equals("Elevated", true) ->
            PdfBadge(category, amberBg, amberFg, amberBorder)
        else ->
            PdfBadge(category, greenBg, greenFg, greenBorder)
    }

    fun medStatusBadge(status: String): PdfBadge = when (status) {
        "Active" -> PdfBadge(status, greenBg, greenFg, greenBorder)
        "Upcoming" -> PdfBadge(status, blueBg, blueFg, blueBorder)
        "Paused" -> PdfBadge(status, amberBg, amberFg, amberBorder)
        "Completed" -> PdfBadge(status, tealSoft, teal, tealBorder)
        else -> PdfBadge(status, rowAlt, muted, divider)
    }

    fun vaccineBadge(status: String): PdfBadge = when (status) {
        "Overdue" -> PdfBadge(status, redBg, redFg, redBorder)
        "Due Soon" -> PdfBadge(status, amberBg, amberFg, amberBorder)
        "Upcoming" -> PdfBadge(status, blueBg, blueFg, blueBorder)
        else -> PdfBadge(status, greenBg, greenFg, greenBorder)
    }

    private fun drawBadge(
        text: String,
        x: Float,
        topY: Float,
        bg: Int,
        fg: Int,
        border: Int,
        maxWidth: Float = 140f
    ) {
        val p = pen(7.5f, fg, true)
        val clipped = fitText(text, p, maxWidth - 12f)
        val w = p.measureText(clipped) + 12f
        val rect = RectF(x, topY, x + w, topY + 15f)
        canvas.drawRoundRect(rect, 99f, 99f, pen(1f, bg))
        if (border != bg) {
            canvas.drawRoundRect(rect, 99f, 99f, pen(1f, border).apply { style = Paint.Style.STROKE; strokeWidth = 0.7f })
        }
        canvas.drawText(clipped, x + 6f, topY + 10.5f, p)
    }

    fun medicine(m: Medicine) = row(
        name = listOf(m.name, m.strength, m.form).filter(String::isNotBlank).joinToString("  ·  "),
        details = listOf(
            "Dose ${m.doseAmount} ${m.unit}",
            m.slots.joinToString { it.label },
            m.instructions,
            "Stock ${m.stockCount}",
            m.endDateIso.takeIf { it.isNotBlank() }?.let { "Through $it" }.orEmpty(),
            m.prescribedBy
        ).filter(String::isNotBlank).joinToString("   ·   "),
        badge = medStatusBadge(m.courseStatus())
    )

    private fun fitText(value: String, paint: Paint, maxW: Float): String {
        if (paint.measureText(value) <= maxW) return value
        val n = paint.breakText(value, true, (maxW - 10f).coerceAtLeast(8f), null)
        return value.take(n.coerceAtLeast(1)) + "…"
    }

    private fun wrapLines(value: String, paint: Paint, maxW: Float): List<String> {
        val out = mutableListOf<String>()
        for (line in value.lines()) {
            var rest = line.trim()
            while (rest.isNotEmpty()) {
                val n = paint.breakText(rest, true, maxW, null).coerceAtLeast(1)
                val stop = if (n == rest.length) n else rest.lastIndexOf(' ', n).takeIf { it > 0 } ?: n
                out.add(rest.substring(0, stop))
                rest = rest.substring(stop).trimStart()
            }
        }
        return out
    }

    fun save(file: File): File {
        pdf.finishPage(page)
        file.outputStream().use { pdf.writeTo(it) }
        return file
    }

    override fun close() = pdf.close()
}
