package com.oscura.app.domain.redaction

import com.oscura.app.domain.pii.PiiMatch

/**
 * Irreversible text redaction: every character inside a matched range is overwritten
 * with the full-block glyph. Because the original characters are replaced in place
 * (not merely hidden), the source text cannot be recovered from the output.
 */
object Redactor {
    /** U+2588 FULL BLOCK — renders as a solid bar in every standard font. */
    const val BLOCK = '█'

    fun redact(text: String, matches: Collection<PiiMatch>): String {
        if (matches.isEmpty()) return text
        val chars = text.toCharArray()
        for (match in matches) {
            var i = match.start.coerceAtLeast(0)
            val end = match.end.coerceAtMost(chars.size)
            while (i < end) {
                chars[i] = BLOCK
                i++
            }
        }
        return String(chars)
    }
}
