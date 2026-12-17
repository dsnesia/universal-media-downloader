package com.umd.app.domain.media

import com.umd.app.domain.model.OutputFormat
import java.io.File

data class ProcessingRequest(
    val inputFile: File,
    val secondaryAudioFile: File? = null,
    val outputFile: File,
    val targetFormat: OutputFormat,
    val targetAudioBitrateKbps: Int?,
    val targetVideoHeightPx: Int?,
    val targetFps: Int?,
    val targetVideoCodec: String?,
    val sourceMimeType: String,
    val title: String?,
    val artist: String?
)

sealed class ProcessingResult {
    data class Success(
        val file: File,
        val mimeType: String,
        val note: String? = null
    ) : ProcessingResult()

    data class Failed(val reason: String) : ProcessingResult()
}

interface MediaProcessor {
    val engineName: String
    val supportsFullTranscode: Boolean
    suspend fun process(request: ProcessingRequest): ProcessingResult
}
