package com.oscura.app.data.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.oscura.app.util.await

/**
 * Thin wrapper over ML Kit's on-device Latin text recognizer (bundled model — no
 * network access). Reused across pages/images, so the client is created once.
 */
class OcrTextRecognizer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognize(bitmap: Bitmap): OcrPage {
        val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        val lines = result.textBlocks
            .asSequence()
            .flatMap { it.lines.asSequence() }
            .map { line -> OcrLine(line.text, line.elements.map { OcrElement(it.text, it.boundingBox) }) }
            .toList()
        return OcrPage(lines)
    }

    fun close() = recognizer.close()
}
