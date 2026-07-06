package com.oscura.app.data.processing

import com.oscura.app.data.DocumentType
import com.oscura.app.data.LexiconRepository
import com.oscura.app.data.ocr.OcrTextRecognizer
import com.oscura.app.domain.pii.DocumentScanner
import com.oscura.app.domain.pii.PiiDetector
import com.oscura.app.domain.pii.PiiType
import java.io.File

/**
 * Central factory that routes a document to its processor — the single point where
 * [DocumentType] maps to an implementation. The OCR client is shared across runs; the
 * detector is built per redaction, binding the enabled categories and the user's custom
 * terms into a [DocumentScanner] so processors stay unaware of detection configuration.
 */
class RedactionService(private val lexicons: LexiconRepository) {

    private val ocr = OcrTextRecognizer()

    suspend fun redact(
        type: DocumentType,
        input: File,
        output: File,
        enabledTypes: Set<PiiType>,
        customTerms: Collection<String>,
        progress: ProgressReporter,
    ): ProcessResult {
        val detector = PiiDetector(lexicons.get(), customTerms)
        val scanner = DocumentScanner { chunks -> detector.detectAll(chunks, enabledTypes) }
        val processor: DocumentProcessor = when (type) {
            DocumentType.PLAIN_TEXT -> TextProcessor(scanner)
            DocumentType.WORD,
            DocumentType.EXCEL,
            DocumentType.POWERPOINT -> OoxmlProcessor(type, scanner)
            DocumentType.PDF -> PdfProcessor(scanner, ocr)
            DocumentType.IMAGE -> ImageProcessor(scanner, ocr)
        }
        return processor.process(input, output, progress)
    }

    fun close() = ocr.close()
}
