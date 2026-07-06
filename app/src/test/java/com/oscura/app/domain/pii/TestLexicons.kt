package com.oscura.app.domain.pii

/**
 * A small, fully controlled lexicon set. Tests must not depend on the shipped asset
 * files (they evolve independently); the curated cases here pin the engine's rules.
 */
object TestLexicons {

    val DEFAULT = Lexicons(
        firstNames = Lexicon.of(
            "mario", "paolo", "michele", "giulia", "anna", "luca", "emilia", "ahmed",
            // Names that are also ordinary words or brands — listed as ambiguous below.
            "rosa", "chiara", "franco", "romeo",
        ),
        surnames = Lexicon.of(
            "rossi", "esposito", "bianchi", "pietro", "chigi", "verdi",
            // Also ordinary words, places or brands.
            "villa", "ferrari", "milano", "colombo",
        ),
        places = Lexicon.of(
            "roma", "milano", "napoli", "reggio emilia", "sesto san giovanni", "fossano",
        ),
        ambiguous = Lexicon.of(
            "rosa", "chiara", "franco", "romeo", "villa", "ferrari", "milano", "colombo",
            "rossi", "bianchi", "verdi", "roma",
        ),
    )

    fun detector(customTerms: List<String> = emptyList()): PiiDetector =
        PiiDetector(DEFAULT, customTerms)
}

/** Redacts [text] with the matches of [types] and returns the visible result. */
fun PiiDetector.redacted(text: String, types: Set<PiiType> = PiiType.entries.toSet()): String =
    com.oscura.app.domain.redaction.Redactor.redact(text, detect(text, types))
