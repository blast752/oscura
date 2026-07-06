package com.oscura.app.data.processing

import com.oscura.app.data.DocumentType
import com.oscura.app.domain.pii.DocumentScanner
import com.oscura.app.domain.pii.PiiType
import com.oscura.app.domain.pii.TestLexicons
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * End-to-end OOXML redaction on synthesised packages: pure JVM (java.util.zip +
 * javax.xml), so the whole pipeline short of OCR runs under unit tests.
 */
class OoxmlProcessorTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val scanner = run {
        val detector = TestLexicons.detector()
        DocumentScanner { chunks -> detector.detectAll(chunks, PiiType.entries.toSet()) }
    }

    private fun buildPackage(entries: Map<String, ByteArray>): File {
        val file = temp.newFile("input.zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return file
    }

    private fun readPackage(file: File): Map<String, String> = ZipFile(file).use { zip ->
        zip.entries().asSequence().associate { entry ->
            entry.name to zip.getInputStream(entry).readBytes().toString(Charsets.UTF_8)
        }
    }

    private fun process(type: DocumentType, input: File): Map<String, String> {
        val output = temp.newFile("output.zip")
        runBlocking { OoxmlProcessor(type, scanner).process(input, output) { _, _ -> } }
        return readPackage(output)
    }

    // ---- Word ---------------------------------------------------------------------

    @Test
    fun `docx - split runs, coreference, metadata and thumbnail`() {
        val input = buildPackage(
            mapOf(
                "[Content_Types].xml" to contentTypes(
                    """<Override PartName="/word/document.xml" ContentType="application/xml"/>""" +
                        """<Override PartName="/docProps/thumbnail.jpeg" ContentType="image/jpeg"/>""",
                ),
                "_rels/.rels" to rels(
                    """<Relationship Id="rId1" Type="http://sch/officeDocument" Target="word/document.xml"/>""" +
                        """<Relationship Id="rId2" Type="http://sch/thumbnail" Target="docProps/thumbnail.jpeg"/>""",
                ),
                "word/document.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                      <w:body>
                        <w:p><w:r><w:t>Contatto: mario.rossi@exam</w:t></w:r><w:r><w:t>ple.com</w:t></w:r></w:p>
                        <w:p><w:r><w:t>Cliente: Mario Rossi</w:t></w:r></w:p>
                        <w:p><w:r><w:t>Saluti, Rossi</w:t></w:r></w:p>
                      </w:body>
                    </w:document>""".trimIndent().toByteArray(),
                "docProps/core.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties"
                        xmlns:dc="http://purl.org/dc/elements/1.1/">
                      <dc:creator>Mario Rossi</dc:creator>
                      <cp:lastModifiedBy>Mario Rossi</cp:lastModifiedBy>
                      <dc:title>Pratica RSSMRA80A01H501U</dc:title>
                    </cp:coreProperties>""".trimIndent().toByteArray(),
                "docProps/thumbnail.jpeg" to byteArrayOf(1, 2, 3),
            ),
        )

        val output = process(DocumentType.WORD, input)

        val document = output.getValue("word/document.xml")
        // The email was split across two runs: both halves must be gone.
        assertFalse("mario.rossi" in document)
        assertFalse("ple.com" in document)
        // Coreference: the lone surname in the closing line is redacted too.
        assertFalse("Rossi" in document)
        assertTrue('█' in document)

        val core = output.getValue("docProps/core.xml")
        assertFalse("Mario" in core)
        assertFalse("RSSMRA80A01H501U" in core)

        // The page-one thumbnail and every reference to it are dropped.
        assertFalse(output.containsKey("docProps/thumbnail.jpeg"))
        assertFalse("thumbnail" in output.getValue("[Content_Types].xml"))
        assertFalse("thumbnail" in output.getValue("_rels/.rels"))
    }

    @Test
    fun `docx - tracked-change and comment authorship is scrubbed`() {
        val input = buildPackage(
            mapOf(
                "[Content_Types].xml" to contentTypes(""),
                "_rels/.rels" to rels(""),
                "word/document.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                      <w:body>
                        <w:p><w:ins w:id="1" w:author="Mario Rossi" w:date="2026-01-01T00:00:00Z">
                          <w:r><w:t>testo aggiunto in revisione</w:t></w:r>
                        </w:ins></w:p>
                      </w:body>
                    </w:document>""".trimIndent().toByteArray(),
                "word/comments.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <w:comments xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                      <w:comment w:id="0" w:author="Anna Bianchi" w:initials="AB">
                        <w:p><w:r><w:t>Verificare il CF RSSMRA80A01H501U</w:t></w:r></w:p>
                      </w:comment>
                    </w:comments>""".trimIndent().toByteArray(),
                "word/people.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <w15:people xmlns:w15="http://schemas.microsoft.com/office/word/2012/wordml">
                      <w15:person w15:author="Anna Bianchi">
                        <w15:presenceInfo w15:providerId="AD" w15:userId="anna.bianchi@example.com"/>
                      </w15:person>
                    </w15:people>""".trimIndent().toByteArray(),
            ),
        )

        val output = process(DocumentType.WORD, input)

        // The revision author lives in an attribute, not in a text run.
        assertFalse("Mario Rossi" in output.getValue("word/document.xml"))
        val comments = output.getValue("word/comments.xml")
        assertFalse("Anna Bianchi" in comments)
        assertFalse("RSSMRA80A01H501U" in comments)
        val people = output.getValue("word/people.xml")
        assertFalse("Anna" in people)
        assertFalse("anna.bianchi@example.com" in people)
    }

    // ---- Excel ----------------------------------------------------------------------

    @Test
    fun `xlsx - shared strings and validated numeric cells`() {
        val input = buildPackage(
            mapOf(
                "[Content_Types].xml" to contentTypes(
                    """<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/xml"/>""",
                ),
                "_rels/.rels" to rels(""),
                "xl/sharedStrings.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <si><t>IBAN IT60X0542811101000000123456</t></si>
                    </sst>""".trimIndent().toByteArray(),
                "xl/worksheets/sheet1.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <sheetData>
                        <row><c r="A1"><v>3471234567</v></c></row>
                        <row><c r="A2"><v>123456</v></c></row>
                        <row><c r="A3" t="s"><v>0</v></c></row>
                        <row><c r="A4"><f>A1+1</f><v>3471234568</v></c></row>
                      </sheetData>
                    </worksheet>""".trimIndent().toByteArray(),
            ),
        )

        val output = process(DocumentType.EXCEL, input)

        val sheet = output.getValue("xl/worksheets/sheet1.xml")
        // A1 held a mobile number: converted to a redacted inline string.
        assertFalse("3471234567" in sheet)
        assertTrue("inlineStr" in sheet)
        assertTrue("██████████" in sheet)
        // A2 is an ordinary number: untouched.
        assertTrue("<v>123456</v>" in sheet)
        // A3 is a shared-string *index*, not a value: never rewritten.
        assertTrue("""t="s"""" in sheet)
        assertTrue("<v>0</v>" in sheet)
        // A4 is a formula result (would match as a mobile): formula cells are left alone.
        assertTrue("<v>3471234568</v>" in sheet)

        assertFalse("IT60X0542811101000000123456" in output.getValue("xl/sharedStrings.xml"))
    }

    @Test
    fun `xlsx - comment authors, threaded comments and persons are anonymised`() {
        val input = buildPackage(
            mapOf(
                "[Content_Types].xml" to contentTypes(""),
                "_rels/.rels" to rels(""),
                "xl/comments1.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <comments xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <authors><author>Mario Rossi</author></authors>
                      <commentList>
                        <comment ref="A1" authorId="0">
                          <text><r><t>Richiamare Mario Rossi</t></r></text>
                        </comment>
                      </commentList>
                    </comments>""".trimIndent().toByteArray(),
                "xl/threadedComments/threadedComment1.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <ThreadedComments xmlns="http://schemas.microsoft.com/office/spreadsheetml/2018/threadedcomments">
                      <threadedComment ref="B2" personId="{P1}" id="{C1}">
                        <text>Il cliente risponde al 347 1234567</text>
                      </threadedComment>
                    </ThreadedComments>""".trimIndent().toByteArray(),
                "xl/persons/person.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <personList xmlns="http://schemas.microsoft.com/office/spreadsheetml/2018/threadedcomments">
                      <person displayName="Mario Rossi" id="{P1}" userId="mario.rossi@example.com" providerId="AD"/>
                    </personList>""".trimIndent().toByteArray(),
            ),
        )

        val output = process(DocumentType.EXCEL, input)

        val comments = output.getValue("xl/comments1.xml")
        assertFalse("Mario Rossi" in comments)
        assertTrue('█' in comments) // the comment body was scanned, not just blanked
        assertFalse("347 1234567" in output.getValue("xl/threadedComments/threadedComment1.xml"))
        val persons = output.getValue("xl/persons/person.xml")
        assertFalse("Mario" in persons)
        assertFalse("mario.rossi@example.com" in persons)
        assertTrue("{P1}" in persons) // ids survive so references stay intact
    }

    // ---- PowerPoint -------------------------------------------------------------------

    @Test
    fun `pptx - classic and modern comment authors are anonymised`() {
        val input = buildPackage(
            mapOf(
                "[Content_Types].xml" to contentTypes(""),
                "_rels/.rels" to rels(""),
                "ppt/slides/slide1.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                        xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                      <p:cSld><p:spTree><p:sp><p:txBody>
                        <a:p><a:r><a:t>Riservato</a:t></a:r></a:p>
                      </p:txBody></p:sp></p:spTree></p:cSld>
                    </p:sld>""".trimIndent().toByteArray(),
                "ppt/commentAuthors.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <p:cmAuthorLst xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
                      <p:cmAuthor id="0" name="Mario Rossi" initials="MR" lastIdx="1" clrIdx="0"/>
                    </p:cmAuthorLst>""".trimIndent().toByteArray(),
                "ppt/authors.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <pc:authorLst xmlns:pc="http://schemas.microsoft.com/office/powerpoint/2018/8/main">
                      <pc:author id="{A1}" name="Mario Rossi" initials="MR" userId="mario.rossi@example.com" providerId="AD"/>
                    </pc:authorLst>""".trimIndent().toByteArray(),
                "ppt/comments/modernComment_1.xml" to """<?xml version="1.0" encoding="UTF-8"?>
                    <pc:cmLst xmlns:pc="http://schemas.microsoft.com/office/powerpoint/2018/8/main"
                        xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                      <pc:cm id="{C1}" authorId="{A1}">
                        <pc:txBody><a:bodyPr/><a:p><a:r><a:t>Inviare a mario.rossi@example.com</a:t></a:r></a:p></pc:txBody>
                      </pc:cm>
                    </pc:cmLst>""".trimIndent().toByteArray(),
            ),
        )

        val output = process(DocumentType.POWERPOINT, input)

        assertFalse("Mario Rossi" in output.getValue("ppt/commentAuthors.xml"))
        val authors = output.getValue("ppt/authors.xml")
        assertFalse("Mario Rossi" in authors)
        assertFalse("mario.rossi@example.com" in authors)
        // The modern comment body goes through the scanner like any slide text.
        assertFalse("mario.rossi@example.com" in output.getValue("ppt/comments/modernComment_1.xml"))
    }

    /** Corrupt packages must abort — passing unredacted bytes through is never ok. */
    @Test
    fun `malformed xml fails closed`() {
        val input = buildPackage(
            mapOf(
                "[Content_Types].xml" to contentTypes(""),
                "_rels/.rels" to rels(""),
                "word/document.xml" to "<w:document senza chiusura".toByteArray(),
            ),
        )
        val output = temp.newFile("broken-out.zip")
        val result = runCatching {
            runBlocking { OoxmlProcessor(DocumentType.WORD, scanner).process(input, output) { _, _ -> } }
        }
        assertTrue(result.isFailure)
    }

    private fun contentTypes(overrides: String): ByteArray =
        ("""<?xml version="1.0" encoding="UTF-8"?>""" +
            """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
            """<Default Extension="xml" ContentType="application/xml"/>$overrides</Types>""").toByteArray()

    private fun rels(relationships: String): ByteArray =
        ("""<?xml version="1.0" encoding="UTF-8"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """$relationships</Relationships>""").toByteArray()
}
