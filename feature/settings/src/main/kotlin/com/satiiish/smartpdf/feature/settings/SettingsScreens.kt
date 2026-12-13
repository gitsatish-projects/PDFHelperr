package com.satiiish.smartpdf.feature.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.satiiish.smartpdf.core.ui.SmartPdfTopBar
import com.satiiish.smartpdf.domain.model.AppConfig
import com.satiiish.smartpdf.domain.model.AppFeatureFlags
import com.satiiish.smartpdf.domain.model.ThemeMode
import com.satiiish.smartpdf.domain.repository.RemoteConfigRepository
import com.satiiish.smartpdf.domain.repository.SettingsRepository
import com.satiiish.smartpdf.monetization.consent.ConsentManager
import com.satiiish.smartpdf.monetization.consent.ConsentUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val config: AppConfig = AppConfig(),
    val consent: ConsentUiState = ConsentUiState(),
    val billingEnabled: Boolean = true
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    remoteConfigRepository: RemoteConfigRepository,
    private val featureFlags: AppFeatureFlags,
    val consentManager: ConsentManager
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.observeThemeMode(),
        remoteConfigRepository.observeAppConfig(),
        consentManager.consentState
    ) { theme, cfg, consent ->
        SettingsUiState(theme, cfg, consent, featureFlags.billingEnabled)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }
}

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onOpenPrivacyInfo: () -> Unit,
    onOpenAboutSupport: () -> Unit,
    onOpenSubscription: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            SmartPdfTopBar(title = "Settings", onNavigateBack = onNavigateBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = state.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size)
                    ) {
                        Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                    }
                }
            }

            HorizontalDivider()
            Text("Subscription & Privacy", style = MaterialTheme.typography.titleMedium)

            if (state.billingEnabled) {
                Card(onClick = onOpenSubscription) {
                    ListItem(
                        leadingContent = { Icon(Icons.Default.WorkspacePremium, contentDescription = null) },
                        headlineContent = { Text("PDFHelperr Premium") },
                        supportingContent = { Text("Manage monthly subscription & restore purchases") }
                    )
                }
            }

            Card(onClick = onOpenPrivacyInfo) {
                ListItem(
                    leadingContent = { Icon(Icons.Default.PrivacyTip, contentDescription = null) },
                    headlineContent = { Text("Privacy & Data Safety") },
                    supportingContent = { Text("Offline-first processing & policy details") }
                )
            }

            if (state.consent.isPrivacyOptionsRequired) {
                Card(onClick = {
                    val activity = context as? Activity
                    if (activity != null) {
                        viewModel.consentManager.showPrivacyOptionsForm(activity)
                    }
                }) {
                    ListItem(
                        leadingContent = { Icon(Icons.Default.Tune, contentDescription = null) },
                        headlineContent = { Text("Ad Consent Preferences") },
                        supportingContent = { Text("Update your advertising consent choices") }
                    )
                }
            }

            Card(onClick = onOpenAboutSupport) {
                ListItem(
                    leadingContent = { Icon(Icons.Default.Info, contentDescription = null) },
                    headlineContent = { Text("About & Support") },
                    supportingContent = { Text("Developer satiiish • gitsatish@gmail.com") }
                )
            }
        }
    }
}

@Composable
fun PrivacyInfoScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            SmartPdfTopBar(title = "Privacy Information", onNavigateBack = onNavigateBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Offline-First Document Privacy", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "• All PDF reading, merging, splitting, compression, scanning, OCR, annotations, visual signing, and password encryption execute locally on your device.\n" +
                            "• Your PDF files and document contents are NEVER uploaded to our servers.\n" +
                            "• No user account or login is required."
                    )
                }
            }
            Card {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Network & Monetization Data", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "• Subscriptions: Anonymous installation ID and Google Play purchase tokens are verified with our backend and Google Play Developer API.\n" +
                            "• Advertising (Free tier only): Google AdMob may process device advertising identifiers subject to your consent preferences. Premium subscribers see zero ads."
                    )
                }
            }
            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(state.config.privacyPolicyUrl))
                    context.startActivity(intent)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open Public Privacy Policy")
            }
        }
    }
}

@Composable
fun AboutSupportScreen(
    appVersionName: String,
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            SmartPdfTopBar(title = "About & Support", onNavigateBack = onNavigateBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("PDFHelperr", style = MaterialTheme.typography.headlineMedium)
                    Text("Version $appVersionName", style = MaterialTheme.typography.bodyMedium)
                    Text("Developer: satiiish", style = MaterialTheme.typography.bodyMedium)
                    Text("Package: com.satiiish.smartpdf", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Card {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Security & Feature Disclosures", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "• Visual Signatures add a graphical signature image to your PDF and are not cryptographic PKCS#7 digital signatures.\n" +
                            "• Annotations and highlights do not permanently redact underlying PDF text.\n" +
                            "• On-device OCR supports English (Latin) and Hindi (Devanagari)."
                    )
                }
            }
            Card {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Open Source Attribution", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "PDF manipulation powered by PdfBox-Android (Apache License 2.0), Android PdfRenderer (AOSP), CameraX, and Google ML Kit."
                    )
                }
            }
            Button(
                onClick = {
                    val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("mailto:${state.config.supportEmail}")
                        putExtra(Intent.EXTRA_SUBJECT, "PDFHelperr Support ($appVersionName)")
                    }
                    context.startActivity(Intent.createChooser(emailIntent, "Contact Support"))
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Email, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Email Support (${state.config.supportEmail})")
            }
        }
    }
}
