package com.image2pdf.utils

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log

/**
 * Manages memory usage and provides low-memory handling strategies.
 * Critical for stability on low-end devices (1-2GB RAM).
 */
class MemoryManager(private val context: Context) {

    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val memoryInfo = ActivityManager.MemoryInfo()

    companion object {
        private const val TAG = "MemoryManager"
        
        // Memory thresholds
        private const val LOW_MEMORY_THRESHOLD_MB = 100L
        private const val CRITICAL_MEMORY_THRESHOLD_MB = 50L
        
        // Max bitmap dimensions based on available memory
        private const val LOW_MEM_MAX_DIMENSION = 1280
        private const val NORMAL_MAX_DIMENSION = 2480
        private const val HIGH_MEM_MAX_DIMENSION = 3508

        /**
         * Calculates the 2^n inSampleSize for decoding a bitmap.
         */
        fun calculateInSampleSize(
            sourceWidth: Int,
            sourceHeight: Int,
            targetWidth: Int,
            targetHeight: Int
        ): Int {
            var inSampleSize = 1
            if (sourceHeight > targetHeight || sourceWidth > targetWidth) {
                val halfHeight = sourceHeight / 2
                val halfWidth = sourceWidth / 2

                while ((halfHeight / inSampleSize) >= targetHeight &&
                    (halfWidth / inSampleSize) >= targetWidth) {
                    inSampleSize *= 2
                }
            }
            return inSampleSize
        }
    }

    /**
     * Checks if device is in low memory state.
     */
    fun isLowMemory(): Boolean {
        activityManager.getMemoryInfo(memoryInfo)
        return memoryInfo.lowMemory
    }

    /**
     * Gets available memory in MB.
     */
    fun getAvailableMemoryMB(): Long {
        activityManager.getMemoryInfo(memoryInfo)
        return memoryInfo.availMem / (1024 * 1024)
    }

    /**
     * Gets the recommended maximum dimension for image processing
     * based on available memory.
     */
    fun getRecommendedMaxDimension(): Int {
        val availableMB = getAvailableMemoryMB()
        return when {
            availableMB < LOW_MEMORY_THRESHOLD_MB -> LOW_MEM_MAX_DIMENSION
            availableMB < 300 -> NORMAL_MAX_DIMENSION
            else -> HIGH_MEM_MAX_DIMENSION
        }
    }

    /**
     * Gets the recommended Bitmap config based on memory state.
     * Uses RGB_565 (2 bytes/pixel) on low memory, ARGB_8888 (4 bytes/pixel) otherwise.
     */
    fun getRecommendedBitmapConfig(): Bitmap.Config {
        return if (getAvailableMemoryMB() < LOW_MEMORY_THRESHOLD_MB) {
            Bitmap.Config.RGB_565
        } else {
            Bitmap.Config.ARGB_8888
        }
    }


    /**
     * Called when system is low on memory.
     */
    fun onLowMemory() {
        Log.w(TAG, "System low on memory - clearing caches")
        // Clear any cached bitmaps or image data
        System.gc()
    }

    /**
     * Called when system needs to trim memory.
     */
    fun onTrimMemory(level: Int) {
        when (level) {
            android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                Log.w(TAG, "Critical memory - aggressive cleanup")
                System.gc()
            }
            android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                Log.w(TAG, "Low memory - cleanup recommended")
            }
            android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                Log.d(TAG, "UI hidden - clearing UI caches")
            }
        }
    }

    /**
     * Estimates memory required for a bitmap operation.
     * @return Required memory in bytes
     */
    fun estimateBitmapMemory(width: Int, height: Int, config: Bitmap.Config = Bitmap.Config.ARGB_8888): Long {
        val bytesPerPixel = when (config) {
            Bitmap.Config.ARGB_8888 -> 4
            Bitmap.Config.RGB_565 -> 2
            else -> 4
        }
        return width.toLong() * height.toLong() * bytesPerPixel
    }

    /**
     * Checks if there's enough memory for a bitmap operation.
     */
    fun canAllocateBitmap(width: Int, height: Int, config: Bitmap.Config = Bitmap.Config.ARGB_8888): Boolean {
        val required = estimateBitmapMemory(width, height, config)
        val available = getAvailableMemoryMB() * 1024 * 1024
        // Reserve 50MB for other operations
        return required < (available - 50 * 1024 * 1024)
    }
}
