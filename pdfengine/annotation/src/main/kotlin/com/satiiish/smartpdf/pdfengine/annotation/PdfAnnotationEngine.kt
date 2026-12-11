package com.satiiish.smartpdf.pdfengine.annotation

import android.graphics.BitmapFactory
import com.satiiish.smartpdf.domain.model.PdfAnnotationSpec
import com.satiiish.smartpdf.domain.model.PdfAppError
import com.satiiish.smartpdf.domain.model.PdfOperationOutcome
import com.satiiish.smartpdf.pdfengine.validation.PdfValidationResult
import com.satiiish.smartpdf.pdfengine.validation.PdfValidator
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

interface PdfAnnotationEngine {
    fun applyAnnotations(
        inputFile: File,
        annotations: List<PdfAnnotationSpec>,
        outputFile: File,
        password: String? = null
    ): PdfOperationOutcome<PdfValidationResult.Valid>
}

@Singleton
class PdfBoxAnnotationEngine @Inject constructor(
    private val validator: PdfValidator
) : PdfAnnotationEngine {

    override fun applyAnnotations(
        inputFile: File,
        annotations: List<PdfAnnotationSpec>,
        outputFile: File,
        password: String?
    ): PdfOperationOutcome<PdfValidationResult.Valid> {
        if (annotations.isEmpty()) {
            return PdfOperationOutcome.Failure(PdfAppError.ValidationFailed("No annotations to save."))
        }
        return try {
            val doc = if (password != null) {
                PDDocument.load(inputFile, password, MemoryUsageSetting.setupTempFileOnly())
            } else {
                PDDocument.load(inputFile, MemoryUsageSetting.setupTempFileOnly())
            }
            doc.use { pd ->
                val byPage = annotations.groupBy { it.pageIndex }
                for ((pageIndex, pageAnnotations) in byPage) {
                    if (pageIndex !in 0 until pd.numberOfPages) {
                        return PdfOperationOutcome.Failure(
                            PdfAppError.ValidationFailed("Annotation page ${pageIndex + 1} is out of bounds.")
                        )
                    }
                    val page = pd.getPage(pageIndex)
                    val box = page.cropBox ?: page.mediaBox
                    val pageW = box.width
                    val pageH = box.height

                    PDPageContentStream(pd, page, AppendMode.APPEND, true, true).use { cs ->
                        for (spec in pageAnnotations) {
                            when (spec) {
                                is PdfAnnotationSpec.HighlightRect -> {
                                    val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.35f }
                                    cs.saveGraphicsState()
                                    cs.setGraphicsStateParameters(gs)
                                    val (r, g, b) = rgbComponents(spec.colorArgb)
                                    cs.setNonStrokingColor(r, g, b)
                                    val left = box.lowerLeftX + spec.normalizedLeft.coerceIn(0f, 1f) * pageW
                                    val right = box.lowerLeftX + spec.normalizedRight.coerceIn(0f, 1f) * pageW
                                    val topY = box.lowerLeftY + (1f - spec.normalizedTop.coerceIn(0f, 1f)) * pageH
                                    val bottomY = box.lowerLeftY + (1f - spec.normalizedBottom.coerceIn(0f, 1f)) * pageH
                                    val rectX = minOf(left, right)
                                    val rectY = minOf(topY, bottomY)
                                    val rectW = kotlin.math.abs(right - left).coerceAtLeast(4f)
                                    val rectH = kotlin.math.abs(topY - bottomY).coerceAtLeast(6f)
                                    cs.addRect(rectX, rectY, rectW, rectH)
                                    cs.fill()
                                    cs.restoreGraphicsState()
                                }

                                is PdfAnnotationSpec.UnderlineStroke -> {
                                    cs.saveGraphicsState()
                                    val (r, g, b) = rgbComponents(spec.colorArgb)
                                    cs.setStrokingColor(r, g, b)
                                    cs.setLineWidth(2.0f)
                                    val x1 = box.lowerLeftX + spec.normalizedStartX.coerceIn(0f, 1f) * pageW
                                    val x2 = box.lowerLeftX + spec.normalizedEndX.coerceIn(0f, 1f) * pageW
                                    val y = box.lowerLeftY + (1f - spec.normalizedY.coerceIn(0f, 1f)) * pageH
                                    cs.moveTo(x1, y)
                                    cs.lineTo(x2, y)
                                    cs.stroke()
                                    cs.restoreGraphicsState()
                                }

                                is PdfAnnotationSpec.InkPath -> {
                                    if (spec.normalizedPoints.size >= 2) {
                                        cs.saveGraphicsState()
                                        val (r, g, b) = rgbComponents(spec.colorArgb)
                                        cs.setStrokingColor(r, g, b)
                                        cs.setLineWidth((spec.strokeWidthRatio * pageW).coerceIn(1.5f, 12f))
                                        cs.setLineCapStyle(1)
                                        cs.setLineJoinStyle(1)
                                        val first = spec.normalizedPoints.first()
                                        cs.moveTo(
                                            box.lowerLeftX + first.first.coerceIn(0f, 1f) * pageW,
                                            box.lowerLeftY + (1f - first.second.coerceIn(0f, 1f)) * pageH
                                        )
                                        for (pt in spec.normalizedPoints.drop(1)) {
                                            cs.lineTo(
                                                box.lowerLeftX + pt.first.coerceIn(0f, 1f) * pageW,
                                                box.lowerLeftY + (1f - pt.second.coerceIn(0f, 1f)) * pageH
                                            )
                                        }
                                        cs.stroke()
                                        cs.restoreGraphicsState()
                                    }
                                }

                                is PdfAnnotationSpec.TextNote -> {
                                    val cleanText = sanitizeWinAnsi(spec.text)
                                    if (cleanText.isNotEmpty()) {
                                        cs.saveGraphicsState()
                                        val (r, g, b) = rgbComponents(spec.colorArgb)
                                        cs.setNonStrokingColor(r, g, b)
                                        cs.beginText()
                                        cs.setFont(PDType1Font.HELVETICA_BOLD, spec.fontSizeSp.coerceIn(8f, 48f))
                                        val tx = box.lowerLeftX + spec.normalizedX.coerceIn(0f, 0.95f) * pageW
                                        val ty = box.lowerLeftY + (1f - spec.normalizedY.coerceIn(0.05f, 1f)) * pageH
                                        cs.newLineAtOffset(tx, ty)
                                        cs.showText(cleanText)
                                        cs.endText()
                                        cs.restoreGraphicsState()
                                    }
                                }

                                is PdfAnnotationSpec.VisualSignature -> {
                                    val bmp = BitmapFactory.decodeByteArray(spec.pngBytes, 0, spec.pngBytes.size)
                                    if (bmp != null) {
                                        try {
                                            val pdImage = LosslessFactory.createFromImage(pd, bmp)
                                            val w = (spec.normalizedWidth.coerceIn(0.05f, 0.9f) * pageW)
                                            val h = (spec.normalizedHeight.coerceIn(0.03f, 0.5f) * pageH)
                                            val x = box.lowerLeftX + spec.normalizedLeft.coerceIn(0f, 0.95f) * pageW
                                            val topY = box.lowerLeftY + (1f - spec.normalizedTop.coerceIn(0f, 0.95f)) * pageH
                                            val y = (topY - h).coerceAtLeast(box.lowerLeftY)
                                            cs.drawImage(pdImage, x, y, w, h)
                                        } finally {
                                            bmp.recycle()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                pd.save(outputFile)
            }
            when (val res = validator.validateFile(outputFile, password)) {
                is PdfValidationResult.Valid -> PdfOperationOutcome.Success(res)
                is PdfValidationResult.Invalid -> {
                    outputFile.delete()
                    PdfOperationOutcome.Failure(res.error)
                }
            }
        } catch (_: InvalidPasswordException) {
            PdfOperationOutcome.Failure(
                if (password == null) PdfAppError.PasswordRequired() else PdfAppError.InvalidPassword()
            )
        } catch (t: Throwable) {
            outputFile.delete()
            PdfOperationOutcome.Failure(PdfAppError.Unexpected("Failed to save annotations: ${t.message}", t))
        }
    }

    private fun rgbComponents(argb: Long): Triple<Int, Int, Int> {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return Triple(r, g, b)
    }

    private fun sanitizeWinAnsi(input: String): String {
        return input.replace('\n', ' ').replace('\r', ' ')
            .map { ch -> if (ch.code in 32..126 || ch.code in 160..255) ch else '?' }
            .joinToString("")
            .trim()
    }
}
