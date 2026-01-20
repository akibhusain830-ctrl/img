package com.image2pdf.app

import android.app.Application
import com.image2pdf.ads.AdManager
import com.image2pdf.billing.BillingManager
import com.image2pdf.utils.MemoryManager

/**
 * Application class for PixScan.
 * Initializes core services on app startup.
 */
class PixScanApplication : Application() {

    lateinit var billingManager: BillingManager
        private set

    lateinit var adManager: AdManager
        private set

    lateinit var memoryManager: MemoryManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Initialize memory manager first for low-memory handling
        memoryManager = MemoryManager(this)

        // Initialize billing
        billingManager = BillingManager(this)

        // Initialize ads
        adManager = AdManager(this)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        memoryManager.onLowMemory()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        memoryManager.onTrimMemory(level)
    }

    companion object {
        lateinit var instance: PixScanApplication
            private set
    }
}
