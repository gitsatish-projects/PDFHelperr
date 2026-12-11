package com.satiiish.smartpdf.feature.scanner

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.satiiish.smartpdf.core.common.Formatters
import com.satiiish.smartpdf.core.common.IoDispatcher
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.core.ui.EmptyStateView
import com.satiiish.smartpdf.core.ui.ErrorMessageCard
import com.satiiish.smartpdf.core.ui.OperationSuccessCard
import com.satiiish.smartpdf.core.ui.SmartPdfTopBar
import com.satiiish.smartpdf.domain.model.PdfDocumentInfo
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.domain.model.PdfToolType
import com.satiiish.smartpdf.domain.repository.EntitlementRepository
import com.satiiish.smartpdf.domain.repository.RemoteConfigRepository
import com.satiiish.smartpdf.domain.usecase.ImagesToPdfUseCase
import com.satiiish.smartpdf.monetization.ads.AdController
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
import java.io.FileOutputStream
import javax.inject.Inject
import kotlin.math.roundToInt

data class ScannedPageItem(
    val id: String,
    val sourceUri: String,
    val rotationDegrees: Int = 0,
    val cropMarginPercent: Float = 0f,
    val enhanceDocumentContrast: Boolean = false,
    val adjustedPreviewUri: String = sourceUri
)

data class ScannerUiState(
    val pages: List<ScannedPageItem> = emptyList(),
    val isProcessing: Boolean = false,
    val error: String? = null,
    val result: PdfDocumentInfo? = null
)

@HiltViewModel
class ScannerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    val safFileManager: SafFileManager,
    private val imagesToPdfUseCase: ImagesToPdfUseCase,
    private val entitlementRepository: EntitlementRepository,
    private val remoteConfigRepository: RemoteConfigRepository,
    private val adController: AdController
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    fun addImages(uris: List<String>) {
        val added = uris.mapIndexed { idx, uri ->
            ScannedPageItem(id = "${System.currentTimeMillis()}_$idx", sourceUri = uri)
        }
        _uiState.value = _uiState.value.copy(
            pages = _uiState.value.pages + added,
            error = null,
            result = null
        )
    }

    fun removePage(index: Int) {
        val list = _uiState.value.pages.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            _uiState.value = _uiState.value.copy(pages = list)
        }
    }

    fun applyPageAdjustment(
        index: Int,
        rotationDegrees: Int,
        cropMarginPercent: Float,
        enhanceContrast: Boolean
    ) {
        val current = _uiState.value.pages.getOrNull(index) ?: return
        viewModelScope.launch {
            val processedUri = withContext(ioDispatcher) {
                renderAdjustedImage(current.sourceUri, rotationDegrees, cropMarginPercent, enhanceContrast)
            }
            if (processedUri != null) {
                val list = _uiState.value.pages.toMutableList()
                list[index] = current.copy(
                    rotationDegrees = rotationDegrees,
                    cropMarginPercent = cropMarginPercent,
                    enhanceDocumentContrast = enhanceContrast,
                    adjustedPreviewUri = processedUri
                )
                _uiState.value = _uiState.value.copy(pages = list)
            }
        }
    }

    fun buildPdf(outputUriString: String, isFromCamera: Boolean, hostActivity: Activity?) {
        val imageUris = _uiState.value.pages.map { it.adjustedPreviewUri }
        _uiState.value = _uiState.value.copy(isProcessing = true, error = null, result = null)
        viewModelScope.launch {
            val tool = if (isFromCamera) PdfToolType.SCANNER else PdfToolType.IMAGE_TO_PDF
            when (val res = imagesToPdfUseCase(imageUris, outputUriString, tool)) {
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

    private fun renderAdjustedImage(
        uriString: String,
        rotationDegrees: Int,
        cropMarginPercent: Float,
        enhanceContrast: Boolean
    ): String? {
        val tempIn = runCatching { safFileManager.copyUriToTempFile(uriString, "adj_in_", ".jpg") }.getOrNull()
            ?: return null
        return try {
            val src = BitmapFactory.decodeFile(tempIn.absolutePath) ?: return null
            val rotated = if (rotationDegrees % 360 != 0) {
                val m = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true).also {
                    if (it !== src) src.recycle()
                }
            } else src

            val trim = (cropMarginPercent.coerceIn(0f, 30f) / 100f)
            val cropX = (rotated.width * trim).roundToInt()
            val cropY = (rotated.height * trim).roundToInt()
            val cropW = (rotated.width - cropX * 2).coerceAtLeast(32)
            val cropH = (rotated.height - cropY * 2).coerceAtLeast(32)
            val cropped = if (trim > 0.005f) {
                Bitmap.createBitmap(rotated, cropX, cropY, cropW, cropH).also {
                    if (it !== rotated) rotated.recycle()
                }
            } else rotated

            val finalBmp = if (enhanceContrast) {
                val out = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val cm = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 1.35f
                val translate = (-0.5f * contrast + 0.5f) * 255f
                cm.postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            contrast, 0f, 0f, 0f, translate,
                            0f, contrast, 0f, 0f, translate,
                            0f, 0f, contrast, 0f, translate,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
                val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
                canvas.drawBitmap(cropped, 0f, 0f, paint)
                cropped.recycle()
                out
            } else cropped

            val scanDir = File(context.cacheDir, "scan_pages").apply { mkdirs() }
            val outFile = File.createTempFile("scan_adj_", ".jpg", scanDir)
            FileOutputStream(outFile).use { fos ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }
            finalBmp.recycle()
            Uri.fromFile(outFile).toString()
        } finally {
            tempIn.delete()
        }
    }
}

@Composable
fun ScannerAndImageToPdfScreen(
    onNavigateBack: () -> Unit,
    onOpenPdf: (String) -> Unit,
    viewModel: ScannerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var cameraMode by remember { mutableStateOf(false) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) cameraMode = true
    }

    val pickImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { viewModel.safFileManager.takePersistableReadPermission(it) }
            viewModel.addImages(uris.map { it.toString() })
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        if (destUri != null) {
            viewModel.buildPdf(destUri.toString(), isFromCamera = cameraMode, hostActivity = context as? Activity)
        }
    }

    if (editingIndex != null) {
        val idx = editingIndex!!
        val page = state.pages.getOrNull(idx)
        if (page != null) {
            var rot by remember(idx) { mutableIntStateOf(page.rotationDegrees) }
            var crop by remember(idx) { mutableFloatStateOf(page.cropMarginPercent) }
            var enhance by remember(idx) { mutableStateOf(page.enhanceDocumentContrast) }
            AlertDialog(
                onDismissRequest = { editingIndex = null },
                title = { Text("Adjust Page ${idx + 1}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Rotation: $rot°")
                            OutlinedButton(onClick = { rot = (rot + 90) % 360 }) {
                                Icon(Icons.Default.RotateRight, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("90°")
                            }
                        }
                        Text("Crop Margins: ${crop.roundToInt()}%")
                        Slider(value = crop, onValueChange = { crop = it }, valueRange = 0f..25f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Document B&W High Contrast")
                            Switch(checked = enhance, onCheckedChange = { enhance = it })
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.applyPageAdjustment(idx, rot, crop, enhance)
                        editingIndex = null
                    }) {
                        Text("Apply")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { editingIndex = null }) { Text("Cancel") }
                }
            )
        }
    }

    Scaffold(
        topBar = {
            SmartPdfTopBar(title = "Document Scanner & Images", onNavigateBack = onNavigateBack)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        if (hasCameraPermission) {
                            cameraMode = !cameraMode
                        } else {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (cameraMode) "Hide Camera" else "Scan Page")
                }
                OutlinedButton(
                    onClick = { pickImagesLauncher.launch(arrayOf("image/*")) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Images")
                }
            }

            if (cameraMode && hasCameraPermission) {
                CameraXCaptureBox(
                    onImageCaptured = { uri ->
                        viewModel.addImages(listOf(uri.toString()))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                )
            }

            if (state.isProcessing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            if (state.error != null) ErrorMessageCard(state.error!!)
            if (state.result != null) {
                val res = state.result!!
                OperationSuccessCard(
                    title = "Created ${res.pageCount}-page PDF",
                    subtitle = "${res.displayName} • ${Formatters.formatFileSize(res.sizeBytes)}",
                    onOpenDocument = { onOpenPdf(res.uriString) },
                    onShareDocument = { context.startActivity(viewModel.safFileManager.buildShareIntent(res.uriString)) }
                )
            }

            if (state.pages.isEmpty()) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        icon = Icons.Default.DocumentScanner,
                        title = "No pages queued",
                        description = "Capture pages with CameraX or pick images from your device to create a multipage PDF."
                    )
                }
            } else {
                Text("Queued Pages (${state.pages.size}) — tap to crop/adjust", style = MaterialTheme.typography.titleMedium)
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(state.pages, key = { _, p -> p.id }) { idx, page ->
                        Card(
                            onClick = { editingIndex = idx },
                            modifier = Modifier
                                .width(150.dp)
                                .fillMaxHeight()
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = page.adjustedPreviewUri,
                                    contentDescription = "Scanned page ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Page ${idx + 1}", style = MaterialTheme.typography.labelLarge)
                                        IconButton(
                                            onClick = { viewModel.removePage(idx) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = { savePdfLauncher.launch("PDFHelperr_Scan_${System.currentTimeMillis()}.pdf") },
                enabled = state.pages.isNotEmpty() && !state.isProcessing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Create Multipage PDF (${state.pages.size} pages)")
            }
        }
    }
}

@Composable
private fun CameraXCaptureBox(
    onImageCaptured: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    runCatching {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageCapture
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )
        FloatingActionButton(
            onClick = {
                val scanDir = File(context.cacheDir, "scan_raw").apply { mkdirs() }
                val outFile = File(scanDir, "cap_${System.currentTimeMillis()}.jpg")
                val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                imageCapture.takePicture(
                    outputOptions,
                    ContextCompat.getMainExecutor(context),
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                            onImageCaptured(Uri.fromFile(outFile))
                        }

                        override fun onError(exception: ImageCaptureException) {
                            // Handled gracefully without crashing preview
                        }
                    }
                )
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        ) {
            Icon(Icons.Default.Camera, contentDescription = "Capture page")
        }
    }
}
