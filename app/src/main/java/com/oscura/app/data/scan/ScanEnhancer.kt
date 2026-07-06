package com.oscura.app.data.scan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.oscura.app.data.processing.Bitmaps
import com.oscura.app.domain.scan.PixelFilters
import com.oscura.app.domain.scan.Quad
import com.oscura.app.domain.scan.QuadDetection
import com.oscura.app.domain.scan.ScanFilter
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** One captured page of a scan: the photo plus how the user framed it. */
data class ScanPage(
    val id: Long,
    val capture: File,
    val quad: Quad,
    /** Extra clockwise quarter-turns applied by the user (0..3). */
    val rotation: Int = 0,
)

/**
 * The Android half of the scanner: decodes captures, finds the document quad
 * ([QuadDetection] on a small grayscale raster), applies the perspective warp
 * (a projective transform via [Matrix.setPolyToPoly]) and the chosen
 * [PixelFilters] look. The same [render] serves the on-screen preview and the
 * final full-resolution page — what the user sees is what gets written.
 */
class ScanEnhancer {

    /** Detected document corners, or a slightly inset full page when unsure. */
    fun detectQuad(capture: File): Quad {
        val analysis = Bitmaps.decodeUpright(capture, maxDim = ANALYSIS_MAX_DIM)
        try {
            val width = analysis.width
            val height = analysis.height
            val pixels = IntArray(width * height)
            analysis.getPixels(pixels, 0, width, 0, 0, width, height)
            for (i in pixels.indices) pixels[i] = PixelFilters.luminance(pixels[i])
            return QuadDetection.detect(pixels, width, height) ?: Quad.inset()
        } finally {
            analysis.recycle()
        }
    }

    /** The upright, user-rotated photo with no warp or filter — the corner editor's canvas. */
    fun renderOriginal(page: ScanPage, maxDim: Int): Bitmap =
        rotated(Bitmaps.decodeUpright(page.capture, maxDim), page.rotation)

    /** Renders [page] — upright, rotated, cropped to its quad, enhanced — at ≤[maxDim] px. */
    fun render(page: ScanPage, filter: ScanFilter, maxDim: Int): Bitmap {
        val source = rotated(Bitmaps.decodeUpright(page.capture, maxDim), page.rotation)
        try {
            val warped = warp(source, page.quad, maxDim)
            if (filter != ScanFilter.ORIGINAL) {
                val pixels = IntArray(warped.width * warped.height)
                warped.getPixels(pixels, 0, warped.width, 0, 0, warped.width, warped.height)
                PixelFilters.apply(filter, pixels, warped.width, warped.height)
                warped.setPixels(pixels, 0, warped.width, 0, 0, warped.width, warped.height)
            }
            return warped
        } finally {
            source.recycle()
        }
    }

    private fun rotated(bitmap: Bitmap, quarterTurns: Int): Bitmap {
        val turns = ((quarterTurns % 4) + 4) % 4
        if (turns == 0) return bitmap
        val matrix = Matrix().apply { postRotate(90f * turns) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }

    /**
     * Projects the quad onto an upright rectangle sized from the average of the
     * opposing edge lengths, so proportions survive the perspective correction.
     */
    private fun warp(source: Bitmap, quad: Quad, maxDim: Int): Bitmap {
        val corners = quad.toPixels(source.width.toFloat(), source.height.toFloat())
        val top = distance(corners, 0, 1)
        val bottom = distance(corners, 3, 2)
        val left = distance(corners, 0, 3)
        val right = distance(corners, 1, 2)

        var width = ((top + bottom) / 2f).roundToInt().coerceAtLeast(MIN_OUTPUT_DIM)
        var height = ((left + right) / 2f).roundToInt().coerceAtLeast(MIN_OUTPUT_DIM)
        val scale = maxDim.toFloat() / max(width, height)
        if (scale < 1f) {
            width = (width * scale).roundToInt().coerceAtLeast(MIN_OUTPUT_DIM)
            height = (height * scale).roundToInt().coerceAtLeast(MIN_OUTPUT_DIM)
        }

        val destination = floatArrayOf(
            0f, 0f,
            width.toFloat(), 0f,
            width.toFloat(), height.toFloat(),
            0f, height.toFloat(),
        )
        val matrix = Matrix()
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.eraseColor(Color.WHITE)
        if (matrix.setPolyToPoly(corners, 0, destination, 0, 4)) {
            Canvas(output).drawBitmap(source, matrix, RENDER_PAINT)
        } else {
            // Degenerate quad (should be prevented upstream): fall back to a plain fit.
            Canvas(output).drawBitmap(source, null, android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat()), RENDER_PAINT)
        }
        return output
    }

    private fun distance(points: FloatArray, from: Int, to: Int): Float =
        hypot(points[to * 2] - points[from * 2], points[to * 2 + 1] - points[from * 2 + 1])

    private companion object {
        const val ANALYSIS_MAX_DIM = 400
        const val MIN_OUTPUT_DIM = 32
        val RENDER_PAINT = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    }
}
