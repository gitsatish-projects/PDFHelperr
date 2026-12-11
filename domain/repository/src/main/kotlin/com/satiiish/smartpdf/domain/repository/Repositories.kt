package com.satiiish.smartpdf.domain.repository

import com.satiiish.smartpdf.domain.model.*
import kotlinx.coroutines.flow.Flow

interface DocumentHistoryRepository {
    fun observeRecentDocuments(): Flow<List<RecentDocument>>
    fun observeFavoriteDocuments(): Flow<List<RecentDocument>>
    fun observeOperationHistory(): Flow<List<OperationHistoryRecord>>
    suspend fun recordDocumentOpened(info: PdfDocumentInfo)
    suspend fun toggleFavorite(uriString: String)
    suspend fun removeRecent(uriString: String)
    suspend fun recordOperation(record: OperationHistoryRecord)
    suspend fun clearHistory()
}

interface PdfOperationsRepository {
    suspend fun inspectDocument(uriString: String, password: String? = null): PdfOperationOutcome<PdfDocumentInfo>
    suspend fun listPages(uriString: String, password: String? = null): PdfOperationOutcome<List<PdfPageInfo>>
    suspend fun searchText(uriString: String, query: String, password: String? = null): PdfOperationOutcome<List<PdfSearchHit>>
    suspend fun mergePdfs(inputUris: List<String>, outputUriString: String): PdfOperationOutcome<PdfDocumentInfo>
    suspend fun splitByRanges(
        inputUriString: String,
        rangeExpression: String,
        outputUriString: String,
        password: String? = null
    ): PdfOperationOutcome<PdfDocumentInfo>
    suspend fun organizePages(
        inputUriString: String,
        instructions: List<PageTransformInstruction>,
        outputUriString: String,
        password: String? = null
    ): PdfOperationOutcome<PdfDocumentInfo>
    suspend fun imagesToPdf(imageUris: List<String>, outputUriString: String): PdfOperationOutcome<PdfDocumentInfo>
    suspend fun compressPdf(
        inputUriString: String,
        level: CompressionLevel,
        outputUriString: String,
        password: String? = null
    ): PdfOperationOutcome<CompressionReport>
    suspend fun applyAnnotations(
        inputUriString: String,
        annotations: List<PdfAnnotationSpec>,
        outputUriString: String,
        password: String? = null
    ): PdfOperationOutcome<PdfDocumentInfo>
    suspend fun protectPdf(
        inputUriString: String,
        userPassword: String,
        ownerPassword: String,
        permissions: PdfSecurityPermissions,
        strength: EncryptionStrength,
        outputUriString: String
    ): PdfOperationOutcome<PdfDocumentInfo>
    suspend fun unlockPdf(
        inputUriString: String,
        password: String,
        outputUriString: String
    ): PdfOperationOutcome<PdfDocumentInfo>
    suspend fun runOcrOnPdf(
        inputUriString: String,
        pageIndices: List<Int>,
        script: OcrScript,
        password: String? = null
    ): PdfOperationOutcome<OcrDocumentResult>
    suspend fun runOcrOnImage(imageUriString: String, script: OcrScript): PdfOperationOutcome<OcrDocumentResult>
}

interface EntitlementRepository {
    fun observeEntitlement(): Flow<EntitlementState>
    suspend fun refreshFromBackend(): Result<EntitlementState>
    suspend fun verifyPurchaseWithBackend(productId: String, purchaseToken: String): Result<EntitlementState>
    suspend fun restorePurchasesWithBackend(purchases: List<Pair<String, String>>): Result<EntitlementState>
    suspend fun clearLocalEntitlementCache()
}

interface RemoteConfigRepository {
    fun observeAppConfig(): Flow<AppConfig>
    suspend fun syncConfig(): Result<AppConfig>
}

interface SettingsRepository {
    fun observeThemeMode(): Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun getOrCreateInstallationId(): String
}
