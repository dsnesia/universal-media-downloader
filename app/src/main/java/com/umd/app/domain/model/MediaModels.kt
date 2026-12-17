package com.umd.app.domain.model

enum class AnalysisStatus(val label: String) {
    SUPPORTED("Supported"),
    UNSUPPORTED("Unsupported"),
    INVALID_URL("Invalid URL"),
    ACCESS_RESTRICTED("Access Restricted"),
    ANALYSIS_FAILED("Analysis Failed")
}

enum class OutputFormat(val extension: String, val displayLabel: String) {
    MP3("mp3", "MP3 (Audio)"),
    MP4("mp4", "MP4 (Video)")
}

enum class AudioQualityOption(val bitrateKbps: Int?, val label: String) {
    ORIGINAL(null, "Original / Best Available"),
    K320(320, "320 kbps"),
    K256(256, "256 kbps"),
    K192(192, "192 kbps"),
    K128(128, "128 kbps"),
    K96(96, "96 kbps"),
    K64(64, "64 kbps")
}

enum class VideoQualityOption(val heightPx: Int?, val label: String) {
    ORIGINAL(null, "Original / Source Quality"),
    P4320(4320, "8K (4320p)"),
    P2160(2160, "4K (2160p)"),
    P1440(1440, "1440p"),
    P1080(1080, "1080p"),
    P720(720, "720p"),
    P480(480, "480p"),
    P360(360, "360p"),
    P240(240, "240p"),
    P144(144, "144p")
}

enum class VideoFpsOption(val fps: Int?, val label: String) {
    ORIGINAL(null, "Original"),
    FPS_60(60, "60 FPS"),
    FPS_50(50, "50 FPS"),
    FPS_30(30, "30 FPS"),
    FPS_24(24, "24 FPS")
}

enum class VideoCodecOption(val label: String, val mimeHint: String) {
    H264("H.264", "video/avc"),
    H265("H.265 / HEVC", "video/hevc"),
    AV1("AV1", "video/av01")
}

data class MediaStream(
    val url: String,
    val isVideo: Boolean,
    val isAudio: Boolean,
    val mimeType: String,
    val containerFormat: String,
    val codec: String?,
    val widthPx: Int?,
    val heightPx: Int?,
    val fps: Int?,
    val bitrateKbps: Int?,
    val estimatedSizeBytes: Long?,
    val supportsRange: Boolean
)

data class MediaInfo(
    val url: String,
    val title: String,
    val artist: String? = null,
    val sourceName: String,
    val thumbnailUrl: String? = null,
    val durationMs: Long? = null,
    val estimatedSizeBytes: Long? = null,
    val originalFormat: String = "Unknown",
    val originalWidthPx: Int? = null,
    val originalHeightPx: Int? = null,
    val frameRate: Int? = null,
    val audioCodec: String? = null,
    val videoCodec: String? = null,
    val audioBitrateKbps: Int? = null,
    val supportsRange: Boolean = false,
    val mimeType: String = "application/octet-stream",
    val streams: List<MediaStream> = emptyList(),
    val status: AnalysisStatus = AnalysisStatus.SUPPORTED,
    val statusMessage: String? = null
) {
    val resolutionLabel: String
        get() = if (originalHeightPx != null && originalWidthPx != null) {
            "${originalWidthPx}x${originalHeightPx} (${originalHeightPx}p)"
        } else if (originalHeightPx != null) {
            "${originalHeightPx}p"
        } else {
            "Tidak tersedia"
        }

    val highestQualityLabel: String
        get() = when {
            originalHeightPx != null -> "${originalHeightPx}p" + (frameRate?.let { " @ ${it}fps" } ?: "")
            audioBitrateKbps != null -> "${audioBitrateKbps} kbps"
            else -> originalFormat
        }
}
