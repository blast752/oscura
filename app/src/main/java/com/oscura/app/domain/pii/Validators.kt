package com.oscura.app.domain.pii

/**
 * Checksum validators that turn loose pattern candidates into confirmed PII.
 *
 * Pattern matching alone over-triggers (any 16 alphanumerics looks like a fiscal
 * code, any 11 digits like a VAT number); validating the checksum removes virtually
 * all false positives, which keeps redaction both accurate and trustworthy.
 */
object Validators {

    // ---- IBAN (ISO 13616 / ISO 7064 MOD-97-10) -------------------------------

    /**
     * Validates an IBAN by the MOD-97 algorithm. Spaces are ignored, so both the
     * compact and the grouped human-readable forms validate identically.
     */
    fun isValidIban(candidate: String): Boolean {
        val iban = candidate.filterNot { it.isWhitespace() }.uppercase()
        if (iban.length !in 15..34) return false
        if (!iban[0].isLetter() || !iban[1].isLetter()) return false
        if (!iban[2].isDigit() || !iban[3].isDigit()) return false
        if (iban.any { it !in '0'..'9' && it !in 'A'..'Z' }) return false

        // Move the first four characters to the end, then reduce mod 97 digit by
        // digit (letters expand to two digits: A=10 … Z=35) to avoid big integers.
        val rearranged = iban.substring(4) + iban.substring(0, 4)
        var remainder = 0
        for (ch in rearranged) {
            val value = if (ch.isDigit()) ch - '0' else ch - 'A' + 10
            remainder = if (value >= 10) (remainder * 100 + value) % 97
            else (remainder * 10 + value) % 97
        }
        return remainder == 1
    }

    // ---- Luhn (payment cards, tessera sanitaria) ------------------------------

    /** ISO/IEC 7812 Luhn check over a digits-only string. */
    fun isLuhnValid(digits: String): Boolean {
        if (digits.length < 2 || digits.any { !it.isDigit() }) return false
        var sum = 0
        var double = false
        for (i in digits.length - 1 downTo 0) {
            var d = digits[i] - '0'
            if (double) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            double = !double
        }
        return sum % 10 == 0
    }

    /** Issuer prefixes of the card networks in circulation in Italy/Europe. */
    private val CARD_IIN = Regex(
        "^(?:4\\d*|5[1-5]\\d*|2[2-7]\\d*|3[47]\\d*|3[689]\\d*|30[0-5]\\d*|6(?:011|5\\d{2}|4[4-9]\\d)\\d*|35\\d*|62\\d*|56\\d*|58\\d*)$",
    )

    /** A payment card number: plausible length, known network prefix, Luhn-valid. */
    fun isValidPaymentCard(candidate: String): Boolean {
        val digits = candidate.filter { it.isDigit() }
        if (digits.length !in 13..19) return false
        if (candidate.any { !it.isDigit() && it != ' ' && it != '-' }) return false
        return CARD_IIN.matches(digits) && isLuhnValid(digits)
    }

    /** Italian tessera sanitaria identifier: 20 digits, national prefix, Luhn-valid. */
    fun isValidTesseraSanitaria(candidate: String): Boolean =
        candidate.length == 20 && candidate.startsWith("80380") && isLuhnValid(candidate)

    // ---- Partita IVA -----------------------------------------------------------

    /**
     * Validates an 11-digit Partita IVA: office code in the issued range and the
     * final control digit per the official odd/even algorithm.
     */
    fun isValidPartitaIva(candidate: String): Boolean {
        if (candidate.length != 11 || candidate.any { !it.isDigit() }) return false
        val office = candidate.substring(7, 10).toInt()
        if (office !in 1..121 && office != 888 && office != 999) return false

        var sum = 0
        for (i in 0 until 10) {
            val d = candidate[i] - '0'
            sum += if (i % 2 == 0) d else (d * 2).let { if (it > 9) it - 9 else it }
        }
        return (10 - sum % 10) % 10 == candidate[10] - '0'
    }

    // ---- Italian Codice Fiscale (16-char personal form) ----------------------

    private val CF_STRUCTURE =
        Regex("^[A-Z]{6}[0-9LMNPQRSTUV]{2}[A-Z][0-9LMNPQRSTUV]{2}[A-Z][0-9LMNPQRSTUV]{3}[A-Z]$")

    /** Conversion values for characters in odd positions (1-based: 1st, 3rd, …). */
    private val ODD = intArrayOf(
        // index by char: digits 0-9 then letters A-Z
        1, 0, 5, 7, 9, 13, 15, 17, 19, 21,                                 // 0-9
        1, 0, 5, 7, 9, 13, 15, 17, 19, 21, 2, 4, 18, 20, 11, 3, 6, 8, 12,  // A-S
        14, 16, 10, 22, 25, 24, 23,                                        // T-Z
    )

    /** Positions (0-based) that hold letters in a well-formed CF; the rest hold digits or omocodia letters. */
    private val CF_LETTER_POSITIONS = setOf(0, 1, 2, 3, 4, 5, 8, 11, 15)

    /** Letters legal in a CF digit slot (omocodia substitutions L=0 … V=9). */
    private const val CF_OMOCODIA = "LMNPQRSTUV"

    /** OCR confusions repaired in digit slots (letter shape → intended digit). */
    private val DIGIT_REPAIRS = mapOf('O' to '0', 'I' to '1', 'B' to '8', 'Z' to '2', 'G' to '6', 'D' to '0', 'J' to '1')

    /** OCR confusions repaired in letter slots (digit shape → intended letter). */
    private val LETTER_REPAIRS = mapOf('0' to 'O', '1' to 'I', '5' to 'S', '8' to 'B', '2' to 'Z', '6' to 'G', '4' to 'A')

    /**
     * Validates the check character of a 16-character personal Codice Fiscale.
     * Characters in even positions contribute their natural value (digit, or A=0…Z=25);
     * odd positions use the official [ODD] table. The sum mod 26 yields the control letter.
     */
    fun isValidCodiceFiscale(candidate: String): Boolean {
        val cf = candidate.filterNot { it == ' ' }.uppercase()
        if (!CF_STRUCTURE.matches(cf)) return false

        var sum = 0
        for (i in 0 until 15) {
            val c = cf[i]
            val index = if (c.isDigit()) c - '0' else c - 'A' + 10
            sum += if (i % 2 == 0) ODD[index] else if (c.isDigit()) c - '0' else c - 'A'
        }
        return 'A' + (sum % 26) == cf[15]
    }

    /**
     * Accepts a 16-char token whose few structurally impossible characters are classic
     * OCR confusions (0↔O, 1↔I, 8↔B…). Each such character is forced to the only shape
     * legal in its slot; the candidate passes only if the repaired code checksums.
     *
     * At most [maxRepairs] substitutions are attempted, and only structure-driven ones,
     * so arbitrary 16-char tokens cannot drift into an accidental match.
     */
    fun isRepairableCodiceFiscale(candidate: String, maxRepairs: Int = 3): Boolean {
        val cf = candidate.uppercase()
        if (cf.length != 16) return false

        val repaired = CharArray(16)
        var repairs = 0
        for (i in 0 until 16) {
            val c = cf[i]
            val expectsLetter = i in CF_LETTER_POSITIONS
            val legal = if (expectsLetter) c in 'A'..'Z' else c.isDigit() || c in CF_OMOCODIA
            if (legal) {
                repaired[i] = c
                continue
            }
            val fix = (if (expectsLetter) LETTER_REPAIRS[c] else DIGIT_REPAIRS[c]) ?: return false
            repaired[i] = fix
            if (++repairs > maxRepairs) return false
        }
        return repairs > 0 && isValidCodiceFiscale(String(repaired))
    }

    // ---- Phone plausibility --------------------------------------------------

    /**
     * Confirms a phone candidate found at [start] in [text]. Requires a real phone
     * signal — an international prefix, an Italian leading 0/3, or a telephone label
     * right before the number — and rejects calendar dates. This keeps protocol and
     * invoice numbers ("Prot. n. 2024/123456") out of the redaction.
     */
    fun isPlausiblePhone(candidate: String, text: CharSequence, start: Int): Boolean {
        val trimmed = candidate.trim()
        if (Patterns.DATE_ONLY.matches(trimmed)) return false
        val digits = trimmed.filter { it.isDigit() }

        if (trimmed.startsWith("+") || digits.startsWith("00")) return digits.length in 9..15
        if (digits.startsWith("0")) return digits.length in 8..11
        // Mobiles are 9–10 digits; anything else starting with 3 (compact dates like
        // "30012024", codes) is not a phone number.
        if (digits.startsWith("3")) return digits.length in 9..10

        val labelWindow = text.subSequence((start - 14).coerceAtLeast(0), start)
        return digits.length in 6..15 && Patterns.PHONE_LABEL_BEFORE.containsMatchIn(labelWindow)
    }
}
