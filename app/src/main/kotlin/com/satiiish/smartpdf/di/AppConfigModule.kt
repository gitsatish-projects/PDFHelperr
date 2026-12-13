package com.satiiish.smartpdf.di

import com.satiiish.smartpdf.BuildConfig
import com.satiiish.smartpdf.core.network.BackendEnvironmentConfig
import com.satiiish.smartpdf.domain.model.AppFeatureFlags
import com.satiiish.smartpdf.monetization.ads.AdRuntimeConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppConfigModule {

    @Provides
    @Singleton
    fun provideAppFeatureFlags(): AppFeatureFlags = AppFeatureFlags(
        billingEnabled = BuildConfig.BILLING_ENABLED
    )

    @Provides
    @Singleton
    fun provideBackendEnvironmentConfig(): BackendEnvironmentConfig = BackendEnvironmentConfig(
        baseUrl = BuildConfig.API_BASE_URL,
        clientHmacSecret = BuildConfig.CLIENT_HMAC_SECRET,
        isDebugLoggingEnabled = BuildConfig.DEBUG
    )

    @Provides
    @Singleton
    fun provideAdRuntimeConfig(): AdRuntimeConfig = AdRuntimeConfig(
        adsConfiguredForBuild = BuildConfig.ADS_CONFIGURED,
        bannerAdUnitId = BuildConfig.ADMOB_BANNER_ID,
        interstitialAdUnitId = BuildConfig.ADMOB_INTERSTITIAL_ID,
        rewardedAdUnitId = BuildConfig.ADMOB_REWARDED_ID
    )
}
