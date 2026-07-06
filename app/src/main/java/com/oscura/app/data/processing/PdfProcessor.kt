package com.oscura.app.data.processing

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.oscura.app.data.ocr.OcrPage
import com.oscura.app.data.ocr.OcrTextRecognizer
import com.oscura.app.data.pdf.ImagePdfWriter
import com.oscura.app.domain.pii.DocumentScanner
import com.oscura.app.domain.pii.SummaryBuilder
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Redacts PDFs in two rendering passes with constant per-page memory:
 *
 *  1. every page is rasterised ([PdfRenderer]) and OCR'd; only the recognised text and
 *     word boxes are kept, so the whole document can be scanned **at once** — matches
 *     that wrap across lines are found, and a name confirmed on one page is redacted
 *     on every other page (coreference);
 *  2. each page is rendered again, the matched word boxes are painted solid black, and
 *     the page is streamed into the output as a JPEG via [ImagePdfWriter].
 *
 * The output keeps the PDF format and page geometry but is image-only: it has no text
 * layer at all, so no original character — redacted or otherwise — can be extracted.
 * This also transparently covers scanned/photographed PDFs.
 */
class PdfProcessor(
    private val scanner: DocumentScanner,
    private val ocr: OcrTextRecognizer,
) : DocumentProcessor {

    private companion object {
        /** OCR quality wants dense A4 text ≳200 dpi; the cap bounds memory on huge pages. */
        const val TARGET_DPI = 200f
        const val MAX_PAGE_DIM_PX = 2500
        const val JPEG_QUALITY = 85
    }

    override suspend fun process(
        input: File,
        output: File,
        progress: ProgressReporter,
    ): ProcessResult {
        progress.report(ProcessingStage.READING, 0.02f)
        val summary = SummaryBuilder()
        var preview: Bitmap? = null

        ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val pageCount = renderer.pageCount.coerceAtLeast(1)

                // Pass 1 — rasterise + OCR; keep text and boxes only.
                val ocrPages = ArrayList<OcrPage>(renderer.pageCount)
                for (index in 0 until renderer.pageCount) {
                    val rendered = renderPage(renderer, index)
                    try {
                        ocrPages += ocr.recognize(rendered.bitmap)
                    } finally {
                        rendered.bitmap.recycle()
                    }
                    progress.report(ProcessingStage.DETECTING, 0.02f + 0.48f * (index + 1) / pageCount)
                }

                // One scan over the whole document: cross-line and cross-page evidence.
                val matchesPerPage = scanner.scanAll(ocrPages.map { it.text })

                // Pass 2 — render again, paint, stream out.
                ImagePdfWriter(BufferedOutputStream(FileOutputStream(output))).use { writer ->
                    for (index in 0 until renderer.pageCount) {
                        val matches = matchesPerPage[index]
                        summary.add(matches)
                        val rendered = renderPage(renderer, index)
                        try {
                            Bitmaps.drawRedactions(rendered.bitmap, ocrPages[index].boxesFor(matches))
                            if (index == 0) preview = Bitmaps.preview(rendered.bitmap)
                            writer.addPage(
                                jpeg = encodeJpeg(rendered.bitmap),
                                widthPt = rendered.widthPt,
                                heightPt = rendered.heightPt,
                                pixelWidth = rendered.bitmap.width,
                                pixelHeight = rendered.bitmap.height,
                            )
                        } finally {
                            rendered.bitmap.recycle()
                        }
                        val stage = if (index + 1 < pageCount) ProcessingStage.REDACTING else ProcessingStage.WRITING
                        progress.report(stage, 0.5f + 0.48f * (index + 1) / pageCount)
                    }
                }
            }
        }
        return ProcessResult(summary.build(), preview)
    }

    private fun renderPage(renderer: PdfRenderer, index: Int): RenderedPage {
        renderer.openPage(index).use { page ->
            val scale = scaleFor(page.width, page.height)
            val bitmap = Bitmap.createBitmap(
                (page.width * scale).roundToInt().coerceAtLeast(1),
                (page.height * scale).roundToInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            bitmap.eraseColor(Color.WHITE) // PDFs assume white paper under transparent regions.
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return RenderedPage(bitmap, page.width, page.height)
        }
    }

    private fun encodeJpeg(bitmap: Bitmap): ByteArray {
        val buffer = ByteArrayOutputStream(512 * 1024)
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, buffer)
        return buffer.toByteArray()
    }

    private fun scaleFor(widthPt: Int, heightPt: Int): Float {
        val base = TARGET_DPI / 72f
        val cap = MAX_PAGE_DIM_PX.toFloat() / max(widthPt, heightPt).coerceAtLeast(1)
        return max(1f, min(base, cap))
    }

    private class RenderedPage(val bitmap: Bitmap, val widthPt: Int, val heightPt: Int)
}
