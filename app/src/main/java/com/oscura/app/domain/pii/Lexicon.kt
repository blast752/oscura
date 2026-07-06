package com.oscura.app.domain.pii

/**
 * Canonical text form shared by every lexicon lookup: lowercase with diacritics folded
 * to their base letter and typographic apostrophes normalised. The mapping is strictly
 * one-character-to-one-character, so indices into a canonicalised string are valid
 * indices into the original — which lets match ranges be computed on canonical text.
 *
 * Folding also absorbs the most common OCR degradation of Italian text (lost accents).
 */
object Canon {

    fun char(c: Char): Char = when (c) {
        'à', 'á', 'â', 'ã', 'ä', 'å', 'À', 'Á', 'Â', 'Ã', 'Ä', 'Å' -> 'a'
        'è', 'é', 'ê', 'ë', 'È', 'É', 'Ê', 'Ë' -> 'e'
        'ì', 'í', 'î', 'ï', 'Ì', 'Í', 'Î', 'Ï' -> 'i'
        'ò', 'ó', 'ô', 'õ', 'ö', 'ø', 'Ò', 'Ó', 'Ô', 'Õ', 'Ö', 'Ø' -> 'o'
        'ù', 'ú', 'û', 'ü', 'Ù', 'Ú', 'Û', 'Ü' -> 'u'
        'ç', 'Ç' -> 'c'
        'ñ', 'Ñ' -> 'n'
        'ý', 'ÿ', 'Ý' -> 'y'
        '’', '‘' -> '\''
        else -> c.lowercaseChar()
    }

    fun text(s: CharSequence): String {
        val out = CharArray(s.length)
        for (i in s.indices) out[i] = char(s[i])
        return String(out)
    }
}

/**
 * An immutable, canonicalised term set. Entries and queries are both passed through
 * [Canon], so lookups are case- and accent-insensitive. Multi-word entries (used by
 * the places lexicon) are matched via [containsPhrase] with whitespace collapsed.
 */
class Lexicon private constructor(private val entries: Set<String>) {

    val size: Int get() = entries.size

    /** True when the single [token] (word) is a known entry. */
    fun contains(token: CharSequence): Boolean =
        entries.contains(Canon.text(token).trim('\''))

    /** True when the whole [phrase] — any run of words — is a known entry. */
    fun containsPhrase(phrase: CharSequence): Boolean =
        entries.contains(Canon.text(phrase).trim().replace(WHITESPACE, " "))

    companion object {
        private val WHITESPACE = Regex("""\s+""")

        val EMPTY = Lexicon(emptySet())

        /**
         * Builds a lexicon from raw lines: blank lines and `#` comments are skipped,
         * every entry is canonicalised. This is the only way lexicons are created, so
         * load-time and query-time normalisation can never diverge.
         */
        fun of(lines: Sequence<String>): Lexicon {
            val set = HashSet<String>(4096)
            for (line in lines) {
                val entry = line.trim()
                if (entry.isEmpty() || entry.startsWith("#")) continue
                set.add(Canon.text(entry).replace(WHITESPACE, " "))
            }
            return Lexicon(set)
        }

        fun of(vararg entries: String): Lexicon = of(entries.asSequence())
    }
}

/**
 * The full set of lexicons the detection engine works with. [firstNames], [surnames]
 * and [places] extend recall; [ambiguous] protects precision by listing names that are
 * also ordinary words, toponyms or brands and must never be redacted without support.
 */
data class Lexicons(
    val firstNames: Lexicon,
    val surnames: Lexicon,
    val places: Lexicon,
    val ambiguous: Lexicon,
) {
    companion object {
        /** No lexicon knowledge at all — pattern/context rules only. Useful in tests. */
        val EMPTY = Lexicons(Lexicon.EMPTY, Lexicon.EMPTY, Lexicon.EMPTY, Lexicon.EMPTY)
    }
}
