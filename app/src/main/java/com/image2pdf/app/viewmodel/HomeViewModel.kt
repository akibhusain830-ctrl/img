package com.image2pdf.app.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.image2pdf.app.R
import com.image2pdf.utils.FileManager
import com.image2pdf.utils.PdfFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel for HomeScreen logic.
 */
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext

    private val _recentPdfs = MutableStateFlow<List<PdfFile>>(emptyList())
    val recentPdfs: StateFlow<List<PdfFile>> = _recentPdfs.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        loadRecentPdfs()
    }

    fun loadRecentPdfs() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                _recentPdfs.value = FileManager.getRecentPdfs(context, limit = 20)
            } catch (e: Exception) {
                Log.e("HomeViewModel", "Error loading recent PDFs", e)
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun deletePdf(pdf: PdfFile) {
        viewModelScope.launch {
            if (FileManager.deletePdf(pdf.file)) {
                // Refresh list
                loadRecentPdfs()
            }
        }
    }
    
    fun sendSupportEmail() {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:gamearcade199@gmail.com")
            putExtra(Intent.EXTRA_SUBJECT, "PixScan Support Request")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
             context.startActivity(intent)
        } catch (e: Exception) {
             android.widget.Toast.makeText(context, context.getString(R.string.settings_email_no_app), android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
