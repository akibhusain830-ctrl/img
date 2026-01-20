package com.image2pdf.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.image2pdf.app.R
import com.image2pdf.app.viewmodel.DocumentViewModel

/**
 * Export progress screen showing PDF generation status.
 */
@Composable
fun ExportProgressScreen(
    viewModel: DocumentViewModel,
    onComplete: (String) -> Unit,
    onCancel: () -> Unit
) {
    val documentState by viewModel.documentState.collectAsState()

    // Start export when screen appears
    LaunchedEffect(Unit) {
        viewModel.exportPdf(
            onComplete = onComplete,
            onError = { error ->
                // Handle error - go back
                onCancel()
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Progress indicator
            CircularProgressIndicator(
                progress = documentState.exportProgress,
                modifier = Modifier.size(100.dp),
                strokeWidth = 8.dp,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Title
            Text(
                text = stringResource(R.string.export_creating),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Progress text
            val currentPage = (documentState.exportProgress * documentState.pageCount).toInt() + 1
            Text(
                text = stringResource(
                    R.string.export_processing_page,
                    minOf(currentPage, documentState.pageCount),
                    documentState.pageCount
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Percentage
            Text(
                text = "${(documentState.exportProgress * 100).toInt()}%",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(32.dp))

            // Cancel button
            OutlinedButton(
                onClick = {
                    viewModel.cancelExport()
                    onCancel()
                },
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.export_cancel))
            }
        }
    }
}
