package com.satiiish.smartpdf.data.mapper

import com.satiiish.smartpdf.core.database.EntitlementCacheEntity
import com.satiiish.smartpdf.core.database.OperationHistoryEntity
import com.satiiish.smartpdf.core.database.RecentDocumentEntity
import com.satiiish.smartpdf.core.network.AppConfigDto
import com.satiiish.smartpdf.core.network.EntitlementResponseDto
import com.satiiish.smartpdf.domain.model.*

fun RecentDocumentEntity.toDomain(): RecentDocument = RecentDocument(
    uriString = uriString,
    displayName = displayName,
    sizeBytes = sizeBytes,
    pageCount = pageCount,
    lastOpenedMillis = lastOpenedMillis,
    isFavorite = isFavorite
)

fun OperationHistoryEntity.toDomain(): OperationHistoryRecord = OperationHistoryRecord(
    id = id,
    toolType = runCatching { PdfToolType.valueOf(toolType) }.getOrDefault(PdfToolType.READER),
    outputUriString = outputUriString,
    outputDisplayName = outputDisplayName,
    summary = summary,
    createdAtMillis = createdAtMillis
)

fun OperationHistoryRecord.toEntity(): OperationHistoryEntity = OperationHistoryEntity(
    id = id,
    toolType = toolType.name,
    outputUriString = outputUriString,
    outputDisplayName = outputDisplayName,
    summary = summary,
    createdAtMillis = createdAtMillis
)

fun EntitlementCacheEntity.toDomain(): EntitlementState {
    val parsedStatus = runCatching { EntitlementStatus.valueOf(status) }.getOrDefault(EntitlementStatus.NONE)
    return EntitlementState(
        isPremium = false, // Always evaluated dynamically via EntitlementEvaluator
        status = parsedStatus,
        productId = productId,
        basePlanId = basePlanId,
        autoRenewing = autoRenewing,
        expiryTimeMillis = expiryTimeMillis,
        lastVerifiedAtMillis = lastVerifiedAtMillis,
        isOfflineGraceActive = false
    )
}

fun EntitlementResponseDto.toCacheEntity(): EntitlementCacheEntity = EntitlementCacheEntity(
    id = 1,
    status = status,
    productId = productId,
    basePlanId = basePlanId,
    autoRenewing = autoRenewing,
    expiryTimeMillis = expiryTimeMillis,
    lastVerifiedAtMillis = verifiedAtMillis
)

fun EntitlementResponseDto.toDomain(): EntitlementState {
    val parsedStatus = runCatching { EntitlementStatus.valueOf(status) }.getOrDefault(EntitlementStatus.NONE)
    return EntitlementState(
        isPremium = isPremium,
        status = parsedStatus,
        productId = productId,
        basePlanId = basePlanId,
        autoRenewing = autoRenewing,
        expiryTimeMillis = expiryTimeMillis,
        lastVerifiedAtMillis = verifiedAtMillis,
        isOfflineGraceActive = false
    )
}

fun AppConfigDto.toDomain(): AppConfig = AppConfig(
    packageName = packageName,
    minSupportedVersionCode = minSupportedVersionCode,
    latestVersionCode = latestVersionCode,
    subscriptionProductId = subscriptionProductId,
    subscriptionBasePlanId = subscriptionBasePlanId,
    adsEnabled = adsEnabled,
    interstitialCooldownSeconds = interstitialCooldownSeconds,
    privacyPolicyUrl = privacyPolicyUrl,
    supportUrl = supportUrl,
    supportEmail = supportEmail
)
