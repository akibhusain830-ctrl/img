package com.image2pdf.core

/**
 * Document size templates for professional PDF output.
 * Provides standard page sizes used worldwide.
 */
object PageTemplates {

    /**
     * Standard page sizes with dimensions in points (1 inch = 72 points)
     */
    enum class PageSize(
        val displayName: String,
        val widthPt: Int,
        val heightPt: Int,
        val description: String
    ) {
        // Standard Paper Sizes
        A4("A4", 595, 842, "210 × 297 mm"),
        A5("A5", 420, 595, "148 × 210 mm"),
        LETTER("US Letter", 612, 792, "8.5 × 11 in"),
        LEGAL("US Legal", 612, 1008, "8.5 × 14 in"),
        
        // Photo Sizes
        PHOTO_4X6("4×6 Photo", 288, 432, "4 × 6 in"),
        PHOTO_5X7("5×7 Photo", 360, 504, "5 × 7 in"),
        
        // ID & Card Sizes
        ID_CARD("ID Card", 243, 153, "85.6 × 53.98 mm (Credit card)"),
        BUSINESS_CARD("Business Card", 252, 144, "3.5 × 2 in"),
        PASSPORT_PHOTO("Passport Photo", 127, 169, "35 × 45 mm"),
        
        // Custom - Uses original image dimensions
        ORIGINAL("Original Size", 0, 0, "Keep original dimensions");
        
        /**
         * Get width in pixels at given DPI
         */
        fun getWidthPx(dpi: Int): Int = if (widthPt == 0) 0 else (widthPt * dpi / 72)
        
        /**
         * Get height in pixels at given DPI
         */
        fun getHeightPx(dpi: Int): Int = if (heightPt == 0) 0 else (heightPt * dpi / 72)
        
        /**
         * Get aspect ratio (width/height)
         */
        fun getAspectRatio(): Float = if (heightPt == 0) 1f else widthPt.toFloat() / heightPt
    }

    /**
     * Page orientation options
     */
    enum class Orientation(val displayName: String) {
        PORTRAIT("Portrait"),
        LANDSCAPE("Landscape"),
        AUTO("Auto (Based on image)")
    }

    /**
     * Margin presets in points
     */
    enum class Margins(val displayName: String, val marginPt: Int) {
        NONE("No Margins", 0),
        NARROW("Narrow", 36),       // 0.5 inch
        NORMAL("Normal", 72),        // 1 inch
        WIDE("Wide", 108)            // 1.5 inch
    }

    /**
     * Calculate the target dimensions for an image based on page size and orientation
     */
    fun calculateTargetDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        pageSize: PageSize,
        orientation: Orientation,
        dpi: Int = 300
    ): Pair<Int, Int> {
        // For original size, return source dimensions
        if (pageSize == PageSize.ORIGINAL) {
            return Pair(sourceWidth, sourceHeight)
        }

        // Determine effective orientation
        val effectiveOrientation = when (orientation) {
            Orientation.AUTO -> if (sourceWidth > sourceHeight) Orientation.LANDSCAPE else Orientation.PORTRAIT
            else -> orientation
        }

        // Get page dimensions in pixels
        var pageWidthPx = pageSize.getWidthPx(dpi)
        var pageHeightPx = pageSize.getHeightPx(dpi)

        // Swap for landscape
        if (effectiveOrientation == Orientation.LANDSCAPE) {
            val temp = pageWidthPx
            pageWidthPx = pageHeightPx
            pageHeightPx = temp
        }

        // Scale image to fit within page while maintaining aspect ratio
        val sourceRatio = sourceWidth.toFloat() / sourceHeight
        val pageRatio = pageWidthPx.toFloat() / pageHeightPx

        return if (sourceRatio > pageRatio) {
            // Image is wider - fit to width
            val height = (pageWidthPx / sourceRatio).toInt()
            Pair(pageWidthPx, height)
        } else {
            // Image is taller - fit to height
            val width = (pageHeightPx * sourceRatio).toInt()
            Pair(width, pageHeightPx)
        }
    }

    /**
     * Get all paper sizes for display in UI
     */
    fun getPaperSizes(): List<PageSize> = listOf(
        PageSize.A4,
        PageSize.LETTER,
        PageSize.A5,
        PageSize.LEGAL
    )

    /**
     * Get all photo sizes for display in UI
     */
    fun getPhotoSizes(): List<PageSize> = listOf(
        PageSize.PHOTO_4X6,
        PageSize.PHOTO_5X7,
        PageSize.PASSPORT_PHOTO
    )

    /**
     * Get all card sizes for display in UI
     */
    fun getCardSizes(): List<PageSize> = listOf(
        PageSize.ID_CARD,
        PageSize.BUSINESS_CARD
    )
}
