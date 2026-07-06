package com.oscura.app.ui

import android.graphics.Bitmap
import androidx.annotation.StringRes
import com.oscura.app.data.processing.ProcessingStage
import com.oscura.app.data.scan.ScanOutputFormat
import com.oscura.app.domain.pii.RedactionSummary
import com.oscura.app.domain.scan.Quad
import com.oscura.app.domain.scan.ScanFilter

/** The complete screen state, driven by [RedactViewModel]. */
sealed interface RedactUiState {

    data object Idle : RedactUiState

    /** A scan being reviewed (camera or gallery): corners, filter, format, pages. */
    data class ScanReview(
        val pages: List<ScanPageUi>,
        val currentIndex: Int,
        /** Corners of the current page, in normalised page coordinates. */
        val quad: Quad,
        val filter: ScanFilter,
        /** Export container for a single page; several pages always become a PDF. */
        val format: ScanOutputFormat,
        /** The upright photo the corner editor works on; null while decoding. */
        val original: Bitmap?,
        /** The warped + enhanced page; null while it is being rendered. */
        val processed: Bitmap?,
    ) : RedactUiState {
        val currentId: Long get() = pages[currentIndex].id
    }

    data class Processing(
        val stage: ProcessingStage,
        val fraction: Float,
        val fileName: String,
    ) : RedactUiState

    data class Success(
        val summary: RedactionSummary,
        val preview: Bitmap?,
        val outputName: String,
        /** False when the user chose to keep a scan as-is, without redaction. */
        val redacted: Boolean = true,
    ) : RedactUiState

    data class Failure(@StringRes val messageRes: Int) : RedactUiState
}

/** One scanned page in the review strip. */
data class ScanPageUi(val id: Long, val thumbnail: Bitmap?)
