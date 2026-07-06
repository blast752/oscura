package com.oscura.app.data.processing

import com.oscura.app.domain.pii.DocumentScanner
import com.oscura.app.domain.pii.SummaryBuilder
import com.oscura.app.domain.pii.scan
import com.oscura.app.domain.redaction.Redactor
import java.io.File

/** Redacts plain-text files by overwriting matched characters in place. */
class TextProcessor(private val scanner: DocumentScanner) : DocumentProcessor {

    override suspend fun process(
        input: File,
        output: File,
        progress: ProgressReporter,
    ): ProcessResult {
        progress.report(ProcessingStage.READING, 0.1f)
        val text = input.readText(Charsets.UTF_8)

        progress.report(ProcessingStage.DETECTING, 0.5f)
        val matches = scanner.scan(text)

        progress.report(ProcessingStage.REDACTING, 0.8f)
        val redacted = Redactor.redact(text, matches)

        progress.report(ProcessingStage.WRITING, 0.95f)
        output.writeText(redacted, Charsets.UTF_8)

        val summary = SummaryBuilder().apply { add(matches) }.build()
        return ProcessResult(summary, preview = null)
    }
}
