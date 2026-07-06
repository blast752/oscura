package com.oscura.app.data.ocr

import android.graphics.Rect
import com.oscura.app.domain.pii.PiiMatch

/** A single recognised word and its pixel bounding box (null if ML Kit omits it). */
data class OcrElement(val text: String, val box: Rect?)

/** A recognised line of text and the words that compose it, preserving order. */
data class OcrLine(val text: String, val elements: List<OcrElement>)

/**
 * A whole OCR'd page. [text] joins the lines with newlines so the detector sees the
 * page as one chunk — names or IBANs wrapped across lines are still found — and
 * [boxesFor] maps page-level match ranges back to the pixel boxes of the words they
 * cover. Any word overlapping a match contributes its whole box, which safely
 * over-covers.
 */
class OcrPage(val lines: List<OcrLine>) {

    val text: String = lines.joinToString("\n") { it.text }

    private val lineStarts: IntArray = IntArray(lines.size).also { starts ->
        var offset = 0
        for (i in lines.indices) {
            starts[i] = offset
            offset += lines[i].text.length + 1 // the joining '\n'
        }
    }

    fun boxesFor(matches: List<PiiMatch>): List<Rect> {
        if (matches.isEmpty() || lines.isEmpty()) return emptyList()
        val rects = LinkedHashSet<Rect>()
        for ((index, line) in lines.withIndex()) {
            val lineStart = lineStarts[index]
            val lineEnd = lineStart + line.text.length
            for (match in matches) {
                if (match.start >= lineEnd || match.end <= lineStart) continue
                collectBoxes(line, match.start - lineStart, match.end - lineStart, rects)
            }
        }
        return rects.toList()
    }

    /** Adds the boxes of every word in [line] overlapping the local range `[start, end)`. */
    private fun collectBoxes(line: OcrLine, start: Int, end: Int, out: MutableSet<Rect>) {
        var cursor = 0
        for (element in line.elements) {
            // Word offsets are recovered by locating each element's text in the line.
            val found = line.text.indexOf(element.text, cursor)
            val wordStart = if (found >= 0) found else cursor
            val wordEnd = wordStart + element.text.length
            cursor = wordEnd
            if (element.box != null && wordStart < end && start < wordEnd) {
                out += element.box
            }
        }
    }
}
