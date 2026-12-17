package com.umd.app.data.media

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.umd.app.domain.media.MediaProcessor
import com.umd.app.domain.media.ProcessingRequest
import com.umd.app.domain.media.ProcessingResult
import com.umd.app.domain.model.OutputFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/**
 * Real on-device media processor:
 * - Delegates full transcoding/bitrate changes to FfmpegEngine if available.
 * - Otherwise performs honest zero-reencode stream copy (MP3 pass-through, MP4 muxing via MediaExtractor + MediaMuxer).
 * - Never renames non-MP3 files as ".mp3" or performs fake upscaling.
 */
class NativeMediaMuxerProcessor(
    private val ffmpegEngine: FfmpegEngine
) : MediaProcessor {

    override val engineName: String
        get() = if (ffmpegEngine.isAvailable) "FFmpeg + MediaMuxer" else "Android MediaMuxer (Copy Mode)"

    override val supportsFullTranscode: Boolean
        get() = ffmpegEngine.isAvailable

    override suspend fun process(request: ProcessingRequest): ProcessingResult = withContext(Dispatchers.IO) {
        if (!request.inputFile.exists() || request.inputFile.length() == 0L) {
            return@withContext ProcessingResult.Failed("File sumber tidak ditemukan atau kosong.")
        }

        val isSourceMp3 = request.sourceMimeType.equals("audio/mpeg", ignoreCase = true) ||
            request.inputFile.extension.equals("mp3", ignoreCase = true)
        val isSourceMp4 = request.sourceMimeType.equals("video/mp4", ignoreCase = true) ||
            request.inputFile.extension.equals("mp4", ignoreCase = true)

        when (request.targetFormat) {
            OutputFormat.MP3 -> processAudio(request, isSourceMp3)
            OutputFormat.MP4 -> processVideo(request, isSourceMp4)
        }
    }

    private suspend fun processAudio(request: ProcessingRequest, isSourceMp3: Boolean): ProcessingResult {
        if (isSourceMp3 && request.targetAudioBitrateKbps == null) {
            return copyFileResult(request.inputFile, request.outputFile, "audio/mpeg", "Disalin langsung tanpa encoding ulang.")
        }

        if (ffmpegEngine.isAvailable) {
            val args = mutableListOf("-y", "-i", request.inputFile.absolutePath, "-vn")
            request.targetAudioBitrateKbps?.let {
                args += listOf("-b:a", "${it}k")
            }
            args += listOf("-codec:a", "libmp3lame")
            request.title?.takeIf { it.isNotBlank() }?.let {
                args += listOf("-metadata", "title=$it")
            }
            request.artist?.takeIf { it.isNotBlank() }?.let {
                args += listOf("-metadata", "artist=$it")
            }
            args += request.outputFile.absolutePath

            return ffmpegEngine.execute(args, request.outputFile).fold(
                onSuccess = { ProcessingResult.Success(it, "audio/mpeg") },
                onFailure = { ProcessingResult.Failed(it.message ?: "Konversi MP3 gagal.") }
            )
        }

        return if (isSourceMp3) {
            copyFileResult(
                request.inputFile,
                request.outputFile,
                "audio/mpeg",
                "Disimpan sebagai MP3 asli tanpa re-encode bitrate (FFmpeg belum dibundel)."
            )
        } else {
            val fallbackExt = extFromMime(request.sourceMimeType)
            val honestFile = File(request.outputFile.parentFile, "${request.outputFile.nameWithoutExtension}.$fallbackExt")
            copyFileResult(
                request.inputFile,
                honestFile,
                request.sourceMimeType,
                "Disimpan dalam format asli (.$fallbackExt). Konversi ke MP3 memerlukan FFmpeg binary (lihat docs/INSTALLATION.md)."
            )
        }
    }

    private suspend fun processVideo(request: ProcessingRequest, isSourceMp4: Boolean): ProcessingResult {
        val needsSeparateMux = request.secondaryAudioFile != null && request.secondaryAudioFile.exists()

        if (needsSeparateMux && !ffmpegEngine.isAvailable) {
            return try {
                muxTracksWithMediaMuxer(
                    videoFile = request.inputFile,
                    audioFile = request.secondaryAudioFile!!,
                    outputFile = request.outputFile
                )
                ProcessingResult.Success(
                    file = request.outputFile,
                    mimeType = "video/mp4",
                    note = "Video & audio digabungkan tanpa re-encoding via Android MediaMuxer."
                )
            } catch (e: Exception) {
                ProcessingResult.Failed("Penggabungan MediaMuxer gagal: ${e.message}")
            }
        }

        if (isSourceMp4 && !needsSeparateMux && request.targetVideoHeightPx == null && request.targetFps == null) {
            return copyFileResult(request.inputFile, request.outputFile, "video/mp4", "Disalin langsung tanpa encoding ulang.")
        }

        if (ffmpegEngine.isAvailable) {
            val args = mutableListOf("-y", "-i", request.inputFile.absolutePath)
            if (needsSeparateMux) {
                args += listOf("-i", request.secondaryAudioFile!!.absolutePath)
            }
            if (request.targetVideoHeightPx != null || request.targetFps != null || request.targetVideoCodec != null) {
                val codecName = when (request.targetVideoCodec) {
                    "video/hevc" -> "libx265"
                    "video/av01" -> "libaom-av1"
                    else -> "libx264"
                }
                args += listOf("-c:v", codecName)
                request.targetVideoHeightPx?.let { h ->
                    args += listOf("-vf", "scale=-2:$h")
                }
                request.targetFps?.let { fps ->
                    args += listOf("-r", fps.toString())
                }
                args += listOf("-c:a", "copy")
            } else {
                args += listOf("-c", "copy")
            }
            args += listOf("-movflags", "+faststart", request.outputFile.absolutePath)

            return ffmpegEngine.execute(args, request.outputFile).fold(
                onSuccess = { ProcessingResult.Success(it, "video/mp4") },
                onFailure = { ProcessingResult.Failed(it.message ?: "Proses video FFmpeg gagal.") }
            )
        }

        return if (isSourceMp4) {
            copyFileResult(
                request.inputFile,
                request.outputFile,
                "video/mp4",
                "Disimpan kualitas asli MP4 (re-encode resolusi/FPS/codec memerlukan FFmpeg binary)."
            )
        } else {
            val fallbackExt = extFromMime(request.sourceMimeType)
            val honestFile = File(request.outputFile.parentFile, "${request.outputFile.nameWithoutExtension}.$fallbackExt")
            copyFileResult(
                request.inputFile,
                honestFile,
                request.sourceMimeType,
                "Disimpan dalam format asli (.$fallbackExt). Konversi ke MP4 memerlukan FFmpeg binary."
            )
        }
    }

    private fun copyFileResult(src: File, dst: File, mime: String, note: String): ProcessingResult {
        return try {
            if (src.absolutePath != dst.absolutePath) {
                src.copyTo(dst, overwrite = true)
            }
            ProcessingResult.Success(dst, mime, note)
        } catch (e: Exception) {
            ProcessingResult.Failed("Gagal menyalin file: ${e.message}")
        }
    }

    private fun muxTracksWithMediaMuxer(videoFile: File, audioFile: File, outputFile: File) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val videoTrackIdx = selectTrack(videoExtractor, "video/")
                ?: throw IllegalStateException("Track video tidak ditemukan.")
            val audioTrackIdx = selectTrack(audioExtractor, "audio/")
                ?: throw IllegalStateException("Track audio tidak ditemukan.")

            videoExtractor.selectTrack(videoTrackIdx)
            audioExtractor.selectTrack(audioTrackIdx)

            val videoFormat: MediaFormat = videoExtractor.getTrackFormat(videoTrackIdx)
            val audioFormat: MediaFormat = audioExtractor.getTrackFormat(audioTrackIdx)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outVideoTrack = muxer.addTrack(videoFormat)
            val outAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            copySamples(videoExtractor, muxer, outVideoTrack)
            copySamples(audioExtractor, muxer, outAudioTrack)
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun selectTrack(extractor: MediaExtractor, mimePrefix: String): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return null
    }

    private fun copySamples(extractor: MediaExtractor, muxer: MediaMuxer, trackIndex: Int) {
        val buffer = ByteBuffer.allocate(1024 * 1024)
        val info = MediaCodec.BufferInfo()
        while (true) {
            info.offset = 0
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break
            info.size = sampleSize
            info.presentationTimeUs = extractor.sampleTime
            info.flags = extractor.sampleFlags
            muxer.writeSampleData(trackIndex, buffer, info)
            extractor.advance()
        }
    }

    private fun extFromMime(mime: String): String = when {
        mime.contains("video/webm") -> "webm"
        mime.contains("audio/webm") -> "webm"
        mime.contains("audio/mp4") -> "m4a"
        mime.contains("audio/ogg") -> "ogg"
        mime.contains("audio/wav") -> "wav"
        mime.contains("audio/flac") -> "flac"
        mime.contains("video/quicktime") -> "mov"
        mime.contains("matroska") -> "mkv"
        mime.contains("mpeg") -> "mp3"
        mime.contains("video/mp4") -> "mp4"
        else -> "bin"
    }
}
