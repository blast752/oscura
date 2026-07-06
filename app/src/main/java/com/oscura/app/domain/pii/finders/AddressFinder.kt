package com.oscura.app.domain.pii.finders

import com.oscura.app.domain.pii.Lexicon
import com.oscura.app.domain.pii.Patterns
import com.oscura.app.domain.pii.PiiMatch
import com.oscura.app.domain.pii.PiiType

/**
 * Address and place detection, built on three independent signals:
 *
 *  - **streets**: an odonym prefix ("Via", "P.zza", "Corso"…) followed by a capitalised
 *    name and an optional civic number; lower-case street names are accepted only when
 *    the civic number pins them ("via roma 15");
 *  - **CAP + town**: a five-digit postal code followed by a town confirmed against the
 *    ISTAT places lexicon ("00184 Roma (RM)");
 *  - **personal context**: "residente a / nato a / con sede in" followed by a capitalised
 *    place — no lexicon needed, the context itself ties the place to a person.
 *
 * Bare town names in running prose are deliberately not redacted: without context they
 * are geography, not personal data, and redacting them would destroy ordinary text.
 */
internal class AddressFinder(private val places: Lexicon) : PiiFinder {

    override fun find(text: String, out: MutableList<PiiMatch>) {
        for (match in Patterns.STREET.findAll(text)) {
            out += PiiMatch(match.range.first, match.range.last + 1, PiiType.ADDRESS)
        }
        for (match in Patterns.STREET_LOWERCASE.findAll(text)) {
            out += PiiMatch(match.range.first, match.range.last + 1, PiiType.ADDRESS)
        }
        for (match in Patterns.PLACE_CONTEXT.findAll(text)) {
            val place = match.groups[1] ?: continue
            val end = extendWithProvince(text, place.range.last + 1)
            out += PiiMatch(place.range.first, end, PiiType.ADDRESS)
        }
        findCapWithTown(text, out)
    }

    /** Matches "00184 Roma", "20121, Milano (MI)": CAP plus a lexicon-confirmed town. */
    private fun findCapWithTown(text: String, out: MutableList<PiiMatch>) {
        for (cap in Patterns.CAP.findAll(text)) {
            val afterStart = cap.range.last + 1
            val after = text.substring(afterStart, (afterStart + TOWN_WINDOW).coerceAtMost(text.length))
            val candidate = Patterns.PLACE_AFTER_CAP.find(after)?.groups?.get(1) ?: continue

            // Trim the capitalised run from the right until it names a known place, so
            // "00184 Roma Il Giorno Dopo" redacts exactly "00184 Roma".
            val tokens = Patterns.CAPITALISED_WORD.findAll(candidate.value).toList()
            for (k in tokens.indices.reversed()) {
                val phraseEnd = tokens[k].range.last + 1
                if (!places.containsPhrase(candidate.value.substring(0, phraseEnd))) continue
                val townEnd = afterStart + candidate.range.first + phraseEnd
                out += PiiMatch(cap.range.first, extendWithProvince(text, townEnd), PiiType.ADDRESS)
                break
            }
        }
    }

    /** Extends a place match over a trailing province abbreviation ("(MI)" or "MI"). */
    private fun extendWithProvince(text: String, end: Int): Int {
        val window = text.substring(end, (end + PROVINCE_WINDOW).coerceAtMost(text.length))
        val suffix = Patterns.PROVINCE_SUFFIX.find(window) ?: return end
        return end + suffix.range.last + 1
    }

    private companion object {
        const val TOWN_WINDOW = 80
        const val PROVINCE_WINDOW = 8
    }
}
