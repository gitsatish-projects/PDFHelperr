package com.satiiish.smartpdf.pdfengine.security

import com.satiiish.smartpdf.core.testing.PdfTestFixtures
import com.satiiish.smartpdf.domain.model.EncryptionStrength
import com.satiiish.smartpdf.domain.model.PdfAppError
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.domain.model.PdfSecurityPermissions
import com.satiiish.smartpdf.pdfengine.validation.PdfValidationResult
import com.satiiish.smartpdf.pdfengine.validation.PdfValidator
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PdfBoxSecurityEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val validator = PdfValidator()
    private val engine = PdfBoxSecurityEngine(validator)

    @Before
    fun setup() {
        PDFBoxResourceLoader.init(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `encrypts pdf with aes 256 and unlocks with valid password`() {
        val plain = PdfTestFixtures.createTextPdf(tempFolder.newFile("plain.pdf"), pageCount = 2)
        val locked = tempFolder.newFile("locked.pdf")
        val unlocked = tempFolder.newFile("unlocked.pdf")

        val protectRes = engine.protectPdf(
            inputFile = plain,
            outputFile = locked,
            userPassword = "user1234",
            ownerPassword = "owner1234",
            permissions = PdfSecurityPermissions(allowPrinting = true, allowContentExtraction = false),
            strength = EncryptionStrength.AES_256
        )
        assertTrue(protectRes is PdfOperationOutcome.Success)
        assertTrue((protectRes as PdfOperationOutcome.Success).data.isEncrypted)

        val badUnlock = engine.unlockPdf(locked, unlocked, "wrongpass")
        assertTrue(badUnlock is PdfOperationOutcome.Failure)
        assertTrue((badUnlock as PdfOperationOutcome.Failure).error is PdfAppError.InvalidPassword)

        val goodUnlock = engine.unlockPdf(locked, unlocked, "user1234")
        assertTrue(goodUnlock is PdfOperationOutcome.Success)
        val valid = validator.validateFile(unlocked) as PdfValidationResult.Valid
        assertFalse(valid.isEncrypted)
        assertEquals(2, valid.pageCount)
    }
}
