package com.umd.app.data.provider

import com.umd.app.core.security.UrlValidationResult
import com.umd.app.core.security.UrlValidator
import com.umd.app.domain.model.AnalysisStatus
import com.umd.app.domain.model.MediaInfo
import com.umd.app.domain.model.MediaStream
import com.umd.app.domain.provider.SourceProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Official MediaWiki API integration for open-licensed Wikimedia Commons File pages.
 * Note: Requires real device network testing before claiming full end-to-end verification.
 */
class WikimediaCommonsSourceProvider(
    private val httpClient: OkHttpClient
) : SourceProvider {

    override val providerId: String = "wikimedia_commons"
    override val displayName: String = "Wikimedia Commons (API)"
    override val supportsPlaylists: Boolean = false
    override val minRequestIntervalMs: Long = 400L

    override fun canHandle(url: String): Boolean {
        val syntax = UrlValidator.validateSyntax(url)
        if (syntax !is UrlValidationResult.Valid) return false
        val host = syntax.uri.host?.lowercase() ?: return false
        val path = syntax.uri.path ?: return false
        return host == "commons.wikimedia.org" && path.contains("/wiki/File:")
    }

    override fun validateUrl(url: String): Boolean = canHandle(url)

    override suspend fun analyzeMedia(url: String): MediaInfo = withContext(Dispatchers.IO) {
        val syntax = UrlValidator.validateSyntax(url)
        if (syntax !is UrlValidationResult.Valid) {
            return@withContext MediaInfo(
                url = url,
                title = "URL Tidak Valid",
                sourceName = displayName,
                status = AnalysisStatus.INVALID_URL
            )
        }

        val fileTitle = syntax.uri.path.substringAfter("/wiki/", "")
        if (!fileTitle.startsWith("File:")) {
            return@withContext MediaInfo(
                url = url,
                title = "Halaman Bukan File Media",
                sourceName = displayName,
                status = AnalysisStatus.UNSUPPORTED,
                statusMessage = "Hanya halaman File: Wikimedia Commons yang didukung."
            )
        }

        val apiUrl = "https://commons.wikimedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("titles", fileTitle)
            .addQueryParameter("prop", "imageinfo")
            .addQueryParameter("iiprop", "url|size|mime|mediatype")
            .addQueryParameter("format", "json")
            .build()

        try {
            val req = Request.Builder()
                .url(apiUrl)
                .header("User-Agent", "UniversalMediaDownloader/1.0 (Android open-media client)")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext MediaInfo(
                        url = url,
                        title = fileTitle,
                        sourceName = displayName,
                        status = AnalysisStatus.ANALYSIS_FAILED,
                        statusMessage = "API Wikimedia merespons HTTP ${resp.code}."
                    )
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val pages = json.optJSONObject("query")?.optJSONObject("pages")
                    ?: return@withContext MediaInfo(
                        url = url,
                        title = fileTitle,
                        sourceName = displayName,
                        status = AnalysisStatus.ANALYSIS_FAILED,
                        statusMessage = "Respons API Wikimedia tidak berisi objek pages."
                    )

                val firstKey = pages.keys().asSequence().firstOrNull()
                    ?: return@withContext MediaInfo(
                        url = url,
                        title = fileTitle,
                        sourceName = displayName,
                        status = AnalysisStatus.ANALYSIS_FAILED
                    )

                val pageObj = pages.optJSONObject(firstKey)
                val infoArr = pageObj?.optJSONArray("imageinfo")
                val infoObj = infoArr?.optJSONObject(0)
                    ?: return@withContext MediaInfo(
                        url = url,
                        title = fileTitle,
                        sourceName = displayName,
                        status = AnalysisStatus.UNSUPPORTED,
                        statusMessage = "File tidak ditemukan di Wikimedia Commons."
                    )

                val directUrl = infoObj.optString("url", "")
                val mime = infoObj.optString("mime", "application/octet-stream")
                val mediaType = infoObj.optString("mediatype", "")
                val sizeBytes = infoObj.optLong("size", -1L).takeIf { it > 0 }
                val width = infoObj.optInt("width", 0).takeIf { it > 0 }
                val height = infoObj.optInt("height", 0).takeIf { it > 0 }

                if (directUrl.isBlank() || (mediaType != "AUDIO" && mediaType != "VIDEO")) {
                    return@withContext MediaInfo(
                        url = url,
                        title = fileTitle.removePrefix("File:"),
                        sourceName = displayName,
                        mimeType = mime,
                        status = AnalysisStatus.UNSUPPORTED,
                        statusMessage = "Tipe media ($mediaType / $mime) bukan audio/video."
                    )
                }

                val isVideo = mediaType == "VIDEO"
                val ext = directUrl.substringAfterLast('.', if (isVideo) "mp4" else "ogg").substringBefore('?')

                MediaInfo(
                    url = directUrl,
                    title = fileTitle.removePrefix("File:").substringBeforeLast('.'),
                    sourceName = displayName,
                    estimatedSizeBytes = sizeBytes,
                    originalFormat = ext.uppercase(),
                    originalWidthPx = width,
                    originalHeightPx = height,
                    supportsRange = true,
                    mimeType = mime,
                    streams = listOf(
                        MediaStream(
                            url = directUrl,
                            isVideo = isVideo,
                            isAudio = true,
                            mimeType = mime,
                            containerFormat = ext.uppercase(),
                            codec = null,
                            widthPx = width,
                            heightPx = height,
                            fps = null,
                            bitrateKbps = null,
                            estimatedSizeBytes = sizeBytes,
                            supportsRange = true
                        )
                    ),
                    status = AnalysisStatus.SUPPORTED
                )
            }
        } catch (e: Exception) {
            MediaInfo(
                url = url,
                title = fileTitle.removePrefix("File:"),
                sourceName = displayName,
                status = AnalysisStatus.ANALYSIS_FAILED,
                statusMessage = e.message ?: "Gagal menghubungi Wikimedia Commons API."
            )
        }
    }
}
