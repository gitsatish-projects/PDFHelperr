package com.satiiish.smartpdf.monetization.ads

import android.content.Context
import com.satiiish.smartpdf.core.datastore.AppPreferencesStore
import com.satiiish.smartpdf.monetization.consent.ConsentManager
import com.satiiish.smartpdf.monetization.consent.ConsentUiState
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Test

class AdControllerPolicyTest {

    @Test
    fun `never shows banner ads for premium users or unconfigured release builds`() {
        val context = mockk<Context>(relaxed = true)
        val prefs = mockk<AppPreferencesStore>(relaxed = true)
        val consent = mockk<ConsentManager> {
            every { consentState } returns MutableStateFlow(ConsentUiState(canRequestAds = true))
        }

        val configuredController = AdController(
            context = context,
            runtimeConfig = AdRuntimeConfig(
                adsConfiguredForBuild = true,
                bannerAdUnitId = "ca-app-pub-3940256099942544/6300978111",
                interstitialAdUnitId = "ca-app-pub-3940256099942544/1033173712",
                rewardedAdUnitId = "ca-app-pub-3940256099942544/5224354917"
            ),
            consentManager = consent,
            preferencesStore = prefs
        )

        assertFalse(configuredController.canShowBanner(isPremium = true, remoteAdsEnabled = true))
        assertFalse(configuredController.canShowBanner(isPremium = false, remoteAdsEnabled = false))

        val unconfiguredController = AdController(
            context = context,
            runtimeConfig = AdRuntimeConfig(
                adsConfiguredForBuild = false,
                bannerAdUnitId = "",
                interstitialAdUnitId = "",
                rewardedAdUnitId = ""
            ),
            consentManager = consent,
            preferencesStore = prefs
        )
        assertFalse(unconfiguredController.canShowBanner(isPremium = false, remoteAdsEnabled = true))
    }
}
