package com.oscura.app.data.processing

import androidx.annotation.StringRes
import com.oscura.app.R

/** Coarse phases reported during processing so the UI can show meaningful progress. */
enum class ProcessingStage(@StringRes val labelRes: Int) {
    READING(R.string.stage_reading),
    DETECTING(R.string.stage_detecting),
    REDACTING(R.string.stage_redacting),
    WRITING(R.string.stage_writing),
}
