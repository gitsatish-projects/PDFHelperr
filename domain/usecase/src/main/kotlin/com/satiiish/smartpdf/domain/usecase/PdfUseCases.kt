package com.satiiish.smartpdf.domain.usecase

import com.satiiish.smartpdf.domain.model.*
import com.satiiish.smartpdf.domain.repository.DocumentHistoryRepository
import com.satiiish.smartpdf.domain.repository.PdfOperationsRepository
import javax.inject.Inject

class InspectPdfUseCase @Inject constructor(
    private val pdfRepository: PdfOperationsRepository,
    private val historyRepository: DocumentHistoryRepository
) {
    suspend operator fun invoke(
        uriString: String,
        password: String? = null,
        recordRecent: Boolean = true
    ): PdfOperationOutcome<PdfDocumentInfo> {
        val outcome = pdfRepository.inspectDocument(uriString, password)
        if (outcome is PdfOperationOutcome.Success && recordRecent) {
            historyRepository.recordDocumentOpened(outcome.data)
        }
        return outcome
    }
}

class MergePdfsUseCase @Inject constructor(
    private val pdfRepository: PdfOperationsRepository,
    private val historyRepository: DocumentHistoryRepository
) {
    suspend operator fun invoke(
        inputUris: List<String>,
        outputUriString: String
    ): PdfOperationOutcome<PdfDocumentInfo> {
        if (inputUris.size < 2) {
            return PdfOperationOutcome.Failure(
                PdfAppError.ValidationFailed("Select at least 2 PDF files to merge.")
            )
        }
        val outcome = pdfRepository.mergePdfs(inputUris, outputUriString)
        if (outcome is PdfOperationOutcome.Success) {
            historyRepository.recordOperation(
                OperationHistoryRecord(
                    toolType = PdfToolType.MERGE,
                    outputUriString = outcome.data.uriString,
                    outputDisplayName = outcome.data.displayName,
                    summary = "Merged ${inputUris.size} files (${outcome.data.pageCount} pages)",
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
        return outcome
    }
}

class SplitPdfUseCase @Inject constructor(
    private val pdfRepository: PdfOperationsRepository,
    private val historyRepository: DocumentHistoryRepository
) {
    suspend operator fun invoke(
        inputUriString: String,
        rangeExpression: String,
        outputUriString: String,
        password: String? = null
    ): PdfOperationOutcome<PdfDocumentInfo> {
        val outcome = pdfRepository.splitByRanges(inputUriString, rangeExpression, outputUriString, password)
        if (outcome is PdfOperationOutcome.Success) {
            historyRepository.recordOperation(
                OperationHistoryRecord(
                    toolType = PdfToolType.SPLIT_ORGANIZE,
                    outputUriString = outcome.data.uriString,
                    outputDisplayName = outcome.data.displayName,
                    summary = "Split pages ($rangeExpression) -> ${outcome.data.pageCount} pages",
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
        return outcome
    }
}

class OrganizePdfPagesUseCase @Inject constructor(
    private val pdfRepository: PdfOperationsRepository,
    private val historyRepository: DocumentHistoryRepository
) {
    suspend operator fun invoke(
        inputUriString: String,
        instructions: List<PageTransformInstruction>,
        outputUriString: String,
        password: String? = null
    ): PdfOperationOutcome<PdfDocumentInfo> {
        if (instructions.isEmpty()) {
            return PdfOperationOutcome.Failure(
                PdfAppError.ValidationFailed("At least one page must remain in the output PDF.")
            )
        }
        val outcome = pdfRepository.organizePages(inputUriString, instructions, outputUriString, password)
        if (outcome is PdfOperationOutcome.Success) {
            historyRepository.recordOperation(
                OperationHistoryRecord(
                    toolType = PdfToolType.SPLIT_ORGANIZE,
                    outputUriString = outcome.data.uriString,
                    outputDisplayName = outcome.data.displayName,
                    summary = "Organized ${outcome.data.pageCount} pages",
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
        return outcome
    }
}

class ImagesToPdfUseCase @Inject constructor(
    private val pdfRepository: PdfOperationsRepository,
    private val historyRepository: DocumentHistoryRepository
) {
    suspend operator fun invoke(
        imageUris: List<String>,
        outputUriString: String,
        toolType: PdfToolType = PdfToolType.IMAGE_TO_PDF
    ): PdfOperationOutcome<PdfDocumentInfo> {
        if (imageUris.isEmpty()) {
            return PdfOperationOutcome.Failure(
                PdfAppError.ValidationFailed("Select or scan at least one image.")
            )
        }
        val outcome = pdfRepository.imagesToPdf(imageUris, outputUriString)
        if (outcome is PdfOperationOutcome.Success) {
            historyRepository.recordOperation(
                OperationHistoryRecord(
                    toolType = toolType,
                    outputUriString = outcome.data.uriString,
                    outputDisplayName = outcome.data.displayName,
                    summary = "Created ${outcome.data.pageCount}-page PDF from images",
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
        return outcome
    }
}

class CompressPdfUseCase @Inject constructor(
    private val pdfRepository: PdfOperationsRepository,
    private val historyRepository: DocumentHistoryRepository
) {
    suspend operator fun invoke(
        inputUriString: String,
        level: CompressionLevel,
        outputUriString: String,
        password: String? = null
    ): PdfOperationOutcome<CompressionReport> {
        val outcome = pdfRepository.compressPdf(inputUriString, level, outputUriString, password)
        if (outcome is PdfOperationOutcome.Success) {
            historyRepository.recordOperation(
                OperationHistoryRecord(
                    toolType = PdfToolType.COMPRESS,
                    outputUriString = outcome.data.outputUriString,
                    outputDisplayName = outcome.data.displayName,
                    summary = "Compressed (${outcome.data.reductionPercent}% smaller)",
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
        return outcome
    }
}

class ApplyAnnotationsUseCase @Inject constructor(
    private val pdfRepository: PdfOperationsRepository,
    private val historyRepository: DocumentHistoryRepository
) {
    suspend operator fun invoke(
        inputUriString: String,
        annotations: List<PdfAnnotationSpec>,
        outputUriString: String,
        password: String? = null
    ): PdfOperationOutcome<PdfDocumentInfo> {
        if (annotations.isEmpty()) {
            return PdfOperationOutcome.Failure(
                PdfAppError.ValidationFailed("Add at least one annotation or visual signature before saving.")
            )
        }
        val outcome = pdfRepository.applyAnnotations(inputUriString, annotations, outputUriString, password)
        if (outcome is PdfOperationOutcome.Success) {
            historyRepository.recordOperation(
                OperationHistoryRecord(
                    toolType = PdfToolType.ANNOTATE_SIGN,
                    outputUriString = outcome.data.uriString,
                    outputDisplayName = outcome.data.displayName,
                    summary = "Saved ${annotations.size} annotation(s)",
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
        return outcome
    }
}

class ProtectPdfUseCase @Inject constructor(
    private val pdfRepository: PdfOperationsRepository,
    private val historyRepository: DocumentHistoryRepository
) {
    suspend operator fun invoke(
        inputUriString: String,
        userPassword: String,
        ownerPassword: String,
        permissions: PdfSecurityPermissions,
        strength: EncryptionStrength,
        outputUriString: String
    ): PdfOperationOutcome<PdfDocumentInfo> {
        if (userPassword.length < 4) {
            return PdfOperationOutcome.Failure(
                PdfAppError.ValidationFailed("Password must be at least 4 characters.")
            )
        }
        val effectiveOwner = ownerPassword.ifBlank { userPassword }
        val outcome = pdfRepository.protectPdf(
            inputUriString,
            userPassword,
            effectiveOwner,
            permissions,
            strength,
            outputUriString
        )
        if (outcome is PdfOperationOutcome.Success) {
            historyRepository.recordOperation(
                OperationHistoryRecord(
                    toolType = PdfToolType.SECURITY,
                    outputUriString = outcome.data.uriString,
                    outputDisplayName = outcome.data.displayName,
                    summary = "Protected with ${strength.label}",
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        }
        return outcome
    }
}
