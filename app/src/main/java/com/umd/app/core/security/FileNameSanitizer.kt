package com.umd.app.core.security

/**
 * Sanitizes file names and playlist folder names to prevent path traversal and invalid characters.
 */
object FileNameSanitizer {

    private val invalidCharsRegex = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
    private val multiSpaceRegex = Regex("""\s+""")

    fun sanitizeBaseName(raw: String, fallback: String = "media", maxLength: Int = 100): String {
        val cleaned = raw
            .replace("..", "_")
            .replace(invalidCharsRegex, "_")
            .replace(multiSpaceRegex, " ")
            .trim(' ', '.', '_')

        if (cleaned.isEmpty()) return fallback
        return cleaned.take(maxLength).trim(' ', '.', '_').ifEmpty { fallback }
    }

    fun buildFileName(
        pattern: String,
        index: Int?,
        title: String,
        extension: String
    ): String {
        val safeTitle = sanitizeBaseName(title)
        val safeExt = extension.lowercase().trimStart('.').ifBlank { "bin" }
        val indexStr = index?.let { String.format("%02d", it) } ?: ""

        val base = pattern
            .replace("{index}", indexStr)
            .replace("{title}", safeTitle)
            .replace(Regex("^[-_\\s]+"), "")
            .trim()

        val finalBase = sanitizeBaseName(base.ifBlank { safeTitle }, maxLength = 120)
        return "$finalBase.$safeExt"
    }

    fun resolveUniqueName(candidate: String, existingNames: Set<String>): String {
        if (candidate !in existingNames) return candidate
        val dotIdx = candidate.lastIndexOf('.')
        val stem = if (dotIdx > 0) candidate.substring(0, dotIdx) else candidate
        val ext = if (dotIdx > 0) candidate.substring(dotIdx) else ""

        var counter = 1
        while (counter < 10_000) {
            val next = "$stem ($counter)$ext"
            if (next !in existingNames) return next
            counter++
        }
        return "${stem}_${System.currentTimeMillis()}$ext"
    }
}
