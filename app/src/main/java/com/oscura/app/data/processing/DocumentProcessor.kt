package com.oscura.app.data.processing

import android.graphics.Bitmap
import com.oscura.app.domain.pii.RedactionSummary
import java.io.File

/** Receives progress updates: a [stage] and an overall [fraction] in `0f..1f`. */
fun interface ProgressReporter {
    fun report(stage: ProcessingStage, fraction: Float)
}

/** Outcome of redacting one document: what was removed, plus an optional visual preview. */
data class ProcessResult(
    val summary: RedactionSummary,
    val preview: Bitmap?,
)

/**
 * Redacts a single [input] file into [output], reusing the same format. Implementations
 * are format-specific but all share the [com.oscura.app.domain.pii.PiiDetector] engine.
 */
interface DocumentProcessor {
    suspend fun process(input: File, output: File, progress: ProgressReporter): ProcessResult
}
