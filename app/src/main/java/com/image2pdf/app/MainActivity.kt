package com.image2pdf.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.image2pdf.app.ui.navigation.PixScanNavHost
import com.image2pdf.app.ui.theme.PixScanTheme
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Main activity for PixScan.
 * Single-activity architecture with Jetpack Compose navigation.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val consentManager = com.image2pdf.ads.GoogleConsentManager(this)

        // Show loading screen initially (optional, but good UX)
        // For now, we rely on the Splash screen logic if any, or just show content
        
        // Clear temp files on startup to reclaim space
        lifecycleScope.launch(Dispatchers.IO) {
            com.image2pdf.utils.FileManager.clearTempFiles(applicationContext)
        }

        consentManager.gatherConsent(this) { canRequestAds ->
            // Proceed to UI
            setContent {
                PixScanTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        // Initialize ads if consent allowed
                        if (canRequestAds) {
                            (application as PixScanApplication).adManager.initializeMobileAds()
                        }
                        
                        // Start billing connection early for auto-restore
                        (application as PixScanApplication).billingManager.connect()
                        
                        PixScanNavHost()
                    }
                }
            }
        }
    }
}
