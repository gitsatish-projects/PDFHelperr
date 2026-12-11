package com.satiiish.smartpdf.pdfengine.security

import com.satiiish.smartpdf.domain.model.EncryptionStrength
import com.satiiish.smartpdf.domain.model.PdfAppError
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.domain.model.PdfSecurityPermissions
import com.satiiish.smartpdf.pdfengine.validation.PdfValidationResult
import com.satiiish.smartpdf.pdfengine.validation.PdfValidator
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

interface PdfSecurityEngine {
    fun protectPdf(
        inputFile: File,
        outputFile: File,
        userPassword: String,
        ownerPassword: String,
        permissions: PdfSecurityPermissions,
        strength: EncryptionStrength
    ): PdfOperationOutcome<PdfValidationResult.Valid>

    fun unlockPdf(
        inputFile: File,
        outputFile: File,
        password: String
    ): PdfOperationOutcome<PdfValidationResult.Valid>
}

@Singleton
class PdfBoxSecurityEngine @Inject constructor(
    private val validator: PdfValidator
) : PdfSecurityEngine {

    override fun protectPdf(
        inputFile: File,
        outputFile: File,
        userPassword: String,
        ownerPassword: String,
        permissions: PdfSecurityPermissions,
        strength: EncryptionStrength
    ): PdfOperationOutcome<PdfValidationResult.Valid> {
        return try {
            PDDocument.load(inputFile, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val ap = AccessPermission().apply {
                    setCanPrint(permissions.allowPrinting)
                    setCanExtractContent(permissions.allowContentExtraction)
                    setCanModify(permissions.allowModification)
                    setCanModifyAnnotations(permissions.allowModification)
                }
                val policy = StandardProtectionPolicy(ownerPassword, userPassword, ap).apply {
                    encryptionKeyLength = strength.keyBits
                }
                doc.protect(policy)
                doc.save(outputFile)
            }
            // Verify the encrypted file requires password and opens cleanly with userPassword
            when (val withoutPwd = validator.validateFile(outputFile, password = null)) {
                is PdfValidationResult.Invalid -> {
                    if (withoutPwd.error !is PdfAppError.PasswordRequired) {
                        return PdfOperationOutcome.Failure(withoutPwd.error)
                    }
                }
                is PdfValidationResult.Valid -> {
                    if (!withoutPwd.isEncrypted) {
                        return PdfOperationOutcome.Failure(
                            PdfAppError.ValidationFailed("Output PDF was not encrypted as expected.")
                        )
                    }
                }
            }
            when (val withPwd = validator.validateFile(outputFile, password = userPassword)) {
                is PdfValidationResult.Valid -> PdfOperationOutcome.Success(withPwd)
                is PdfValidationResult.Invalid -> PdfOperationOutcome.Failure(withPwd.error)
            }
        } catch (ex: InvalidPasswordException) {
            PdfOperationOutcome.Failure(PdfAppError.PasswordRequired("Input PDF is already encrypted. Unlock it first."))
        } catch (t: Throwable) {
            PdfOperationOutcome.Failure(
                PdfAppError.Unexpected("Failed to encrypt PDF: ${t.message ?: "unknown error"}", t)
            )
        }
    }

    override fun unlockPdf(
        inputFile: File,
        outputFile: File,
        password: String
    ): PdfOperationOutcome<PdfValidationResult.Valid> {
        return try {
            PDDocument.load(inputFile, password, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                doc.isAllSecurityToBeRemoved = true
                doc.save(outputFile)
            }
            when (val res = validator.validateFile(outputFile, password = null)) {
                is PdfValidationResult.Valid -> PdfOperationOutcome.Success(res)
                is PdfValidationResult.Invalid -> PdfOperationOutcome.Failure(res.error)
            }
        } catch (_: InvalidPasswordException) {
            PdfOperationOutcome.Failure(PdfAppError.InvalidPassword())
        } catch (t: Throwable) {
            PdfOperationOutcome.Failure(
                PdfAppError.Unexpected("Failed to unlock PDF: ${t.message ?: "unknown error"}", t)
            )
        }
    }
}
