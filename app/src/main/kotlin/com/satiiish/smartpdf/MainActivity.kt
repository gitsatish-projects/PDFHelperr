package com.satiiish.smartpdf

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.core.ui.PdfHelperrTheme
import com.satiiish.smartpdf.domain.model.AppFeatureFlags
import com.satiiish.smartpdf.domain.model.ThemeMode
import com.satiiish.smartpdf.domain.repository.EntitlementRepository
import com.satiiish.smartpdf.domain.repository.RemoteConfigRepository
import com.satiiish.smartpdf.domain.repository.SettingsRepository
import com.satiiish.smartpdf.monetization.ads.AdController
import com.satiiish.smartpdf.monetization.consent.ConsentManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var entitlementRepository: EntitlementRepository
    @Inject lateinit var remoteConfigRepository: RemoteConfigRepository
    @Inject lateinit var consentManager: ConsentManager
    @Inject lateinit var adController: AdController
    @Inject lateinit var safFileManager: SafFileManager
    @Inject lateinit var featureFlags: AppFeatureFlags

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val externalPdfUri = extractPdfUri(intent)

        lifecycleScope.launch {
            if (featureFlags.billingEnabled) {
                remoteConfigRepository.syncConfig()
                entitlementRepository.refreshFromBackend()
            }
            val entitlement = entitlementRepository.observeEntitlement().first()
            val config = remoteConfigRepository.observeAppConfig().first()
            if (!entitlement.isPremium) {
                consentManager.gatherConsent(this@MainActivity) {
                    adController.initializeIfAllowed(
                        isPremium = entitlement.isPremium,
                        remoteAdsEnabled = config.adsEnabled
                    )
                }
            }
        }

        setContent {
            val themeMode by settingsRepository.observeThemeMode()
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { isDark }
                )
                onDispose {}
            }

            PdfHelperrTheme(themeMode = themeMode) {
                PdfHelperrNavHost(initialExternalPdfUri = externalPdfUri)
            }
        }
    }

    private fun extractPdfUri(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val data = intent.data ?: return null
        safFileManager.takePersistableReadPermission(data)
        return data.toString()
    }
}
