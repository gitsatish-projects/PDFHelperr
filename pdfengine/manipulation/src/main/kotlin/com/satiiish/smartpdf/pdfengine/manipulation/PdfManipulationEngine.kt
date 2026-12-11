package com.satiiish.smartpdf.pdfengine.manipulation

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.satiiish.smartpdf.domain.model.*
import com.satiiish.smartpdf.pdfengine.validation.PdfValidationResult
import com.satiiish.smartpdf.pdfengine.validation.PdfValidator
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

interface PdfManipulationEngine {
    fun merge(inputFiles: List<File>, outputFile: File): PdfOperationOutcome<PdfValidationResult.Valid>
    fun splitByRanges(
        inputFile: File,
        rangeExpression: String,
        outputFile: File,
        password: String? = null
    ): PdfOperationOutcome<PdfValidationResult.Valid>

    fun organizePages(
        inputFile: File,
        instructions: List<PageTransformInstruction>,
        outputFile: File,
        password: String? = null
    ): PdfOperationOutcome<PdfValidationResult.Valid>

    fun imagesToPdf(imageFiles: List<File>, outputFile: File): PdfOperationOutcome<PdfValidationResult.Valid>

    fun compressPdf(
        inputFile: File,
        level: CompressionLevel,
        outputFile: File,
        password: String? = null
    ): PdfOperationOutcome<CompressionMetrics>
}

data class CompressionMetrics(
    val originalBytes: Long,
    val compressedBytes: Long,
    val pageCount: Int
)

@Singleton
class PdfBoxManipulationEngine @Inject constructor(
    private val validator: PdfValidator
) : PdfManipulationEngine {

    override fun merge(inputFiles: List<File>, outputFile: File): PdfOperationOutcome<PdfValidationResult.Valid> {
        if (inputFiles.size < 2) {
            return PdfOperationOutcome.Failure(PdfAppError.ValidationFailed("At least 2 PDF files are required."))
        }
        for (file in inputFiles) {
            when (val res = validator.validateFile(file)) {
                is PdfValidationResult.Invalid -> return PdfOperationOutcome.Failure(res.error)
                is PdfValidationResult.Valid -> Unit
            }
        }
        return try {
            val merger = PDFMergerUtility().apply {
                destinationFileName = outputFile.absolutePath
            }
            inputFiles.forEach { merger.addSource(it) }
            merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
            validateOutput(outputFile)
        } catch (t: Throwable) {
            outputFile.delete()
            PdfOperationOutcome.Failure(PdfAppError.Unexpected("Merge failed: ${t.message ?: "error"}", t))
        }
    }

    override fun splitByRanges(
        inputFile: File,
        rangeExpression: String,
        outputFile: File,
        password: String?
    ): PdfOperationOutcome<PdfValidationResult.Valid> {
        val precheck = validator.validateFile(inputFile, password)
        if (precheck is PdfValidationResult.Invalid) {
            return PdfOperationOutcome.Failure(precheck.error)
        }
        val valid = precheck as PdfValidationResult.Valid
        val parsed = PdfPageRangeParser.parseOneBasedToZeroBasedIndices(rangeExpression, valid.pageCount)
        if (parsed.isFailure) {
            return PdfOperationOutcome.Failure(
                PdfAppError.ValidationFailed(parsed.exceptionOrNull()?.message ?: "Invalid page range")
            )
        }
        val instructions = parsed.getOrThrow().map { PageTransformInstruction(originalPageIndex = it) }
        return organizePages(inputFile, instructions, outputFile, password)
    }

    override fun organizePages(
        inputFile: File,
        instructions: List<PageTransformInstruction>,
        outputFile: File,
        password: String?
    ): PdfOperationOutcome<PdfValidationResult.Valid> {
        if (instructions.isEmpty()) {
            return PdfOperationOutcome.Failure(PdfAppError.ValidationFailed("Select at least one page."))
        }
        return try {
            val sourceDoc = if (password != null) {
                PDDocument.load(inputFile, password, MemoryUsageSetting.setupTempFileOnly())
            } else {
                PDDocument.load(inputFile, MemoryUsageSetting.setupTempFileOnly())
            }
            sourceDoc.use { src ->
                val total = src.numberOfPages
                for (inst in instructions) {
                    if (inst.originalPageIndex !in 0 until total) {
                        return PdfOperationOutcome.Failure(
                            PdfAppError.ValidationFailed("Page index ${inst.originalPageIndex + 1} is out of bounds.")
                        )
                    }
                }
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outDoc ->
                    for (inst in instructions) {
                        val srcPage = src.getPage(inst.originalPageIndex)
                        val imported = outDoc.importPage(srcPage)
                        val normalizedRot = (((srcPage.rotation + inst.extraRotationDegrees) % 360) + 360) % 360
                        imported.rotation = normalizedRot
                    }
                    outDoc.save(outputFile)
                }
            }
            validateOutput(outputFile)
        } catch (_: InvalidPasswordException) {
            PdfOperationOutcome.Failure(
                if (password == null) PdfAppError.PasswordRequired() else PdfAppError.InvalidPassword()
            )
        } catch (t: Throwable) {
            outputFile.delete()
            PdfOperationOutcome.Failure(PdfAppError.Unexpected("Page organization failed: ${t.message}", t))
        }
    }

    override fun imagesToPdf(
        imageFiles: List<File>,
        outputFile: File
    ): PdfOperationOutcome<PdfValidationResult.Valid> {
        if (imageFiles.isEmpty()) {
            return PdfOperationOutcome.Failure(PdfAppError.ValidationFailed("Provide at least one image."))
        }
        return try {
            PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                for (imgFile in imageFiles) {
                    val bitmap = decodeOrientedSampledBitmap(imgFile, maxDimPx = 2200)
                        ?: return PdfOperationOutcome.Failure(
                            PdfAppError.InvalidOrCorruptedPdf("Unable to decode image: ${imgFile.name}")
                        )
                    try {
                        val pageRect = PDRectangle(bitmap.width.toFloat(), bitmap.height.toFloat())
                        val page = PDPage(pageRect)
                        doc.addPage(page)
                        val pdImage = JPEGFactory.createFromImage(doc, bitmap, 0.88f)
                        PDPageContentStream(doc, page).use { cs ->
                            cs.drawImage(pdImage, 0f, 0f, pageRect.width, pageRect.height)
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }
                doc.save(outputFile)
            }
            validateOutput(outputFile)
        } catch (t: Throwable) {
            outputFile.delete()
            PdfOperationOutcome.Failure(PdfAppError.Unexpected("Image to PDF failed: ${t.message}", t))
        }
    }

    override fun compressPdf(
        inputFile: File,
        level: CompressionLevel,
        outputFile: File,
        password: String?
    ): PdfOperationOutcome<CompressionMetrics> {
        val originalSize = inputFile.length()
        if (originalSize <= 0L) {
            return PdfOperationOutcome.Failure(PdfAppError.InvalidOrCorruptedPdf("Input file is empty."))
        }
        return try {
            val doc = if (password != null) {
                PDDocument.load(inputFile, password, MemoryUsageSetting.setupTempFileOnly())
            } else {
                PDDocument.load(inputFile, MemoryUsageSetting.setupTempFileOnly())
            }
            var pageCount = 0
            doc.use { pd ->
                if (pd.isEncrypted) {
                    pd.isAllSecurityToBeRemoved = true
                }
                pageCount = pd.numberOfPages
                val quality = level.jpegQuality / 100f
                for (pageIndex in 0 until pageCount) {
                    val page = pd.getPage(pageIndex)
                    val resources = page.resources ?: continue
                    val names = resources.xObjectNames?.toList().orEmpty()
                    for (name in names) {
                        val xObj = resources.getXObject(name)
                        if (xObj is PDImageXObject) {
                            val bmp = try {
                                xObj.image
                            } catch (_: Throwable) {
                                null
                            } ?: continue
                            try {
                                // Skip tiny icons/masks with alpha channel to preserve visual integrity
                                if (bmp.width < 64 && bmp.height < 64) continue
                                if (xObj.softMask != null) continue
                                val scaled = downscaleIfNeeded(bmp, level.maxImageDimensionPx)
                                try {
                                    val reencoded = JPEGFactory.createFromImage(pd, scaled, quality)
                                    resources.put(name, reencoded)
                                } finally {
                                    if (scaled !== bmp) scaled.recycle()
                                }
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                }
                pd.save(outputFile)
            }

            when (val valid = validator.validateFile(outputFile, password = null)) {
                is PdfValidationResult.Invalid -> {
                    outputFile.delete()
                    return PdfOperationOutcome.Failure(valid.error)
                }
                is PdfValidationResult.Valid -> Unit
            }

            val compressedSize = outputFile.length()
            if (compressedSize >= originalSize) {
                outputFile.delete()
                return PdfOperationOutcome.Failure(PdfAppError.CompressionNotEffective())
            }

            PdfOperationOutcome.Success(
                CompressionMetrics(
                    originalBytes = originalSize,
                    compressedBytes = compressedSize,
                    pageCount = pageCount
                )
            )
        } catch (_: InvalidPasswordException) {
            PdfOperationOutcome.Failure(
                if (password == null) PdfAppError.PasswordRequired() else PdfAppError.InvalidPassword()
            )
        } catch (t: Throwable) {
            outputFile.delete()
            PdfOperationOutcome.Failure(PdfAppError.Unexpected("Compression failed: ${t.message}", t))
        }
    }

    private fun validateOutput(file: File, password: String? = null): PdfOperationOutcome<PdfValidationResult.Valid> {
        return when (val res = validator.validateFile(file, password)) {
            is PdfValidationResult.Valid -> PdfOperationOutcome.Success(res)
            is PdfValidationResult.Invalid -> {
                file.delete()
                PdfOperationOutcome.Failure(res.error)
            }
        }
    }

    private fun decodeOrientedSampledBitmap(file: File, maxDimPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        while (maxSide / sampleSize > maxDimPx * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val rotationDegrees = readExifRotation(file)
        val rotated = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        val scaled = downscaleIfNeeded(rotated, maxDimPx)
        if (scaled !== rotated) rotated.recycle()
        return scaled
    }

    private fun downscaleIfNeeded(src: Bitmap, maxDimPx: Int): Bitmap {
        val maxSide = max(src.width, src.height)
        if (maxSide <= maxDimPx) return src
        val ratio = maxDimPx.toFloat() / maxSide.toFloat()
        val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    private fun readExifRotation(file: File): Float {
        return try {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } catch (_: Throwable) {
            0f
        }
    }
}
