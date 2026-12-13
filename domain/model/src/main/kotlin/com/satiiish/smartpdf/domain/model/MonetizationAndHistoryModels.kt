package com.satiiish.smartpdf.domain.model

enum class EntitlementStatus {
    ACTIVE,
    IN_GRACE_PERIOD,
    ON_HOLD,
    PAUSED,
    CANCELED,
    EXPIRED,
    NONE;

    val grantsAccess: Boolean
        get() = this == ACTIVE || this == IN_GRACE_PERIOD || this == CANCELED
}

data class EntitlementState(
    val isPremium: Boolean = false,
    val status: EntitlementStatus = EntitlementStatus.NONE,
    val productId: String = BillingConstants.SUBSCRIPTION_PRODUCT_ID,
    val basePlanId: String = BillingConstants.SUBSCRIPTION_BASE_PLAN_ID,
    val autoRenewing: Boolean = false,
    val expiryTimeMillis: Long? = null,
    val lastVerifiedAtMillis: Long = 0L,
    val isOfflineGraceActive: Boolean = false
)

object BillingConstants {
    const val SUBSCRIPTION_PRODUCT_ID = "pdfhelperr_premium_monthly"
    const val SUBSCRIPTION_BASE_PLAN_ID = "monthly-auto-renewing"
}

data class AppConfig(
    val packageName: String = "com.satiiish.smartpdf",
    val minSupportedVersionCode: Int = 1,
    val latestVersionCode: Int = 1,
    val subscriptionProductId: String = BillingConstants.SUBSCRIPTION_PRODUCT_ID,
    val subscriptionBasePlanId: String = BillingConstants.SUBSCRIPTION_BASE_PLAN_ID,
    val adsEnabled: Boolean = true,
    val interstitialCooldownSeconds: Int = 180,
    val privacyPolicyUrl: String = "https://gitsatish-projects.github.io/PDFHelperr/privacy-policy.html",
    val supportUrl: String = "https://gitsatish-projects.github.io/PDFHelperr/support.html",
    val supportEmail: String = "gitsatish@gmail.com"
)

data class AppFeatureFlags(
    val billingEnabled: Boolean = true
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class PdfToolType {
    READER,
    MERGE,
    SPLIT_ORGANIZE,
    COMPRESS,
    IMAGE_TO_PDF,
    SCANNER,
    OCR,
    ANNOTATE_SIGN,
    SECURITY
}

data class RecentDocument(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val lastOpenedMillis: Long,
    val isFavorite: Boolean
)

data class OperationHistoryRecord(
    val id: Long = 0L,
    val toolType: PdfToolType,
    val outputUriString: String,
    val outputDisplayName: String,
    val summary: String,
    val createdAtMillis: Long
)
