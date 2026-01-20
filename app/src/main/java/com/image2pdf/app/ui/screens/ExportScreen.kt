package com.image2pdf.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.image2pdf.app.R
import com.image2pdf.app.data.ExportQuality
import com.image2pdf.app.viewmodel.DocumentViewModel
import com.image2pdf.utils.PreferencesManager

/**
 * Export screen redesigned as bottom sheet style with settings.
 * Watermark system REMOVED - no watermark functionality.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportScreen(
    viewModel: DocumentViewModel,
    onExport: () -> Unit,
    onPurchase: () -> Unit,
    onBack: () -> Unit,
    onInterstitialAd: (() -> Unit) -> Unit = { it() } // Default executes immediately
) {
    val context = LocalContext.current
    val exportSettings by viewModel.exportSettings.collectAsState()
    val documentState by viewModel.documentState.collectAsState()


    // Local UI state for dialogs
    var showCompressionDropdown by remember { mutableStateOf(false) }
    var showPageSizeDropdown by remember { mutableStateOf(false) }
    var showOrientationDropdown by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }

    // Filename is typed, so keep local state sync
    var filename by remember { mutableStateOf(exportSettings.filename) }
    LaunchedEffect(filename) {
        viewModel.setFilename(filename)
    }

    // Helper for display strings - FIXED: Labels now match actual behavior
    val compressionDisplay = when (exportSettings.quality) {
        ExportQuality.LOW -> "Low Quality (Smallest Size)"
        ExportQuality.MEDIUM -> "Medium Quality"
        ExportQuality.HIGH -> "High Quality (Largest Size)"
    }

    val pageSizeDisplay = exportSettings.pageSize.displayName

    val orientationDisplay = when (exportSettings.orientation) {
        com.image2pdf.core.PdfGenerator.Orientation.PORTRAIT -> "Portrait"
        com.image2pdf.core.PdfGenerator.Orientation.LANDSCAPE -> "Landscape"
        com.image2pdf.core.PdfGenerator.Orientation.AUTO -> "Auto"
    }

    // Password input state
    var passwordInput by remember { mutableStateOf(exportSettings.password ?: "") }
    var showPassword by remember { mutableStateOf(false) }

    // Password Protection Dialog
    if (showPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("Set Password") },
            text = {
                Column {
                    Text(
                        text = "Enter a password to protect your PDF. Anyone opening this PDF will need to enter this password.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (showPassword) 
                            androidx.compose.ui.text.input.VisualTransformation.None 
                        else 
                            androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (passwordInput.isNotEmpty() && passwordInput.length < 4) {
                        Text(
                            text = "Password should be at least 4 characters",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { 
                        if (passwordInput.length >= 4) {
                            viewModel.setPassword(passwordInput)
                            showPasswordDialog = false
                        }
                    },
                    enabled = passwordInput.length >= 4
                ) {
                    Text("Set Password")
                }
            },
            dismissButton = {
                TextButton(onClick = { 
                    passwordInput = ""
                    viewModel.setPassword(null)
                    showPasswordDialog = false 
                }) {
                    Text("Remove")
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x80000000)) // Dim background
            .clickable { onBack() } // Click outside to close
    ) {
        // Bottom Sheet content
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(MaterialTheme.colorScheme.surface)
                // PROPERLY CONSUME CLICKS so they don't reach the background dismissal
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {} 
                .padding(20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Convert to PDF",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Filename input
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val focusRequester = remember { FocusRequester() }

                    OutlinedTextField(
                        value = filename,
                        onValueChange = { filename = it },
                        label = { Text("File Name") },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    
                    // Request focus when dialog opens (optional polish)
                    LaunchedEffect(Unit) {
                        // Uncomment if we want auto-focus: 
                        // focusRequester.requestFocus()
                    }
                }
                IconButton(onClick = { filename = "" }) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Password Protection toggle - Opens dialog to set password
            SettingToggleRow(
                icon = Icons.Outlined.Lock,
                title = "Password Protection",
                checked = !exportSettings.password.isNullOrEmpty(),
                onCheckedChange = { enabled ->
                    if (enabled) {
                        showPasswordDialog = true
                    } else {
                        viewModel.setPassword(null)
                        passwordInput = ""
                    }
                }
            )

            // White Margins toggle
            SettingToggleRow(
                icon = Icons.Outlined.BorderOuter,
                title = "White Margins",
                checked = exportSettings.addMargins,
                onCheckedChange = { viewModel.setMargins(it) }
            )

            // Compression Settings dropdown
            SettingDropdownRow(
                icon = Icons.Outlined.Compress,
                title = "Compression Settings",
                value = compressionDisplay,
                hasIndicator = true,
                onClick = { showCompressionDropdown = true }
            )

            // PDF Page Size dropdown
            SettingDropdownRow(
                icon = Icons.Outlined.AspectRatio,
                title = "PDF Page Size",
                value = pageSizeDisplay,
                onClick = { showPageSizeDropdown = true }
            )

            // Orientation dropdown
            SettingDropdownRow(
                icon = Icons.Outlined.ScreenRotation,
                title = "Orientation",
                value = orientationDisplay,
                onClick = { showOrientationDropdown = true }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Preview button
                OutlinedButton(
                    onClick = { 
                        android.widget.Toast.makeText(context, "Generating Preview...", android.widget.Toast.LENGTH_SHORT).show()
                        viewModel.generatePreviewPdf(
                            onReady = { path ->
                                try {
                                    val file = java.io.File(path)
                                    val uri = androidx.core.content.FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "application/pdf")
                                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                    android.widget.Toast.makeText(context, "No PDF viewer found", android.widget.Toast.LENGTH_LONG).show()
                                }
                            },
                            onError = { error: String ->
                                android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text("PREVIEW", fontWeight = FontWeight.SemiBold)
                }

                // Convert button
                Button(
                    onClick = {
                        onInterstitialAd {
                            viewModel.setWatermark(false)
                            viewModel.exportPdf(
                                onComplete = { path: String ->
                                    // Navigation handled by caller observing side effect or passed callback
                                    // In current architecture, we navigate to EXPORT_PROGRESS then SUCCESS
                                    onExport() 
                                },
                                onError = { /* ViewModel handles state */ }
                            )
                            onExport() // Navigate to progress screen immediately
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    enabled = documentState.hasPages
                ) {
                    Text("CONVERT", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        // Dropdown Menus
        DropdownMenu(
            expanded = showCompressionDropdown,
            onDismissRequest = { showCompressionDropdown = false }
        ) {
            DropdownMenuItem(text = { Text("Low Quality (Smallest Size)") }, onClick = { viewModel.setQuality(ExportQuality.LOW); showCompressionDropdown = false })
            DropdownMenuItem(text = { Text("Medium Quality (Balanced)") }, onClick = { viewModel.setQuality(ExportQuality.MEDIUM); showCompressionDropdown = false })
            DropdownMenuItem(text = { Text("High Quality (Largest Size)") }, onClick = { viewModel.setQuality(ExportQuality.HIGH); showCompressionDropdown = false })
        }

        DropdownMenu(
            expanded = showPageSizeDropdown,
            onDismissRequest = { showPageSizeDropdown = false }
        ) {
            // Paper sizes
            Text("Paper Sizes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            DropdownMenuItem(text = { Text(com.image2pdf.core.PdfGenerator.PageSize.A4.displayName) }, onClick = { viewModel.setPageSize(com.image2pdf.core.PdfGenerator.PageSize.A4); showPageSizeDropdown = false })
            DropdownMenuItem(text = { Text(com.image2pdf.core.PdfGenerator.PageSize.A5.displayName) }, onClick = { viewModel.setPageSize(com.image2pdf.core.PdfGenerator.PageSize.A5); showPageSizeDropdown = false })
            DropdownMenuItem(text = { Text(com.image2pdf.core.PdfGenerator.PageSize.LETTER.displayName) }, onClick = { viewModel.setPageSize(com.image2pdf.core.PdfGenerator.PageSize.LETTER); showPageSizeDropdown = false })
            DropdownMenuItem(text = { Text(com.image2pdf.core.PdfGenerator.PageSize.LEGAL.displayName) }, onClick = { viewModel.setPageSize(com.image2pdf.core.PdfGenerator.PageSize.LEGAL); showPageSizeDropdown = false })
            Divider()
            // Photo & Card sizes
            Text("Photo & Card", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            DropdownMenuItem(text = { Text(com.image2pdf.core.PdfGenerator.PageSize.PHOTO_4X6.displayName) }, onClick = { viewModel.setPageSize(com.image2pdf.core.PdfGenerator.PageSize.PHOTO_4X6); showPageSizeDropdown = false })
            DropdownMenuItem(text = { Text(com.image2pdf.core.PdfGenerator.PageSize.ID_CARD.displayName) }, onClick = { viewModel.setPageSize(com.image2pdf.core.PdfGenerator.PageSize.ID_CARD); showPageSizeDropdown = false })
            Divider()
            // Original
            DropdownMenuItem(text = { Text(com.image2pdf.core.PdfGenerator.PageSize.ORIGINAL.displayName) }, onClick = { viewModel.setPageSize(com.image2pdf.core.PdfGenerator.PageSize.ORIGINAL); showPageSizeDropdown = false })
        }

        DropdownMenu(
            expanded = showOrientationDropdown,
            onDismissRequest = { showOrientationDropdown = false }
        ) {
            DropdownMenuItem(text = { Text("Auto") }, onClick = { viewModel.setOrientation(com.image2pdf.core.PdfGenerator.Orientation.AUTO); showOrientationDropdown = false })
            DropdownMenuItem(text = { Text("Portrait") }, onClick = { viewModel.setOrientation(com.image2pdf.core.PdfGenerator.Orientation.PORTRAIT); showOrientationDropdown = false })
            DropdownMenuItem(text = { Text("Landscape") }, onClick = { viewModel.setOrientation(com.image2pdf.core.PdfGenerator.Orientation.LANDSCAPE); showOrientationDropdown = false })
        }
    }
}

/**
 * Setting row with toggle switch
 */
@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

/**
 * Setting row with dropdown arrow
 */
@Composable
private fun SettingDropdownRow(
    icon: ImageVector,
    title: String,
    value: String,
    hasIndicator: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (hasIndicator) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFFFF6B6B)) // Red indicator dot
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
