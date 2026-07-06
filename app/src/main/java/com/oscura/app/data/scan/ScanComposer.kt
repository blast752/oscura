package com.oscura.app.data.scan

import android.graphics.Bitmap
import com.oscura.app.data.pdf.ImagePdfWriter
import com.oscura.app.data.processing.Bitmaps
import com.oscura.app.domain.scan.ScanFilter
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/** The export container the user chose for a scan. */
enum class ScanOutputFormat(val extension: String, val mimeType: String) {
    JPEG("jpg", "image/jpeg"),
    PDF("pdf", "application/pdf"),
}

/**
 * Turns a reviewed scan into a document file: a JPEG or a PDF ([ImagePdfWriter],
 * one page in memory at a time) as the user chose. The result is an ordinary input
 * for the rest of the app — redacting a scan is just running the composed file
 * through the standard pipeline.
 */
class ScanComposer(private val enhancer: ScanEnhancer) {

    class Composed(val file: File, val extension: String, val mimeType: String, val preview: Bitmap)

    /** Renders every page at full quality into [output]; [onProgress] gets `done/total`. */
    fun compose(
        pages: List<ScanPage>,
        filter: ScanFilter,
        format: ScanOutputFormat,
        output: File,
        onProgress: (Float) -> Unit = {},
    ): Composed {
        require(pages.isNotEmpty()) { "A scan needs at least one page" }
        require(format == ScanOutputFormat.PDF || pages.size == 1) { "JPEG output is single-page" }
        return when (format) {
            ScanOutputFormat.JPEG -> composeJpeg(pages.single(), filter, output, onProgress)
            ScanOutputFormat.PDF -> composePdf(pages, filter, output, onProgress)
        }
    }

    private fun composeJpeg(
        page: ScanPage,
        filter: ScanFilter,
        output: File,
        onProgress: (Float) -> Unit,
    ): Composed {
        val rendered = enhancer.render(page, filter, PAGE_MAX_DIM)
        try {
            FileOutputStream(output).use { rendered.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            onProgress(1f)
            return Composed(
                output,
                ScanOutputFormat.JPEG.extension,
                ScanOutputFormat.JPEG.mimeType,
                Bitmaps.preview(rendered),
            )
        } finally {
            rendered.recycle()
        }
    }

    private fun composePdf(
        pages: List<ScanPage>,
        filter: ScanFilter,
        output: File,
        onProgress: (Float) -> Unit,
    ): Composed {
        var preview: Bitmap? = null
        ImagePdfWriter(BufferedOutputStream(FileOutputStream(output))).use { writer ->
            for ((index, page) in pages.withIndex()) {
                val rendered = enhancer.render(page, filter, PAGE_MAX_DIM)
                try {
                    if (index == 0) preview = Bitmaps.preview(rendered)
                    val jpeg = ByteArrayOutputStream(512 * 1024).also {
                        rendered.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)
                    }.toByteArray()
                    writer.addPage(
                        jpeg = jpeg,
                        widthPt = (rendered.width * POINTS_PER_PIXEL).roundToInt().coerceAtLeast(1),
                        heightPt = (rendered.height * POINTS_PER_PIXEL).roundToInt().coerceAtLeast(1),
                        pixelWidth = rendered.width,
                        pixelHeight = rendered.height,
                    )
                } finally {
                    rendered.recycle()
                }
                onProgress((index + 1).toFloat() / pages.size)
            }
        }
        return Composed(
            output,
            ScanOutputFormat.PDF.extension,
            ScanOutputFormat.PDF.mimeType,
            checkNotNull(preview),
        )
    }

    private companion object {
        /** An A4 long side at 300 ppi is 3508 px — the professional scan resolution. */
        const val PAGE_MAX_DIM = 3508

        /** High enough that sharpened text edges survive compression. */
        const val JPEG_QUALITY = 92

        /**
         * Pages are laid out at 300 ppi (72 points per inch / 300 px per inch), so a
         * full-frame capture prints at its natural paper size instead of poster-sized.
         */
        const val POINTS_PER_PIXEL = 72f / 300f
    }
}
