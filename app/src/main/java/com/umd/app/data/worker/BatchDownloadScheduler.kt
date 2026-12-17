package com.umd.app.data.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.umd.app.data.local.DownloadDao
import com.umd.app.data.preferences.SettingsDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates queued downloads while respecting user-configured concurrentDownloadLimit (1–4)
 * and Wi-Fi-only preference. Reads persisted Room state so queues recover after app restarts.
 */
class BatchDownloadScheduler(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val settingsStore: SettingsDataStore
) {
    private val mutex = Mutex()

    suspend fun scheduleNextAvailable() = mutex.withLock {
        val settings = settingsStore.settingsFlow.first()
        val limit = settings.concurrentDownloadLimit.coerceIn(1, 4)
        val currentlyRunning = downloadDao.countRunningTasks()
        val freeSlots = (limit - currentlyRunning).coerceAtLeast(0)
        if (freeSlots == 0) return@withLock

        val queued = downloadDao.getQueuedTasks()
        if (queued.isEmpty()) return@withLock

        val wm = WorkManager.getInstance(context)
        val networkType = if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .setRequiresStorageNotLow(true)
            .build()

        queued.take(freeSlots).forEach { entity ->
            val workData = Data.Builder()
                .putString(DownloadWorker.KEY_TASK_ID, entity.id)
                .build()

            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(constraints)
                .setInputData(workData)
                .addTag("umd_download")
                .apply {
                    entity.batchId?.let { addTag("batch_$it") }
                }
                .build()

            wm.enqueueUniqueWork(
                "umd_task_${entity.id}",
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }

    fun cancelWorkForTask(taskId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("umd_task_$taskId")
    }

    fun cancelWorkForBatch(batchId: String) {
        WorkManager.getInstance(context).cancelAllWorkByTag("batch_$batchId")
    }
}
