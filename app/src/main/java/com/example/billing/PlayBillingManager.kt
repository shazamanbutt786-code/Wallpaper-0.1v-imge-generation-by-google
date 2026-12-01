package com.example.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "PlayBilling"

object BillingProducts {
    const val PRO_MONTHLY = "lumina_pro_monthly"
    const val PRO_YEARLY = "lumina_pro_yearly"
    const val CREDITS_50 = "lumina_credits_50"
}

data class BillingUiState(
    val isConnected: Boolean = false,
    val hasActivePro: Boolean = false,
    val monthlyPrice: String = "$4.99 / mo",
    val yearlyPrice: String = "$39.99 / yr",
    val credits50Price: String = "$2.99",
    val storeProductsLoaded: Boolean = false,
    val statusMessage: String? = null
)

/**
 * Google Play Billing Library manager.
 * Complies with Google Play Payments Policy by routing all digital subscriptions and
 * credit packs exclusively through Google Play Billing (never third-party processors like Stripe).
 */
class PlayBillingManager(
    context: Context,
    private val onProEntitlementChanged: (Boolean) -> Unit,
    private val onCreditsPurchased: (Long) -> Unit
) : PurchasesUpdatedListener {

    private val _state = MutableStateFlow(BillingUiState())
    val state: StateFlow<BillingUiState> = _state.asStateFlow()

    private val productDetailsMap = mutableMapOf<String, ProductDetails>()

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .build()

    fun startConnection() {
        if (billingClient.isReady) {
            queryAllProducts()
            queryExistingPurchases()
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    _state.value = _state.value.copy(isConnected = true, statusMessage = null)
                    queryAllProducts()
                    queryExistingPurchases()
                } else {
                    Log.w(TAG, "Play Billing setup unavailable: ${billingResult.debugMessage}")
                    _state.value = _state.value.copy(
                        isConnected = false,
                        statusMessage = "Google Play Billing unavailable on this device (${billingResult.debugMessage})."
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                _state.value = _state.value.copy(isConnected = false)
            }
        })
    }

    fun queryExistingPurchases() {
        if (!billingClient.isReady) return

        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                var proActive = false
                for (purchase in purchases) {
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        if (purchase.products.any {
                                it == BillingProducts.PRO_MONTHLY || it == BillingProducts.PRO_YEARLY
                            }
                        ) {
                            proActive = true
                            acknowledgeIfNeeded(purchase)
                        }
                    }
                }
                _state.value = _state.value.copy(hasActivePro = proActive)
                onProEntitlementChanged(proActive)
            }
        }

        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                for (purchase in purchases) {
                    handlePurchase(purchase)
                }
            }
        }
    }

    private fun queryAllProducts() {
        val subsList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(BillingProducts.PRO_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(BillingProducts.PRO_YEARLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        billingClient.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(subsList).build()
        ) { result, list ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                list.forEach { productDetailsMap[it.productId] = it }
                val monthly = productDetailsMap[BillingProducts.PRO_MONTHLY]
                    ?.subscriptionOfferDetails?.firstOrNull()
                    ?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
                val yearly = productDetailsMap[BillingProducts.PRO_YEARLY]
                    ?.subscriptionOfferDetails?.firstOrNull()
                    ?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
                _state.value = _state.value.copy(
                    monthlyPrice = monthly ?: _state.value.monthlyPrice,
                    yearlyPrice = yearly ?: _state.value.yearlyPrice,
                    storeProductsLoaded = productDetailsMap.isNotEmpty()
                )
            }
        }

        val inAppList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(BillingProducts.CREDITS_50)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        billingClient.queryProductDetailsAsync(
            QueryProductDetailsParams.newBuilder().setProductList(inAppList).build()
        ) { result, list ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                list.forEach { productDetailsMap[it.productId] = it }
                val packPrice = productDetailsMap[BillingProducts.CREDITS_50]
                    ?.oneTimePurchaseOfferDetails?.formattedPrice
                _state.value = _state.value.copy(
                    credits50Price = packPrice ?: _state.value.credits50Price,
                    storeProductsLoaded = productDetailsMap.isNotEmpty()
                )
            }
        }
    }

    fun launchPurchase(activity: Activity, productId: String) {
        if (!billingClient.isReady) {
            _state.value = _state.value.copy(
                statusMessage = "Connecting to Google Play Billing… please try again in a moment."
            )
            startConnection()
            return
        }

        val details = productDetailsMap[productId]
        if (details == null) {
            _state.value = _state.value.copy(
                statusMessage = "SKU '$productId' is configured for Play Console closed testing. Publish products in Google Play Console to complete live checkout."
            )
            return
        }

        val paramsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)

        if (details.productType == BillingClient.ProductType.SUBS) {
            val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken
            if (offerToken.isNullOrBlank()) {
                _state.value = _state.value.copy(statusMessage = "No active subscription offer found.")
                return
            }
            paramsBuilder.setOfferToken(offerToken)
        }

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(paramsBuilder.build()))
            .build()

        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _state.value = _state.value.copy(
                statusMessage = "Checkout could not start: ${result.debugMessage}"
            )
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach { handlePurchase(it) }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _state.value = _state.value.copy(statusMessage = "Purchase cancelled.")
            }
            else -> {
                _state.value = _state.value.copy(
                    statusMessage = "Billing update: ${billingResult.debugMessage}"
                )
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) {
            if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
                _state.value = _state.value.copy(
                    statusMessage = "Purchase pending confirmation from Google Play."
                )
            }
            return
        }

        if (purchase.products.contains(BillingProducts.CREDITS_50)) {
            val consumeParams = ConsumeParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient.consumeAsync(consumeParams) { result, _ ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    val qty = purchase.quantity.coerceAtLeast(1)
                    onCreditsPurchased(50L * qty)
                    _state.value = _state.value.copy(
                        statusMessage = "Added ${50 * qty} AI wallpaper credits!"
                    )
                }
            }
        } else if (purchase.products.any {
                it == BillingProducts.PRO_MONTHLY || it == BillingProducts.PRO_YEARLY
            }
        ) {
            acknowledgeIfNeeded(purchase)
            _state.value = _state.value.copy(
                hasActivePro = true,
                statusMessage = "Lumina Pro activated! Ads removed & unlimited generations unlocked."
            )
            onProEntitlementChanged(true)
        }
    }

    private fun acknowledgeIfNeeded(purchase: Purchase) {
        if (!purchase.isAcknowledged) {
            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient.acknowledgePurchase(params) { result ->
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    Log.w(TAG, "Failed to acknowledge purchase: ${result.debugMessage}")
                }
            }
        }
    }

    fun clearStatusMessage() {
        _state.value = _state.value.copy(statusMessage = null)
    }

    fun destroy() {
        if (billingClient.isReady) {
            billingClient.endConnection()
        }
    }
}
