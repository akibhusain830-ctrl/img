package com.image2pdf.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Size
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Manages CameraX for document capture.
 * Provides live preview, flash control, and image capture.
 */
class CameraManager(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalyzer: ImageAnalysis? = null

    private val cameraExecutor = Executors.newSingleThreadExecutor()

    companion object {
        private const val TAG = "CameraManager"
        private const val TARGET_RESOLUTION_WIDTH = 1920
        private const val TARGET_RESOLUTION_HEIGHT = 1080
    }

    /**
     * Camera state.
     */
    sealed class CameraState {
        data object Initializing : CameraState()
        data object Ready : CameraState()
        data class Error(val message: String) : CameraState()
    }

    /**
     * Initializes the camera and binds to lifecycle.
     */
    suspend fun initialize(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        onFrameAnalyzed: ((Bitmap) -> Unit)? = null
    ): CameraState = withContext(Dispatchers.Main) {
        try {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

            val provider = suspendCancellableCoroutine { continuation ->
                cameraProviderFuture.addListener({
                    try {
                        continuation.resume(cameraProviderFuture.get())
                    } catch (e: Exception) {
                        continuation.resumeWithException(e)
                    }
                }, ContextCompat.getMainExecutor(context))
            }

            cameraProvider = provider

            // Unbind any existing use cases
            provider.unbindAll()

            // Build preview
            preview = Preview.Builder()
                .setTargetResolution(Size(TARGET_RESOLUTION_WIDTH, TARGET_RESOLUTION_HEIGHT))
                .build()
                .also { it.setSurfaceProvider(previewView.surfaceProvider) }

            // Build image capture
            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setTargetResolution(Size(TARGET_RESOLUTION_WIDTH, TARGET_RESOLUTION_HEIGHT))
                .build()

            // Build image analyzer for live document detection
            if (onFrameAnalyzed != null) {
                imageAnalyzer = ImageAnalysis.Builder()
                    .setTargetResolution(Size(640, 480)) // Lower res for analysis
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analysis ->
                        analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                            val bitmap = imageProxyToBitmap(imageProxy)
                            bitmap?.let { onFrameAnalyzed(it) }
                            imageProxy.close()
                        }
                    }
            }

            // Select back camera
            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            // Bind use cases
            val useCases = mutableListOf<UseCase>(preview!!, imageCapture!!)
            imageAnalyzer?.let { useCases.add(it) }

            camera = provider.bindToLifecycle(
                lifecycleOwner,
                cameraSelector,
                *useCases.toTypedArray()
            )

            CameraState.Ready
        } catch (e: Exception) {
            CameraState.Error("Camera initialization failed: ${e.message}")
        }
    }

    /**
     * Captures a photo and saves to file.
     */
    suspend fun capturePhoto(outputFile: File): Result<File> = withContext(Dispatchers.IO) {
        val capture = imageCapture ?: return@withContext Result.failure(
            IllegalStateException("Camera not initialized")
        )

        suspendCancellableCoroutine { continuation ->
            val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()

            capture.takePicture(
                outputOptions,
                cameraExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        continuation.resume(Result.success(outputFile))
                    }

                    override fun onError(exception: ImageCaptureException) {
                        continuation.resume(Result.failure(exception))
                    }
                }
            )
        }
    }

    /**
     * Captures a photo and returns as Bitmap.
     */
    suspend fun capturePhotoBitmap(): Result<Bitmap> = withContext(Dispatchers.IO) {
        val capture = imageCapture ?: return@withContext Result.failure(
            IllegalStateException("Camera not initialized")
        )

        suspendCancellableCoroutine { continuation ->
            capture.takePicture(
                cameraExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        val bitmap = imageProxyToBitmap(image)
                        image.close()

                        if (bitmap != null) {
                            continuation.resume(Result.success(bitmap))
                        } else {
                            continuation.resume(Result.failure(Exception("Failed to convert image")))
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        continuation.resume(Result.failure(exception))
                    }
                }
            )
        }
    }

    /**
     * Toggles the flash/torch.
     */
    fun toggleFlash(): Boolean {
        val cam = camera ?: return false
        if (!cam.cameraInfo.hasFlashUnit()) return false

        val currentState = cam.cameraInfo.torchState.value == TorchState.ON
        cam.cameraControl.enableTorch(!currentState)
        return !currentState
    }

    /**
     * Sets flash mode.
     */
    fun setFlashMode(enabled: Boolean) {
        camera?.cameraControl?.enableTorch(enabled)
    }

    /**
     * Gets current flash state.
     */
    fun isFlashOn(): Boolean {
        return camera?.cameraInfo?.torchState?.value == TorchState.ON
    }

    /**
     * Checks if flash is available.
     */
    fun hasFlash(): Boolean {
        return camera?.cameraInfo?.hasFlashUnit() ?: false
    }

    /**
     * Shuts down camera resources.
     */
    fun shutdown() {
        cameraProvider?.unbindAll()
        cameraExecutor.shutdown()
    }

    private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        return try {
            val buffer = imageProxy.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)

            var bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

            // Apply rotation if needed
            val rotation = imageProxy.imageInfo.rotationDegrees
            if (rotation != 0 && bitmap != null) {
                val matrix = Matrix()
                matrix.postRotate(rotation.toFloat())
                bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }

            bitmap
        } catch (e: Exception) {
            null
        }
    }
}
