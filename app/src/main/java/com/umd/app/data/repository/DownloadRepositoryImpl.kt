package com.umd.app.data.repository

import com.umd.app.data.local.DownloadDao
import com.umd.app.data.local.DownloadTaskEntity
import com.umd.app.data.local.PlaylistHistoryDao
import com.umd.app.data.local.PlaylistHistoryEntity
import com.umd.app.data.worker.BatchDownloadScheduler
import com.umd.app.domain.media.QualityResolver
import com.umd.app.domain.model.BatchSummary
import com.umd.app.domain.model.DownloadRequest
import com.umd.app.domain.model.DownloadStatus
import com.umd.app.domain.model.DownloadTask
import com.umd.app.domain.model.OutputFormat
import com.umd.app.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import java.io.File
import java.util.UUID

class DownloadRepositoryImpl(
    private val downloadDao: DownloadDao,
    private val historyDao: PlaylistHistoryDao,
    private val scheduler: BatchDownloadScheduler
) : DownloadRepository {

    override fun observeAllTasks(): Flow<List<DownloadTask>> =
        downloadDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeBatches(): Flow<List<BatchSummary>> =
        downloadDao.observeAll().map { entities ->
            entities.filter { it.batchId != null }
                .groupBy { it.batchId!! }
                .map { (batchId, items) ->
                    val totalBytes = items.sumOf { it.totalBytes.coerceAtLeast(0L) }
                    val downloaded = items.sumOf { it.bytesDownloaded.coerceAtLeast(0L) }
                    val runningSpeed = items.filter { it.status == DownloadStatus.RUNNING.name }
                        .sumOf { it.speedBytesPerSec }
                    val eta = if (totalBytes > downloaded && runningSpeed > 0L) {
                        (totalBytes - downloaded) / runningSpeed
                    } else -1L
                    BatchSummary(
                        batchId = batchId,
                        title = items.firstOrNull()?.batchTitle ?: "Playlist",
                        totalItems = items.size,
                        completedItems = items.count { it.status == DownloadStatus.COMPLETED.name },
                        failedItems = items.count { it.status == DownloadStatus.FAILED.name },
                        skippedItems = items.count { it.status == DownloadStatus.SKIPPED.name },
                        runningItems = items.count { it.status == DownloadStatus.RUNNING.name },
                        pausedItems = items.count { it.status == DownloadStatus.PAUSED.name },
                        totalBytes = totalBytes,
                        downloadedBytes = downloaded,
                        aggregateSpeedBytesPerSec = runningSpeed,
                        etaSeconds = eta
                    )
                }
        }

    override suspend fun enqueueSingle(request: DownloadRequest): String {
        val entity = buildEntity(request)
        downloadDao.upsert(entity)
        scheduler.scheduleNextAvailable()
        return entity.id
    }

    override suspend fun enqueueBatch(
        requests: List<DownloadRequest>,
        batchTitle: String,
        sourceUrl: String,
        outputFormat: OutputFormat,
        folderName: String
    ): String {
        val batchId = UUID.randomUUID().toString()
        val entities = mutableListOf<DownloadTaskEntity>()
        val urlsJson = JSONArray()

        requests.forEachIndexed { idx, req ->
            urlsJson.put(req.mediaInfo.url)
            val alreadyExists = downloadDao.countExistingActiveOrDone(req.mediaInfo.url, req.outputFormat.name) > 0
            if (!alreadyExists) {
                entities += buildEntity(
                    req.copy(
                        batchId = batchId,
                        batchTitle = batchTitle,
                        indexInBatch = req.indexInBatch ?: (idx + 1),
                        targetSubFolder = req.targetSubFolder ?: folderName
                    )
                )
            }
        }

        if (entities.isNotEmpty()) {
            downloadDao.upsertAll(entities)
            historyDao.upsert(
                PlaylistHistoryEntity(
                    id = batchId,
                    title = batchTitle,
                    sourceUrl = sourceUrl,
                    outputFormat = outputFormat.name,
                    totalItems = entities.size,
                    successCount = 0,
                    failedCount = 0,
                    skippedCount = 0,
                    totalSizeBytes = 0L,
                    folderName = folderName,
                    createdAt = System.currentTimeMillis(),
                    itemUrlsJson = urlsJson.toString()
                )
            )
            scheduler.scheduleNextAvailable()
        }
        return batchId
    }

    private fun buildEntity(request: DownloadRequest): DownloadTaskEntity {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val info = request.mediaInfo

        val reqQualityLabel: String
        val effQualityLabel: String
        val fallbackNotice: String?
        val targetBitrate: Int?
        val targetHeight: Int?
        val targetFps: Int?
        val targetCodec: String?

        if (request.outputFormat == OutputFormat.MP3) {
            val res = QualityResolver.resolveAudio(request.audioQuality, info)
            reqQualityLabel = request.audioQuality.label
            effQualityLabel = res.effectiveLabel
            fallbackNotice = res.fallbackNotice
            targetBitrate = res.effectiveBitrateKbps
            targetHeight = null
            targetFps = null
            targetCodec = null
        } else {
            val res = QualityResolver.resolveVideo(request.videoQuality, request.videoFps, info)
            reqQualityLabel = "${request.videoQuality.label} / ${request.videoFps.label} / ${request.videoCodec.label}"
            effQualityLabel = "${res.effectiveLabel} (${request.videoCodec.label})"
            fallbackNotice = res.fallbackNotice
            targetBitrate = null
            targetHeight = res.effectiveHeightPx
            targetFps = res.effectiveFps
            targetCodec = request.videoCodec.mimeHint
        }

        return DownloadTaskEntity(
            id = id,
            batchId = request.batchId,
            batchTitle = request.batchTitle,
            indexInBatch = request.indexInBatch,
            url = info.url,
            title = info.title,
            sourceName = info.sourceName,
            fileName = request.fileName,
            outputFormat = request.outputFormat.name,
            requestedQualityLabel = reqQualityLabel,
            effectiveQualityLabel = effQualityLabel,
            fallbackNotice = fallbackNotice,
            targetAudioBitrateKbps = targetBitrate,
            targetVideoHeightPx = targetHeight,
            targetFps = targetFps,
            targetVideoCodec = targetCodec,
            targetSubFolder = request.targetSubFolder,
            useMainDownloadsFolder = request.useMainDownloadsFolder,
            status = DownloadStatus.QUEUED.name,
            bytesDownloaded = 0L,
            totalBytes = info.estimatedSizeBytes ?: 0L,
            speedBytesPerSec = 0L,
            etaSeconds = -1L,
            supportsRange = info.supportsRange,
            tempFilePath = null,
            mediaStoreUri = null,
            mimeType = info.mimeType,
            durationMs = info.durationMs,
            resolution = info.originalHeightPx?.let { "${it}p" },
            bitrateKbps = info.audioBitrateKbps,
            errorMessage = null,
            retryCount = 0,
            createdAt = now,
            updatedAt = now
        )
    }

    override suspend fun pauseTask(taskId: String) {
        downloadDao.updateStatus(taskId, DownloadStatus.PAUSED.name)
        scheduler.cancelWorkForTask(taskId)
    }

    override suspend fun resumeTask(taskId: String) {
        downloadDao.updateStatus(taskId, DownloadStatus.QUEUED.name)
        scheduler.scheduleNextAvailable()
    }

    override suspend fun cancelTask(taskId: String) {
        val task = downloadDao.getById(taskId)
        downloadDao.updateStatus(taskId, DownloadStatus.CANCELLED.name)
        scheduler.cancelWorkForTask(taskId)
        task?.tempFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
    }

    override suspend fun retryTask(taskId: String) {
        downloadDao.markRetry(taskId)
        scheduler.scheduleNextAvailable()
    }

    override suspend fun skipTask(taskId: String) {
        downloadDao.updateStatus(taskId, DownloadStatus.SKIPPED.name, "Dilewati pengguna.")
        scheduler.cancelWorkForTask(taskId)
        scheduler.scheduleNextAvailable()
    }

    override suspend fun pauseBatch(batchId: String) {
        downloadDao.updateBatchStatus(
            batchId = batchId,
            status = DownloadStatus.PAUSED.name,
            filterStatuses = listOf(DownloadStatus.QUEUED.name, DownloadStatus.RUNNING.name)
        )
        scheduler.cancelWorkForBatch(batchId)
    }

    override suspend fun resumeBatch(batchId: String) {
        downloadDao.updateBatchStatus(
            batchId = batchId,
            status = DownloadStatus.QUEUED.name,
            filterStatuses = listOf(DownloadStatus.PAUSED.name)
        )
        scheduler.scheduleNextAvailable()
    }

    override suspend fun cancelBatch(batchId: String) {
        val items = downloadDao.getByBatchId(batchId)
        downloadDao.updateBatchStatus(
            batchId = batchId,
            status = DownloadStatus.CANCELLED.name,
            filterStatuses = listOf(DownloadStatus.QUEUED.name, DownloadStatus.RUNNING.name, DownloadStatus.PAUSED.name)
        )
        scheduler.cancelWorkForBatch(batchId)
        items.forEach { it.tempFilePath?.let { p -> runCatching { File(p).delete() } } }
    }

    override suspend fun retryFailedInBatch(batchId: String) {
        downloadDao.updateBatchStatus(
            batchId = batchId,
            status = DownloadStatus.QUEUED.name,
            filterStatuses = listOf(DownloadStatus.FAILED.name, DownloadStatus.CANCELLED.name)
        )
        scheduler.scheduleNextAvailable()
    }
}
