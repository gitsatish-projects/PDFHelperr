package com.satiiish.smartpdf.core.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class SmartPdfApiServiceTest {

    private lateinit var server: MockWebServer
    private lateinit var api: SmartPdfApiService
    private lateinit var signer: RequestSigner

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        val cfg = BackendEnvironmentConfig(
            baseUrl = server.url("/").toString(),
            clientHmacSecret = "test-secret",
            isDebugLoggingEnabled = false
        )
        signer = RequestSigner(cfg)
        val json = Json { ignoreUnknownKeys = true }
        api = Retrofit.Builder()
            .baseUrl(cfg.baseUrl)
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SmartPdfApiService::class.java)
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun `verifySubscription sends signed headers and parses entitlement dto`() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "installationId": "inst-1",
                      "isPremium": true,
                      "status": "ACTIVE",
                      "productId": "pdfhelperr_premium_monthly",
                      "basePlanId": "monthly-auto-renewing",
                      "autoRenewing": true,
                      "expiryTimeMillis": 1800000000000,
                      "verifiedAtMillis": 1700000000000,
                      "serverTimeMillis": 1700000000000
                    }
                    """.trimIndent()
                )
        )

        val headers = signer.sign("POST", "/api/v1/subscriptions/verify", "inst-1")
        val response = api.verifySubscription(
            timestamp = headers.timestamp,
            nonce = headers.nonce,
            signature = headers.signature,
            request = VerifySubscriptionRequestDto(
                installationId = "inst-1",
                packageName = "com.satiiish.smartpdf",
                productId = "pdfhelperr_premium_monthly",
                purchaseToken = "tok-1"
            )
        )

        assertTrue(response.isPremium)
        assertEquals("ACTIVE", response.status)
        val recorded = server.takeRequest()
        assertEquals(headers.signature, recorded.getHeader("X-App-Signature"))
        assertEquals(headers.nonce, recorded.getHeader("X-App-Nonce"))
    }
}
