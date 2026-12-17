package com.umd.app.data.worker

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.umd.app.UmdApplication
import com.umd.app.core.security.UrlValidationResult
import com.umd.app.core.security.UrlValidator
import com.umd.app.core.storage.SaveResult
import com.umd.app.core.util.Formatters
import com.umd.app.domain.media.ProcessingRequest
import com.umd.app.domain.media.ProcessingResult
import com.umd.app.domain.model.DownloadStatus
import com.umd.app.domain.model.OutputFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_TASK_ID = "task_id"
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as UmdApplication
        val container = app.container
        val dao = container.database.downloadDao()
        val taskId = inputData.getString(KEY_TASK_ID) ?: return@withContext Result.failure()

        val initialEntity = dao.getById(taskId) ?: return@withContext Result.failure()
        if (initialEntity.status == DownloadStatus.CANCELLED.name ||
            initialEntity.status == DownloadStatus.PAUSED.name ||
            initialEntity.status == DownloadStatus.SKIPPED.name ||
            initialEntity.status == DownloadStatus.COMPLETED.name
        ) {
            return@withContext Result.success()
        }

        val settings = container.settingsDataStore.settingsFlow.first()
        if (settings.wifiOnly && !container.networkMonitor.isUnmeteredWifi()) {
            dao.updateStatus(taskId, DownloadStatus.PAUSED.name, "Menunggu jaringan Wi-Fi.")
            return@withContext Result.retry()
        }

        val validCheck = UrlValidator.validateWithDnsCheck(initialEntity.url)
        if (validCheck is UrlValidationResult.Invalid) {
            dao.updateStatus(taskId, DownloadStatus.FAILED.name, validCheck.reason)
            return@withContext Result.failure()
        }

        val tempDir = container.storageInfoProvider.getTempDownloadDir()
        val partFile = initialEntity.tempFilePath?.let { File(it) } ?: File(tempDir, "$taskId.part")
        val existingBytes = if (partFile.exists()) partFile.length() else 0L

        if (!container.storageInfoProvider.hasEnoughSpace(initialEntity.totalBytes - existingBytes)) {
            dao.updateStatus(taskId, DownloadStatus.FAILED.name, "Ruang penyimpanan tidak mencukupi.")
            return@withContext Result.failure()
        }

        val notifHelper = NotificationHelper(applicationContext)
        setForegroundSafe(taskId, notifHelper.buildProgressNotification(initialEntity.title, "Memulai unduhan…", 0, true))
        dao.updateStatus(taskId, DownloadStatus.RUNNING.name)

        try {
            val requestBuilder = Request.Builder().url(initialEntity.url)
            val attemptResume = existingBytes > 0L && initialEntity.supportsRange
            if (attemptResume) {
                requestBuilder.addHeader("Range", "bytes=$existingBytes-")
            }

            container.okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (response.code == 416) {
                    // Range already satisfied on server
                } else if (!response.isSuccessful && response.code != 206) {
                    val codeMsg = if (response.code == 401 || response.code == 403) {
                        "Akses ditolak server (HTTP ${response.code})."
                    } else {
                        "Server mengembalikan HTTP ${response.code}."
                    }
                    dao.updateStatus(taskId, DownloadStatus.FAILED.name, codeMsg)
                    notifyIfEnabled(settings.notificationsEnabled, notifHelper, taskId, initialEntity.title, codeMsg, true)
                    return@withContext Result.failure()
                } else {
                    val isPartial = response.code == 206
                    val supportsRange = isPartial ||
                        response.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                    val bodyLength = response.body?.contentLength() ?: -1L
                    val totalBytes = when {
                        isPartial -> {
                            response.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
                                ?: (existingBytes + bodyLength)
                        }
                        bodyLength > 0L -> bodyLength
                        else -> initialEntity.totalBytes
                    }

                    val body = response.body ?: throw IllegalStateException("Respons kosong dari server.")
                    var bytesWritten = if (isPartial) existingBytes else 0L

                    if (!isPartial && partFile.exists()) {
                        partFile.delete()
                    }

                    val outputStream = if (isPartial) {
                        val raf = RandomAccessFile(partFile, "rw")
                        raf.seek(bytesWritten)
                        raf
                    } else {
                        null
                    }

                    val freshFos = if (!isPartial) FileOutputStream(partFile) else null
                    val buffer = ByteArray(64 * 1024)
                    var lastDbUpdateMs = System.currentTimeMillis()
                    var lastWindowBytes = bytesWritten
                    var speedBps = 0L

                    try {
                        body.byteStream().use { input ->
                            while (true) {
                                if (isStopped) {
                                    throw CancellationException("Worker stopped")
                                }
                                val read = input.read(buffer)
                                if (read == -1) break

                                if (outputStream != null) {
                                    outputStream.write(buffer, 0, read)
                                } else {
                                    freshFos?.write(buffer, 0, read)
                                }
                                bytesWritten += read

                                val now = System.currentTimeMillis()
                                val elapsed = now - lastDbUpdateMs
                                if (elapsed >= 500L) {
                                    val deltaBytes = bytesWritten - lastWindowBytes
                                    speedBps = (deltaBytes * 1000L) / elapsed.coerceAtLeast(1L)
                                    val eta = if (totalBytes > 0L && speedBps > 0L) {
                                        (totalBytes - bytesWritten).coerceAtLeast(0L) / speedBps
                                    } else -1L

                                    dao.updateProgress(
                                        id = taskId,
                                        downloaded = bytesWritten,
                                        total = totalBytes,
                                        speed = speedBps,
                                        eta = eta,
                                        supportsRange = supportsRange,
                                        tempPath = partFile.absolutePath
                                    )

                                    val latestState = dao.getById(taskId)?.status
                                    if (latestState == DownloadStatus.PAUSED.name ||
                                        latestState == DownloadStatus.CANCELLED.name
                                    ) {
                                        if (latestState == DownloadStatus.CANCELLED.name && partFile.exists()) {
                                            partFile.delete()
                                        }
                                        return@withContext Result.success()
                                    }

                                    val pct = if (totalBytes > 0L) ((bytesWritten * 100L) / totalBytes).toInt() else 0
                                    setForegroundSafe(
                                        taskId,
                                        notifHelper.buildProgressNotification(
                                            initialEntity.title,
                                            "${Formatters.formatSpeed(speedBps)} • ${if (totalBytes > 0L) "$pct%" else Formatters.formatBytes(bytesWritten)}",
                                            pct,
                                            totalBytes <= 0L
                                        )
                                    )
                                    lastDbUpdateMs = now
                                    lastWindowBytes = bytesWritten
                                }
                            }
                        }
                    } finally {
                        outputStream?.close()
                        freshFos?.close()
                    }
                }
            }

            val format = runCatching { OutputFormat.valueOf(initialEntity.outputFormat) }.getOrDefault(OutputFormat.MP4)
            val processedOutput = File(tempDir, "${taskId}_out.${format.extension}")
            val procResult = container.mediaProcessor.process(
                ProcessingRequest(
                    inputFile = partFile,
                    outputFile = processedOutput,
                    targetFormat = format,
                    targetAudioBitrateKbps = initialEntity.targetAudioBitrateKbps,
                    targetVideoHeightPx = initialEntity.targetVideoHeightPx,
                    targetFps = initialEntity.targetFps,
                    targetVideoCodec = initialEntity.targetVideoCodec,
                    sourceMimeType = initialEntity.mimeType,
                    title = initialEntity.title,
                    artist = null
                )
            )

            val readyFile: File
            val finalMime: String
            val procNote: String?
            when (procResult) {
                is ProcessingResult.Success -> {
                    readyFile = procResult.file
                    finalMime = procResult.mimeType
                    procNote = procResult.note
                }
                is ProcessingResult.Failed -> {
                    dao.updateStatus(taskId, DownloadStatus.FAILED.name, procResult.reason)
                    notifyIfEnabled(settings.notificationsEnabled, notifHelper, taskId, initialEntity.title, procResult.reason, true)
                    return@withContext Result.failure()
                }
            }

            val finalDisplayName = if (readyFile.extension != initialEntity.fileName.substringAfterLast('.')) {
                "${initialEntity.fileName.substringBeforeLast('.')}.${readyFile.extension}"
            } else {
                initialEntity.fileName
            }

            when (val saved = container.mediaStoreSaver.saveFile(
                sourceFile = readyFile,
                displayName = finalDisplayName,
                mimeType = finalMime,
                outputFormat = format,
                useMainDownloadsFolder = initialEntity.useMainDownloadsFolder,
                subFolderName = initialEntity.targetSubFolder
            )) {
                is SaveResult.Success -> {
                    val mergedNote = listOfNotNull(initialEntity.fallbackNotice, procNote).joinToString(" ").ifBlank { null }
                    dao.markCompleted(
                        id = taskId,
                        finalSize = readyFile.length(),
                        uri = saved.uri.toString(),
                        mimeType = finalMime,
                        fileName = saved.displayName,
                        note = mergedNote
                    )
                    if (settings.autoClearTempFiles) {
                        partFile.delete()
                        if (readyFile.absolutePath != partFile.absolutePath) readyFile.delete()
                    }
                    initialEntity.batchId?.let { container.playlistHistoryRepository.recordBatchSnapshot(it) }
                    notifyIfEnabled(
                        settings.notificationsEnabled,
                        notifHelper,
                        taskId,
                        "Unduhan Selesai",
                        saved.displayName,
                        false
                    )
                    Result.success()
                }
                is SaveResult.Error -> {
                    dao.updateStatus(taskId, DownloadStatus.FAILED.name, saved.message)
                    notifyIfEnabled(settings.notificationsEnabled, notifHelper, taskId, initialEntity.title, saved.message, true)
                    Result.failure()
                }
            }
        } catch (_: CancellationException) {
            val latest = dao.getById(taskId)
            if (latest != null && latest.status == DownloadStatus.RUNNING.name) {
                dao.updateStatus(taskId, DownloadStatus.PAUSED.name, "Dijeda oleh pengguna atau sistem.")
            }
            Result.success()
        } catch (e: Exception) {
            val msg = e.message ?: "Koneksi terputus atau terjadi kesalahan."
            dao.updateStatus(taskId, DownloadStatus.FAILED.name, msg)
            initialEntity.batchId?.let { container.playlistHistoryRepository.recordBatchSnapshot(it) }
            notifyIfEnabled(settings.notificationsEnabled, notifHelper, taskId, initialEntity.title, msg, true)
            Result.failure()
        } finally {
            container.batchDownloadScheduler.scheduleNextAvailable()
        }
    }

    private suspend fun setForegroundSafe(taskId: String, notification: android.app.Notification) {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(taskId.hashCode(), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(taskId.hashCode(), notification)
        }
        runCatching { setForeground(info) }
    }

    private fun notifyIfEnabled(
        enabled: Boolean,
        helper: NotificationHelper,
        taskId: String,
        title: String,
        message: String,
        isError: Boolean
    ) {
        if (enabled) helper.showFinishedNotification(taskId, title, message, isError)
    }
}
