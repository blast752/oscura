package com.oscura.app.domain.pii

/**
 * Every regular expression used for detection, defined exactly once.
 *
 * Structured patterns are intentionally permissive; the corresponding [Validators]
 * check confirms each candidate, so loose patterns never cause false redactions.
 * Contextual patterns (labels, titles, street prefixes) carry their own precision.
 */
object Patterns {

    // ---- Shared building blocks ----------------------------------------------

    /** Capitalised word, incl. accented letters and internal apostrophes (D'Angelo). */
    private const val WORD = "[A-ZÀ-ÖØ-Þ][A-Za-zÀ-ÖØ-Þà-öø-ÿ'’]+"

    /** Surname particles that join multi-word names, matched case-insensitively. */
    private const val PARTICLE =
        "(?i:di|de['’]?|del|dei|degli|della|delle|dello|da|dal|dalla|dalle|dallo|" +
            "la|lo|le|li|lu|san|santa|sant['’]|van|von|der|mac|mc)"

    /**
     * A person-name sequence: a capitalised word followed by up to four more, each
     * optionally introduced by a particle ("Michele Di Pietro", "Anna Maria De Luca").
     */
    private const val NAME_BODY = "$WORD(?:\\s+(?:$PARTICLE\\s+)?$WORD){0,4}"

    private const val NAME_SEQUENCE = "($NAME_BODY)"

    /** A date in numeric or spelled-out Italian form. */
    private const val DATE_BODY =
        """(?:\d{1,2}[./\-]\d{1,2}[./\-]\d{2,4}|\d{1,2}°?\s+(?:gennaio|febbraio|marzo|aprile|""" +
            """maggio|giugno|luglio|agosto|settembre|ottobre|novembre|dicembre)\s+\d{4})"""

    // ---- Contacts -------------------------------------------------------------

    val EMAIL = Regex("""(?<![A-Za-z0-9._%+\-])[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")

    /** Phone-shaped digit run with optional country prefix. Plausibility checked after. */
    val PHONE = Regex("""(?<![\w+])(?:(?:\+|00)\d{1,3}[ .\-/]?)?(?:\d[ .\-/]?){5,13}\d(?![\w])""")

    /** A telephone label just before a candidate ("Tel.", "Cell:", "Fax") — recall booster. */
    val PHONE_LABEL_BEFORE = Regex("""(?i)(?:tel|cell?|mob|fax|telefono|cellulare|whatsapp|contatto)\W{0,3}$""")

    /** A calendar date, excluded from phone matches. */
    val DATE_ONLY = Regex("""^\d{1,2}[./\-]\d{1,2}[./\-]\d{2,4}$|^\d{4}[./\-]\d{1,2}[./\-]\d{1,2}$""")

    // ---- Financial --------------------------------------------------------------

    /** Compact or 4-grouped IBAN. Confirmed via MOD-97 before redaction. */
    val IBAN = Regex("""(?<![A-Za-z0-9])[A-Za-z]{2}[0-9]{2}(?:[ ]?[A-Za-z0-9]{4}){2,7}(?:[ ]?[A-Za-z0-9]{1,3})?""")

    /** Payment card: 13–19 digits, optionally space/dash-grouped. Luhn + IIN validated. */
    val PAYMENT_CARD = Regex("""(?<![A-Za-z0-9])(?:\d[ \-]?){12,18}\d(?![A-Za-z0-9])""")

    /** A labelled BIC/SWIFT code; the captured group is redacted. */
    val BIC_LABELLED = Regex("""(?i)\b(?:bic|swift)\s*[:\-]?\s*([A-Za-z]{6}[A-Za-z0-9]{2}(?:[A-Za-z0-9]{3})?)(?![A-Za-z0-9])""")

    // ---- Fiscal codes -----------------------------------------------------------

    /**
     * 16-char personal Codice Fiscale (incl. omocodia letters), tolerating single spaces
     * between its structural groups as printed on cards. Check char validated.
     */
    val FISCAL_CODE = Regex(
        """(?<![A-Za-z0-9])[A-Za-z]{6} ?[0-9LMNPQRSTUVlmnpqrstuv]{2} ?[A-Za-z] ?""" +
            """[0-9LMNPQRSTUVlmnpqrstuv]{2} ?[A-Za-z] ?[0-9LMNPQRSTUVlmnpqrstuv]{3} ?[A-Za-z](?![A-Za-z0-9])""",
    )

    /**
     * Any 16-char alphanumeric token: the candidate pool for OCR-damaged fiscal codes,
     * accepted only when [Validators.isRepairableCodiceFiscale] confirms them.
     */
    val FISCAL_CODE_LOOSE = Regex("""(?<![A-Za-z0-9])[A-Za-z0-9]{16}(?![A-Za-z0-9])""")

    /** Partita IVA: 11 digits. Checksum + office-code validated. */
    val PARTITA_IVA = Regex("""(?<!\d)\d{11}(?!\d)""")

    // ---- Identity documents -------------------------------------------------------

    /** Italian passport (also the old paper ID serial): 2 letters + 7 digits. */
    val PASSPORT = Regex("""(?<![A-Za-z0-9])[A-Za-z]{2}[0-9]{7}(?![A-Za-z0-9])""")

    /** Electronic ID card (CIE): 2 letters + 5 digits + 2 letters. */
    val CIE = Regex("""(?<![A-Za-z0-9])[A-Za-z]{2}[0-9]{5}[A-Za-z]{2}(?![A-Za-z0-9])""")

    /** Driving licence: 2 letters + 7 digits + 1 letter. */
    val PATENTE = Regex("""(?<![A-Za-z0-9])[A-Za-z]{2}[0-9]{7}[A-Za-z](?![A-Za-z0-9])""")

    /** Vehicle plate (1994 format). Italian plates never use I, O, Q or U. */
    val TARGA = Regex("""(?<![A-Za-z0-9])[ABCDEFGHJ-NPR-TV-Z]{2} ?\d{3} ?[ABCDEFGHJ-NPR-TV-Z]{2}(?![A-Za-z0-9])""")

    /** Tessera sanitaria identifier: 20 digits. Prefix + Luhn validated. */
    val TESSERA_SANITARIA = Regex("""(?<!\d)\d{20}(?!\d)""")

    /**
     * Labelled document number — the captured group (the code itself) is redacted.
     * Only the label is case-insensitive: an unscoped option would let the upper-case
     * capture class swallow following lower-case words.
     */
    val DOCUMENT_LABELLED = Regex(
        """\b(?i:carta\s+d['’]identit[àa](?:\s+elettronica)?|carta\s+identit[àa]|passaporto|""" +
            """patente(?:\s+di\s+guida)?|tessera\s+sanitaria|permesso\s+di\s+soggiorno|""" +
            """matricola|documento)\s*(?i:n[°º.]?|nr\.?|numero)?\s*[:\-]?\s*([A-Z0-9][A-Z0-9\-/ ]{3,14}[A-Z0-9])""",
    )

    // ---- Birth data ----------------------------------------------------------------

    /** "nato/a … il <data>" — the captured date is the person's birth date. */
    val BIRTHDATE_AFTER_NATO = Regex(
        """(?i)\bnat[oa]\b[^.;\n]{0,60}?\b(?:il|in\s+data)\s+($DATE_BODY)""",
    )

    /** "data di nascita: <data>" and close variants. */
    val BIRTHDATE_LABELLED = Regex(
        """(?i)\b(?:data\s+(?:e\s+luogo\s+)?di\s+nascita|nascita)\s*[:\-]\s*($DATE_BODY)""",
    )

    // ---- Addresses ------------------------------------------------------------------

    private const val STREET_KIND =
        "(?:via|viale|v\\.le|piazza|piazzale|p\\.zza|p\\.le|p\\.za|corso|c\\.so|largo|l\\.go|" +
            "vicolo|vico|strada|str\\.|localit[àa]|loc\\.|contrada|c\\.da|frazione|fraz\\.|" +
            "borgo|b\\.go|salita|discesa|riviera|lungomare|lungarno|traversa|trav\\.|" +
            "circonvallazione|galleria|rotonda|piazzetta|calle|campo|campiello|fondamenta|sestiere)"

    /** Words that follow "via" in ordinary prose, never in an address. */
    private const val STREET_STOP = "(?!(?i:email|e-mail|mail|pec|fax|posta|web|internet|telematica|breve|aerea)\\b)"

    /** A street-name token: a capitalised word or a roman numeral. */
    private const val STREET_TOKEN = "(?:$WORD|[IVXL]{1,6})"

    /**
     * The name after the street kind: optional leading particles ("Viale delle Nazioni")
     * or number ("Via 4 Novembre"), then at least one capitalised word or roman numeral —
     * a bare number is never a street name on its own ("via 2 ore di attesa" stays).
     */
    private const val STREET_NAME_CAP =
        "(?:$PARTICLE\\s+){0,2}(?:\\d{1,3}[°ª]?\\s+)?$STREET_TOKEN" +
            "(?:\\s+(?:$PARTICLE\\s+)?(?:$STREET_TOKEN|\\d{1,3}[°ª]?)){0,4}"

    /** Civic number, with optional "n." style prefixes and bis/ter or letter suffixes. */
    private const val CIVIC =
        "(?:\\s*,?\\s*(?:n(?:r)?\\.?\\s*°?\\s*|n[°º]\\s*|numero\\s+|civico\\s+)?" +
            "\\d{1,4}(?:\\s*/\\s*[A-Za-z0-9]{1,3}|-?[A-Za-z]\\b)?(?:\\s+(?:bis|ter|quater))?)"

    /** Street with a capitalised name; the civic number is optional ("Via Roma"). */
    val STREET = Regex("""(?i:\b$STREET_KIND)\s+$STREET_STOP$STREET_NAME_CAP(?i:$CIVIC)?""")

    /** Lower-case street tolerated only when the civic number pins it ("via roma 15"). */
    val STREET_LOWERCASE = Regex(
        """(?i)\b$STREET_KIND\s+$STREET_STOP[a-zà-ÿ'’]+(?:\s+[a-zà-ÿ'’]+){0,4}$CIVIC""",
    )

    /** A five-digit CAP; the following town is confirmed against the places lexicon. */
    val CAP = Regex("""(?<!\d)\d{5}(?!\d)""")

    /** The capitalised run right after a CAP — the town-name candidate. */
    val PLACE_AFTER_CAP = Regex("""^[ \t,–\-]{1,3}($NAME_BODY)""")

    /**
     * A personal/legal context that ties the following place to a person. The context
     * words are case-insensitive, but the captured place must be capitalised — an
     * unscoped `(?i)` would turn any lowercase phrase into a false positive.
     */
    val PLACE_CONTEXT = Regex(
        """\b(?i:residente|domiciliat[oa]|dimorante|nat[oa]|con\s+sede(?:\s+legale|\s+operativa)?)\s+(?i:a|in|presso)\s+$NAME_SEQUENCE""",
    )

    /** A province abbreviation right after a town: " (RM)" or " RM". */
    val PROVINCE_SUFFIX = Regex("""^\s*(?:\(\s*[A-Z]{2}\s*\)|[A-Z]{2}\b)""")

    // ---- Person names ------------------------------------------------------------------

    private const val TITLE_WORD =
        """(?i:Sig\.?(?:ra|na)?|Signor(?:a|e|ina)?|Dott\.?(?:ssa)?|Dr\.?(?:ssa)?|Dottor(?:e|essa)?|""" +
            """Ing\.|Ingegner(?:e)?|Avv\.|Avvocat[oa]|Prof\.?(?:ssa)?|Professor(?:e|essa)?|""" +
            """Geom\.|Geometra|Rag\.|Ragionier[ea]?|Arch\.|Architetto|Not\.|Notaio|Mons\.|""" +
            """Cav\.|Comm\.|On\.|Onorevole|Sen\.|Senat(?:ore|rice)|Don|Suor|Egr\.|Gent\.m[oa]|""" +
            """Gentile|Preg\.m[oa]|Spett\.?(?:le)?)"""

    /**
     * One or more courtesy/professional titles followed by a name ("Gent.mo Sig. Mario
     * Rossi"). Chaining keeps a leading title from capturing the next title as the name.
     */
    val NAME_AFTER_TITLE = Regex("""\b(?:$TITLE_WORD\s+)+$NAME_SEQUENCE""")

    /** A "Cliente:", "Intestatario:" style label followed by a name. */
    val NAME_AFTER_LABEL = Regex(
        """\b(?i:nome\s+e\s+cognome|cognome\s+e\s+nome|nominativo|cognome|nome|cliente|""" +
            """intestatari[oa]|beneficiari[oa]|titolare|paziente|assicurat[oa]|contraente|""" +
            """richiedente|dichiarante|dipendente|lavorat(?:ore|rice)|mittente|destinatari[oa]|""" +
            """firmatari[oa]|delegat[oa]|tutore|erede|coniuge|genitore|madre|padre|figli[oa]|""" +
            """referente|candidat[oa]|conducente|proprietari[oa]|locat(?:ore|ari[oa])|""" +
            """condutt(?:ore|rice)|venditore|acquirente|debit(?:ore|rice)|credit(?:ore|rice)|""" +
            """ricorrente|resistente|convenut[oa]|imputat[oa]|testimone)\s*[:\-–]\s*$NAME_SEQUENCE""",
    )

    /** "Alla cortese attenzione di …" — no colon, but unambiguous. */
    val NAME_AFTER_ATTENTION = Regex(
        """\b(?i:alla\s+cortese\s+attenzione\s+di|all['’]attenzione\s+di|c\.a\.)\s+$NAME_SEQUENCE""",
    )

    /** A full personal-name sequence, matched anywhere; confirmed via lexicons. */
    val PERSON_NAME = Regex(NAME_BODY)

    /**
     * A capitalised strong surname particle opening a sequence ("Di Pietro", "De Luca").
     * Excludes article-like particles (La/Lo/Le) to avoid phrases like "La Commissione".
     */
    val STRONG_SURNAME_PREFIX =
        Regex("""^(?:Di|De['’]?|Del|Dei|Degli|Da|Dal|Van|Von|Der|Mac|Mc)\s""")

    /** Sequences opening with a sanctified prefix are places or churches, not people. */
    val SAN_PREFIX = Regex("""^Sant?[oa]?['’]?\s""")

    /** A single capitalised word, for token-level lexicon lookups. */
    val CAPITALISED_WORD = Regex(WORD)

    /** Particles, for filtering tokens out of coreference propagation. */
    val PARTICLE_WORD = Regex("^$PARTICLE$")
}
