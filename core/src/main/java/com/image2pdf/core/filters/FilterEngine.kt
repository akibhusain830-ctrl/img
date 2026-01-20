package com.image2pdf.core.filters

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlin.math.roundToInt

/**
 * Core filter engine - main entry point for applying filters.
 * Delegates to specialized filter implementations.
 */
object FilterEngine {

    /**
     * Filter types available for image processing.
     */
    enum class FilterType(val displayName: String) {
        ORIGINAL("Original"),
        DOCS("Docs"),           // Adaptive threshold for documents
        IMAGE("Image"),         // Light saturation + sharpening
        SUPER("Super"),         // Strong sharpening + contrast
        ENHANCE("Enhance"),     // Brightness + saturation
        ENHANCE2("Enhance2"),   // Stronger enhancement
        BLACK_WHITE("B&W"),     // Adaptive Sauvola
        BW2("B&W2"),            // Higher contrast B&W
        GRAYSCALE("Gray"),      // Standard grayscale
        INVERT("Invert")        // Color inversion
    }

    /**
     * Applies a filter to a bitmap with intensity control.
     * @param source Source bitmap
     * @param filterType Type of filter to apply
     * @param intensity Blend factor (0.0 = original, 1.0 = full filter)
     * Returns a new bitmap (original is not modified).
     */
    fun applyFilter(source: Bitmap, filterType: FilterType, intensity: Float = 1.0f): Bitmap {
        // If original or zero intensity, just copy
        if (filterType == FilterType.ORIGINAL || intensity <= 0f) {
            return source.copy(source.config ?: Bitmap.Config.ARGB_8888, false)
        }
        
        // Apply the full filter
        val filtered = when (filterType) {
            FilterType.ORIGINAL -> source.copy(source.config ?: Bitmap.Config.ARGB_8888, false)
            FilterType.DOCS -> DocumentFilters.applyDocsFilterPro(source)
            FilterType.IMAGE -> EnhancementFilters.applyImageFilter(source)
            FilterType.SUPER -> EnhancementFilters.applySuperFilter(source)
            FilterType.ENHANCE -> EnhancementFilters.applyEnhanceFilter(source)
            FilterType.ENHANCE2 -> EnhancementFilters.applyEnhance2Filter(source)
            FilterType.BLACK_WHITE -> DocumentFilters.adaptiveBlackWhite(source)
            FilterType.BW2 -> ColorFilters.applyBW2Filter(source)
            FilterType.GRAYSCALE -> ColorFilters.toGrayscale(source)
            FilterType.INVERT -> ColorFilters.applyInvertFilter(source)
        }
        
        // If full intensity, return filtered directly
        if (intensity >= 1f) {
            return filtered
        }
        
        // Blend original with filtered based on intensity
        return blendBitmaps(source, filtered, intensity)
    }
    
    /**
     * Blends two bitmaps together.
     * result = original * (1 - alpha) + filtered * alpha
     */
    internal fun blendBitmaps(original: Bitmap, filtered: Bitmap, alpha: Float): Bitmap {
        val width = original.width
        val height = original.height
        // Use RGB_565 if original is 565 to save memory
        val config = if (original.config == Bitmap.Config.RGB_565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        val result = Bitmap.createBitmap(width, height, config)
        
        val origRow = IntArray(width)
        val filtRow = IntArray(width)
        val outRow = IntArray(width)
        
        val invAlpha = 1f - alpha
        
        for (y in 0 until height) {
            original.getPixels(origRow, 0, width, 0, y, width, 1)
            filtered.getPixels(filtRow, 0, width, 0, y, width, 1)
            
            for (x in 0 until width) {
                val oP = origRow[x]
                val fP = filtRow[x]
                
                // Extract channels and blend
                val r = (Color.red(oP) * invAlpha + Color.red(fP) * alpha).roundToInt().coerceIn(0, 255)
                val g = (Color.green(oP) * invAlpha + Color.green(fP) * alpha).roundToInt().coerceIn(0, 255)
                val b = (Color.blue(oP) * invAlpha + Color.blue(fP) * alpha).roundToInt().coerceIn(0, 255)
                
                outRow[x] = Color.rgb(r, g, b)
            }
            result.setPixels(outRow, 0, width, 0, y, width, 1)
        }
        
        filtered.recycle() // Clean up intermediate
        return result
    }
}
