package com.oscura.app.domain.pii

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidatorsTest {

    // ---- IBAN ------------------------------------------------------------------

    @Test
    fun `valid Italian IBAN passes, compact and grouped`() {
        assertTrue(Validators.isValidIban("IT60X0542811101000000123456"))
        assertTrue(Validators.isValidIban("IT60 X054 2811 1010 0000 0123 456"))
        assertTrue(Validators.isValidIban("it60x0542811101000000123456"))
    }

    @Test
    fun `IBAN with wrong check digits fails`() {
        assertFalse(Validators.isValidIban("IT60X0542811101000000123457"))
        assertFalse(Validators.isValidIban("IT61X0542811101000000123456"))
        assertFalse(Validators.isValidIban("XX00TOOSHORT"))
    }

    // ---- Luhn / payment cards ---------------------------------------------------

    @Test
    fun `known network test numbers are Luhn and IIN valid`() {
        assertTrue(Validators.isValidPaymentCard("4111111111111111"))       // Visa
        assertTrue(Validators.isValidPaymentCard("5555 5555 5555 4444"))    // Mastercard
        assertTrue(Validators.isValidPaymentCard("378282246310005"))        // Amex
    }

    @Test
    fun `Luhn failures and unknown prefixes are rejected`() {
        assertFalse(Validators.isValidPaymentCard("4111111111111112"))
        assertFalse(Validators.isValidPaymentCard("1234567812345670"))      // Luhn ok, prefix no
        assertFalse(Validators.isValidPaymentCard("41111111"))              // too short
    }

    // ---- Tessera sanitaria --------------------------------------------------------

    @Test
    fun `tessera sanitaria needs national prefix, length and Luhn`() {
        assertTrue(Validators.isValidTesseraSanitaria("80380001000000000008"))
        assertFalse(Validators.isValidTesseraSanitaria("80380001000000000000"))
        assertFalse(Validators.isValidTesseraSanitaria("12380001000000000008"))
        assertFalse(Validators.isValidTesseraSanitaria("8038000100000000008"))
    }

    // ---- Partita IVA ---------------------------------------------------------------

    @Test
    fun `partita IVA checksum and office range`() {
        assertTrue(Validators.isValidPartitaIva("01114601006"))
        assertFalse(Validators.isValidPartitaIva("01114601007"))    // wrong check digit
        assertFalse(Validators.isValidPartitaIva("01114600008"))    // office 000 never issued
        assertFalse(Validators.isValidPartitaIva("0111460100"))     // 10 digits
    }

    // ---- Codice fiscale --------------------------------------------------------------

    @Test
    fun `valid codice fiscale passes, case-insensitive and spaced`() {
        assertTrue(Validators.isValidCodiceFiscale("RSSMRA80A01H501U"))
        assertTrue(Validators.isValidCodiceFiscale("rssmra80a01h501u"))
        assertTrue(Validators.isValidCodiceFiscale("RSSMRA 80A01 H501U"))
    }

    @Test
    fun `codice fiscale with wrong check char fails`() {
        assertFalse(Validators.isValidCodiceFiscale("RSSMRA80A01H501X"))
        assertFalse(Validators.isValidCodiceFiscale("AAAAAA00A00A000A"))
    }

    @Test
    fun `OCR-damaged codice fiscale is repaired via confusable substitution`() {
        // '0' read as 'O' in a digit slot, '1' read as 'I'.
        assertTrue(Validators.isRepairableCodiceFiscale("RSSMRA8OA01H501U"))
        assertTrue(Validators.isRepairableCodiceFiscale("RSSMRA80A0IH501U"))
        // '5' read as digit in a letter slot ('S' expected): H501U → H501U corrupted head.
        assertTrue(Validators.isRepairableCodiceFiscale("R55MRA80A01H501U"))
    }

    @Test
    fun `repair refuses clean candidates, unknown shapes and too many fixes`() {
        // Structurally legal (no repairs needed): the strict validator owns it.
        assertFalse(Validators.isRepairableCodiceFiscale("RSSMRA80A01H501U"))
        // A random alphanumeric id must not be coerced into a fiscal code.
        assertFalse(Validators.isRepairableCodiceFiscale("A1B2C3D4E5F6G7H8"))
        assertFalse(Validators.isRepairableCodiceFiscale("0000000000000000"))
    }

    // ---- Phone plausibility -----------------------------------------------------------

    @Test
    fun `phones with Italian or international shape pass`() {
        assertTrue(phone("+39 347 123 4567"))
        assertTrue(phone("347 1234567"))
        assertTrue(phone("06 6982 1234"))
        assertTrue(phone("0039 347 1234567"))
    }

    @Test
    fun `dates, protocol numbers and unlabelled foreign digits fail`() {
        assertFalse(phone("12/03/1980"))
        assertFalse(phone("2024/123456"))
        assertFalse(phone("123456789012345678"))
    }

    @Test
    fun `mobile shapes are exactly nine or ten digits`() {
        assertTrue(phone("333 123456"))      // 9: old-style mobile
        assertTrue(phone("347 1234567"))     // 10: current mobiles
        assertFalse(phone("30012024"))       // 8: a compact date, not a phone
        assertFalse(phone("34712345678"))    // 11: no Italian mobile is this long
    }

    @Test
    fun `a telephone label rescues shapes without an Italian prefix`() {
        val text = "Tel. 555 1234"
        assertTrue(Validators.isPlausiblePhone("555 1234", text, text.indexOf("555")))
        val protocol = "Prot. 555 1234"
        assertFalse(Validators.isPlausiblePhone("555 1234", protocol, protocol.indexOf("555")))
    }

    private fun phone(candidate: String): Boolean =
        Validators.isPlausiblePhone(candidate, candidate, 0)
}
