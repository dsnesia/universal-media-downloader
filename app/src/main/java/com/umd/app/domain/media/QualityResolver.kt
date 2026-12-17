package com.umd.app.domain.media

import com.umd.app.domain.model.AudioQualityOption
import com.umd.app.domain.model.MediaInfo
import com.umd.app.domain.model.VideoFpsOption
import com.umd.app.domain.model.VideoQualityOption

data class ResolvedAudioChoice(
    val effectiveBitrateKbps: Int?,
    val effectiveLabel: String,
    val fallbackNotice: String?,
    val requiresTranscode: Boolean
)

data class ResolvedVideoChoice(
    val effectiveHeightPx: Int?,
    val effectiveFps: Int?,
    val effectiveLabel: String,
    val fallbackNotice: String?
)

/**
 * Enforces anti-upscaling and honest fallback notices when requested quality exceeds source.
 */
object QualityResolver {

    fun availableAudioOptions(info: MediaInfo): List<AudioQualityOption> {
        val sourceBitrate = info.audioBitrateKbps ?: return listOf(AudioQualityOption.ORIGINAL)
        return AudioQualityOption.entries.filter { option ->
            option == AudioQualityOption.ORIGINAL || (option.bitrateKbps ?: 0) <= sourceBitrate
        }
    }

    fun availableVideoQualities(info: MediaInfo): List<VideoQualityOption> {
        val heightsFromStreams = info.streams.filter { it.isVideo }.mapNotNull { it.heightPx }.distinct()
        val maxHeight = heightsFromStreams.maxOrNull() ?: info.originalHeightPx
            ?: return listOf(VideoQualityOption.ORIGINAL)

        return VideoQualityOption.entries.filter { opt ->
            opt == VideoQualityOption.ORIGINAL || (opt.heightPx ?: 0) <= maxHeight
        }
    }

    fun availableFpsOptions(info: MediaInfo): List<VideoFpsOption> {
        val maxFps = info.streams.filter { it.isVideo }.mapNotNull { it.fps }.maxOrNull()
            ?: info.frameRate
            ?: return listOf(VideoFpsOption.ORIGINAL)

        return VideoFpsOption.entries.filter { opt ->
            opt == VideoFpsOption.ORIGINAL || (opt.fps ?: 0) <= maxFps
        }
    }

    fun resolveAudio(requested: AudioQualityOption, info: MediaInfo): ResolvedAudioChoice {
        val isAlreadyMp3 = info.originalFormat.equals("mp3", ignoreCase = true) ||
            info.mimeType.equals("audio/mpeg", ignoreCase = true)
        val sourceBitrate = info.audioBitrateKbps

        if (requested == AudioQualityOption.ORIGINAL) {
            return ResolvedAudioChoice(
                effectiveBitrateKbps = sourceBitrate,
                effectiveLabel = sourceBitrate?.let { "Original ($it kbps)" } ?: "Original (${info.originalFormat})",
                fallbackNotice = null,
                requiresTranscode = !isAlreadyMp3
            )
        }

        val reqKbps = requested.bitrateKbps!!
        if (sourceBitrate != null && reqKbps > sourceBitrate) {
            return ResolvedAudioChoice(
                effectiveBitrateKbps = sourceBitrate,
                effectiveLabel = "$sourceBitrate kbps (maks sumber)",
                fallbackNotice = "Diminta ${requested.label}, namun sumber maksimal $sourceBitrate kbps. Upscaling dicegah.",
                requiresTranscode = !isAlreadyMp3
            )
        }

        val skipReencode = isAlreadyMp3 && sourceBitrate != null && reqKbps >= sourceBitrate
        return ResolvedAudioChoice(
            effectiveBitrateKbps = reqKbps,
            effectiveLabel = requested.label,
            fallbackNotice = null,
            requiresTranscode = !skipReencode
        )
    }

    fun resolveVideo(
        requestedQuality: VideoQualityOption,
        requestedFps: VideoFpsOption,
        info: MediaInfo
    ): ResolvedVideoChoice {
        val srcHeight = info.originalHeightPx
        val srcFps = info.frameRate
        val notices = mutableListOf<String>()

        val effHeight = when {
            requestedQuality == VideoQualityOption.ORIGINAL -> srcHeight
            srcHeight != null && (requestedQuality.heightPx ?: 0) > srcHeight -> {
                notices += "Diminta ${requestedQuality.label}, namun sumber maksimal ${srcHeight}p."
                srcHeight
            }
            else -> requestedQuality.heightPx
        }

        val effFps = when {
            requestedFps == VideoFpsOption.ORIGINAL -> srcFps
            srcFps != null && (requestedFps.fps ?: 0) > srcFps -> {
                notices += "Diminta ${requestedFps.label}, namun sumber maksimal ${srcFps} FPS."
                srcFps
            }
            else -> requestedFps.fps
        }

        val label = buildString {
            append(effHeight?.let { "${it}p" } ?: "Original")
            if (effFps != null) append(" @ ${effFps}fps")
        }

        return ResolvedVideoChoice(
            effectiveHeightPx = effHeight,
            effectiveFps = effFps,
            effectiveLabel = label,
            fallbackNotice = notices.takeIf { it.isNotEmpty() }?.joinToString(" ")
        )
    }
}
