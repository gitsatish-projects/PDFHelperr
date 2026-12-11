package com.satiiish.smartpdf.feature.viewer

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.satiiish.smartpdf.core.common.Formatters
import com.satiiish.smartpdf.core.common.IoDispatcher
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.core.ui.ErrorMessageCard
import com.satiiish.smartpdf.core.ui.SmartPdfTopBar
import com.satiiish.smartpdf.domain.model.PdfAppError
import com.satiiish.smartpdf.domain.model.PdfDocumentInfo
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.domain.model.PdfSearchHit
import com.satiiish.smartpdf.domain.repository.DocumentHistoryRepository
import com.satiiish.smartpdf.domain.repository.PdfOperationsRepository
import com.satiiish.smartpdf.domain.usecase.InspectPdfUseCase
import com.satiiish.smartpdf.pdfengine.viewer.PdfRenderSession
import com.satiiish.smartpdf.pdfengine.viewer.PdfViewerEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class ViewerUiState(
    val isLoading: Boolean = true,
    val docInfo: PdfDocumentInfo? = null,
    val pageCount: Int = 0,
    val isFavorite: Boolean = false,
    val requiresPassword: Boolean = false,
    val passwordError: String? = null,
    val error: String? = null,
    val searchHits: List<PdfSearchHit> = emptyList(),
    val isSearching: Boolean = false
)

@HiltViewModel
class ViewerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    val safFileManager: SafFileManager,
    private val inspectPdfUseCase: InspectPdfUseCase,
    private val pdfRepository: PdfOperationsRepository,
    private val historyRepository: DocumentHistoryRepository,
    private val viewerEngine: PdfViewerEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(ViewerUiState())
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    private var currentUri: String = ""
    private var currentPassword: String? = null
    private var tempFile: File? = null
    private var session: PdfRenderSession? = null

    fun loadDocument(uriString: String, password: String? = null) {
        if (currentUri == uriString && password == currentPassword && session != null) return
        currentUri = uriString
        currentPassword = password
        _uiState.value = _uiState.value.copy(isLoading = true, error = null, passwordError = null)

        viewModelScope.launch {
            closeSession()
            val inspectOutcome = inspectPdfUseCase(uriString, password, recordRecent = true)
            when (inspectOutcome) {
                is PdfOperationOutcome.Failure -> {
                    when (val err = inspectOutcome.error) {
                        is PdfAppError.PasswordRequired -> {
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                requiresPassword = true,
                                passwordError = null
                            )
                        }
                        is PdfAppError.InvalidPassword -> {
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                requiresPassword = true,
                                passwordError = err.message
                            )
                        }
                        else -> {
                            _uiState.value = _uiState.value.copy(isLoading = false, error = err.message)
                        }
                    }
                }
                is PdfOperationOutcome.Success -> {
                    val info = inspectOutcome.data
                    val opened = withContext(ioDispatcher) {
                        val copied = safFileManager.copyUriToTempFile(uriString, "view_")
                        tempFile = copied
                        val workDir = File(context.cacheDir, "view_work")
                        viewerEngine.openRenderSession(copied, workDir, password)
                    }
                    when (opened) {
                        is PdfOperationOutcome.Failure -> {
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                error = opened.error.message
                            )
                        }
                        is PdfOperationOutcome.Success -> {
                            session = opened.data
                            val fav = historyRepository.observeFavoriteDocuments().first()
                                .any { it.uriString == uriString }
                            _uiState.value = _uiState.value.copy(
                                isLoading = false,
                                docInfo = info,
                                pageCount = opened.data.pageCount,
                                isFavorite = fav,
                                requiresPassword = false,
                                passwordError = null
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun renderPage(pageIndex: Int, widthPx: Int): Bitmap? {
        val activeSession = session ?: return null
        return withContext(ioDispatcher) {
            runCatching { activeSession.renderPage(pageIndex, widthPx) }.getOrNull()
        }
    }

    fun search(query: String) {
        if (currentUri.isBlank()) return
        _uiState.value = _uiState.value.copy(isSearching = true)
        viewModelScope.launch {
            when (val res = pdfRepository.searchText(currentUri, query, currentPassword)) {
                is PdfOperationOutcome.Success -> {
                    _uiState.value = _uiState.value.copy(isSearching = false, searchHits = res.data)
                }
                is PdfOperationOutcome.Failure -> {
                    _uiState.value = _uiState.value.copy(isSearching = false, error = res.error.message)
                }
            }
        }
    }

    fun toggleFavorite() {
        if (currentUri.isBlank()) return
        viewModelScope.launch {
            historyRepository.toggleFavorite(currentUri)
            _uiState.value = _uiState.value.copy(isFavorite = !_uiState.value.isFavorite)
        }
    }

    private fun closeSession() {
        session?.close()
        session = null
        tempFile?.delete()
        tempFile = null
    }

    override fun onCleared() {
        closeSession()
        super.onCleared()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    uriString: String,
    onNavigateBack: () -> Unit,
    viewModel: ViewerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var showInfoSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(uriString) {
        viewModel.loadDocument(uriString)
    }

    if (state.requiresPassword) {
        var passwordInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onNavigateBack,
            title = { Text("Password Required") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This PDF is encrypted. Enter its password to open.")
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Password") },
                        singleLine = true,
                        isError = state.passwordError != null
                    )
                    if (state.passwordError != null) {
                        Text(state.passwordError!!, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.loadDocument(uriString, passwordInput) }) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = onNavigateBack) { Text("Cancel") }
            }
        )
    }

    if (showInfoSheet && state.docInfo != null) {
        val info = state.docInfo!!
        ModalBottomSheet(onDismissRequest = { showInfoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Document Information", style = MaterialTheme.typography.titleLarge)
                Text("Name: ${info.displayName}")
                Text("Size: ${Formatters.formatFileSize(info.sizeBytes)}")
                Text("Pages: ${info.pageCount}")
                Text("PDF Version: ${info.pdfVersion ?: "Unknown"}")
                Text("Encrypted: ${if (info.isEncrypted) "Yes" else "No"}")
                Text("Mixed Page Sizes: ${if (info.hasMixedPageSizes) "Yes" else "No"}")
                if (!info.title.isNullOrBlank()) Text("Title: ${info.title}")
                if (!info.author.isNullOrBlank()) Text("Author: ${info.author}")
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showSearchSheet) {
        ModalBottomSheet(onDismissRequest = { showSearchSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Search Text in Document", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Keyword") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Button(
                        onClick = { viewModel.search(searchQuery) },
                        enabled = searchQuery.isNotBlank() && !state.isSearching
                    ) {
                        Text("Find")
                    }
                }
                if (state.isSearching) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                state.searchHits.forEach { hit ->
                    Card(onClick = {
                        showSearchSheet = false
                        scope.launch { listState.animateScrollToItem(hit.pageIndex) }
                    }) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "Page ${hit.pageIndex + 1} (${hit.occurrenceCountOnPage} match)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text("...${hit.snippet}...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showJumpDialog && state.pageCount > 0) {
        var pageText by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("Jump to Page (1-${state.pageCount})") },
            text = {
                OutlinedTextField(
                    value = pageText,
                    onValueChange = { pageText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Page Number") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = pageText.toIntOrNull()?.coerceIn(1, state.pageCount)
                    if (target != null) {
                        scope.launch { listState.animateScrollToItem(target - 1) }
                    }
                    showJumpDialog = false
                }) {
                    Text("Go")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        topBar = {
            SmartPdfTopBar(
                title = state.docInfo?.displayName ?: "PDF Reader",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = { showSearchSheet = true }) {
                        Icon(Icons.Default.Search, contentDescription = "Search text")
                    }
                    IconButton(onClick = viewModel::toggleFavorite) {
                        Icon(
                            if (state.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite"
                        )
                    }
                    IconButton(onClick = { showInfoSheet = true }) {
                        Icon(Icons.Default.Info, contentDescription = "Document info")
                    }
                    IconButton(onClick = {
                        context.startActivity(viewModel.safFileManager.buildShareIntent(uriString))
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share PDF")
                    }
                }
            )
        },
        bottomBar = {
            if (state.pageCount > 0) {
                Surface(tonalElevation = 3.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val currentPage = (listState.firstVisibleItemIndex + 1).coerceAtMost(state.pageCount)
                        TextButton(onClick = { showJumpDialog = true }) {
                            Text("Page $currentPage / ${state.pageCount}")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = {
                                zoomScale = (zoomScale - 0.25f).coerceIn(1f, 3.5f)
                                if (zoomScale == 1f) panX = 0f
                            }) {
                                Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out")
                            }
                            Text("${(zoomScale * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                            IconButton(onClick = {
                                zoomScale = (zoomScale + 0.25f).coerceIn(1f, 3.5f)
                            }) {
                                Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in")
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF2B2F36))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (zoomScale * zoom).coerceIn(1f, 3.5f)
                        zoomScale = nextScale
                        panX = if (nextScale > 1f) {
                            (panX + pan.x).coerceIn(-600f, 600f)
                        } else {
                            0f
                        }
                    }
                }
        ) {
            when {
                state.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                state.error != null -> {
                    ErrorMessageCard(
                        message = state.error!!,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp)
                    )
                }
                state.pageCount > 0 -> {
                    val pageIndices = remember(state.pageCount) { (0 until state.pageCount).toList() }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = zoomScale,
                                scaleY = zoomScale,
                                translationX = panX
                            ),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(pageIndices, key = { it }) { pageIdx ->
                            PdfPageItem(
                                pageIndex = pageIdx,
                                render = { width -> viewModel.renderPage(pageIdx, width) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageItem(
    pageIndex: Int,
    render: suspend (Int) -> Bitmap?
) {
    var bitmap by remember(pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(pageIndex) {
        val bmp = render(1080)
        bitmap = bmp
    }

    DisposableEffect(pageIndex) {
        onDispose {
            bitmap?.recycle()
            bitmap = null
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
    }
}
