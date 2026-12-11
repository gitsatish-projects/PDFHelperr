package com.satiiish.smartpdf.feature.compress

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.satiiish.smartpdf.core.common.Formatters
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.core.ui.ErrorMessageCard
import com.satiiish.smartpdf.core.ui.OperationSuccessCard
import com.satiiish.smartpdf.core.ui.SmartPdfTopBar
import com.satiiish.smartpdf.domain.model.CompressionLevel
import com.satiiish.smartpdf.domain.model.CompressionReport
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.domain.repository.EntitlementRepository
import com.satiiish.smartpdf.domain.repository.RemoteConfigRepository
import com.satiiish.smartpdf.domain.usecase.CompressPdfUseCase
import com.satiiish.smartpdf.monetization.ads.AdController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CompressUiState(
    val inputUri: String? = null,
    val displayName: String = "",
    val originalSizeBytes: Long = 0L,
    val level: CompressionLevel = CompressionLevel.MEDIUM,
    val isProcessing: Boolean = false,
    val error: String? = null,
    val report: CompressionReport? = null
)

@HiltViewModel
class CompressViewModel @Inject constructor(
    val safFileManager: SafFileManager,
    private val compressPdfUseCase: CompressPdfUseCase,
    private val entitlementRepository: EntitlementRepository,
    private val remoteConfigRepository: RemoteConfigRepository,
    private val adController: AdController
) : ViewModel() {

    private val _uiState = MutableStateFlow(CompressUiState())
    val uiState: StateFlow<CompressUiState> = _uiState.asStateFlow()

    fun selectPdf(uriString: String) {
        val meta = safFileManager.getMetadata(uriString)
        _uiState.value = _uiState.value.copy(
            inputUri = uriString,
            displayName = meta.displayName,
            originalSizeBytes = meta.sizeBytes,
            error = null,
            report = null
        )
    }

    fun selectLevel(level: CompressionLevel) {
        _uiState.value = _uiState.value.copy(level = level)
    }

    fun executeCompression(outputUriString: String, hostActivity: Activity?) {
        val uri = _uiState.value.inputUri ?: return
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null, report = null)
        viewModelScope.launch {
            when (val res = compressPdfUseCase(uri, _uiState.value.level, outputUriString)) {
                is PdfOperationOutcome.Success -> {
                    _uiState.value = _uiState.value.copy(isProcessing = false, report = res.data)
                    if (hostActivity != null) {
                        val ent = entitlementRepository.observeEntitlement().first()
                        val cfg = remoteConfigRepository.observeAppConfig().first()
                        adController.maybeShowPostActionInterstitial(hostActivity, ent.isPremium, cfg.adsEnabled)
                    }
                }
                is PdfOperationOutcome.Failure -> {
                    _uiState.value = _uiState.value.copy(isProcessing = false, error = res.error.message)
                }
            }
        }
    }
}

@Composable
fun CompressPdfScreen(
    onNavigateBack: () -> Unit,
    onOpenPdf: (String) -> Unit,
    viewModel: CompressViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val pickLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.safFileManager.takePersistableReadPermission(uri)
            viewModel.selectPdf(uri.toString())
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        if (destUri != null) {
            viewModel.executeCompression(destUri.toString(), context as? Activity)
        }
    }

    Scaffold(
        topBar = {
            SmartPdfTopBar(title = "Compress PDF", onNavigateBack = onNavigateBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Button(
                onClick = { pickLauncher.launch(arrayOf("application/pdf")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.inputUri == null) "Select PDF to Compress"
                    else "${state.displayName} (${Formatters.formatFileSize(state.originalSizeBytes)})"
                )
            }

            Text("Compression Profile", style = MaterialTheme.typography.titleMedium)
            CompressionLevel.entries.forEach { lvl ->
                Card(
                    onClick = { viewModel.selectLevel(lvl) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (state.level == lvl) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(lvl.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "JPEG Quality ${lvl.jpegQuality}% • Max ${lvl.maxImageDimensionPx}px",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        RadioButton(selected = state.level == lvl, onClick = { viewModel.selectLevel(lvl) })
                    }
                }
            }

            if (state.isProcessing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (state.error != null) ErrorMessageCard(state.error!!)
            if (state.report != null) {
                val rep = state.report!!
                OperationSuccessCard(
                    title = "Reduced by ${rep.reductionPercent}%",
                    subtitle = "${Formatters.formatFileSize(rep.originalBytes)} → ${Formatters.formatFileSize(rep.compressedBytes)}",
                    onOpenDocument = { onOpenPdf(rep.outputUriString) },
                    onShareDocument = { context.startActivity(viewModel.safFileManager.buildShareIntent(rep.outputUriString)) }
                )
            }

            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    val base = Formatters.sanitizePdfBaseName(state.displayName)
                    saveLauncher.launch("${base}_compressed.pdf")
                },
                enabled = state.inputUri != null && !state.isProcessing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Compress, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Compress & Save As...")
            }
        }
    }
}
