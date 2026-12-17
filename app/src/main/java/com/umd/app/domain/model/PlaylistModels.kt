package com.umd.app.domain.model

enum class PlaylistQualityMode {
    APPLY_TO_ALL,
    INDIVIDUAL
}

data class PlaylistItemSelection(
    val index: Int,
    val mediaInfo: MediaInfo,
    val isSelected: Boolean = mediaInfo.status == AnalysisStatus.SUPPORTED,
    val individualAudioQuality: AudioQualityOption = AudioQualityOption.ORIGINAL,
    val individualVideoQuality: VideoQualityOption = VideoQualityOption.ORIGINAL
)

data class PlaylistAnalysisResult(
    val sourceUrl: String,
    val title: String,
    val sourceName: String,
    val isPlaylist: Boolean,
    val status: AnalysisStatus,
    val message: String? = null,
    val items: List<MediaInfo> = emptyList()
) {
    val supportedCount: Int get() = items.count { it.status == AnalysisStatus.SUPPORTED }
    val unsupportedOrFailedCount: Int get() = items.count { it.status != AnalysisStatus.SUPPORTED }
    val totalEstimatedBytes: Long get() = items.mapNotNull { it.estimatedSizeBytes }.sum()
}

data class PlaylistHistoryRecord(
    val id: String,
    val title: String,
    val sourceUrl: String,
    val outputFormat: OutputFormat,
    val totalItems: Int,
    val successCount: Int,
    val failedCount: Int,
    val skippedCount: Int,
    val totalSizeBytes: Long,
    val folderName: String,
    val createdAt: Long,
    val itemUrls: List<String>
)
