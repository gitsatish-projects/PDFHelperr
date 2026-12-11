package com.satiiish.smartpdf.domain.model

enum class CompressionLevel(val jpegQuality: Int, val maxImageDimensionPx: Int, val label: String) {
    LOW(jpegQuality = 85, maxImageDimensionPx = 2200, label = "High Quality (Gentle)"),
    MEDIUM(jpegQuality = 68, maxImageDimensionPx = 1600, label = "Balanced"),
    HIGH(jpegQuality = 48, maxImageDimensionPx = 1200, label = "Maximum Compression")
}

data class CompressionReport(
    val outputUriString: String,
    val displayName: String,
    val originalBytes: Long,
    val compressedBytes: Long,
    val pageCount: Int
) {
    val savedBytes: Long get() = (originalBytes - compressedBytes).coerceAtLeast(0L)
    val reductionPercent: Int
        get() = if (originalBytes <= 0L) 0 else (((originalBytes - compressedBytes).toDouble() / originalBytes) * 100.0).toInt()
}

data class PageTransformInstruction(
    val originalPageIndex: Int,
    val extraRotationDegrees: Int = 0
)

sealed interface PdfAnnotationSpec {
    val pageIndex: Int

    data class TextNote(
        override val pageIndex: Int,
        val normalizedX: Float,
        val normalizedY: Float,
        val text: String,
        val fontSizeSp: Float = 14f,
        val colorArgb: Long = 0xFF1A1A1AL
    ) : PdfAnnotationSpec

    data class HighlightRect(
        override val pageIndex: Int,
        val normalizedLeft: Float,
        val normalizedTop: Float,
        val normalizedRight: Float,
        val normalizedBottom: Float,
        val colorArgb: Long = 0x66FFEB3BL
    ) : PdfAnnotationSpec

    data class UnderlineStroke(
        override val pageIndex: Int,
        val normalizedStartX: Float,
        val normalizedEndX: Float,
        val normalizedY: Float,
        val colorArgb: Long = 0xFF1565C0L
    ) : PdfAnnotationSpec

    data class InkPath(
        override val pageIndex: Int,
        val normalizedPoints: List<Pair<Float, Float>>,
        val strokeWidthRatio: Float = 0.004f,
        val colorArgb: Long = 0xFFD32F2FL
    ) : PdfAnnotationSpec

    data class VisualSignature(
        override val pageIndex: Int,
        val normalizedLeft: Float,
        val normalizedTop: Float,
        val normalizedWidth: Float,
        val normalizedHeight: Float,
        val pngBytes: ByteArray
    ) : PdfAnnotationSpec {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is VisualSignature) return false
            return pageIndex == other.pageIndex &&
                normalizedLeft == other.normalizedLeft &&
                normalizedTop == other.normalizedTop &&
                normalizedWidth == other.normalizedWidth &&
                normalizedHeight == other.normalizedHeight &&
                pngBytes.contentEquals(other.pngBytes)
        }

        override fun hashCode(): Int {
            var result = pageIndex
            result = 31 * result + normalizedLeft.hashCode()
            result = 31 * result + normalizedTop.hashCode()
            result = 31 * result + normalizedWidth.hashCode()
            result = 31 * result + normalizedHeight.hashCode()
            result = 31 * result + pngBytes.contentHashCode()
            return result
        }
    }
}

enum class OcrScript(val displayName: String, val languageTag: String) {
    LATIN("English (Latin)", "en"),
    DEVANAGARI("Hindi / Devanagari", "hi")
}

data class OcrPageText(
    val pageIndex: Int,
    val recognizedText: String
)

data class OcrDocumentResult(
    val script: OcrScript,
    val pages: List<OcrPageText>
) {
    val combinedText: String
        get() = pages.joinToString("\n\n") { "--- Page ${it.pageIndex + 1} ---\n${it.recognizedText.ifBlank { "(No text detected)" }}" }
}

data class PdfSecurityPermissions(
    val allowPrinting: Boolean = true,
    val allowContentExtraction: Boolean = false,
    val allowModification: Boolean = false
)

enum class EncryptionStrength(val keyBits: Int, val label: String) {
    AES_128(128, "AES-128"),
    AES_256(256, "AES-256")
}
