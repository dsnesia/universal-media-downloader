package com.umd.app.data.repository

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.umd.app.core.security.FileNameSanitizer
import com.umd.app.domain.model.LibraryCategory
import com.umd.app.domain.model.LibraryItem
import com.umd.app.domain.model.LibrarySort
import com.umd.app.domain.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LibraryRepositoryImpl(private val context: Context) : LibraryRepository {

    override suspend fun loadFiles(
        category: LibraryCategory,
        query: String,
        sort: LibrarySort
    ): List<LibraryItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<LibraryItem>()

        if (category == LibraryCategory.ALL || category == LibraryCategory.MUSIC) {
            items += queryCollection(
                uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                cat = LibraryCategory.MUSIC,
                hasDuration = true,
                hasResolution = false
            )
        }
        if (category == LibraryCategory.ALL || category == LibraryCategory.VIDEOS) {
            items += queryCollection(
                uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                cat = LibraryCategory.VIDEOS,
                hasDuration = true,
                hasResolution = true
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            (category == LibraryCategory.ALL || category == LibraryCategory.DOWNLOADS)
        ) {
            items += queryCollection(
                uri = MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                cat = LibraryCategory.DOWNLOADS,
                hasDuration = false,
                hasResolution = false
            )
        }

        val trimmed = query.trim().lowercase()
        val filtered = if (trimmed.isEmpty()) items else {
            items.filter { it.displayName.lowercase().contains(trimmed) }
        }

        val distinct = filtered.distinctBy { it.contentUri }
        when (sort) {
            LibrarySort.DATE_DESC -> distinct.sortedByDescending { it.dateModifiedSec }
            LibrarySort.NAME_ASC -> distinct.sortedBy { it.displayName.lowercase() }
            LibrarySort.SIZE_DESC -> distinct.sortedByDescending { it.sizeBytes }
        }
    }

    private fun queryCollection(
        uri: Uri,
        cat: LibraryCategory,
        hasDuration: Boolean,
        hasResolution: Boolean
    ): List<LibraryItem> {
        val projection = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection += MediaStore.MediaColumns.RELATIVE_PATH
        }
        if (hasDuration) {
            projection += if (cat == LibraryCategory.MUSIC) MediaStore.Audio.AudioColumns.DURATION else MediaStore.Video.VideoColumns.DURATION
        }
        if (hasResolution) {
            projection += MediaStore.MediaColumns.WIDTH
            projection += MediaStore.MediaColumns.HEIGHT
        }

        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        } else {
            null
        }
        val selectionArgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf("%UniversalMediaDownloader%")
        } else {
            null
        }

        val results = mutableListOf<LibraryItem>()
        runCatching {
            context.contentResolver.query(
                uri,
                projection.toTypedArray(),
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH) else -1
                val durCol = if (hasDuration) cursor.getColumnIndex(if (cat == LibraryCategory.MUSIC) MediaStore.Audio.AudioColumns.DURATION else MediaStore.Video.VideoColumns.DURATION) else -1
                val wCol = if (hasResolution) cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH) else -1
                val hCol = if (hasResolution) cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT) else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(uri, id)
                    val durationMs = if (durCol >= 0) cursor.getLong(durCol).takeIf { it > 0 } else null
                    val sizeBytes = cursor.getLong(sizeCol)
                    val res = if (wCol >= 0 && hCol >= 0) {
                        val w = cursor.getInt(wCol)
                        val h = cursor.getInt(hCol)
                        if (w > 0 && h > 0) "${w}x${h}" else null
                    } else null
                    val approxBitrate = if (cat == LibraryCategory.MUSIC && durationMs != null && durationMs > 0L) {
                        ((sizeBytes * 8L) / durationMs).toInt().takeIf { it > 0 }
                    } else null

                    results += LibraryItem(
                        id = id,
                        contentUri = contentUri.toString(),
                        displayName = cursor.getString(nameCol) ?: "unknown",
                        sizeBytes = sizeBytes,
                        mimeType = cursor.getString(mimeCol) ?: "application/octet-stream",
                        category = cat,
                        resolution = res,
                        bitrateKbps = approxBitrate,
                        durationMs = durationMs,
                        dateModifiedSec = cursor.getLong(dateCol),
                        relativePath = if (relCol >= 0) cursor.getString(relCol) else null
                    )
                }
            }
        }
        return results
    }

    override suspend fun deleteItem(contentUri: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val rows = context.contentResolver.delete(Uri.parse(contentUri), null, null)
            rows > 0
        }.getOrDefault(false)
    }

    override suspend fun renameItem(contentUri: String, newName: String): Boolean = withContext(Dispatchers.IO) {
        val safeName = FileNameSanitizer.sanitizeBaseName(newName.substringBeforeLast('.'))
        val ext = newName.substringAfterLast('.', "")
        val finalName = if (ext.isNotBlank()) "$safeName.$ext" else safeName
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
            }
            context.contentResolver.update(Uri.parse(contentUri), values, null, null) > 0
        }.getOrDefault(false)
    }
}
