package com.umd.app.domain.model

enum class DownloadStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
    SKIPPED
}

data class DownloadTask(
    val id: String,
    val batchId: String?,
    val batchTitle: String?,
    val indexInBatch: Int?,
    val url: String,
    val title: String,
    val sourceName: String,
    val fileName: String,
    val outputFormat: OutputFormat,
    val requestedQualityLabel: String,
    val effectiveQualityLabel: String,
    val fallbackNotice: String?,
    val targetSubFolder: String?,
    val useMainDownloadsFolder: Boolean,
    val status: DownloadStatus,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val supportsRange: Boolean,
    val mediaStoreUri: String?,
    val mimeType: String,
    val durationMs: Long?,
    val resolution: String?,
    val bitrateKbps: Int?,
    val errorMessage: String?,
    val retryCount: Int,
    val createdAt: Long,
    val updatedAt: Long
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class DownloadRequest(
    val mediaInfo: MediaInfo,
    val outputFormat: OutputFormat,
    val audioQuality: AudioQualityOption = AudioQualityOption.ORIGINAL,
    val videoQuality: VideoQualityOption = VideoQualityOption.ORIGINAL,
    val videoFps: VideoFpsOption = VideoFpsOption.ORIGINAL,
    val videoCodec: VideoCodecOption = VideoCodecOption.H264,
    val fileName: String,
    val batchId: String? = null,
    val batchTitle: String? = null,
    val indexInBatch: Int? = null,
    val targetSubFolder: String? = null,
    val useMainDownloadsFolder: Boolean = false
)

data class BatchSummary(
    val batchId: String,
    val title: String,
    val totalItems: Int,
    val completedItems: Int,
    val failedItems: Int,
    val skippedItems: Int,
    val runningItems: Int,
    val pausedItems: Int,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val aggregateSpeedBytesPerSec: Long,
    val etaSeconds: Long
) {
    val overallProgress: Float
        get() = when {
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            totalItems > 0 -> (completedItems + skippedItems).toFloat() / totalItems.toFloat()
            else -> 0f
        }
}
