package com.oscura.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.oscura.app.R
import com.oscura.app.data.DocumentType
import com.oscura.app.data.LexiconRepository
import com.oscura.app.data.PreferencesStore
import com.oscura.app.data.io.DocumentIo
import com.oscura.app.data.processing.ProcessingStage
import com.oscura.app.data.processing.RedactionService
import com.oscura.app.data.scan.ScanComposer
import com.oscura.app.data.scan.ScanEnhancer
import com.oscura.app.data.scan.ScanOutputFormat
import com.oscura.app.data.scan.ScanPage
import com.oscura.app.domain.pii.PiiType
import com.oscura.app.domain.pii.SummaryBuilder
import com.oscura.app.domain.scan.Quad
import com.oscura.app.domain.scan.ScanFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Orchestrates the redaction flow and exposes a single [RedactUiState] to the UI.
 * Lexicons load lazily off the main thread and are cached; the OCR client is reused.
 *
 * The camera **scan session** (pages, corners, filter) lives here too: every mutation
 * happens on the main thread, while quad detection, preview rendering and composition
 * run on background dispatchers with stale results discarded. The session is mirrored
 * into [SavedStateHandle]: launching the system camera routinely gets this process
 * killed on low-RAM devices, and the captured pages must survive that round trip.
 */
class RedactViewModel(
    application: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(application) {

    private val service = RedactionService(LexiconRepository(application))
    private val preferences = PreferencesStore(application)
    private val enhancer = ScanEnhancer()
    private val composer = ScanComposer(enhancer)

    private val _state = MutableStateFlow<RedactUiState>(RedactUiState.Idle)
    val state = _state.asStateFlow()

    private val _config = MutableStateFlow(
        HomeConfig(
            mode = RedactionMode.ONE_CLICK,
            presetTypes = preferences.loadPreset(),
            customTypes = PiiType.selectable.toSet(),
            customTerms = preferences.loadCustomTerms(),
        ),
    )
    val config = _config.asStateFlow()

    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    private var job: Job? = null
    private var output: File? = null
    private var outputMime: String = "application/octet-stream"

    val suggestedFileName: String? get() = output?.name

    // ---- Configuration -----------------------------------------------------------

    fun setMode(mode: RedactionMode) = _config.update { it.copy(mode = mode) }

    /** Toggles a category in the set the current mode edits (persisting the one-click preset). */
    fun toggleType(type: PiiType) = _config.update { current ->
        if (current.mode == RedactionMode.ONE_CLICK) {
            val updated = current.presetTypes.toggled(type)
            preferences.savePreset(updated)
            current.copy(presetTypes = updated)
        } else {
            current.copy(customTypes = current.customTypes.toggled(type))
        }
    }

    /** Selects or clears all categories for the set the current mode edits. */
    fun setAllTypes(enabled: Boolean) = _config.update { current ->
        val all = if (enabled) PiiType.selectable.toSet() else emptySet()
        if (current.mode == RedactionMode.ONE_CLICK) {
            preferences.savePreset(all)
            current.copy(presetTypes = all)
        } else {
            current.copy(customTypes = all)
        }
    }

    fun addCustomTerm(term: String) = _config.update { current ->
        val cleaned = term.trim()
        if (cleaned.length < 2 || current.customTerms.any { it.equals(cleaned, ignoreCase = true) }) {
            return@update current
        }
        val updated = (current.customTerms + cleaned).sortedBy { it.lowercase() }
        preferences.saveCustomTerms(updated)
        current.copy(customTerms = updated)
    }

    fun removeCustomTerm(term: String) = _config.update { current ->
        val updated = current.customTerms - term
        preferences.saveCustomTerms(updated)
        current.copy(customTerms = updated)
    }

    private fun Set<PiiType>.toggled(type: PiiType): Set<PiiType> =
        if (type in this) this - type else this + type

    // ---- Document intake -----------------------------------------------------------

    fun onDocumentPicked(uri: Uri) = runExclusive {
        val context = getApplication<Application>()
        val name = withContext(Dispatchers.IO) { DocumentIo.displayName(context, uri) } ?: "documento"
        val mime = withContext(Dispatchers.IO) { DocumentIo.mimeType(context, uri) }
        val type = DocumentType.detect(mime, name)
        if (type == null) {
            _state.value = RedactUiState.Failure(R.string.error_unsupported)
            return@runExclusive
        }
        if (type == DocumentType.IMAGE) {
            // A photo gets the full scan treatment: crop, enhance, format choice,
            // and only then the decision to redact or keep.
            importGalleryPage(uri, name)
            return@runExclusive
        }
        _state.value = RedactUiState.Processing(ProcessingStage.READING, 0f, name)
        val input = withContext(Dispatchers.IO) { DocumentIo.importToCache(context, uri) }
        redact(type, input, name)
    }

    // ---- Scan session ----------------------------------------------------------------

    private val scanPages = mutableListOf<ScanPage>()
    private val scanThumbnails = HashMap<Long, android.graphics.Bitmap>()
    private var scanFilter = ScanFilter.DOCUMENT
    private var scanFormat = preferences.loadScanFormat()
    private var scanIndex = 0
    private var pendingCapture: File? = null
    private var previewJob: Job? = null
    private var thumbnailsJob: Job? = null

    // Page renders decode + warp + filter with no internal cancellation points, so a
    // cancelled job still runs to completion once started. These single-slot lanes keep
    // a burst of corner edits from stacking heavy renders: at most one runs per lane,
    // and superseded jobs (already cancelled) die at the withContext suspension point
    // before touching any pixels.
    private val previewLane = Dispatchers.Default.limitedParallelism(1)
    private val thumbnailLane = Dispatchers.Default.limitedParallelism(1)

    /** Creates the capture target and returns the content Uri for the camera. */
    fun prepareScanCapture(): Uri {
        val context = getApplication<Application>()
        val file = DocumentIo.newCaptureFile(context)
        pendingCapture = file
        persistScanSession()
        return DocumentIo.uriFor(context, file)
    }

    fun onScanCaptured(success: Boolean) {
        val capture = pendingCapture ?: return
        pendingCapture = null
        persistScanSession()
        if (!success) {
            deleteQuietly(capture)
            // The review stayed on screen while the camera ran: keep its previews alive.
            if (scanPages.isEmpty()) {
                _state.value = RedactUiState.Idle
            } else {
                publishScan(keepOriginal = true, keepProcessed = true)
            }
            return
        }
        _state.value = RedactUiState.Processing(ProcessingStage.READING, 0.3f, capture.name)
        viewModelScope.launch {
            val quad = withContext(Dispatchers.Default) {
                runCatching { enhancer.detectQuad(capture) }.getOrDefault(Quad.inset())
            }
            scanPages += ScanPage(id = System.nanoTime(), capture = capture, quad = quad)
            scanIndex = scanPages.lastIndex
            persistScanSession()
            publishScan()
            renderCurrentPreview()
            refreshThumbnails(listOf(scanPages.last()))
        }
    }

    fun selectScanPage(index: Int) {
        if (index !in scanPages.indices || index == scanIndex) return
        scanIndex = index
        publishScan()
        renderCurrentPreview()
    }

    /** Commits a corner edit (called at drag end, not per-frame). */
    fun updateScanQuad(quad: Quad) {
        val page = scanPages.getOrNull(scanIndex) ?: return
        if (!quad.isConvex()) return
        scanPages[scanIndex] = page.copy(quad = quad)
        publishScan(keepOriginal = true)
        renderCurrentPreview(renderOriginal = false)
        refreshThumbnails(listOf(scanPages[scanIndex]))
    }

    fun rotateScanPage() {
        val page = scanPages.getOrNull(scanIndex) ?: return
        scanPages[scanIndex] = page.copy(rotation = (page.rotation + 1) % 4, quad = page.quad.rotated90())
        persistScanSession()
        publishScan()
        renderCurrentPreview()
        refreshThumbnails(listOf(scanPages[scanIndex]))
    }

    fun setScanFilter(filter: ScanFilter) {
        if (filter == scanFilter) return
        scanFilter = filter
        persistScanSession()
        publishScan(keepOriginal = true)
        renderCurrentPreview(renderOriginal = false)
        refreshThumbnails(scanPages.toList())
    }

    /** Remembers the chosen single-page export container (JPG or PDF) across sessions. */
    fun setScanFormat(format: ScanOutputFormat) {
        if (format == scanFormat) return
        scanFormat = format
        preferences.saveScanFormat(format)
        // Only the export container changed: both previews stay valid.
        publishScan(keepOriginal = true, keepProcessed = true)
    }

    /** Imports a gallery image as a new page of the current (or a fresh) scan session. */
    fun addGalleryPage(uri: Uri) = runExclusive { importGalleryPage(uri) }

    private suspend fun importGalleryPage(uri: Uri, displayName: String? = null) {
        val context = getApplication<Application>()
        val name = displayName
            ?: withContext(Dispatchers.IO) { DocumentIo.displayName(context, uri) }
            ?: "foto"
        _state.value = RedactUiState.Processing(ProcessingStage.READING, 0.3f, name)
        try {
            val file = withContext(Dispatchers.IO) { DocumentIo.importToCache(context, uri) }
            val quad = withContext(Dispatchers.Default) {
                runCatching { enhancer.detectQuad(file) }.getOrDefault(Quad.inset())
            }
            withContext(Dispatchers.Main) {
                scanPages += ScanPage(id = System.nanoTime(), capture = file, quad = quad)
                scanIndex = scanPages.lastIndex
                persistScanSession()
                publishScan()
                renderCurrentPreview()
                refreshThumbnails(listOf(scanPages.last()))
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            // A bad image added to a running session must not tear the session down.
            if (scanPages.isEmpty()) throw error
            _messages.emit(R.string.error_read_failed)
            withContext(Dispatchers.Main) {
                // The screen went through Processing, so the kept previews are gone:
                // republish and render the current page again.
                publishScan()
                renderCurrentPreview()
            }
        }
    }

    fun removeScanPage(index: Int) {
        val page = scanPages.getOrNull(index) ?: return
        scanPages.removeAt(index)
        scanThumbnails.remove(page.id)
        deleteQuietly(page.capture)
        if (scanPages.isEmpty()) {
            discardScan()
            return
        }
        scanIndex = scanIndex.coerceAtMost(scanPages.lastIndex)
        persistScanSession()
        publishScan()
        renderCurrentPreview()
    }

    fun discardScan() {
        val leftovers = scanPages.map { it.capture }
        clearScanSession()
        viewModelScope.launch(Dispatchers.IO) { leftovers.forEach { runCatching(it::delete) } }
        _state.value = RedactUiState.Idle
    }

    /** Composes the reviewed pages and either redacts the result or keeps it as-is. */
    fun confirmScan(redact: Boolean) {
        if (scanPages.isEmpty()) return
        val pages = scanPages.toList()
        val filter = scanFilter
        // The chosen container applies to single pages; several pages can only be a PDF.
        val format = if (pages.size > 1) ScanOutputFormat.PDF else scanFormat
        clearScanSession()

        val context = getApplication<Application>()
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val baseName = "scansione_$timestamp"
        val displayName = "$baseName.${format.extension}"

        runExclusive {
            try {
                _state.value = RedactUiState.Processing(ProcessingStage.WRITING, 0.05f, displayName)
                if (redact) {
                    val composed = DocumentIo.scratchInputFile(context, displayName)
                    withContext(Dispatchers.Default) {
                        composer.compose(pages, filter, format, composed) { done ->
                            _state.value = RedactUiState.Processing(ProcessingStage.WRITING, 0.3f * done, displayName)
                        }
                    }
                    val type = if (format == ScanOutputFormat.PDF) DocumentType.PDF else DocumentType.IMAGE
                    redact(type, composed, displayName)
                } else {
                    val out = DocumentIo.outputFile(context, baseName, format.extension, redacted = false)
                    val composed = withContext(Dispatchers.Default) {
                        composer.compose(pages, filter, format, out) { done ->
                            _state.value = RedactUiState.Processing(ProcessingStage.WRITING, 0.05f + 0.9f * done, out.name)
                        }
                    }
                    output = out
                    outputMime = composed.mimeType
                    _state.value = RedactUiState.Success(
                        summary = SummaryBuilder().build(),
                        preview = composed.preview,
                        outputName = out.name,
                        redacted = false,
                    )
                }
            } finally {
                // The captures are the unprocessed originals: gone whatever the outcome.
                withContext(NonCancellable + Dispatchers.IO) {
                    pages.forEach { runCatching { it.capture.delete() } }
                }
            }
        }
    }

    private fun publishScan(keepOriginal: Boolean = false, keepProcessed: Boolean = false) {
        if (scanPages.isEmpty()) return
        val previous = _state.value as? RedactUiState.ScanReview
        _state.value = RedactUiState.ScanReview(
            pages = scanPages.map { ScanPageUi(it.id, scanThumbnails[it.id]) },
            currentIndex = scanIndex,
            quad = scanPages[scanIndex].quad,
            filter = scanFilter,
            format = scanFormat,
            original = if (keepOriginal) previous?.original else null,
            processed = if (keepProcessed) previous?.processed else null,
        )
    }

    /**
     * Renders what the review screen needs, cheapest first: the upright photo for the
     * corner editor, then the warped + filtered result. Stale completions (the page,
     * corners or filter changed meanwhile) are dropped.
     */
    private fun renderCurrentPreview(renderOriginal: Boolean = true) {
        val page = scanPages.getOrNull(scanIndex) ?: return
        val filter = scanFilter
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            if (renderOriginal) {
                val original = withContext(previewLane) {
                    runCatching { enhancer.renderOriginal(page, PREVIEW_MAX_DIM) }.getOrNull()
                }
                if (original != null && isCurrent(page, filter)) {
                    _state.update { if (it is RedactUiState.ScanReview) it.copy(original = original) else it }
                }
            }
            val processed = withContext(previewLane) {
                runCatching { enhancer.render(page, filter, PREVIEW_MAX_DIM) }.getOrNull()
            }
            if (processed != null && isCurrent(page, filter)) {
                _state.update { if (it is RedactUiState.ScanReview) it.copy(processed = processed) else it }
            }
        }
    }

    private fun isCurrent(page: ScanPage, filter: ScanFilter): Boolean =
        scanPages.getOrNull(scanIndex)?.let {
            it.id == page.id && it.quad == page.quad && it.rotation == page.rotation && scanFilter == filter
        } ?: false

    private fun refreshThumbnails(pages: List<ScanPage>) {
        val filter = scanFilter
        val previous = thumbnailsJob
        thumbnailsJob = viewModelScope.launch {
            previous?.cancel()
            for (page in pages) {
                val thumbnail = withContext(thumbnailLane) {
                    runCatching { enhancer.render(page, filter, THUMBNAIL_MAX_DIM) }.getOrNull()
                } ?: continue
                scanThumbnails[page.id] = thumbnail
                _state.update { current ->
                    if (current is RedactUiState.ScanReview) {
                        current.copy(pages = current.pages.map { if (it.id == page.id) it.copy(thumbnail = thumbnail) else it })
                    } else {
                        current
                    }
                }
            }
        }
    }

    private fun clearScanSession() {
        previewJob?.cancel()
        thumbnailsJob?.cancel()
        pendingCapture = null
        scanPages.clear()
        scanThumbnails.clear()
        scanIndex = 0
        scanFilter = ScanFilter.DOCUMENT
        scanFormat = preferences.loadScanFormat()
        persistScanSession()
    }

    // ---- Session persistence -------------------------------------------------------

    /** What survives process death: capture paths, rotations, filter, pending shot. */
    private fun persistScanSession() {
        savedState[KEY_SCAN_PAGES] = ArrayList(scanPages.map { it.capture.absolutePath })
        savedState[KEY_SCAN_ROTATIONS] = ArrayList(scanPages.map { it.rotation })
        savedState[KEY_SCAN_FILTER] = scanFilter.name
        savedState[KEY_PENDING_CAPTURE] = pendingCapture?.absolutePath
    }

    /**
     * Rebuilds the session recorded by [persistScanSession]. Corner edits are not
     * persisted: pages come back with a placeholder crop and [redetectQuads] restores
     * the automatic one, exactly as after a fresh capture.
     */
    private fun restoreScanSession() {
        pendingCapture = savedState.get<String>(KEY_PENDING_CAPTURE)?.let(::File)?.takeIf(File::exists)
        savedState.get<String>(KEY_SCAN_FILTER)?.let { name ->
            scanFilter = runCatching { ScanFilter.valueOf(name) }.getOrDefault(scanFilter)
        }
        val paths = savedState.get<ArrayList<String>>(KEY_SCAN_PAGES).orEmpty()
        val rotations = savedState.get<ArrayList<Int>>(KEY_SCAN_ROTATIONS).orEmpty()
        val pages = paths.mapIndexedNotNull { index, path ->
            File(path).takeIf(File::exists)?.let { file ->
                ScanPage(
                    id = System.nanoTime() + index,
                    capture = file,
                    quad = Quad.inset(),
                    rotation = rotations.getOrElse(index) { 0 },
                )
            }
        }
        if (pages.isEmpty()) return
        scanPages += pages
        scanIndex = scanPages.lastIndex
        publishScan()
        renderCurrentPreview()
        refreshThumbnails(pages)
        redetectQuads(pages)
    }

    /** Re-runs edge detection on restored pages, skipping any the user touched meanwhile. */
    private fun redetectQuads(pages: List<ScanPage>) {
        viewModelScope.launch {
            for (page in pages) {
                var detected = withContext(Dispatchers.Default) {
                    runCatching { enhancer.detectQuad(page.capture) }.getOrDefault(Quad.inset())
                }
                if (detected == Quad.inset()) continue
                // Detection sees the unrotated capture; align it with the page's turns.
                repeat(page.rotation) { detected = detected.rotated90() }

                val index = scanPages.indexOfFirst { it.id == page.id }
                if (index < 0) continue
                val current = scanPages[index]
                if (current.quad != Quad.inset() || current.rotation != page.rotation) continue

                scanPages[index] = current.copy(quad = detected)
                if (index == scanIndex) {
                    publishScan(keepOriginal = true)
                    renderCurrentPreview(renderOriginal = false)
                }
                refreshThumbnails(listOf(scanPages[index]))
            }
        }
    }

    init {
        restoreScanSession()
    }

    private fun deleteQuietly(file: File) {
        viewModelScope.launch(Dispatchers.IO) { runCatching(file::delete) }
    }

    // ---- Output ------------------------------------------------------------------------

    fun shareIntent(): Intent? {
        val file = output ?: return null
        return DocumentIo.shareIntent(getApplication(), file, outputMime)
    }

    fun saveTo(uri: Uri) {
        val file = output ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val message = runCatching { DocumentIo.saveTo(getApplication(), file, uri) }
                .fold(onSuccess = { R.string.result_saved }, onFailure = { R.string.error_generic })
            _messages.emit(message)
        }
    }

    fun reset() {
        job?.cancel()
        output = null
        if (scanPages.isNotEmpty()) {
            discardScan()
            return
        }
        _state.value = RedactUiState.Idle
    }

    override fun onCleared() {
        service.close()
    }

    // ---- Pipeline --------------------------------------------------------------------------

    private suspend fun redact(type: DocumentType, input: File, displayName: String) {
        val context = getApplication<Application>()
        val extension = DocumentType.outputExtension(type, displayName)
        val out = DocumentIo.outputFile(context, DocumentIo.baseNameWithoutExtension(displayName), extension)

        val configuration = _config.value
        try {
            val result = withContext(Dispatchers.Default) {
                service.redact(
                    type = type,
                    input = input,
                    output = out,
                    enabledTypes = configuration.activeTypes,
                    customTerms = configuration.customTerms,
                ) { stage, fraction ->
                    _state.value = RedactUiState.Processing(stage, fraction, displayName)
                }
            }
            output = out
            outputMime = DocumentType.mimeType(type, extension)
            _state.value = RedactUiState.Success(result.summary, result.preview, out.name)
        } catch (error: Throwable) {
            // Never leave a partially written output behind on failure or cancellation.
            withContext(NonCancellable + Dispatchers.IO) { runCatching { out.delete() } }
            throw error
        } finally {
            // The cached input is a copy of the user's original document, PII and all:
            // delete it whatever the outcome — even if the job was cancelled mid-flight.
            withContext(NonCancellable + Dispatchers.IO) { runCatching { input.delete() } }
        }
    }

    private fun runExclusive(block: suspend () -> Unit) {
        job?.cancel()
        job = viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                _state.value = RedactUiState.Failure(messageFor(error))
            }
        }
    }

    private fun messageFor(error: Throwable): Int = when (error) {
        is SecurityException -> R.string.error_pdf_protected
        is IOException -> R.string.error_read_failed
        else -> R.string.error_generic
    }

    private companion object {
        const val PREVIEW_MAX_DIM = 1600
        const val THUMBNAIL_MAX_DIM = 360

        const val KEY_SCAN_PAGES = "scan_pages"
        const val KEY_SCAN_ROTATIONS = "scan_rotations"
        const val KEY_SCAN_FILTER = "scan_filter"
        const val KEY_PENDING_CAPTURE = "pending_capture"
    }
}
