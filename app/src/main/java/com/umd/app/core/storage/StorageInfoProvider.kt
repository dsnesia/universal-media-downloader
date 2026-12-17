package com.umd.app.core.storage

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File

data class StorageStatus(
    val totalBytes: Long,
    val availableBytes: Long,
    val tempCacheBytes: Long
) {
    val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0L)
}

class StorageInfoProvider(private val context: Context) {

    fun getStorageStatus(): StorageStatus {
        val statDir = Environment.getDataDirectory()
        val statFs = StatFs(statDir.path)
        val total = statFs.totalBytes
        val avail = statFs.availableBytes
        val tempDir = getTempDownloadDir()
        val tempSize = directorySize(tempDir)
        return StorageStatus(totalBytes = total, availableBytes = avail, tempCacheBytes = tempSize)
    }

    fun hasEnoughSpace(requiredBytes: Long, safetyBufferBytes: Long = 50L * 1024L * 1024L): Boolean {
        if (requiredBytes <= 0L) return getStorageStatus().availableBytes > safetyBufferBytes
        return getStorageStatus().availableBytes >= requiredBytes + safetyBufferBytes
    }

    fun getTempDownloadDir(): File {
        val dir = File(context.cacheDir, "umd_downloads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun clearTempFiles(): Long {
        val dir = getTempDownloadDir()
        val before = directorySize(dir)
        dir.listFiles()?.forEach { file ->
            if (file.isFile) file.delete()
        }
        return before
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().forEach {
            if (it.isFile) sum += it.length()
        }
        return sum
    }
}
