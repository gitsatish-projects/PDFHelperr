package com.satiiish.smartpdf.monetization.ads

import android.app.Activity
import android.content.Context
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.satiiish.smartpdf.core.datastore.AppPreferencesStore
import com.satiiish.smartpdf.monetization.consent.ConsentManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class AdRuntimeConfig(
    val adsConfiguredForBuild: Boolean,
    val bannerAdUnitId: String,
    val interstitialAdUnitId: String,
    val rewardedAdUnitId: String
)

@Singleton
class AdController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val runtimeConfig: AdRuntimeConfig,
    private val consentManager: ConsentManager,
    private val preferencesStore: AppPreferencesStore
) {
    private val initialized = AtomicBoolean(false)
    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null

    fun initializeIfAllowed(isPremium: Boolean, remoteAdsEnabled: Boolean) {
        if (isPremium || !remoteAdsEnabled || !runtimeConfig.adsConfiguredForBuild) return
        if (!consentManager.consentState.value.canRequestAds) return
        if (initialized.compareAndSet(false, true)) {
            MobileAds.initialize(context)
            preloadInterstitial()
            preloadRewarded()
        }
    }

    fun canShowBanner(isPremium: Boolean, remoteAdsEnabled: Boolean): Boolean {
        return !isPremium &&
            remoteAdsEnabled &&
            runtimeConfig.adsConfiguredForBuild &&
            runtimeConfig.bannerAdUnitId.isNotBlank() &&
            consentManager.consentState.value.canRequestAds
    }

    fun getBannerUnitId(): String = runtimeConfig.bannerAdUnitId

    fun preloadInterstitial() {
        if (!runtimeConfig.adsConfiguredForBuild || runtimeConfig.interstitialAdUnitId.isBlank()) return
        InterstitialAd.load(
            context,
            runtimeConfig.interstitialAdUnitId,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                }
            }
        )
    }

    /**
     * Shows an interstitial ONLY after completed actions, respecting cooldown,
     * consent status, and zero-ads guarantee for premium subscribers.
     */
    suspend fun maybeShowPostActionInterstitial(
        activity: Activity,
        isPremium: Boolean,
        remoteAdsEnabled: Boolean
    ) {
        if (isPremium || !remoteAdsEnabled || !runtimeConfig.adsConfiguredForBuild) return
        if (!consentManager.consentState.value.canRequestAds) return

        val cooldownMillis = preferencesStore.interstitialCooldownSeconds.first() * 1000L
        val lastShown = preferencesStore.lastInterstitialShownMillis.first()
        val now = System.currentTimeMillis()
        if (now - lastShown < cooldownMillis) return

        val ad = interstitialAd ?: run {
            preloadInterstitial()
            return
        }
        interstitialAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial()
            }
        }
        preferencesStore.recordInterstitialShown(now)
        ad.show(activity)
    }

    fun preloadRewarded() {
        if (!runtimeConfig.adsConfiguredForBuild || runtimeConfig.rewardedAdUnitId.isBlank()) return
        RewardedAd.load(
            context,
            runtimeConfig.rewardedAdUnitId,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                }
            }
        )
    }

    fun showOptionalRewardedAd(
        activity: Activity,
        isPremium: Boolean,
        onRewardEarned: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        if (isPremium) {
            onRewardEarned()
            return
        }
        val ad = rewardedAd
        if (ad == null || !consentManager.consentState.value.canRequestAds) {
            preloadRewarded()
            onUnavailable()
            return
        }
        rewardedAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadRewarded()
            }
        }
        ad.show(activity) {
            onRewardEarned()
        }
    }
}

@Composable
fun BannerAdSlot(
    adController: AdController,
    isPremium: Boolean,
    remoteAdsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    if (!adController.canShowBanner(isPremium, remoteAdsEnabled)) return

    val context = LocalContext.current
    val unitId = adController.getBannerUnitId()
    val adView = remember(unitId) {
        AdView(context).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = unitId
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            loadAd(AdRequest.Builder().build())
        }
    }

    DisposableEffect(adView) {
        onDispose { adView.destroy() }
    }

    AndroidView(
        factory = { adView },
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
    )
}
