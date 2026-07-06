package com.oscura.app.domain.pii

/**
 * A category of personally identifiable information the app can detect and redact.
 *
 * [priority] resolves overlapping detections: when two matches cover the same text,
 * the higher priority wins. Checksum-validated data outranks contextual matches,
 * which outrank heuristic name matches; user-defined terms outrank everything.
 *
 * [userSelectable] controls whether the category appears as a home-screen toggle.
 * [CUSTOM] is implicit: it is active whenever the user has defined custom terms.
 */
enum class PiiType(val priority: Int, val userSelectable: Boolean = true) {
    /** Terms the user asked to always redact. */
    CUSTOM(priority = 110, userSelectable = false),

    /** Email addresses. */
    EMAIL(priority = 100),

    /** IBANs, payment card numbers, labelled BIC/SWIFT codes. */
    FINANCIAL(priority = 90),

    /** Codice fiscale (checksum-validated, OCR-repaired) and Partita IVA. */
    FISCAL_CODE(priority = 85),

    /** Phone numbers (Italian and international). */
    PHONE(priority = 70),

    /** Identity document numbers, health card numbers, vehicle plates. */
    DOCUMENT(priority = 60),

    /** Dates of birth, recognised from their context. */
    BIRTHDATE(priority = 55),

    /** Street addresses, postal code + town pairs, towns in personal context. */
    ADDRESS(priority = 50),

    /** Person names: titles, labels, lexicon-confirmed sequences, coreference. */
    NAME(priority = 40),
    ;

    companion object {
        /** The categories offered as toggles, in domain declaration order. */
        val selectable: List<PiiType> = entries.filter { it.userSelectable }
    }
}
