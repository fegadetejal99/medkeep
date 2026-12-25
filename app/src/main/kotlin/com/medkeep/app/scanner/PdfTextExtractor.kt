package com.medkeep.app.scanner

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.Inflater

/**
 * Lightweight on-device PDF embedded text extractor.
 * Extracts text from uncompressed and FlateDecode PDF content streams when present.
 * Returns empty string for scanned/image-only PDFs so callers fall back to PdfRenderer + ML Kit OCR.
 */
object PdfTextExtractor {

    fun extractEmbeddedText(pdfFile: File): String {
        if (!pdfFile.exists() || pdfFile.length() > 25L * 1024L * 1024L) return ""
        val bytes = runCatching { pdfFile.readBytes() }.getOrNull() ?: return ""
        return extractEmbeddedTextFromBytes(bytes)
    }

    fun extractEmbeddedTextFromBytes(bytes: ByteArray): String {
        val raw = String(bytes, Charsets.ISO_8859_1)
        val extracted = StringBuilder()

        var searchIdx = 0
        while (true) {
            val streamTag = raw.indexOf("stream", searchIdx)
            if (streamTag < 0) break
            // Ensure token boundary before "stream"
            if (streamTag > 0 && raw[streamTag - 1].isLetterOrDigit()) {
                searchIdx = streamTag + 6
                continue
            }
            var dataStart = streamTag + 6
            if (dataStart < raw.length && raw[dataStart] == '\r') dataStart++
            if (dataStart < raw.length && raw[dataStart] == '\n') dataStart++
            val endStream = raw.indexOf("endstream", dataStart)
            if (endStream < 0) break

            val headerWindow = raw.substring((streamTag - 256).coerceAtLeast(0), streamTag)
            val streamBytes = bytes.copyOfRange(dataStart, endStream)
            val decoded = if (headerWindow.contains("/FlateDecode", ignoreCase = true)) {
                inflateQuietly(streamBytes)
            } else {
                String(streamBytes, Charsets.ISO_8859_1)
            }
            if (decoded.contains("BT") && decoded.contains("ET")) {
                parsePdfTextOperators(decoded, extracted)
            }
            searchIdx = endStream + 9
        }

        val result = extracted.toString()
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
        val meaningfulChars = result.count { it.isLetterOrDigit() }
        return if (meaningfulChars >= 20) result else ""
    }

    private fun inflateQuietly(input: ByteArray): String = runCatching {
        val inflater = Inflater()
        inflater.setInput(input)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!inflater.finished()) {
            val count = inflater.inflate(buf)
            if (count == 0) break
            out.write(buf, 0, count)
        }
        inflater.end()
        String(out.toByteArray(), Charsets.ISO_8859_1)
    }.getOrDefault("")

    private fun parsePdfTextOperators(content: String, out: StringBuilder) {
        val btBlocks = Regex("""BT\b(.*?)\bET""", RegexOption.DOT_MATCHES_ALL).findAll(content)
        for (block in btBlocks) {
            val body = block.groupValues[1]
            // Split on PDF vertical text-move operators (Td, TD, T*) so each visual line stays separate
            val segments = body.split(Regex("""\b(?:Td|TD|T\*)\b"""))
            for (segBody in segments) {
                val lineBuilder = StringBuilder()
                val opMatches = Regex("""\[(.*?)]\s*TJ|\(([^()]*)\)\s*Tj""", RegexOption.DOT_MATCHES_ALL).findAll(segBody)
                for (op in opMatches) {
                    val tjArray = op.groupValues[1]
                    val single = op.groupValues[2]
                    if (tjArray.isNotEmpty()) {
                        Regex("""\(([^()]*)\)""").findAll(tjArray).forEach { seg ->
                            lineBuilder.append(unescapePdfString(seg.groupValues[1]))
                        }
                        lineBuilder.append(' ')
                    } else if (single.isNotEmpty()) {
                        lineBuilder.append(unescapePdfString(single)).append(' ')
                    }
                }
                val cleaned = lineBuilder.toString().replace(Regex("""\s+"""), " ").trim()
                if (cleaned.isNotBlank()) out.appendLine(cleaned)
            }
        }
    }

    private fun unescapePdfString(s: String): String =
        s.replace("\\(", "(")
            .replace("\\)", ")")
            .replace("\\\\", "\\")
            .replace("\\n", " ")
            .replace("\\r", "")
            .replace("\\t", " ")
}
