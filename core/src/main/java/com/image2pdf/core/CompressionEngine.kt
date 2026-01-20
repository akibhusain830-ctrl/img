package com.image2pdf.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Handles image compression for export.
 * Provides presets for different quality/size tradeoffs.
 */
object CompressionEngine {

    /**
     * Compression quality presets.
     */
    enum class Quality(
        val jpegQuality: Int,
        val maxDimension: Int,
        val dpiMultiplier: Float,
        val displayName: String
    ) {
        HIGH(90, 3508, 4f, "High"),       // ~A4 at 300 DPI
        MEDIUM(75, 2480, 2.5f, "Medium"), // ~A4 at 200 DPI
        LOW(50, 1240, 1.5f, "Small")      // ~A4 at 100 DPI
    }

    /**
     * Estimates the output file size for given images and quality.
     * 
     * @param imagePaths List of image file paths
     * @param quality Compression quality
     * @return Estimated file size in bytes
     */
    suspend fun estimateOutputSize(
        imagePaths: List<String>,
        quality: Quality
    ): Long = withContext(Dispatchers.IO) {
        var totalEstimate = 0L

        for (path in imagePaths) {
            val file = File(path)
            if (!file.exists()) continue

            // Decode just bounds
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(path, options)

            // Calculate target dimensions
            val (targetWidth, targetHeight) = calculateTargetDimensions(
                options.outWidth,
                options.outHeight,
                quality.maxDimension
            )

            // Estimate bytes based on quality and dimensions
            val estimatedBytes = estimateCompressedSize(
                targetWidth,
                targetHeight,
                quality.jpegQuality
            )

            totalEstimate += estimatedBytes
        }

        // Add overhead for PDF structure (~5%)
        (totalEstimate * 1.05).toLong()
    }

    /**
     * Estimates compressed file size for a single page.
     */
    fun estimateCompressedSize(width: Int, height: Int, jpegQuality: Int): Long {
        // Empirical formula for JPEG compression
        // Higher quality = larger files
        val rawPixels = width.toLong() * height
        val bitsPerPixel = when {
            jpegQuality >= 90 -> 2.0
            jpegQuality >= 75 -> 1.0
            jpegQuality >= 50 -> 0.5
            else -> 0.3
        }
        return (rawPixels * bitsPerPixel / 8).toLong()
    }

    /**
     * Calculates target dimensions while maintaining aspect ratio.
     */
    fun calculateTargetDimensions(
        sourceWidth: Int,
        sourceHeight: Int,
        maxDimension: Int
    ): Pair<Int, Int> {
        if (sourceWidth <= maxDimension && sourceHeight <= maxDimension) {
            return Pair(sourceWidth, sourceHeight)
        }

        val scale = if (sourceWidth > sourceHeight) {
            maxDimension.toFloat() / sourceWidth
        } else {
            maxDimension.toFloat() / sourceHeight
        }

        return Pair(
            (sourceWidth * scale).roundToInt(),
            (sourceHeight * scale).roundToInt()
        )
    }

    /**
     * Compresses a bitmap and saves to file.
     * 
     * @param bitmap Source bitmap
     * @param outputFile Output file
     * @param quality Compression quality
     * @return Compressed file size in bytes, or -1 if failed
     */
    suspend fun compressToFile(
        bitmap: Bitmap,
        outputFile: File,
        quality: Quality
    ): Long = withContext(Dispatchers.IO) {
        try {
            // Scale if needed
            val scaled = scaleToMaxDimension(bitmap, quality.maxDimension)

            FileOutputStream(outputFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, fos)
            }

            if (scaled != bitmap) {
                scaled.recycle()
            }

            outputFile.length()
        } catch (e: Exception) {
            -1L
        }
    }

    /**
     * Compresses a bitmap to a byte array.
     */
    suspend fun compressToByteArray(
        bitmap: Bitmap,
        quality: Quality
    ): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val scaled = scaleToMaxDimension(bitmap, quality.maxDimension)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, baos)

            if (scaled != bitmap) {
                scaled.recycle()
            }

            baos.toByteArray()
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Scales a bitmap to fit within max dimension while maintaining aspect ratio.
     */
    private fun scaleToMaxDimension(bitmap: Bitmap, maxDimension: Int): Bitmap {
        if (bitmap.width <= maxDimension && bitmap.height <= maxDimension) {
            return bitmap
        }

        val (targetWidth, targetHeight) = calculateTargetDimensions(
            bitmap.width,
            bitmap.height,
            maxDimension
        )

        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    /**
     * Gets the display string for estimated size.
     */
    fun formatSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024.0)
            else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
