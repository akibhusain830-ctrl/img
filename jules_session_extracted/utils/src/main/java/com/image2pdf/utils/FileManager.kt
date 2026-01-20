package com.image2pdf.utils

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import android.graphics.Bitmap
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Handles file operations and PDF storage.
 * Includes a thumbnail cache for UI performance.
 */
object FileManager {

    private val thumbnailCache = LruCache<String, Bitmap>(20) // Cache last 20 thumbnails

    fun getThumbnailFromCache(filePath: String): Bitmap? {
        return thumbnailCache.get(filePath)
    }

    fun putThumbnailInCache(filePath: String, bitmap: Bitmap) {
        thumbnailCache.put(filePath, bitmap)
    }

    private const val PDF_FOLDER = "PDFs"
    private const val TEMP_FOLDER = "temp"
    private const val AUTHORITY_SUFFIX = ".fileprovider"

    /**
     * Gets the directory for saving PDFs.
     */
    fun getPdfDirectory(context: Context): File {
        val dir = File(context.getExternalFilesDir(null), PDF_FOLDER)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * Gets the directory for temporary files.
     */
    fun getTempDirectory(context: Context): File {
        val dir = File(context.cacheDir, TEMP_FOLDER)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    /**
     * Generates a unique filename for a PDF.
     */
    fun generatePdfFilename(baseName: String? = null): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = baseName?.takeIf { it.isNotBlank() } ?: "scan"
        return "${name}_$timestamp.pdf"
    }

    /**
     * Generates a unique filename for a temporary image.
     */
    fun generateTempImageFilename(): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        return "temp_$timestamp.jpg"
    }

    /**
     * Creates a new PDF file.
     */
    fun createPdfFile(context: Context, filename: String): File {
        return File(getPdfDirectory(context), filename)
    }

    /**
     * Creates a new temporary image file.
     */
    fun createTempImageFile(context: Context): File {
        return File(getTempDirectory(context), generateTempImageFilename())
    }

    /**
     * Gets a FileProvider URI for sharing a file.
     */
    fun getShareableUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}$AUTHORITY_SUFFIX",
            file
        )
    }

    /**
     * Clears all temporary files.
     */
    suspend fun clearTempFiles(context: Context) = withContext(Dispatchers.IO) {
        getTempDirectory(context).listFiles()?.forEach { file ->
            try {
                file.delete()
            } catch (e: Exception) {
                // Ignore deletion errors
            }
        }
    }

    /**
     * Gets the recent PDF exports, sorted by date descending.
     */
    suspend fun getRecentPdfs(context: Context, limit: Int = 5): List<PdfFile> = withContext(Dispatchers.IO) {
        getPdfDirectory(context).listFiles()
            ?.filter { it.extension.equals("pdf", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.take(limit)
            ?.map { file ->
                PdfFile(
                    name = file.nameWithoutExtension,
                    file = file,
                    size = file.length(),
                    lastModified = Date(file.lastModified())
                )
            }
            ?: emptyList()
    }

    /**
     * Deletes a PDF file.
     */
    suspend fun deletePdf(file: File): Boolean = withContext(Dispatchers.IO) {
        try {
            file.delete()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Gets file size in human-readable format.
     */
    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024 * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    /**
     * Saves a PDF file to the public Documents/PixScan directory using MediaStore.
     * This makes the file accessible to other apps and persistent after uninstallation.
     */
    fun savePdfToPublicDocuments(context: Context, sourceFile: File, fileName: String): Uri? {
        val resolver = context.contentResolver
        
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/PixScan")
            }
            
            val uri = resolver.insert(MediaStore.Files.getContentUri("external"), contentValues)
            uri?.also {
                try {
                    resolver.openOutputStream(it)?.use { outputStream ->
                        FileInputStream(sourceFile).use { inputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            uri
        } else {
            try {
                // Legacy approach for older Android versions
                @Suppress("DEPRECATION")
                val publicDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "PixScan")
                if (!publicDir.exists()) publicDir.mkdirs()
                
                val destFile = File(publicDir, fileName)
                FileInputStream(sourceFile).use { inputStream ->
                    FileOutputStream(destFile).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
                
                // Trigger media scanner
                android.media.MediaScannerConnection.scanFile(
                    context,
                    arrayOf(destFile.absolutePath),
                    arrayOf("application/pdf"),
                    null
                )
                
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    destFile
                )
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }
}

/**
 * Represents a PDF file with metadata.
 */
data class PdfFile(
    val name: String,
    val file: File,
    val size: Long,
    val lastModified: Date
) {
    val formattedSize: String
        get() = FileManager.formatFileSize(size)
}
