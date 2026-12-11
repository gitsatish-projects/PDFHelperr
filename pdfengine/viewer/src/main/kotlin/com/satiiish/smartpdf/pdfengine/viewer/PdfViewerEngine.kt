package com.satiiish.smartpdf.pdfengine.viewer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.satiiish.smartpdf.domain.model.*
import com.satiiish.smartpdf.pdfengine.validation.PdfValidationResult
import com.satiiish.smartpdf.pdfengine.validation.PdfValidator
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.Closeable
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

interface PdfRenderSession : Closeable {
    val pageCount: Int
    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap
}

interface PdfViewerEngine {
    fun inspect(file: File, uriString: String, displayName: String, password: String? = null): PdfOperationOutcome<PdfDocumentInfo>
    fun listPages(file: File, password: String? = null): PdfOperationOutcome<List<PdfPageInfo>>
    fun searchText(file: File, query: String, password: String? = null): PdfOperationOutcome<List<PdfSearchHit>>
    fun openRenderSession(file: File, workDir: File, password: String? = null): PdfOperationOutcome<PdfRenderSession>
}

@Singleton
class HybridPdfViewerEngine @Inject constructor(
    private val validator: PdfValidator
) : PdfViewerEngine {

    override fun inspect(
        file: File,
        uriString: String,
        displayName: String,
        password: String?
    ): PdfOperationOutcome<PdfDocumentInfo> {
        return when (val valid = validator.validateFile(file, password)) {
            is PdfValidationResult.Invalid -> PdfOperationOutcome.Failure(valid.error)
            is PdfValidationResult.Valid -> {
                try {
                    val doc = if (password != null) {
                        PDDocument.load(file, password, MemoryUsageSetting.setupTempFileOnly())
                    } else {
                        PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())
                    }
                    doc.use { pd ->
                        val info = pd.documentInformation
                        PdfOperationOutcome.Success(
                            PdfDocumentInfo(
                                uriString = uriString,
                                displayName = displayName,
                                sizeBytes = file.length(),
                                pageCount = valid.pageCount,
                                title = info?.title,
                                author = info?.author,
                                subject = info?.subject,
                                creator = info?.creator,
                                producer = info?.producer,
                                isEncrypted = valid.isEncrypted,
                                pdfVersion = valid.pdfVersion,
                                hasMixedPageSizes = valid.hasMixedPageSizes,
                                lastModifiedMillis = file.lastModified()
                            )
                        )
                    }
                } catch (t: Throwable) {
                    PdfOperationOutcome.Failure(
                        PdfAppError.Unexpected("Unable to read PDF metadata: ${t.message}", t)
                    )
                }
            }
        }
    }

    override fun listPages(file: File, password: String?): PdfOperationOutcome<List<PdfPageInfo>> {
        return when (val valid = validator.validateFile(file, password)) {
            is PdfValidationResult.Invalid -> PdfOperationOutcome.Failure(valid.error)
            is PdfValidationResult.Valid -> {
                try {
                    val doc = if (password != null) {
                        PDDocument.load(file, password, MemoryUsageSetting.setupTempFileOnly())
                    } else {
                        PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())
                    }
                    doc.use { pd ->
                        val pages = (0 until pd.numberOfPages).map { idx ->
                            val page = pd.getPage(idx)
                            val box = page.cropBox ?: page.mediaBox
                            PdfPageInfo(
                                pageIndex = idx,
                                widthPoints = box.width,
                                heightPoints = box.height,
                                rotationDegrees = page.rotation
                            )
                        }
                        PdfOperationOutcome.Success(pages)
                    }
                } catch (t: Throwable) {
                    PdfOperationOutcome.Failure(PdfAppError.Unexpected("Unable to inspect pages: ${t.message}", t))
                }
            }
        }
    }

    override fun searchText(file: File, query: String, password: String?): PdfOperationOutcome<List<PdfSearchHit>> {
        val needle = query.trim()
        if (needle.isEmpty()) return PdfOperationOutcome.Success(emptyList())
        return when (val valid = validator.validateFile(file, password)) {
            is PdfValidationResult.Invalid -> PdfOperationOutcome.Failure(valid.error)
            is PdfValidationResult.Valid -> {
                try {
                    val doc = if (password != null) {
                        PDDocument.load(file, password, MemoryUsageSetting.setupTempFileOnly())
                    } else {
                        PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())
                    }
                    doc.use { pd ->
                        val hits = mutableListOf<PdfSearchHit>()
                        val stripper = PDFTextStripper()
                        val lowerNeedle = needle.lowercase()
                        for (idx in 0 until pd.numberOfPages) {
                            stripper.startPage = idx + 1
                            stripper.endPage = idx + 1
                            val pageText = stripper.getText(pd) ?: ""
                            val lowerText = pageText.lowercase()
                            var searchFrom = 0
                            var count = 0
                            var firstMatchIdx = -1
                            while (true) {
                                val found = lowerText.indexOf(lowerNeedle, searchFrom)
                                if (found < 0) break
                                if (firstMatchIdx < 0) firstMatchIdx = found
                                count++
                                searchFrom = found + lowerNeedle.length
                            }
                            if (count > 0 && firstMatchIdx >= 0) {
                                val start = (firstMatchIdx - 40).coerceAtLeast(0)
                                val end = (firstMatchIdx + needle.length + 60).coerceAtMost(pageText.length)
                                val snippet = pageText.substring(start, end)
                                    .replace('\n', ' ')
                                    .replace('\r', ' ')
                                    .trim()
                                hits.add(PdfSearchHit(pageIndex = idx, snippet = snippet, occurrenceCountOnPage = count))
                            }
                        }
                        PdfOperationOutcome.Success(hits)
                    }
                } catch (t: Throwable) {
                    PdfOperationOutcome.Failure(PdfAppError.Unexpected("Text search failed: ${t.message}", t))
                }
            }
        }
    }

    override fun openRenderSession(
        file: File,
        workDir: File,
        password: String?
    ): PdfOperationOutcome<PdfRenderSession> {
        return when (val valid = validator.validateFile(file, password)) {
            is PdfValidationResult.Invalid -> PdfOperationOutcome.Failure(valid.error)
            is PdfValidationResult.Valid -> {
                var decryptedTemp: File? = null
                try {
                    val renderTarget: File = if (valid.isEncrypted) {
                        workDir.mkdirs()
                        val tmp = File.createTempFile("unlocked_view_", ".pdf", workDir)
                        decryptedTemp = tmp
                        PDDocument.load(file, password ?: "", MemoryUsageSetting.setupTempFileOnly()).use { pd ->
                            pd.isAllSecurityToBeRemoved = true
                            pd.save(tmp)
                        }
                        tmp
                    } else {
                        file
                    }
                    val pfd = ParcelFileDescriptor.open(renderTarget, ParcelFileDescriptor.MODE_READ_ONLY)
                    val renderer = PdfRenderer(pfd)
                    PdfOperationOutcome.Success(
                        AndroidPdfRendererSession(pfd, renderer, decryptedTemp)
                    )
                } catch (_: InvalidPasswordException) {
                    decryptedTemp?.delete()
                    PdfOperationOutcome.Failure(PdfAppError.InvalidPassword())
                } catch (t: Throwable) {
                    decryptedTemp?.delete()
                    PdfOperationOutcome.Failure(
                        PdfAppError.InvalidOrCorruptedPdf("Unable to open PDF renderer: ${t.message}", t)
                    )
                }
            }
        }
    }
}

private class AndroidPdfRendererSession(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    private val tempDecryptedFile: File?
) : PdfRenderSession {

    private val mutex = Mutex()
    private var closed = false

    override val pageCount: Int
        get() = renderer.pageCount

    override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap = mutex.withLock {
        check(!closed) { "PdfRenderSession is already closed" }
        val safeWidth = targetWidthPx.coerceIn(120, 2600)
        renderer.openPage(pageIndex).use { page ->
            val aspectRatio = if (page.width > 0) page.height.toFloat() / page.width.toFloat() else 1.414f
            val targetHeight = (safeWidth * aspectRatio).roundToInt().coerceIn(120, 3800)
            val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
            Canvas(bitmap).drawColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        try {
            renderer.close()
        } catch (_: Throwable) {}
        try {
            pfd.close()
        } catch (_: Throwable) {}
        tempDecryptedFile?.delete()
    }
}
