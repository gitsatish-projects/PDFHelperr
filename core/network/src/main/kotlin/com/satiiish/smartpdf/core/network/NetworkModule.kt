package com.satiiish.smartpdf.core.network

import com.satiiish.smartpdf.core.security.SecureStorage
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

class RequestSigner(private val config: BackendEnvironmentConfig) {
    data class SignedHeaders(
        val timestamp: String,
        val nonce: String,
        val signature: String
    )

    fun sign(method: String, path: String, installationId: String): SignedHeaders {
        val ts = (System.currentTimeMillis() / 1000L).toString()
        val nonce = UUID.randomUUID().toString()
        val canonical = "$method\n$path\n$installationId\n$ts\n$nonce"
        val signature = SecureStorage.computeHmacSha256Hex(config.clientHmacSecret, canonical)
        return SignedHeaders(timestamp = ts, nonce = nonce, signature = signature)
    }
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Provides
    @Singleton
    fun provideRequestSigner(config: BackendEnvironmentConfig): RequestSigner = RequestSigner(config)

    @Provides
    @Singleton
    fun provideOkHttpClient(config: BackendEnvironmentConfig): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)

        if (config.isDebugLoggingEnabled) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                }
            )
        }
        return builder.build()
    }

    @Provides
    @Singleton
    fun provideSmartPdfApiService(
        config: BackendEnvironmentConfig,
        okHttpClient: OkHttpClient,
        json: Json
    ): SmartPdfApiService {
        val normalizedUrl = if (config.baseUrl.endsWith("/")) config.baseUrl else "${config.baseUrl}/"
        return Retrofit.Builder()
            .baseUrl(normalizedUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(SmartPdfApiService::class.java)
    }
}
