package com.umd.app.data.repository

import com.umd.app.data.local.DownloadDao
import com.umd.app.data.local.PlaylistHistoryDao
import com.umd.app.domain.model.DownloadStatus
import com.umd.app.domain.model.PlaylistHistoryRecord
import com.umd.app.domain.repository.PlaylistHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PlaylistHistoryRepositoryImpl(
    private val historyDao: PlaylistHistoryDao,
    private val downloadDao: DownloadDao
) : PlaylistHistoryRepository {

    override fun observeHistory(): Flow<List<PlaylistHistoryRecord>> =
        historyDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun recordBatchSnapshot(batchId: String) {
        val existing = historyDao.getById(batchId) ?: return
        val tasks = downloadDao.getByBatchId(batchId)
        if (tasks.isEmpty()) return

        historyDao.upsert(
            existing.copy(
                totalItems = tasks.size,
                successCount = tasks.count { it.status == DownloadStatus.COMPLETED.name },
                failedCount = tasks.count { it.status == DownloadStatus.FAILED.name },
                skippedCount = tasks.count { it.status == DownloadStatus.SKIPPED.name },
                totalSizeBytes = tasks.filter { it.status == DownloadStatus.COMPLETED.name }
                    .sumOf { it.totalBytes.coerceAtLeast(0L) }
            )
        )
    }

    override suspend fun deleteHistory(id: String) {
        historyDao.deleteById(id)
    }
}
