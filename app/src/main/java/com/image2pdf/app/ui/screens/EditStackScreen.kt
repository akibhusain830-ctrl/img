package com.image2pdf.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.image2pdf.app.R
import com.image2pdf.app.viewmodel.DocumentViewModel
import com.image2pdf.core.ImageFilters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Edit stack screen with integrated filter carousel.
 * Filters are shown by default - no need to click to see them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditStackScreen(
    viewModel: DocumentViewModel,
    onCropPage: (Int) -> Unit,
    onNext: () -> Unit,
    onAddFromCamera: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val documentState by viewModel.documentState.collectAsState()
    val previewBitmap by viewModel.previewBitmap.collectAsState()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAdjustSlider by remember { mutableStateOf(false) }

    // Load preview when page changes
    LaunchedEffect(documentState.selectedPageIndex) {
        viewModel.loadPreview(documentState.selectedPageIndex)
    }

    // Current selected filter
    val currentPage = documentState.selectedPage
    var selectedFilter by remember(currentPage?.filter) { 
        mutableStateOf(currentPage?.filter ?: ImageFilters.FilterType.ORIGINAL)
    }
    
    // Filter thumbnails
    var filterThumbnails by remember { mutableStateOf<Map<ImageFilters.FilterType, Bitmap>>(emptyMap()) }
    var isLoadingThumbnails by remember { mutableStateOf(false) }
    
    // All 10 filters
    val filters = remember {
        listOf(
            ImageFilters.FilterType.ORIGINAL,
            ImageFilters.FilterType.BLACK_WHITE,
            ImageFilters.FilterType.BW2,
            ImageFilters.FilterType.DOCS,
            ImageFilters.FilterType.IMAGE,
            ImageFilters.FilterType.SUPER,
            ImageFilters.FilterType.ENHANCE,
            ImageFilters.FilterType.ENHANCE2,
            ImageFilters.FilterType.GRAYSCALE,
            ImageFilters.FilterType.INVERT
        )
    }

    // Gallery picker for adding more pages
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(50)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            viewModel.addPagesFromGallery(uris)
        }
    }
    
    // Generate filter thumbnails when page changes
    LaunchedEffect(currentPage?.originalImagePath) {
        val path = currentPage?.originalImagePath ?: return@LaunchedEffect
        isLoadingThumbnails = true
        
        withContext(Dispatchers.IO) {
            try {
                val file = File(path)
                if (file.exists()) {
                    // Load tiny thumbnail for filter previews
                    val options = BitmapFactory.Options().apply {
                        inJustDecodeBounds = true
                    }
                    BitmapFactory.decodeFile(file.absolutePath, options)
                    
                    options.inSampleSize = maxOf(options.outWidth / 60, options.outHeight / 80)
                    options.inJustDecodeBounds = false
                    options.inPreferredConfig = Bitmap.Config.RGB_565
                    
                    val tinyBitmap = BitmapFactory.decodeFile(file.absolutePath, options)
                    
                    // Generate thumbnails for each filter
                    val thumbnails = mutableMapOf<ImageFilters.FilterType, Bitmap>()
                    filters.forEach { filter ->
                        thumbnails[filter] = if (filter == ImageFilters.FilterType.ORIGINAL) {
                            tinyBitmap
                        } else {
                            ImageFilters.applyFilter(tinyBitmap, filter)
                        }
                    }
                    filterThumbnails = thumbnails
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            isLoadingThumbnails = false
        }
    }
    
    // Apply filter when selected (Save to disk)
    LaunchedEffect(selectedFilter) {
        // Apply instantly to preview first
        viewModel.updateFilterPreview(selectedFilter, currentPage?.filterIntensity ?: 1f)
        
        // Then save to disk if confirmed difference
        if (documentState.hasPages && selectedFilter != currentPage?.filter) {
            viewModel.applyFilter(selectedFilter, documentState.selectedPageIndex)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text("${stringResource(R.string.edit_pages)} (${documentState.pageCount})")
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { galleryLauncher.launch(ActivityResultContracts.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Icon(Icons.Default.Add, contentDescription = "Add page")
                    }
                }
            )
        }
    ) { paddingValues ->
        if (documentState.hasPages) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                // Main preview
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1A1B2E)),
                    contentAlignment = Alignment.Center
                ) {
                    currentPage?.let { page ->
                        val context = LocalContext.current
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            // Show Preview if available (Instant)
                            if (previewBitmap != null) {
                                Image(
                                    bitmap = previewBitmap!!.asImageBitmap(),
                                    contentDescription = "Preview",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationZ = page.rotation.toFloat() },
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                // Fallback to file (Slow but reliable)
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(File(page.imagePath))
                                        .diskCachePolicy(CachePolicy.DISABLED)
                                        .memoryCachePolicy(CachePolicy.DISABLED)
                                        .memoryCacheKey("${page.imagePath}_${page.filter}_${System.currentTimeMillis()}")
                                        .build(),
                                    contentDescription = "Page ${documentState.selectedPageIndex + 1}",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationZ = page.rotation.toFloat() },
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }

                // Page thumbnails strip
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(documentState.pages) { index, page ->
                        PageThumbnail(
                            pageNumber = index + 1,
                            imagePath = page.imagePath,
                            isSelected = index == documentState.selectedPageIndex,
                            onClick = { viewModel.selectPage(index) }
                        )
                    }

                    // Add page button
                    item {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .clickable { galleryLauncher.launch(ActivityResultContracts.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Add",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                
                // Filter carousel - SHOWN BY DEFAULT
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 8.dp)
                ) {
                    // SLIDER FOR INTENSITY (Adjust)
                    androidx.compose.animation.AnimatedVisibility(visible = showAdjustSlider) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Filter Intensity",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            // Local slider state to prevent jitter
                            var sliderValue by remember(currentPage?.filterIntensity) { mutableFloatStateOf(currentPage?.filterIntensity ?: 1f) }
                            
                            Slider(
                                value = sliderValue,
                                onValueChange = { 
                                    sliderValue = it
                                    // Instant Preview Update
                                    viewModel.updateFilterPreview(selectedFilter, it)
                                },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                ),
                                onValueChangeFinished = {
                                    // Save to disk only when user releases slider
                                    val finalValue = sliderValue
                                    scope.launch {
                                        viewModel.updateFilterIntensity(finalValue, documentState.selectedPageIndex)
                                        viewModel.applyFilter(selectedFilter, documentState.selectedPageIndex)
                                    }
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        filters.forEach { filter ->
                            FilterThumbnailItem(
                                filter = filter,
                                thumbnail = filterThumbnails[filter],
                                isSelected = selectedFilter == filter,
                                onClick = { selectedFilter = filter }
                            )
                        }
                    }
                }

                // Action buttons row (Scrollable to prevent wrapping)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ActionButton(
                        icon = Icons.Default.ArrowBack,
                        label = "Left",
                        onClick = { 
                            val current = documentState.selectedPageIndex
                            if (current > 0) viewModel.movePage(current, current - 1)
                        },
                        enabled = documentState.hasPages && documentState.selectedPageIndex > 0
                    )
                    ActionButton(
                        icon = Icons.Default.ArrowForward,
                        label = "Right",
                        onClick = { 
                            val current = documentState.selectedPageIndex
                            if (current < documentState.pages.size - 1) viewModel.movePage(current, current + 1)
                        },
                        enabled = documentState.hasPages && documentState.selectedPageIndex < documentState.pages.size - 1
                    )
                    ActionButton(
                        icon = Icons.Default.Crop,
                        label = stringResource(R.string.edit_crop),
                        onClick = { onCropPage(documentState.selectedPageIndex) },
                        enabled = documentState.hasPages
                    )
                    ActionButton(
                        icon = Icons.Outlined.Rotate90DegreesCw,
                        label = stringResource(R.string.edit_rotate),
                        onClick = { viewModel.rotateCurrentPage() },
                        enabled = documentState.hasPages
                    )
                    // ADJUST BUTTON
                    ActionButton(
                        icon = Icons.Default.Tune,
                        label = "Adjust",
                        onClick = { showAdjustSlider = !showAdjustSlider },
                        tint = if (showAdjustSlider) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        enabled = documentState.hasPages
                    )
                    ActionButton(
                        icon = Icons.Outlined.Delete,
                        label = stringResource(R.string.edit_delete),
                        onClick = { showDeleteDialog = true },
                        tint = MaterialTheme.colorScheme.error,
                        enabled = documentState.hasPages
                    )
                }

                // Next button
                Button(
                    onClick = onNext,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp)
                        .navigationBarsPadding()
                        .height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    enabled = documentState.hasPages
                ) {
                    Text(
                        text = stringResource(R.string.edit_next),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(Icons.Default.ArrowForward, contentDescription = null)
                }
            }
        } else {
            // Empty state
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.Image,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.error_no_images),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = onAddFromCamera) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Add Pages")
                }
            }
        }
    }

    // Delete confirmation dialog
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.edit_delete)) },
            text = { Text(stringResource(R.string.edit_delete_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removePage(documentState.selectedPageIndex)
                        showDeleteDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(8.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (enabled) tint else tint.copy(alpha = 0.38f),
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) tint else tint.copy(alpha = 0.38f)
        )
    }
}

@Composable
private fun PageThumbnail(
    pageNumber: Int,
    imagePath: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(8.dp)
            )
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (imagePath.isNotEmpty()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(File(imagePath))
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .memoryCacheKey(imagePath)
                    .build(),
                contentDescription = "Page $pageNumber",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                text = "$pageNumber",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FilterThumbnailItem(
    filter: ImageFilters.FilterType,
    thumbnail: Bitmap?,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(
                    width = if (isSelected) 3.dp else 0.dp, // Thicker border
                    color = if (isSelected) Color(0xFF6200EE) else Color.Transparent, // HARDCODED PURPLE as requested
                    shape = RoundedCornerShape(8.dp)
                )
                .background(Color(0xFF2D2E45)),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnail != null && !thumbnail.isRecycled) {
                Image(
                    bitmap = thumbnail.asImageBitmap(),
                    contentDescription = filter.displayName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = filter.displayName,
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}
