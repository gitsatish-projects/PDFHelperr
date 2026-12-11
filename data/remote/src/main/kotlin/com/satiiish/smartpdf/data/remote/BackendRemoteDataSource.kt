package com.satiiish.smartpdf.data.remote

import com.satiiish.smartpdf.core.network.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackendRemoteDataSource @Inject constructor(
    private val apiService: SmartPdfApiService,
    private val requestSigner: RequestSigner
) {
    suspend fun fetchAppConfig(packageName: String): AppConfigDto {
        return apiService.getConfig(packageName)
    }

    suspend fun verifySubscription(
        installationId: String,
        packageName: String,
        productId: String,
        purchaseToken: String
    ): EntitlementResponseDto {
        val headers = requestSigner.sign("POST", "/api/v1/subscriptions/verify", installationId)
        return apiService.verifySubscription(
            timestamp = headers.timestamp,
            nonce = headers.nonce,
            signature = headers.signature,
            request = VerifySubscriptionRequestDto(
                installationId = installationId,
                packageName = packageName,
                productId = productId,
                purchaseToken = purchaseToken
            )
        )
    }

    suspend fun restoreSubscriptions(
        installationId: String,
        packageName: String,
        purchases: List<Pair<String, String>>
    ): EntitlementResponseDto {
        val headers = requestSigner.sign("POST", "/api/v1/subscriptions/restore", installationId)
        return apiService.restoreSubscriptions(
            timestamp = headers.timestamp,
            nonce = headers.nonce,
            signature = headers.signature,
            request = RestoreSubscriptionsRequestDto(
                installationId = installationId,
                packageName = packageName,
                purchases = purchases.map { (productId, token) ->
                    RestoreSubscriptionsRequestDto.RestorePurchaseItemDto(productId, token)
                }
            )
        )
    }

    suspend fun fetchEntitlements(installationId: String): EntitlementResponseDto {
        val headers = requestSigner.sign("GET", "/api/v1/entitlements", installationId)
        return apiService.getEntitlements(
            installationId = installationId,
            timestamp = headers.timestamp,
            nonce = headers.nonce,
            signature = headers.signature
        )
    }
}
