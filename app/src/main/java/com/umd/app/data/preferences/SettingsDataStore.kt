package com.umd.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.umd.app.domain.model.AppSettings
import com.umd.app.domain.model.AudioQualityOption
import com.umd.app.domain.model.OutputFormat
import com.umd.app.domain.model.ThemeMode
import com.umd.app.domain.model.VideoQualityOption
import com.umd.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.umdDataStore: DataStore<Preferences> by preferencesDataStore(name = "umd_settings")

class SettingsDataStore(private val context: Context) : SettingsRepository {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val DEFAULT_FORMAT = stringPreferencesKey("default_format")
        val DEFAULT_AUDIO_QUALITY = stringPreferencesKey("default_audio_quality")
        val DEFAULT_VIDEO_QUALITY = stringPreferencesKey("default_video_quality")
        val USE_MAIN_DOWNLOADS = booleanPreferencesKey("use_main_downloads_folder")
        val USE_AUTO_PLAYLIST_FOLDER = booleanPreferencesKey("use_auto_playlist_folder")
        val FILE_NAMING_PATTERN = stringPreferencesKey("file_naming_pattern")
        val CONCURRENT_LIMIT = intPreferencesKey("concurrent_download_limit")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val AUTO_CLEAR_TEMP = booleanPreferencesKey("auto_clear_temp_files")
    }

    override val settingsFlow: Flow<AppSettings> = context.umdDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            defaultFormat = prefs[Keys.DEFAULT_FORMAT]?.let { runCatching { OutputFormat.valueOf(it) }.getOrNull() } ?: OutputFormat.MP3,
            defaultAudioQuality = prefs[Keys.DEFAULT_AUDIO_QUALITY]?.let { runCatching { AudioQualityOption.valueOf(it) }.getOrNull() } ?: AudioQualityOption.ORIGINAL,
            defaultVideoQuality = prefs[Keys.DEFAULT_VIDEO_QUALITY]?.let { runCatching { VideoQualityOption.valueOf(it) }.getOrNull() } ?: VideoQualityOption.ORIGINAL,
            useMainDownloadsFolder = prefs[Keys.USE_MAIN_DOWNLOADS] ?: false,
            useAutoPlaylistFolder = prefs[Keys.USE_AUTO_PLAYLIST_FOLDER] ?: true,
            fileNamingPattern = prefs[Keys.FILE_NAMING_PATTERN] ?: "{index} - {title}",
            concurrentDownloadLimit = (prefs[Keys.CONCURRENT_LIMIT] ?: 2).coerceIn(1, 4),
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
            autoClearTempFiles = prefs[Keys.AUTO_CLEAR_TEMP] ?: true
        )
    }

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = settingsFlow.first()
        val updated = transform(current)
        context.umdDataStore.edit { prefs ->
            prefs[Keys.THEME] = updated.themeMode.name
            prefs[Keys.DEFAULT_FORMAT] = updated.defaultFormat.name
            prefs[Keys.DEFAULT_AUDIO_QUALITY] = updated.defaultAudioQuality.name
            prefs[Keys.DEFAULT_VIDEO_QUALITY] = updated.defaultVideoQuality.name
            prefs[Keys.USE_MAIN_DOWNLOADS] = updated.useMainDownloadsFolder
            prefs[Keys.USE_AUTO_PLAYLIST_FOLDER] = updated.useAutoPlaylistFolder
            prefs[Keys.FILE_NAMING_PATTERN] = updated.fileNamingPattern
            prefs[Keys.CONCURRENT_LIMIT] = updated.concurrentDownloadLimit.coerceIn(1, 4)
            prefs[Keys.WIFI_ONLY] = updated.wifiOnly
            prefs[Keys.NOTIFICATIONS] = updated.notificationsEnabled
            prefs[Keys.AUTO_CLEAR_TEMP] = updated.autoClearTempFiles
        }
    }
}
