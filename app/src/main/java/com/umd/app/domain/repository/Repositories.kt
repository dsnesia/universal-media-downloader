package com.umd.app.domain.repository

import com.umd.app.domain.model.*
import kotlinx.coroutines.flow.Flow

interface MediaAnalysisRepository {
    suspend fun analyzeInput(rawInput: String): PlaylistAnalysisResult
}

interface DownloadRepository {
    fun observeAllTasks(): Flow<List<DownloadTask>>
    fun observeBatches(): Flow<List<BatchSummary>>
    suspend fun enqueueSingle(request: DownloadRequest): String
    suspend fun enqueueBatch(
        requests: List<DownloadRequest>,
        batchTitle: String,
        sourceUrl: String,
        outputFormat: OutputFormat,
        folderName: String
    ): String
    suspend fun pauseTask(taskId: String)
    suspend fun resumeTask(taskId: String)
    suspend fun cancelTask(taskId: String)
    suspend fun retryTask(taskId: String)
    suspend fun skipTask(taskId: String)
    suspend fun pauseBatch(batchId: String)
    suspend fun resumeBatch(batchId: String)
    suspend fun cancelBatch(batchId: String)
    suspend fun retryFailedInBatch(batchId: String)
}

interface PlaylistHistoryRepository {
    fun observeHistory(): Flow<List<PlaylistHistoryRecord>>
    suspend fun recordBatchSnapshot(batchId: String)
    suspend fun deleteHistory(id: String)
}

interface LibraryRepository {
    suspend fun loadFiles(category: LibraryCategory, query: String, sort: LibrarySort): List<LibraryItem>
    suspend fun deleteItem(contentUri: String): Boolean
    suspend fun renameItem(contentUri: String, newName: String): Boolean
}

interface SettingsRepository {
    val settingsFlow: Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
}
