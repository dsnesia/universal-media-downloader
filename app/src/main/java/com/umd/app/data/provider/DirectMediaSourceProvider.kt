package com.umd.app.data.provider

import com.umd.app.core.security.UrlValidationResult
import com.umd.app.core.security.UrlValidator
import com.umd.app.domain.model.AnalysisStatus
import com.umd.app.domain.model.MediaInfo
import com.umd.app.domain.model.MediaStream
import com.umd.app.domain.provider.SourceProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * Handles direct downloadable HTTP/HTTPS media files without DRM, authentication, or paywalls.
 */
class DirectMediaSourceProvider(
    private val httpClient: OkHttpClient
) : SourceProvider {

    override val providerId: String = "direct_http"
    override val displayName: String = "Direct Media URL"
    override val supportsPlaylists: Boolean = false

    private val videoExtensions = setOf("mp4", "m4v", "mov", "webm", "mkv")
    private val audioExtensions = setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac")
    private val allExtensions = videoExtensions + audioExtensions

    override fun canHandle(url: String): Boolean {
        val syntax = UrlValidator.validateSyntax(url)
        if (syntax !is UrlValidationResult.Valid) return false
        val path = syntax.uri.path?.lowercase() ?: return false
        val ext = path.substringAfterLast('.', "")
        return ext in allExtensions
    }

    override fun validateUrl(url: String): Boolean =
        UrlValidator.validateSyntax(url) is UrlValidationResult.Valid

    override suspend fun analyzeMedia(url: String): MediaInfo = withContext(Dispatchers.IO) {
        val valid = UrlValidator.validateWithDnsCheck(url)
        if (valid is UrlValidationResult.Invalid) {
            return@withContext MediaInfo(
                url = url,
                title = "URL Tidak Valid",
                sourceName = displayName,
                status = AnalysisStatus.INVALID_URL,
                statusMessage = valid.reason
            )
        }

        val normalized = (valid as UrlValidationResult.Valid).normalizedUrl
        val inferredTitle = inferFileNameTitle(valid.uri)
        val inferredExt = valid.uri.path.orEmpty().substringAfterLast('.', "").lowercase()

        try {
            val headRequest = Request.Builder().url(normalized).head().build()
            val probeResponse = httpClient.newCall(headRequest).execute()

            val responseToRead = if (probeResponse.code == 405 || probeResponse.code == 501) {
                probeResponse.close()
                val rangeReq = Request.Builder()
                    .url(normalized)
                    .addHeader("Range", "bytes=0-1")
                    .get()
                    .build()
                httpClient.newCall(rangeReq).execute()
            } else {
                probeResponse
            }

            responseToRead.use { resp ->
                if (resp.code == 401 || resp.code == 403 || resp.code == 451) {
                    return@withContext MediaInfo(
                        url = normalized,
                        title = inferredTitle,
                        sourceName = displayName,
                        status = AnalysisStatus.ACCESS_RESTRICTED,
                        statusMessage = "Akses ditolak server (HTTP ${resp.code}). Autentikasi/pembatasan tidak dilewati."
                    )
                }
                if (!resp.isSuccessful && resp.code != 206) {
                    return@withContext MediaInfo(
                        url = normalized,
                        title = inferredTitle,
                        sourceName = displayName,
                        status = AnalysisStatus.ANALYSIS_FAILED,
                        statusMessage = "Server merespons HTTP ${resp.code}."
                    )
                }

                val contentType = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
                    ?: guessMimeFromExt(inferredExt)

                if (contentType.startsWith("text/html") || contentType.contains("application/dash+xml")) {
                    return@withContext MediaInfo(
                        url = normalized,
                        title = inferredTitle,
                        sourceName = displayName,
                        status = AnalysisStatus.UNSUPPORTED,
                        statusMessage = "URL mengembalikan $contentType, bukan file media langsung."
                    )
                }

                val contentLength = parseTotalLength(resp.header("Content-Range"), resp.header("Content-Length"))
                val supportsRange = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true ||
                    resp.code == 206

                val isVideo = contentType.startsWith("video/") || inferredExt in videoExtensions
                val isAudio = contentType.startsWith("audio/") || inferredExt in audioExtensions
                val ext = inferredExt.ifBlank { guessExtFromMime(contentType) }

                val stream = MediaStream(
                    url = normalized,
                    isVideo = isVideo,
                    isAudio = isAudio || isVideo,
                    mimeType = contentType,
                    containerFormat = ext.uppercase(),
                    codec = null,
                    widthPx = null,
                    heightPx = null,
                    fps = null,
                    bitrateKbps = null,
                    estimatedSizeBytes = contentLength,
                    supportsRange = supportsRange
                )

                MediaInfo(
                    url = normalized,
                    title = inferredTitle,
                    sourceName = "$displayName (${UrlValidator.extractHost(normalized)})",
                    estimatedSizeBytes = contentLength,
                    originalFormat = ext.uppercase(),
                    supportsRange = supportsRange,
                    mimeType = contentType,
                    streams = listOf(stream),
                    status = AnalysisStatus.SUPPORTED,
                    statusMessage = if (contentLength == null) {
                        "Ukuran file tidak disediakan oleh server; resolusi/bitrate akan terbaca penuh setelah unduhan."
                    } else null
                )
            }
        } catch (e: Exception) {
            MediaInfo(
                url = normalized,
                title = inferredTitle,
                sourceName = displayName,
                status = AnalysisStatus.ANALYSIS_FAILED,
                statusMessage = e.message ?: "Gagal menghubungi server media."
            )
        }
    }

    private fun parseTotalLength(contentRange: String?, contentLength: String?): Long? {
        if (!contentRange.isNullOrBlank() && contentRange.contains('/')) {
            val totalPart = contentRange.substringAfter('/').trim()
            if (totalPart != "*") totalPart.toLongOrNull()?.let { return it }
        }
        return contentLength?.toLongOrNull()?.takeIf { it > 0L }
    }

    private fun inferFileNameTitle(uri: URI): String {
        val lastSeg = uri.rawPath?.substringAfterLast('/')?.substringBeforeLast('.') ?: ""
        val decoded = try {
            URLDecoder.decode(lastSeg, StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            lastSeg
        }
        return decoded.ifBlank { "media_download" }
    }

    private fun guessMimeFromExt(ext: String): String = when (ext) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg", "opus" -> "audio/ogg"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "mp4", "m4v" -> "video/mp4"
        "mov" -> "video/quicktime"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        else -> "application/octet-stream"
    }

    private fun guessExtFromMime(mime: String): String = when {
        mime.contains("mpeg") -> "mp3"
        mime.contains("video/mp4") -> "mp4"
        mime.contains("audio/mp4") -> "m4a"
        mime.contains("webm") -> "webm"
        mime.contains("ogg") -> "ogg"
        mime.contains("wav") -> "wav"
        mime.contains("flac") -> "flac"
        else -> "bin"
    }
}
