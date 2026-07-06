package com.oscura.app.data

import android.content.Context
import androidx.core.content.edit
import com.oscura.app.data.scan.ScanOutputFormat
import com.oscura.app.domain.pii.PiiType

/**
 * Persists the one-click preset and the user's always-redact terms in SharedPreferences.
 *
 * The preset is stored as enum names plus a schema version: when the app gains new
 * detection categories, existing presets are migrated by turning the new categories on —
 * for a privacy tool, more coverage is the only safe default.
 */
class PreferencesStore(context: Context) {

    private val prefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    /** The saved one-click preset, defaulting to every selectable category. */
    fun loadPreset(): Set<PiiType> {
        val stored = prefs.getStringSet(KEY_PRESET, null) ?: return defaultPreset()
        val preset = stored.mapNotNullTo(LinkedHashSet()) { name ->
            RENAMED_TYPES[name] ?: runCatching { PiiType.valueOf(name) }.getOrNull()
        }
        if (prefs.getInt(KEY_SCHEMA, 1) < SCHEMA_VERSION) {
            preset += INTRODUCED_IN_V2
            savePreset(preset)
        }
        return preset.filterTo(LinkedHashSet()) { it.userSelectable }
    }

    fun savePreset(types: Set<PiiType>) = prefs.edit {
        putStringSet(KEY_PRESET, types.mapTo(HashSet()) { it.name })
        putInt(KEY_SCHEMA, SCHEMA_VERSION)
    }

    /** The user's always-redact terms, in insertion-stable alphabetical order. */
    fun loadCustomTerms(): List<String> =
        prefs.getStringSet(KEY_CUSTOM_TERMS, null)?.sorted() ?: emptyList()

    fun saveCustomTerms(terms: Collection<String>) = prefs.edit {
        putStringSet(KEY_CUSTOM_TERMS, terms.toSet())
    }

    /** The export format chosen last time for a single-page scan. */
    fun loadScanFormat(): ScanOutputFormat =
        prefs.getString(KEY_SCAN_FORMAT, null)
            ?.let { name -> runCatching { ScanOutputFormat.valueOf(name) }.getOrNull() }
            ?: ScanOutputFormat.JPEG

    fun saveScanFormat(format: ScanOutputFormat) = prefs.edit {
        putString(KEY_SCAN_FORMAT, format.name)
    }

    private fun defaultPreset(): Set<PiiType> = PiiType.selectable.toSet()

    private companion object {
        const val FILE_NAME = "oscura_prefs"
        const val KEY_PRESET = "one_click_preset"
        const val KEY_CUSTOM_TERMS = "custom_terms"
        const val KEY_SCHEMA = "preset_schema"
        const val KEY_SCAN_FORMAT = "scan_format"
        const val SCHEMA_VERSION = 2

        /** v1 stored "IBAN"; the category widened to cards and kept its meaning. */
        val RENAMED_TYPES = mapOf("IBAN" to PiiType.FINANCIAL)

        /** Categories that did not exist when v1 presets were saved. */
        val INTRODUCED_IN_V2 = setOf(PiiType.ADDRESS, PiiType.BIRTHDATE)
    }
}
