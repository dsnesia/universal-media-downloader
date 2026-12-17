package com.umd.app.data.repository

import com.umd.app.core.security.UrlValidationResult
import com.umd.app.core.security.UrlValidator
import com.umd.app.domain.model.AnalysisStatus
import com.umd.app.domain.model.MediaInfo
import com.umd.app.domain.model.PlaylistAnalysisResult
import com.umd.app.domain.provider.SourceProviderRegistry
import com.umd.app.domain.repository.MediaAnalysisRepository
import kotlinx.coroutines.delay

class MediaAnalysisRepositoryImpl(
    private val registry: SourceProviderRegistry
) : MediaAnalysisRepository {

    override suspend fun analyzeInput(rawInput: String): PlaylistAnalysisResult {
        val lines = rawInput
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()

        if (lines.isEmpty()) {
            return PlaylistAnalysisResult(
                sourceUrl = "",
                title = "Input Kosong",
                sourceName = "-",
                isPlaylist = false,
                status = AnalysisStatus.INVALID_URL,
                message = "Masukkan minimal satu URL media atau URL playlist."
            )
        }

        if (lines.size == 1) {
            val url = lines.first()
            if (UrlValidator.validateSyntax(url) is UrlValidationResult.Invalid) {
                return PlaylistAnalysisResult(
                    sourceUrl = url,
                    title = "URL Tidak Valid",
                    sourceName = "-",
                    isPlaylist = false,
                    status = AnalysisStatus.INVALID_URL,
                    message = "Pastikan URL diawali http:// atau https:// dan bukan host lokal/privat."
                )
            }

            val playlistProvider = registry.findPlaylistProvider(url)
            if (playlistProvider != null) {
                return playlistProvider.analyzePlaylist(url)
            }

            val provider = registry.findProvider(url)
                ?: return PlaylistAnalysisResult(
                    sourceUrl = url,
                    title = "Platform Belum Didukung",
                    sourceName = UrlValidator.extractHost(url),
                    isPlaylist = false,
                    status = AnalysisStatus.UNSUPPORTED,
                    message = "Sumber ini belum memiliki SourceProvider aktif. Saat ini didukung: Direct Media URL (.mp4/.mp3/.m4a/.webm/dll.), manifest playlist (.m3u/.m3u8 non-DRM, RSS, JSON), dan Wikimedia Commons API."
                )

            val allowed = provider.checkAccessAllowed(url)
            if (!allowed) {
                return PlaylistAnalysisResult(
                    sourceUrl = url,
                    title = "Akses Dibatasi",
                    sourceName = provider.displayName,
                    isPlaylist = false,
                    status = AnalysisStatus.ACCESS_RESTRICTED,
                    message = "Akses terbatas / memerlukan autentikasi atau DRM."
                )
            }

            val info = provider.analyzeMedia(url)
            return PlaylistAnalysisResult(
                sourceUrl = url,
                title = info.title,
                sourceName = provider.displayName,
                isPlaylist = false,
                status = info.status,
                message = info.statusMessage,
                items = listOf(info)
            )
        }

        val analyzedItems = mutableListOf<MediaInfo>()
        for ((idx, lineUrl) in lines.take(100).withIndex()) {
            if (idx > 0) delay(200L)
            val provider = registry.findProvider(lineUrl)
            val info = when {
                UrlValidator.validateSyntax(lineUrl) is UrlValidationResult.Invalid -> MediaInfo(
                    url = lineUrl,
                    title = "URL #${idx + 1}",
                    sourceName = "Batch Input",
                    status = AnalysisStatus.INVALID_URL,
                    statusMessage = "Format URL tidak valid atau alamat diblokir."
                )
                provider == null -> MediaInfo(
                    url = lineUrl,
                    title = lineUrl.substringAfterLast('/').ifBlank { "URL #${idx + 1}" },
                    sourceName = UrlValidator.extractHost(lineUrl),
                    status = AnalysisStatus.UNSUPPORTED,
                    statusMessage = "Belum ada SourceProvider untuk domain/ekstensi ini."
                )
                else -> provider.analyzeMedia(lineUrl)
            }
            analyzedItems += info
        }

        return PlaylistAnalysisResult(
            sourceUrl = lines.first(),
            title = "Daftar Batch (${analyzedItems.size} URL)",
            sourceName = "Batch URL Input",
            isPlaylist = true,
            status = if (analyzedItems.any { it.status == AnalysisStatus.SUPPORTED }) AnalysisStatus.SUPPORTED else AnalysisStatus.UNSUPPORTED,
            message = if (lines.size > 100) "Dibatasi 100 URL per batch." else null,
            items = analyzedItems
        )
    }
}
