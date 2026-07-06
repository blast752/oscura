package com.oscura.app.domain.pii

import java.util.EnumMap

/** Immutable tally of how many items of each [PiiType] were redacted in a document. */
class RedactionSummary(counts: Map<PiiType, Int>) {
    private val counts: Map<PiiType, Int> = counts.filterValues { it > 0 }

    val total: Int = this.counts.values.sum()
    val isEmpty: Boolean get() = total == 0

    /** Non-zero categories, ordered by descending count for display. */
    fun entries(): List<Pair<PiiType, Int>> =
        counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
}

/** Accumulates per-chunk detections into a single [RedactionSummary]. */
class SummaryBuilder {
    private val counts = EnumMap<PiiType, Int>(PiiType::class.java)

    fun add(matches: Collection<PiiMatch>) {
        for (match in matches) counts.merge(match.type, 1) { a, b -> a + b }
    }

    fun build(): RedactionSummary = RedactionSummary(counts)
}
