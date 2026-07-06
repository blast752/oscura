package com.oscura.app.domain.pii.finders

import com.oscura.app.domain.pii.PiiMatch
import com.oscura.app.domain.pii.PiiType

/**
 * One detection strategy. A [PiiType] is implemented by one or more finders; each
 * appends raw matches to [out] and stays unaware of overlap resolution, priorities
 * and coreference, which belong to [com.oscura.app.domain.pii.PiiDetector].
 */
internal fun interface PiiFinder {
    fun find(text: String, out: MutableList<PiiMatch>)
}

/**
 * The workhorse finder: a regex selects candidates, an optional [validate] step
 * (checksum, context) confirms them, and the chosen capture [group] is redacted.
 */
internal class PatternFinder(
    private val type: PiiType,
    private val pattern: Regex,
    private val group: Int = 0,
    private val validate: (value: String, text: CharSequence, start: Int) -> Boolean = ALWAYS,
) : PiiFinder {

    override fun find(text: String, out: MutableList<PiiMatch>) {
        for (match in pattern.findAll(text)) {
            val target = match.groups[group] ?: continue
            if (validate(target.value, text, target.range.first)) {
                out += PiiMatch(target.range.first, target.range.last + 1, type)
            }
        }
    }

    private companion object {
        val ALWAYS: (String, CharSequence, Int) -> Boolean = { _, _, _ -> true }
    }
}
