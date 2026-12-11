package com.satiiish.smartpdf.pdfengine.validation

import com.satiiish.smartpdf.domain.model.PdfAppError
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

sealed interface PdfValidationResult {
    data class Valid(
        val pageCount: Int,
        val isEncrypted: Boolean,
        val pdfVersion: String,
        val sizeBytes: Long,
        val hasMixedPageSizes: Boolean
    ) : PdfValidationResult

    data class Invalid(val error: PdfAppError) : PdfValidationResult
}

@Singleton
class PdfValidator @Inject constructor() {

    fun validateFile(file: File, password: String? = null): PdfValidationResult {
        if (!file.exists() || !file.isFile) {
            return PdfValidationResult.Invalid(
                PdfAppError.StorageAccessError("File does not exist or cannot be read.")
            )
        }
        val length = file.length()
        if (length < MIN_PDF_BYTES) {
            return PdfValidationResult.Invalid(
                PdfAppError.InvalidOrCorruptedPdf("The selected file is empty or too small to be a valid PDF.")
            )
        }
        if (!hasPdfHeader(file)) {
            return PdfValidationResult.Invalid(
                PdfAppError.InvalidOrCorruptedPdf("Invalid file header: expected a PDF document (%PDF-).")
            )
        }

        return try {
            val memSetting = MemoryUsageSetting.setupTempFileOnly()
            val doc = if (password != null) {
                PDDocument.load(file, password, memSetting)
            } else {
                PDDocument.load(file, memSetting)
            }
            doc.use { pdDoc ->
                val pageCount = pdDoc.numberOfPages
                if (pageCount <= 0) {
                    return PdfValidationResult.Invalid(
                        PdfAppError.InvalidOrCorruptedPdf("PDF contains zero pages.")
                    )
                }
                var firstW = -1f
                var firstH = -1f
                var mixed = false
                for (i in 0 until pageCount) {
                    val page = pdDoc.getPage(i)
                    val box = page.cropBox ?: page.mediaBox
                    if (box == null || box.width <= 0f || box.height <= 0f) {
                        return PdfValidationResult.Invalid(
                            PdfAppError.InvalidOrCorruptedPdf("Page ${i + 1} has invalid dimensions.")
                        )
                    }
                    if (i == 0) {
                        firstW = box.width
                        firstH = box.height
                    } else if (kotlin.math.abs(box.width - firstW) > 1f || kotlin.math.abs(box.height - firstH) > 1f) {
                        mixed = true
                    }
                }
                PdfValidationResult.Valid(
                    pageCount = pageCount,
                    isEncrypted = pdDoc.isEncrypted,
                    pdfVersion = pdDoc.version.toString(),
                    sizeBytes = length,
                    hasMixedPageSizes = mixed
                )
            }
        } catch (ex: InvalidPasswordException) {
            if (password == null) {
                PdfValidationResult.Invalid(PdfAppError.PasswordRequired())
            } else {
                PdfValidationResult.Invalid(PdfAppError.InvalidPassword())
            }
        } catch (t: Throwable) {
            PdfValidationResult.Invalid(
                PdfAppError.InvalidOrCorruptedPdf(
                    message = "Corrupted or unsupported PDF structure: ${t.message ?: "parse error"}",
                    causeThrowable = t
                )
            )
        }
    }

    private fun hasPdfHeader(file: File): Boolean {
        val header = ByteArray(1024)
        val read = FileInputStream(file).use { it.read(header) }
        if (read < 5) return false
        val text = String(header, 0, read, Charsets.ISO_8859_1)
        return text.contains("%PDF-")
    }

    companion object {
        private const val MIN_PDF_BYTES = 16L
    }
}
