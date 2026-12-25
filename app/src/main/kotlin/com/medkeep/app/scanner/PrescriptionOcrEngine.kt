package com.medkeep.app.scanner

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrExtractionResult(
    val combinedText: String,
    val pageTexts: List<String>,
    val qualityWarnings: List<String>,
    val usedEmbeddedPdfText: Boolean
)

/**
 * Fully on-device OCR engine using Google ML Kit Text Recognition and Android PdfRenderer.
 * Never transmits prescription images or text off-device and never logs clinical contents.
 */
object PrescriptionOcrEngine {

    private const val MAX_PDF_PAGES_FOR_OCR = 12

    suspend fun extractFromPages(
        pages: List<ScannedSourcePage>,
        onProgress: (stepLabel: String, progress: Float) -> Unit = { _, _ -> }
    ): OcrExtractionResult = withContext(Dispatchers.IO) {
        val pageTexts = mutableListOf<String>()
        val qualityWarnings = mutableListOf<String>()
        var usedEmbeddedPdf = false

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val totalSteps = pages.size.coerceAtLeast(1)
            pages.forEachIndexed { idx, page ->
                coroutineContext.ensureActive()
                onProgress("Reading page ${idx + 1} of $totalSteps…", idx.toFloat() / totalSteps)
                val file = File(page.localFilePath)
                if (!file.exists()) {
                    qualityWarnings += "File not found: ${page.displayName}"
                    return@forEachIndexed
                }

                if (page.isPdf) {
                    val embedded = PdfTextExtractor.extractEmbeddedText(file)
                    if (embedded.isNotBlank()) {
                        usedEmbeddedPdf = true
                        pageTexts += embedded
                    } else {
                        val renderedTexts = ocrPdfPages(file, recognizer) { subIdx, subTotal ->
                            onProgress(
                                "Scanning PDF page ${subIdx + 1} of $subTotal…",
                                (idx + (subIdx + 1f) / subTotal.coerceAtLeast(1)) / totalSteps
                            )
                        }
                        pageTexts.addAll(renderedTexts)
                    }
                } else {
                    val bitmap = ImageQualityAnalyzer.loadBitmapForOcr(
                        filePath = file.absolutePath,
                        userRotationDegrees = page.rotationDegrees,
                        cropRect = page.cropRect
                    )
                    if (bitmap == null) {
                        qualityWarnings += "Could not decode image ${page.displayName}."
                    } else {
                        try {
                            val quality = ImageQualityAnalyzer.analyzeBitmap(bitmap)
                            qualityWarnings.addAll(quality.warnings)
                            val enhanced = ImageQualityAnalyzer.enhanceForDocumentOcr(bitmap)
                            val enhancedText = try {
                                val recEnhanced = recognizer.process(InputImage.fromBitmap(enhanced, 0)).awaitCancellable()
                                reconstructLinesByLayout(recEnhanced)
                            } finally {
                                enhanced.recycle()
                            }

                            // Dual-pass fallback on original bitmap if enhanced pass is sparse
                            val finalPageText = if (enhancedText.count { it.isLetterOrDigit() } < 40) {
                                val recOriginal = recognizer.process(InputImage.fromBitmap(bitmap, 0)).awaitCancellable()
                                val origText = reconstructLinesByLayout(recOriginal)
                                if (origText.count { it.isLetterOrDigit() } > enhancedText.count { it.isLetterOrDigit() }) {
                                    origText
                                } else {
                                    enhancedText
                                }
                            } else {
                                enhancedText
                            }
                            pageTexts += finalPageText
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
            onProgress("Structuring extracted details…", 0.95f)
            val combined = pageTexts.filter { it.isNotBlank() }.joinToString("\n")
            OcrExtractionResult(
                combinedText = combined,
                pageTexts = pageTexts,
                qualityWarnings = qualityWarnings.distinct(),
                usedEmbeddedPdfText = usedEmbeddedPdf
            )
        } finally {
            runCatching { recognizer.close() }
        }
    }

    private suspend fun ocrPdfPages(
        pdfFile: File,
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        onPageProgress: (Int, Int) -> Unit
    ): List<String> {
        val texts = mutableListOf<String>()
        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount.coerceAtMost(MAX_PDF_PAGES_FOR_OCR)
                for (i in 0 until count) {
                    coroutineContext.ensureActive()
                    onPageProgress(i, count)
                    renderer.openPage(i).use { page ->
                        val scale = 3.0f
                        val bmp = Bitmap.createBitmap(
                            (page.width * scale).toInt().coerceIn(600, 2800),
                            (page.height * scale).toInt().coerceIn(600, 3600),
                            Bitmap.Config.ARGB_8888
                        )
                        try {
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val res = recognizer.process(InputImage.fromBitmap(bmp, 0)).awaitCancellable()
                            texts += reconstructLinesByLayout(res)
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
            }
        }
        return texts
    }

    /**
     * Reconstructs reading order row-by-row using ML Kit bounding boxes so multi-column
     * prescription tables keep "Medicine Name | Strength | 1-0-1 | 5 days" on the same line.
     */
    internal fun reconstructLinesByLayout(recognized: Text): String {
        val allLines = recognized.textBlocks.flatMap { it.lines }
        if (allLines.isEmpty()) return recognized.text.trim()

        val sorted = allLines.sortedWith(
            compareBy<Text.Line> { it.boundingBox?.top ?: Int.MAX_VALUE }
                .thenBy { it.boundingBox?.left ?: Int.MAX_VALUE }
        )

        val rows = mutableListOf<MutableList<Text.Line>>()
        for (line in sorted) {
            val box = line.boundingBox
            if (box == null) {
                rows += mutableListOf(line)
                continue
            }
            val centerY = (box.top + box.bottom) / 2.0
            val tolerance = ((box.bottom - box.top).coerceAtLeast(16)) * 0.55
            val matchingRow = rows.lastOrNull()?.let { lastRow ->
                val refBox = lastRow.first().boundingBox ?: return@let null
                val refCenterY = (refBox.top + refBox.bottom) / 2.0
                if (kotlin.math.abs(centerY - refCenterY) <= tolerance) lastRow else null
            }
            if (matchingRow != null) {
                matchingRow += line
            } else {
                rows += mutableListOf(line)
            }
        }

        return rows.joinToString("\n") { row ->
            row.sortedBy { it.boundingBox?.left ?: 0 }
                .joinToString(" ") { it.text.trim() }
                .replace(Regex("""\s+"""), " ")
                .trim()
        }.trim()
    }

    private suspend fun <T> Task<T>.awaitCancellable(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { ex ->
            if (cont.isActive) cont.resumeWithException(ex)
        }
        addOnCanceledListener {
            cont.cancel()
        }
    }
}
