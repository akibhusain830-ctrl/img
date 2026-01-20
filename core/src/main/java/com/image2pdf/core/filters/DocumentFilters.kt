package com.image2pdf.core.filters

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Document-specific filters: Docs, B&W, text enhancement, shadow removal.
 */
object DocumentFilters {

    /**
     * PRO Document filter: Makes paper PURE WHITE like CamScanner.
     * Detects paper background and forces it to white while keeping text dark.
     */
    fun applyDocsFilterPro(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return source
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // Step 1: Calculate luminance for each pixel
        val luminance = IntArray(pixels.size) { i ->
            val pixel = pixels[i]
            (0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)).roundToInt()
        }

        // Step 2: Find the paper white point (top 15% brightest pixels = paper)
        val sortedLum = luminance.clone()
        sortedLum.sort()
        val paperThresholdIndex = (sortedLum.size * 0.85).toInt().coerceIn(0, sortedLum.size - 1)
        val paperWhitePoint = sortedLum[paperThresholdIndex].coerceAtLeast(160) // LOWERED from 180 to 160 to catch more gray paper
        
        // Step 3: Find the text black point (bottom 10% darkest pixels = text)
        val textBlackPointIndex = (sortedLum.size * 0.10).toInt().coerceIn(0, sortedLum.size - 1)
        val textBlackPoint = sortedLum[textBlackPointIndex].coerceAtMost(80) // LOWERED from 100 to 80 to keep text dark
        
        // Step 4: Calculate stretch range
        val range = (paperWhitePoint - textBlackPoint).coerceAtLeast(50).toFloat()
        
        // Step 5: Apply aggressive white paper transformation
        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            val lum = luminance[i]
            
            // Stretch luminance to full 0-255 range (paper → 255, text → 0)
            val newLum = ((lum - textBlackPoint) * 255f / range).roundToInt().coerceIn(0, 255)
            
            // For bright pixels (paper), push aggressively toward pure white
            if (lum > paperWhitePoint - 30) {
                // This is paper - make it WHITE
                val whiteness = ((lum - (paperWhitePoint - 30)) / 30f).coerceIn(0f, 1f)
                val targetWhite = 255
                val newR = (r + (targetWhite - r) * whiteness * 1.5f).roundToInt().coerceIn(0, 255)
                val newG = (g + (targetWhite - g) * whiteness * 1.5f).roundToInt().coerceIn(0, 255)
                val newB = (b + (targetWhite - b) * whiteness * 1.5f).roundToInt().coerceIn(0, 255)
                output[i] = Color.rgb(newR, newG, newB)
            } else {
                // This is text or other content - preserve but enhance contrast
                val scale = if (luminance[i] > 0) newLum.toFloat() / luminance[i] else 1f
                val newR = (r * scale).roundToInt().coerceIn(0, 255)
                val newG = (g * scale).roundToInt().coerceIn(0, 255)
                val newB = (b * scale).roundToInt().coerceIn(0, 255)
                output[i] = Color.rgb(newR, newG, newB)
            }
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(output, 0, width, 0, 0, width, height)
        
        // Final step: Slight sharpening for crisp text
        return UtilityFilters.edgeAwareSharpen(result, 0.6f)
    }

    /**
     * Adaptive black and white with Sauvola thresholding.
     * Superior to basic Otsu for documents with varying lighting.
     * Now uses dynamic window size based on image resolution.
     */
    fun adaptiveBlackWhite(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        
        // Downsample factor for threshold calculation (e.g., 4x or 8x)
        // This dramatically reduces memory for integral images while maintaining accuracy
        val ds = when {
            width * height > 8_000_000 -> 8
            width * height > 2_000_000 -> 4
            else -> 2
        }
        
        val dsWidth = width / ds
        val dsHeight = height / ds
        
        // 1. Create downsampled grayscale for threshold estimation
        val dsGray = IntArray(dsWidth * dsHeight)
        val pixels = IntArray(width) // Process row by row to save memory
        
        for (y in 0 until dsHeight) {
            source.getPixels(pixels, 0, width, 0, y * ds, width, 1)
            for (x in 0 until dsWidth) {
                val p = pixels[x * ds]
                dsGray[y * dsWidth + x] = (0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)).roundToInt()
            }
        }

        // 2. Compute Integral Images on downsampled data
        val integral = LongArray(dsWidth * dsHeight)
        val integralSq = LongArray(dsWidth * dsHeight)
        
        for (y in 0 until dsHeight) {
            var rowSum = 0L
            var rowSumSq = 0L
            for (x in 0 until dsWidth) {
                val idx = y * dsWidth + x
                val v = dsGray[idx].toLong()
                rowSum += v
                rowSumSq += v * v
                integral[idx] = rowSum + if (y > 0) integral[(y - 1) * dsWidth + x] else 0
                integralSq[idx] = rowSumSq + if (y > 0) integralSq[(y - 1) * dsWidth + x] else 0
            }
        }

        // 3. Compute Threshold Map (Downsampled)
        val thresholdMap = FloatArray(dsWidth * dsHeight)
        val windowSize = (dsWidth / 20).coerceIn(5, 20)
        val halfWin = windowSize / 2
        val k = 0.2
        val r = 128.0

        for (y in 0 until dsHeight) {
            for (x in 0 until dsWidth) {
                val x1 = (x - halfWin - 1).coerceAtLeast(-1)
                val y1 = (y - halfWin - 1).coerceAtLeast(-1)
                val x2 = (x + halfWin).coerceAtMost(dsWidth - 1)
                val y2 = (y + halfWin).coerceAtMost(dsHeight - 1)
                val count = (x2 - x1) * (y2 - y1)
                
                val sum = getIntegralSum(integral, dsWidth, x1, y1, x2, y2)
                val sumSq = getIntegralSum(integralSq, dsWidth, x1, y1, x2, y2)
                
                val mean = sum.toDouble() / count
                val variance = (sumSq.toDouble() / count) - (mean * mean)
                val stdDev = sqrt(variance.coerceAtLeast(0.0))
                thresholdMap[y * dsWidth + x] = (mean * (1 + k * (stdDev / r - 1))).toFloat()
            }
        }

        // 4. Apply threshold with bilinear interpolation back to original resolution
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val outputPixels = IntArray(width)
        
        for (y in 0 until height) {
            source.getPixels(pixels, 0, width, 0, y, width, 1)
            val vY = (y.toFloat() / ds).coerceIn(0f, dsHeight - 1.001f)
            val yf = vY.toInt()
            val dy = vY - yf
            
            for (x in 0 until width) {
                val vX = (x.toFloat() / ds).coerceIn(0f, dsWidth - 1.001f)
                val xf = vX.toInt()
                val dx = vX - xf
                
                // Bilinear interpolation of threshold
                val t00 = thresholdMap[yf * dsWidth + xf]
                val t10 = thresholdMap[yf * dsWidth + (xf + 1)]
                val t01 = thresholdMap[(yf + 1) * dsWidth + xf]
                val t11 = thresholdMap[(yf + 1) * dsWidth + (xf + 1)]
                
                val threshold = (1 - dx) * (1 - dy) * t00 +
                              dx * (1 - dy) * t10 +
                              (1 - dx) * dy * t01 +
                              dx * dy * t11

                val p = pixels[x]
                val grayVal = (0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)).roundToInt()
                
                // Anti-aliased binarization
                val diff = grayVal - threshold
                val alpha = (diff / 10.0 + 1.0) * 127.5
                val finalVal = alpha.toInt().coerceIn(0, 255)
                outputPixels[x] = Color.rgb(finalVal, finalVal, finalVal)
            }
            result.setPixels(outputPixels, 0, width, 0, y, width, 1)
        }
        
        return result
    }

    private fun getIntegralSum(integral: LongArray, width: Int, x1: Int, y1: Int, x2: Int, y2: Int): Long {
        val a = if (y1 >= 0 && x1 >= 0) integral[y1 * width + x1] else 0
        val b = if (y1 >= 0) integral[y1 * width + x2] else 0
        val c = if (x1 >= 0) integral[y2 * width + x1] else 0
        val d = integral[y2 * width + x2]
        return d - b - c + a
    }

    /**
     * Professional text enhancement.
     * Uses Unsharp Masking + Contrast boost + Slight cleanup.
     * Retains grayscale (does NOT binarize) for "Enhance" feel.
     */
    fun textEnhancePro(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val gray = IntArray(pixels.size) { i ->
            val pixel = pixels[i]
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            (0.299 * r + 0.587 * g + 0.114 * b).roundToInt()
        }

        // 1. Dynamic Unsharp Mask
        val radius = (width / 400).coerceAtLeast(1)
        val blurred = UtilityFilters.gaussianBlur(gray, width, height, radius)
        
        // 2. Apply High-Pass add
        val sharpened = IntArray(gray.size) { i ->
            val original = gray[i]
            val mask = original - blurred[i]
            // Add high frequencies back with gain
            (original + mask * 1.5).roundToInt().coerceIn(0, 255)
        }

        // 3. Contrast Stretch (Normalize)
        val sampleCount = minOf(1000, sharpened.size)
        val step = sharpened.size / sampleCount
        val samples = IntArray(sampleCount) { i -> sharpened[i * step] }
        samples.sort()
        
        val p5 = samples[(sampleCount * 0.01).toInt().coerceAtLeast(0)]
        val p95 = samples[(sampleCount * 0.99).toInt().coerceAtMost(sampleCount - 1)]
        val range = (p95 - p5).coerceAtLeast(1)

        val output = IntArray(pixels.size) { i ->
            val valIn = sharpened[i]
            val stretched = ((valIn - p5) * 255f / range).roundToInt().coerceIn(0, 255)
            // Convert back to ARGB
            Color.rgb(stretched, stretched, stretched)
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(output, 0, width, 0, 0, width, height)
        return result
    }

    /**
     * Shadow removal using morphological background estimation.
     * Estimates background illumination and divides it out.
     */
    fun removeShadows(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // Extract luminance channel
        val luminance = IntArray(pixels.size) { i ->
            val pixel = pixels[i]
            (0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)).roundToInt()
        }

        // Estimate background using max filter (morphological dilation approximation)
        val kernelSize = (width / 20).coerceIn(15, 50)
        val background = UtilityFilters.morphologicalMax(luminance, width, height, kernelSize)

        // Divide original by background estimate to remove shadows
        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val bgVal = background[i].coerceAtLeast(1)
            val scale = 255f / bgVal

            // Scale each channel to remove shadow
            val r = (Color.red(pixel) * scale).roundToInt().coerceIn(0, 255)
            val g = (Color.green(pixel) * scale).roundToInt().coerceIn(0, 255)
            val b = (Color.blue(pixel) * scale).roundToInt().coerceIn(0, 255)

            output[i] = Color.rgb(r, g, b)
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(output, 0, width, 0, 0, width, height)
        return result
    }

    /**
     * Lighting normalization using local background subtraction.
     * Handles uneven lighting across the document.
     */
    fun normalizeLighting(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // Extract luminance
        val luminance = IntArray(pixels.size) { i ->
            val pixel = pixels[i]
            (0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)).roundToInt()
        }

        // Estimate local background using large-radius blur
        val radius = (width / 15).coerceIn(20, 80)
        val background = UtilityFilters.gaussianBlur(luminance, width, height, radius)

        // Calculate average background for normalization target
        val avgBg = background.average().toFloat().coerceAtLeast(1f)

        // Normalize: pixel * (avgBg / localBg)
        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val localBg = background[i].coerceAtLeast(1)
            val scale = (avgBg / localBg).coerceIn(0.5f, 2.0f)

            val r = (Color.red(pixel) * scale).roundToInt().coerceIn(0, 255)
            val g = (Color.green(pixel) * scale).roundToInt().coerceIn(0, 255)
            val b = (Color.blue(pixel) * scale).roundToInt().coerceIn(0, 255)

            output[i] = Color.rgb(r, g, b)
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(output, 0, width, 0, 0, width, height)
        return result
    }
}
