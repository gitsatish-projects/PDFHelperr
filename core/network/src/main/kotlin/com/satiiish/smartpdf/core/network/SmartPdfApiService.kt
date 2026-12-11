package com.satiiish.smartpdf.core.network

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

interface SmartPdfApiService {

    @GET("api/v1/config")
    suspend fun getConfig(
        @Query("packageName") packageName: String
    ): AppConfigDto

    @POST("api/v1/subscriptions/verify")
    suspend fun verifySubscription(
        @Header("X-App-Timestamp") timestamp: String,
        @Header("X-App-Nonce") nonce: String,
        @Header("X-App-Signature") signature: String,
        @Body request: VerifySubscriptionRequestDto
    ): EntitlementResponseDto

    @POST("api/v1/subscriptions/restore")
    suspend fun restoreSubscriptions(
        @Header("X-App-Timestamp") timestamp: String,
        @Header("X-App-Nonce") nonce: String,
        @Header("X-App-Signature") signature: String,
        @Body request: RestoreSubscriptionsRequestDto
    ): EntitlementResponseDto

    @GET("api/v1/entitlements")
    suspend fun getEntitlements(
        @Query("installationId") installationId: String,
        @Header("X-App-Timestamp") timestamp: String,
        @Header("X-App-Nonce") nonce: String,
        @Header("X-App-Signature") signature: String
    ): EntitlementResponseDto
}

data class BackendEnvironmentConfig(
    val baseUrl: String,
    val clientHmacSecret: String,
    val isDebugLoggingEnabled: Boolean
)
