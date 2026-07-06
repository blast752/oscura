package com.oscura.app.data.pdf

import java.io.Closeable
import java.io.FilterOutputStream
import java.io.OutputStream

/**
 * A minimal, streaming writer for image-only PDFs (the subset Oscura emits: one JPEG
 * per page, no text layer, nothing else). Pages are written as they arrive and never
 * kept in memory, so output size is unbounded by heap — unlike the platform
 * [android.graphics.pdf.PdfDocument], which keeps every page bitmap alive until the
 * document is serialised.
 *
 * The produced file is plain PDF 1.4: per page one DCTDecode image XObject and a
 * one-line content stream drawing it over the full MediaBox; a Pages tree, Catalog,
 * cross-reference table and trailer complete the document. Being pure `java.io`, the
 * writer is verified by JVM unit tests down to the byte offsets in the xref table.
 */
class ImagePdfWriter(out: OutputStream) : Closeable {

    private val output = CountingOutputStream(out)

    /** 1-based object offsets; index 0 = object 1 (catalog), 1 = object 2 (pages tree). */
    private val offsets = ArrayList<Long>().apply { add(0L); add(0L) }
    private val pageObjects = ArrayList<Int>()
    private var finished = false

    init {
        // Header plus the conventional binary comment marking the file as non-ASCII.
        text("%PDF-1.4\n%")
        output.write(byteArrayOf(0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte()))
        text("\n")
    }

    /**
     * Appends one page of [widthPt] × [heightPt] points, fully covered by the [jpeg]
     * image ([pixelWidth] × [pixelHeight] pixels).
     */
    fun addPage(jpeg: ByteArray, widthPt: Int, heightPt: Int, pixelWidth: Int, pixelHeight: Int) {
        check(!finished) { "Writer already finished" }
        val imageObj = beginObject()
        text(
            "<< /Type /XObject /Subtype /Image /Width $pixelWidth /Height $pixelHeight" +
                " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode" +
                " /Length ${jpeg.size} >>\nstream\n",
        )
        output.write(jpeg)
        text("\nendstream\nendobj\n")

        val content = "q $widthPt 0 0 $heightPt 0 0 cm /Im0 Do Q"
        val contentObj = beginObject()
        text("<< /Length ${content.length} >>\nstream\n$content\nendstream\nendobj\n")

        val pageObj = beginObject()
        text(
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $widthPt $heightPt]" +
                " /Resources << /XObject << /Im0 $imageObj 0 R >> >>" +
                " /Contents $contentObj 0 R >>\nendobj\n",
        )
        pageObjects += pageObj
    }

    /** Writes the document structure and cross-reference table. Idempotent. */
    fun finish() {
        if (finished) return
        finished = true

        offsets[1] = output.count
        text("2 0 obj\n<< /Type /Pages /Kids [")
        text(pageObjects.joinToString(" ") { "$it 0 R" })
        text("] /Count ${pageObjects.size} >>\nendobj\n")

        offsets[0] = output.count
        text("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        val xrefAt = output.count
        text("xref\n0 ${offsets.size + 1}\n")
        text("0000000000 65535 f \n")
        for (offset in offsets) {
            text(String.format(java.util.Locale.ROOT, "%010d 00000 n \n", offset))
        }
        text("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xrefAt\n%%EOF\n")
        output.flush()
    }

    override fun close() {
        finish()
        output.close()
    }

    /** Records the next object's offset and writes its header, returning its number. */
    private fun beginObject(): Int {
        offsets.add(output.count)
        val number = offsets.size
        text("$number 0 obj\n")
        return number
    }

    private fun text(s: String) = output.write(s.toByteArray(Charsets.ISO_8859_1))

    /** Tracks how many bytes have been written — the currency of the PDF xref table. */
    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var count: Long = 0
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }
}
