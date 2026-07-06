package com.oscura.app.data

import java.util.Locale

/** The kinds of input the app can redact, plus the format metadata each one needs. */
enum class DocumentType {
    PLAIN_TEXT,
    WORD,
    EXCEL,
    POWERPOINT,
    PDF,
    IMAGE;

    companion object {
        /** MIME filter offered to the system document picker. */
        val PICKER_MIME_TYPES = arrayOf(
            "text/plain",
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "image/*",
        )

        private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp")
        private val TEXT_EXT = setOf("txt", "text", "log", "csv", "md")

        /** Resolves a type from the picker's MIME type and/or the file name extension. */
        fun detect(mimeType: String?, fileName: String?): DocumentType? {
            val ext = fileName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
            when (ext) {
                "docx" -> return WORD
                "xlsx" -> return EXCEL
                "pptx" -> return POWERPOINT
                "pdf" -> return PDF
            }
            if (ext in IMAGE_EXT) return IMAGE
            if (ext in TEXT_EXT) return PLAIN_TEXT

            val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
            return when {
                mime == "application/pdf" -> PDF
                "wordprocessingml" in mime -> WORD
                "spreadsheetml" in mime -> EXCEL
                "presentationml" in mime -> POWERPOINT
                mime.startsWith("image/") -> IMAGE
                mime.startsWith("text/") -> PLAIN_TEXT
                else -> null
            }
        }

        /** Output extension: identical to the input, but images normalise to an encodable format. */
        fun outputExtension(type: DocumentType, inputName: String?): String {
            val ext = inputName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
            return when (type) {
                PLAIN_TEXT -> if (ext in TEXT_EXT) ext else "txt"
                WORD -> "docx"
                EXCEL -> "xlsx"
                POWERPOINT -> "pptx"
                PDF -> "pdf"
                IMAGE -> if (ext == "png") "png" else "jpg"
            }
        }

        /** MIME type used when sharing or saving the redacted output. */
        fun mimeType(type: DocumentType, outputExtension: String): String = when (type) {
            PLAIN_TEXT -> "text/plain"
            WORD -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            EXCEL -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            POWERPOINT -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            PDF -> "application/pdf"
            IMAGE -> if (outputExtension == "png") "image/png" else "image/jpeg"
        }
    }
}
