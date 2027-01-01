package com.medkeep.app.pdf

import android.graphics.*
import android.graphics.pdf.PdfDocument
import com.medkeep.app.model.Medicine
import java.io.File
import java.time.LocalDate

internal class Report(private val title: String, patient: String, date: LocalDate = LocalDate.now()) : AutoCloseable {
    private val pdf = PdfDocument()
    private var number = 0
    private lateinit var page: PdfDocument.Page
    private val canvas get() = page.canvas
    private var y = 0f
    private val ink = Color.rgb(19, 45, 62)
    private val teal = Color.rgb(0, 110, 102)
    private val muted = Color.rgb(69, 92, 109)
    private val pale = Color.rgb(220, 241, 235)
    private fun pen(size: Float, shade: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        color = shade
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    init {
        next()
        canvas.drawText(title, 42f, 99f, pen(26f, ink, true))
        y = 121f
        text("$patient   •   $date", 13f, teal, true)
        y += 12f
    }
    private fun next() {
        if (number > 0) pdf.finishPage(page)
        page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, ++number).create())
        canvas.drawColor(Color.WHITE)
        val wash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f,0f,595f,130f,Color.rgb(225,247,240),Color.rgb(248,252,251),Shader.TileMode.CLAMP)
        }
        val wave = Path().apply {
            val h = if (number == 1) 116f else 62f
            lineTo(595f,0f)
            lineTo(595f,h-24)
            cubicTo(425f,h+24,290f,h-12,0f,h)
            close()
        }
        canvas.drawPath(wave,wash)
        val accent = pen(10f, teal, true)
        canvas.drawCircle(54f, 43f, 13f, accent)
        val white = pen(1f, Color.WHITE).apply { strokeWidth = 3f; strokeCap = Paint.Cap.ROUND }
        canvas.drawLine(48f,43f,60f,43f,white)
        canvas.drawLine(54f,37f,54f,49f,white)
        canvas.drawText("MedKeep", 75f, 48f, pen(16f, ink, true))
        val right = pen(9f, muted, true).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(if (number == 1) "PERSONAL HEALTH RECORD" else title, 553f, 47f, right)
        canvas.drawLine(42f, 791f, 553f, 791f, pen(1f,pale))
        canvas.drawText("Private health information   /   MedKeep", 42f, 811f, pen(9f,muted))
        canvas.drawText("Page $number", 553f, 811f, right)
        y = 70f
    }
    private fun room(h: Float) { if (y + h > 775f) next() }
    fun text(value: String, size: Float = 11f, shade: Int = muted, bold: Boolean = false) {
        val paint = pen(size, shade, bold)
        for (line in value.lines()) {
            var rest = line.trim()
            while (rest.isNotEmpty()) {
                val n = paint.breakText(rest, true, 509f, null).coerceAtLeast(1)
                val stop = if (n == rest.length) n else rest.lastIndexOf(' ', n).takeIf { it > 0 } ?: n
                room(size + 7)
                canvas.drawText(rest.substring(0,stop), 42f, y + size, paint)
                y += size + 5
                rest = rest.substring(stop).trimStart()
            }
        }
    }
    fun section(label: String) {
        room(78f)
        y += 18
        canvas.drawCircle(46f,y+5,4f,pen(1f,teal))
        canvas.drawText(label, 59f, y+10, pen(13f,teal,true))
        y += 22f
    }
    fun row(name: String, details: String, alert: Boolean = false) {
        room(49f)
        canvas.drawLine(42f,y-3,553f,y-3,pen(1f,Color.rgb(228,236,237)))
        text(name,12f,if (alert) Color.rgb(167,54,43) else ink,true)
        text(details)
        y += 9f
    }
    fun graphic(height: Float, draw: (Canvas,Float) -> Unit) {
        room(height)
        draw(canvas,y)
        y += height
    }
    fun progress(ratio: Float) = graphic(22f) { c, top ->
        c.drawRoundRect(42f,top+4,553f,top+11,4f,4f,pen(1f,pale))
        c.drawRoundRect(42f,top+4,42f+511*ratio.coerceIn(0f,1f),top+11,4f,4f,pen(1f,teal))
    }
    fun medicine(m: Medicine) = row(
        listOf(m.name,m.strength,m.form).filter(String::isNotBlank).joinToString("  ·  "),
        listOf("Dose ${m.doseAmount} ${m.unit}",m.slots.joinToString { it.label },m.instructions,
            "Stock ${m.stockCount}",m.courseStatus(),m.endDateIso.takeIf { it.isNotBlank() }?.let { "Through $it" }.orEmpty(),
            m.prescribedBy).filter(String::isNotBlank).joinToString("   ·   ")
    )
    fun save(file: File): File {
        pdf.finishPage(page)
        file.outputStream().use { pdf.writeTo(it) }
        return file
    }
    override fun close() = pdf.close()
}
