package com.umd.app.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.umd.app.core.util.Formatters
import com.umd.app.di.AppContainer
import com.umd.app.domain.model.AudioQualityOption
import com.umd.app.domain.model.OutputFormat
import com.umd.app.domain.model.ThemeMode
import com.umd.app.domain.model.VideoQualityOption
import com.umd.app.ui.components.InfoKeyValueRow
import com.umd.app.ui.components.SimpleDropdownSelector
import com.umd.app.ui.theme.StatusAmber

@Composable
fun SettingsScreen(container: AppContainer) {
    val vm: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(container.settingsDataStore, container.storageInfoProvider)
    )
    val settings by vm.settings.collectAsState()
    val storage by vm.storageStatus.collectAsState()
    val cacheMsg by vm.cacheMessage.collectAsState()

    LaunchedEffect(Unit) { vm.refreshStorage() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            SettingsCard(title = "Tampilan & Default") {
                SimpleDropdownSelector(
                    label = "Tema Aplikasi",
                    selectedText = settings.themeMode.label,
                    options = ThemeMode.entries,
                    optionLabel = { it.label },
                    onSelect = vm::updateTheme
                )
                SimpleDropdownSelector(
                    label = "Default Format Unduhan",
                    selectedText = settings.defaultFormat.displayLabel,
                    options = OutputFormat.entries,
                    optionLabel = { it.displayLabel },
                    onSelect = vm::updateDefaultFormat
                )
                SimpleDropdownSelector(
                    label = "Default Kualitas Audio",
                    selectedText = settings.defaultAudioQuality.label,
                    options = AudioQualityOption.entries,
                    optionLabel = { it.label },
                    onSelect = vm::updateDefaultAudioQuality
                )
                SimpleDropdownSelector(
                    label = "Default Kualitas Video",
                    selectedText = settings.defaultVideoQuality.label,
                    options = VideoQualityOption.entries,
                    optionLabel = { it.label },
                    onSelect = vm::updateDefaultVideoQuality
                )
            }
        }

        item {
            SettingsCard(title = "Unduhan & Antrean") {
                SwitchRow(
                    title = "Simpan Semua di Folder Downloads Utama",
                    subtitle = if (settings.useMainDownloadsFolder) "Downloads/UniversalMediaDownloader/" else "Music/ & Movies/ otomatis via MediaStore",
                    checked = settings.useMainDownloadsFolder,
                    onCheckedChange = vm::updateDownloadLocation
                )
                SimpleDropdownSelector(
                    label = "Batas Unduhan Bersamaan (Concurrent)",
                    selectedText = "${settings.concurrentDownloadLimit} file sekaligus",
                    options = listOf(1, 2, 3, 4),
                    optionLabel = { "$it file sekaligus" },
                    onSelect = vm::updateConcurrentLimit
                )
                SimpleDropdownSelector(
                    label = "Pola Penamaan File Playlist",
                    selectedText = settings.fileNamingPattern,
                    options = listOf("{index} - {title}", "{title}", "{index}_{title}"),
                    optionLabel = { it },
                    onSelect = vm::updateNamingPattern
                )
                SwitchRow(
                    title = "Wi-Fi Only",
                    subtitle = "Hanya jalankan unduhan melalui Wi-Fi/Ethernet",
                    checked = settings.wifiOnly,
                    onCheckedChange = vm::updateWifiOnly
                )
                SwitchRow(
                    title = "Notifikasi",
                    subtitle = "Tampilkan progres & notifikasi selesai",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = vm::updateNotifications
                )
                SwitchRow(
                    title = "Hapus File Sementara Otomatis",
                    subtitle = "Bersihkan file .part setelah selesai",
                    checked = settings.autoClearTempFiles,
                    onCheckedChange = vm::updateAutoClearTemp
                )
            }
        }

        item {
            SettingsCard(title = "Penyimpanan") {
                val usedFraction = if (storage.totalBytes > 0L) {
                    (storage.usedBytes.toFloat() / storage.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                LinearProgressIndicator(progress = { usedFraction }, modifier = Modifier.fillMaxWidth())
                InfoKeyValueRow("Tersedia", Formatters.formatBytes(storage.availableBytes))
                InfoKeyValueRow("Total", Formatters.formatBytes(storage.totalBytes))
                InfoKeyValueRow("File Sementara (.part)", Formatters.formatBytes(storage.tempCacheBytes))
                OutlinedButton(onClick = vm::clearTempCache, modifier = Modifier.fillMaxWidth()) {
                    Text("Bersihkan Cache Sementara")
                }
                cacheMsg?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        item {
            SettingsCard(title = "Status Engine & Sumber Media") {
                InfoKeyValueRow("Media Engine", container.mediaProcessor.engineName)
                Text(
                    container.ffmpegEngine.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (container.ffmpegEngine.isAvailable) MaterialTheme.colorScheme.onSurfaceVariant else StatusAmber
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                Text("Source Providers Terdaftar:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                container.sourceProviderRegistry.listProviders().forEach { p ->
                    Text(
                        "• ${p.displayName} (playlist: ${if (p.supportsPlaylists) "ya" else "tidak"})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
