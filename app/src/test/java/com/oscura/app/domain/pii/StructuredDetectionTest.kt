package com.oscura.app.domain.pii

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredDetectionTest {

    private val detector = TestLexicons.detector()

    private fun find(text: String, vararg types: PiiType): List<Pair<String, PiiType>> =
        detector.detect(text, types.toSet()).map { text.substring(it.start, it.end) to it.type }

    // ---- Contacts ---------------------------------------------------------------

    @Test
    fun `emails are found in prose`() {
        assertEquals(
            listOf("mario.rossi@example.com" to PiiType.EMAIL),
            find("Scrivere a mario.rossi@example.com entro oggi.", PiiType.EMAIL),
        )
    }

    @Test
    fun `phones with prefix, mobile shape or label`() {
        assertEquals(
            listOf("+39 347 123 4567" to PiiType.PHONE),
            find("Reperibile al +39 347 123 4567 dalle 9.", PiiType.PHONE),
        )
        assertEquals(
            listOf("06 6982 1234" to PiiType.PHONE),
            find("Centralino: 06 6982 1234", PiiType.PHONE),
        )
        assertEquals(emptyList<Pair<String, PiiType>>(), find("Prot. n. 2024/123456", PiiType.PHONE))
        assertEquals(emptyList<Pair<String, PiiType>>(), find("scadenza 12/03/2025", PiiType.PHONE))
    }

    // ---- Financial ------------------------------------------------------------------

    @Test
    fun `iban compact and grouped, cards with separators`() {
        assertEquals(
            listOf("IT60X0542811101000000123456" to PiiType.FINANCIAL),
            find("Bonifico su IT60X0542811101000000123456 come da fattura.", PiiType.FINANCIAL),
        )
        assertEquals(
            listOf("IT60 X054 2811 1010 0000 0123 456" to PiiType.FINANCIAL),
            find("IBAN: IT60 X054 2811 1010 0000 0123 456", PiiType.FINANCIAL),
        )
        assertEquals(
            listOf("4111 1111 1111 1111" to PiiType.FINANCIAL),
            find("Carta n. 4111 1111 1111 1111 in scadenza.", PiiType.FINANCIAL),
        )
    }

    @Test
    fun `labelled bic is redacted, invalid iban is not`() {
        assertEquals(
            listOf("BPMOIT22XXX" to PiiType.FINANCIAL),
            find("BIC: BPMOIT22XXX", PiiType.FINANCIAL),
        )
        assertEquals(
            emptyList<Pair<String, PiiType>>(),
            find("codice IT60X0542811101000000123457 non valido", PiiType.FINANCIAL),
        )
    }

    // ---- Fiscal codes ------------------------------------------------------------------

    @Test
    fun `codice fiscale compact, spaced and OCR-damaged`() {
        assertEquals(
            listOf("RSSMRA80A01H501U" to PiiType.FISCAL_CODE),
            find("CF RSSMRA80A01H501U del dichiarante", PiiType.FISCAL_CODE),
        )
        assertEquals(
            listOf("RSSMRA 80A01 H501U" to PiiType.FISCAL_CODE),
            find("codice fiscale RSSMRA 80A01 H501U", PiiType.FISCAL_CODE),
        )
        // '0' letto come 'O' dall'OCR: riparato e confermato dal checksum.
        assertEquals(
            listOf("RSSMRA8OA01H501U" to PiiType.FISCAL_CODE),
            find("CF RSSMRA8OA01H501U (scansione)", PiiType.FISCAL_CODE),
        )
    }

    @Test
    fun `partita iva by checksum, random elevens rejected`() {
        assertEquals(
            listOf("01114601006" to PiiType.FISCAL_CODE),
            find("P.IVA 01114601006 — pagamento a 30gg", PiiType.FISCAL_CODE),
        )
        assertEquals(
            emptyList<Pair<String, PiiType>>(),
            find("ordine 01114601007 confermato", PiiType.FISCAL_CODE),
        )
    }

    // ---- Documents -----------------------------------------------------------------------

    @Test
    fun `identity documents, plates and health card`() {
        assertEquals(
            listOf("CA12345AB" to PiiType.DOCUMENT),
            find("CIE n. CA12345AB rilasciata dal Comune", PiiType.DOCUMENT),
        )
        assertEquals(
            listOf("AB 123 CD" to PiiType.DOCUMENT),
            find("veicolo targato AB 123 CD", PiiType.DOCUMENT),
        )
        assertEquals(
            listOf("80380001000000000008" to PiiType.DOCUMENT),
            find("tessera 80380001000000000008 valida", PiiType.DOCUMENT),
        )
    }

    @Test
    fun `labelled document numbers need a digit`() {
        assertEquals(
            listOf("X123456Y" to PiiType.DOCUMENT),
            find("Documento n. X123456Y esibito", PiiType.DOCUMENT),
        )
        assertEquals(
            emptyList<Pair<String, PiiType>>(),
            find("il documento ALLEGATO alla pratica", PiiType.DOCUMENT),
        )
    }

    // ---- Birth data --------------------------------------------------------------------------

    @Test
    fun `birth dates from context, place from the same sentence`() {
        val text = "nato a Napoli il 12/03/1980, residente altrove"
        val matches = detector.detect(text, setOf(PiiType.BIRTHDATE, PiiType.ADDRESS))
        val found = matches.map { text.substring(it.start, it.end) to it.type }
        assertTrue(found.contains("12/03/1980" to PiiType.BIRTHDATE))
        assertTrue(found.contains("Napoli" to PiiType.ADDRESS))
    }

    @Test
    fun `birth dates from labels, spelled-out months included`() {
        assertEquals(
            listOf("3 aprile 1975" to PiiType.BIRTHDATE),
            find("Data di nascita: 3 aprile 1975", PiiType.BIRTHDATE),
        )
    }

    @Test
    fun `ordinary dates without birth context stay`() {
        assertEquals(
            emptyList<Pair<String, PiiType>>(),
            find("la riunione del 12/03/2024 è confermata", PiiType.BIRTHDATE),
        )
    }

    // ---- Engine behaviour ----------------------------------------------------------------------

    @Test
    fun `disabled categories are not detected`() {
        val text = "Mario Rossi, CF RSSMRA80A01H501U"
        assertEquals(
            listOf("RSSMRA80A01H501U" to PiiType.FISCAL_CODE),
            find(text, PiiType.FISCAL_CODE),
        )
    }

    @Test
    fun `custom terms always apply, case and accent insensitive`() {
        val detector = TestLexicons.detector(customTerms = listOf("Niccolò", "Acme S.r.l."))
        val text = "Fornitore: ACME s.r.l., referente niccolo."
        val found = detector.detect(text, emptySet()).map { text.substring(it.start, it.end) to it.type }
        assertEquals(
            listOf("ACME s.r.l." to PiiType.CUSTOM, "niccolo" to PiiType.CUSTOM),
            found,
        )
    }

    @Test
    fun `overlapping detections merge without losing coverage`() {
        val detector = TestLexicons.detector(customTerms = listOf("mario"))
        val text = "Firmato: Mario Rossi"
        val matches = detector.detect(text, setOf(PiiType.NAME))
        assertEquals(1, matches.size)
        assertEquals("Mario Rossi", text.substring(matches[0].start, matches[0].end))
        assertEquals(PiiType.CUSTOM, matches[0].type)
    }
}
