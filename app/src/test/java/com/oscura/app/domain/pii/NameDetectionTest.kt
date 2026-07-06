package com.oscura.app.domain.pii

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameDetectionTest {

    private val detector = TestLexicons.detector()
    private val names = setOf(PiiType.NAME)

    private fun findNames(text: String): List<String> =
        detector.detect(text, names).map { text.substring(it.start, it.end) }

    // ---- Lexicon-confirmed sequences ---------------------------------------------

    @Test
    fun `safe first name confirms the whole sequence`() {
        assertEquals(listOf("Mario Rossi"), findNames("Contratto firmato da Mario Rossi ieri."))
        assertEquals(listOf("Michele Di Pietro"), findNames("Per Michele Di Pietro vale lo stesso."))
    }

    @Test
    fun `all-caps and surname-first orders are recognised`() {
        assertEquals(listOf("ROSSI MARIO"), findNames("Intestazione: ROSSI MARIO"))
        assertTrue(findNames("MARIO ROSSI, nato nel 1980").contains("MARIO ROSSI"))
    }

    @Test
    fun `ambiguous first plus surname confirm each other`() {
        assertEquals(listOf("Rosa Villa"), findNames("La pratica di Rosa Villa è pronta."))
    }

    @Test
    fun `safe surname alone and with unknown given names`() {
        assertEquals(listOf("Esposito"), findNames("Come da accordi con Esposito."))
        assertEquals(listOf("Yuki Esposito"), findNames("La dott.ssa riceve Yuki Esposito domani."))
    }

    @Test
    fun `strong particle opens a surname`() {
        assertEquals(listOf("Di Pietro"), findNames("La ditta Di Pietro ha sede qui."))
    }

    // ---- Precision guards ------------------------------------------------------------

    @Test
    fun `ambiguous tokens alone are not people`() {
        assertEquals(emptyList<String>(), findNames("Una Rosa rossa nel giardino."))
        assertEquals(emptyList<String>(), findNames("La Ferrari corre a Monza."))
        assertEquals(emptyList<String>(), findNames("Il capoluogo è Milano."))
    }

    @Test
    fun `known places are not people even when they contain a first name`() {
        // "Emilia" is a first name, but "Reggio Emilia" is a town.
        assertEquals(emptyList<String>(), findNames("Trasferito a Reggio Emilia nel 2020."))
    }

    @Test
    fun `institutions dedicated to a surname are not people`() {
        assertEquals(emptyList<String>(), findNames("Vertice a Palazzo Chigi stamattina."))
        assertEquals(emptyList<String>(), findNames("Ricoverato presso l'ospedale Esposito."))
    }

    @Test
    fun `sanctified prefixes are places`() {
        assertEquals(emptyList<String>(), findNames("La chiesa di Santa Chiara è chiusa."))
    }

    // ---- Context rules -----------------------------------------------------------------

    @Test
    fun `titles confirm any following sequence`() {
        assertEquals(listOf("Giulia Bianchi"), findNames("La Dott.ssa Giulia Bianchi visita oggi."))
        assertEquals(listOf("Mario Rossi"), findNames("il sig. Mario Rossi è atteso"))
        assertEquals(listOf("Kowalski"), findNames("Il Dott. Kowalski non risponde."))
    }

    @Test
    fun `labels confirm any following sequence`() {
        assertEquals(listOf("PAOLO ESPOSITO"), findNames("Cliente: PAOLO ESPOSITO"))
        assertEquals(listOf("Wisniewski Marek"), findNames("Intestatario - Wisniewski Marek"))
    }

    @Test
    fun `attention lines confirm the addressee`() {
        assertEquals(
            listOf("Anna Di Pietro"),
            findNames("Alla cortese attenzione di Anna Di Pietro"),
        )
    }

    // ---- Coreference propagation ----------------------------------------------------------

    @Test
    fun `a confirmed surname is redacted document-wide`() {
        val chunks = listOf(
            "Gent.mo Sig. Mario Rossi,",
            "come anticipato, Rossi ha già firmato.",
            "Cordiali saluti",
        )
        val matches = detector.detectAll(chunks, names)
        assertEquals(listOf("Mario Rossi"), matches[0].map { chunks[0].substring(it.start, it.end) })
        assertEquals(listOf("Rossi"), matches[1].map { chunks[1].substring(it.start, it.end) })
        assertEquals(emptyList<PiiMatch>(), matches[2])
    }

    @Test
    fun `ambiguous tokens propagate only to capitalised occurrences`() {
        val chunks = listOf(
            "Cliente: Rosa Villa",
            "la villa al mare ha i muri rosa",     // ordinary words: keep
            "ROSA VILLA ha accettato",             // header: redact
        )
        val matches = detector.detectAll(chunks, names)
        assertEquals(emptyList<PiiMatch>(), matches[1])
        assertTrue(matches[2].isNotEmpty())
    }

    @Test
    fun `unambiguous confirmed names propagate to lowercase too`() {
        val chunks = listOf(
            "Contraente: Paolo Esposito",
            "inviare copia a paolo esposito al più presto",
        )
        val matches = detector.detectAll(chunks, names)
        assertEquals(2, matches[1].size)
    }
}
