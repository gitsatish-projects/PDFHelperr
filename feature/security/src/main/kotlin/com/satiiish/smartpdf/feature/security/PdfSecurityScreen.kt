package com.satiiish.smartpdf.feature.security

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.satiiish.smartpdf.domain.model.*
import com.satiiish.smartpdf.domain.repository.PdfOperationsRepository
import com.satiiish.smartpdf.domain.usecase.ProtectPdfUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SecurityUiState(
    val inputUri: String? = null,
    val displayName: String = "",
    val strength: EncryptionStrength = EncryptionStrength.AES_256,
    val allowPrint: Boolean = true,
    val allowCopy: Boolean = false,
    val isProcessing: Boolean = false,
    val error: String? = null,
    val result: PdfDocumentInfo? = null
)

@HiltViewModel
class SecurityViewModel @Inject constructor(
    val safFileManager: SafFileManager,
    private val protectPdfUseCase: ProtectPdfUseCase,
    private val pdfRepository: PdfOperationsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SecurityUiState())
    val uiState: StateFlow<SecurityUiState> = _uiState.asStateFlow()

    fun selectPdf(uriString: String) {
        val meta = safFileManager.getMetadata(uriString)
        _uiState.value = _uiState.value.copy(
            inputUri = uriString,
            displayName = meta.displayName,
            error = null,
            result = null
        )
    }

    fun setStrength(strength: EncryptionStrength) {
        _uiState.value = _uiState.value.copy(strength = strength)
    }

    fun setAllowPrint(allow: Boolean) {
        _uiState.value = _uiState.value.copy(allowPrint = allow)
    }

    fun setAllowCopy(allow: Boolean) {
        _uiState.value = _uiState.value.copy(allowCopy = allow)
    }

    fun protect(userPassword: String, ownerPassword: String, outputUriString: String) {
        val uri = _uiState.value.inputUri ?: return
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null, result = null)
        viewModelScope.launch {
            val perms = PdfSecurityPermissions(
                allowPrinting = _uiState.value.allowPrint,
                allowContentExtraction = _uiState.value.allowCopy,
                allowModification = false
            )
            when (val res = protectPdfUseCase(uri, userPassword, ownerPassword, perms, _uiState.value.strength, outputUriString)) {
                is PdfOperationOutcome.Success -> _uiState.value = _uiState.value.copy(isProcessing = false, result = res.data)
                is PdfOperationOutcome.Failure -> _uiState.value = _uiState.value.copy(isProcessing = false, error = res.error.message)
            }
        }
    }

    fun unlock(password: String, outputUriString: String) {
        val uri = _uiState.value.inputUri ?: return
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null, result = null)
        viewModelScope.launch {
            when (val res = pdfRepository.unlockPdf(uri, password, outputUriString)) {
                is PdfOperationOutcome.Success -> _uiState.value = _uiState.value.copy(isProcessing = false, result = res.data)
                is PdfOperationOutcome.Failure -> _uiState.value = _uiState.value.copy(isProcessing = false, error = res.error.message)
            }
        }
    }
}

@Composable
fun PdfSecurityScreen(
    onNavigateBack: () -> Unit,
    onOpenPdf: (String) -> Unit,
    viewModel: SecurityViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var userPassword by remember { mutableStateOf("") }
    var ownerPassword by remember { mutableStateOf("") }
    var unlockPassword by remember { mutableStateOf("") }

    val pickPdfLauncher = rememberLauncherForActivityResult(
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
            if (selectedTab == 0) {
                viewModel.protect(userPassword, ownerPassword, destUri.toString())
            } else {
                viewModel.unlock(unlockPassword, destUri.toString())
            }
        }
    }

    Scaffold(
        topBar = {
            SmartPdfTopBar(title = "PDF Security", onNavigateBack = onNavigateBack)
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
            Button(
                onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (state.inputUri == null) "Select PDF" else state.displayName)
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Password Lock") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Unlock PDF") })
            }

            if (selectedTab == 0) {
                OutlinedTextField(
                    value = userPassword,
                    onValueChange = { userPassword = it },
                    label = { Text("Open Password (min 4 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ownerPassword,
                    onValueChange = { ownerPassword = it },
                    label = { Text("Owner / Permissions Password (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    EncryptionStrength.entries.forEachIndexed { idx, s ->
                        SegmentedButton(
                            selected = state.strength == s,
                            onClick = { viewModel.setStrength(s) },
                            shape = SegmentedButtonDefaults.itemShape(idx, EncryptionStrength.entries.size)
                        ) {
                            Text(s.label)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow Printing")
                    Switch(checked = state.allowPrint, onCheckedChange = viewModel::setAllowPrint)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow Text / Content Copying")
                    Switch(checked = state.allowCopy, onCheckedChange = viewModel::setAllowCopy)
                }
                Button(
                    onClick = {
                        val base = Formatters.sanitizePdfBaseName(state.displayName)
                        saveLauncher.launch("${base}_protected.pdf")
                    },
                    enabled = state.inputUri != null && userPassword.length >= 4 && !state.isProcessing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Encrypt & Save As...")
                }
            } else {
                OutlinedTextField(
                    value = unlockPassword,
                    onValueChange = { unlockPassword = it },
                    label = { Text("Current PDF Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val base = Formatters.sanitizePdfBaseName(state.displayName)
                        saveLauncher.launch("${base}_unlocked.pdf")
                    },
                    enabled = state.inputUri != null && unlockPassword.isNotEmpty() && !state.isProcessing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock & Save As...")
                }
            }

            if (state.isProcessing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (state.error != null) ErrorMessageCard(state.error!!)
            if (state.result != null) {
                val res = state.result!!
                OperationSuccessCard(
                    title = if (res.isEncrypted) "Encrypted (${state.strength.label})" else "Unlocked PDF Saved",
                    subtitle = "${res.displayName} • ${Formatters.formatFileSize(res.sizeBytes)}",
                    onOpenDocument = { onOpenPdf(res.uriString) },
                    onShareDocument = { context.startActivity(viewModel.safFileManager.buildShareIntent(res.uriString)) }
                )
            }
        }
    }
}
