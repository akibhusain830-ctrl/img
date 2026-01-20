package com.image2pdf.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Generates PDF documents from processed images.
 * Supports multiple pages, compression, and watermarking.
 * Streaming write to minimize memory usage.
 */
class PdfGenerator(private val context: Context) {

    companion object {
        // Standard page sizes in points (72 points = 1 inch)
        const val A4_WIDTH_POINTS = 595
        const val A4_HEIGHT_POINTS = 842
        const val A5_WIDTH_POINTS = 420
        const val A5_HEIGHT_POINTS = 595
        const val LETTER_WIDTH_POINTS = 612
        const val LETTER_HEIGHT_POINTS = 792
        const val LEGAL_WIDTH_POINTS = 612
        const val LEGAL_HEIGHT_POINTS = 1008
        const val PHOTO_4X6_WIDTH_POINTS = 288
        const val PHOTO_4X6_HEIGHT_POINTS = 432
        const val ID_CARD_WIDTH_POINTS = 243
        const val ID_CARD_HEIGHT_POINTS = 153

        // Default DPI for rendering
        const val DEFAULT_DPI = 72

    }

    /**
     * Page size options with display names.
     */
    enum class PageSize(val widthPoints: Int, val heightPoints: Int, val displayName: String) {
        A4(A4_WIDTH_POINTS, A4_HEIGHT_POINTS, "A4 (210×297mm)"),
        A5(A5_WIDTH_POINTS, A5_HEIGHT_POINTS, "A5 (148×210mm)"),
        LETTER(LETTER_WIDTH_POINTS, LETTER_HEIGHT_POINTS, "US Letter (8.5×11in)"),
        LEGAL(LEGAL_WIDTH_POINTS, LEGAL_HEIGHT_POINTS, "US Legal (8.5×14in)"),
        PHOTO_4X6(PHOTO_4X6_WIDTH_POINTS, PHOTO_4X6_HEIGHT_POINTS, "Photo 4×6"),
        ID_CARD(ID_CARD_WIDTH_POINTS, ID_CARD_HEIGHT_POINTS, "ID Card"),
        ORIGINAL(0, 0, "Original Size")
    }

    /**
     * Page orientation.
     */
    enum class Orientation {
        PORTRAIT,
        LANDSCAPE,
        AUTO
    }

    /**
     * Represents a page to be included in the PDF.
     */
    data class PageData(
        val imagePath: String,
        val rotation: Int = 0
    )

    /**
     * Result of PDF generation.
     */
    sealed class GenerationResult {
        data class Success(val file: File, val pageCount: Int, val sizeBytes: Long) : GenerationResult()
        data class Error(val message: String) : GenerationResult()
    }

    /**
     * Generates a PDF from a list of page images.
     * 
     * @param pages List of page data
     * @param outputFile Output PDF file
     * @param pageSize Page size to use
     * @param orientation Page orientation
     * @param addMargins Whether to add white margins (padding)
     * @param quality Compression quality
     * @param addWatermark Whether to add watermark
     * @param onProgress Progress callback (0.0 to 1.0)
     */
    suspend fun generatePdf(
        pages: List<PageData>,
        outputFile: File,
        pageSize: PageSize = PageSize.A4,
        orientation: Orientation = Orientation.PORTRAIT,
        addMargins: Boolean = false,
        quality: CompressionEngine.Quality = CompressionEngine.Quality.MEDIUM,
        addWatermark: Boolean = false,
        onProgress: (Float) -> Unit = {}
    ): GenerationResult = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) {
            return@withContext GenerationResult.Error("No pages to generate")
        }

        val document = PdfDocument()

        try {
            pages.forEachIndexed { index, pageData ->
                // Load and process image
                val bitmap = loadAndProcessImage(pageData, pageSize, quality)
                    ?: return@withContext GenerationResult.Error("Failed to load image: ${pageData.imagePath}")

                try {
                    // Calculate page dimensions based on size and orientation
                    var (baseWidth, baseHeight) = when (pageSize) {
                        PageSize.ORIGINAL -> Pair(bitmap.width, bitmap.height)
                        else -> Pair(pageSize.widthPoints, pageSize.heightPoints)
                    }

                    // Handle Orientation
                    if (orientation == Orientation.LANDSCAPE || 
                        (orientation == Orientation.AUTO && bitmap.width > bitmap.height)) {
                        // Swap if landscape requested or auto-detect landscape image
                        if (baseWidth < baseHeight) {
                            val temp = baseWidth
                            baseWidth = baseHeight
                            baseHeight = temp
                        }
                    } else {
                        // Ensure portrait if strict portrait requested (unless original size)
                        if (orientation == Orientation.PORTRAIT && baseWidth > baseHeight && pageSize != PageSize.ORIGINAL) {
                            val temp = baseWidth
                            baseWidth = baseHeight
                            baseHeight = temp
                        }
                    }

                    // Create page
                    val pageInfo = PdfDocument.PageInfo.Builder(baseWidth, baseHeight, index + 1).create()
                    val page = document.startPage(pageInfo)

                    // Draw image to fit page with optional margins
                    drawImageToPage(page.canvas, bitmap, baseWidth, baseHeight, addMargins)

                    // Add watermark if needed
                    if (addWatermark) {
                        drawWatermark(page.canvas, baseWidth, baseHeight)
                    }

                    document.finishPage(page)
                } finally {
                    bitmap.recycle()
                }

                // Report progress
                onProgress((index + 1).toFloat() / pages.size)
            }

            // Write PDF to file
            FileOutputStream(outputFile).use { fos ->
                document.writeTo(fos)
            }

            GenerationResult.Success(
                file = outputFile,
                pageCount = pages.size,
                sizeBytes = outputFile.length()
            )
        } catch (e: Exception) {
            GenerationResult.Error("PDF generation failed: ${e.message}")
        } finally {
            document.close()
        }
    }

    private suspend fun loadAndProcessImage(
        pageData: PageData,
        pageSize: PageSize,
        quality: CompressionEngine.Quality
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = File(pageData.imagePath)
            if (!file.exists()) return@withContext null

            // Decode with appropriate sample size
            val options = android.graphics.BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            android.graphics.BitmapFactory.decodeFile(pageData.imagePath, options)

            // Calculate target dimensions based on page size and quality
            val targetWidth = when (pageSize) {
                PageSize.ORIGINAL -> options.outWidth
                else -> (pageSize.widthPoints * quality.dpiMultiplier).roundToInt()
            }
            val targetHeight = when (pageSize) {
                PageSize.ORIGINAL -> options.outHeight
                else -> (pageSize.heightPoints * quality.dpiMultiplier).roundToInt()
            }

            // Decode with sample size for memory efficiency
            options.inJustDecodeBounds = false
            options.inSampleSize = com.image2pdf.utils.MemoryManager.calculateInSampleSize(
                options.outWidth, options.outHeight,
                targetWidth, targetHeight
            )
            options.inPreferredConfig = Bitmap.Config.RGB_565 // Use less memory

            var bitmap = android.graphics.BitmapFactory.decodeFile(pageData.imagePath, options)
                ?: return@withContext null

            // Apply rotation if needed
            if (pageData.rotation != 0) {
                val matrix = android.graphics.Matrix()
                matrix.postRotate(pageData.rotation.toFloat())
                val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                if (rotated != bitmap) {
                    bitmap.recycle()
                    bitmap = rotated
                }
            }

            // Scale to target size if needed
            if (bitmap.width != targetWidth || bitmap.height != targetHeight) {
                val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
                if (scaled != bitmap) {
                    bitmap.recycle()
                    bitmap = scaled
                }
            }

            bitmap
        } catch (e: Exception) {
            null
        }
    }



    private fun drawImageToPage(
        canvas: Canvas, 
        bitmap: Bitmap, 
        pageWidth: Int, 
        pageHeight: Int, 
        addMargins: Boolean
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Define margin size (e.g., 5% of width or fixed points)
        // 40 points ~ 0.55 inch
        val margin = if (addMargins) 40f else 0f

        val drawWidth = pageWidth - (margin * 2)
        val drawHeight = pageHeight - (margin * 2)

        // Calculate scale to fit while maintaining aspect ratio
        val scaleX = drawWidth / bitmap.width
        val scaleY = drawHeight / bitmap.height
        val scale = minOf(scaleX, scaleY)

        val scaledWidth = (bitmap.width * scale).roundToInt()
        val scaledHeight = (bitmap.height * scale).roundToInt()

        // Center the image within the margins
        val left = margin + (drawWidth - scaledWidth) / 2f
        val top = margin + (drawHeight - scaledHeight) / 2f

        canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        canvas.restore()
    }

    private fun drawWatermark(canvas: Canvas, pageWidth: Int, pageHeight: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 220, 38, 38) // Semi-transparent red
            textSize = pageWidth / 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val text = "PixScan"

        // Draw rotated watermark in center
        canvas.save()
        canvas.translate(pageWidth / 2f, pageHeight / 2f)
        canvas.rotate(-30f)
        canvas.drawText(text, 0f, 0f, paint)
        canvas.restore()
    }
}
