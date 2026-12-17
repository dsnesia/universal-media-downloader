package com.umd.app.data.provider

import com.umd.app.core.security.UrlValidationResult
import com.umd.app.core.security.UrlValidator
import com.umd.app.domain.model.AnalysisStatus
import com.umd.app.domain.model.MediaInfo
import com.umd.app.domain.model.PlaylistAnalysisResult
import com.umd.app.domain.provider.SourceProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URI

data class ParsedManifestEntry(
    val title: String,
    val url: String,
    val estimatedSizeBytes: Long? = null,
    val durationMs: Long? = null,
    val mimeType: String? = null
)

data class ParsedManifest(
    val title: String,
    val entries: List<ParsedManifestEntry>,
    val isEncryptedDrm: Boolean = false
)

/**
 * Pure parser exposed for JUnit unit testing without network/Android dependencies.
 */
object PlaylistManifestParser {

    fun parseM3u(content: String, baseUrl: String): ParsedManifest {
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val hasDrmKey = lines.any { it.startsWith("#EXT-X-KEY", ignoreCase = true) && !it.contains("METHOD=NONE", ignoreCase = true) }
        if (hasDrmKey) {
            return ParsedManifest(title = "Encrypted M3U8", entries = emptyList(), isEncryptedDrm = true)
        }

        val entries = mutableListOf<ParsedManifestEntry>()
        var pendingTitle: String? = null
        var pendingDurationMs: Long? = null
        var playlistTitle = "Playlist M3U"

        for (line in lines) {
            when {
                line.startsWith("#PLAYLIST:", ignoreCase = true) -> {
                    playlistTitle = line.substringAfter(':').trim().ifBlank { playlistTitle }
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val body = line.substringAfter(':')
                    val durSec = body.substringBefore(',').trim().toDoubleOrNull()
                    pendingDurationMs = durSec?.takeIf { it > 0 }?.let { (it * 1000).toLong() }
                    pendingTitle = body.substringAfter(',', "").trim().takeIf { it.isNotEmpty() }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val resolved = resolveUrl(baseUrl, line)
                    if (resolved != null) {
                        val fallbackTitle = resolved.substringAfterLast('/').substringBefore('?').substringBeforeLast('.')
                        entries += ParsedManifestEntry(
                            title = pendingTitle ?: fallbackTitle.ifBlank { "Item ${entries.size + 1}" },
                            url = resolved,
                            durationMs = pendingDurationMs
                        )
                    }
                    pendingTitle = null
                    pendingDurationMs = null
                }
            }
        }
        return ParsedManifest(title = playlistTitle, entries = entries)
    }

    fun parseJsonManifest(content: String): ParsedManifest {
        val root = JSONObject(content)
        val title = root.optString("title", "JSON Playlist").ifBlank { "JSON Playlist" }
        val items = root.optJSONArray("items") ?: return ParsedManifest(title, emptyList())
        val entries = mutableListOf<ParsedManifestEntry>()
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val url = obj.optString("url", "").trim()
            if (url.isEmpty()) continue
            entries += ParsedManifestEntry(
                title = obj.optString("title", "Item ${i + 1}").ifBlank { "Item ${i + 1}" },
                url = url,
                estimatedSizeBytes = obj.optLong("sizeBytes", -1L).takeIf { it > 0 },
                durationMs = obj.optLong("durationMs", -1L).takeIf { it > 0 },
                mimeType = obj.optString("mimeType", "").takeIf { it.isNotBlank() }
            )
        }
        return ParsedManifest(title = title, entries = entries)
    }

    fun parseRssFeed(xml: String): ParsedManifest {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var inItem = false
        var channelTitle = "RSS Media Feed"
        var currentTitle: String? = null
        var currentUrl: String? = null
        var currentLength: Long? = null
        var currentType: String? = null
        val entries = mutableListOf<ParsedManifestEntry>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.lowercase()) {
                        "item" -> {
                            inItem = true
                            currentTitle = null
                            currentUrl = null
                            currentLength = null
                            currentType = null
                        }
                        "title" -> {
                            val text = safeNextText(parser)
                            if (inItem) currentTitle = text else if (channelTitle == "RSS Media Feed" && text.isNotBlank()) channelTitle = text
                        }
                        "enclosure" -> {
                            if (inItem) {
                                currentUrl = parser.getAttributeValue(null, "url")
                                currentLength = parser.getAttributeValue(null, "length")?.toLongOrNull()
                                currentType = parser.getAttributeValue(null, "type")
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("item", ignoreCase = true) && inItem) {
                        if (!currentUrl.isNullOrBlank()) {
                            entries += ParsedManifestEntry(
                                title = currentTitle?.takeIf { it.isNotBlank() } ?: "Episode ${entries.size + 1}",
                                url = currentUrl,
                                estimatedSizeBytes = currentLength?.takeIf { it > 0 },
                                mimeType = currentType
                            )
                        }
                        inItem = false
                    }
                }
            }
            event = parser.next()
        }
        return ParsedManifest(title = channelTitle, entries = entries)
    }

    private fun safeNextText(parser: XmlPullParser): String = try {
        parser.nextText().trim()
    } catch (_: Exception) {
        ""
    }

    private fun resolveUrl(base: String, ref: String): String? = try {
        URI(base).resolve(ref).toASCIIString()
    } catch (_: Exception) {
        null
    }
}

/**
 * Supports unencrypted M3U playlists, RSS 2.0 podcast/media feeds, and structured JSON manifests.
 */
class PlaylistManifestSourceProvider(
    private val httpClient: OkHttpClient,
    private val directProvider: DirectMediaSourceProvider
) : SourceProvider {

    override val providerId: String = "playlist_manifest"
    override val displayName: String = "Playlist Manifest / RSS"
    override val supportsPlaylists: Boolean = true
    override val minRequestIntervalMs: Long = 300L

    private val extensions = setOf("m3u", "m3u8", "rss", "xml", "json")

    override fun canHandle(url: String): Boolean {
        val syntax = UrlValidator.validateSyntax(url)
        if (syntax !is UrlValidationResult.Valid) return false
        val path = syntax.uri.path?.lowercase() ?: return false
        return path.substringAfterLast('.', "") in extensions
    }

    override fun validateUrl(url: String): Boolean =
        UrlValidator.validateSyntax(url) is UrlValidationResult.Valid

    override suspend fun analyzeMedia(url: String): MediaInfo {
        val pl = analyzePlaylist(url)
        return pl.items.firstOrNull() ?: MediaInfo(
            url = url,
            title = pl.title,
            sourceName = displayName,
            status = pl.status,
            statusMessage = pl.message
        )
    }

    override suspend fun analyzePlaylist(url: String): PlaylistAnalysisResult = withContext(Dispatchers.IO) {
        val valid = UrlValidator.validateWithDnsCheck(url)
        if (valid is UrlValidationResult.Invalid) {
            return@withContext PlaylistAnalysisResult(
                sourceUrl = url,
                title = "Playlist Tidak Valid",
                sourceName = displayName,
                isPlaylist = true,
                status = AnalysisStatus.INVALID_URL,
                message = valid.reason
            )
        }

        val normalized = (valid as UrlValidationResult.Valid).normalizedUrl
        val bodyText = try {
            val req = Request.Builder().url(normalized).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return@withContext PlaylistAnalysisResult(
                        sourceUrl = normalized,
                        title = "Akses Ditolak",
                        sourceName = displayName,
                        isPlaylist = true,
                        status = AnalysisStatus.ACCESS_RESTRICTED,
                        message = "Server menolak akses playlist (HTTP ${resp.code})."
                    )
                }
                if (!resp.isSuccessful) {
                    return@withContext PlaylistAnalysisResult(
                        sourceUrl = normalized,
                        title = "Gagal Memuat Playlist",
                        sourceName = displayName,
                        isPlaylist = true,
                        status = AnalysisStatus.ANALYSIS_FAILED,
                        message = "HTTP ${resp.code} saat membaca manifest."
                    )
                }
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                if (bytes.size > 5 * 1024 * 1024) {
                    return@withContext PlaylistAnalysisResult(
                        sourceUrl = normalized,
                        title = "Manifest Terlalu Besar",
                        sourceName = displayName,
                        isPlaylist = true,
                        status = AnalysisStatus.UNSUPPORTED,
                        message = "Ukuran manifest melebihi batas 5 MB."
                    )
                }
                String(bytes, Charsets.UTF_8)
            }
        } catch (e: Exception) {
            return@withContext PlaylistAnalysisResult(
                sourceUrl = normalized,
                title = "Analisis Gagal",
                sourceName = displayName,
                isPlaylist = true,
                status = AnalysisStatus.ANALYSIS_FAILED,
                message = e.message ?: "Gagal mengunduh manifest."
            )
        }

        val ext = valid.uri.path.orEmpty().substringAfterLast('.', "").lowercase()
        val parsed = try {
            when {
                ext == "m3u" || ext == "m3u8" || bodyText.trimStart().startsWith("#EXTM3U") ->
                    PlaylistManifestParser.parseM3u(bodyText, normalized)
                ext == "json" || bodyText.trimStart().startsWith("{") ->
                    PlaylistManifestParser.parseJsonManifest(bodyText)
                else ->
                    PlaylistManifestParser.parseRssFeed(bodyText)
            }
        } catch (e: Exception) {
            return@withContext PlaylistAnalysisResult(
                sourceUrl = normalized,
                title = "Format Playlist Tidak Valid",
                sourceName = displayName,
                isPlaylist = true,
                status = AnalysisStatus.ANALYSIS_FAILED,
                message = "Gagal mem-parse manifest: ${e.message}"
            )
        }

        if (parsed.isEncryptedDrm) {
            return@withContext PlaylistAnalysisResult(
                sourceUrl = normalized,
                title = parsed.title,
                sourceName = displayName,
                isPlaylist = true,
                status = AnalysisStatus.ACCESS_RESTRICTED,
                message = "Stream terenkripsi (#EXT-X-KEY) tidak didukung dan tidak dilewati."
            )
        }

        if (parsed.entries.isEmpty()) {
            return@withContext PlaylistAnalysisResult(
                sourceUrl = normalized,
                title = parsed.title,
                sourceName = displayName,
                isPlaylist = true,
                status = AnalysisStatus.UNSUPPORTED,
                message = "Tidak ada item media langsung yang ditemukan dalam playlist."
            )
        }

        val analyzedItems = mutableListOf<MediaInfo>()
        val cappedEntries = parsed.entries.take(100)
        for ((index, entry) in cappedEntries.withIndex()) {
            if (index > 0) delay(minRequestIntervalMs)
            val info = if (directProvider.canHandle(entry.url)) {
                val probed = directProvider.analyzeMedia(entry.url)
                probed.copy(
                    title = entry.title.ifBlank { probed.title },
                    durationMs = entry.durationMs ?: probed.durationMs,
                    estimatedSizeBytes = probed.estimatedSizeBytes ?: entry.estimatedSizeBytes
                )
            } else {
                MediaInfo(
                    url = entry.url,
                    title = entry.title,
                    sourceName = displayName,
                    durationMs = entry.durationMs,
                    estimatedSizeBytes = entry.estimatedSizeBytes,
                    mimeType = entry.mimeType ?: "application/octet-stream",
                    status = AnalysisStatus.UNSUPPORTED,
                    statusMessage = "Tautan bukan file media langsung yang didukung."
                )
            }
            analyzedItems += info
        }

        PlaylistAnalysisResult(
            sourceUrl = normalized,
            title = parsed.title,
            sourceName = displayName,
            isPlaylist = true,
            status = if (analyzedItems.any { it.status == AnalysisStatus.SUPPORTED }) {
                AnalysisStatus.SUPPORTED
            } else {
                AnalysisStatus.UNSUPPORTED
            },
            message = if (parsed.entries.size > 100) {
                "Menampilkan 100 item pertama dari total ${parsed.entries.size} item."
            } else null,
            items = analyzedItems
        )
    }
}
