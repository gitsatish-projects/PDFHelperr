package com.satiiish.smartpdf.monetization.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.*
import com.satiiish.smartpdf.domain.model.BillingConstants
import com.satiiish.smartpdf.domain.repository.EntitlementRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class SubscriptionOfferUiModel(
    val productId: String,
    val basePlanId: String,
    val title: String,
    val formattedPrice: String,
    val billingPeriodLabel: String = "Monthly",
    val offerToken: String
)

sealed interface BillingFlowState {
    data object Idle : BillingFlowState
    data object Connecting : BillingFlowState
    data class ProductReady(val offer: SubscriptionOfferUiModel) : BillingFlowState
    data object ProductUnavailable : BillingFlowState
    data object VerifyingWithBackend : BillingFlowState
    data object PendingPurchase : BillingFlowState
    data object VerifiedActive : BillingFlowState
    data class Error(val message: String) : BillingFlowState
}

@Singleton
class PlayBillingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val entitlementRepository: EntitlementRepository
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _billingState = MutableStateFlow<BillingFlowState>(BillingFlowState.Idle)
    val billingState: StateFlow<BillingFlowState> = _billingState.asStateFlow()

    private var cachedProductDetails: ProductDetails? = null
    private var cachedOfferToken: String? = null

    private val purchasesUpdatedListener = PurchasesUpdatedListener { result, purchases ->
        handlePurchasesUpdated(result, purchases)
    }

    private val billingClient: BillingClient by lazy {
        BillingClient.newBuilder(context)
            .setListener(purchasesUpdatedListener)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder()
                    .enableOneTimeProducts()
                    .enablePrepaidPlans()
                    .build()
            )
            .build()
    }

    fun connectAndQuerySubscription() {
        _billingState.value = BillingFlowState.Connecting
        if (billingClient.isReady) {
            querySubscriptionOffer()
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    querySubscriptionOffer()
                } else {
                    _billingState.value = BillingFlowState.Error(
                        "Google Play Billing unavailable: ${result.debugMessage.ifBlank { "code ${result.responseCode}" }}"
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                // Will reconnect on next query/purchase trigger.
            }
        })
    }

    private fun querySubscriptionOffer() {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(BillingConstants.SUBSCRIPTION_PRODUCT_ID)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, queryResult ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                _billingState.value = BillingFlowState.Error(
                    "Unable to fetch subscription plans (${billingResult.debugMessage})"
                )
                return@queryProductDetailsAsync
            }
            val details = queryResult.productDetailsList.firstOrNull {
                it.productId == BillingConstants.SUBSCRIPTION_PRODUCT_ID
            }
            if (details == null) {
                _billingState.value = BillingFlowState.ProductUnavailable
                return@queryProductDetailsAsync
            }
            val matchingOffer = details.subscriptionOfferDetails?.firstOrNull { offer ->
                offer.basePlanId == BillingConstants.SUBSCRIPTION_BASE_PLAN_ID
            } ?: details.subscriptionOfferDetails?.firstOrNull()

            if (matchingOffer == null) {
                _billingState.value = BillingFlowState.ProductUnavailable
                return@queryProductDetailsAsync
            }

            cachedProductDetails = details
            cachedOfferToken = matchingOffer.offerToken

            val pricePhase = matchingOffer.pricingPhases.pricingPhaseList.lastOrNull()
            _billingState.value = BillingFlowState.ProductReady(
                SubscriptionOfferUiModel(
                    productId = details.productId,
                    basePlanId = matchingOffer.basePlanId,
                    title = details.title,
                    formattedPrice = pricePhase?.formattedPrice ?: "Monthly Subscription",
                    offerToken = matchingOffer.offerToken
                )
            )
        }
    }

    fun launchPurchase(activity: Activity) {
        val details = cachedProductDetails
        val token = cachedOfferToken
        if (!billingClient.isReady || details == null || token == null) {
            _billingState.value = BillingFlowState.Error("Subscription offer is not ready yet. Retrying...")
            connectAndQuerySubscription()
            return
        }
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(token)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()
        val res = billingClient.launchBillingFlow(activity, flowParams)
        if (res.responseCode != BillingClient.BillingResponseCode.OK) {
            _billingState.value = BillingFlowState.Error("Unable to open Play checkout: ${res.debugMessage}")
        }
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            connectAndQuerySubscription()
            _billingState.value = BillingFlowState.Error("Connecting to Google Play. Tap Restore again.")
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                _billingState.value = BillingFlowState.Error("Restore failed: ${result.debugMessage}")
                return@queryPurchasesAsync
            }
            val pairs = purchases
                .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                .flatMap { purchase ->
                    purchase.products.map { productId -> productId to purchase.purchaseToken }
                }
            if (pairs.isEmpty()) {
                _billingState.value = BillingFlowState.Error("No active Google Play subscription found for this account.")
                return@queryPurchasesAsync
            }
            _billingState.value = BillingFlowState.VerifyingWithBackend
            scope.launch {
                val restoreOutcome = entitlementRepository.restorePurchasesWithBackend(pairs)
                _billingState.value = restoreOutcome.fold(
                    onSuccess = { state ->
                        if (state.isPremium) BillingFlowState.VerifiedActive
                        else BillingFlowState.Error("Subscription found, but currently ${state.status.name.lowercase()}.")
                    },
                    onFailure = { err ->
                        BillingFlowState.Error("Server verification failed: ${err.message ?: "network error"}")
                    }
                )
            }
        }
    }

    private fun handlePurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                if (list.isEmpty()) {
                    _billingState.value = BillingFlowState.Error("Purchase completed with empty payload.")
                    return
                }
                list.forEach(::handleSinglePurchase)
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _billingState.value = BillingFlowState.Error("Purchase cancelled.")
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                restorePurchases()
            }
            else -> {
                _billingState.value = BillingFlowState.Error(
                    "Purchase error (${result.responseCode}): ${result.debugMessage}"
                )
            }
        }
    }

    private fun handleSinglePurchase(purchase: Purchase) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PENDING -> {
                _billingState.value = BillingFlowState.PendingPurchase
            }
            Purchase.PurchaseState.PURCHASED -> {
                val productId = purchase.products.firstOrNull() ?: BillingConstants.SUBSCRIPTION_PRODUCT_ID
                _billingState.value = BillingFlowState.VerifyingWithBackend
                scope.launch {
                    // Never grant premium on client callback alone: verify via backend first.
                    val verification = entitlementRepository.verifyPurchaseWithBackend(
                        productId = productId,
                        purchaseToken = purchase.purchaseToken
                    )
                    if (verification.isSuccess) {
                        if (!purchase.isAcknowledged) {
                            acknowledgeLocallyAsBackup(purchase.purchaseToken)
                        }
                        val state = verification.getOrThrow()
                        _billingState.value = if (state.isPremium) {
                            BillingFlowState.VerifiedActive
                        } else {
                            BillingFlowState.Error("Subscription status is ${state.status}")
                        }
                    } else {
                        _billingState.value = BillingFlowState.Error(
                            "Purchase completed on Google Play, waiting for backend verification: " +
                                "${verification.exceptionOrNull()?.message ?: "offline"}"
                        )
                    }
                }
            }
            else -> {
                _billingState.value = BillingFlowState.Error("Purchase state unspecified.")
            }
        }
    }

    private fun acknowledgeLocallyAsBackup(purchaseToken: String) {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchaseToken)
            .build()
        billingClient.acknowledgePurchase(params) { /* Logged / handled idempotently */ }
    }
}
