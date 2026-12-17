package com.umd.app.domain.model

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultFormat: OutputFormat = OutputFormat.MP3,
    val defaultAudioQuality: AudioQualityOption = AudioQualityOption.ORIGINAL,
    val defaultVideoQuality: VideoQualityOption = VideoQualityOption.ORIGINAL,
    val useMainDownloadsFolder: Boolean = false,
    val useAutoPlaylistFolder: Boolean = true,
    val fileNamingPattern: String = "{index} - {title}",
    val concurrentDownloadLimit: Int = 2,
    val wifiOnly: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val autoClearTempFiles: Boolean = true
)
