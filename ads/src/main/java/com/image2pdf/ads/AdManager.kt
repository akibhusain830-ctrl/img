package com.image2pdf.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.*
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages AdMob banner and rewarded ads.
 * Follows UX rules: no interstitials during capture/edit, rewarded only on export.
 */
class AdManager(private val context: Context) {

    private var interstitialAd: com.google.android.gms.ads.interstitial.InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    
    private val _rewardedAdState = MutableStateFlow<RewardedAdState>(RewardedAdState.NotLoaded)
    val rewardedAdState: StateFlow<RewardedAdState> = _rewardedAdState.asStateFlow()

    companion object {
        private const val TAG = "AdManager"
        
        // Set to false to disable ads during testing
        const val ADS_ENABLED = true
        
        // Production ad unit ID (Rewarded)
        const val REWARDED_AD_UNIT_ID = "ca-app-pub-1759943247641456/7873898734"
        // Production ad unit ID (Interstitial)
        const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-1759943247641456/7765694319"
    }

    init {
        // Initialization handled manually by MainActivity after GDPR consent
        if (!ADS_ENABLED) {
            Log.d(TAG, "Ads are disabled for testing")
        }
    }

    fun initializeMobileAds() {
        MobileAds.initialize(context) { initializationStatus ->
            Log.d(TAG, "AdMob initialized: ${initializationStatus.adapterStatusMap}")
            // Pre-load ads
            loadRewardedAd()
            loadInterstitialAd()
        }
    }

    /**
     * Loads an interstitial ad.
     */
    fun loadInterstitialAd() {
        if (!ADS_ENABLED) return
        
        val adRequest = AdRequest.Builder().build()

        com.google.android.gms.ads.interstitial.InterstitialAd.load(
            context,
            INTERSTITIAL_AD_UNIT_ID,
            adRequest,
            object : com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: com.google.android.gms.ads.interstitial.InterstitialAd) {
                    Log.d(TAG, "Interstitial ad loaded")
                    interstitialAd = ad
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    Log.e(TAG, "Interstitial ad failed to load: ${loadAdError.message}")
                    interstitialAd = null
                    // Simple retry after 30 seconds
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        loadInterstitialAd()
                    }, 30000)
                }
            }
        )
    }

    /**
     * Shows interstitial ad if ready, otherwise calls onDismissed immediately.
     */
    fun showInterstitial(activity: Activity, onDismissed: () -> Unit) {
        if (!ADS_ENABLED) {
            onDismissed()
            return
        }
        
        val ad = interstitialAd
        if (ad != null) {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    Log.d(TAG, "Interstitial ad dismissed")
                    interstitialAd = null
                    loadInterstitialAd() // Pre-load next
                    onDismissed()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    Log.e(TAG, "Interstitial ad failed to show: ${adError.message}")
                    interstitialAd = null
                    loadInterstitialAd()
                    onDismissed()
                }

                override fun onAdShowedFullScreenContent() {
                    Log.d(TAG, "Interstitial ad showed")
                }
            }
            ad.show(activity)
        } else {
            Log.d(TAG, "Interstitial ad not ready, proceeding")
            loadInterstitialAd() // Try loading again
            onDismissed()
        }
    }

    /**
     * Loads a rewarded ad for later display.
     */
    fun loadRewardedAd() {
        if (!ADS_ENABLED) return
        if (rewardedAd != null) return // Already loaded
        
        _rewardedAdState.value = RewardedAdState.Loading

        val adRequest = AdRequest.Builder().build()

        RewardedAd.load(
            context,
            REWARDED_AD_UNIT_ID,
            adRequest,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    Log.d(TAG, "Rewarded ad loaded")
                    rewardedAd = ad
                    _rewardedAdState.value = RewardedAdState.Loaded
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    Log.e(TAG, "Rewarded ad failed to load: ${loadAdError.message}")
                    rewardedAd = null
                    _rewardedAdState.value = RewardedAdState.Error(loadAdError.message)
                }
            }
        )
    }

    /**
     * Shows the rewarded ad if loaded.
     * @param activity The activity to show the ad in
     * @param onRewarded Callback when user earns reward
     * @param onDismissed Callback when ad is dismissed (regardless of reward)
     */
    fun showRewardedAd(
        activity: Activity,
        onRewarded: () -> Unit,
        onDismissed: () -> Unit
    ): Boolean {
        if (!ADS_ENABLED) {
            // When ads disabled, grant reward immediately for testing
            onRewarded()
            onDismissed()
            return true
        }
        
        val ad = rewardedAd
        if (ad == null) {
            Log.w(TAG, "Rewarded ad not ready")
            return false
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                Log.d(TAG, "Rewarded ad dismissed")
                rewardedAd = null
                _rewardedAdState.value = RewardedAdState.NotLoaded
                onDismissed()
                // Pre-load next ad
                loadRewardedAd()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.e(TAG, "Rewarded ad failed to show: ${error.message}")
                rewardedAd = null
                _rewardedAdState.value = RewardedAdState.Error(error.message)
                onDismissed()
                loadRewardedAd()
            }

            override fun onAdShowedFullScreenContent() {
                Log.d(TAG, "Rewarded ad showed")
                _rewardedAdState.value = RewardedAdState.Showing
            }
        }

        ad.show(activity) { rewardItem ->
            Log.d(TAG, "User earned reward: ${rewardItem.amount} ${rewardItem.type}")
            onRewarded()
        }

        return true
    }

    /**
     * Checks if rewarded ad is ready to show.
     */
    fun isRewardedAdReady(): Boolean = rewardedAd != null
}

/**
 * Represents the rewarded ad loading state.
 */
sealed class RewardedAdState {
    data object NotLoaded : RewardedAdState()
    data object Loading : RewardedAdState()
    data object Loaded : RewardedAdState()
    data object Showing : RewardedAdState()
    data class Error(val message: String) : RewardedAdState()
}
