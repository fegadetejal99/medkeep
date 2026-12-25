package com.medkeep.app.scanner

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Checks image resolution, brightness, and sharpness (Laplacian edge variance)
 * and renders oriented/cropped bitmaps for on-device OCR without mutating the original file.
 */
object ImageQualityAnalyzer {

    private const val MIN_SHORT_SIDE_PX = 480
    private const val DARK_BRIGHTNESS_THRESHOLD = 48.0
    private const val BRIGHT_BRIGHTNESS_THRESHOLD = 232.0
    private const val BLUR_LAPLACIAN_THRESHOLD = 45.0

    fun analyzeBitmap(bitmap: Bitmap): ImageQualityReport {
        val width = bitmap.width
        val height = bitmap.height
        val shortSide = min(width, height)
        val isLowRes = shortSide < MIN_SHORT_SIDE_PX

        // Downsample to max 320px for fast luminance & sharpness evaluation
        val scale = 320f / max(width, height).coerceAtLeast(1)
        val sample = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (width * scale).toInt().coerceAtLeast(32),
                (height * scale).toInt().coerceAtLeast(32),
                true
            )
        } else {
            bitmap
        }

        val w = sample.width
        val h = sample.height
        val pixels = IntArray(w * h)
        sample.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = DoubleArray(w * h)
        var sumLuma = 0.0
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val y = 0.299 * r + 0.587 * g + 0.114 * b
            luma[i] = y
            sumLuma += y
        }
        val meanBrightness = sumLuma / pixels.size.coerceAtLeast(1)

        // 4-neighbor discrete Laplacian variance on interior pixels
        var lapSum = 0.0
        var lapSqSum = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            val rowOffset = y * w
            for (x in 1 until w - 1) {
                val idx = rowOffset + x
                val lap = 4.0 * luma[idx] - luma[idx - 1] - luma[idx + 1] - luma[idx - w] - luma[idx + w]
                lapSum += lap
                lapSqSum += lap * lap
                count++
            }
        }
        val sharpness = if (count > 0) {
            val meanLap = lapSum / count
            (lapSqSum / count) - (meanLap * meanLap)
        } else {
            100.0
        }

        if (sample !== bitmap) sample.recycle()

        val isTooDark = meanBrightness < DARK_BRIGHTNESS_THRESHOLD
        val isTooBright = meanBrightness > BRIGHT_BRIGHTNESS_THRESHOLD
        val isBlurry = sharpness < BLUR_LAPLACIAN_THRESHOLD

        val warnings = buildList {
            if (isLowRes) add("Low image resolution (${width}×${height}px) — small text may not be recognized accurately.")
            if (isTooDark) add("Image appears too dark — retake in better lighting if text is missed.")
            if (isTooBright) add("Image appears overexposed — glare may obscure medicine names.")
            if (isBlurry) add("Image appears slightly blurry — verify all extracted fields carefully.")
        }

        return ImageQualityReport(
            width = width,
            height = height,
            brightnessMean = meanBrightness,
            sharpnessScore = sharpness,
            isLowResolution = isLowRes,
            isTooDark = isTooDark,
            isTooBright = isTooBright,
            isBlurry = isBlurry,
            warnings = warnings
        )
    }

    fun loadBitmapForOcr(
        filePath: String,
        userRotationDegrees: Int = 0,
        cropRect: NormalizedCropRect = NormalizedCropRect(),
        maxDimension: Int = 3072,
        upscaleSmallImages: Boolean = true
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        while (maxSide / sampleSize > maxDimension) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(filePath, decodeOpts) ?: return null

        val exifRotation = readExifRotation(filePath)
        val totalRotation = ((exifRotation + userRotationDegrees) % 360 + 360) % 360

        val rotated = if (totalRotation != 0) {
            val matrix = Matrix().apply { postRotate(totalRotation.toFloat()) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val cropped = if (cropRect.isFullImage) {
            rotated
        } else {
            val left = (cropRect.left.coerceIn(0f, 0.95f) * rotated.width).toInt()
            val top = (cropRect.top.coerceIn(0f, 0.95f) * rotated.height).toInt()
            val right = (cropRect.right.coerceIn(cropRect.left + 0.05f, 1f) * rotated.width).toInt()
            val bottom = (cropRect.bottom.coerceIn(cropRect.top + 0.05f, 1f) * rotated.height).toInt()
            val cropW = (right - left).coerceAtLeast(16)
            val cropH = (bottom - top).coerceAtLeast(16)
            Bitmap.createBitmap(rotated, left, top, cropW, cropH).also {
                if (it !== rotated) rotated.recycle()
            }
        }

        val currentMax = max(cropped.width, cropped.height)
        return if (upscaleSmallImages && currentMax in 100 until 1500) {
            val targetScale = (1800f / currentMax).coerceAtMost(2.0f)
            Bitmap.createScaledBitmap(
                cropped,
                (cropped.width * targetScale).toInt(),
                (cropped.height * targetScale).toInt(),
                true
            ).also { if (it !== cropped) cropped.recycle() }
        } else {
            cropped
        }
    }

    /**
     * Enhances prescription photos for OCR:
     * 1. Percentile contrast stretching (removes paper tint / shadows).
     * 2. Gentle unsharp-mask edge boost for small printed & handwritten characters.
     */
    fun enhanceForDocumentOcr(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = IntArray(w * h)
        val hist = IntArray(256)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val y = ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255)
            luma[i] = y
            hist[y]++
        }

        // Find 2nd and 96th percentile luma for robust contrast stretching
        val total = w * h
        val lowTarget = (total * 0.02).toInt()
        val highTarget = (total * 0.96).toInt()
        var acc = 0
        var lowP = 0
        var highP = 255
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= lowTarget) {
                lowP = v
                break
            }
        }
        acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= highTarget) {
                highP = v
                break
            }
        }
        val range = (highP - lowP).coerceAtLeast(32)

        val stretched = IntArray(w * h)
        for (i in luma.indices) {
            stretched[i] = (((luma[i] - lowP) * 255) / range).coerceIn(0, 255)
        }

        val outPixels = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val idx = row + x
                val v = if (x in 1 until (w - 1) && y in 1 until (h - 1)) {
                    val center = stretched[idx]
                    val neighbors = (stretched[idx - 1] + stretched[idx + 1] + stretched[idx - w] + stretched[idx + w]) / 4
                    // Gentle unsharp boost (35% edge emphasis)
                    (center + ((center - neighbors) * 0.35)).toInt().coerceIn(0, 255)
                } else {
                    stretched[idx]
                }
                outPixels[idx] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
    }

    private fun readExifRotation(filePath: String): Int = runCatching {
        when (ExifInterface(filePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }.getOrDefault(0)
}
