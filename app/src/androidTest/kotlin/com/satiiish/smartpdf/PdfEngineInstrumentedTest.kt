package com.satiiish.smartpdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.satiiish.smartpdf.domain.model.CompressionLevel
import com.satiiish.smartpdf.domain.model.EncryptionStrength
import com.satiiish.smartpdf.domain.model.PageTransformInstruction
import com.satiiish.smartpdf.domain.model.PdfAnnotationSpec
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.domain.model.PdfSecurityPermissions
import com.satiiish.smartpdf.pdfengine.annotation.PdfBoxAnnotationEngine
import com.satiiish.smartpdf.pdfengine.manipulation.PdfBoxManipulationEngine
import com.satiiish.smartpdf.pdfengine.security.PdfBoxSecurityEngine
import com.satiiish.smartpdf.pdfengine.validation.PdfValidator
import com.satiiish.smartpdf.pdfengine.viewer.HybridPdfViewerEngine
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class PdfEngineInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val validator = PdfValidator()
    private val viewerEngine = HybridPdfViewerEngine(validator)
    private val manipulationEngine = PdfBoxManipulationEngine(validator)
    private val annotationEngine = PdfBoxAnnotationEngine(validator)
    private val securityEngine = PdfBoxSecurityEngine(validator)

    @Test
    fun endToEndPdfRenderingMergeSplitCompressAnnotateAndEncryptOnDevice() = runBlocking {
        val workDir = File(context.cacheDir, "instr_pdf_test").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val docA = createSamplePdf(File(workDir, "a.pdf"), 2, "DeviceDocA")
            val docB = createSamplePdf(File(workDir, "b.pdf"), 2, "DeviceDocB")

            // 1. Merge
            val merged = File(workDir, "merged.pdf")
            val mergeRes = manipulationEngine.merge(listOf(docA, docB), merged)
            assertTrue(mergeRes is PdfOperationOutcome.Success)
            assertEquals(4, (mergeRes as PdfOperationOutcome.Success).data.pageCount)

            // 2. Render with real Android PdfRenderer + Search text
            val renderDir = File(workDir, "render")
            val sessionRes = viewerEngine.openRenderSession(merged, renderDir)
            assertTrue(sessionRes is PdfOperationOutcome.Success)
            (sessionRes as PdfOperationOutcome.Success).data.use { session ->
                assertEquals(4, session.pageCount)
                val bmp = session.renderPage(0, 720)
                assertTrue(bmp.width == 720 && bmp.height > 720)
                bmp.recycle()
            }
            val searchRes = viewerEngine.searchText(merged, "DeviceDocB")
            assertTrue(searchRes is PdfOperationOutcome.Success)
            assertEquals(2, (searchRes as PdfOperationOutcome.Success).data.size)

            // 3. Split & Organize
            val splitOut = File(workDir, "split.pdf")
            val splitRes = manipulationEngine.splitByRanges(merged, "1, 3-4", splitOut)
            assertTrue(splitRes is PdfOperationOutcome.Success)
            assertEquals(3, (splitRes as PdfOperationOutcome.Success).data.pageCount)

            val orgOut = File(workDir, "org.pdf")
            val orgRes = manipulationEngine.organizePages(
                splitOut,
                listOf(PageTransformInstruction(1, 90), PageTransformInstruction(0, 0)),
                orgOut
            )
            assertTrue(orgRes is PdfOperationOutcome.Success)
            assertEquals(2, (orgRes as PdfOperationOutcome.Success).data.pageCount)

            // 4. Image-to-PDF & Compress
            val jpgFile = File(workDir, "scan.jpg")
            val scanBmp = Bitmap.createBitmap(1800, 2400, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(scanBmp)
            canvas.drawColor(Color.WHITE)
            val paint = Paint().apply { color = Color.BLACK; textSize = 54f }
            for (y in 120..2200 step 140) {
                canvas.drawText("PDFHelperr On-Device Scan Line $y", 80f, y.toFloat(), paint)
            }
            FileOutputStream(jpgFile).use { scanBmp.compress(Bitmap.CompressFormat.JPEG, 96, it) }
            scanBmp.recycle()

            val imgPdf = File(workDir, "img.pdf")
            val imgRes = manipulationEngine.imagesToPdf(listOf(jpgFile), imgPdf)
            assertTrue(imgRes is PdfOperationOutcome.Success)

            val cmpPdf = File(workDir, "cmp.pdf")
            val cmpRes = manipulationEngine.compressPdf(imgPdf, CompressionLevel.HIGH, cmpPdf)
            assertTrue(cmpRes is PdfOperationOutcome.Success)
            val metrics = (cmpRes as PdfOperationOutcome.Success).data
            assertTrue(metrics.compressedBytes < metrics.originalBytes)

            // 5. Annotate & Visual Signature
            val sigBmp = Bitmap.createBitmap(120, 50, Bitmap.Config.ARGB_8888)
            val sigBytes = ByteArrayOutputStream().use { baos ->
                sigBmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
                baos.toByteArray()
            }
            sigBmp.recycle()
            val annotated = File(workDir, "ann.pdf")
            val annRes = annotationEngine.applyAnnotations(
                docA,
                listOf(
                    PdfAnnotationSpec.TextNote(0, 0.2f, 0.3f, "Verified On Device"),
                    PdfAnnotationSpec.VisualSignature(0, 0.4f, 0.6f, 0.3f, 0.1f, sigBytes)
                ),
                annotated
            )
            assertTrue(annRes is PdfOperationOutcome.Success)

            // 6. Encrypt & Unlock + Render Encrypted PDF
            val locked = File(workDir, "locked.pdf")
            val lockRes = securityEngine.protectPdf(
                annotated,
                locked,
                "pass1234",
                "owner1234",
                PdfSecurityPermissions(),
                EncryptionStrength.AES_256
            )
            assertTrue(lockRes is PdfOperationOutcome.Success)
            val encSession = viewerEngine.openRenderSession(locked, renderDir, "pass1234")
            assertTrue(encSession is PdfOperationOutcome.Success)
            (encSession as PdfOperationOutcome.Success).data.close()
        } finally {
            workDir.deleteRecursively()
        }
    }

    private fun createSamplePdf(out: File, pages: Int, prefix: String): File {
        PDDocument().use { doc ->
            for (i in 1..pages) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 14f)
                    cs.newLineAtOffset(50f, 750f)
                    cs.showText("$prefix Page $i")
                    cs.endText()
                }
            }
            doc.save(out)
        }
        return out
    }
}
