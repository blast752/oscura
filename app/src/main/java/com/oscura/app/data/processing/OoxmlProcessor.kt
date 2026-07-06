package com.oscura.app.data.processing

import com.oscura.app.data.DocumentType
import com.oscura.app.domain.pii.DocumentScanner
import com.oscura.app.domain.pii.PiiMatch
import com.oscura.app.domain.pii.SummaryBuilder
import com.oscura.app.domain.redaction.Redactor
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * Redacts the three OOXML formats (Word, Excel, PowerPoint) with one engine.
 *
 * All three are ZIP packages of XML where user text lives in `<t>` run elements. The
 * processor parses every text-bearing part, aggregates each paragraph/string's runs into
 * one string (so values split across formatting runs are matched), and scans **all of
 * them in a single detector call** — which is what lets a name found in one paragraph be
 * redacted document-wide. Matched characters are overwritten in place inside the XML,
 * so the originals are gone from the file.
 *
 * Beyond body text it also covers comments, Excel drawings and sheet headers/footers,
 * scrubs identifying package metadata (author, last editor, company) and every
 * *authorship trail* — tracked-change and comment author attributes, the author
 * registries (`word/people.xml`, `ppt/commentAuthors.xml`, `ppt/authors.xml`,
 * `xl/persons/`) — scans the remaining metadata fields, and converts numeric
 * spreadsheet cells that hold validated PII (a mobile number, a Partita IVA, a card
 * number) into redacted text cells.
 *
 * Fails closed: if any part cannot be parsed or rewritten the whole redaction aborts —
 * emitting the original (unredacted) bytes is never an acceptable fallback.
 */
class OoxmlProcessor(
    private val type: DocumentType,
    private val scanner: DocumentScanner,
) : DocumentProcessor {

    override suspend fun process(
        input: File,
        output: File,
        progress: ProgressReporter,
    ): ProcessResult {
        progress.report(ProcessingStage.READING, 0.05f)
        val isContent = contentSelector(type)
        val summary = SummaryBuilder()

        ZipFile(input).use { zip ->
            val entries = Collections.list(zip.entries())

            // Phase 1 — parse every part we rewrite and collect its redaction units.
            val parsed = LinkedHashMap<String, ParsedPart>()
            for (entry in entries) {
                if (entry.isDirectory) continue
                if (!isContent(entry.name) && entry.name !in REWRITTEN_PARTS && !isAuthorRegistry(entry.name)) continue
                val dom = zip.getInputStream(entry).use { newDocumentBuilder().parse(it) }
                parsed[entry.name] = parsePart(entry.name, dom)
            }
            progress.report(ProcessingStage.DETECTING, 0.35f)

            // One scan across the whole document: cross-part coreference included.
            val units = parsed.values.flatMap { it.units }
            val matchesPerUnit = scanner.scanAll(units.map { it.text })
            progress.report(ProcessingStage.REDACTING, 0.55f)
            for ((unit, matches) in units.zip(matchesPerUnit)) {
                if (matches.isNotEmpty()) summary.add(unit.apply(matches))
            }

            // Phase 2 — write the package: rewritten parts serialised, the rest copied.
            // The embedded thumbnail is dropped outright — it is a rendered image of
            // page one, and would leak the unredacted content wholesale.
            ZipOutputStream(BufferedOutputStream(FileOutputStream(output))).use { zos ->
                val total = entries.size.coerceAtLeast(1)
                entries.forEachIndexed { index, entry ->
                    if (entry.name.matches(THUMBNAIL)) return@forEachIndexed
                    zos.putNextEntry(ZipEntry(entry.name))
                    if (!entry.isDirectory) {
                        val part = parsed[entry.name]
                        if (part != null) {
                            zos.write(serialize(part.dom))
                        } else {
                            zip.getInputStream(entry).use { it.copyTo(zos) }
                        }
                    }
                    zos.closeEntry()
                    progress.report(ProcessingStage.WRITING, 0.6f + 0.38f * (index + 1) / total)
                }
            }
        }
        return ProcessResult(summary.build(), preview = null)
    }

    // ---- Part selection ---------------------------------------------------------

    /** Returns the package parts whose text should be redacted, per format. */
    private fun contentSelector(type: DocumentType): (String) -> Boolean = when (type) {
        DocumentType.WORD -> { name ->
            name == "word/document.xml" ||
                name == "word/footnotes.xml" ||
                name == "word/endnotes.xml" ||
                name == "word/comments.xml" ||
                name.matches(WORD_HEADER_FOOTER)
        }
        DocumentType.EXCEL -> { name ->
            name == "xl/sharedStrings.xml" ||
                name.matches(EXCEL_SHEET) ||
                name.matches(EXCEL_COMMENTS) ||
                name.matches(EXCEL_THREADED_COMMENTS) ||
                name.matches(EXCEL_DRAWING)
        }
        DocumentType.POWERPOINT -> { name ->
            name.matches(PPT_SLIDE) || name.matches(PPT_NOTES) || name.matches(PPT_COMMENTS)
        }
        else -> { _ -> false }
    }

    // ---- Parsing into redaction units ---------------------------------------------

    private fun parsePart(name: String, dom: Document): ParsedPart {
        val units = ArrayList<RedactionUnit>()
        when {
            name == CORE_PROPERTIES -> {
                blankElements(dom, CORE_IDENTITY_FIELDS)
                collectLeafUnits(dom.documentElement, CORE_SCANNED_FIELDS, units)
            }
            name == APP_PROPERTIES -> blankElements(dom, APP_IDENTITY_FIELDS)
            name == CUSTOM_PROPERTIES -> collectLeafUnits(dom.documentElement, names = null, units)
            name == CONTENT_TYPES -> removeElements(dom) { element ->
                element.localName() == "Override" &&
                    element.getAttribute("PartName").startsWith("/docProps/thumbnail")
            }
            name == PACKAGE_RELS -> removeElements(dom) { element ->
                element.localName() == "Relationship" &&
                    element.getAttribute("Target").contains("docProps/thumbnail")
            }
            // Author registries: identity by construction, blanked rather than scanned.
            // Ids are kept so the comments that reference them stay well-formed.
            name == WORD_PEOPLE -> removeElements(dom) { it.localName() == "person" }
            name in PPT_AUTHOR_PARTS || name.matches(EXCEL_PERSONS) ->
                blankAttributes(dom.documentElement, AUTHOR_ATTRIBUTES)
            else -> {
                // Tracked changes and comments carry the author in attributes.
                if (name.startsWith("word/")) blankAttributes(dom.documentElement, TRACK_ATTRIBUTES)
                if (name.matches(EXCEL_COMMENTS)) blankElements(dom, setOf("author"))
                collectTextGroups(dom, units)
                collectLeafUnits(dom.documentElement, LEAF_TEXT_NAMES, units)
                if (name.matches(EXCEL_SHEET)) collectNumericCells(dom, units)
            }
        }
        return ParsedPart(dom, units)
    }

    /** Groups `<t>`-style runs by their paragraph/string container, in document order. */
    private fun collectTextGroups(dom: Document, out: MutableList<RedactionUnit>) {
        val textElements = ArrayList<Element>()
        collectElements(dom.documentElement) { it.localName() in TEXT_NAMES }
            .toCollection(textElements)
        if (textElements.isEmpty()) return

        val groups = LinkedHashSet<Node>()
        for (t in textElements) groups.add(groupRoot(t))
        for (group in groups) {
            val segments = ArrayList<Segment>()
            val builder = StringBuilder()
            buildSegments(group, builder, segments)
            if (builder.isNotEmpty()) out += TextGroupUnit(segments, builder.toString())
        }
    }

    /** Walks a container in document order, recording text runs and whitespace gaps. */
    private fun buildSegments(node: Node, builder: StringBuilder, out: MutableList<Segment>) {
        var child = node.firstChild
        while (child != null) {
            if (child is Element) {
                when (child.localName()) {
                    in TEXT_NAMES -> {
                        val text = child.textContent ?: ""
                        out.add(Segment(child, builder.length, text))
                        builder.append(text)
                    }
                    in GAP_NAMES -> {
                        out.add(Segment(null, builder.length, "\n"))
                        builder.append('\n')
                    }
                    in CONTAINER_NAMES -> Unit // nested container: redacted as its own group
                    else -> buildSegments(child, builder, out)
                }
            }
            child = child.nextSibling
        }
    }

    private fun groupRoot(textElement: Element): Node {
        var node: Node? = textElement.parentNode
        while (node != null) {
            if (node is Element && node.localName() in CONTAINER_NAMES) return node
            node = node.parentNode
        }
        return textElement.parentNode ?: textElement
    }

    /**
     * Collects leaf elements holding direct text — PowerPoint comment bodies, sheet
     * headers/footers, custom metadata values. With `names == null` every non-blank
     * leaf under [root] is taken (used for docProps/custom.xml).
     */
    private fun collectLeafUnits(root: Element, names: Set<String>?, out: MutableList<RedactionUnit>) {
        for (element in collectElements(root) { candidate ->
            (names == null || candidate.localName() in names) && !candidate.hasElementChildren()
        }) {
            val text = element.textContent.orEmpty()
            if (text.isNotBlank() && element.localName() !in TEXT_NAMES) {
                out += TextGroupUnit(listOf(Segment(element, 0, text)), text)
            }
        }
    }

    /** Numeric cells (no formula) whose digit runs may be validated PII. */
    private fun collectNumericCells(dom: Document, out: MutableList<RedactionUnit>) {
        for (cell in collectElements(dom.documentElement) { it.localName() == "c" }) {
            val cellType = cell.getAttribute("t")
            if (cellType.isNotEmpty() && cellType != "n") continue
            var value: Element? = null
            var hasFormula = false
            var child = cell.firstChild
            while (child != null) {
                when ((child as? Element)?.localName()) {
                    "f" -> hasFormula = true
                    "v" -> value = child as Element
                }
                child = child.nextSibling
            }
            val digits = value?.textContent?.trim() ?: continue
            if (!hasFormula && digits.length in 6..20 && digits.all { it.isDigit() }) {
                out += NumericCellUnit(cell, digits)
            }
        }
    }

    // ---- Redaction units ------------------------------------------------------------

    /** One scannable text with the knowledge of how to redact itself in the DOM. */
    private interface RedactionUnit {
        val text: String

        /** Applies [matches], returning the ones actually redacted (for the summary). */
        fun apply(matches: List<PiiMatch>): List<PiiMatch>
    }

    /** A run of original text mapped to its element, or a whitespace gap (`node == null`). */
    private class Segment(val node: Node?, val start: Int, val text: String)

    private class TextGroupUnit(
        private val segments: List<Segment>,
        override val text: String,
    ) : RedactionUnit {

        override fun apply(matches: List<PiiMatch>): List<PiiMatch> {
            for (segment in segments) {
                val node = segment.node ?: continue
                val segmentEnd = segment.start + segment.text.length
                val overlapping = matches.filter { it.start < segmentEnd && segment.start < it.end }
                if (overlapping.isEmpty()) continue

                val local = overlapping.map {
                    PiiMatch(
                        start = maxOf(it.start, segment.start) - segment.start,
                        end = minOf(it.end, segmentEnd) - segment.start,
                        type = it.type,
                    )
                }
                node.textContent = Redactor.redact(segment.text, local)
            }
            return matches
        }
    }

    /**
     * A numeric spreadsheet cell. Redacted only when a match covers the whole value
     * (a validated P.IVA, card or mobile number — never a partial digit run), by
     * converting the cell to an inline string of block characters.
     */
    private class NumericCellUnit(
        private val cell: Element,
        private val value: String,
    ) : RedactionUnit {

        override val text: String get() = value

        override fun apply(matches: List<PiiMatch>): List<PiiMatch> {
            val full = matches.firstOrNull { it.start == 0 && it.end == value.length }
                ?: return emptyList()

            while (cell.firstChild != null) cell.removeChild(cell.firstChild)
            cell.setAttribute("t", "inlineStr")
            val doc = cell.ownerDocument
            val inlineString = doc.createElementNS(cell.namespaceURI, qualify(cell, "is"))
            val run = doc.createElementNS(cell.namespaceURI, qualify(cell, "t"))
            run.textContent = Redactor.BLOCK.toString().repeat(value.length)
            inlineString.appendChild(run)
            cell.appendChild(inlineString)
            return listOf(full)
        }

        private fun qualify(context: Element, local: String): String =
            context.prefix?.let { "$it:$local" } ?: local
    }

    private class ParsedPart(val dom: Document, val units: List<RedactionUnit>)

    // ---- DOM helpers -------------------------------------------------------------------

    private fun blankElements(dom: Document, names: Set<String>) {
        for (element in collectElements(dom.documentElement) { it.localName() in names }) {
            element.textContent = ""
        }
    }

    /** Empties every attribute whose local name is in [names], on [root] and below. */
    private fun blankAttributes(root: Element, names: Set<String>) {
        for (element in collectElements(root) { it.hasAttributes() }) {
            val attributes = element.attributes
            for (i in 0 until attributes.length) {
                val attribute = attributes.item(i)
                val local = attribute.localName ?: attribute.nodeName.substringAfterLast(':')
                if (local in names) attribute.nodeValue = ""
            }
        }
    }

    private fun isAuthorRegistry(name: String): Boolean =
        name == WORD_PEOPLE || name in PPT_AUTHOR_PARTS || name.matches(EXCEL_PERSONS)

    private fun removeElements(dom: Document, predicate: (Element) -> Boolean) {
        for (element in collectElements(dom.documentElement, predicate)) {
            element.parentNode?.removeChild(element)
        }
    }

    private fun collectElements(root: Element, predicate: (Element) -> Boolean): List<Element> {
        val found = ArrayList<Element>()
        fun walk(node: Node) {
            if (node is Element && predicate(node)) found.add(node)
            var child = node.firstChild
            while (child != null) {
                walk(child)
                child = child.nextSibling
            }
        }
        walk(root)
        return found
    }

    private fun Element.hasElementChildren(): Boolean {
        var child = firstChild
        while (child != null) {
            if (child is Element) return true
            child = child.nextSibling
        }
        return false
    }

    private fun newDocumentBuilder(): DocumentBuilder {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.isExpandEntityReferences = false
        // Harden against XML external entity (XXE) attacks from untrusted documents.
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        return factory.newDocumentBuilder()
    }

    private fun serialize(document: Document): ByteArray {
        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no")
            setOutputProperty(OutputKeys.INDENT, "no")
            setOutputProperty(OutputKeys.STANDALONE, "yes")
        }
        val out = ByteArrayOutputStream()
        transformer.transform(DOMSource(document), StreamResult(out))
        return out.toByteArray()
    }

    private companion object {
        fun Node.localName(): String = localName ?: nodeName.substringAfterLast(':')

        /** Text-bearing run elements. `delText` carries Word tracked-change deletions. */
        val TEXT_NAMES = setOf("t", "delText")

        /** Elements that group runs into a single logical text unit. */
        val CONTAINER_NAMES = setOf("p", "si", "is", "text")

        /** Run-level elements that represent whitespace between text runs. */
        val GAP_NAMES = setOf("br", "tab", "cr")

        /** Leaf elements with direct text: PPT comments, Excel headers/footers. */
        val LEAF_TEXT_NAMES = setOf(
            "text", "oddHeader", "evenHeader", "firstHeader", "oddFooter", "evenFooter", "firstFooter",
        )

        const val CORE_PROPERTIES = "docProps/core.xml"
        const val APP_PROPERTIES = "docProps/app.xml"
        const val CUSTOM_PROPERTIES = "docProps/custom.xml"
        const val CONTENT_TYPES = "[Content_Types].xml"
        const val PACKAGE_RELS = "_rels/.rels"

        /** Parts rewritten for every format, on top of the format's content parts. */
        val REWRITTEN_PARTS = setOf(
            CORE_PROPERTIES, APP_PROPERTIES, CUSTOM_PROPERTIES, CONTENT_TYPES, PACKAGE_RELS,
        )

        val THUMBNAIL = Regex("""docProps/thumbnail\.[A-Za-z0-9]+""")

        /** Metadata that identifies a person by construction: always blanked. */
        val CORE_IDENTITY_FIELDS = setOf("creator", "lastModifiedBy")
        val APP_IDENTITY_FIELDS = setOf("Company", "Manager")

        /** Free-text metadata: scanned like any other content. */
        val CORE_SCANNED_FIELDS = setOf("title", "subject", "description", "keywords", "category")

        /** Author name attributes on tracked changes and Word/Excel comments. */
        val TRACK_ATTRIBUTES = setOf("author", "initials")

        /** Identity attributes in the author registries (names, cloud account ids). */
        val AUTHOR_ATTRIBUTES = setOf("name", "initials", "displayName", "userId", "providerId")

        const val WORD_PEOPLE = "word/people.xml"

        /** Classic and modern PowerPoint comment-author registries. */
        val PPT_AUTHOR_PARTS = setOf("ppt/commentAuthors.xml", "ppt/authors.xml")

        val WORD_HEADER_FOOTER = Regex("""word/(header|footer)\d+\.xml""")
        val EXCEL_SHEET = Regex("""xl/worksheets/sheet\d+\.xml""")
        val EXCEL_COMMENTS = Regex("""xl/comments\d+\.xml""")
        val EXCEL_THREADED_COMMENTS = Regex("""xl/threadedComments/threadedComment\d*\.xml""")
        val EXCEL_PERSONS = Regex("""xl/persons/person\d*\.xml""")
        val EXCEL_DRAWING = Regex("""xl/drawings/drawing\d+\.xml""")
        val PPT_SLIDE = Regex("""ppt/slides/slide\d+\.xml""")
        val PPT_NOTES = Regex("""ppt/notesSlides/notesSlide\d+\.xml""")
        /** Both `comment1.xml` and the modern `modernComment_*.xml` live under this folder. */
        val PPT_COMMENTS = Regex("""ppt/comments/[^/]+\.xml""")
    }
}
