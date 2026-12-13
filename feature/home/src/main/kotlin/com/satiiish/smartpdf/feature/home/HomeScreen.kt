package com.satiiish.smartpdf.feature.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.core.ui.DocumentItemCard
import com.satiiish.smartpdf.core.ui.PdfToolCard
import com.satiiish.smartpdf.domain.entitlement.EntitlementEvaluator
import com.satiiish.smartpdf.domain.model.AppConfig
import com.satiiish.smartpdf.domain.model.AppFeatureFlags
import com.satiiish.smartpdf.domain.model.EntitlementState
import com.satiiish.smartpdf.domain.model.RecentDocument
import com.satiiish.smartpdf.domain.repository.DocumentHistoryRepository
import com.satiiish.smartpdf.domain.repository.EntitlementRepository
import com.satiiish.smartpdf.domain.repository.RemoteConfigRepository
import com.satiiish.smartpdf.monetization.ads.AdController
import com.satiiish.smartpdf.monetization.ads.BannerAdSlot
import com.satiiish.smartpdf.monetization.consent.ConsentManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val recents: List<RecentDocument> = emptyList(),
    val entitlement: EntitlementState = EntitlementState(),
    val appConfig: AppConfig = AppConfig(),
    val showAds: Boolean = false,
    val billingEnabled: Boolean = true
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val historyRepository: DocumentHistoryRepository,
    entitlementRepository: EntitlementRepository,
    remoteConfigRepository: RemoteConfigRepository,
    private val evaluator: EntitlementEvaluator,
    private val featureFlags: AppFeatureFlags,
    consentManager: ConsentManager,
    val safFileManager: SafFileManager,
    val adController: AdController
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        historyRepository.observeRecentDocuments(),
        entitlementRepository.observeEntitlement(),
        remoteConfigRepository.observeAppConfig(),
        consentManager.consentState
    ) { recents, entitlement, config, consent ->
        HomeUiState(
            recents = recents.take(4),
            entitlement = entitlement,
            appConfig = config,
            showAds = consent.canRequestAds && evaluator.shouldShowAds(entitlement, config.adsEnabled),
            billingEnabled = featureFlags.billingEnabled
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    fun toggleFavorite(uriString: String) {
        viewModelScope.launch {
            historyRepository.toggleFavorite(uriString)
        }
    }
}

private data class HomeToolItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenPdf: (String) -> Unit,
    onNavigateTool: (String) -> Unit,
    onOpenPremium: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.safFileManager.takePersistableReadPermission(uri)
            onOpenPdf(uri.toString())
        }
    }

    val tools = listOf(
        HomeToolItem("reader", "Open PDF", "Read, search & share", Icons.Default.PictureAsPdf, Color(0xFFD64045)),
        HomeToolItem("merge", "Merge PDFs", "Combine multiple files", Icons.Default.MergeType, Color(0xFF1B4965)),
        HomeToolItem("split", "Split & Organize", "Ranges, rotate & reorder", Icons.Default.ContentCut, Color(0xFF2D6A4F)),
        HomeToolItem("compress", "Compress PDF", "Reduce image payload", Icons.Default.Compress, Color(0xFF7B2CBF)),
        HomeToolItem("scanner", "Scan & Images", "CameraX & Image to PDF", Icons.Default.DocumentScanner, Color(0xFFE07A5F)),
        HomeToolItem("ocr", "On-Device OCR", "English & Hindi text", Icons.Default.TextFields, Color(0xFF0077B6)),
        HomeToolItem("editor", "Annotate & Sign", "Notes, draw & signature", Icons.Default.Draw, Color(0xFF9E2A2B)),
        HomeToolItem("security", "PDF Security", "AES password lock/unlock", Icons.Default.Lock, Color(0xFF3D405B))
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("PDFHelperr", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (state.entitlement.isPremium) "Premium • Ad-free offline toolkit"
                            else "Offline-first PDF toolkit",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (state.billingEnabled && !state.entitlement.isPremium) {
                        FilledTonalButton(
                            onClick = onOpenPremium,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.WorkspacePremium, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Pro")
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        bottomBar = {
            if (state.showAds) {
                Surface(tonalElevation = 2.dp) {
                    BannerAdSlot(
                        adController = viewModel.adController,
                        isPremium = state.entitlement.isPremium,
                        remoteAdsEnabled = state.appConfig.adsEnabled,
                        modifier = Modifier.navigationBarsPadding()
                    )
                }
            }
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Pick PDF from Device",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "Processed 100% locally — never uploaded",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "PDF Tools",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(tools, key = { it.id }) { tool ->
                PdfToolCard(
                    title = tool.title,
                    subtitle = tool.subtitle,
                    icon = tool.icon,
                    accentColor = tool.color,
                    onClick = {
                        if (tool.id == "reader") {
                            openPdfLauncher.launch(arrayOf("application/pdf"))
                        } else {
                            onNavigateTool(tool.id)
                        }
                    }
                )
            }

            if (state.recents.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recent Documents", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { onNavigateTool("history") }) {
                            Text("See all")
                        }
                    }
                }
                items(state.recents, span = { GridItemSpan(maxLineSpan) }, key = { it.uriString }) { doc ->
                    DocumentItemCard(
                        displayName = doc.displayName,
                        sizeBytes = doc.sizeBytes,
                        pageCount = doc.pageCount,
                        timestampMillis = doc.lastOpenedMillis,
                        isFavorite = doc.isFavorite,
                        onOpen = { onOpenPdf(doc.uriString) },
                        onToggleFavorite = { viewModel.toggleFavorite(doc.uriString) }
                    )
                }
            }
        }
    }
}
