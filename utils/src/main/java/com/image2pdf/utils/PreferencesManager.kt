package com.image2pdf.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * Manages user preferences for the app.
 */
class PreferencesManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "pixscan_prefs"
        
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_LOW_MEMORY_MODE = "low_memory_mode"
        private const val KEY_DEFAULT_QUALITY = "default_quality"
        private const val KEY_DEFAULT_PAGE_SIZE = "default_page_size"
        private const val KEY_AUTO_CAPTURE = "auto_capture"
        private const val KEY_IS_PREMIUM = "is_premium"
        private const val KEY_AD_FREE_EXPORTS = "ad_free_exports"
    }

    /**
     * Whether onboarding has been completed.
     */
    var onboardingCompleted: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        set(value) = prefs.edit { putBoolean(KEY_ONBOARDING_COMPLETED, value) }

    /**
     * Whether low memory mode is enabled.
     */
    var lowMemoryMode: Boolean
        get() = prefs.getBoolean(KEY_LOW_MEMORY_MODE, false)
        set(value) = prefs.edit { putBoolean(KEY_LOW_MEMORY_MODE, value) }

    /**
     * Default export quality (0 = Small, 1 = Medium, 2 = High).
     */
    var defaultQuality: Int
        get() = prefs.getInt(KEY_DEFAULT_QUALITY, 1) // Default to Medium
        set(value) = prefs.edit { putInt(KEY_DEFAULT_QUALITY, value.coerceIn(0, 2)) }

    /**
     * Default page size (0 = A4, 1 = Letter, 2 = Original).
     */
    var defaultPageSize: Int
        get() = prefs.getInt(KEY_DEFAULT_PAGE_SIZE, 0) // Default to A4
        set(value) = prefs.edit { putInt(KEY_DEFAULT_PAGE_SIZE, value.coerceIn(0, 2)) }

    /**
     * Whether auto-capture is enabled.
     */
    var autoCapture: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CAPTURE, false)
        set(value) = prefs.edit { putBoolean(KEY_AUTO_CAPTURE, value) }

    /**
     * Whether user has premium (purchased remove watermark).
     */
    var isPremium: Boolean
        get() = prefs.getBoolean(KEY_IS_PREMIUM, false)
        set(value) = prefs.edit { putBoolean(KEY_IS_PREMIUM, value) }

    /**
     * Number of remaining ad-free exports (from watching rewarded ads).
     */
    var adFreeExports: Int
        get() = prefs.getInt(KEY_AD_FREE_EXPORTS, 0)
        set(value) = prefs.edit { putInt(KEY_AD_FREE_EXPORTS, value.coerceAtLeast(0)) }

    /**
     * Whether user has any ad-free exports available.
     */
    val hasAdFreeExport: Boolean
        get() = isPremium || adFreeExports > 0

    /**
     * Consume one ad-free export.
     * @return true if an export was consumed, false if none available
     */
    fun consumeAdFreeExport(): Boolean {
        if (isPremium) return true // Premium users always ad-free
        if (adFreeExports > 0) {
            adFreeExports--
            return true
        }
        return false
    }

    /**
     * Grant one ad-free export (from watching rewarded ad).
     */
    fun grantAdFreeExport() {
        adFreeExports++
    }

    /**
     * Checks if watermark should be shown.
     */
    fun shouldShowWatermark(): Boolean {
        return !isPremium && adFreeExports <= 0
    }
}
