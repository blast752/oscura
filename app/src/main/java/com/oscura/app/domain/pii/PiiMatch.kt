package com.oscura.app.domain.pii

/**
 * A half-open character range `[start, end)` within a piece of text that holds
 * sensitive information of a given [type].
 */
data class PiiMatch(
    val start: Int,
    val end: Int,
    val type: PiiType,
) {
    init {
        require(start in 0..end) { "Invalid PII range: [$start, $end)" }
    }

    val length: Int get() = end - start

    /** True when this range shares at least one character with [other]. */
    fun overlaps(other: PiiMatch): Boolean = start < other.end && other.start < end
}
