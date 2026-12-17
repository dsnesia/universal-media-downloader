package com.umd.app.core.storage

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.umd.app.core.security.FileNameSanitizer
import com.umd.app.domain.model.OutputFormat
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

sealed class SaveResult {
    data class Success(val uri: Uri, val displayName: String, val relativePath: String) : SaveResult()
    data class Error(val message: String) : SaveResult()
}

class MediaStoreSaver(private val context: Context) {

    fun saveFile(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        outputFormat: OutputFormat,
        useMainDownloadsFolder: Boolean,
        subFolderName: String?
    ): SaveResult {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            return SaveResult.Error("File hasil unduhan kosong atau tidak ditemukan.")
        }

        val safeFileName = FileNameSanitizer.sanitizeBaseName(
            displayName.substringBeforeLast('.'),
            fallback = "media"
        ) + "." + displayName.substringAfterLast('.', if (outputFormat == OutputFormat.MP3) "mp3" else "mp4")

        val safeSubFolder = subFolderName
            ?.takeIf { it.isNotBlank() }
            ?.let { FileNameSanitizer.sanitizeBaseName(it, fallback = "Playlist", maxLength = 60) }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithScopedMediaStore(sourceFile, safeFileName, mimeType, outputFormat, useMainDownloadsFolder, safeSubFolder)
        } else {
            saveLegacyApi26To28(sourceFile, safeFileName, mimeType, outputFormat, useMainDownloadsFolder, safeSubFolder)
        }
    }

    private fun saveWithScopedMediaStore(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        outputFormat: OutputFormat,
        useMainDownloadsFolder: Boolean,
        subFolder: String?
    ): SaveResult {
        val baseDir: String
        val collection: Uri
        when {
            useMainDownloadsFolder -> {
                baseDir = Environment.DIRECTORY_DOWNLOADS
                collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            }
            outputFormat == OutputFormat.MP3 -> {
                baseDir = Environment.DIRECTORY_MUSIC
                collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
            else -> {
                baseDir = Environment.DIRECTORY_MOVIES
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
        }

        val relPath = buildString {
            append(baseDir).append("/UniversalMediaDownloader")
            if (subFolder != null) {
                append("/").append(subFolder)
            }
        }

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = resolver.insert(collection, values)
            ?: return SaveResult.Error("Gagal membuat entri MediaStore.")

        return try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("OutputStream MediaStore tidak tersedia.")

            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)

            SaveResult.Success(uri = uri, displayName = fileName, relativePath = relPath)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            SaveResult.Error("Gagal menyimpan ke MediaStore: ${e.message ?: "kesalahan I/O"}")
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyApi26To28(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        outputFormat: OutputFormat,
        useMainDownloadsFolder: Boolean,
        subFolder: String?
    ): SaveResult {
        val baseType = when {
            useMainDownloadsFolder -> Environment.DIRECTORY_DOWNLOADS
            outputFormat == OutputFormat.MP3 -> Environment.DIRECTORY_MUSIC
            else -> Environment.DIRECTORY_MOVIES
        }
        val parent = File(Environment.getExternalStoragePublicDirectory(baseType), "UniversalMediaDownloader")
        val targetDir = if (subFolder != null) File(parent, subFolder) else parent
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return SaveResult.Error("Tidak dapat membuat folder tujuan.")
        }

        val existing = targetDir.list()?.toSet() ?: emptySet()
        val uniqueName = FileNameSanitizer.resolveUniqueName(fileName, existing)
        val outFile = File(targetDir, uniqueName)

        return try {
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(outFile).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(outFile.absolutePath),
                arrayOf(mimeType),
                null
            )
            SaveResult.Success(
                uri = Uri.fromFile(outFile),
                displayName = uniqueName,
                relativePath = "$baseType/UniversalMediaDownloader" + (subFolder?.let { "/$it" } ?: "")
            )
        } catch (e: Exception) {
            if (outFile.exists()) outFile.delete()
            SaveResult.Error("Gagal menyimpan file: ${e.message ?: "kesalahan I/O"}")
        }
    }
}
