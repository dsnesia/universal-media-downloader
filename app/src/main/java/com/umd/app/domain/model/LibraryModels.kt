package com.umd.app.domain.model

enum class LibraryCategory(val label: String) {
    ALL("All Files"),
    VIDEOS("Videos"),
    MUSIC("Music"),
    DOWNLOADS("Downloads")
}

enum class LibrarySort(val label: String) {
    DATE_DESC("Terbaru"),
    NAME_ASC("Nama A-Z"),
    SIZE_DESC("Ukuran Terbesar")
}

data class LibraryItem(
    val id: Long,
    val contentUri: String,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val category: LibraryCategory,
    val resolution: String?,
    val bitrateKbps: Int?,
    val durationMs: Long?,
    val dateModifiedSec: Long,
    val relativePath: String?
)
