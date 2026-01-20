package com.image2pdf.app.data

import android.graphics.Bitmap
import com.image2pdf.core.ImageFilters

/**
 * Represents a single page in the document being created.
 */
data class DocumentPage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val imagePath: String,
    val originalImagePath: String = imagePath,
    val rotation: Int = 0,
    val filter: ImageFilters.FilterType = ImageFilters.FilterType.ORIGINAL,
    val filterIntensity: Float = 1.0f, // 0.0 = original, 1.0 = full filter
    val cropRect: FloatArray? = null, // 4 floats: left, top, right, bottom (0-1 normalized)
    val isProcessed: Boolean = false
) {
    // Use structural equality for all fields except cropRect (FloatArray needs special handling)
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as DocumentPage
        if (id != other.id) return false
        if (imagePath != other.imagePath) return false
        if (originalImagePath != other.originalImagePath) return false
        if (rotation != other.rotation) return false
        if (filter != other.filter) return false
        if (filterIntensity != other.filterIntensity) return false
        if (cropRect != null) {
            if (other.cropRect == null) return false
            if (!cropRect.contentEquals(other.cropRect)) return false
        } else if (other.cropRect != null) return false
        if (isProcessed != other.isProcessed) return false
        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + imagePath.hashCode()
        result = 31 * result + originalImagePath.hashCode()
        result = 31 * result + rotation
        result = 31 * result + filter.hashCode()
        result = 31 * result + filterIntensity.hashCode()
        result = 31 * result + (cropRect?.contentHashCode() ?: 0)
        result = 31 * result + isProcessed.hashCode()
        return result
    }
}

/**
 * Represents the current state of the document being edited.
 */
data class DocumentState(
    val pages: List<DocumentPage> = emptyList(),
    val selectedPageIndex: Int = 0,
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val exportedFilePath: String? = null
) {
    val selectedPage: DocumentPage?
        get() = pages.getOrNull(selectedPageIndex)

    val pageCount: Int
        get() = pages.size

    val hasPages: Boolean
        get() = pages.isNotEmpty()
}

/**
 * Export settings chosen by user.
 */
data class ExportSettings(
    val filename: String = "Scan_" + java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.getDefault()).format(java.util.Date()),
    val quality: ExportQuality = ExportQuality.MEDIUM,
    val addWatermark: Boolean = false,
    val pageSize: com.image2pdf.core.PdfGenerator.PageSize = com.image2pdf.core.PdfGenerator.PageSize.ORIGINAL,
    val orientation: com.image2pdf.core.PdfGenerator.Orientation = com.image2pdf.core.PdfGenerator.Orientation.PORTRAIT,
    val addMargins: Boolean = false,
    val password: String? = null
)

enum class ExportQuality(val displayName: String, val jpegQuality: Int) {
    LOW("Small", 50),
    MEDIUM("Medium", 75),
    HIGH("High", 90)
}
