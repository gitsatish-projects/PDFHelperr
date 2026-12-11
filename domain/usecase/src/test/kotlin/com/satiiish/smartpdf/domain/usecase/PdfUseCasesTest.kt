package com.satiiish.smartpdf.domain.usecase

import com.satiiish.smartpdf.domain.model.*
import com.satiiish.smartpdf.domain.repository.DocumentHistoryRepository
import com.satiiish.smartpdf.domain.repository.PdfOperationsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfUseCasesTest {

    private class FakeHistoryRepo : DocumentHistoryRepository {
        val recordedOps = mutableListOf<OperationHistoryRecord>()
        val openedDocs = mutableListOf<PdfDocumentInfo>()
        override fun observeRecentDocuments(): Flow<List<RecentDocument>> = emptyFlow()
        override fun observeFavoriteDocuments(): Flow<List<RecentDocument>> = emptyFlow()
        override fun observeOperationHistory(): Flow<List<OperationHistoryRecord>> = emptyFlow()
        override suspend fun recordDocumentOpened(info: PdfDocumentInfo) { openedDocs.add(info) }
        override suspend fun toggleFavorite(uriString: String) = Unit
        override suspend fun removeRecent(uriString: String) = Unit
        override suspend fun recordOperation(record: OperationHistoryRecord) { recordedOps.add(record) }
        override suspend fun clearHistory() = Unit
    }

    private class FakePdfRepo : PdfOperationsRepository {
        override suspend fun inspectDocument(uriString: String, password: String?) =
            PdfOperationOutcome.Success(PdfDocumentInfo(uriString, "sample.pdf", 1024, 3))
        override suspend fun listPages(uriString: String, password: String?) =
            PdfOperationOutcome.Success(emptyList<PdfPageInfo>())
        override suspend fun searchText(uriString: String, query: String, password: String?) =
            PdfOperationOutcome.Success(emptyList<PdfSearchHit>())
        override suspend fun mergePdfs(inputUris: List<String>, outputUriString: String) =
            PdfOperationOutcome.Success(PdfDocumentInfo(outputUriString, "merged.pdf", 2048, 5))
        override suspend fun splitByRanges(inputUriString: String, rangeExpression: String, outputUriString: String, password: String?) =
            PdfOperationOutcome.Success(PdfDocumentInfo(outputUriString, "split.pdf", 1024, 2))
        override suspend fun organizePages(inputUriString: String, instructions: List<PageTransformInstruction>, outputUriString: String, password: String?) =
            PdfOperationOutcome.Success(PdfDocumentInfo(outputUriString, "org.pdf", 1024, instructions.size))
        override suspend fun imagesToPdf(imageUris: List<String>, outputUriString: String) =
            PdfOperationOutcome.Success(PdfDocumentInfo(outputUriString, "img.pdf", 1024, imageUris.size))
        override suspend fun compressPdf(inputUriString: String, level: CompressionLevel, outputUriString: String, password: String?) =
            PdfOperationOutcome.Success(CompressionReport(outputUriString, "cmp.pdf", 2000, 1000, 2))
        override suspend fun applyAnnotations(inputUriString: String, annotations: List<PdfAnnotationSpec>, outputUriString: String, password: String?) =
            PdfOperationOutcome.Success(PdfDocumentInfo(outputUriString, "ann.pdf", 1024, 2))
        override suspend fun protectPdf(inputUriString: String, userPassword: String, ownerPassword: String, permissions: PdfSecurityPermissions, strength: EncryptionStrength, outputUriString: String) =
            PdfOperationOutcome.Success(PdfDocumentInfo(outputUriString, "sec.pdf", 1024, 2, isEncrypted = true))
        override suspend fun unlockPdf(inputUriString: String, password: String, outputUriString: String) =
            PdfOperationOutcome.Success(PdfDocumentInfo(outputUriString, "unl.pdf", 1024, 2))
        override suspend fun runOcrOnPdf(inputUriString: String, pageIndices: List<Int>, script: OcrScript, password: String?) =
            PdfOperationOutcome.Success(OcrDocumentResult(script, emptyList()))
        override suspend fun runOcrOnImage(imageUriString: String, script: OcrScript) =
            PdfOperationOutcome.Success(OcrDocumentResult(script, emptyList()))
    }

    @Test
    fun `merge rejects fewer than two files and records operation on success`() = runBlocking {
        val history = FakeHistoryRepo()
        val useCase = MergePdfsUseCase(FakePdfRepo(), history)

        val fail = useCase(listOf("content://one"), "content://out")
        assertTrue(fail is PdfOperationOutcome.Failure)
        assertTrue((fail as PdfOperationOutcome.Failure).error is PdfAppError.ValidationFailed)

        val ok = useCase(listOf("content://one", "content://two"), "content://out")
        assertTrue(ok is PdfOperationOutcome.Success)
        assertEquals(1, history.recordedOps.size)
        assertEquals(PdfToolType.MERGE, history.recordedOps.first().toolType)
    }

    @Test
    fun `protect pdf rejects short password and succeeds for valid password`() = runBlocking {
        val history = FakeHistoryRepo()
        val useCase = ProtectPdfUseCase(FakePdfRepo(), history)

        val shortFail = useCase("in", "123", "", PdfSecurityPermissions(), EncryptionStrength.AES_256, "out")
        assertTrue(shortFail is PdfOperationOutcome.Failure)

        val ok = useCase("in", "abcd1234", "", PdfSecurityPermissions(), EncryptionStrength.AES_256, "out")
        assertTrue(ok is PdfOperationOutcome.Success)
        assertEquals(PdfToolType.SECURITY, history.recordedOps.first().toolType)
    }
}
