package com.umd.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.umd.app.core.storage.StorageInfoProvider
import com.umd.app.core.storage.StorageStatus
import com.umd.app.domain.model.*
import com.umd.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val storageInfoProvider: StorageInfoProvider
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _storageStatus = MutableStateFlow(storageInfoProvider.getStorageStatus())
    val storageStatus: StateFlow<StorageStatus> = _storageStatus.asStateFlow()

    private val _cacheMessage = MutableStateFlow<String?>(null)
    val cacheMessage: StateFlow<String?> = _cacheMessage.asStateFlow()

    fun updateTheme(mode: ThemeMode) = viewModelScope.launch {
        settingsRepository.update { it.copy(themeMode = mode) }
    }

    fun updateDefaultFormat(fmt: OutputFormat) = viewModelScope.launch {
        settingsRepository.update { it.copy(defaultFormat = fmt) }
    }

    fun updateDefaultAudioQuality(q: AudioQualityOption) = viewModelScope.launch {
        settingsRepository.update { it.copy(defaultAudioQuality = q) }
    }

    fun updateDefaultVideoQuality(q: VideoQualityOption) = viewModelScope.launch {
        settingsRepository.update { it.copy(defaultVideoQuality = q) }
    }

    fun updateDownloadLocation(useMainDownloads: Boolean) = viewModelScope.launch {
        settingsRepository.update { it.copy(useMainDownloadsFolder = useMainDownloads) }
    }

    fun updateConcurrentLimit(limit: Int) = viewModelScope.launch {
        settingsRepository.update { it.copy(concurrentDownloadLimit = limit.coerceIn(1, 4)) }
    }

    fun updateWifiOnly(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.update { it.copy(wifiOnly = enabled) }
    }

    fun updateNotifications(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.update { it.copy(notificationsEnabled = enabled) }
    }

    fun updateAutoClearTemp(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.update { it.copy(autoClearTempFiles = enabled) }
    }

    fun updateNamingPattern(pattern: String) = viewModelScope.launch {
        settingsRepository.update { it.copy(fileNamingPattern = pattern.ifBlank { "{index} - {title}" }) }
    }

    fun refreshStorage() {
        _storageStatus.value = storageInfoProvider.getStorageStatus()
    }

    fun clearTempCache() {
        val cleared = storageInfoProvider.clearTempFiles()
        _cacheMessage.value = "Cache sementara dibersihkan ($cleared byte)."
        refreshStorage()
    }

    class Factory(
        private val repo: SettingsRepository,
        private val storage: StorageInfoProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(repo, storage) as T
    }
}
