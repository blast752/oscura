package com.oscura.app.domain.pii.finders

import com.oscura.app.domain.pii.Canon
import com.oscura.app.domain.pii.PiiMatch
import com.oscura.app.domain.pii.PiiType

/**
 * Redacts the exact words and phrases the user asked to always remove ("il mio cognome",
 * a company name, a nickname). Matching is case- and accent-insensitive on whole words;
 * [Canon] maps one char to one char, so canonical indices are valid in the original text.
 */
internal class CustomTermFinder(terms: Collection<String>) : PiiFinder {

    private val canonTerms: List<String> = terms
        .map { Canon.text(it).trim().replace(Regex("""\s+"""), " ") }
        .filter { it.length >= 2 }
        .distinct()

    override fun find(text: String, out: MutableList<PiiMatch>) {
        if (canonTerms.isEmpty()) return
        val canon = Canon.text(text)
        for (term in canonTerms) {
            var index = canon.indexOf(term)
            while (index >= 0) {
                val end = index + term.length
                if (isWordBounded(canon, index, end)) {
                    out += PiiMatch(index, end, PiiType.CUSTOM)
                }
                index = canon.indexOf(term, index + 1)
            }
        }
    }

    private fun isWordBounded(text: String, start: Int, end: Int): Boolean {
        val beforeOk = start == 0 || !text[start - 1].isLetterOrDigit()
        val afterOk = end == text.length || !text[end].isLetterOrDigit()
        return beforeOk && afterOk
    }
}
