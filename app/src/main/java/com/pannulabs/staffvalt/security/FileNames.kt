package com.pannulabs.staffvalt.security

/** Helpers for file names and MIME types. Kept free of Android classes so it can be unit tested. */
object FileNames {
    fun safe(name: String, maxLength: Int = 80): String {
        val cleaned = name.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim('.', ' ')
        return cleaned.take(maxLength).ifBlank { "document" }
    }

    fun extensionFor(mime: String?): String = when (mime) {
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/heic" -> "heic"
        "application/pdf" -> "pdf"
        "application/msword" -> "doc"
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
        "text/plain" -> "txt"
        else -> "bin"
    }

    /** Name used on Google Drive, e.g. "Passport (PERSONAL).pdf". Keeps the original extension when known. */
    fun driveName(title: String, category: String, originalName: String?, mime: String?): String {
        val originalExt = originalName?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() && it.length <= 5 }
        val ext = originalExt ?: extensionFor(mime)
        return "${safe(title, 60)} ($category).$ext"
    }
}
