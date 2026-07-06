package com.oscura.app.domain.pii.finders

import com.oscura.app.domain.pii.Canon
import com.oscura.app.domain.pii.Lexicons
import com.oscura.app.domain.pii.Patterns
import com.oscura.app.domain.pii.PiiMatch
import com.oscura.app.domain.pii.PiiType

/**
 * Person-name detection, combining context rules with lexicon evidence.
 *
 * Context rules (courtesy titles, field labels, "alla cortese attenzione di") redact the
 * following name sequence unconditionally — the context itself is the proof. Free-standing
 * capitalised sequences instead need lexicon support, graded to balance recall against
 * false redactions:
 *
 *  1. a *safe* first name — known and not ambiguous — confirms the whole sequence
 *     ("Michele Di Pietro", "ROSSI MARIO");
 *  2. a first name plus a surname on distinct tokens confirm each other, even when
 *     each is individually ambiguous ("Rosa Villa");
 *  3. a safe surname confirms the sequence, alone or with unknown companions — this is
 *     what catches foreign given names ("Yuki Esposito") and lone surnames ("Esposito");
 *  4. a capitalised strong particle opens a surname ("Di Pietro", "De Luca").
 *
 * Ambiguous tokens ("Rosa", "Ferrari", "Chiara") are never redacted alone; they reappear
 * through rules 1–4 or document-level coreference when they really name a person.
 * Sequences that exactly name a known place ("Reggio Emilia"), start with San/Santa, or
 * follow an institution word ("Palazzo Chigi", "Ospedale Galliera") are not people.
 */
internal class NameFinder(private val lexicons: Lexicons) : PiiFinder {

    private val contextPatterns = listOf(
        Patterns.NAME_AFTER_TITLE,
        Patterns.NAME_AFTER_LABEL,
        Patterns.NAME_AFTER_ATTENTION,
    )

    override fun find(text: String, out: MutableList<PiiMatch>) {
        for (pattern in contextPatterns) {
            for (match in pattern.findAll(text)) {
                val name = match.groups[1] ?: continue
                out += PiiMatch(name.range.first, name.range.last + 1, PiiType.NAME)
            }
        }
        for (match in Patterns.PERSON_NAME.findAll(text)) {
            val range = personRange(text, match) ?: continue
            out += PiiMatch(range.first, range.last + 1, PiiType.NAME)
        }
    }

    /**
     * Decides whether the capitalised sequence names a person and, if so, which part.
     * Leading tokens the lexicons don't know are trimmed when the first known token is
     * a given name — "Per Michele Di Pietro" redacts "Michele Di Pietro" — but kept
     * when it is a surname, because there they are the (unknown, foreign) given name:
     * "Yuki Esposito" stays whole.
     */
    private fun personRange(text: String, match: MatchResult): IntRange? {
        val sequence = match.value
        if (Patterns.SAN_PREFIX.containsMatchIn(sequence)) return null
        if (lexicons.places.containsPhrase(sequence)) return null
        if (Patterns.STRONG_SURNAME_PREFIX.containsMatchIn(sequence)) return match.range

        var safeFirst = false
        var surnameEvidence = false
        var lastFirstAt = -1
        var lastSurnameAt = -1
        var index = 0
        var previousWord: String? = null
        var firstKnownStart = -1
        var firstKnownIsGivenName = false

        for (token in Patterns.CAPITALISED_WORD.findAll(sequence)) {
            val word = token.value
            if (Patterns.PARTICLE_WORD.matches(word)) continue
            val isFirst = lexicons.firstNames.contains(word)
            val isSurname = lexicons.surnames.contains(word)
            if (isFirst || isSurname) {
                if (firstKnownStart < 0) {
                    firstKnownStart = token.range.first
                    firstKnownIsGivenName = isFirst
                }
                val ambiguous = lexicons.ambiguous.contains(word)
                if (isFirst && !ambiguous) safeFirst = true
                if (isSurname && !ambiguous && !institutionBefore(text, match, sequence, token.range.first, previousWord)) {
                    surnameEvidence = true
                }
                // A first name and a surname on two distinct tokens confirm each other.
                if ((isFirst && lastSurnameAt in 0 until index) || (isSurname && lastFirstAt in 0 until index)) {
                    surnameEvidence = true
                }
                if (isFirst) lastFirstAt = index
                if (isSurname) lastSurnameAt = index
            }
            previousWord = word
            index++
        }
        if (!safeFirst && !surnameEvidence) return null

        val start = if (firstKnownIsGivenName) match.range.first + firstKnownStart else match.range.first
        return start..match.range.last
    }

    /**
     * True when the surname candidate is introduced by an institution or landmark word —
     * inside the sequence ("Palazzo Chigi") or just before it ("l'ospedale Galliera").
     */
    private fun institutionBefore(
        text: String,
        match: MatchResult,
        sequence: String,
        tokenStart: Int,
        previousWord: String?,
    ): Boolean {
        if (previousWord != null) return Canon.text(previousWord) in INSTITUTIONS
        val absoluteStart = match.range.first + tokenStart
        val window = text.substring((absoluteStart - LOOKBACK).coerceAtLeast(0), absoluteStart)
        return INSTITUTION_BEFORE.containsMatchIn(Canon.text(window))
    }

    private companion object {
        /** Words that name a thing after a person — the surname is a dedication, not PII. */
        val INSTITUTIONS = setOf(
            "palazzo", "ponte", "stadio", "aeroporto", "teatro", "ospedale", "clinica",
            "policlinico", "liceo", "istituto", "scuola", "universita", "ateneo", "museo",
            "fondazione", "premio", "galleria", "biblioteca", "pinacoteca", "tribunale",
            "caserma", "parco", "giardini", "monte", "lago", "rifugio", "cinema", "hotel",
            "albergo", "ristorante", "stazione", "porto", "editore", "edizioni", "banca",
        )

        val INSTITUTION_BEFORE = Regex("""\b(?:${INSTITUTIONS.joinToString("|")})\s+$""")

        const val LOOKBACK = 24
    }
}
