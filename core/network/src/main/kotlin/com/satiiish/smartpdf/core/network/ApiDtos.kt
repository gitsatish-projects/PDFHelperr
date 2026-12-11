package com.satiiish.smartpdf.core.network

import kotlinx.serialization.Serializable

@Serializable
data class AppConfigDto(
    val packageName: String,
    val minSupportedVersionCode: Int,
    val latestVersionCode: Int,
    val subscriptionProductId: String,
    val subscriptionBasePlanId: String,
    val adsEnabled: Boolean,
    val interstitialCooldownSeconds: Int,
    val privacyPolicyUrl: String,
    val supportUrl: String,
    val supportEmail: String,
    val serverTimeEpochMillis: Long
)

@Serializable
data class VerifySubscriptionRequestDto(
    val installationId: String,
    val packageName: String,
    val productId: String,
    val purchaseToken: String
)

@Serializable
data class RestoreSubscriptionsRequestDto(
    val installationId: String,
    val packageName: String,
    val purchases: List<RestorePurchaseItemDto>
) {
    @Serializable
    data class RestorePurchaseItemDto(
        val productId: String,
        val purchaseToken: String
    )
}

@Serializable
data class EntitlementResponseDto(
    val installationId: String,
    val isPremium: Boolean,
    val status: String,
    val productId: String,
    val basePlanId: String,
    val autoRenewing: Boolean,
    val expiryTimeMillis: Long? = null,
    val verifiedAtMillis: Long,
    val serverTimeMillis: Long
)
