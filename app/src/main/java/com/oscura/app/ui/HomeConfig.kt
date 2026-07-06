package com.oscura.app.ui

import com.oscura.app.domain.pii.PiiType

/** Whether a redaction uses the saved preset (one tap) or an ad-hoc per-document selection. */
enum class RedactionMode { ONE_CLICK, CUSTOM }

/**
 * Configuration shown on the home screen. [presetTypes] is persisted and drives one-click;
 * [customTypes] is the ephemeral selection used in custom mode. [activeTypes] is whichever
 * applies to the current [mode]. [customTerms] are the user's always-redact words, active
 * in both modes.
 */
data class HomeConfig(
    val mode: RedactionMode,
    val presetTypes: Set<PiiType>,
    val customTypes: Set<PiiType>,
    val customTerms: List<String>,
) {
    val activeTypes: Set<PiiType>
        get() = if (mode == RedactionMode.ONE_CLICK) presetTypes else customTypes

    /** Something will be redacted: at least a category or an always-redact term. */
    val hasSelection: Boolean
        get() = activeTypes.isNotEmpty() || customTerms.isNotEmpty()
}
