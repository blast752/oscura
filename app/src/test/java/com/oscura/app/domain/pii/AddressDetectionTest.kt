package com.oscura.app.domain.pii

import org.junit.Assert.assertEquals
import org.junit.Test

class AddressDetectionTest {

    private val detector = TestLexicons.detector()
    private val addresses = setOf(PiiType.ADDRESS)

    private fun find(text: String): List<String> =
        detector.detect(text, addresses).map { text.substring(it.start, it.end) }

    // ---- Streets --------------------------------------------------------------

    @Test
    fun `street with capitalised name and civic number`() {
        assertEquals(listOf("Via Giuseppe Verdi 12"), find("Spedire in Via Giuseppe Verdi 12 entro sera."))
        assertEquals(listOf("P.zza Garibaldi n. 3/B"), find("Ci vediamo in P.zza Garibaldi n. 3/B alle otto."))
    }

    @Test
    fun `street without civic number still counts when capitalised`() {
        assertEquals(listOf("Viale delle Nazioni"), find("Il negozio di Viale delle Nazioni è chiuso."))
        assertEquals(listOf("Corso Vittorio Emanuele II 45"), find("Sede: Corso Vittorio Emanuele II 45"))
    }

    @Test
    fun `lowercase street needs the civic number as anchor`() {
        assertEquals(listOf("via roma 15"), find("abito in via roma 15 da anni"))
        assertEquals(emptyList<String>(), find("abito in via roma da anni"))
    }

    @Test
    fun `street names made of a date work`() {
        assertEquals(listOf("Via 4 Novembre 12"), find("Recapito: Via 4 Novembre 12"))
        assertEquals(listOf("Via XX Settembre 8"), find("Uffici in Via XX Settembre 8, secondo piano."))
    }

    @Test
    fun `figurative and service uses of via are not addresses`() {
        assertEquals(emptyList<String>(), find("per via della crisi economica"))
        assertEquals(emptyList<String>(), find("inviare via PEC entro trenta giorni"))
        assertEquals(emptyList<String>(), find("rimborso negato per via 2 ore di ritardo"))
    }

    // ---- CAP + town ---------------------------------------------------------------

    @Test
    fun `postal code with a known town, also multi-word`() {
        assertEquals(listOf("00184 Roma (RM)"), find("CAP 00184 Roma (RM) come da contratto"))
        assertEquals(
            listOf("20099 Sesto San Giovanni (MI)"),
            find("Stabilimento di 20099 Sesto San Giovanni (MI)."),
        )
    }

    @Test
    fun `postal code alone or with an unknown word stays`() {
        assertEquals(emptyList<String>(), find("il codice 12345 non è un CAP certo"))
        assertEquals(emptyList<String>(), find("12345 Zweibrücken non è in Italia"))
    }

    // ---- Personal context ------------------------------------------------------------

    @Test
    fun `residence and birthplace contexts confirm any capitalised place`() {
        assertEquals(listOf("Milano"), find("Il contraente, residente a Milano, accetta."))
        assertEquals(listOf("Kinshasa"), find("nato a Kinshasa e cresciuto altrove"))
        assertEquals(listOf("Fossano"), find("con sede legale in Fossano"))
    }

    @Test
    fun `bare town names in prose are geography, not PII`() {
        assertEquals(emptyList<String>(), find("Il volo per Milano parte da Napoli."))
    }
}
