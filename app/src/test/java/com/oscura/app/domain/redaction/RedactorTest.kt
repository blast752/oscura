package com.oscura.app.domain.redaction

import com.oscura.app.domain.pii.PiiMatch
import com.oscura.app.domain.pii.PiiType
import org.junit.Assert.assertEquals
import org.junit.Test

class RedactorTest {

    @Test
    fun `matched ranges are overwritten with blocks, the rest untouched`() {
        val text = "Cliente: Mario Rossi, tel 333"
        val redacted = Redactor.redact(text, listOf(PiiMatch(9, 20, PiiType.NAME)))
        assertEquals("Cliente: ███████████, tel 333", redacted)
    }

    @Test
    fun `out-of-range matches are clamped, empty input passes through`() {
        assertEquals("███", Redactor.redact("abc", listOf(PiiMatch(0, 99, PiiType.CUSTOM))))
        assertEquals("abc", Redactor.redact("abc", emptyList()))
    }

    @Test
    fun `overlapping matches redact the union`() {
        val redacted = Redactor.redact(
            "0123456789",
            listOf(PiiMatch(0, 4, PiiType.NAME), PiiMatch(2, 7, PiiType.CUSTOM)),
        )
        assertEquals("███████789", redacted)
    }
}
