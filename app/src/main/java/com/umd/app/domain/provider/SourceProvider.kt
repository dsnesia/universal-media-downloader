package com.umd.app.domain.provider

import com.umd.app.domain.model.MediaInfo
import com.umd.app.domain.model.PlaylistAnalysisResult

/**
 * Modular contract for media sources.
 * Implement this interface to add new official APIs or open-license repositories
 * without modifying DownloadEngine, Room, or UI layers.
 */
interface SourceProvider {
    val providerId: String
    val displayName: String
    val supportsPlaylists: Boolean
    val minRequestIntervalMs: Long get() = 250L

    /** Returns true if this provider is allowed and equipped to handle the URL. */
    fun canHandle(url: String): Boolean

    /** Checks URL format or access constraints before running network analysis. */
    fun validateUrl(url: String): Boolean

    /** Inspects access rules (e.g., rejects DRM/paywall/auth-gated streams honestly). */
    suspend fun checkAccessAllowed(url: String): Boolean = true

    /** Analyzes a single media URL and returns stream/metadata details. */
    suspend fun analyzeMedia(url: String): MediaInfo

    /** Analyzes a playlist/manifest URL if supported. */
    suspend fun analyzePlaylist(url: String): PlaylistAnalysisResult {
        val single = analyzeMedia(url)
        return PlaylistAnalysisResult(
            sourceUrl = url,
            title = single.title,
            sourceName = displayName,
            isPlaylist = false,
            status = single.status,
            message = single.statusMessage,
            items = listOf(single)
        )
    }
}
