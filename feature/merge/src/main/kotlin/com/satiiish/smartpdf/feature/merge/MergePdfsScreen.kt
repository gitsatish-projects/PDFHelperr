package com.satiiish.smartpdf.feature.merge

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
import com.satiiish.smartpdf.domain.model.PdfDocumentInfo
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.domain.repository.EntitlementRepository
import com.satiiish.smartpdf.domain.repository.RemoteConfigRepository
import com.satiiish.smartpdf.domain.usecase.MergePdfsUseCase
import com.satiiish.smartpdf.monetization.ads.AdController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SelectedMergeItem(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long
)

data class MergeUiState(
    val items: List<SelectedMergeItem> = emptyList(),
    val outputName: String = "Merged_PDFHelperr",
    val isProcessing: Boolean = false,
    val error: String? = null,
    val result: PdfDocumentInfo? = null
)

@HiltViewModel
class MergeViewModel @Inject constructor(
    val safFileManager: SafFileManager,
    private val mergePdfsUseCase: MergePdfsUseCase,
    private val entitlementRepository: EntitlementRepository,
    private val remoteConfigRepository: RemoteConfigRepository,
    private val adController: AdController
) : ViewModel() {

    private val _uiState = MutableStateFlow(MergeUiState())
    val uiState: StateFlow<MergeUiState> = _uiState.asStateFlow()

    fun addFiles(uris: List<String>) {
        val added = uris.map { uri ->
            val meta = safFileManager.getMetadata(uri)
            SelectedMergeItem(uri, meta.displayName, meta.sizeBytes)
        }
        _uiState.value = _uiState.value.copy(
            items = _uiState.value.items + added,
            error = null,
            result = null
        )
    }

    fun moveUp(index: Int) {
        if (index <= 0) return
        val list = _uiState.value.items.toMutableList()
        val tmp = list[index - 1]
        list[index - 1] = list[index]
        list[index] = tmp
        _uiState.value = _uiState.value.copy(items = list)
    }

    fun moveDown(index: Int) {
        val list = _uiState.value.items.toMutableList()
        if (index >= list.lastIndex) return
        val tmp = list[index + 1]
        list[index + 1] = list[index]
        list[index] = tmp
        _uiState.value = _uiState.value.copy(items = list)
    }

    fun removeAt(index: Int) {
        val list = _uiState.value.items.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            _uiState.value = _uiState.value.copy(items = list)
        }
    }

    fun updateOutputName(name: String) {
        _uiState.value = _uiState.value.copy(outputName = name)
    }

    fun executeMerge(outputUriString: String, hostActivity: Activity?) {
        val inputs = _uiState.value.items.map { it.uriString }
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null, result = null)
        viewModelScope.launch {
            when (val res = mergePdfsUseCase(inputs, outputUriString)) {
                is PdfOperationOutcome.Success -> {
                    _uiState.value = _uiState.value.copy(isProcessing = false, result = res.data)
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
fun MergePdfsScreen(
    onNavigateBack: () -> Unit,
    onOpenPdf: (String) -> Unit,
    viewModel: MergeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val pickPdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { viewModel.safFileManager.takePersistableReadPermission(it) }
            viewModel.addFiles(uris.map { it.toString() })
        }
    }

    val createOutputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        if (destUri != null) {
            viewModel.executeMerge(destUri.toString(), context as? Activity)
        }
    }

    Scaffold(
        topBar = {
            SmartPdfTopBar(title = "Merge PDFs", onNavigateBack = onNavigateBack)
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
                onClick = { pickPdfsLauncher.launch(arrayOf("application/pdf")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Select PDF Files")
            }

            OutlinedTextField(
                value = state.outputName,
                onValueChange = viewModel::updateOutputName,
                label = { Text("Output file name") },
                suffix = { Text(".pdf") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (state.isProcessing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (state.error != null) {
                ErrorMessageCard(state.error!!)
            }
            if (state.result != null) {
                val res = state.result!!
                OperationSuccessCard(
                    title = "Merged ${res.pageCount} pages",
                    subtitle = "${res.displayName} • ${Formatters.formatFileSize(res.sizeBytes)}",
                    onOpenDocument = { onOpenPdf(res.uriString) },
                    onShareDocument = {
                        context.startActivity(viewModel.safFileManager.buildShareIntent(res.uriString))
                    }
                )
            }

            if (state.items.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.MergeType,
                    title = "No PDFs selected",
                    description = "Pick 2 or more PDF files. Reorder them here — original files remain untouched."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(state.items) { idx, item ->
                        Card {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${idx + 1}.", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.displayName, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        Formatters.formatFileSize(item.sizeBytes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.moveUp(idx) }, enabled = idx > 0) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                                }
                                IconButton(
                                    onClick = { viewModel.moveDown(idx) },
                                    enabled = idx < state.items.lastIndex
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                                }
                                IconButton(onClick = { viewModel.removeAt(idx) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove")
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val safeName = Formatters.sanitizePdfBaseName(state.outputName) + ".pdf"
                    createOutputLauncher.launch(safeName)
                },
                enabled = state.items.size >= 2 && !state.isProcessing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Merge & Save As...")
            }
        }
    }
}
