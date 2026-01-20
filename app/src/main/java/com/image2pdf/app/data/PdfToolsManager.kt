package com.image2pdf.app.data

import android.content.Context
import android.net.Uri
import com.image2pdf.capture.GalleryPicker
import com.image2pdf.core.CompressionEngine
import com.image2pdf.core.PdfGenerator
import com.image2pdf.core.PdfTools
import com.image2pdf.utils.FileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Handles PDF operations: import, merge, convert, compress.
 * Extracted from DocumentViewModel to reduce its size and improve testability.
 */
class PdfToolsManager(private val context: Context) {

    /**
     * Result of a PDF operation.
     */
    sealed class OperationResult {
        data class Success(val data: Any) : OperationResult()
        data class Error(val message: String) : OperationResult()
    }

    /**
     * Imports a PDF and extracts its pages as image paths.
     * @return List of image file paths
     */
    suspend fun importPdf(uri: Uri): OperationResult = withContext(Dispatchers.IO) {
        try {
            val tempDir = FileManager.getTempDirectory(context)
            val tempPdf = GalleryPicker.copyToTempFile(context, uri, tempDir, "temp_import.pdf")
            
            if (tempPdf == null || !tempPdf.exists()) {
                return@withContext OperationResult.Error("Failed to read PDF file")
            }

            val imagePaths = PdfTools.pdfToImages(
                context = context,
                pdfPath = tempPdf.absolutePath,
                outputDir = tempDir,
                memoryManager = (context.applicationContext as? com.image2pdf.app.PixScanApplication)?.memoryManager
            )

            if (imagePaths.isEmpty()) {
                OperationResult.Error("No pages found in PDF")
            } else {
                OperationResult.Success(imagePaths)
            }
        } catch (e: Exception) {
            OperationResult.Error("Import failed: ${e.message}")
        }
    }

    /**
     * Merges multiple PDFs into a single file.
     * @return Path to the merged PDF
     */
    suspend fun mergePdfs(uris: List<Uri>): OperationResult = withContext(Dispatchers.IO) {
        try {
            if (uris.size < 2) {
                return@withContext OperationResult.Error("Please select at least 2 PDF files")
            }

            val tempDir = FileManager.getTempDirectory(context)
            val pdfPaths = uris.mapNotNull { uri ->
                GalleryPicker.copyToTempFile(context, uri, tempDir)?.absolutePath
            }

            if (pdfPaths.size < 2) {
                return@withContext OperationResult.Error("Failed to read PDF files")
            }

            val outputFile = FileManager.createPdfFile(context, "merged_${System.currentTimeMillis()}.pdf")
            
            val success = PdfTools.mergePdfs(
                context = context,
                pdfPaths = pdfPaths,
                outputPath = outputFile.absolutePath
            )

            if (success) {
                OperationResult.Success(outputFile.absolutePath)
            } else {
                OperationResult.Error("Failed to merge PDFs")
            }
        } catch (e: Exception) {
            OperationResult.Error("Merge failed: ${e.message}")
        }
    }

    /**
     * Converts a PDF to JPG images and saves them to the gallery.
     * @return Number of images saved
     */
    suspend fun convertPdfToJpg(uri: Uri): OperationResult = withContext(Dispatchers.IO) {
        try {
            val tempDir = FileManager.getTempDirectory(context)
            val tempPdf = GalleryPicker.copyToTempFile(context, uri, tempDir, "temp_convert.pdf")
            
            if (tempPdf == null || !tempPdf.exists()) {
                return@withContext OperationResult.Error("Failed to read PDF file")
            }

            val imagePaths = PdfTools.pdfToImages(
                context = context,
                pdfPath = tempPdf.absolutePath,
                outputDir = tempDir,
                memoryManager = (context.applicationContext as? com.image2pdf.app.PixScanApplication)?.memoryManager
            )

            if (imagePaths.isEmpty()) {
                return@withContext OperationResult.Error("No images found in PDF")
            }

            // Save to Gallery
            var savedCount = 0
            val picturesDir = android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_PICTURES
            )
            val appDir = java.io.File(picturesDir, "PixScan")
            if (!appDir.exists()) appDir.mkdirs()

            imagePaths.forEachIndexed { index, path ->
                val srcFile = java.io.File(path)
                val destFile = java.io.File(appDir, "page_${index + 1}_${System.currentTimeMillis()}.jpg")
                try {
                    srcFile.copyTo(destFile, overwrite = true)
                    android.media.MediaScannerConnection.scanFile(
                        context,
                        arrayOf(destFile.absolutePath),
                        arrayOf("image/jpeg"),
                        null
                    )
                    savedCount++
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            OperationResult.Success(savedCount)
        } catch (e: Exception) {
            OperationResult.Error("Conversion failed: ${e.message}")
        }
    }

    /**
     * Compresses a PDF by re-rendering its pages at lower quality.
     * @return Path to the compressed PDF
     */
    suspend fun compressPdf(uri: Uri, quality: CompressionEngine.Quality): OperationResult = 
        withContext(Dispatchers.IO) {
            try {
                val tempDir = FileManager.getTempDirectory(context)
                val tempPdf = GalleryPicker.copyToTempFile(context, uri, tempDir, "temp_compress.pdf")
                
                if (tempPdf == null || !tempPdf.exists()) {
                    return@withContext OperationResult.Error("Failed to read PDF file")
                }

                val imagePaths = PdfTools.pdfToImages(
                    context = context,
                    pdfPath = tempPdf.absolutePath,
                    outputDir = tempDir,
                    memoryManager = (context.applicationContext as? com.image2pdf.app.PixScanApplication)?.memoryManager
                )

                if (imagePaths.isEmpty()) {
                    return@withContext OperationResult.Error("No content found in PDF")
                }

                val pages = imagePaths.map { PdfGenerator.PageData(it) }
                val outputFile = FileManager.createPdfFile(
                    context, 
                    "compressed_${System.currentTimeMillis()}.pdf"
                )
                
                val result = PdfGenerator(context).generatePdf(
                    pages = pages,
                    outputFile = outputFile,
                    quality = quality
                )

                when (result) {
                    is PdfGenerator.GenerationResult.Success -> {
                        OperationResult.Success(result.file.absolutePath)
                    }
                    is PdfGenerator.GenerationResult.Error -> {
                        OperationResult.Error(result.message)
                    }
                }
            } catch (e: Exception) {
                OperationResult.Error("Compression failed: ${e.message}")
            }
        }
}
