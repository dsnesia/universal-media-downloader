package com.umd.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.umd.app.core.security.FileNameSanitizer
import com.umd.app.core.storage.StorageInfoProvider
import com.umd.app.domain.media.QualityResolver
import com.umd.app.domain.model.*
import com.umd.app.domain.repository.DownloadRepository
import com.umd.app.domain.repository.MediaAnalysisRepository
import com.umd.app.domain.repository.PlaylistHistoryRepository
import com.umd.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val urlInput: String = "",
    val isAnalyzing: Boolean = false,
    val analysisResult: PlaylistAnalysisResult? = null,
    val selectedFormat: OutputFormat = OutputFormat.MP3,
    val selectedAudioQuality: AudioQualityOption = AudioQualityOption.ORIGINAL,
    val selectedVideoQuality: VideoQualityOption = VideoQualityOption.ORIGINAL,
    val selectedVideoFps: VideoFpsOption = VideoFpsOption.ORIGINAL,
    val selectedVideoCodec: VideoCodecOption = VideoCodecOption.H264,
    val playlistQualityMode: PlaylistQualityMode = PlaylistQualityMode.APPLY_TO_ALL,
    val playlistSelections: List<PlaylistItemSelection> = emptyList(),
    val customPlaylistFolder: String = "",
    val useAutoPlaylistFolder: Boolean = true,
    val storageWarning: String? = null,
    val feedbackMessage: String? = null
)

class HomeViewModel(
    private val analysisRepository: MediaAnalysisRepository,
    private val downloadRepository: DownloadRepository,
    private val playlistHistoryRepository: PlaylistHistoryRepository,
    private val settingsRepository: SettingsRepository,
    private val storageInfoProvider: StorageInfoProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val playlistHistory: StateFlow<List<PlaylistHistoryRecord>> =
        playlistHistoryRepository.observeHistory()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            val defaults = settingsRepository.settingsFlow.first()
            _uiState.update {
                it.copy(
                    selectedFormat = defaults.defaultFormat,
                    selectedAudioQuality = defaults.defaultAudioQuality,
                    selectedVideoQuality = defaults.defaultVideoQuality,
                    useAutoPlaylistFolder = defaults.useAutoPlaylistFolder
                )
            }
        }
    }

    fun onUrlChanged(value: String) {
        _uiState.update { it.copy(urlInput = value, feedbackMessage = null) }
    }

    fun analyze() {
        val raw = _uiState.value.urlInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(feedbackMessage = "Masukkan URL media atau playlist terlebih dahulu.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true, feedbackMessage = null, storageWarning = null) }
            val result = analysisRepository.analyzeInput(raw)
            val selections = result.items.mapIndexed { idx, info ->
                PlaylistItemSelection(index = idx + 1, mediaInfo = info)
            }
            val totalEst = result.totalEstimatedBytes
            val warning = if (totalEst > 0L && !storageInfoProvider.hasEnoughSpace(totalEst)) {
                "Peringatan: Ruang penyimpanan mungkin tidak cukup untuk estimasi total unduhan."
            } else null

            _uiState.update {
                it.copy(
                    isAnalyzing = false,
                    analysisResult = result,
                    playlistSelections = selections,
                    customPlaylistFolder = FileNameSanitizer.sanitizeBaseName(result.title, "Playlist", 50),
                    storageWarning = warning
                )
            }
        }
    }

    fun setFormat(format: OutputFormat) = _uiState.update { it.copy(selectedFormat = format) }
    fun setAudioQuality(q: AudioQualityOption) = _uiState.update { it.copy(selectedAudioQuality = q) }
    fun setVideoQuality(q: VideoQualityOption) = _uiState.update { it.copy(selectedVideoQuality = q) }
    fun setVideoFps(fps: VideoFpsOption) = _uiState.update { it.copy(selectedVideoFps = fps) }
    fun setVideoCodec(codec: VideoCodecOption) = _uiState.update { it.copy(selectedVideoCodec = codec) }
    fun setPlaylistQualityMode(mode: PlaylistQualityMode) = _uiState.update { it.copy(playlistQualityMode = mode) }
    fun setCustomPlaylistFolder(name: String) = _uiState.update { it.copy(customPlaylistFolder = name) }
    fun setUseAutoPlaylistFolder(enabled: Boolean) = _uiState.update { it.copy(useAutoPlaylistFolder = enabled) }

    fun togglePlaylistItem(index: Int) {
        _uiState.update { state ->
            state.copy(
                playlistSelections = state.playlistSelections.map { item ->
                    if (item.index == index && item.mediaInfo.status == AnalysisStatus.SUPPORTED) {
                        item.copy(isSelected = !item.isSelected)
                    } else item
                }
            )
        }
    }

    fun selectAllSupported() {
        _uiState.update { state ->
            state.copy(
                playlistSelections = state.playlistSelections.map {
                    it.copy(isSelected = it.mediaInfo.status == AnalysisStatus.SUPPORTED)
                }
            )
        }
    }

    fun deselectAll() {
        _uiState.update { state ->
            state.copy(playlistSelections = state.playlistSelections.map { it.copy(isSelected = false) })
        }
    }

    fun setItemAudioQuality(index: Int, quality: AudioQualityOption) {
        _uiState.update { state ->
            state.copy(
                playlistSelections = state.playlistSelections.map {
                    if (it.index == index) it.copy(individualAudioQuality = quality) else it
                }
            )
        }
    }

    fun setItemVideoQuality(index: Int, quality: VideoQualityOption) {
        _uiState.update { state ->
            state.copy(
                playlistSelections = state.playlistSelections.map {
                    if (it.index == index) it.copy(individualVideoQuality = quality) else it
                }
            )
        }
    }

    fun downloadSingle(onStarted: () -> Unit) {
        val state = _uiState.value
        val item = state.analysisResult?.items?.firstOrNull() ?: return
        if (item.status != AnalysisStatus.SUPPORTED) return

        viewModelScope.launch {
            val settings = settingsRepository.settingsFlow.first()
            val fileName = FileNameSanitizer.buildFileName(
                pattern = "{title}",
                index = null,
                title = item.title,
                extension = state.selectedFormat.extension
            )
            downloadRepository.enqueueSingle(
                DownloadRequest(
                    mediaInfo = item,
                    outputFormat = state.selectedFormat,
                    audioQuality = state.selectedAudioQuality,
                    videoQuality = state.selectedVideoQuality,
                    videoFps = state.selectedVideoFps,
                    videoCodec = state.selectedVideoCodec,
                    fileName = fileName,
                    useMainDownloadsFolder = settings.useMainDownloadsFolder
                )
            )
            _uiState.update { it.copy(feedbackMessage = "Unduhan ditambahkan ke antrean.") }
            onStarted()
        }
    }

    fun downloadPlaylist(onlySelected: Boolean, onStarted: () -> Unit) {
        val state = _uiState.value
        val result = state.analysisResult ?: return
        val targets = state.playlistSelections.filter {
            it.mediaInfo.status == AnalysisStatus.SUPPORTED && (!onlySelected || it.isSelected)
        }
        if (targets.isEmpty()) {
            _uiState.update { it.copy(feedbackMessage = "Tidak ada item yang dipilih untuk diunduh.") }
            return
        }

        val totalEst = targets.mapNotNull { it.mediaInfo.estimatedSizeBytes }.sum()
        if (totalEst > 0L && !storageInfoProvider.hasEnoughSpace(totalEst)) {
            _uiState.update { it.copy(storageWarning = "Ruang penyimpanan tidak mencukupi untuk batch ini.") }
            return
        }

        viewModelScope.launch {
            val settings = settingsRepository.settingsFlow.first()
            val folderName = if (state.useAutoPlaylistFolder) {
                FileNameSanitizer.sanitizeBaseName(
                    state.customPlaylistFolder.ifBlank { result.title },
                    fallback = "Playlist",
                    maxLength = 60
                )
            } else {
                ""
            }

            val existingNames = mutableSetOf<String>()
            val requests = targets.map { sel ->
                val rawName = FileNameSanitizer.buildFileName(
                    pattern = settings.fileNamingPattern,
                    index = sel.index,
                    title = sel.mediaInfo.title,
                    extension = state.selectedFormat.extension
                )
                val uniqueName = FileNameSanitizer.resolveUniqueName(rawName, existingNames)
                existingNames += uniqueName

                val audioQ = if (state.playlistQualityMode == PlaylistQualityMode.INDIVIDUAL) {
                    sel.individualAudioQuality
                } else state.selectedAudioQuality

                val videoQ = if (state.playlistQualityMode == PlaylistQualityMode.INDIVIDUAL) {
                    sel.individualVideoQuality
                } else state.selectedVideoQuality

                DownloadRequest(
                    mediaInfo = sel.mediaInfo,
                    outputFormat = state.selectedFormat,
                    audioQuality = audioQ,
                    videoQuality = videoQ,
                    videoFps = state.selectedVideoFps,
                    videoCodec = state.selectedVideoCodec,
                    fileName = uniqueName,
                    indexInBatch = sel.index,
                    targetSubFolder = folderName.takeIf { it.isNotBlank() },
                    useMainDownloadsFolder = settings.useMainDownloadsFolder
                )
            }

            downloadRepository.enqueueBatch(
                requests = requests,
                batchTitle = result.title,
                sourceUrl = result.sourceUrl,
                outputFormat = state.selectedFormat,
                folderName = folderName
            )
            _uiState.update { it.copy(feedbackMessage = "${requests.size} item playlist ditambahkan ke antrean.") }
            onStarted()
        }
    }

    fun reloadFromHistory(record: PlaylistHistoryRecord) {
        val text = if (record.sourceUrl.isNotBlank()) record.sourceUrl else record.itemUrls.joinToString("\n")
        _uiState.update { it.copy(urlInput = text, selectedFormat = record.outputFormat) }
        analyze()
    }

    fun clearFeedback() = _uiState.update { it.copy(feedbackMessage = null) }

    fun audioOptionsFor(info: MediaInfo): List<AudioQualityOption> = QualityResolver.availableAudioOptions(info)
    fun videoOptionsFor(info: MediaInfo): List<VideoQualityOption> = QualityResolver.availableVideoQualities(info)
    fun fpsOptionsFor(info: MediaInfo): List<VideoFpsOption> = QualityResolver.availableFpsOptions(info)

    class Factory(
        private val analysisRepository: MediaAnalysisRepository,
        private val downloadRepository: DownloadRepository,
        private val playlistHistoryRepository: PlaylistHistoryRepository,
        private val settingsRepository: SettingsRepository,
        private val storageInfoProvider: StorageInfoProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                analysisRepository,
                downloadRepository,
                playlistHistoryRepository,
                settingsRepository,
                storageInfoProvider
            ) as T
        }
    }
}
