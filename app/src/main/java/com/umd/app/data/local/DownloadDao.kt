package com.umd.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC, indexInBatch ASC")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE batchId = :batchId ORDER BY indexInBatch ASC")
    suspend fun getByBatchId(batchId: String): List<DownloadTaskEntity>

    @Query("SELECT COUNT(*) FROM download_tasks WHERE url = :url AND outputFormat = :format AND status IN ('QUEUED', 'RUNNING', 'PAUSED', 'COMPLETED')")
    suspend fun countExistingActiveOrDone(url: String, format: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: DownloadTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tasks: List<DownloadTaskEntity>)

    @Query("""
        UPDATE download_tasks
        SET status = :status, errorMessage = :errorMessage, speedBytesPerSec = 0, updatedAt = :updatedAt
        WHERE id = :id
    """)
    suspend fun updateStatus(id: String, status: String, errorMessage: String? = null, updatedAt: Long = System.currentTimeMillis())

    @Query("""
        UPDATE download_tasks
        SET bytesDownloaded = :downloaded, totalBytes = :total, speedBytesPerSec = :speed,
            etaSeconds = :eta, supportsRange = :supportsRange, tempFilePath = :tempPath, updatedAt = :updatedAt
        WHERE id = :id
    """)
    suspend fun updateProgress(
        id: String,
        downloaded: Long,
        total: Long,
        speed: Long,
        eta: Long,
        supportsRange: Boolean,
        tempPath: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("""
        UPDATE download_tasks
        SET status = 'COMPLETED', bytesDownloaded = :finalSize, totalBytes = :finalSize,
            speedBytesPerSec = 0, etaSeconds = 0, mediaStoreUri = :uri, mimeType = :mimeType,
            fileName = :fileName, tempFilePath = NULL, errorMessage = :note, updatedAt = :updatedAt
        WHERE id = :id
    """)
    suspend fun markCompleted(
        id: String,
        finalSize: Long,
        uri: String,
        mimeType: String,
        fileName: String,
        note: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE download_tasks SET status = :status, speedBytesPerSec = 0, updatedAt = :updatedAt WHERE batchId = :batchId AND status IN (:filterStatuses)")
    suspend fun updateBatchStatus(
        batchId: String,
        status: String,
        filterStatuses: List<String>,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE download_tasks SET retryCount = retryCount + 1, status = 'QUEUED', errorMessage = NULL, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markRetry(id: String, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT COUNT(*) FROM download_tasks WHERE status = 'RUNNING'")
    suspend fun countRunningTasks(): Int

    @Query("SELECT * FROM download_tasks WHERE status = 'QUEUED' ORDER BY createdAt ASC, indexInBatch ASC")
    suspend fun getQueuedTasks(): List<DownloadTaskEntity>
}
