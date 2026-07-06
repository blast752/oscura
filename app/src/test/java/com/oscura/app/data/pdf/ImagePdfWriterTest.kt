package com.oscura.app.data.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * The writer is trusted byte-for-byte: a PDF whose xref offsets drift is silently
 * broken in some viewers, so the table is verified against the actual object bytes.
 */
class ImagePdfWriterTest {

    private fun document(vararg pages: ByteArray): String {
        val out = ByteArrayOutputStream()
        ImagePdfWriter(out).use { writer ->
            for (page in pages) writer.addPage(page, widthPt = 595, heightPt = 842, pixelWidth = 100, pixelHeight = 141)
        }
        return String(out.toByteArray(), Charsets.ISO_8859_1)
    }

    @Test
    fun `header, trailer and page count are in place`() {
        val pdf = document("JPEG-ONE".toByteArray(), "JPEG-TWO".toByteArray())
        assertTrue(pdf.startsWith("%PDF-1.4\n"))
        assertTrue(pdf.trimEnd().endsWith("%%EOF"))
        assertTrue("/Count 2" in pdf)
        assertTrue("/Root 1 0 R" in pdf)
        assertTrue("JPEG-TWO" in pdf)
        assertTrue("/MediaBox [0 0 595 842]" in pdf)
    }

    @Test
    fun `every xref offset points at its object header`() {
        val pdf = document("A".toByteArray())
        val startxref = Regex("""startxref\n(\d+)\n%%EOF""").find(pdf)!!.groupValues[1].toInt()
        assertEquals("xref", pdf.substring(startxref, startxref + 4))

        val offsets = Regex("""(\d{10}) 00000 n""").findAll(pdf.substring(startxref))
            .map { it.groupValues[1].toInt() }
            .toList()
        // One page: catalog, pages tree, image, content, page object.
        assertEquals(5, offsets.size)
        offsets.forEachIndexed { index, offset ->
            val expected = "${index + 1} 0 obj"
            assertEquals(expected, pdf.substring(offset, offset + expected.length))
        }
    }

    @Test
    fun `image stream length matches the jpeg payload exactly`() {
        val payload = ByteArray(1234) { (it % 251).toByte() }
        val pdf = document(payload)
        assertTrue("/Length 1234 >>" in pdf)
        val streamAt = pdf.indexOf("stream\n") + "stream\n".length
        val embedded = pdf.substring(streamAt, streamAt + payload.size)
        assertEquals(String(payload, Charsets.ISO_8859_1), embedded)
    }
}
