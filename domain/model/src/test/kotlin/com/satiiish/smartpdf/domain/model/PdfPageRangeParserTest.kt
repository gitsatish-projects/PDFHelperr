package com.satiiish.smartpdf.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPageRangeParserTest {

    @Test
    fun `parses mixed ranges and single pages into zero-based indices`() {
        val result = PdfPageRangeParser.parseOneBasedToZeroBasedIndices("1-3, 5, 7-8", totalPages = 10)
        assertTrue(result.isSuccess)
        assertEquals(listOf(0, 1, 2, 4, 6, 7), result.getOrThrow())
    }

    @Test
    fun `deduplicates overlapping ranges preserving first order`() {
        val result = PdfPageRangeParser.parseOneBasedToZeroBasedIndices("2-4, 3, 1-2", totalPages = 5)
        assertTrue(result.isSuccess)
        assertEquals(listOf(1, 2, 3, 0), result.getOrThrow())
    }

    @Test
    fun `rejects out of bounds or inverted ranges`() {
        assertTrue(PdfPageRangeParser.parseOneBasedToZeroBasedIndices("0-2", 5).isFailure)
        assertTrue(PdfPageRangeParser.parseOneBasedToZeroBasedIndices("4-2", 5).isFailure)
        assertTrue(PdfPageRangeParser.parseOneBasedToZeroBasedIndices("6", 5).isFailure)
        assertTrue(PdfPageRangeParser.parseOneBasedToZeroBasedIndices("", 5).isFailure)
        assertTrue(PdfPageRangeParser.parseOneBasedToZeroBasedIndices("1-a", 5).isFailure)
    }
}
