package com.satiiish.smartpdf.pdfengine.manipulation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.satiiish.smartpdf.core.testing.PdfTestFixtures
import com.satiiish.smartpdf.domain.model.CompressionLevel
import com.satiiish.smartpdf.domain.model.PageTransformInstruction
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.pdfengine.validation.PdfValidator
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
class PdfBoxManipulationEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val validator = PdfValidator()
    private val engine = PdfBoxManipulationEngine(validator)

    @Before
    fun setup() {
        PDFBoxResourceLoader.init(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `merge preserves originals and produces valid combined pdf`() {
        val f1 = PdfTestFixtures.createTextPdf(tempFolder.newFile("a.pdf"), pageCount = 2, textPrefix = "DocA")
        val f2 = PdfTestFixtures.createTextPdf(tempFolder.newFile("b.pdf"), pageCount = 3, textPrefix = "DocB")
        val out = tempFolder.newFile("merged.pdf")

        val outcome = engine.merge(listOf(f1, f2), out)
        assertTrue(outcome is PdfOperationOutcome.Success)
        assertEquals(5, (outcome as PdfOperationOutcome.Success).data.pageCount)
        assertTrue(f1.exists() && f2.exists())
    }

    @Test
    fun `split by ranges and organize pages rotate reorder delete`() {
        val src = PdfTestFixtures.createTextPdf(tempFolder.newFile("src5.pdf"), pageCount = 5)
        val splitOut = tempFolder.newFile("split.pdf")
        val splitOutcome = engine.splitByRanges(src, "1-2, 5", splitOut)
        assertTrue(splitOutcome is PdfOperationOutcome.Success)
        assertEquals(3, (splitOutcome as PdfOperationOutcome.Success).data.pageCount)

        val orgOut = tempFolder.newFile("organized.pdf")
        val instructions = listOf(
            PageTransformInstruction(originalPageIndex = 4, extraRotationDegrees = 90),
            PageTransformInstruction(originalPageIndex = 0, extraRotationDegrees = 180)
        )
        val orgOutcome = engine.organizePages(src, instructions, orgOut)
        assertTrue(orgOutcome is PdfOperationOutcome.Success)
        PDDocument.load(orgOut).use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(90, doc.getPage(0).rotation)
            assertEquals(180, doc.getPage(1).rotation)
        }
    }

    @Test
    fun `images to pdf and compress pdf produce valid smaller output`() {
        val imgFile = tempFolder.newFile("scan.jpg")
        val bmp = Bitmap.createBitmap(2400, 3200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        val paint = Paint().apply { color = Color.DKGRAY; textSize = 64f }
        for (y in 100..3000 step 120) {
            canvas.drawText("Invoice Line Item #$y - PDFHelperr Test", 100f, y.toFloat(), paint)
        }
        FileOutputStream(imgFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 98, it) }
        bmp.recycle()

        val createdPdf = tempFolder.newFile("from_img.pdf")
        val imgOutcome = engine.imagesToPdf(listOf(imgFile, imgFile), createdPdf)
        assertTrue(imgOutcome is PdfOperationOutcome.Success)
        assertEquals(2, (imgOutcome as PdfOperationOutcome.Success).data.pageCount)

        val compressedOut = tempFolder.newFile("compressed.pdf")
        val compressOutcome = engine.compressPdf(createdPdf, CompressionLevel.HIGH, compressedOut)
        assertTrue("Expected compression success but got $compressOutcome", compressOutcome is PdfOperationOutcome.Success)
        val metrics = (compressOutcome as PdfOperationOutcome.Success).data
        assertTrue(metrics.compressedBytes < metrics.originalBytes)
        assertEquals(2, metrics.pageCount)
    }
}
