package com.image2pdf.core.filters

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Color manipulation filters: grayscale, invert, B&W variants.
 */
object ColorFilters {

    /**
     * Converts to grayscale using luminosity method.
     */
    fun toGrayscale(source: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, source.config ?: Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint()

        val colorMatrix = ColorMatrix().apply {
            setSaturation(0f)
        }

        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(source, 0f, 0f, paint)

        return output
    }

    /**
     * INVERT filter: Inverts all colors using GPU-accelerated ColorMatrix.
     */
    fun applyInvertFilter(source: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, source.config ?: Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint()

        // GPU-accelerated inversion using ColorMatrix
        val colorMatrix = ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        ))

        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return output
    }

    /**
     * BW2 filter: High contrast black and white.
     * Creates dramatic B&W with strong separation.
     */
    fun applyBW2Filter(source: Bitmap): Bitmap {
        val gray = toGrayscale(source)
        // Increased from 1.35 to 1.6 for dramatic B&W effect
        return applySCurveContrast(gray, 1.6f)
    }

    /**
     * S-curve contrast that preserves midtones better than linear contrast.
     * Better for text as it doesn't clip thin strokes.
     */
    internal fun applySCurveContrast(source: Bitmap, strength: Float): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        // Build S-curve lookup table
        val lut = IntArray(256) { i ->
            val x = i / 255f
            // S-curve using sigmoid-like function
            val curved = if (x < 0.5f) {
                0.5f * (2f * x).pow(strength)
            } else {
                1f - 0.5f * (2f * (1f - x)).pow(strength)
            }
            (curved * 255f).roundToInt().coerceIn(0, 255)
        }

        val output = IntArray(pixels.size) { i ->
            val pixel = pixels[i]
            Color.rgb(
                lut[Color.red(pixel)],
                lut[Color.green(pixel)],
                lut[Color.blue(pixel)]
            )
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(output, 0, width, 0, 0, width, height)
        return result
    }

    /**
     * Applies saturation boost using ColorMatrix.
     */
    internal fun applySaturationBoost(source: Bitmap, saturation: Float): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, source.config ?: Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint()

        val colorMatrix = ColorMatrix()
        colorMatrix.setSaturation(saturation)

        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(source, 0f, 0f, paint)

        return output
    }

    /**
     * Applies contrast boost using ColorMatrix.
     */
    internal fun applyContrastBoost(source: Bitmap, contrast: Float): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, source.config ?: Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint()

        val scale = contrast
        val translate = (-0.5f * scale + 0.5f) * 255f

        val colorMatrix = ColorMatrix(floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))

        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(source, 0f, 0f, paint)

        return output
    }

    /**
     * Applies brightness adjustment.
     */
    internal fun applyBrightnessAdjust(source: Bitmap, brightness: Float): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, source.config ?: Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint()

        val translate = (brightness - 1f) * 255f

        val colorMatrix = ColorMatrix(floatArrayOf(
            1f, 0f, 0f, 0f, translate,
            0f, 1f, 0f, 0f, translate,
            0f, 0f, 1f, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        ))

        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(source, 0f, 0f, paint)

        return output
    }
}
