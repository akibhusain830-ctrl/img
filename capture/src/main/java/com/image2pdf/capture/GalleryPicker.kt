package com.image2pdf.capture

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Handles multi-select image picking from gallery.
 * Supports both legacy and scoped storage.
 */
object GalleryPicker {

    /**
     * Represents an image from the gallery.
     */
    data class GalleryImage(
        val uri: Uri,
        val name: String,
        val size: Long,
        val dateModified: Long
    )

    /**
     * Copies an image from URI to app's temp directory.
     * Necessary for processing images from gallery on scoped storage.
     */
    suspend fun copyToTempFile(
        context: Context,
        uri: Uri,
        tempDir: File,
        customFileName: String? = null
    ): File? = withContext(Dispatchers.IO) {
        try {
            val fileName = customFileName ?: "gallery_${System.currentTimeMillis()}.jpg" // Default to jpg if not specified
            val tempFile = File(tempDir, fileName)

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }

            tempFile
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Decodes an image from URI with memory-efficient sampling.
     */
    suspend fun decodeUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 2048
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            // First, decode just the bounds
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }

            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            }

            // Calculate sample size
            options.inSampleSize = com.image2pdf.utils.MemoryManager.calculateInSampleSize(
                options.outWidth,
                options.outHeight,
                maxDimension, // Using maxDimension for both to match logic
                maxDimension
            )
            options.inJustDecodeBounds = false
            options.inPreferredConfig = Bitmap.Config.RGB_565 // Less memory

            // Decode the actual bitmap
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Gets recent images from the device gallery.
     */
    suspend fun getRecentImages(
        context: Context,
        limit: Int = 50
    ): List<GalleryImage> = withContext(Dispatchers.IO) {
        val images = mutableListOf<GalleryImage>()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED
        )

        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC"

        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)

            var count = 0
            while (cursor.moveToNext() && count < limit) {
                val id = cursor.getLong(idColumn)
                val name = cursor.getString(nameColumn) ?: "image_$id"
                val size = cursor.getLong(sizeColumn)
                val date = cursor.getLong(dateColumn)

                val uri = ContentUris.withAppendedId(collection, id)

                images.add(GalleryImage(uri, name, size, date))
                count++
            }
        }

        images
    }


    /**
     * Gets the dimensions of an image from URI without loading it.
     */
    suspend fun getImageDimensions(
        context: Context,
        uri: Uri
    ): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        try {
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }

            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            }

            if (options.outWidth > 0 && options.outHeight > 0) {
                Pair(options.outWidth, options.outHeight)
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}
