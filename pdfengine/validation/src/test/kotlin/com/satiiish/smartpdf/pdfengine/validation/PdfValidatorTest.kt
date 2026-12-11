package com.satiiish.smartpdf.pdfengine.validation

import com.satiiish.smartpdf.core.testing.PdfTestFixtures
import com.satiiish.smartpdf.domain.model.PdfAppError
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
class PdfValidatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val validator = PdfValidator()

    @Before
    fun setup() {
        PDFBoxResourceLoader.init(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `validates one-page and large multipage and mixed-size pdfs`() {
        val onePage = PdfTestFixtures.createTextPdf(tempFolder.newFile("one.pdf"), pageCount = 1)
        val multiPage = PdfTestFixtures.createTextPdf(tempFolder.newFile("multi50.pdf"), pageCount = 50, mixedPageSizes = true)

        val r1 = validator.validateFile(onePage) as PdfValidationResult.Valid
        assertEquals(1, r1.pageCount)
        assertFalse(r1.isEncrypted)
        assertFalse(r1.hasMixedPageSizes)

        val r2 = validator.validateFile(multiPage) as PdfValidationResult.Valid
        assertEquals(50, r2.pageCount)
        assertTrue(r2.hasMixedPageSizes)
    }

    @Test
    fun `detects encrypted pdf without password and accepts valid password`() {
        val enc = PdfTestFixtures.createEncryptedPdf(tempFolder.newFile("enc.pdf"), userPassword = "secret123")

        val noPwd = validator.validateFile(enc) as PdfValidationResult.Invalid
        assertTrue(noPwd.error is PdfAppError.PasswordRequired)

        val wrongPwd = validator.validateFile(enc, password = "wrong") as PdfValidationResult.Invalid
        assertTrue(wrongPwd.error is PdfAppError.InvalidPassword)

        val okPwd = validator.validateFile(enc, password = "secret123") as PdfValidationResult.Valid
        assertEquals(2, okPwd.pageCount)
        assertTrue(okPwd.isEncrypted)
    }

    @Test
    fun `rejects empty and malformed files cleanly`() {
        val empty = PdfTestFixtures.createEmptyFile(tempFolder.newFile("empty.pdf"))
        val malformed = PdfTestFixtures.createMalformedPdf(tempFolder.newFile("broken.pdf"))

        assertTrue(validator.validateFile(empty) is PdfValidationResult.Invalid)
        assertTrue(validator.validateFile(malformed) is PdfValidationResult.Invalid)
    }
}
