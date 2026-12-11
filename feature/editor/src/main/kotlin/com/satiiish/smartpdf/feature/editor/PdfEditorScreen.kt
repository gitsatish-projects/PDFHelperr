package com.satiiish.smartpdf.feature.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.satiiish.smartpdf.core.common.Formatters
import com.satiiish.smartpdf.core.common.IoDispatcher
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.core.ui.ErrorMessageCard
import com.satiiish.smartpdf.core.ui.OperationSuccessCard
import com.satiiish.smartpdf.core.ui.SmartPdfTopBar
import com.satiiish.smartpdf.domain.model.PdfAnnotationSpec
import com.satiiish.smartpdf.domain.model.PdfDocumentInfo
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.domain.usecase.ApplyAnnotationsUseCase
import com.satiiish.smartpdf.pdfengine.viewer.PdfRenderSession
import com.satiiish.smartpdf.pdfengine.viewer.PdfViewerEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject

enum class EditorTool(val label: String) {
    TEXT("Text"),
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    DRAW("Draw"),
    SIGNATURE("Sign")
}

data class EditorUiState(
    val inputUri: String? = null,
    val displayName: String = "",
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val selectedTool: EditorTool = EditorTool.TEXT,
    val annotations: List<PdfAnnotationSpec> = emptyList(),
    val pendingSignaturePng: ByteArray? = null,
    val isProcessing: Boolean = false,
    val error: String? = null,
    val result: PdfDocumentInfo? = null
)

@HiltViewModel
class EditorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    val safFileManager: SafFileManager,
    private val viewerEngine: PdfViewerEngine,
    private val applyAnnotationsUseCase: ApplyAnnotationsUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private var tempFile: File? = null
    private var session: PdfRenderSession? = null

    fun selectPdf(uriString: String) {
        val meta = safFileManager.getMetadata(uriString)
        _uiState.value = EditorUiState(
            inputUri = uriString,
            displayName = meta.displayName,
            isProcessing = true
        )
        viewModelScope.launch {
            closeSession()
            val opened = withContext(ioDispatcher) {
                val copied = safFileManager.copyUriToTempFile(uriString, "edit_")
                tempFile = copied
                viewerEngine.openRenderSession(copied, File(context.cacheDir, "edit_work"))
            }
            when (opened) {
                is PdfOperationOutcome.Success -> {
                    session = opened.data
                    _uiState.value = _uiState.value.copy(
                        isProcessing = false,
                        pageCount = opened.data.pageCount,
                        currentPage = 0
                    )
                }
                is PdfOperationOutcome.Failure -> {
                    _uiState.value = _uiState.value.copy(isProcessing = false, error = opened.error.message)
                }
            }
        }
    }

    suspend fun renderCurrentPage(pageIndex: Int): Bitmap? {
        val s = session ?: return null
        return withContext(ioDispatcher) {
            runCatching { s.renderPage(pageIndex, 1080) }.getOrNull()
        }
    }

    fun selectTool(tool: EditorTool) {
        _uiState.value = _uiState.value.copy(selectedTool = tool)
    }

    fun changePage(delta: Int) {
        val target = (_uiState.value.currentPage + delta).coerceIn(0, (_uiState.value.pageCount - 1).coerceAtLeast(0))
        _uiState.value = _uiState.value.copy(currentPage = target)
    }

    fun setPendingSignature(pngBytes: ByteArray) {
        _uiState.value = _uiState.value.copy(pendingSignaturePng = pngBytes, selectedTool = EditorTool.SIGNATURE)
    }

    fun addAnnotation(spec: PdfAnnotationSpec) {
        _uiState.value = _uiState.value.copy(annotations = _uiState.value.annotations + spec, result = null)
    }

    fun undoLast() {
        val list = _uiState.value.annotations
        if (list.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(annotations = list.dropLast(1))
        }
    }

    fun saveAnnotatedPdf(outputUriString: String) {
        val uri = _uiState.value.inputUri ?: return
        val list = _uiState.value.annotations
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null, result = null)
        viewModelScope.launch {
            // Zero disruptive ads during/immediately around document editing & signing
            when (val res = applyAnnotationsUseCase(uri, list, outputUriString)) {
                is PdfOperationOutcome.Success -> {
                    _uiState.value = _uiState.value.copy(isProcessing = false, result = res.data)
                }
                is PdfOperationOutcome.Failure -> {
                    _uiState.value = _uiState.value.copy(isProcessing = false, error = res.error.message)
                }
            }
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

@Composable
fun PdfEditorScreen(
    onNavigateBack: () -> Unit,
    onOpenPdf: (String) -> Unit,
    viewModel: EditorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    var showTextDialog by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var showSignaturePad by remember { mutableStateOf(false) }

    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    LaunchedEffect(state.inputUri, state.currentPage, state.pageCount) {
        if (state.pageCount > 0) {
            pageBitmap?.recycle()
            pageBitmap = viewModel.renderCurrentPage(state.currentPage)
        }
    }

    val pickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.safFileManager.takePersistableReadPermission(uri)
            viewModel.selectPdf(uri.toString())
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        if (destUri != null) {
            viewModel.saveAnnotatedPdf(destUri.toString())
        }
    }

    if (showTextDialog != null) {
        val (nx, ny) = showTextDialog!!
        var noteText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTextDialog = null },
            title = { Text("Add Text Annotation") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Text") },
                    singleLine = false
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (noteText.isNotBlank()) {
                            viewModel.addAnnotation(
                                PdfAnnotationSpec.TextNote(state.currentPage, nx, ny, noteText.trim())
                            )
                        }
                        showTextDialog = null
                    }
                ) { Text("Place") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = null }) { Text("Cancel") }
            }
        )
    }

    if (showSignaturePad) {
        SignaturePadDialog(
            onDismiss = { showSignaturePad = false },
            onConfirm = { pngBytes ->
                viewModel.setPendingSignature(pngBytes)
                showSignaturePad = false
            }
        )
    }

    Scaffold(
        topBar = {
            SmartPdfTopBar(
                title = "Annotate & Visual Sign",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = viewModel::undoLast, enabled = state.annotations.isNotEmpty()) {
                        Icon(Icons.Default.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        onClick = {
                            val base = Formatters.sanitizePdfBaseName(state.displayName)
                            savePdfLauncher.launch("${base}_annotated.pdf")
                        },
                        enabled = state.annotations.isNotEmpty() && !state.isProcessing
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save PDF")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (state.inputUri == null) "Select PDF" else state.displayName)
                }
                if (state.pageCount > 1) {
                    OutlinedButton(onClick = { viewModel.changePage(-1) }, enabled = state.currentPage > 0) {
                        Text("<")
                    }
                    Text(
                        "${state.currentPage + 1}/${state.pageCount}",
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    OutlinedButton(
                        onClick = { viewModel.changePage(1) },
                        enabled = state.currentPage < state.pageCount - 1
                    ) {
                        Text(">")
                    }
                }
            }

            // Explicit legal/technical distinction required by Section 6D & 6G
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    "Note: Visual signatures place an image overlay (not a cryptographic PKCS#7 digital signature), and annotations are not permanent redaction.",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EditorTool.entries.forEach { tool ->
                    FilterChip(
                        selected = state.selectedTool == tool,
                        onClick = {
                            viewModel.selectTool(tool)
                            if (tool == EditorTool.SIGNATURE && state.pendingSignaturePng == null) {
                                showSignaturePad = true
                            }
                        },
                        label = { Text(tool.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            if (state.selectedTool == EditorTool.SIGNATURE) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { showSignaturePad = true }) {
                        Text(if (state.pendingSignaturePng == null) "Draw Signature" else "Redraw Signature")
                    }
                    Text(
                        if (state.pendingSignaturePng != null) "Tap page to place signature" else "Draw signature first",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (state.isProcessing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (state.error != null) ErrorMessageCard(state.error!!)
            if (state.result != null) {
                val res = state.result!!
                OperationSuccessCard(
                    title = "Saved Annotated PDF",
                    subtitle = "${res.displayName} • ${Formatters.formatFileSize(res.sizeBytes)}",
                    onOpenDocument = { onOpenPdf(res.uriString) },
                    onShareDocument = { context.startActivity(viewModel.safFileManager.buildShareIntent(res.uriString)) }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFF2B2F36)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = pageBitmap
                if (bmp != null && !bmp.isRecycled) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f))
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(state.selectedTool, state.currentPage, state.pendingSignaturePng) {
                                detectTapGestures { offset ->
                                    val nx = (offset.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val ny = (offset.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    when (state.selectedTool) {
                                        EditorTool.TEXT -> showTextDialog = nx to ny
                                        EditorTool.SIGNATURE -> {
                                            val png = state.pendingSignaturePng
                                            if (png != null) {
                                                viewModel.addAnnotation(
                                                    PdfAnnotationSpec.VisualSignature(
                                                        pageIndex = state.currentPage,
                                                        normalizedLeft = (nx - 0.15f).coerceIn(0f, 0.7f),
                                                        normalizedTop = (ny - 0.05f).coerceIn(0f, 0.9f),
                                                        normalizedWidth = 0.30f,
                                                        normalizedHeight = 0.10f,
                                                        pngBytes = png
                                                    )
                                                )
                                            } else {
                                                showSignaturePad = true
                                            }
                                        }
                                        else -> Unit
                                    }
                                }
                            }
                            .pointerInput(state.selectedTool, state.currentPage) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        dragStart = start
                                        dragPoints = listOf(start)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        dragPoints = dragPoints + change.position
                                    },
                                    onDragEnd = {
                                        val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                        val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                        val s = dragStart
                                        val e = dragPoints.lastOrNull()
                                        if (s != null && e != null) {
                                            when (state.selectedTool) {
                                                EditorTool.HIGHLIGHT -> viewModel.addAnnotation(
                                                    PdfAnnotationSpec.HighlightRect(
                                                        pageIndex = state.currentPage,
                                                        normalizedLeft = minOf(s.x, e.x) / w,
                                                        normalizedTop = minOf(s.y, e.y) / h,
                                                        normalizedRight = maxOf(s.x, e.x) / w,
                                                        normalizedBottom = (maxOf(s.y, e.y) / h).coerceAtLeast(minOf(s.y, e.y) / h + 0.03f)
                                                    )
                                                )
                                                EditorTool.UNDERLINE -> viewModel.addAnnotation(
                                                    PdfAnnotationSpec.UnderlineStroke(
                                                        pageIndex = state.currentPage,
                                                        normalizedStartX = minOf(s.x, e.x) / w,
                                                        normalizedEndX = maxOf(s.x, e.x) / w,
                                                        normalizedY = e.y / h
                                                    )
                                                )
                                                EditorTool.DRAW -> viewModel.addAnnotation(
                                                    PdfAnnotationSpec.InkPath(
                                                        pageIndex = state.currentPage,
                                                        normalizedPoints = dragPoints.map { (it.x / w) to (it.y / h) }
                                                    )
                                                )
                                                else -> Unit
                                            }
                                        }
                                        dragStart = null
                                        dragPoints = emptyList()
                                    }
                                )
                            }
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Editable PDF Page",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            state.annotations.filter { it.pageIndex == state.currentPage }.forEach { spec ->
                                when (spec) {
                                    is PdfAnnotationSpec.HighlightRect -> drawRect(
                                        color = Color(0x66FFEB3B),
                                        topLeft = Offset(spec.normalizedLeft * w, spec.normalizedTop * h),
                                        size = Size(
                                            (spec.normalizedRight - spec.normalizedLeft) * w,
                                            (spec.normalizedBottom - spec.normalizedTop) * h
                                        )
                                    )
                                    is PdfAnnotationSpec.UnderlineStroke -> drawLine(
                                        color = Color(0xFF1565C0),
                                        start = Offset(spec.normalizedStartX * w, spec.normalizedY * h),
                                        end = Offset(spec.normalizedEndX * w, spec.normalizedY * h),
                                        strokeWidth = 4f
                                    )
                                    is PdfAnnotationSpec.InkPath -> {
                                        for (i in 0 until spec.normalizedPoints.lastIndex) {
                                            val p1 = spec.normalizedPoints[i]
                                            val p2 = spec.normalizedPoints[i + 1]
                                            drawLine(
                                                color = Color(0xFFD32F2F),
                                                start = Offset(p1.first * w, p1.second * h),
                                                end = Offset(p2.first * w, p2.second * h),
                                                strokeWidth = 5f,
                                                cap = StrokeCap.Round
                                            )
                                        }
                                    }
                                    is PdfAnnotationSpec.TextNote -> drawCircle(
                                        color = Color(0xFF1B4965),
                                        radius = 12f,
                                        center = Offset(spec.normalizedX * w, spec.normalizedY * h),
                                        style = Stroke(width = 3f)
                                    )
                                    is PdfAnnotationSpec.VisualSignature -> drawRect(
                                        color = Color(0x552D6A4F),
                                        topLeft = Offset(spec.normalizedLeft * w, spec.normalizedTop * h),
                                        size = Size(spec.normalizedWidth * w, spec.normalizedHeight * h)
                                    )
                                }
                            }
                            if (dragPoints.size >= 2 && state.selectedTool == EditorTool.DRAW) {
                                for (i in 0 until dragPoints.lastIndex) {
                                    drawLine(
                                        color = Color(0xFFD32F2F),
                                        start = dragPoints[i],
                                        end = dragPoints[i + 1],
                                        strokeWidth = 5f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        "Select a PDF above to annotate or sign",
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SignaturePadDialog(
    onDismiss: () -> Unit,
    onConfirm: (ByteArray) -> Unit
) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var boxSize by remember { mutableStateOf(IntSize(600, 260)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Draw Visual Signature") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sign inside the box below:", style = MaterialTheme.typography.bodyMedium)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .background(Color.White)
                        .onSizeChanged { boxSize = it }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { start -> activeStroke = listOf(start) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activeStroke = activeStroke + change.position
                                },
                                onDragEnd = {
                                    if (activeStroke.size >= 2) strokes.add(activeStroke)
                                    activeStroke = emptyList()
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        (strokes + listOf(activeStroke)).forEach { line ->
                            for (i in 0 until line.lastIndex) {
                                drawLine(
                                    color = Color.Black,
                                    start = line[i],
                                    end = line[i + 1],
                                    strokeWidth = 6f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = { strokes.clear() }) { Text("Clear Pad") }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bmp = Bitmap.createBitmap(
                        boxSize.width.coerceAtLeast(300),
                        boxSize.height.coerceAtLeast(150),
                        Bitmap.Config.ARGB_8888
                    )
                    val canvas = Canvas(bmp)
                    val paint = Paint().apply {
                        color = android.graphics.Color.BLACK
                        strokeWidth = 7f
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        isAntiAlias = true
                    }
                    strokes.forEach { pts ->
                        if (pts.size >= 2) {
                            val path = Path().apply {
                                moveTo(pts.first().x, pts.first().y)
                                pts.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            canvas.drawPath(path, paint)
                        }
                    }
                    val bytes = ByteArrayOutputStream().use { baos ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
                        baos.toByteArray()
                    }
                    bmp.recycle()
                    onConfirm(bytes)
                },
                enabled = strokes.isNotEmpty()
            ) {
                Text("Use Signature")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
