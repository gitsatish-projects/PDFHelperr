package com.satiiish.smartpdf.domain.model

data class PdfDocumentInfo(
    val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val title: String? = null,
    val author: String? = null,
    val subject: String? = null,
    val creator: String? = null,
    val producer: String? = null,
    val isEncrypted: Boolean = false,
    val pdfVersion: String? = null,
    val hasMixedPageSizes: Boolean = false,
    val lastModifiedMillis: Long = 0L
)

data class PdfPageInfo(
    val pageIndex: Int,
    val widthPoints: Float,
    val heightPoints: Float,
    val rotationDegrees: Int
)

data class PdfSearchHit(
    val pageIndex: Int,
    val snippet: String,
    val occurrenceCountOnPage: Int
)

sealed interface PdfOperationOutcome<out T> {
    data class Success<T>(val data: T) : PdfOperationOutcome<T>
    data class Failure(val error: PdfAppError) : PdfOperationOutcome<Nothing>
}

sealed class PdfAppError(open val message: String, open val causeThrowable: Throwable? = null) {
    data class InvalidOrCorruptedPdf(override val message: String, override val causeThrowable: Throwable? = null) :
        PdfAppError(message, causeThrowable)

    data class PasswordRequired(override val message: String = "This PDF is password-protected.") :
        PdfAppError(message)

    data class InvalidPassword(override val message: String = "Incorrect password.") :
        PdfAppError(message)

    data class ValidationFailed(override val message: String) : PdfAppError(message)

    data class StorageAccessError(override val message: String, override val causeThrowable: Throwable? = null) :
        PdfAppError(message, causeThrowable)

    data class CompressionNotEffective(
        override val message: String = "This PDF is already well-optimized; recompression did not reduce file size safely."
    ) : PdfAppError(message)

    data class OperationCancelled(override val message: String = "Operation cancelled.") : PdfAppError(message)

    data class Unexpected(override val message: String, override val causeThrowable: Throwable? = null) :
        PdfAppError(message, causeThrowable)
}
