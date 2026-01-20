package com.image2pdf.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.image2pdf.app.R
import com.image2pdf.utils.FileManager
import com.image2pdf.utils.PdfFile
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * Quick Action data class for the grid items
 */
data class QuickAction(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val iconTint: Color,
    val backgroundColor: Color
)

/**
 * Home screen - redesigned with Quick Action Grid and Bottom Navigation
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onRecentPdfClick: (PdfFile) -> Unit,
    onQuickAction: ((String) -> Unit)? = null // New callback for quick actions
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var recentPdfs by remember { mutableStateOf<List<PdfFile>>(emptyList()) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Home, 1 = Files
    var showSearchDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showContactDialog by remember { mutableStateOf(false) }
    
    // Delete Confirmation State
    var showDeleteDialog by remember { mutableStateOf(false) }
    var pdfToDelete by remember { mutableStateOf<PdfFile?>(null) }
  // Quick actions grid data - Only 4 core tools (10/10 quality focus)
    val quickActions = remember {
        listOf(
            QuickAction("image_to_pdf", "Image to PDF", Icons.Outlined.PictureAsPdf, Color(0xFFFF6B6B), Color(0xFF3D2A2A)),
            QuickAction("smart_scan", "Smart Scan", Icons.Outlined.DocumentScanner, Color(0xFF4ECDC4), Color(0xFF2A3D3B)),
            QuickAction("compress", "Compress", Icons.Outlined.Compress, Color(0xFFFF6B9D), Color(0xFF3D2A35)),
            QuickAction("merge_pdf", "Merge PDF", Icons.Outlined.MergeType, Color(0xFF7EC8E3), Color(0xFF2A353D))
        )
    }

    // Load recent PDFs
    LaunchedEffect(Unit) {
        scope.launch {
            recentPdfs = FileManager.getRecentPdfs(context, limit = 20)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Home",
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp
                    )
                },
                actions = {
                    IconButton(onClick = { showSearchDialog = true }) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.home_search))
                    }
                    IconButton(onClick = { showContactDialog = true }) {
                        Icon(Icons.Outlined.Email, contentDescription = stringResource(R.string.home_contact_support))
                    }
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.home_settings))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            // Bottom Navigation with FAB
            BottomNavBar(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it },
                onFabClick = {
                    // FAB opens gallery picker (main action)
                    onGalleryClick()
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (selectedTab == 0) {
                // HOME VIEW
                // Quick Action Grid (2x4)
                QuickActionGrid(
                    actions = quickActions,
                    onActionClick = { action ->
                        when (action.id) {
                            "image_to_pdf" -> onGalleryClick()
                            "smart_scan" -> onCameraClick()
                            else -> onQuickAction?.invoke(action.id)
                        }
                    }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Recent Files Section
                RecentFilesSection(
                    pdfs = recentPdfs.take(5), // Show fewer in Home view
                    onPdfClick = onRecentPdfClick,
                    onShare = { pdf -> sharePdf(context, pdf) },
                    onDelete = { pdf ->
                        pdfToDelete = pdf
                        showDeleteDialog = true
                    }
                )
            } else {
                // FILES VIEW (Tab 1)
                // Full list of files
                RecentFilesSection(
                    pdfs = recentPdfs,
                    onPdfClick = onRecentPdfClick,
                    onShare = { pdf -> sharePdf(context, pdf) },
                    onDelete = { pdf ->
                        pdfToDelete = pdf
                        showDeleteDialog = true
                    }
                )
            }
        }
    }

    // Delete Confirmation Dialog
    if (showDeleteDialog && pdfToDelete != null) {
        AlertDialog(
            onDismissRequest = { 
                showDeleteDialog = false
                pdfToDelete = null
            },
            title = { Text(stringResource(R.string.home_delete_title)) },
            text = { Text(stringResource(R.string.home_delete_msg, pdfToDelete?.name ?: "")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pdf = pdfToDelete
                        if (pdf != null) {
                            try {
                                if (pdf.file.delete()) {
                                    android.widget.Toast.makeText(context, "Deleted: ${pdf.name}", android.widget.Toast.LENGTH_SHORT).show()
                                    // Refresh list
                                    scope.launch {
                                        recentPdfs = FileManager.getRecentPdfs(context, limit = 20)
                                    }
                                }
                            } catch (e: Exception) {
                                android.widget.Toast.makeText(context, "Failed to delete", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        showDeleteDialog = false
                        pdfToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.home_delete_title))
                }
            },
            dismissButton = {
                TextButton(onClick = { 
                    showDeleteDialog = false 
                    pdfToDelete = null
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Contact Dialog
    if (showContactDialog) {
        AlertDialog(
            onDismissRequest = { showContactDialog = false },
            title = { Text(stringResource(R.string.home_contact_support)) },
            text = {
                Text(stringResource(R.string.settings_contact_support) + "\ngamearcade199@gmail.com")
            },
            confirmButton = {
                Button(onClick = {
                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                        data = android.net.Uri.parse("mailto:gamearcade199@gmail.com")
                        putExtra(Intent.EXTRA_SUBJECT, "PixScan Support Request")
                    }
                    try {
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        android.widget.Toast.makeText(context, context.getString(R.string.settings_email_no_app), android.widget.Toast.LENGTH_SHORT).show()
                    }
                    showContactDialog = false
                }) {
                    Icon(Icons.Default.Email, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_contact_support))
                }
            },
            dismissButton = {
                TextButton(onClick = { showContactDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }


    // Search Dialog
    if (showSearchDialog) {
        AlertDialog(
            onDismissRequest = { 
                showSearchDialog = false
                searchQuery = ""
            },
            title = { Text(stringResource(R.string.home_search_title)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text(stringResource(R.string.home_search_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Show filtered results
                    val filteredPdfs = recentPdfs.filter { 
                        it.name.contains(searchQuery, ignoreCase = true) 
                    }.take(5)
                    
                    filteredPdfs.forEach { pdf ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onRecentPdfClick(pdf)
                                    showSearchDialog = false
                                    searchQuery = ""
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                tint = Color(0xFFE53935),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = pdf.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    
                    if (searchQuery.isNotEmpty() && filteredPdfs.isEmpty()) {
                        Text(
                            text = stringResource(R.string.home_no_results),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { 
                    showSearchDialog = false
                    searchQuery = ""
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

/**
 * Quick Action Grid - Single row of 4 tools
 */
@Composable
private fun QuickActionGrid(
    actions: List<QuickAction>,
    onActionClick: (QuickAction) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        actions.forEach { action ->
            QuickActionItem(
                action = action,
                onClick = { onActionClick(action) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Single Quick Action item
 */
@Composable
private fun QuickActionItem(
    action: QuickAction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(action.backgroundColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = action.icon,
                contentDescription = action.title,
                tint = action.iconTint,
                modifier = Modifier.size(28.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = action.title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 11.sp
        )
    }
}

/**
 * Recent Files Section with header and list
 */
// Sort Options
enum class SortOption { Date, Name, Size }

@Composable
private fun RecentFilesSection(
    pdfs: List<PdfFile>,
    onPdfClick: (PdfFile) -> Unit,
    onShare: (PdfFile) -> Unit,
    onDelete: (PdfFile) -> Unit
) {
    var sortOption by remember { mutableStateOf(SortOption.Date) }
    var showSortMenu by remember { mutableStateOf(false) }
    
    // Sort logic
    val sortedPdfs = remember(pdfs, sortOption) {
        when (sortOption) {
            SortOption.Date -> pdfs.sortedByDescending { it.file.lastModified() }
            SortOption.Name -> pdfs.sortedWith(compareBy<PdfFile> { it.name.lowercase() }.thenByDescending { it.file.lastModified() })
            SortOption.Size -> pdfs.sortedWith(compareBy<PdfFile> { it.file.length() }.thenByDescending { it.file.lastModified() })
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Section header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "All (${pdfs.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(
                            Icons.Default.Sort,
                            contentDescription = stringResource(R.string.home_sort),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.home_sort_date)) },
                            onClick = { sortOption = SortOption.Date; showSortMenu = false },
                            leadingIcon = { if (sortOption == SortOption.Date) Icon(Icons.Default.Check, null) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.home_sort_name)) },
                            onClick = { sortOption = SortOption.Name; showSortMenu = false },
                            leadingIcon = { if (sortOption == SortOption.Name) Icon(Icons.Default.Check, null) }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.home_sort_size)) },
                            onClick = { sortOption = SortOption.Size; showSortMenu = false },
                            leadingIcon = { if (sortOption == SortOption.Size) Icon(Icons.Default.Check, null) }
                        )
                    }
                }
            }
        }

        // Files list
        if (sortedPdfs.isEmpty()) {
            // Empty state
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.home_empty_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.home_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sortedPdfs) { pdf ->
                    RecentPdfCard(
                        pdf = pdf,
                        onClick = { onPdfClick(pdf) },
                        onShare = { onShare(pdf) },
                        onDelete = { onDelete(pdf) }
                    )
                }
                // Bottom spacing for FAB
                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }
    }
}

@Composable
private fun RecentPdfCard(
    pdf: PdfFile,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
    val context = LocalContext.current
    var thumbnail by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    
    // Generate thumbnail asynchronously
    LaunchedEffect(pdf.file) {
        val cached = com.image2pdf.utils.FileManager.getThumbnailFromCache(pdf.file.absolutePath)
        if (cached != null) {
            thumbnail = cached
            return@LaunchedEffect
        }

        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                // Use PdfRenderer to render first page
                val fileDescriptor = android.os.ParcelFileDescriptor.open(
                    pdf.file, 
                    android.os.ParcelFileDescriptor.MODE_READ_ONLY
                )
                val renderer = android.graphics.pdf.PdfRenderer(fileDescriptor)
                if (renderer.pageCount > 0) {
                    val page = renderer.openPage(0)
                    val width = 100
                    val height = (width * page.height / page.width.toFloat()).toInt()
                    val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    
                    thumbnail = bitmap
                    com.image2pdf.utils.FileManager.putThumbnailInCache(pdf.file.absolutePath, bitmap)
                }
                renderer.close()
                fileDescriptor.close()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // PDF Thumbnail
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    androidx.compose.foundation.Image(
                        bitmap = thumbnail!!.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else {
                    Icon(
                        Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // File info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pdf.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${dateFormat.format(pdf.file.lastModified())} • ${pdf.formattedSize}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Action buttons
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        Icons.Outlined.Share,
                        contentDescription = stringResource(R.string.success_share_button),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.home_delete_title),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Bottom Navigation Bar with centered FAB
 */
@Composable
private fun BottomNavBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onFabClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(80.dp)
    ) {
        // Navigation bar background
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(64.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Home tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onTabSelected(0) }
                        .padding(vertical = 8.dp)
                ) {
                    Icon(
                        if (selectedTab == 0) Icons.Filled.Home else Icons.Outlined.Home,
                        contentDescription = "Home",
                        tint = if (selectedTab == 0) 
                            MaterialTheme.colorScheme.primary 
                        else 
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Home",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedTab == 0) 
                            MaterialTheme.colorScheme.primary 
                        else 
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Spacer for FAB
                Spacer(modifier = Modifier.weight(1f))

                // Files tab - Now properly highlights and shows all files
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onTabSelected(1) }
                        .padding(vertical = 8.dp)
                ) {
                    Icon(
                        if (selectedTab == 1) Icons.Filled.Folder else Icons.Outlined.Folder,
                        contentDescription = "Files",
                        tint = if (selectedTab == 1) 
                            MaterialTheme.colorScheme.primary 
                        else 
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Files",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedTab == 1) 
                            MaterialTheme.colorScheme.primary 
                        else 
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Centered FAB
        FloatingActionButton(
            onClick = onFabClick,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(56.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            shape = CircleShape
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.home_add),
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
