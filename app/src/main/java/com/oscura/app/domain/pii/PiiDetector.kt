package com.oscura.app.domain.pii

import com.oscura.app.domain.pii.finders.Finders

/**
 * The single entry point for finding sensitive information in a document.
 *
 * A document is presented as *chunks* — pages, paragraphs, spreadsheet strings — and
 * detection runs in two passes over all of them:
 *
 *  1. every enabled category's finders scan each chunk independently;
 *  2. **coreference propagation**: name tokens confirmed anywhere ("Mario Rossi" after
 *     "Gent.mo Sig.") are searched across the whole document, so a later lone "Rossi",
 *     a "ROSSI MARIO" header or a signature is redacted too.
 *
 * Overlapping detections are then merged into single spans (union of ranges), each
 * counted once under the highest-priority contributing type.
 */
class PiiDetector(
    private val lexicons: Lexicons,
    customTerms: Collection<String> = emptyList(),
) {

    private val finders = Finders.build(lexicons, customTerms)

    /** Convenience for single-chunk callers (plain text, tests). */
    fun detect(text: String, enabled: Set<PiiType> = PiiType.entries.toSet()): List<PiiMatch> =
        detectAll(listOf(text), enabled).first()

    /**
     * Detects PII of the [enabled] categories in every chunk, returning one match list
     * per chunk (same order). User-defined custom terms are always active: adding them
     * is itself the explicit request to remove them.
     */
    fun detectAll(chunks: List<String>, enabled: Set<PiiType>): List<List<PiiMatch>> {
        val active = activeTypes(enabled)
        if (chunks.isEmpty() || active.isEmpty()) return chunks.map { emptyList() }

        val raw = chunks.map { chunk ->
            val matches = ArrayList<PiiMatch>()
            if (chunk.isNotBlank()) {
                for (type in active) {
                    for (finder in finders.getValue(type)) finder.find(chunk, matches)
                }
            }
            matches
        }
        if (PiiType.NAME in active) propagateNames(chunks, raw)
        return raw.map(::mergeOverlaps)
    }

    private fun activeTypes(enabled: Set<PiiType>): List<PiiType> =
        PiiType.entries.filter { type ->
            when {
                finders.getValue(type).isEmpty() -> false
                type == PiiType.CUSTOM -> true
                else -> type in enabled
            }
        }

    // ---- Coreference propagation ---------------------------------------------

    /**
     * Collects high-quality tokens from confirmed name matches (known first names or
     * surnames, no particles) and flags every other occurrence document-wide.
     * Ambiguous tokens ("Rossi" is also an adjective) propagate only to capitalised
     * occurrences; unambiguous ones also to lower-case text.
     */
    private fun propagateNames(chunks: List<String>, raw: List<ArrayList<PiiMatch>>) {
        val tokens = HashSet<String>()
        for ((index, matches) in raw.withIndex()) {
            for (match in matches) {
                if (match.type != PiiType.NAME) continue
                val covered = chunks[index].substring(match.start, match.end)
                for (token in Patterns.CAPITALISED_WORD.findAll(covered)) {
                    val word = token.value
                    if (word.length < 3 || Patterns.PARTICLE_WORD.matches(word)) continue
                    if (lexicons.firstNames.contains(word) || lexicons.surnames.contains(word)) {
                        tokens += Canon.text(word)
                    }
                }
            }
        }
        if (tokens.isEmpty()) return

        for ((index, chunk) in chunks.withIndex()) {
            if (chunk.isBlank()) continue
            val canon = Canon.text(chunk)
            for (token in tokens) {
                val requireCapitalised = lexicons.ambiguous.contains(token)
                var at = canon.indexOf(token)
                while (at >= 0) {
                    val end = at + token.length
                    val bounded = (at == 0 || !canon[at - 1].isLetterOrDigit()) &&
                        (end == canon.length || !canon[end].isLetterOrDigit())
                    if (bounded && (!requireCapitalised || chunk[at].isUpperCase())) {
                        raw[index] += PiiMatch(at, end, PiiType.NAME)
                    }
                    at = canon.indexOf(token, at + 1)
                }
            }
        }
    }

    // ---- Overlap resolution -----------------------------------------------------

    /**
     * Merges overlapping detections into single spans so no character confirmed by any
     * rule is ever left uncovered (dropping the "weaker" of two partially overlapping
     * matches would leak its non-shared part). Each merged span is classified — for
     * counting — under the highest [PiiType.priority] among its contributors.
     */
    private fun mergeOverlaps(matches: List<PiiMatch>): List<PiiMatch> {
        if (matches.size <= 1) return matches
        val sorted = matches.sortedWith(compareBy({ it.start }, { -it.length }))
        val merged = ArrayList<PiiMatch>(sorted.size)
        var current = sorted[0]
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            current = if (next.start < current.end) {
                PiiMatch(
                    start = current.start,
                    end = maxOf(current.end, next.end),
                    type = maxOf(current.type, next.type, compareBy { it.priority }),
                )
            } else {
                merged += current
                next
            }
        }
        merged += current
        return merged
    }
}
