package com.image2pdf.core.filters

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Enhancement filters: auto-enhance, image, super, enhance, enhance2.
 */
object EnhancementFilters {

    /**
     * IMAGE filter: Brightens and adds contrast for clearer images.
     * Visible effect on both documents and photos.
     */
    fun applyImageFilter(source: Bitmap): Bitmap {
        // First brighten the image significantly
        val brightened = ColorFilters.applyBrightnessAdjust(source, 1.20f)
        // Then add contrast to make text/details pop
        val contrasted = ColorFilters.applyContrastBoost(brightened, 1.25f)
        // Light saturation for color images
        return ColorFilters.applySaturationBoost(contrasted, 1.25f)
    }

    /**
     * SUPER filter: Maximum contrast + brightness for sharpest look.
     * Creates dramatically clearer images.
     */
    fun applySuperFilter(source: Bitmap): Bitmap {
        // Strong brightness boost
        val brightened = ColorFilters.applyBrightnessAdjust(source, 1.30f) // Lowered from 1.35
        // Maximum contrast for punchy look
        val contrasted = ColorFilters.applyContrastBoost(brightened, 1.5f) // Lowered from 1.6
        // Then sharpen for crisp text
        return UtilityFilters.edgeAwareSharpen(contrasted, 1.0f) // Lowered sharpen
    }

    /**
     * ENHANCE filter: Brightens dark areas and whitens paper.
     * Similar to Docs but less aggressive.
     */
    fun applyEnhanceFilter(source: Bitmap): Bitmap {
        // Moderate brightness to lift dark areas without washing out
        val brightened = ColorFilters.applyBrightnessAdjust(source, 1.1f) 
        // Balanced contrast boost
        val contrasted = ColorFilters.applyContrastBoost(brightened, 1.2f) 
        // Good saturation boost for colorful areas
        return ColorFilters.applySaturationBoost(contrasted, 1.3f) 
    }

    /**
     * ENHANCE2 filter: Stronger enhancement (CLAHE-like).
     */
    fun applyEnhance2Filter(source: Bitmap): Bitmap {
        return autoEnhancePro(source)
    }

    /**
     * Professional auto-enhance using histogram equalization + CLAHE-like processing.
     * Matches quality of top scanning apps.
     */
    private fun autoEnhancePro(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // Step 1: Convert to LAB-like color space for better enhancement
        val luminance = IntArray(pixels.size)
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            luminance[i] = (0.299 * r + 0.587 * g + 0.114 * b).roundToInt()
        }

        // Step 2: Apply CLAHE (Contrast Limited Adaptive Histogram Equalization)
        val enhanced = claheEnhance(luminance, width, height)

        // Step 3: Reconstruct color image with enhanced luminance
        val output = IntArray(pixels.size)
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)

            val originalL = luminance[i].coerceAtLeast(1)
            val newL = enhanced[i]
            val ratio = newL.toFloat() / originalL

            // Apply luminance change while preserving color
            val newR = (r * ratio).roundToInt().coerceIn(0, 255)
            val newG = (g * ratio).roundToInt().coerceIn(0, 255)
            val newB = (b * ratio).roundToInt().coerceIn(0, 255)

            output[i] = Color.rgb(newR, newG, newB)
        }

        // Step 4: Slight saturation boost for vivid colors
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(output, 0, width, 0, 0, width, height)
        return ColorFilters.applySaturationBoost(result, 1.15f)
    }

    /**
     * TRUE CLAHE (Contrast Limited Adaptive Histogram Equalization).
     * Industry-standard algorithm matching OpenCV/CamScanner quality.
     * Uses 8x8 tiles with clip limit 4 and bilinear interpolation.
     */
    private fun claheEnhance(luminance: IntArray, width: Int, height: Int): IntArray {
        // CLAHE parameters (optimized for document images)
        val tilesX = 8
        val tilesY = 8
        val clipLimit = 4.0  // Standard clip limit for documents
        
        val tileWidth = width / tilesX
        val tileHeight = height / tilesY
        
        // Compute histogram and LUT for each tile
        val tileLUTs = Array(tilesY) { Array(tilesX) { IntArray(256) } }
        
        for (ty in 0 until tilesY) {
            for (tx in 0 until tilesX) {
                val startX = tx * tileWidth
                val startY = ty * tileHeight
                val endX = if (tx == tilesX - 1) width else (tx + 1) * tileWidth
                val endY = if (ty == tilesY - 1) height else (ty + 1) * tileHeight
                
                // Build histogram for this tile
                val histogram = IntArray(256)
                var tilePixelCount = 0
                for (y in startY until endY) {
                    for (x in startX until endX) {
                        val idx = y * width + x
                        histogram[luminance[idx].coerceIn(0, 255)]++
                        tilePixelCount++
                    }
                }
                
                // Apply clip limiting
                val clipThreshold = (clipLimit * tilePixelCount / 256).toInt().coerceAtLeast(1)
                var excess = 0
                for (i in 0 until 256) {
                    if (histogram[i] > clipThreshold) {
                        excess += histogram[i] - clipThreshold
                        histogram[i] = clipThreshold
                    }
                }
                
                // Redistribute excess uniformly
                val redistribution = excess / 256
                val residual = excess % 256
                for (i in 0 until 256) {
                    histogram[i] += redistribution
                    if (i < residual) histogram[i]++
                }
                
                // Build CDF and LUT
                val cdf = IntArray(256)
                cdf[0] = histogram[0]
                for (i in 1 until 256) {
                    cdf[i] = cdf[i - 1] + histogram[i]
                }
                
                val cdfMin = cdf.firstOrNull { it > 0 } ?: 1
                val scale = 255.0 / (tilePixelCount - cdfMin).coerceAtLeast(1)
                
                for (i in 0 until 256) {
                    tileLUTs[ty][tx][i] = ((cdf[i] - cdfMin) * scale).roundToInt().coerceIn(0, 255)
                }
            }
        }
        
        // Apply CLAHE with bilinear interpolation between tiles
        val result = IntArray(luminance.size)
        
        for (y in 0 until height) {
            for (x in 0 until width) {
                val idx = y * width + x
                val pixelVal = luminance[idx].coerceIn(0, 255)
                
                // Find the tile this pixel belongs to
                val tileX = (x / tileWidth).coerceIn(0, tilesX - 1)
                val tileY = (y / tileHeight).coerceIn(0, tilesY - 1)
                
                // Calculate position within tile (0-1)
                val tileCenterX = tileX * tileWidth + tileWidth / 2
                val tileCenterY = tileY * tileHeight + tileHeight / 2
                
                // Determine neighboring tiles for interpolation
                val tx1 = if (x < tileCenterX) (tileX - 1).coerceAtLeast(0) else tileX
                val tx2 = (tx1 + 1).coerceAtMost(tilesX - 1)
                val ty1 = if (y < tileCenterY) (tileY - 1).coerceAtLeast(0) else tileY
                val ty2 = (ty1 + 1).coerceAtMost(tilesY - 1)
                
                // Calculate interpolation weights
                val centerX1 = tx1 * tileWidth + tileWidth / 2
                val centerX2 = tx2 * tileWidth + tileWidth / 2
                val centerY1 = ty1 * tileHeight + tileHeight / 2
                val centerY2 = ty2 * tileHeight + tileHeight / 2
                
                val fx = if (centerX2 != centerX1) (x - centerX1).toFloat() / (centerX2 - centerX1) else 0f
                val fy = if (centerY2 != centerY1) (y - centerY1).toFloat() / (centerY2 - centerY1) else 0f
                
                val fxClamped = fx.coerceIn(0f, 1f)
                val fyClamped = fy.coerceIn(0f, 1f)
                
                // Bilinear interpolation of 4 neighboring tile LUTs
                val val11 = tileLUTs[ty1][tx1][pixelVal]
                val val12 = tileLUTs[ty1][tx2][pixelVal]
                val val21 = tileLUTs[ty2][tx1][pixelVal]
                val val22 = tileLUTs[ty2][tx2][pixelVal]
                
                val top = val11 + (val12 - val11) * fxClamped
                val bottom = val21 + (val22 - val21) * fxClamped
                val interpolated = top + (bottom - top) * fyClamped
                
                result[idx] = interpolated.roundToInt().coerceIn(0, 255)
            }
        }
        
        return result
    }

    /**
     * Magic Color: Auto white balance + vibrant color enhancement.
     * Premium filter for colorful documents and photos.
     */
    fun magicColor(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // Calculate channel averages for white balance
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L

        for (pixel in pixels) {
            rSum += Color.red(pixel)
            gSum += Color.green(pixel)
            bSum += Color.blue(pixel)
        }

        val rAvg = rSum.toFloat() / pixels.size
        val gAvg = gSum.toFloat() / pixels.size
        val bAvg = bSum.toFloat() / pixels.size

        // Calculate gray world correction
        val gray = (rAvg + gAvg + bAvg) / 3
        val rScale = gray / rAvg.coerceAtLeast(1f)
        val gScale = gray / gAvg.coerceAtLeast(1f)
        val bScale = gray / bAvg.coerceAtLeast(1f)

        // Apply white balance and gamma correction
        val gamma = 0.95f
        val output = IntArray(pixels.size)

        for (i in pixels.indices) {
            val pixel = pixels[i]
            var r = (Color.red(pixel) * rScale).roundToInt()
            var g = (Color.green(pixel) * gScale).roundToInt()
            var b = (Color.blue(pixel) * bScale).roundToInt()

            // Gamma correction for brightness
            r = (255 * (r / 255f).pow(gamma)).roundToInt()
            g = (255 * (g / 255f).pow(gamma)).roundToInt()
            b = (255 * (b / 255f).pow(gamma)).roundToInt()

            output[i] = Color.rgb(
                r.coerceIn(0, 255),
                g.coerceIn(0, 255),
                b.coerceIn(0, 255)
            )
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(output, 0, width, 0, 0, width, height)

        // Apply slight saturation boost
        return ColorFilters.applySaturationBoost(result, 1.2f)
    }
}
