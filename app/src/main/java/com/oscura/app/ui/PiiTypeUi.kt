package com.oscura.app.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Place
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.vector.ImageVector
import com.oscura.app.R
import com.oscura.app.domain.pii.PiiType
import com.oscura.app.ui.theme.OscuraTheme
import com.oscura.app.ui.theme.Tint

/**
 * Everything the UI knows about a PII category — icon, label, supporting description,
 * colour, display order — in one place, so the domain stays free of Android resources.
 */

/** The harmonised hue each category badge wears, resolved against the current theme. */
val PiiType.tint: Tint
    @Composable @ReadOnlyComposable get() = with(OscuraTheme.colors) {
        when (this@tint) {
            PiiType.NAME -> blue
            PiiType.FISCAL_CODE -> violet
            PiiType.BIRTHDATE -> pink
            PiiType.ADDRESS -> green
            PiiType.EMAIL -> cyan
            PiiType.PHONE -> teal
            PiiType.FINANCIAL -> amber
            PiiType.DOCUMENT -> slate
            PiiType.CUSTOM -> magenta
        }
    }

val PiiType.icon: ImageVector
    get() = when (this) {
        PiiType.NAME -> Icons.Rounded.Person
        PiiType.ADDRESS -> Icons.Rounded.Place
        PiiType.EMAIL -> Icons.Rounded.AlternateEmail
        PiiType.PHONE -> Icons.Rounded.Call
        PiiType.FINANCIAL -> Icons.Rounded.CreditCard
        PiiType.FISCAL_CODE -> Icons.Rounded.Fingerprint
        PiiType.DOCUMENT -> Icons.Rounded.Badge
        PiiType.BIRTHDATE -> Icons.Rounded.Cake
        PiiType.CUSTOM -> Icons.AutoMirrored.Rounded.Label
    }

@get:StringRes
val PiiType.labelRes: Int
    get() = when (this) {
        PiiType.NAME -> R.string.cat_name
        PiiType.ADDRESS -> R.string.cat_address
        PiiType.EMAIL -> R.string.cat_email
        PiiType.PHONE -> R.string.cat_phone
        PiiType.FINANCIAL -> R.string.cat_financial
        PiiType.FISCAL_CODE -> R.string.cat_fiscal_code
        PiiType.DOCUMENT -> R.string.cat_document
        PiiType.BIRTHDATE -> R.string.cat_birthdate
        PiiType.CUSTOM -> R.string.cat_custom
    }

@get:StringRes
val PiiType.descriptionRes: Int
    get() = when (this) {
        PiiType.NAME -> R.string.cat_name_desc
        PiiType.ADDRESS -> R.string.cat_address_desc
        PiiType.EMAIL -> R.string.cat_email_desc
        PiiType.PHONE -> R.string.cat_phone_desc
        PiiType.FINANCIAL -> R.string.cat_financial_desc
        PiiType.FISCAL_CODE -> R.string.cat_fiscal_code_desc
        PiiType.DOCUMENT -> R.string.cat_document_desc
        PiiType.BIRTHDATE -> R.string.cat_birthdate_desc
        PiiType.CUSTOM -> R.string.cat_custom_desc
    }

/** Home-screen order: identity first, then contacts, money, documents. */
val HomeCategoryOrder: List<PiiType> = listOf(
    PiiType.NAME,
    PiiType.FISCAL_CODE,
    PiiType.BIRTHDATE,
    PiiType.ADDRESS,
    PiiType.EMAIL,
    PiiType.PHONE,
    PiiType.FINANCIAL,
    PiiType.DOCUMENT,
)
