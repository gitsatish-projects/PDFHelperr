package com.satiiish.smartpdf.pdfengine.annotation

import android.graphics.Bitmap
import com.satiiish.smartpdf.core.testing.PdfTestFixtures
import com.satiiish.smartpdf.domain.model.PdfAnnotationSpec
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.pdfengine.validation.PdfValidator
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class PdfBoxAnnotationEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val validator = PdfValidator()
    private val engine = PdfBoxAnnotationEngine(validator)

    @Before
    fun setup() {
        PDFBoxResourceLoader.init(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `appends text highlight underline ink and visual signature without damaging original content`() {
        val src = PdfTestFixtures.createTextPdf(tempFolder.newFile("orig.pdf"), pageCount = 1, textPrefix = "OriginalBodyText")
        val out = tempFolder.newFile("annotated.pdf")

        val sigBmp = Bitmap.createBitmap(160, 60, Bitmap.Config.ARGB_8888)
        val pngBytes = ByteArrayOutputStream().use { baos ->
            sigBmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
        sigBmp.recycle()

        val annotations = listOf(
            PdfAnnotationSpec.TextNote(0, 0.2f, 0.3f, "Reviewed OK"),
            PdfAnnotationSpec.HighlightRect(0, 0.1f, 0.2f, 0.6f, 0.25f),
            PdfAnnotationSpec.UnderlineStroke(0, 0.1f, 0.5f, 0.4f),
            PdfAnnotationSpec.InkPath(0, listOf(0.1f to 0.6f, 0.3f to 0.7f, 0.5f to 0.65f)),
            PdfAnnotationSpec.VisualSignature(0, 0.5f, 0.75f, 0.3f, 0.1f, pngBytes)
        )

        val outcome = engine.applyAnnotations(src, annotations, out)
        assertTrue(outcome is PdfOperationOutcome.Success)

        PDDocument.load(out).use { doc ->
            val extracted = PDFTextStripper().getText(doc)
            assertTrue(extracted.contains("OriginalBodyText"))
            assertTrue(extracted.contains("Reviewed OK"))
        }
    }
}
