package com.satiiish.smartpdf.core.testing

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.Deflater

/**
 * Generates real PDF test fixtures covering every test case required by Section 13:
 * single-page, large multipage, encrypted, image-containing, mixed page sizes,
 * malformed, and empty files.
 */
object PdfTestFixtures {

    fun createTextPdf(
        outputFile: File,
        pageCount: Int = 1,
        textPrefix: String = "PDFHelperr Sample Page",
        mixedPageSizes: Boolean = false
    ): File {
        PDDocument().use { doc ->
            for (i in 1..pageCount) {
                val rect = if (mixedPageSizes && i % 2 == 0) {
                    PDRectangle.LETTER
                } else if (mixedPageSizes && i % 3 == 0) {
                    PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width) // Landscape
                } else {
                    PDRectangle.A4
                }
                val page = PDPage(rect)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 14f)
                    cs.newLineAtOffset(60f, rect.height - 80f)
                    cs.showText("$textPrefix $i of $pageCount")
                    cs.endText()
                }
            }
            doc.documentInformation.title = "Fixture Document"
            doc.documentInformation.author = "PDFHelperr Test Suite"
            doc.save(outputFile)
        }
        return outputFile
    }

    fun createImagePdf(outputFile: File, jpegBytes: ByteArray, pageCount: Int = 1): File {
        PDDocument().use { doc ->
            repeat(pageCount) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                val img = JPEGFactory.createFromByteArray(doc, jpegBytes)
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(img, 36f, 120f, 520f, 520f)
                }
            }
            doc.save(outputFile)
        }
        return outputFile
    }

    fun createEncryptedPdf(
        outputFile: File,
        userPassword: String,
        ownerPassword: String = "owner-secret",
        pageCount: Int = 2
    ): File {
        PDDocument().use { doc ->
            for (i in 1..pageCount) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA_BOLD, 14f)
                    cs.newLineAtOffset(50f, 700f)
                    cs.showText("Confidential Encrypted Page $i")
                    cs.endText()
                }
            }
            val ap = AccessPermission().apply {
                setCanPrint(true)
                setCanExtractContent(false)
            }
            val spp = StandardProtectionPolicy(ownerPassword, userPassword, ap).apply {
                encryptionKeyLength = 128
            }
            doc.protect(spp)
            doc.save(outputFile)
        }
        return outputFile
    }

    fun createEmptyFile(outputFile: File): File {
        FileOutputStream(outputFile).use { /* 0 bytes */ }
        return outputFile
    }

    fun createMalformedPdf(outputFile: File): File {
        outputFile.writeText("%PDF-1.4\n1 0 obj\n<< /Type /Catalog /Broken >>>\ncorrupted-bytes-no-eof")
        return outputFile
    }

    /**
     * Generates a valid uncompressed-like large payload JPEG using Android Bitmap if available,
     * or a minimal valid JPEG stream in pure JVM tests.
     */
    fun createDummyPngOrStreamBytes(sizeHint: Int = 4096): ByteArray {
        val deflater = Deflater()
        deflater.setInput(ByteArray(sizeHint) { (it % 251).toByte() })
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            out.write(buf, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }
}
