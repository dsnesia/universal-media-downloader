package com.umd.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.umd.app.domain.model.DownloadStatus
import com.umd.app.domain.model.DownloadTask
import com.umd.app.domain.model.OutputFormat

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey val id: String,
    val batchId: String?,
    val batchTitle: String?,
    val indexInBatch: Int?,
    val url: String,
    val title: String,
    val sourceName: String,
    val fileName: String,
    val outputFormat: String,
    val requestedQualityLabel: String,
    val effectiveQualityLabel: String,
    val fallbackNotice: String?,
    val targetAudioBitrateKbps: Int?,
    val targetVideoHeightPx: Int?,
    val targetFps: Int?,
    val targetVideoCodec: String?,
    val targetSubFolder: String?,
    val useMainDownloadsFolder: Boolean,
    val status: String,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val supportsRange: Boolean,
    val tempFilePath: String?,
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
    fun toDomain(): DownloadTask = DownloadTask(
        id = id,
        batchId = batchId,
        batchTitle = batchTitle,
        indexInBatch = indexInBatch,
        url = url,
        title = title,
        sourceName = sourceName,
        fileName = fileName,
        outputFormat = runCatching { OutputFormat.valueOf(outputFormat) }.getOrDefault(OutputFormat.MP4),
        requestedQualityLabel = requestedQualityLabel,
        effectiveQualityLabel = effectiveQualityLabel,
        fallbackNotice = fallbackNotice,
        targetSubFolder = targetSubFolder,
        useMainDownloadsFolder = useMainDownloadsFolder,
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED),
        bytesDownloaded = bytesDownloaded,
        totalBytes = totalBytes,
        speedBytesPerSec = speedBytesPerSec,
        etaSeconds = etaSeconds,
        supportsRange = supportsRange,
        mediaStoreUri = mediaStoreUri,
        mimeType = mimeType,
        durationMs = durationMs,
        resolution = resolution,
        bitrateKbps = bitrateKbps,
        errorMessage = errorMessage,
        retryCount = retryCount,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
