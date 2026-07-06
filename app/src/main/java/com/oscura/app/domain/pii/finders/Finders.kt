package com.oscura.app.domain.pii.finders

import com.oscura.app.domain.pii.Lexicons
import com.oscura.app.domain.pii.Patterns
import com.oscura.app.domain.pii.PiiType
import com.oscura.app.domain.pii.Validators

/**
 * The single map from a [PiiType] to the finders that implement it. Adding a detection
 * capability means adding a pattern (and validator, if structured) and one entry here.
 */
internal object Finders {

    fun build(lexicons: Lexicons, customTerms: Collection<String>): Map<PiiType, List<PiiFinder>> =
        PiiType.entries.associateWith { type ->
            when (type) {
                PiiType.CUSTOM ->
                    if (customTerms.isEmpty()) emptyList()
                    else listOf(CustomTermFinder(customTerms))

                PiiType.EMAIL -> listOf(PatternFinder(type, Patterns.EMAIL))

                PiiType.FINANCIAL -> listOf(
                    PatternFinder(type, Patterns.IBAN) { value, _, _ -> Validators.isValidIban(value) },
                    PatternFinder(type, Patterns.PAYMENT_CARD) { value, _, _ -> Validators.isValidPaymentCard(value) },
                    PatternFinder(type, Patterns.BIC_LABELLED, group = 1),
                )

                PiiType.FISCAL_CODE -> listOf(
                    PatternFinder(type, Patterns.FISCAL_CODE) { value, _, _ -> Validators.isValidCodiceFiscale(value) },
                    PatternFinder(type, Patterns.FISCAL_CODE_LOOSE) { value, _, _ -> Validators.isRepairableCodiceFiscale(value) },
                    PatternFinder(type, Patterns.PARTITA_IVA) { value, _, _ -> Validators.isValidPartitaIva(value) },
                )

                PiiType.PHONE -> listOf(
                    PatternFinder(type, Patterns.PHONE, validate = Validators::isPlausiblePhone),
                )

                PiiType.DOCUMENT -> listOf(
                    PatternFinder(type, Patterns.PASSPORT),
                    PatternFinder(type, Patterns.CIE),
                    PatternFinder(type, Patterns.PATENTE),
                    PatternFinder(type, Patterns.TARGA),
                    PatternFinder(type, Patterns.TESSERA_SANITARIA) { value, _, _ ->
                        Validators.isValidTesseraSanitaria(value)
                    },
                    PatternFinder(type, Patterns.DOCUMENT_LABELLED, group = 1) { value, _, _ ->
                        value.any { it.isDigit() }
                    },
                )

                PiiType.BIRTHDATE -> listOf(
                    PatternFinder(type, Patterns.BIRTHDATE_AFTER_NATO, group = 1),
                    PatternFinder(type, Patterns.BIRTHDATE_LABELLED, group = 1),
                )

                PiiType.ADDRESS -> listOf(AddressFinder(lexicons.places))

                PiiType.NAME -> listOf(NameFinder(lexicons))
            }
        }
}
