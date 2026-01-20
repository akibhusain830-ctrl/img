package com.image2pdf.app.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.image2pdf.app.PixScanApplication
import com.image2pdf.app.data.DocumentPage
import com.image2pdf.app.data.DocumentState
import com.image2pdf.app.data.ExportQuality
import com.image2pdf.app.data.ExportSettings
import com.image2pdf.app.data.PdfToolsManager
import com.image2pdf.capture.GalleryPicker
import com.image2pdf.core.CompressionEngine
import com.image2pdf.core.ImageFilters
import com.image2pdf.core.PdfGenerator
import com.image2pdf.utils.FileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Shared ViewModel for managing the document creation flow.
 * Handles page stack, image processing, and PDF export.
 */
class DocumentViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val pdfGenerator = PdfGenerator(context)
    private val pdfToolsManager = PdfToolsManager(context)
    private val memoryManager = (application as PixScanApplication).memoryManager

    private val _documentState = MutableStateFlow(DocumentState())
    val documentState: StateFlow<DocumentState> = _documentState.asStateFlow()

    private val _exportSettings = MutableStateFlow(ExportSettings())
    val exportSettings: StateFlow<ExportSettings> = _exportSettings.asStateFlow()

    private val _estimatedSize = MutableStateFlow("~0 KB")
    val estimatedSize: StateFlow<String> = _estimatedSize.asStateFlow()

    // ==================== Real-time Preview State ====================
    private var cachedCroppedBase: Bitmap? = null // The downsampled, cropped image (input to filter)
    private var currentPreviewIndex: Int = -1

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    // ==================== Page Management ====================

    /**
     * Adds a captured image as a new page.
     */
    fun addPageFromCapture(imagePath: String) {
        viewModelScope.launch {
            val page = DocumentPage(imagePath = imagePath)
            _documentState.update { state ->
                state.copy(
                    pages = state.pages + page,
                    selectedPageIndex = state.pages.size // Select the new page
                )
            }
            updateSizeEstimate()
        }
    }

    /**
     * Adds images from gallery URIs.
     */
    fun addPagesFromGallery(uris: List<Uri>) {
        viewModelScope.launch(Dispatchers.IO) {
            val tempDir = FileManager.getTempDirectory(context)

            uris.forEach { uri ->
                val tempFile = GalleryPicker.copyToTempFile(context, uri, tempDir)
                tempFile?.let { file ->
                    val page = DocumentPage(imagePath = file.absolutePath)
                    _documentState.update { state ->
                        state.copy(
                            pages = state.pages + page,
                            selectedPageIndex = state.pages.size
                        )
                    }
                }
            }
            updateSizeEstimate()
        }
    }

    /**
     * Imports a PDF, extracts its pages as images, and adds them to the document.
     */
    fun importPdf(uri: Uri, onComplete: () -> Unit = {}, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            when (val result = pdfToolsManager.importPdf(uri)) {
                is PdfToolsManager.OperationResult.Success -> {
                    @Suppress("UNCHECKED_CAST")
                    val imagePaths = result.data as List<String>
                    imagePaths.forEach { path ->
                        val page = DocumentPage(imagePath = path)
                        _documentState.update { state ->
                            state.copy(
                                pages = state.pages + page,
                                selectedPageIndex = state.pages.size
                            )
                        }
                    }
                    updateSizeEstimate()
                    onComplete()
                }
                is PdfToolsManager.OperationResult.Error -> onError(result.message)
            }
        }
    }

    /**
     * Merges multiple PDFs into a single file.
     */
    fun mergePdfs(uris: List<Uri>, onComplete: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            when (val result = pdfToolsManager.mergePdfs(uris)) {
                is PdfToolsManager.OperationResult.Success -> onComplete(result.data as String)
                is PdfToolsManager.OperationResult.Error -> onError(result.message)
            }
        }
    }

    /**
     * Converts a PDF to JPG images and saves them to the gallery.
     */
    fun convertPdfToJpg(uri: Uri, onComplete: (Int) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            when (val result = pdfToolsManager.convertPdfToJpg(uri)) {
                is PdfToolsManager.OperationResult.Success -> onComplete(result.data as Int)
                is PdfToolsManager.OperationResult.Error -> onError(result.message)
            }
        }
    }

    /**
     * Compresses a PDF by re-rendering its pages at a lower quality.
     */
    fun compressPdf(uri: Uri, quality: CompressionEngine.Quality, onComplete: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            when (val result = pdfToolsManager.compressPdf(uri, quality)) {
                is PdfToolsManager.OperationResult.Success -> onComplete(result.data as String)
                is PdfToolsManager.OperationResult.Error -> onError(result.message)
            }
        }
    }


    /**
     * Removes a page at the given index.
     */
    fun removePage(index: Int) {
        _documentState.update { state ->
            if (index !in state.pages.indices) return@update state

            val newPages = state.pages.toMutableList().apply { removeAt(index) }
            val newSelectedIndex = when {
                newPages.isEmpty() -> 0
                index >= newPages.size -> newPages.size - 1
                else -> index
            }

            state.copy(
                pages = newPages,
                selectedPageIndex = newSelectedIndex
            )
        }
        clearPreview() // Invalidate cache as indices shifted
        updateSizeEstimate()
    }

    /**
     * Moves a page from one position to another.
     */
    fun movePage(fromIndex: Int, toIndex: Int) {
        _documentState.update { state ->
            if (fromIndex !in state.pages.indices || toIndex !in state.pages.indices) {
                return@update state
            }

            val newPages = state.pages.toMutableList().apply {
                val page = removeAt(fromIndex)
                add(toIndex, page)
            }

            state.copy(
                pages = newPages,
                selectedPageIndex = toIndex
            )
        }
        clearPreview() // Invalidate cache as indices shifted
    }

    /**
     * Selects a page by index.
     */
    fun selectPage(index: Int) {
        _documentState.update { state ->
            if (index in state.pages.indices) {
                state.copy(selectedPageIndex = index)
            } else {
                state
            }
        }
    }

    /**
     * Rotates the current page by 90 degrees clockwise.
     */
    fun rotateCurrentPage() {
        _documentState.update { state ->
            val page = state.selectedPage ?: return@update state
            val newRotation = (page.rotation + 90) % 360

            val newPages = state.pages.toMutableList().apply {
                this[state.selectedPageIndex] = page.copy(rotation = newRotation)
            }

            state.copy(pages = newPages)
        }
        clearPreview()
    }

    /**
     * Rotates a specific page left (counter-clockwise) by 90 degrees.
     */
    fun rotatePageLeft(pageIndex: Int) {
        _documentState.update { state ->
            val page = state.pages.getOrNull(pageIndex) ?: return@update state
            val newRotation = (page.rotation - 90 + 360) % 360

            val newPages = state.pages.toMutableList().apply {
                this[pageIndex] = page.copy(rotation = newRotation)
            }

            state.copy(pages = newPages)
        }
        clearPreview()
    }

    /**
     * Rotates a specific page right (clockwise) by 90 degrees.
     */
    fun rotatePageRight(pageIndex: Int) {
        _documentState.update { state ->
            val page = state.pages.getOrNull(pageIndex) ?: return@update state
            val newRotation = (page.rotation + 90) % 360

            val newPages = state.pages.toMutableList().apply {
                this[pageIndex] = page.copy(rotation = newRotation)
            }

            state.copy(pages = newPages)
        }
        clearPreview()
    }

    /**
     * Applies a filter to a specific page.
     * This is a suspend function to ensure processing completes before returning.
     * @param filter The filter type to apply
     * @param pageIndex The index of the page to process
     */
    suspend fun applyFilter(filter: ImageFilters.FilterType, pageIndex: Int) {
        android.util.Log.d("DocumentVM", "applyFilter: Starting for pageIndex=$pageIndex, filter=$filter")
        
        // Get current page data BEFORE state update
        val state = _documentState.value
        val currentPage = state.pages.getOrNull(pageIndex) ?: run {
            android.util.Log.e("DocumentVM", "applyFilter: No page at index $pageIndex")
            return
        }
        
        // Get the intensity that was set by updateFilterIntensity (or default)
        val intensity = currentPage.filterIntensity
        val cropRect = currentPage.cropRect
        val originalImagePath = currentPage.originalImagePath
        
        android.util.Log.d("DocumentVM", "applyFilter: Will apply $filter with intensity=$intensity, crop=${cropRect?.contentToString()}")
        
        // Update state with new filter
        _documentState.update { s ->
            val page = s.pages.getOrNull(pageIndex) ?: return@update s
            val updatedPage = page.copy(filter = filter)
            val newPages = s.pages.toMutableList().apply {
                this[pageIndex] = updatedPage
            }
            s.copy(pages = newPages, selectedPageIndex = pageIndex)
        }
        
        // Process using the values we captured, NOT re-reading from state
        processPageWithParams(pageIndex, originalImagePath, filter, intensity, cropRect)
    }
    
    /**
     * Process a page with explicit parameters (avoids state timing issues).
     */
    private suspend fun processPageWithParams(
        pageIndex: Int,
        originalImagePath: String,
        filter: ImageFilters.FilterType,
        intensity: Float,
        cropRect: FloatArray?
    ) {
        android.util.Log.d("DocumentVM", "processPageWithParams: Starting for index=$pageIndex, filter=$filter, intensity=$intensity")

        val newPath = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val originalFile = java.io.File(originalImagePath)
                if (!originalFile.exists()) {
                    android.util.Log.e("DocumentVM", "processPageWithParams: Original file does not exist: $originalImagePath")
                    return@withContext null
                }

                // 1. Decode Original with memory safeguards
                val maxDim = memoryManager.getRecommendedMaxDimension()
                val options = android.graphics.BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                android.graphics.BitmapFactory.decodeFile(originalFile.absolutePath, options)
                
                options.inJustDecodeBounds = false
                options.inSampleSize = com.image2pdf.utils.MemoryManager.calculateInSampleSize(
                    options.outWidth, options.outHeight, maxDim, maxDim
                )
                options.inPreferredConfig = memoryManager.getRecommendedBitmapConfig()
                options.inMutable = true
                
                var bitmap = android.graphics.BitmapFactory.decodeFile(originalFile.absolutePath, options)
                    ?: run {
                        android.util.Log.e("DocumentVM", "processPageWithParams: Failed to decode bitmap")
                        return@withContext null
                    }
                
                android.util.Log.d("DocumentVM", "processPageWithParams: Decoded bitmap ${bitmap.width}x${bitmap.height} with config ${bitmap.config}")

                // 2. Apply Simple Rectangular Crop
                if (cropRect != null && cropRect.size == 4) {
                    val w = bitmap.width
                    val h = bitmap.height
                    
                    val left = (cropRect[0] * w).toInt().coerceIn(0, w)
                    val top = (cropRect[1] * h).toInt().coerceIn(0, h)
                    val right = (cropRect[2] * w).toInt().coerceIn(left, w)
                    val bottom = (cropRect[3] * h).toInt().coerceIn(top, h)
                    
                    val cropWidth = right - left
                    val cropHeight = bottom - top
                    
                    if (cropWidth > 0 && cropHeight > 0) {
                        android.util.Log.d("DocumentVM", "processPageWithParams: Cropping to $left,$top - $right,$bottom")
                        val cropped = Bitmap.createBitmap(bitmap, left, top, cropWidth, cropHeight)
                        if (cropped != bitmap) {
                            bitmap.recycle()
                            bitmap = cropped
                        }
                    }
                }

                // 3. Apply Filter with Intensity
                android.util.Log.d("DocumentVM", "processPageWithParams: Applying filter $filter with intensity $intensity")
                val filtered = ImageFilters.applyFilter(bitmap, filter, intensity)
                if (filtered != bitmap) {
                    bitmap.recycle()
                    bitmap = filtered
                }

                // 4. Save to filesystem
                val newFile = FileManager.createTempImageFile(context)
                java.io.FileOutputStream(newFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                bitmap.recycle()
                
                android.util.Log.d("DocumentVM", "processPageWithParams: Saved to ${newFile.absolutePath}")
                newFile.absolutePath
            } catch (e: Exception) {
                android.util.Log.e("DocumentVM", "processPageWithParams: Exception", e)
                e.printStackTrace()
                null
            }
        }

        if (newPath != null) {
            android.util.Log.d("DocumentVM", "processPageWithParams: Updating state with newPath=$newPath")
            _documentState.update { currentState ->
                val freshPage = currentState.pages.getOrNull(pageIndex) ?: return@update currentState
                
                val newPages = currentState.pages.toMutableList().apply {
                    this[pageIndex] = freshPage.copy(
                        imagePath = newPath,
                        isProcessed = true
                    )
                }
                currentState.copy(pages = newPages)
            }
            updateSizeEstimate()
        } else {
            android.util.Log.e("DocumentVM", "processPageWithParams: newPath is null, state not updated")
        }
    }

    /**
     * Updates filter intensity for a specific page.
     * @param intensity The filter intensity (0.0 to 1.0)
     * @param pageIndex The index of the page to update
     */
    fun updateFilterIntensity(intensity: Float, pageIndex: Int) {
        _documentState.update { state ->
            val page = state.pages.getOrNull(pageIndex) ?: return@update state

            val newPages = state.pages.toMutableList().apply {
                this[pageIndex] = page.copy(filterIntensity = intensity.coerceIn(0f, 1f))
            }

            state.copy(pages = newPages)
        }
    }

    /**
     * Updates crop rectangle for a specific page.
     * @param rect The crop rectangle as [left, top, right, bottom] normalized values
     * @param pageIndex The index of the page to update
     */
    fun updateCropRect(rect: FloatArray, pageIndex: Int) {
        _documentState.update { state ->
            val page = state.pages.getOrNull(pageIndex) ?: return@update state

            val newPages = state.pages.toMutableList().apply {
                this[pageIndex] = page.copy(cropRect = rect)
            }

            state.copy(pages = newPages)
        }
        clearPreview()
    }

    /**
     * Applies the crop to a specific page.
     * Suspend function to ensure processing completes before returning.
     * @param pageIndex The index of the page to process
     */
    suspend fun applyCrop(pageIndex: Int) {
        android.util.Log.d("DocumentVM", "applyCrop: Starting for pageIndex=$pageIndex")
        
        // Get current page data
        val state = _documentState.value
        val page = state.pages.getOrNull(pageIndex) ?: run {
            android.util.Log.e("DocumentVM", "applyCrop: No page at index $pageIndex")
            return
        }
        
        // Capture all values to pass directly
        val originalImagePath = page.originalImagePath
        val filter = page.filter
        val intensity = page.filterIntensity
        val cropRect = page.cropRect
        
        android.util.Log.d("DocumentVM", "applyCrop: Will process with filter=$filter, intensity=$intensity, crop=${cropRect?.contentToString()}")
        
        // Process using captured values
        processPageWithParams(pageIndex, originalImagePath, filter, intensity, cropRect)
    }



    /**
     * Clears all pages and resets state.
     */
    fun clearDocument() {
        viewModelScope.launch {
            FileManager.clearTempFiles(context)
            _documentState.value = DocumentState()
            _exportSettings.value = ExportSettings()
            clearPreview() // Fix: Reset preview state and free memory
        }
    }

    // ==================== Export Settings ====================

    /**
     * Updates export filename.
     */
    fun setFilename(name: String) {
        _exportSettings.update { it.copy(filename = name) }
    }

    /**
     * Updates export quality.
     */
    fun setQuality(quality: ExportQuality) {
        _exportSettings.update { it.copy(quality = quality) }
        updateSizeEstimate()
    }

    /**
     * Sets whether to add watermark.
     */
    fun setWatermark(enabled: Boolean) {
        _exportSettings.update { it.copy(addWatermark = enabled) }
    }

    fun setPageSize(pageSize: com.image2pdf.core.PdfGenerator.PageSize) {
        _exportSettings.update { it.copy(pageSize = pageSize) }
    }

    fun setOrientation(orientation: com.image2pdf.core.PdfGenerator.Orientation) {
        _exportSettings.update { it.copy(orientation = orientation) }
    }

    fun setMargins(enabled: Boolean) {
        _exportSettings.update { it.copy(addMargins = enabled) }
    }

    fun setPassword(password: String?) {
        _exportSettings.update { it.copy(password = password) }
    }

    /**
     * Removes watermark for a single export (after watching ad).
     */
    fun grantSingleWatermarkRemoval() {
        val prefs = (getApplication<PixScanApplication>()).let {
            com.image2pdf.utils.PreferencesManager(it)
        }
        prefs.grantAdFreeExport()
        _exportSettings.update { it.copy(addWatermark = false) }
    }

    // ==================== Export ====================

    /**
     * Exports the document to PDF.
     */
    fun exportPdf(onComplete: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            val state = _documentState.value
            val settings = _exportSettings.value

            if (state.pages.isEmpty()) {
                onError("No pages to export")
                return@launch
            }

            _documentState.update { it.copy(isExporting = true, exportProgress = 0f) }

            try {
                // Process pages and create PDF
                val outputFile = FileManager.createPdfFile(
                    context,
                    "${settings.filename}.pdf"
                )

                val pageData = state.pages.map { page ->
                    PdfGenerator.PageData(
                        imagePath = page.imagePath,
                        rotation = page.rotation
                    )
                }

                val quality = when (settings.quality) {
                    ExportQuality.LOW -> CompressionEngine.Quality.LOW
                    ExportQuality.MEDIUM -> CompressionEngine.Quality.MEDIUM
                    ExportQuality.HIGH -> CompressionEngine.Quality.HIGH
                }

                val result = pdfGenerator.generatePdf(
                    pages = pageData,
                    outputFile = outputFile,
                    quality = quality,
                    addWatermark = settings.addWatermark,
                    pageSize = settings.pageSize,
                    orientation = settings.orientation,
                    addMargins = settings.addMargins,
                    onProgress = { progress ->
                        _documentState.update { it.copy(exportProgress = progress) }
                    }
                )

                when (result) {
                    is PdfGenerator.GenerationResult.Success -> {
                        // Apply password protection if set
                        val finalFilePath = if (!settings.password.isNullOrEmpty()) {
                            val encryptResult = com.image2pdf.core.PdfEncryption.encryptPdfInPlace(
                                result.file,
                                settings.password
                            )
                            when (encryptResult) {
                                is com.image2pdf.core.PdfEncryption.EncryptionResult.Success -> {
                                    encryptResult.file.absolutePath
                                }
                                is com.image2pdf.core.PdfEncryption.EncryptionResult.Error -> {
                                    _documentState.update { it.copy(isExporting = false) }
                                    onError("Encryption failed: ${encryptResult.message}")
                                    return@launch
                                }
                            }
                        } else {
                            result.file.absolutePath
                        }
                        
                        _documentState.update {
                            it.copy(
                                isExporting = false,
                                exportProgress = 1f,
                                exportedFilePath = finalFilePath
                            )
                        }
                        // Copy to public storage (MediaStore)
                        FileManager.savePdfToPublicDocuments(
                            context = context,
                            sourceFile = File(finalFilePath),
                            fileName = "${settings.filename}.pdf"
                        )
                        
                        onComplete(finalFilePath)
                    }
                    is PdfGenerator.GenerationResult.Error -> {
                        _documentState.update { it.copy(isExporting = false) }
                        onError(result.message)
                    }
                }
            } catch (e: Exception) {
                _documentState.update { it.copy(isExporting = false) }
                onError(e.message ?: "Export failed")
            }
        }
    }

    /**
     * Cancels ongoing export.
     */
    fun cancelExport() {
        _documentState.update { it.copy(isExporting = false, exportProgress = 0f) }
    }

    // ==================== Helpers ====================

    private fun updateSizeEstimate() {
        viewModelScope.launch(Dispatchers.IO) {
            val state = _documentState.value
            val settings = _exportSettings.value

            if (state.pages.isEmpty()) {
                _estimatedSize.value = "~0 KB"
                return@launch
            }

            val quality = when (settings.quality) {
                ExportQuality.LOW -> CompressionEngine.Quality.LOW
                ExportQuality.MEDIUM -> CompressionEngine.Quality.MEDIUM
                ExportQuality.HIGH -> CompressionEngine.Quality.HIGH
            }

            val size = CompressionEngine.estimateOutputSize(
                imagePaths = state.pages.map { it.imagePath },
                quality = quality
            )

            _estimatedSize.value = CompressionEngine.formatSize(size)
        }
    }

    /**
     * Gets the image path for a page index.
     */
    fun getPageImagePath(index: Int): String? {
        return _documentState.value.pages.getOrNull(index)?.imagePath
    }

    /**
     * Generates a temporary PDF for preview purposes.
     */
    fun generatePreviewPdf(onReady: (String) -> Unit, onError: (String) -> Unit) {
        if (_documentState.value.isExporting) return

        viewModelScope.launch {
            val state = _documentState.value
            val settings = _exportSettings.value

            if (state.pages.isEmpty()) {
                onError("No pages to preview")
                return@launch
            }

            _documentState.update { it.copy(isExporting = true, exportProgress = 0f) }

            try {
                // Create temp file for preview
                val previewFile = File(context.cacheDir, "preview_temp.pdf")
                
                val pageData = state.pages.map { page ->
                    PdfGenerator.PageData(
                        imagePath = page.imagePath,
                        rotation = page.rotation
                    )
                }

                val quality = when (settings.quality) {
                    ExportQuality.LOW -> CompressionEngine.Quality.LOW
                    ExportQuality.MEDIUM -> CompressionEngine.Quality.MEDIUM
                    ExportQuality.HIGH -> CompressionEngine.Quality.HIGH
                }

                val result = pdfGenerator.generatePdf(
                    pages = pageData,
                    outputFile = previewFile,
                    quality = quality,
                    addWatermark = settings.addWatermark,
                    pageSize = settings.pageSize,
                    orientation = settings.orientation,
                    addMargins = settings.addMargins,
                    onProgress = { progress ->
                        _documentState.update { it.copy(exportProgress = progress) }
                    }
                )

                when (result) {
                    is PdfGenerator.GenerationResult.Success -> {
                        _documentState.update { it.copy(isExporting = false, exportProgress = 1f) }
                        onReady(result.file.absolutePath)
                    }
                    is PdfGenerator.GenerationResult.Error -> {
                        _documentState.update { it.copy(isExporting = false) }
                        onError(result.message)
                    }
                }
            } catch (e: Exception) {
                _documentState.update { it.copy(isExporting = false) }
                onError(e.message ?: "Preview failed")
            }
        }
    }

    /**
     * Gets all page image paths.
     */
    fun getAllPagePaths(): List<String> {
        return _documentState.value.pages.map { it.imagePath }
    }

    // ==================== Preview Logic ====================

    /**
     * Loads the preview image for a specific page.
     * This prepares the "Base" image (Original -> Downsample -> Crop) so filters can be applied instantly.
     */
    fun loadPreview(pageIndex: Int) {
        if (currentPreviewIndex == pageIndex && cachedCroppedBase != null && !cachedCroppedBase!!.isRecycled) {
            return // Already loaded
        }

        viewModelScope.launch(Dispatchers.IO) {
            val page = _documentState.value.pages.getOrNull(pageIndex) ?: return@launch
            val originalPath = page.originalImagePath
            
            try {
                // 1. Decode Downsampled Original
                val options = android.graphics.BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                android.graphics.BitmapFactory.decodeFile(originalPath, options)
                
                // Calculate sample size for preview (aim for ~1080p width/height for quality/speed balance)
                // Using 1080p ensures it looks sharp on screen but processes much faster than 12MP
                options.inSampleSize = com.image2pdf.utils.MemoryManager.calculateInSampleSize(
                    options.outWidth, options.outHeight, 1080, 1920
                )
                options.inJustDecodeBounds = false
                options.inPreferredConfig = Bitmap.Config.RGB_565 // Save memory
                
                var bitmap = android.graphics.BitmapFactory.decodeFile(originalPath, options) ?: return@launch

                // 2. Apply Crop if needed
                val cropRect = page.cropRect
                if (cropRect != null && cropRect.size == 4) {
                    val w = bitmap.width
                    val h = bitmap.height
                    
                    val left = (cropRect[0] * w).toInt().coerceIn(0, w)
                    val top = (cropRect[1] * h).toInt().coerceIn(0, h)
                    val right = (cropRect[2] * w).toInt().coerceIn(left, w)
                    val bottom = (cropRect[3] * h).toInt().coerceIn(top, h)
                    
                    if (right > left && bottom > top) {
                        val cropped = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
                        if (cropped != bitmap) {
                            bitmap.recycle()
                            bitmap = cropped
                        }
                    }
                }
                
                // Update Cache
                val old = cachedCroppedBase
                cachedCroppedBase = bitmap
                currentPreviewIndex = pageIndex
                old?.recycle() // Recycle AFTER new one is ready
                
                // Initial Emit (Apply current filter)
                updateFilterPreview(page.filter, page.filterIntensity)
                
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Applies filter to the cached preview base instantly.
     * Use this for slider/selection changes.
     */
    fun updateFilterPreview(filter: ImageFilters.FilterType, intensity: Float) {
        viewModelScope.launch(Dispatchers.Default) {
             val base = cachedCroppedBase
             if (base == null || base.isRecycled) return@launch
             
             try {
                 val result = ImageFilters.applyFilter(base, filter, intensity)
                 _previewBitmap.value = result
             } catch (e: Exception) {
                 e.printStackTrace()
             }
        }
    }
    
    /**
     * Clears preview memory. Call when leaving edit screen.
     */
    fun clearPreview() {
        _previewBitmap.value = null
        cachedCroppedBase?.recycle()
        cachedCroppedBase = null
        currentPreviewIndex = -1
    }

    override fun onCleared() {
        super.onCleared()
        clearPreview()
    }
}
