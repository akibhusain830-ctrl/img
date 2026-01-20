package com.image2pdf.core.filters

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Utility functions for image processing: blur, sharpen, morphological operations.
 */
object UtilityFilters {

    /**
     * Optimized box blur using separable convolution.
     * Uses running sum for O(n × r) instead of O(n × r²).
     * Two passes: horizontal then vertical.
     */
    fun gaussianBlur(gray: IntArray, width: Int, height: Int, radius: Int): IntArray {
        if (radius < 1) return gray.clone()
        
        // Separable box blur: horizontal pass then vertical pass
        val temp = IntArray(gray.size)
        val result = IntArray(gray.size)
        
        // Pass 1: Horizontal blur with running sum
        for (y in 0 until height) {
            val rowStart = y * width
            var sum = 0
            var count = 0
            
            // Initialize window for first pixel
            for (x in 0..minOf(radius, width - 1)) {
                sum += gray[rowStart + x]
                count++
            }
            temp[rowStart] = sum / count
            
            // Slide window across row
            for (x in 1 until width) {
                // Remove leftmost pixel if it's outside window
                val leftX = x - radius - 1
                if (leftX >= 0) {
                    sum -= gray[rowStart + leftX]
                    count--
                }
                // Add rightmost pixel if it's inside bounds
                val rightX = x + radius
                if (rightX < width) {
                    sum += gray[rowStart + rightX]
                    count++
                }
                temp[rowStart + x] = sum / count
            }
        }
        
        // Pass 2: Vertical blur with running sum
        for (x in 0 until width) {
            var sum = 0
            var count = 0
            
            // Initialize window for first pixel
            for (y in 0..minOf(radius, height - 1)) {
                sum += temp[y * width + x]
                count++
            }
            result[x] = sum / count
            
            // Slide window down column
            for (y in 1 until height) {
                // Remove topmost pixel if it's outside window
                val topY = y - radius - 1
                if (topY >= 0) {
                    sum -= temp[topY * width + x]
                    count--
                }
                // Add bottommost pixel if it's inside bounds
                val bottomY = y + radius
                if (bottomY < height) {
                    sum += temp[bottomY * width + x]
                    count++
                }
                result[y * width + x] = sum / count
            }
        }
        
        return result
    }

    /**
     * Morphological max filter (dilation) for background estimation.
     * Uses separable implementation for efficiency.
     */
    fun morphologicalMax(gray: IntArray, width: Int, height: Int, kernelSize: Int): IntArray {
        val halfK = kernelSize / 2
        val temp = IntArray(gray.size)
        val result = IntArray(gray.size)

        // Horizontal pass
        for (y in 0 until height) {
            for (x in 0 until width) {
                var maxVal = 0
                for (kx in -halfK..halfK) {
                    val nx = (x + kx).coerceIn(0, width - 1)
                    maxVal = maxOf(maxVal, gray[y * width + nx])
                }
                temp[y * width + x] = maxVal
            }
        }

        // Vertical pass
        for (y in 0 until height) {
            for (x in 0 until width) {
                var maxVal = 0
                for (ky in -halfK..halfK) {
                    val ny = (y + ky).coerceIn(0, height - 1)
                    maxVal = maxOf(maxVal, temp[ny * width + x])
                }
                result[y * width + x] = maxVal
            }
        }

        return result
    }

    /**
     * Edge-aware sharpening that preserves text clarity.
     * Uses unsharp masking with edge detection to avoid over-sharpening text edges.
     */
    fun edgeAwareSharpen(source: Bitmap, amount: Float): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // Extract luminance for edge detection
        val luminance = IntArray(pixels.size) { i ->
            val pixel = pixels[i]
            (0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel)).roundToInt()
        }

        // Compute gradient magnitude for edge detection
        val edgeStrength = FloatArray(pixels.size)
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val idx = y * width + x
                // Sobel-like gradient
                val gx = luminance[idx + 1] - luminance[idx - 1]
                val gy = luminance[idx + width] - luminance[idx - width]
                edgeStrength[idx] = sqrt((gx * gx + gy * gy).toFloat()) / 360f // Normalize to 0-1 range
            }
        }

        val output = pixels.clone()
        
        // Apply adaptive sharpening: less on edges (text), more on flat areas
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val idx = y * width + x
                val pixel = pixels[idx]
                
                // Reduce sharpening on strong edges (text) to prevent pixelation
                val edgeFactor = (1f - edgeStrength[idx].coerceIn(0f, 1f))
                val adaptiveAmount = amount * (0.3f + 0.7f * edgeFactor) // 30% min sharpening on edges
                
                // Simple unsharp mask: original + amount * (original - blurred)
                val neighbors = intArrayOf(
                    pixels[idx - width - 1], pixels[idx - width], pixels[idx - width + 1],
                    pixels[idx - 1], pixel, pixels[idx + 1],
                    pixels[idx + width - 1], pixels[idx + width], pixels[idx + width + 1]
                )
                
                // Calculate local average (blur)
                var avgR = 0f; var avgG = 0f; var avgB = 0f
                for (n in neighbors) {
                    avgR += Color.red(n)
                    avgG += Color.green(n)
                    avgB += Color.blue(n)
                }
                avgR /= 9f; avgG /= 9f; avgB /= 9f
                
                // Unsharp mask
                val origR = Color.red(pixel)
                val origG = Color.green(pixel)
                val origB = Color.blue(pixel)
                
                val newR = (origR + adaptiveAmount * (origR - avgR)).roundToInt().coerceIn(0, 255)
                val newG = (origG + adaptiveAmount * (origG - avgG)).roundToInt().coerceIn(0, 255)
                val newB = (origB + adaptiveAmount * (origB - avgB)).roundToInt().coerceIn(0, 255)
                
                output[idx] = Color.rgb(newR, newG, newB)
            }
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(output, 0, width, 0, 0, width, height)
        return result
    }

    /**
     * Applies basic sharpening to an image.
     */
    fun sharpen(source: Bitmap, amount: Float = 1.5f): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val kernel = floatArrayOf(
            0f, -amount, 0f,
            -amount, 1f + 4f * amount, -amount,
            0f, -amount, 0f
        )

        // Copy original pixels to output (preserves edges)
        val output = pixels.clone()

        // Apply sharpening kernel to interior pixels only
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                var r = 0f
                var g = 0f
                var b = 0f
                var ki = 0

                for (ky in -1..1) {
                    for (kx in -1..1) {
                        val pixel = pixels[(y + ky) * width + (x + kx)]
                        r += Color.red(pixel) * kernel[ki]
                        g += Color.green(pixel) * kernel[ki]
                        b += Color.blue(pixel) * kernel[ki]
                        ki++
                    }
                }

                output[y * width + x] = Color.rgb(
                    r.roundToInt().coerceIn(0, 255),
                    g.roundToInt().coerceIn(0, 255),
                    b.roundToInt().coerceIn(0, 255)
                )
            }
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(output, 0, width, 0, 0, width, height)
        return result
    }

    /**
     * Removes noise using median filter.
     */
    fun despeckle(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // Copy original pixels to output (preserves edges)
        val output = pixels.clone()
        val neighborhood = IntArray(9)

        // Apply median filter to interior pixels only
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                var ni = 0
                for (ky in -1..1) {
                    for (kx in -1..1) {
                        neighborhood[ni++] = pixels[(y + ky) * width + (x + kx)]
                    }
                }
                neighborhood.sort()
                output[y * width + x] = neighborhood[4]
            }
        }

        val result = Bitmap.createBitmap(width, height, source.config ?: Bitmap.Config.ARGB_8888)
        result.setPixels(output, 0, width, 0, 0, width, height)
        return result
    }

    /**
     * Calculates optimal threshold using Otsu's method.
     */
    fun otsuThreshold(gray: IntArray): Int {
        val histogram = IntArray(256)
        for (value in gray) {
            histogram[value.coerceIn(0, 255)]++
        }

        val total = gray.size
        var sumB = 0
        var wB = 0
        var maximum = 0.0
        var sum1 = 0
        var threshold = 0

        for (i in 0 until 256) {
            sum1 += i * histogram[i]
        }

        for (i in 0 until 256) {
            wB += histogram[i]
            if (wB == 0) continue

            val wF = total - wB
            if (wF == 0) break

            sumB += i * histogram[i]

            val mB = sumB.toDouble() / wB
            val mF = (sum1 - sumB).toDouble() / wF

            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)

            if (between > maximum) {
                maximum = between
                threshold = i
            }
        }

        return threshold
    }
}
