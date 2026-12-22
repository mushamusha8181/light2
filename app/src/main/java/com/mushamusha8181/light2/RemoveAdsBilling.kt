package com.mushamusha8181.light2

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/**
 * Google Play Billing for the one-time (non-consumable) "remove ads"
 * purchase ([AdConfig.REMOVE_ADS_PRODUCT_ID]).
 *
 * Ownership is cached in SharedPreferences so the UI can start in the
 * right state without waiting for Play, and is reconciled with Play on
 * every [start]: `queryPurchasesAsync` reports purchases made on other
 * devices or restored after a reinstall, and a successful query that no
 * longer lists the product (refund, revocation) clears the local flag.
 * Purchases are acknowledged as required for non-consumables (an
 * unacknowledged purchase is auto-refunded by Play after 3 days).
 *
 * All callbacks arrive on the main thread.
 */
class RemoveAdsBilling(context: Context) {

    interface Callback {
        /** Play-verified ownership changed (also fired once after [start]). */
        fun onOwnershipChanged(owned: Boolean)

        /** Localized one-time price from Play, once product details load. */
        fun onPriceAvailable(price: String?)
    }

    var callback: Callback? = null

    private val appContext = context.applicationContext

    private val purchasesListener = { result: BillingResult, purchases: List<Purchase>? ->
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            handlePurchases(purchases)
        } else if (result.responseCode ==
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED
        ) {
            // Should not normally reach the listener, but reconcile anyway.
            queryPurchases()
        }
    }

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(purchasesListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
        )
        .build()

    private var productDetails: ProductDetails? = null
    private var started = false

    /** Connects to Play and reconciles ownership + price. Safe to call once. */
    fun start() {
        if (started) return
        started = true
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryPurchases()
                    queryProductDetails()
                }
            }

            override fun onBillingServiceDisconnected() {
                // Play will reconnect on the next billing call; ownership
                // stays as cached locally in the meantime.
            }
        })
    }

    /**
     * Launches the purchase flow. Returns false when Play is not ready
     * (not connected yet, or the product is not registered in Play
     * Console), in which case nothing happens.
     */
    fun buy(activity: Activity): Boolean {
        val details = productDetails ?: run {
            // Details not loaded yet (slow setup): try once more, and let
            // the user tap again once the price appears on the button.
            if (billingClient.isReady) queryProductDetails()
            return false
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build()
                )
            )
            .build()
        return billingClient.launchBillingFlow(activity, params).responseCode ==
            BillingClient.BillingResponseCode.OK
    }

    fun close() {
        if (billingClient.isReady) billingClient.endConnection()
    }

    // ---------- Play queries ----------

    private fun queryPurchases() {
        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                reconcileOwnership(purchases)
            }
            // On failure keep the locally cached state: a network hiccup
            // must not bring ads back for a paying user.
        }
    }

    private fun queryProductDetails() {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(AdConfig.REMOVE_ADS_PRODUCT_ID)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()
        ) { result, detailsList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                productDetails = detailsList.firstOrNull {
                    it.productId == AdConfig.REMOVE_ADS_PRODUCT_ID
                }
                callback?.onPriceAvailable(
                    productDetails?.oneTimePurchaseOfferDetails?.formattedPrice
                )
            }
        }
    }

    // ---------- Purchase handling ----------

    private fun handlePurchases(purchases: List<Purchase>) {
        purchases.forEach { purchase ->
            if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                AdConfig.REMOVE_ADS_PRODUCT_ID in purchase.products
            ) {
                if (!purchase.isAcknowledged) {
                    acknowledge(purchase)
                }
                setOwned(true)
            }
        }
    }

    private fun reconcileOwnership(purchases: List<Purchase>) {
        val owned = purchases.any { purchase ->
            purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                AdConfig.REMOVE_ADS_PRODUCT_ID in purchase.products
        }
        // Acknowledge in case a purchase completed while the app was away.
        handlePurchases(purchases)
        setOwned(owned)
    }

    private fun acknowledge(purchase: Purchase) {
        billingClient.acknowledgePurchase(
            AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
        ) { /* Ownership is already applied; a failed ack is retried on the next start. */ }
    }

    private fun setOwned(owned: Boolean) {
        val changed = isAdsRemoved(appContext) != owned
        if (changed) {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ADS_REMOVED, owned).apply()
        }
        if (changed) callback?.onOwnershipChanged(owned)
    }

    companion object {
        private const val PREFS_NAME = "light2_prefs"
        private const val KEY_ADS_REMOVED = "ads_removed"

        /** Locally cached ownership, available before Play responds. */
        fun isAdsRemoved(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ADS_REMOVED, false)
    }
}
