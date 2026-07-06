package com.oscura.app.data.processing

import com.oscura.app.data.ocr.OcrTextRecognizer
import com.oscura.app.domain.pii.DocumentScanner
import com.oscura.app.domain.pii.SummaryBuilder
import com.oscura.app.domain.pii.scan
import java.io.File

/**
 * Redacts photos: OCR locates words, the detector scans the page as a single text (so
 * values wrapped across lines are still found), and the covering word boxes are painted
 * solid black. Pixels are destroyed, so redaction is irreversible; re-encoding also
 * drops every EXIF tag, including GPS position and capture time.
 */
class ImageProcessor(
    private val scanner: DocumentScanner,
    private val ocr: OcrTextRecognizer,
) : DocumentProcessor {

    override suspend fun process(
        input: File,
        output: File,
        progress: ProgressReporter,
    ): ProcessResult {
        progress.report(ProcessingStage.READING, 0.15f)
        val bitmap = Bitmaps.decodeUpright(input)

        progress.report(ProcessingStage.DETECTING, 0.45f)
        val page = ocr.recognize(bitmap)
        val matches = scanner.scan(page.text)

        progress.report(ProcessingStage.REDACTING, 0.75f)
        Bitmaps.drawRedactions(bitmap, page.boxesFor(matches))

        progress.report(ProcessingStage.WRITING, 0.9f)
        Bitmaps.encode(bitmap, output)

        // preview() returns an independent copy, so the full-res source can be freed now.
        val preview = Bitmaps.preview(bitmap)
        bitmap.recycle()
        val summary = SummaryBuilder().apply { add(matches) }.build()
        return ProcessResult(summary, preview)
    }
}
