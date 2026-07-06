package com.oscura.app.domain.pii

/**
 * Finds PII across a whole document presented as text chunks. A thin seam that lets
 * document processors stay agnostic of how detection is configured (enabled categories,
 * custom terms) — the configuration is bound once per redaction in
 * [com.oscura.app.data.processing.RedactionService].
 *
 * Passing every chunk in one call is what enables document-wide coreference: a name
 * confirmed on page 1 is then redacted on page 7 too.
 */
fun interface DocumentScanner {
    fun scanAll(chunks: List<String>): List<List<PiiMatch>>
}

/** Convenience for single-chunk documents (plain text, single images). */
fun DocumentScanner.scan(text: String): List<PiiMatch> = scanAll(listOf(text)).first()
