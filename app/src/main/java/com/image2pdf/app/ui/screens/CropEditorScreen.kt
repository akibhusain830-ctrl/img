package com.image2pdf.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.image2pdf.app.R
import com.image2pdf.app.viewmodel.DocumentViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Simple free-form crop editor screen.
 * User can drag anywhere inside the crop area to move it,
 * or drag the edges/corners to resize.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CropEditorScreen(
    viewModel: DocumentViewModel,
    pageIndex: Int,
    onApply: () -> Unit,
    onBack: () -> Unit
) {
    // CRITICAL: Select the correct page when this screen opens
    // This ensures applyCrop() works on the right page
    LaunchedEffect(pageIndex) {
        viewModel.selectPage(pageIndex)
    }
    
    val documentState by viewModel.documentState.collectAsState()
    val currentPage = documentState.pages.getOrNull(pageIndex)

    // Crop rect bounds (normalized 0-1): left, top, right, bottom
    var cropLeft by remember { mutableFloatStateOf(0.1f) }
    var cropTop by remember { mutableFloatStateOf(0.1f) }
    var cropRight by remember { mutableFloatStateOf(0.9f) }
    var cropBottom by remember { mutableFloatStateOf(0.9f) }

    // Container size in pixels
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    // Initialize from existing crop rect if available
    LaunchedEffect(currentPage?.cropRect) {
        currentPage?.cropRect?.let { rect ->
            if (rect.size == 4) {
                cropLeft = rect[0]
                cropTop = rect[1]
                cropRight = rect[2]
                cropBottom = rect[3]
            }
        }
    }

    fun resetCrop() {
        cropLeft = 0.0f
        cropTop = 0.0f
        cropRight = 1.0f
        cropBottom = 1.0f
    }

    suspend fun saveCrop(pageIndex: Int) {
        val rect = floatArrayOf(cropLeft, cropTop, cropRight, cropBottom)
        viewModel.updateCropRect(rect, pageIndex)
        viewModel.applyCrop(pageIndex)
    }

    var imageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Load image for display
    LaunchedEffect(currentPage?.originalImagePath) {
        val path = currentPage?.originalImagePath
        if (path != null) {
            withContext(Dispatchers.IO) {
                val options = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeFile(path, options)

                options.inSampleSize = com.image2pdf.utils.MemoryManager.calculateInSampleSize(
                    options.outWidth, options.outHeight, 1080, 1920
                )
                options.inJustDecodeBounds = false
                options.inPreferredConfig = Bitmap.Config.RGB_565

                imageBitmap = BitmapFactory.decodeFile(path, options)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.crop_adjust)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { resetCrop() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset")
                    }
                }
            )
        },
        bottomBar = {
            val scope = rememberCoroutineScope()
            var isApplying by remember { mutableStateOf(false) }
            
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { resetCrop() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !isApplying
                    ) {
                        Text(stringResource(R.string.crop_reset))
                    }
                    Button(
                        onClick = {
                            if (!isApplying) {
                                isApplying = true
                                scope.launch {
                                    saveCrop(pageIndex)
                                    // Only navigate after processing is complete
                                    onApply()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        enabled = !isApplying
                    ) {
                        if (isApplying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Applying...")
                        } else {
                            Text(stringResource(R.string.crop_apply))
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .onSizeChanged { containerSize = it }
            ) {
                val viewWidth = containerSize.width.toFloat()
                val viewHeight = containerSize.height.toFloat()

                // Display image
                val bitmap = imageBitmap
                if (bitmap != null && !bitmap.isRecycled) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Document",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }

                if (viewWidth > 0 && viewHeight > 0) {
                    // Draw crop overlay and handle drag gestures
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    
                                    val x = change.position.x / viewWidth
                                    val y = change.position.y / viewHeight
                                    
                                    val edgeThreshold = 0.05f
                                    val leftEdge = (x - cropLeft).let { kotlin.math.abs(it) } < edgeThreshold
                                    val rightEdge = (x - cropRight).let { kotlin.math.abs(it) } < edgeThreshold
                                    val topEdge = (y - cropTop).let { kotlin.math.abs(it) } < edgeThreshold
                                    val bottomEdge = (y - cropBottom).let { kotlin.math.abs(it) } < edgeThreshold
                                    
                                    val deltaX = dragAmount.x / viewWidth
                                    val deltaY = dragAmount.y / viewHeight
                                    
                                    val minSize = 0.1f
                                    
                                    when {
                                        // Corner drags
                                        leftEdge && topEdge -> {
                                            cropLeft = (cropLeft + deltaX).coerceIn(0f, cropRight - minSize)
                                            cropTop = (cropTop + deltaY).coerceIn(0f, cropBottom - minSize)
                                        }
                                        rightEdge && topEdge -> {
                                            cropRight = (cropRight + deltaX).coerceIn(cropLeft + minSize, 1f)
                                            cropTop = (cropTop + deltaY).coerceIn(0f, cropBottom - minSize)
                                        }
                                        leftEdge && bottomEdge -> {
                                            cropLeft = (cropLeft + deltaX).coerceIn(0f, cropRight - minSize)
                                            cropBottom = (cropBottom + deltaY).coerceIn(cropTop + minSize, 1f)
                                        }
                                        rightEdge && bottomEdge -> {
                                            cropRight = (cropRight + deltaX).coerceIn(cropLeft + minSize, 1f)
                                            cropBottom = (cropBottom + deltaY).coerceIn(cropTop + minSize, 1f)
                                        }
                                        // Edge drags
                                        leftEdge -> {
                                            cropLeft = (cropLeft + deltaX).coerceIn(0f, cropRight - minSize)
                                        }
                                        rightEdge -> {
                                            cropRight = (cropRight + deltaX).coerceIn(cropLeft + minSize, 1f)
                                        }
                                        topEdge -> {
                                            cropTop = (cropTop + deltaY).coerceIn(0f, cropBottom - minSize)
                                        }
                                        bottomEdge -> {
                                            cropBottom = (cropBottom + deltaY).coerceIn(cropTop + minSize, 1f)
                                        }
                                        // Inside - move entire crop area
                                        x in cropLeft..cropRight && y in cropTop..cropBottom -> {
                                            val newLeft = (cropLeft + deltaX).coerceIn(0f, 1f - (cropRight - cropLeft))
                                            val newTop = (cropTop + deltaY).coerceIn(0f, 1f - (cropBottom - cropTop))
                                            val width = cropRight - cropLeft
                                            val height = cropBottom - cropTop
                                            cropLeft = newLeft
                                            cropTop = newTop
                                            cropRight = newLeft + width
                                            cropBottom = newTop + height
                                        }
                                    }
                                }
                            }
                    ) {
                        val left = cropLeft * viewWidth
                        val top = cropTop * viewHeight
                        val right = cropRight * viewWidth
                        val bottom = cropBottom * viewHeight

                        // Darken area outside crop
                        drawRect(
                            color = Color.Black.copy(alpha = 0.6f),
                            topLeft = Offset(0f, 0f),
                            size = androidx.compose.ui.geometry.Size(viewWidth, top)
                        )
                        drawRect(
                            color = Color.Black.copy(alpha = 0.6f),
                            topLeft = Offset(0f, bottom),
                            size = androidx.compose.ui.geometry.Size(viewWidth, viewHeight - bottom)
                        )
                        drawRect(
                            color = Color.Black.copy(alpha = 0.6f),
                            topLeft = Offset(0f, top),
                            size = androidx.compose.ui.geometry.Size(left, bottom - top)
                        )
                        drawRect(
                            color = Color.Black.copy(alpha = 0.6f),
                            topLeft = Offset(right, top),
                            size = androidx.compose.ui.geometry.Size(viewWidth - right, bottom - top)
                        )

                        // Draw crop border
                        drawRect(
                            color = Color.White,
                            topLeft = Offset(left, top),
                            size = androidx.compose.ui.geometry.Size(right - left, bottom - top),
                            style = Stroke(width = 3f)
                        )

                        // Draw grid lines (rule of thirds)
                        val thirdW = (right - left) / 3
                        val thirdH = (bottom - top) / 3
                        drawLine(Color.White.copy(alpha = 0.4f), Offset(left + thirdW, top), Offset(left + thirdW, bottom), 1f)
                        drawLine(Color.White.copy(alpha = 0.4f), Offset(left + thirdW * 2, top), Offset(left + thirdW * 2, bottom), 1f)
                        drawLine(Color.White.copy(alpha = 0.4f), Offset(left, top + thirdH), Offset(right, top + thirdH), 1f)
                        drawLine(Color.White.copy(alpha = 0.4f), Offset(left, top + thirdH * 2), Offset(right, top + thirdH * 2), 1f)

                        // Draw corner handles
                        val handleRadius = 12f
                        val corners = listOf(
                            Offset(left, top),
                            Offset(right, top),
                            Offset(right, bottom),
                            Offset(left, bottom)
                        )
                        corners.forEach { corner ->
                            drawCircle(Color.White, handleRadius + 2f, corner)
                            drawCircle(Color(0xFF2563EB), handleRadius, corner)
                        }

                        // Draw edge handles (mid-points)
                        val midpoints = listOf(
                            Offset((left + right) / 2, top),
                            Offset(right, (top + bottom) / 2),
                            Offset((left + right) / 2, bottom),
                            Offset(left, (top + bottom) / 2)
                        )
                        midpoints.forEach { mid ->
                            drawCircle(Color.White, 8f, mid)
                            drawCircle(Color(0xFF2563EB), 6f, mid)
                        }
                    }
                }
            }
        }
    }
}
