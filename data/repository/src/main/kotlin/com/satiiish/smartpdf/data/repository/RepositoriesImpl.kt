package com.satiiish.smartpdf.data.repository

import android.content.Context
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.satiiish.smartpdf.core.common.IoDispatcher
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.data.local.LocalDocumentDataSource
import com.satiiish.smartpdf.data.local.LocalEntitlementDataSource
import com.satiiish.smartpdf.data.mapper.toCacheEntity
import com.satiiish.smartpdf.data.mapper.toDomain
import com.satiiish.smartpdf.data.mapper.toEntity
import com.satiiish.smartpdf.data.remote.BackendRemoteDataSource
import com.satiiish.smartpdf.domain.entitlement.EntitlementEvaluator
import com.satiiish.smartpdf.domain.model.*
import com.satiiish.smartpdf.domain.repository.*
import com.satiiish.smartpdf.pdfengine.annotation.PdfAnnotationEngine
import com.satiiish.smartpdf.pdfengine.manipulation.PdfManipulationEngine
import com.satiiish.smartpdf.pdfengine.security.PdfSecurityEngine
import com.satiiish.smartpdf.pdfengine.viewer.PdfViewerEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DocumentHistoryRepositoryImpl @Inject constructor(
    private val localDataSource: LocalDocumentDataSource
) : DocumentHistoryRepository {

    override fun observeRecentDocuments(): Flow<List<RecentDocument>> =
        localDataSource.observeRecentDocuments().map { list -> list.map { it.toDomain() } }

    override fun observeFavoriteDocuments(): Flow<List<RecentDocument>> =
        localDataSource.observeFavoriteDocuments().map { list -> list.map { it.toDomain() } }

    override fun observeOperationHistory(): Flow<List<OperationHistoryRecord>> =
        localDataSource.observeOperationHistory().map { list -> list.map { it.toDomain() } }

    override suspend fun recordDocumentOpened(info: PdfDocumentInfo) {
        localDataSource.upsertRecent(
            uriString = info.uriString,
            displayName = info.displayName,
            sizeBytes = info.sizeBytes,
            pageCount = info.pageCount,
            nowMillis = System.currentTimeMillis()
        )
    }

    override suspend fun toggleFavorite(uriString: String) = localDataSource.toggleFavorite(uriString)
    override suspend fun removeRecent(uriString: String) = localDataSource.removeRecent(uriString)
    override suspend fun recordOperation(record: OperationHistoryRecord) =
        localDataSource.insertOperation(record.toEntity())

    override suspend fun clearHistory() = localDataSource.clearAllHistory()
}

@Singleton
class PdfOperationsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val safFileManager: SafFileManager,
    private val viewerEngine: PdfViewerEngine,
    private val manipulationEngine: PdfManipulationEngine,
    private val annotationEngine: PdfAnnotationEngine,
    private val securityEngine: PdfSecurityEngine
) : PdfOperationsRepository {

    override suspend fun inspectDocument(
        uriString: String,
        password: String?
    ): PdfOperationOutcome<PdfDocumentInfo> = withContext(ioDispatcher) {
        val meta = runCatching { safFileManager.getMetadata(uriString) }.getOrNull()
        val tempIn = runCatching { safFileManager.copyUriToTempFile(uriString) }
            .getOrElse {
                return@withContext PdfOperationOutcome.Failure(
                    PdfAppError.StorageAccessError("Cannot read selected file: ${it.message}", it)
                )
            }
        try {
            viewerEngine.inspect(
                file = tempIn,
                uriString = uriString,
                displayName = meta?.displayName ?: "document.pdf",
                password = password
            )
        } finally {
            tempIn.delete()
        }
    }

    override suspend fun listPages(
        uriString: String,
        password: String?
    ): PdfOperationOutcome<List<PdfPageInfo>> = withContext(ioDispatcher) {
        val tempIn = runCatching { safFileManager.copyUriToTempFile(uriString) }
            .getOrElse {
                return@withContext PdfOperationOutcome.Failure(
                    PdfAppError.StorageAccessError("Cannot read selected file: ${it.message}", it)
                )
            }
        try {
            viewerEngine.listPages(tempIn, password)
        } finally {
            tempIn.delete()
        }
    }

    override suspend fun searchText(
        uriString: String,
        query: String,
        password: String?
    ): PdfOperationOutcome<List<PdfSearchHit>> = withContext(ioDispatcher) {
        val tempIn = runCatching { safFileManager.copyUriToTempFile(uriString) }
            .getOrElse {
                return@withContext PdfOperationOutcome.Failure(
                    PdfAppError.StorageAccessError("Cannot read selected file: ${it.message}", it)
                )
            }
        try {
            viewerEngine.searchText(tempIn, query, password)
        } finally {
            tempIn.delete()
        }
    }

    override suspend fun mergePdfs(
        inputUris: List<String>,
        outputUriString: String
    ): PdfOperationOutcome<PdfDocumentInfo> = withContext(ioDispatcher) {
        val tempInputs = mutableListOf<File>()
        val tempOut = safFileManager.createWorkTempFile("merge_out_")
        try {
            for (uri in inputUris) {
                tempInputs.add(safFileManager.copyUriToTempFile(uri, "merge_in_"))
            }
            when (val res = manipulationEngine.merge(tempInputs, tempOut)) {
                is PdfOperationOutcome.Failure -> res
                is PdfOperationOutcome.Success -> writeAndInspect(tempOut, outputUriString)
            }
        } catch (t: Throwable) {
            PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Merge I/O failure: ${t.message}", t))
        } finally {
            tempInputs.forEach { it.delete() }
            tempOut.delete()
        }
    }

    override suspend fun splitByRanges(
        inputUriString: String,
        rangeExpression: String,
        outputUriString: String,
        password: String?
    ): PdfOperationOutcome<PdfDocumentInfo> = withContext(ioDispatcher) {
        val tempIn = runCatching { safFileManager.copyUriToTempFile(inputUriString, "split_in_") }
            .getOrElse { return@withContext PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Cannot read PDF", it)) }
        val tempOut = safFileManager.createWorkTempFile("split_out_")
        try {
            when (val res = manipulationEngine.splitByRanges(tempIn, rangeExpression, tempOut, password)) {
                is PdfOperationOutcome.Failure -> res
                is PdfOperationOutcome.Success -> writeAndInspect(tempOut, outputUriString)
            }
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    override suspend fun organizePages(
        inputUriString: String,
        instructions: List<PageTransformInstruction>,
        outputUriString: String,
        password: String?
    ): PdfOperationOutcome<PdfDocumentInfo> = withContext(ioDispatcher) {
        val tempIn = runCatching { safFileManager.copyUriToTempFile(inputUriString, "org_in_") }
            .getOrElse { return@withContext PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Cannot read PDF", it)) }
        val tempOut = safFileManager.createWorkTempFile("org_out_")
        try {
            when (val res = manipulationEngine.organizePages(tempIn, instructions, tempOut, password)) {
                is PdfOperationOutcome.Failure -> res
                is PdfOperationOutcome.Success -> writeAndInspect(tempOut, outputUriString)
            }
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    override suspend fun imagesToPdf(
        imageUris: List<String>,
        outputUriString: String
    ): PdfOperationOutcome<PdfDocumentInfo> = withContext(ioDispatcher) {
        val tempImages = mutableListOf<File>()
        val tempOut = safFileManager.createWorkTempFile("img2pdf_out_")
        try {
            for (uri in imageUris) {
                tempImages.add(safFileManager.copyUriToTempFile(uri, "img_in_", ".jpg"))
            }
            when (val res = manipulationEngine.imagesToPdf(tempImages, tempOut)) {
                is PdfOperationOutcome.Failure -> res
                is PdfOperationOutcome.Success -> writeAndInspect(tempOut, outputUriString)
            }
        } catch (t: Throwable) {
            PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Image I/O error: ${t.message}", t))
        } finally {
            tempImages.forEach { it.delete() }
            tempOut.delete()
        }
    }

    override suspend fun compressPdf(
        inputUriString: String,
        level: CompressionLevel,
        outputUriString: String,
        password: String?
    ): PdfOperationOutcome<CompressionReport> = withContext(ioDispatcher) {
        val tempIn = runCatching { safFileManager.copyUriToTempFile(inputUriString, "cmp_in_") }
            .getOrElse { return@withContext PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Cannot read PDF", it)) }
        val tempOut = safFileManager.createWorkTempFile("cmp_out_")
        try {
            when (val res = manipulationEngine.compressPdf(tempIn, level, tempOut, password)) {
                is PdfOperationOutcome.Failure -> res
                is PdfOperationOutcome.Success -> {
                    val bytesWritten = safFileManager.writeFileToUri(tempOut, outputUriString)
                    val meta = safFileManager.getMetadata(outputUriString)
                    PdfOperationOutcome.Success(
                        CompressionReport(
                            outputUriString = outputUriString,
                            displayName = meta.displayName,
                            originalBytes = res.data.originalBytes,
                            compressedBytes = bytesWritten,
                            pageCount = res.data.pageCount
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Failed saving compressed PDF: ${t.message}", t))
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    override suspend fun applyAnnotations(
        inputUriString: String,
        annotations: List<PdfAnnotationSpec>,
        outputUriString: String,
        password: String?
    ): PdfOperationOutcome<PdfDocumentInfo> = withContext(ioDispatcher) {
        val tempIn = runCatching { safFileManager.copyUriToTempFile(inputUriString, "ann_in_") }
            .getOrElse { return@withContext PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Cannot read PDF", it)) }
        val tempOut = safFileManager.createWorkTempFile("ann_out_")
        try {
            when (val res = annotationEngine.applyAnnotations(tempIn, annotations, tempOut, password)) {
                is PdfOperationOutcome.Failure -> res
                is PdfOperationOutcome.Success -> writeAndInspect(tempOut, outputUriString, password)
            }
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    override suspend fun protectPdf(
        inputUriString: String,
        userPassword: String,
        ownerPassword: String,
        permissions: PdfSecurityPermissions,
        strength: EncryptionStrength,
        outputUriString: String
    ): PdfOperationOutcome<PdfDocumentInfo> = withContext(ioDispatcher) {
        val tempIn = runCatching { safFileManager.copyUriToTempFile(inputUriString, "sec_in_") }
            .getOrElse { return@withContext PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Cannot read PDF", it)) }
        val tempOut = safFileManager.createWorkTempFile("sec_out_")
        try {
            when (val res = securityEngine.protectPdf(tempIn, tempOut, userPassword, ownerPassword, permissions, strength)) {
                is PdfOperationOutcome.Failure -> res
                is PdfOperationOutcome.Success -> writeAndInspect(tempOut, outputUriString, userPassword)
            }
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    override suspend fun unlockPdf(
        inputUriString: String,
        password: String,
        outputUriString: String
    ): PdfOperationOutcome<PdfDocumentInfo> = withContext(ioDispatcher) {
        val tempIn = runCatching { safFileManager.copyUriToTempFile(inputUriString, "unl_in_") }
            .getOrElse { return@withContext PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Cannot read PDF", it)) }
        val tempOut = safFileManager.createWorkTempFile("unl_out_")
        try {
            when (val res = securityEngine.unlockPdf(tempIn, tempOut, password)) {
                is PdfOperationOutcome.Failure -> res
                is PdfOperationOutcome.Success -> writeAndInspect(tempOut, outputUriString)
            }
        } finally {
            tempIn.delete()
            tempOut.delete()
        }
    }

    override suspend fun runOcrOnPdf(
        inputUriString: String,
        pageIndices: List<Int>,
        script: OcrScript,
        password: String?
    ): PdfOperationOutcome<OcrDocumentResult> = withContext(ioDispatcher) {
        val tempIn = runCatching { safFileManager.copyUriToTempFile(inputUriString, "ocr_in_") }
            .getOrElse { return@withContext PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Cannot read PDF", it)) }
        val workDir = File(context.cacheDir, "ocr_work").apply { mkdirs() }
        val recognizer = createTextRecognizer(script)
        try {
            when (val sessionRes = viewerEngine.openRenderSession(tempIn, workDir, password)) {
                is PdfOperationOutcome.Failure -> sessionRes
                is PdfOperationOutcome.Success -> {
                    sessionRes.data.use { session ->
                        val targetPages = if (pageIndices.isEmpty()) (0 until session.pageCount).toList() else pageIndices
                        val results = mutableListOf<OcrPageText>()
                        for (idx in targetPages) {
                            if (idx !in 0 until session.pageCount) continue
                            val bitmap = session.renderPage(idx, targetWidthPx = 1400)
                            try {
                                val visionImage = InputImage.fromBitmap(bitmap, 0)
                                val text = recognizer.process(visionImage).await().text
                                results.add(OcrPageText(pageIndex = idx, recognizedText = text))
                            } finally {
                                bitmap.recycle()
                            }
                        }
                        PdfOperationOutcome.Success(OcrDocumentResult(script = script, pages = results))
                    }
                }
            }
        } catch (t: Throwable) {
            PdfOperationOutcome.Failure(PdfAppError.Unexpected("On-device OCR failed: ${t.message}", t))
        } finally {
            recognizer.close()
            tempIn.delete()
        }
    }

    override suspend fun runOcrOnImage(
        imageUriString: String,
        script: OcrScript
    ): PdfOperationOutcome<OcrDocumentResult> = withContext(ioDispatcher) {
        val tempImg = runCatching { safFileManager.copyUriToTempFile(imageUriString, "ocr_img_", ".jpg") }
            .getOrElse { return@withContext PdfOperationOutcome.Failure(PdfAppError.StorageAccessError("Cannot read image", it)) }
        val recognizer = createTextRecognizer(script)
        try {
            val bmp = BitmapFactory.decodeFile(tempImg.absolutePath)
                ?: return@withContext PdfOperationOutcome.Failure(PdfAppError.InvalidOrCorruptedPdf("Unable to decode image"))
            try {
                val text = recognizer.process(InputImage.fromBitmap(bmp, 0)).await().text
                PdfOperationOutcome.Success(
                    OcrDocumentResult(
                        script = script,
                        pages = listOf(OcrPageText(pageIndex = 0, recognizedText = text))
                    )
                )
            } finally {
                bmp.recycle()
            }
        } catch (t: Throwable) {
            PdfOperationOutcome.Failure(PdfAppError.Unexpected("Image OCR failed: ${t.message}", t))
        } finally {
            recognizer.close()
            tempImg.delete()
        }
    }

    private fun createTextRecognizer(script: OcrScript) = when (script) {
        OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        OcrScript.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    private fun writeAndInspect(
        tempOutput: File,
        outputUriString: String,
        password: String? = null
    ): PdfOperationOutcome<PdfDocumentInfo> {
        safFileManager.writeFileToUri(tempOutput, outputUriString)
        val meta = safFileManager.getMetadata(outputUriString)
        return viewerEngine.inspect(
            file = tempOutput,
            uriString = outputUriString,
            displayName = meta.displayName,
            password = password
        )
    }
}

@Singleton
class EntitlementRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localDataSource: LocalEntitlementDataSource,
    private val remoteDataSource: BackendRemoteDataSource,
    private val evaluator: EntitlementEvaluator
) : EntitlementRepository {

    override fun observeEntitlement(): Flow<EntitlementState> =
        localDataSource.observeCachedEntitlement().map { cached ->
            val raw = cached?.toDomain() ?: EntitlementState()
            evaluator.evaluateEffectiveEntitlement(raw)
        }

    override suspend fun refreshFromBackend(): Result<EntitlementState> = runCatching {
        val installId = localDataSource.getOrCreateInstallationId()
        val dto = remoteDataSource.fetchEntitlements(installId)
        localDataSource.saveCachedEntitlement(dto.toCacheEntity())
        evaluator.evaluateEffectiveEntitlement(dto.toDomain())
    }

    override suspend fun verifyPurchaseWithBackend(
        productId: String,
        purchaseToken: String
    ): Result<EntitlementState> = runCatching {
        val installId = localDataSource.getOrCreateInstallationId()
        val dto = remoteDataSource.verifySubscription(
            installationId = installId,
            packageName = context.packageName,
            productId = productId,
            purchaseToken = purchaseToken
        )
        localDataSource.saveCachedEntitlement(dto.toCacheEntity())
        evaluator.evaluateEffectiveEntitlement(dto.toDomain())
    }

    override suspend fun restorePurchasesWithBackend(
        purchases: List<Pair<String, String>>
    ): Result<EntitlementState> = runCatching {
        val installId = localDataSource.getOrCreateInstallationId()
        val dto = remoteDataSource.restoreSubscriptions(
            installationId = installId,
            packageName = context.packageName,
            purchases = purchases
        )
        localDataSource.saveCachedEntitlement(dto.toCacheEntity())
        evaluator.evaluateEffectiveEntitlement(dto.toDomain())
    }

    override suspend fun clearLocalEntitlementCache() {
        localDataSource.clearEntitlement()
    }
}

@Singleton
class RemoteConfigRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val localDataSource: LocalEntitlementDataSource,
    private val remoteDataSource: BackendRemoteDataSource
) : RemoteConfigRepository {

    override fun observeAppConfig(): Flow<AppConfig> = combine(
        localDataSource.observeAdsEnabled(),
        localDataSource.observeInterstitialCooldown(),
        localDataSource.observePrivacyPolicyUrl(),
        localDataSource.observeSupportUrl()
    ) { adsEnabled, cooldown, privacyUrl, supportUrl ->
        AppConfig(
            packageName = context.packageName,
            adsEnabled = adsEnabled,
            interstitialCooldownSeconds = cooldown,
            privacyPolicyUrl = privacyUrl,
            supportUrl = supportUrl
        )
    }

    override suspend fun syncConfig(): Result<AppConfig> = runCatching {
        val dto = remoteDataSource.fetchAppConfig(context.packageName)
        localDataSource.updateRemoteConfig(
            adsEnabled = dto.adsEnabled,
            interstitialCooldownSeconds = dto.interstitialCooldownSeconds,
            privacyPolicyUrl = dto.privacyPolicyUrl,
            supportUrl = dto.supportUrl
        )
        dto.toDomain()
    }
}

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val localDataSource: LocalEntitlementDataSource
) : SettingsRepository {
    override fun observeThemeMode(): Flow<ThemeMode> =
        localDataSource.observeThemeMode().map { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
        }

    override suspend fun setThemeMode(mode: ThemeMode) = localDataSource.setThemeMode(mode.name)
    override suspend fun getOrCreateInstallationId(): String = localDataSource.getOrCreateInstallationId()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryBindingsModule {
    @Binds abstract fun bindHistoryRepo(impl: DocumentHistoryRepositoryImpl): DocumentHistoryRepository
    @Binds abstract fun bindPdfRepo(impl: PdfOperationsRepositoryImpl): PdfOperationsRepository
    @Binds abstract fun bindEntitlementRepo(impl: EntitlementRepositoryImpl): EntitlementRepository
    @Binds abstract fun bindConfigRepo(impl: RemoteConfigRepositoryImpl): RemoteConfigRepository
    @Binds abstract fun bindSettingsRepo(impl: SettingsRepositoryImpl): SettingsRepository
}
