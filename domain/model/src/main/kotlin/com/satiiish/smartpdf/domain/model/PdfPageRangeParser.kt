package com.satiiish.smartpdf.domain.model

object PdfPageRangeParser {

    /**
     * Parses a 1-based page range string such as "1-3, 5, 7-9" into distinct 0-based page indices
     * preserving user order unless sorted. Returns failure if syntax is invalid or out of bounds.
     */
    fun parseOneBasedToZeroBasedIndices(expression: String, totalPages: Int): Result<List<Int>> {
        if (totalPages <= 0) {
            return Result.failure(IllegalArgumentException("Document has no pages"))
        }
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter at least one page or range (e.g. 1-3, 5)"))
        }
        val result = mutableListOf<Int>()
        val seen = HashSet<Int>()
        val tokens = trimmed.split(",")
        for (rawToken in tokens) {
            val token = rawToken.trim()
            if (token.isEmpty()) {
                return Result.failure(IllegalArgumentException("Empty segment in range expression"))
            }
            if (token.contains("-")) {
                val bounds = token.split("-")
                if (bounds.size != 2) {
                    return Result.failure(IllegalArgumentException("Invalid range '$token'"))
                }
                val start = bounds[0].trim().toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("Invalid page number in '$token'"))
                val end = bounds[1].trim().toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("Invalid page number in '$token'"))
                if (start < 1 || end < start || end > totalPages) {
                    return Result.failure(
                        IllegalArgumentException("Range '$token' is out of valid bounds 1..$totalPages")
                    )
                }
                for (page in start..end) {
                    val zeroBased = page - 1
                    if (seen.add(zeroBased)) {
                        result.add(zeroBased)
                    }
                }
            } else {
                val page = token.toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("Invalid page number '$token'"))
                if (page < 1 || page > totalPages) {
                    return Result.failure(
                        IllegalArgumentException("Page $page is out of valid bounds 1..$totalPages")
                    )
                }
                val zeroBased = page - 1
                if (seen.add(zeroBased)) {
                    result.add(zeroBased)
                }
            }
        }
        return if (result.isEmpty()) {
            Result.failure(IllegalArgumentException("No pages selected"))
        } else {
            Result.success(result)
        }
    }
}
