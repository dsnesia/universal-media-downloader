package com.umd.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.umd.app.domain.model.OutputFormat
import com.umd.app.domain.model.PlaylistHistoryRecord
import org.json.JSONArray

@Entity(tableName = "playlist_history")
data class PlaylistHistoryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val sourceUrl: String,
    val outputFormat: String,
    val totalItems: Int,
    val successCount: Int,
    val failedCount: Int,
    val skippedCount: Int,
    val totalSizeBytes: Long,
    val folderName: String,
    val createdAt: Long,
    val itemUrlsJson: String
) {
    fun toDomain(): PlaylistHistoryRecord {
        val urls = mutableListOf<String>()
        try {
            val arr = JSONArray(itemUrlsJson)
            for (i in 0 until arr.length()) {
                urls.add(arr.getString(i))
            }
        } catch (_: Exception) {
        }
        return PlaylistHistoryRecord(
            id = id,
            title = title,
            sourceUrl = sourceUrl,
            outputFormat = runCatching { OutputFormat.valueOf(outputFormat) }.getOrDefault(OutputFormat.MP3),
            totalItems = totalItems,
            successCount = successCount,
            failedCount = failedCount,
            skippedCount = skippedCount,
            totalSizeBytes = totalSizeBytes,
            folderName = folderName,
            createdAt = createdAt,
            itemUrls = urls
        )
    }
}
