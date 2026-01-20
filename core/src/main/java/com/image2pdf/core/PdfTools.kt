package com.image2pdf.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Utilities for manipulating existing PDF files.
 * Supports: PDF to Images (Import), PDF to JPG, Merge PDF.
 */
object PdfTools {

    /**
     * Extracts all pages from a PDF as JPEG images.
     * Used for "Import PDF" and "PDF to JPG" features.
     */
    suspend fun pdfToImages(
        context: Context,
        pdfPath: String,
        outputDir: File,
        quality: Int = 100,
        memoryManager: com.image2pdf.utils.MemoryManager? = null
    ): List<String> = withContext(Dispatchers.IO) {
        val images = mutableListOf<String>()
        val pdfFile = File(pdfPath)
        
        if (!pdfFile.exists()) {
             throw IOException("PDF file not found: $pdfPath")
        }

        var fileDescriptor: ParcelFileDescriptor? = null
        var pdfRenderer: PdfRenderer? = null

        try {
            fileDescriptor = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            pdfRenderer = PdfRenderer(fileDescriptor)

            val pageCount = pdfRenderer.pageCount
            
            // Use memory manager recommendations if available, otherwise default to safe values
            val mem = memoryManager ?: com.image2pdf.utils.MemoryManager(context)
            val maxDim = mem.getRecommendedMaxDimension()
            val config = mem.getRecommendedBitmapConfig()
            
            for (i in 0 until pageCount) {
                val page = pdfRenderer.openPage(i)
                try {
                    // Calculate scale to fit within max recommendation
                    val scaleX = maxDim.toFloat() / page.width
                    val scaleY = maxDim.toFloat() / page.height
                    // Don't upscale more than 3x (to keep quality reasonable)
                    val scale: Float = kotlin.math.min(3f, kotlin.math.min(scaleX, scaleY))
                    
                    val width = (page.width * scale).toInt()
                    val height = (page.height * scale).toInt()
                    val bitmap = Bitmap.createBitmap(width, height, config)
                    
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    
                    val imageFile = File(outputDir, "page_${i + 1}_${System.currentTimeMillis()}.jpg")
                    FileOutputStream(imageFile).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    }
                    
                    images.add(imageFile.absolutePath)
                    bitmap.recycle()
                } finally {
                    page.close()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw e
        } finally {
            try {
                pdfRenderer?.close()
                fileDescriptor?.close()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        
        return@withContext images
    }

    /**
     * Merges multiple PDFs into a single PDF using iTextG for LOSSLESS merging.
     * This preserves original quality - no re-rendering or quality loss.
     */
    suspend fun mergePdfs(
        context: Context,
        pdfPaths: List<String>,
        outputPath: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (pdfPaths.isEmpty()) return@withContext false
        
        try {
            // Use iTextG for lossless PDF merging
            val outputDocument = com.itextpdf.text.Document()
            File(outputPath).parentFile?.mkdirs()
            val outputStream = FileOutputStream(outputPath)
            val copy = com.itextpdf.text.pdf.PdfCopy(outputDocument, outputStream)
            
            outputDocument.open()
            
            pdfPaths.forEach { path ->
                val file = File(path)
                if (!file.exists()) return@forEach
                
                try {
                    val reader = com.itextpdf.text.pdf.PdfReader(file.absolutePath)
                    val pageCount = reader.numberOfPages
                    
                    // Copy each page losslessly
                    for (i in 1..pageCount) {
                        copy.addPage(copy.getImportedPage(reader, i))
                    }
                    
                    copy.freeReader(reader)
                    reader.close()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            
            outputDocument.close()
            copy.close()
            outputStream.close()
            
            return@withContext true
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext false
        }
    }
}
