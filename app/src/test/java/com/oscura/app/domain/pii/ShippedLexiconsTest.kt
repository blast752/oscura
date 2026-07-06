package com.oscura.app.domain.pii

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Smoke tests against the lexicons actually shipped in `assets/lexicons/` — format,
 * size floor, and end-to-end behaviour on realistic text. Contributors updating the
 * data packs get an immediate signal if a regeneration went wrong.
 */
class ShippedLexiconsTest {

    private val lexicons: Lexicons by lazy {
        val assets = sequenceOf("src/main/assets", "app/src/main/assets")
            .map(::File)
            .firstOrNull { it.isDirectory }
            ?: error("assets directory not found from ${File(".").absolutePath}")

        fun read(name: String) =
            File(assets, "lexicons/$name.txt").useLines(Charsets.UTF_8) { Lexicon.of(it) }

        Lexicons(read("first_names"), read("surnames"), read("places"), read("ambiguous"))
    }

    @Test
    fun `packs are populated far beyond the legacy lists`() {
        assertTrue("first names: ${lexicons.firstNames.size}", lexicons.firstNames.size > 8_000)
        assertTrue("surnames: ${lexicons.surnames.size}", lexicons.surnames.size > 30_000)
        assertTrue("places: ${lexicons.places.size}", lexicons.places.size > 8_000)
        assertTrue("ambiguous: ${lexicons.ambiguous.size}", lexicons.ambiguous.size > 3_000)
    }

    @Test
    fun `key ambiguity decisions hold in the shipped data`() {
        assertTrue(lexicons.firstNames.contains("Paolo"))
        assertTrue(lexicons.surnames.contains("Esposito"))
        assertFalse(lexicons.ambiguous.contains("esposito"))
        // Brands, common words and cities never trigger alone.
        for (term in listOf("ferrari", "rosa", "franco", "milano", "villa")) {
            assertTrue(term, lexicons.ambiguous.contains(term))
        }
        // Multi-word toponyms, including the colloquial particle-free variants.
        assertTrue(lexicons.places.containsPhrase("Reggio Emilia"))
        assertTrue(lexicons.places.containsPhrase("Reggio nell'Emilia"))
    }

    @Test
    fun `a realistic letter is redacted correctly with shipped data`() {
        val detector = PiiDetector(lexicons)
        val letter = """
            Spett.le Studio Legale,
            con la presente il sottoscritto Michele Di Pietro, nato a Fossano il 12/03/1980,
            residente in Via Marconi 12, 12045 Fossano (CN), C.F. RSSMRA80A01H501U,
            chiede il rimborso sull'IBAN IT60X0542811101000000123456.
            Per contatti: michele.dipietro@example.com, cell. 347 1234567.
            La Ferrari parcheggiata in piazza non è coinvolta.
            Cordialmente, Di Pietro
        """.trimIndent()

        val matches = detector.detect(letter, PiiType.selectable.toSet())
        val redacted = com.oscura.app.domain.redaction.Redactor.redact(letter, matches)

        for (leak in listOf(
            "Michele", "Pietro", "Fossano", "12/03/1980", "Marconi", "12045",
            "RSSMRA80A01H501U", "IT60X0542811101000000123456",
            "michele.dipietro@example.com", "347 1234567",
        )) {
            assertFalse("should be redacted: $leak", leak in redacted)
        }
        // Geography and brands in plain prose survive.
        assertTrue("Ferrari" in redacted)
        assertTrue("piazza non è coinvolta" in redacted)
        assertTrue("rimborso" in redacted)
    }

    @Test
    fun `lexicon lookups are accent and case insensitive`() {
        assertEquals(true, lexicons.firstNames.contains("NICCOLÒ"))
        assertEquals(true, lexicons.firstNames.contains("niccolo"))
    }
}
