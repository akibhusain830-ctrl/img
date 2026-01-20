
package com.image2pdf.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.image2pdf.utils.PdfFile

fun sharePdf(context: Context, pdf: PdfFile) {
    try {
        val file = pdf.file
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share PDF"))
    } catch (e: Exception) {
        e.printStackTrace()
    }
}
