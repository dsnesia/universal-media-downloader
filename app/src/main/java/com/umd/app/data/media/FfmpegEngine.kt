package com.umd.app.data.media

import java.io.File

/**
 * Pluggable contract for native FFmpeg transcoding/muxing.
 *
 * NOTE: arthenica/ffmpeg-kit upstream was retired/archived in 2025.
 * Rather than depending on a dead Maven artifact, this app ships with:
 * 1. UnavailableFfmpegEngine (default safe fallback)
 * 2. NativeMediaMuxerProcessor (Android MediaExtractor/MediaMuxer lossless remuxing & stream copy)
 * 3. FfmpegKitAdapter.kt.template for builders supplying a maintained fork or custom NDK FFmpeg AAR.
 */
interface FfmpegEngine {
    val isAvailable: Boolean
    val description: String
    suspend fun execute(arguments: List<String>, outputFile: File): Result<File>
}

class UnavailableFfmpegEngine : FfmpegEngine {
    override val isAvailable: Boolean = false
    override val description: String =
        "FFmpeg binary belum dibundel. Mode aktif: Android MediaMuxer (copy stream kompatibel & remux MP4 tanpa encoding ulang)."

    override suspend fun execute(arguments: List<String>, outputFile: File): Result<File> {
        return Result.failure(
            UnsupportedOperationException(
                "Konversi ulang (transcoding) memerlukan integrasi FFmpeg Android yang terpelihara. Lihat docs/INSTALLATION.md."
            )
        )
    }
}
