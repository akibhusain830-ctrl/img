package com.image2pdf.core

import android.graphics.Bitmap
import com.image2pdf.core.filters.FilterEngine
import com.image2pdf.core.filters.ColorFilters
import com.image2pdf.core.filters.DocumentFilters
import com.image2pdf.core.filters.EnhancementFilters
import com.image2pdf.core.filters.UtilityFilters

/**
 * Backward-compatible facade for image filters.
 * Delegates to the new modular filter system in com.image2pdf.core.filters.
 * 
 * @deprecated Use FilterEngine, ColorFilters, DocumentFilters, EnhancementFilters, 
 *             or UtilityFilters directly for new code.
 */
object ImageFilters {

    /**
     * Filter types - delegates to FilterEngine.FilterType
     */
    enum class FilterType(val displayName: String) {
        ORIGINAL("Original"),
        DOCS("Docs"),
        IMAGE("Image"),
        SUPER("Super"),
        ENHANCE("Enhance"),
        ENHANCE2("Magic"),
        BLACK_WHITE("B&W"),
        BW2("B&W2"),
        GRAYSCALE("Gray"),
        INVERT("Invert");
        
        fun toNew(): FilterEngine.FilterType = when (this) {
            ORIGINAL -> FilterEngine.FilterType.ORIGINAL
            DOCS -> FilterEngine.FilterType.DOCS
            IMAGE -> FilterEngine.FilterType.IMAGE
            SUPER -> FilterEngine.FilterType.SUPER
            ENHANCE -> FilterEngine.FilterType.ENHANCE
            ENHANCE2 -> FilterEngine.FilterType.ENHANCE2
            BLACK_WHITE -> FilterEngine.FilterType.BLACK_WHITE
            BW2 -> FilterEngine.FilterType.BW2
            GRAYSCALE -> FilterEngine.FilterType.GRAYSCALE
            INVERT -> FilterEngine.FilterType.INVERT
        }
    }

    /**
     * Applies a filter to a bitmap with intensity control.
     * Delegates to FilterEngine.applyFilter()
     */
    fun applyFilter(source: Bitmap, filterType: FilterType, intensity: Float = 1.0f): Bitmap {
        return FilterEngine.applyFilter(source, filterType.toNew(), intensity)
    }

    /**
     * Basic sharpening - delegates to UtilityFilters
     */
    fun sharpen(source: Bitmap, amount: Float = 1.5f): Bitmap {
        return UtilityFilters.sharpen(source, amount)
    }

    /**
     * Removes noise using median filter - delegates to UtilityFilters
     */
    fun despeckle(source: Bitmap): Bitmap {
        return UtilityFilters.despeckle(source)
    }
}
