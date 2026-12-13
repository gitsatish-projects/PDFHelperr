package com.satiiish.smartpdf.feature.split

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.satiiish.smartpdf.core.common.Formatters
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.core.ui.*
import com.satiiish.smartpdf.domain.model.*
import com.satiiish.smartpdf.domain.repository.EntitlementRepository
import com.satiiish.smartpdf.domain.repository.PdfOperationsRepository
import com.satiiish.smartpdf.domain.repository.RemoteConfigRepository
import com.satiiish.smartpdf.domain.usecase.OrganizePdfPagesUseCase
import com.satiiish.smartpdf.domain.usecase.SplitPdfUseCase
import com.satiiish.smartpdf.monetization.ads.AdController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OrganizerPageItem(
    val originalIndex: Int,
    val baseRotation: Int,
    val extraRotation: Int = 0,
    val included: Boolean = true
)

data class SplitUiState(
    val inputUri: String? = null,
    val displayName: String = "",
    val totalPages: Int = 0,
    val rangeExpression: String = "1",
    val organizerPages: List<OrganizerPageItem> = emptyList(),
    val isProcessing: Boolean = false,
    val error: String? = null,
    val result: PdfDocumentInfo? = null
)

@HiltViewModel
class SplitOrganizeViewModel @Inject constructor(
    val safFileManager: SafFileManager,
    private val pdfRepository: PdfOperationsRepository,
    private val splitPdfUseCase: SplitPdfUseCase,
    private val organizePagesUseCase: OrganizePdfPagesUseCase,
    private val entitlementRepository: EntitlementRepository,
    private val remoteConfigRepository: RemoteConfigRepository,
    private val adController: AdController
) : ViewModel() {

    private val _uiState = MutableStateFlow(SplitUiState())
    val uiState: StateFlow<SplitUiState> = _uiState.asStateFlow()

    fun selectPdf(uriString: String) {
        val meta = safFileManager.getMetadata(uriString)
        _uiState.value = SplitUiState(
            inputUri = uriString,
            displayName = meta.displayName,
            isProcessing = true
        )
        viewModelScope.launch {
            when (val pagesOutcome = pdfRepository.listPages(uriString)) {
                is PdfOperationOutcome.Success -> {
                    val pages = pagesOutcome.data
                    val defaultRange = if (pages.size > 1) "1-${pages.size / 2}" else "1"
                    _uiState.value = _uiState.value.copy(
                        totalPages = pages.size,
                        rangeExpression = defaultRange,
                        organizerPages = pages.map {
                            OrganizerPageItem(originalIndex = it.pageIndex, baseRotation = it.rotationDegrees)
                        },
                        isProcessing = false
                    )
                }
                is PdfOperationOutcome.Failure -> {
                    _uiState.value = _uiState.value.copy(
                        isProcessing = false,
                        error = pagesOutcome.error.message
                    )
                }
            }
        }
    }

    fun updateRange(expr: String) {
        _uiState.value = _uiState.value.copy(rangeExpression = expr, error = null)
    }

    fun rotatePage(indexInList: Int) {
        val list = _uiState.value.organizerPages.toMutableList()
        if (indexInList in list.indices) {
            val item = list[indexInList]
            list[indexInList] = item.copy(extraRotation = (item.extraRotation + 90) % 360)
            _uiState.value = _uiState.value.copy(organizerPages = list)
        }
    }

    fun togglePageIncluded(indexInList: Int) {
        val list = _uiState.value.organizerPages.toMutableList()
        if (indexInList in list.indices) {
            val item = list[indexInList]
            list[indexInList] = item.copy(included = !item.included)
            _uiState.value = _uiState.value.copy(organizerPages = list)
        }
    }

    fun movePage(indexInList: Int, delta: Int) {
        val list = _uiState.value.organizerPages.toMutableList()
        val target = indexInList + delta
        if (indexInList in list.indices && target in list.indices) {
            val item = list.removeAt(indexInList)
            list.add(target, item)
            _uiState.value = _uiState.value.copy(organizerPages = list)
        }
    }

    fun executeSplit(outputUriString: String, hostActivity: Activity?) {
        val uri = _uiState.value.inputUri ?: return
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null, result = null)
        viewModelScope.launch {
            handleOutcome(splitPdfUseCase(uri, _uiState.value.rangeExpression, outputUriString), hostActivity)
        }
    }

    fun executeOrganize(outputUriString: String, hostActivity: Activity?) {
        val uri = _uiState.value.inputUri ?: return
        val instructions = _uiState.value.organizerPages
            .filter { it.included }
            .map { PageTransformInstruction(it.originalIndex, it.extraRotation) }
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null, result = null)
        viewModelScope.launch {
            handleOutcome(organizePagesUseCase(uri, instructions, outputUriString), hostActivity)
        }
    }

    private suspend fun handleOutcome(outcome: PdfOperationOutcome<PdfDocumentInfo>, hostActivity: Activity?) {
        when (outcome) {
            is PdfOperationOutcome.Success -> {
                _uiState.value = _uiState.value.copy(isProcessing = false, result = outcome.data)
                if (hostActivity != null) {
                    val ent = entitlementRepository.observeEntitlement().first()
                    val cfg = remoteConfigRepository.observeAppConfig().first()
                    adController.maybeShowPostActionInterstitial(hostActivity, ent.isPremium, cfg.adsEnabled)
                }
            }
            is PdfOperationOutcome.Failure -> {
                _uiState.value = _uiState.value.copy(isProcessing = false, error = outcome.error.message)
            }
        }
    }
}

@Composable
fun SplitAndOrganizeScreen(
    onNavigateBack: () -> Unit,
    onOpenPdf: (String) -> Unit,
    viewModel: SplitOrganizeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    val pickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.safFileManager.takePersistableReadPermission(uri)
            viewModel.selectPdf(uri.toString())
        }
    }

    val saveOutputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        if (destUri != null) {
            val activity = context as? Activity
            if (selectedTab == 0) {
                viewModel.executeSplit(destUri.toString(), activity)
            } else {
                viewModel.executeOrganize(destUri.toString(), activity)
            }
        }
    }

    Scaffold(
        topBar = {
            SmartPdfTopBar(title = "Split & Organize Pages", onNavigateBack = onNavigateBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (state.inputUri == null) "Select PDF File" else "${state.displayName} (${state.totalPages} pages)")
            }

            if (state.isProcessing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (state.error != null) ErrorMessageCard(state.error!!)
            if (state.result != null) {
                val res = state.result!!
                OperationSuccessCard(
                    title = "Saved ${res.pageCount} pages",
                    subtitle = "${res.displayName} • ${Formatters.formatFileSize(res.sizeBytes)}",
                    onOpenDocument = { onOpenPdf(res.uriString) },
                    onShareDocument = { context.startActivity(viewModel.safFileManager.buildShareIntent(res.uriString)) }
                )
            }

            if (state.totalPages == 0 && !state.isProcessing) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Default.ContentCut,
                        title = "Select a PDF to split or organize",
                        description = "Extract page ranges (e.g. 1-3, 5), rotate pages 90°, reorder, or delete unwanted pages."
                    )
                }
            }

            if (state.totalPages > 0) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Split Range") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Organize / Rotate") })
                }

                if (selectedTab == 0) {
                    OutlinedTextField(
                        value = state.rangeExpression,
                        onValueChange = viewModel::updateRange,
                        label = { Text("Page ranges (e.g. 1-3, 5, 7-9)") },
                        supportingText = { Text("Total pages: ${state.totalPages}. Original file is preserved.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            val base = Formatters.sanitizePdfBaseName(state.displayName)
                            saveOutputLauncher.launch("${base}_split.pdf")
                        },
                        enabled = !state.isProcessing && state.rangeExpression.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Extract / Split & Save As...")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(state.organizerPages) { idx, item ->
                            Card {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = item.included,
                                        onCheckedChange = { viewModel.togglePageIncluded(idx) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Original Page ${item.originalIndex + 1}",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            "Rotation: ${(item.baseRotation + item.extraRotation) % 360}°",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { viewModel.rotatePage(idx) }) {
                                        Icon(Icons.Default.RotateRight, contentDescription = "Rotate 90°")
                                    }
                                    IconButton(onClick = { viewModel.movePage(idx, -1) }, enabled = idx > 0) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                                    }
                                    IconButton(
                                        onClick = { viewModel.movePage(idx, 1) },
                                        enabled = idx < state.organizerPages.lastIndex
                                    ) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                                    }
                                }
                            }
                        }
                    }
                    Button(
                        onClick = {
                            val base = Formatters.sanitizePdfBaseName(state.displayName)
                            saveOutputLauncher.launch("${base}_organized.pdf")
                        },
                        enabled = !state.isProcessing && state.organizerPages.any { it.included },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Organized PDF As...")
                    }
                }
            }
        }
    }
}
