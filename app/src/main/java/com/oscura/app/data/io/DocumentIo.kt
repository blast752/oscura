package com.oscura.app.data.io

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.oscura.app.R
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** All file/URI plumbing: importing the picked document, exporting, sharing, and camera capture. */
object DocumentIo {

    private const val INPUT_DIR = "inputs"
    private const val OUTPUT_DIR = "outputs"
    private const val CAPTURE_DIR = "captures"

    fun displayName(context: Context, uri: Uri): String? {
        context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)
                }
            }
        return uri.lastPathSegment
    }

    fun mimeType(context: Context, uri: Uri): String? = context.contentResolver.getType(uri)

    /** Copies the picked document into private cache storage so processing has a real [File]. */
    fun importToCache(context: Context, uri: Uri): File {
        val directory = File(context.cacheDir, INPUT_DIR).apply { mkdirs() }
        val name = sanitize(displayName(context, uri) ?: "documento")
        val file = File(directory, "${System.currentTimeMillis()}_$name")
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Impossibile aprire il documento selezionato." }
            FileOutputStream(file).use { input.copyTo(it) }
        }
        return file
    }

    fun outputFile(context: Context, baseName: String, extension: String, redacted: Boolean = true): File {
        val directory = File(context.cacheDir, OUTPUT_DIR).apply { mkdirs() }
        val suffix = if (redacted) context.getString(R.string.suffix_redacted) else ""
        val safe = sanitize(baseName.ifBlank { "documento" })
        return File(directory, "$safe$suffix.$extension")
    }

    fun newCaptureFile(context: Context): File {
        val directory = File(context.cacheDir, CAPTURE_DIR).apply { mkdirs() }
        return File(directory, "scatto_${System.currentTimeMillis()}.jpg")
    }

    /** A private input-cache file for documents the app produces itself (e.g. scans). */
    fun scratchInputFile(context: Context, name: String): File {
        val directory = File(context.cacheDir, INPUT_DIR).apply { mkdirs() }
        return File(directory, "${System.currentTimeMillis()}_${sanitize(name)}")
    }

    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun saveTo(context: Context, source: File, destination: Uri) {
        context.contentResolver.openOutputStream(destination).use { output ->
            requireNotNull(output) { "Impossibile salvare il file." }
            FileInputStream(source).use { it.copyTo(output) }
        }
    }

    fun shareIntent(context: Context, file: File, mimeType: String): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uriFor(context, file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    fun baseNameWithoutExtension(name: String?): String =
        (name ?: "documento").substringBeforeLast('.')

    private fun sanitize(name: String): String =
        name.replace(Regex("""[^A-Za-z0-9._ \-]"""), "_").take(80)
}
