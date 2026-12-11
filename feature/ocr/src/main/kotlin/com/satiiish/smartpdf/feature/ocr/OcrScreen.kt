package com.satiiish.smartpdf.feature.ocr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.core.ui.ErrorMessageCard
import com.satiiish.smartpdf.core.ui.SmartPdfTopBar
import com.satiiish.smartpdf.domain.model.OcrDocumentResult
import com.satiiish.smartpdf.domain.model.OcrScript
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.domain.repository.PdfOperationsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OcrUiState(
    val selectedScript: OcrScript = OcrScript.LATIN,
    val selectedName: String? = null,
    val isProcessing: Boolean = false,
    val error: String? = null,
    val ocrResult: OcrDocumentResult? = null
)

@HiltViewModel
class OcrViewModel @Inject constructor(
    val safFileManager: SafFileManager,
    private val pdfRepository: PdfOperationsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(OcrUiState())
    val uiState: StateFlow<OcrUiState> = _uiState.asStateFlow()

    fun selectScript(script: OcrScript) {
        _uiState.value = _uiState.value.copy(selectedScript = script)
    }

    fun recognizePdf(uriString: String) {
        val meta = safFileManager.getMetadata(uriString)
        _uiState.value = _uiState.value.copy(
            selectedName = meta.displayName,
            isProcessing = true,
            error = null,
            ocrResult = null
        )
        viewModelScope.launch {
            when (val res = pdfRepository.runOcrOnPdf(uriString, emptyList(), _uiState.value.selectedScript)) {
                is PdfOperationOutcome.Success -> {
                    _uiState.value = _uiState.value.copy(isProcessing = false, ocrResult = res.data)
                }
                is PdfOperationOutcome.Failure -> {
                    _uiState.value = _uiState.value.copy(isProcessing = false, error = res.error.message)
                }
            }
        }
    }

    fun recognizeImage(uriString: String) {
        val meta = safFileManager.getMetadata(uriString)
        _uiState.value = _uiState.value.copy(
            selectedName = meta.displayName,
            isProcessing = true,
            error = null,
            ocrResult = null
        )
        viewModelScope.launch {
            when (val res = pdfRepository.runOcrOnImage(uriString, _uiState.value.selectedScript)) {
                is PdfOperationOutcome.Success -> {
                    _uiState.value = _uiState.value.copy(isProcessing = false, ocrResult = res.data)
                }
                is PdfOperationOutcome.Failure -> {
                    _uiState.value = _uiState.value.copy(isProcessing = false, error = res.error.message)
                }
            }
        }
    }
}

@Composable
fun OcrScreen(
    onNavigateBack: () -> Unit,
    viewModel: OcrViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val pickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.safFileManager.takePersistableReadPermission(uri)
            viewModel.recognizePdf(uri.toString())
        }
    }

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.safFileManager.takePersistableReadPermission(uri)
            viewModel.recognizeImage(uri.toString())
        }
    }

    Scaffold(
        topBar = {
            SmartPdfTopBar(title = "On-Device OCR", onNavigateBack = onNavigateBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Supported Recognition Scripts (Offline)", style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                OcrScript.entries.forEachIndexed { index, script ->
                    SegmentedButton(
                        selected = state.selectedScript == script,
                        onClick = { viewModel.selectScript(script) },
                        shape = SegmentedButtonDefaults.itemShape(index, OcrScript.entries.size)
                    ) {
                        Text(script.displayName)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
                    enabled = !state.isProcessing,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("OCR PDF")
                }
                OutlinedButton(
                    onClick = { pickImageLauncher.launch(arrayOf("image/*")) },
                    enabled = !state.isProcessing,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("OCR Image")
                }
            }

            if (state.isProcessing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text("Running on-device text recognition on ${state.selectedName ?: "document"}...")
            }

            if (state.error != null) ErrorMessageCard(state.error!!)

            val resultText = state.ocrResult?.combinedText
            if (resultText != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("OCR Text", resultText))
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    FilledTonalButton(onClick = {
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, resultText)
                        }
                        context.startActivity(Intent.createChooser(share, "Share Extracted Text"))
                    }) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Text(
                        text = resultText,
                        modifier = Modifier
                            .padding(14.dp)
                            .verticalScroll(rememberScrollState()),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}
