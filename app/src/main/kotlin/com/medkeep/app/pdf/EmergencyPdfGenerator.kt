package com.medkeep.app.pdf

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.medkeep.app.domain.MedKeepRules
import com.medkeep.app.model.FamilyMember
import com.medkeep.app.model.LabReport
import com.medkeep.app.model.Medicine
import com.medkeep.app.model.Prescription
import com.medkeep.app.model.Vaccination
import java.io.File
import java.time.LocalDate

object EmergencyPdfGenerator {

    // A4 at 72 DPI
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 36f
    private const val CONTENT_W = PAGE_W - MARGIN * 2

    fun generate(
        context: Context,
        member: FamilyMember,
        activeMedicines: List<Medicine>,
        prescriptions: List<Prescription>,
        labReports: List<LabReport>,
        vaccinations: List<Vaccination>,
        today: LocalDate = LocalDate.now()
    ): File {
        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
        var canvas = page.canvas
        var y = 0f

        val teal = Color.parseColor("#0F766E")
        val dark = Color.parseColor("#0F172A")
        val muted = Color.parseColor("#475569")
        val lightBg = Color.parseColor("#F0FDFA")
        val border = Color.parseColor("#CBD5E1")
        val alertBg = Color.parseColor("#FEF2F2")
        val alertBorder = Color.parseColor("#FECACA")
        val alertText = Color.parseColor("#991B1B")

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CCFBF1")
            textSize = 10.5f
        }
        val h2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = teal
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dark
            textSize = 9.5f
        }
        val bodyBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dark
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = 8.5f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed <= PAGE_H - 42f) return
            mutedPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("MedKeep - Page $pageNum", PAGE_W / 2f, PAGE_H - 18f, mutedPaint)
            mutedPaint.textAlign = Paint.Align.LEFT
            pdf.finishPage(page)
            pageNum += 1
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create())
            canvas = page.canvas
            y = MARGIN
        }

        fun drawWrapped(text: String, x: Float, maxWidth: Float, paint: Paint, lineHeight: Float) {
            val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return
            var line = ""
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    line = candidate
                } else {
                    ensureSpace(lineHeight)
                    canvas.drawText(line, x, y, paint)
                    y += lineHeight
                    line = word
                }
            }
            if (line.isNotEmpty()) {
                ensureSpace(lineHeight)
                canvas.drawText(line, x, y, paint)
                y += lineHeight
            }
        }

        fun drawSectionHeader(title: String) {
            ensureSpace(28f)
            y += 10f
            canvas.drawText(title, MARGIN, y, h2Paint)
            strokePaint.color = teal
            canvas.drawLine(MARGIN, y + 4f, PAGE_W - MARGIN, y + 4f, strokePaint)
            y += 18f
        }

        // Hero Banner
        fillPaint.color = teal
        canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 88f, fillPaint)
        canvas.drawText(member.name, MARGIN, 38f, titlePaint)
        val metaLine = buildString {
            append(member.relationship.label)
            if (member.age != null) append("  |  ${member.age} yrs")
            append("  |  Blood Group: ${member.bloodGroup.label}")
        }
        canvas.drawText(metaLine, MARGIN, 57f, subWhite)
        canvas.drawText("Emergency & Doctor Visit Summary  |  ${MedKeepRules.formatDisplayDate(today.toString())}", MARGIN, 73f, subWhite)
        y = 104f

        // Allergy Alert Box
        val hasAllergy = member.allergies.isNotBlank() && !member.allergies.equals("None known", ignoreCase = true)
        fillPaint.color = if (hasAllergy) alertBg else lightBg
        strokePaint.color = if (hasAllergy) alertBorder else border
        val boxRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + 42f)
        canvas.drawRoundRect(boxRect, 6f, 6f, fillPaint)
        canvas.drawRoundRect(boxRect, 6f, 6f, strokePaint)
        val allergyLabelPaint = Paint(bodyBold).apply { color = if (hasAllergy) alertText else teal }
        canvas.drawText(if (hasAllergy) "KNOWN ALLERGIES" else "ALLERGIES", MARGIN + 12f, y + 16f, allergyLabelPaint)
        canvas.drawText(member.allergies.ifBlank { "None recorded" }, MARGIN + 12f, y + 31f, bodyPaint)
        y += 54f

        // Conditions & Contacts strip
        if (member.chronicConditions.isNotBlank()) {
            canvas.drawText("Chronic Conditions: ", MARGIN, y, bodyBold)
            val offset = bodyBold.measureText("Chronic Conditions: ")
            drawWrapped(member.chronicConditions, MARGIN + offset, CONTENT_W - offset, bodyPaint, 13f)
        }
        if (member.primaryDoctor.isNotBlank() || member.doctorPhone.isNotBlank()) {
            canvas.drawText("Primary Doctor: ", MARGIN, y + 2f, bodyBold)
            val docInfo = listOf(member.primaryDoctor.takeIf { it.isNotBlank() }?.let { "Dr. $it" }, member.doctorPhone.takeIf { it.isNotBlank() })
                .filterNotNull().joinToString("  |  ")
            canvas.drawText(docInfo, MARGIN + bodyBold.measureText("Primary Doctor: "), y + 2f, bodyPaint)
            y += 15f
        }
        if (member.emergencyContactName.isNotBlank() || member.emergencyContactPhone.isNotBlank()) {
            canvas.drawText("Emergency Contact: ", MARGIN, y + 2f, bodyBold)
            val ecInfo = listOf(member.emergencyContactName.takeIf { it.isNotBlank() }, member.emergencyContactPhone.takeIf { it.isNotBlank() })
                .filterNotNull().joinToString("  |  ")
            canvas.drawText(ecInfo, MARGIN + bodyBold.measureText("Emergency Contact: "), y + 2f, bodyPaint)
            y += 15f
        }

        // Active Medications
        drawSectionHeader("ACTIVE MEDICATIONS (${activeMedicines.size})")
        if (activeMedicines.isEmpty()) {
            canvas.drawText("No active medications recorded.", MARGIN, y, mutedPaint)
            y += 14f
        } else {
            activeMedicines.forEachIndexed { idx, med ->
                ensureSpace(26f)
                if (idx % 2 == 0) {
                    fillPaint.color = Color.parseColor("#F8FAFC")
                    canvas.drawRect(MARGIN, y - 10f, PAGE_W - MARGIN, y + 12f, fillPaint)
                }
                val title = listOf(med.name, med.strength).filter { it.isNotBlank() }.joinToString(" ")
                val slots = med.slots.joinToString(", ") { it.label }
                val dose = "${MedKeepRules.formatAmount(med.doseAmount)} ${med.unit}"
                canvas.drawText(title, MARGIN + 6f, y, bodyBold)
                canvas.drawText("$dose  |  $slots  |  ${med.instructions.ifBlank { "As directed" }}", MARGIN + 190f, y, bodyPaint)
                canvas.drawText(MedKeepRules.stockBadgeText(med), PAGE_W - MARGIN - 110f, y, mutedPaint)
                y += 18f
            }
        }

        // Prescriptions
        drawSectionHeader("RECENT PRESCRIPTIONS (${prescriptions.size})")
        if (prescriptions.isEmpty()) {
            canvas.drawText("No prescriptions recorded.", MARGIN, y, mutedPaint)
            y += 14f
        } else {
            prescriptions.take(6).forEach { rx ->
                ensureSpace(26f)
                canvas.drawText("${MedKeepRules.formatDisplayDate(rx.dateIso)}  -  Dr. ${rx.doctorName}", MARGIN, y, bodyBold)
                y += 12f
                val detail = listOf(rx.clinicName, rx.diagnosis, rx.notes).filter { it.isNotBlank() }.joinToString(" | ")
                if (detail.isNotBlank()) drawWrapped(detail, MARGIN + 10f, CONTENT_W - 10f, mutedPaint, 11.5f)
                y += 6f
            }
        }

        // Lab Reports
        drawSectionHeader("LAB REPORTS (${labReports.size})")
        if (labReports.isEmpty()) {
            canvas.drawText("No lab reports recorded.", MARGIN, y, mutedPaint)
            y += 14f
        } else {
            labReports.take(6).forEach { lab ->
                ensureSpace(26f)
                canvas.drawText("${MedKeepRules.formatDisplayDate(lab.dateIso)}  -  ${lab.testName}", MARGIN, y, bodyBold)
                y += 12f
                val detail = listOf(lab.labName, lab.keyFindings).filter { it.isNotBlank() }.joinToString(" | ")
                if (detail.isNotBlank()) drawWrapped(detail, MARGIN + 10f, CONTENT_W - 10f, mutedPaint, 11.5f)
                y += 6f
            }
        }

        // Vaccinations
        drawSectionHeader("VACCINATIONS (${vaccinations.size})")
        if (vaccinations.isEmpty()) {
            canvas.drawText("No vaccinations recorded.", MARGIN, y, mutedPaint)
            y += 14f
        } else {
            vaccinations.take(8).forEach { vax ->
                ensureSpace(18f)
                val next = if (vax.nextDueDateIso.isNotBlank()) "  |  Next due: ${MedKeepRules.formatDisplayDate(vax.nextDueDateIso)}" else ""
                canvas.drawText("${vax.vaccineName} (${vax.doseLabel})", MARGIN, y, bodyBold)
                canvas.drawText("Given: ${MedKeepRules.formatDisplayDate(vax.givenDateIso)}$next", MARGIN + 210f, y, bodyPaint)
                y += 15f
            }
        }

        // Footer
        mutedPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(
            "Generated offline by MedKeep  |  Page $pageNum  |  Keep this sheet handy for doctor visits & emergencies.",
            PAGE_W / 2f,
            PAGE_H - 18f,
            mutedPaint
        )
        pdf.finishPage(page)

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = member.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "member" }
        val file = File(exportDir, "medkeep-summary-$safeName.pdf")
        file.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return file
    }
}
