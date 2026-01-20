package com.image2pdf.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Robust Google Play Billing Manager for one-time purchases.
 * 
 * Features:
 * - Exponential backoff retry on connection failures
 * - Pending purchase handling
 * - Local premium cache (works offline)
 * - Auto-reconnection on disconnect
 * - Comprehensive error handling
 */
class BillingManager(private val context: Context) : PurchasesUpdatedListener {

    private var billingClient: BillingClient? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    // Retry configuration
    private var retryCount = 0
    private val maxRetries = 5
    private val baseDelayMs = 1000L
    
    // Local cache for offline support - unified with PreferencesManager
    private val prefs = context.getSharedPreferences("pixscan_prefs", Context.MODE_PRIVATE)
    
    private val _purchaseState = MutableStateFlow<PurchaseState>(PurchaseState.NotPurchased)
    val purchaseState: StateFlow<PurchaseState> = _purchaseState.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    companion object {
        private const val TAG = "BillingManager"
        const val PRODUCT_REMOVE_WATERMARK = "remove_ads_forever"
        private const val PREF_IS_PREMIUM = "is_premium"
    }

    init {
        setupBillingClient()
        // Check local cache first (works offline)
        if (isPremiumCached()) {
            _purchaseState.value = PurchaseState.Purchased
        }
    }

    private fun setupBillingClient() {
        billingClient = BillingClient.newBuilder(context)
            .setListener(this)
            .enablePendingPurchases()
            .build()
    }

    /**
     * Check if premium is cached locally (for offline support).
     */
    fun isPremiumCached(): Boolean = prefs.getBoolean(PREF_IS_PREMIUM, false)
    
    /**
     * Cache premium status locally.
     */
    private fun cachePremiumStatus(isPremium: Boolean) {
        prefs.edit().putBoolean(PREF_IS_PREMIUM, isPremium).apply()
        Log.d(TAG, "Premium status cached: $isPremium")
    }

    /**
     * Connects to Google Play Billing with retry logic.
     */
    fun connect() {
        if (_connectionState.value == ConnectionState.Connected) {
            queryPurchases()
            return
        }
        
        _connectionState.value = ConnectionState.Connecting
        
        billingClient?.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                when (billingResult.responseCode) {
                    BillingClient.BillingResponseCode.OK -> {
                        Log.d(TAG, "Billing connected successfully")
                        _connectionState.value = ConnectionState.Connected
                        retryCount = 0 // Reset retry count on success
                        queryPurchases() // Restore purchases on connect
                    }
                    else -> {
                        Log.e(TAG, "Billing setup failed: ${billingResult.debugMessage}")
                        handleConnectionError(billingResult.debugMessage)
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                Log.w(TAG, "Billing service disconnected")
                _connectionState.value = ConnectionState.Disconnected
                // Auto-reconnect with exponential backoff
                retryConnectionWithBackoff()
            }
        })
    }

    /**
     * Retry connection with exponential backoff.
     */
    private fun retryConnectionWithBackoff() {
        if (retryCount >= maxRetries) {
            Log.e(TAG, "Max retries reached, giving up")
            _connectionState.value = ConnectionState.Error("Connection failed after $maxRetries retries")
            return
        }
        
        val delayMs = baseDelayMs * (1 shl retryCount) // Exponential: 1s, 2s, 4s, 8s, 16s
        retryCount++
        
        Log.d(TAG, "Retrying connection in ${delayMs}ms (attempt $retryCount/$maxRetries)")
        
        scope.launch {
            delay(delayMs)
            if (_connectionState.value != ConnectionState.Connected) {
                connect()
            }
        }
    }

    private fun handleConnectionError(message: String) {
        _connectionState.value = ConnectionState.Error(message)
        retryConnectionWithBackoff()
    }

    /**
     * Queries product details for the remove watermark product.
     */
    suspend fun queryProductDetails(): ProductDetails? {
        val client = billingClient ?: return null
        
        if (_connectionState.value != ConnectionState.Connected) {
            Log.w(TAG, "Not connected, cannot query product details")
            return null
        }
        
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_REMOVE_WATERMARK)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        return try {
            val result = client.queryProductDetails(params)
            if (result.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                result.productDetailsList?.firstOrNull()
            } else {
                Log.e(TAG, "Query product details failed: ${result.billingResult.debugMessage}")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying product details", e)
            null
        }
    }

    /**
     * Launches the purchase flow for removing watermark.
     */
    fun launchPurchaseFlow(activity: Activity, productDetails: ProductDetails): Boolean {
        val client = billingClient ?: return false

        if (_connectionState.value != ConnectionState.Connected) {
            Log.e(TAG, "Cannot launch purchase flow - not connected")
            return false
        }

        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)
            .build()

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()

        val result = client.launchBillingFlow(activity, billingFlowParams)
        return result.responseCode == BillingClient.BillingResponseCode.OK
    }

    /**
     * Queries existing purchases to restore them.
     * Call this on app start and when connection is established.
     */
    fun queryPurchases() {
        val client = billingClient ?: return

        if (_connectionState.value != ConnectionState.Connected) {
            Log.w(TAG, "Cannot query purchases - not connected")
            return
        }

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        client.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                Log.d(TAG, "Found ${purchases.size} purchases")
                processPurchases(purchases)
            } else {
                Log.e(TAG, "Query purchases failed: ${billingResult.debugMessage}")
            }
        }
    }

    /**
     * Alias for queryPurchases - for user-initiated restore.
     */
    fun restorePurchases() {
        if (_connectionState.value != ConnectionState.Connected) {
            connect() // Connect first, then will auto-query
        } else {
            queryPurchases()
        }
    }

    private fun processPurchases(purchases: List<Purchase>) {
        var foundValidPurchase = false
        
        for (purchase in purchases) {
            if (!purchase.products.contains(PRODUCT_REMOVE_WATERMARK)) continue
            
            when (purchase.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> {
                    Log.d(TAG, "Found valid purchase")
                    foundValidPurchase = true
                    
                    // CRITICAL: Acknowledge purchase if not already
                    // Unacknowledged purchases are refunded after 3 days!
                    if (!purchase.isAcknowledged) {
                        // Grant access immediately, acknowledge in background
                        _purchaseState.value = PurchaseState.Purchased
                        cachePremiumStatus(true)
                        acknowledgePurchase(purchase)
                    } else {
                        _purchaseState.value = PurchaseState.Purchased
                        cachePremiumStatus(true)
                    }
                }
                Purchase.PurchaseState.PENDING -> {
                    Log.d(TAG, "Purchase is pending - waiting for payment completion")
                    _purchaseState.value = PurchaseState.Pending
                    // Don't grant entitlement yet - wait for PURCHASED state
                }
                Purchase.PurchaseState.UNSPECIFIED_STATE -> {
                    Log.w(TAG, "Purchase in unspecified state")
                }
            }
        }
        
        if (!foundValidPurchase && _purchaseState.value != PurchaseState.Pending) {
            // Only update to NotPurchased if we didn't find anything
            // and there's no pending purchase
            if (!isPremiumCached()) {
                _purchaseState.value = PurchaseState.NotPurchased
            }
        }
    }

    private fun acknowledgePurchase(purchase: Purchase) {
        val client = billingClient ?: return

        Log.d(TAG, "Acknowledging purchase: ${purchase.orderId}")

        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()

        client.acknowledgePurchase(params) { billingResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                Log.d(TAG, "Purchase acknowledged successfully")
                _purchaseState.value = PurchaseState.Purchased
                cachePremiumStatus(true)
            } else {
                Log.e(TAG, "Acknowledge failed: ${billingResult.debugMessage}")
                // Still grant access - acknowledgement can be retried
                // Google will retry on their end too
                _purchaseState.value = PurchaseState.Purchased
                cachePremiumStatus(true)
            }
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        Log.d(TAG, "Purchases updated: ${billingResult.responseCode}")
        
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.let { processPurchases(it) }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                Log.d(TAG, "User cancelled purchase")
                _purchaseState.value = PurchaseState.Cancelled
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                Log.d(TAG, "Item already owned - restoring")
                _purchaseState.value = PurchaseState.Purchased
                cachePremiumStatus(true)
            }
            BillingClient.BillingResponseCode.SERVICE_DISCONNECTED -> {
                Log.w(TAG, "Service disconnected during purchase")
                _connectionState.value = ConnectionState.Disconnected
                retryConnectionWithBackoff()
            }
            else -> {
                Log.e(TAG, "Purchase error: ${billingResult.debugMessage}")
                _purchaseState.value = PurchaseState.Error(
                    billingResult.debugMessage ?: "Unknown error"
                )
            }
        }
    }

    /**
     * Disconnects from billing service.
     */
    fun disconnect() {
        scope.cancel()
        billingClient?.endConnection()
        billingClient = null
        _connectionState.value = ConnectionState.Disconnected
    }
    
    /**
     * Clears premium cache (for testing only).
     */
    fun clearCache() {
        cachePremiumStatus(false)
        _purchaseState.value = PurchaseState.NotPurchased
    }
}

/**
 * Represents the current purchase state.
 */
sealed class PurchaseState {
    data object NotPurchased : PurchaseState()
    data object Purchased : PurchaseState()
    data object Pending : PurchaseState()  // NEW: For pending payments
    data object Cancelled : PurchaseState()
    data class Error(val message: String) : PurchaseState()
}

/**
 * Represents the billing connection state.
 */
sealed class ConnectionState {
    data object Disconnected : ConnectionState()
    data object Connecting : ConnectionState()
    data object Connected : ConnectionState()
    data class Error(val message: String) : ConnectionState()
}
