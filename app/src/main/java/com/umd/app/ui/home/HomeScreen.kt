package com.umd.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.umd.app.core.util.Formatters
import com.umd.app.di.AppContainer
import com.umd.app.domain.model.*
import com.umd.app.ui.components.InfoKeyValueRow
import com.umd.app.ui.components.SimpleDropdownSelector
import com.umd.app.ui.components.StatusBadge
import com.umd.app.ui.theme.StatusAmber

@Composable
fun HomeScreen(
    container: AppContainer,
    onGoToDownloads: () -> Unit
) {
    val vm: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(
            analysisRepository = container.mediaAnalysisRepository,
            downloadRepository = container.downloadRepository,
            playlistHistoryRepository = container.playlistHistoryRepository,
            settingsRepository = container.settingsDataStore,
            storageInfoProvider = container.storageInfoProvider
        )
    )
    val state by vm.uiState.collectAsState()
    val history by vm.playlistHistory.collectAsState()
    val clipboard = LocalClipboardManager.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Universal Media Downloader",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tempel URL media langsung, manifest playlist (.m3u/.rss/.json), Wikimedia Commons, atau banyak URL (satu per baris).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = state.urlInput,
                        onValueChange = vm::onUrlChanged,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("URL Media / Playlist") },
                        placeholder = { Text("https://example.com/media.mp4") },
                        minLines = 2,
                        maxLines = 5,
                        shape = RoundedCornerShape(10.dp)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text
                                if (!pasted.isNullOrBlank()) vm.onUrlChanged(pasted)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Paste")
                        }

                        Button(
                            onClick = vm::analyze,
                            enabled = !state.isAnalyzing,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (state.isAnalyzing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Analyze")
                            }
                        }
                    }

                    state.feedbackMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    state.storageWarning?.let { warn ->
                        Text(
                            text = warn,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusAmber
                        )
                    }
                }
            }
        }

        val result = state.analysisResult
        if (result != null && !result.isPlaylist) {
            val info = result.items.firstOrNull()
            if (info != null) {
                item {
                    SingleMediaPreviewCard(
                        info = info,
                        state = state,
                        vm = vm,
                        onDownload = { vm.downloadSingle(onGoToDownloads) }
                    )
                }
            } else {
                item {
                    UnsupportedCard(title = result.title, status = result.status, message = result.message)
                }
            }
        }

        if (result != null && result.isPlaylist) {
            item {
                PlaylistSummaryCard(
                    result = result,
                    state = state,
                    vm = vm,
                    onDownloadSelected = { vm.downloadPlaylist(onlySelected = true, onStarted = onGoToDownloads) },
                    onDownloadAll = { vm.downloadPlaylist(onlySelected = false, onStarted = onGoToDownloads) }
                )
            }

            items(state.playlistSelections, key = { it.index }) { sel ->
                PlaylistItemCard(
                    sel = sel,
                    format = state.selectedFormat,
                    individualMode = state.playlistQualityMode == PlaylistQualityMode.INDIVIDUAL,
                    audioOptions = vm.audioOptionsFor(sel.mediaInfo),
                    videoOptions = vm.videoOptionsFor(sel.mediaInfo),
                    onToggle = { vm.togglePlaylistItem(sel.index) },
                    onAudioQChange = { vm.setItemAudioQuality(sel.index, it) },
                    onVideoQChange = { vm.setItemVideoQuality(sel.index, it) }
                )
            }
        }

        if (history.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Riwayat Playlist",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            items(history.take(5), key = { it.id }) { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${rec.outputFormat.name} • ${rec.successCount}/${rec.totalItems} berhasil • ${Formatters.formatDate(rec.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { vm.reloadFromHistory(rec) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Download Again")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SingleMediaPreviewCard(
    info: MediaInfo,
    state: HomeUiState,
    vm: HomeViewModel,
    onDownload: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = info.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                StatusBadge(info.status)
            }

            if (!info.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = info.thumbnailUrl,
                    contentDescription = info.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            InfoKeyValueRow("Sumber", info.sourceName)
            InfoKeyValueRow("Format Asli", info.originalFormat)
            InfoKeyValueRow("Ukuran Perkiraan", Formatters.formatBytes(info.estimatedSizeBytes ?: 0L))
            InfoKeyValueRow("Durasi", Formatters.formatDuration(info.durationMs ?: 0L))
            InfoKeyValueRow("Resolusi", info.resolutionLabel)
            InfoKeyValueRow("Frame Rate", info.frameRate?.let { "$it FPS" } ?: "Tidak tersedia")
            InfoKeyValueRow("Video Codec", info.videoCodec ?: "Tidak tersedia")
            InfoKeyValueRow("Audio Codec", info.audioCodec ?: "Tidak tersedia")
            InfoKeyValueRow("Kualitas Tertinggi", info.highestQualityLabel)
            InfoKeyValueRow("Resume (HTTP Range)", if (info.supportsRange) "Didukung" else "Tidak")

            info.statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (info.status == AnalysisStatus.SUPPORTED) StatusAmber else MaterialTheme.colorScheme.error
                )
            }

            if (info.status == AnalysisStatus.SUPPORTED) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutputFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = state.selectedFormat == fmt,
                            onClick = { vm.setFormat(fmt) },
                            label = { Text(fmt.displayLabel) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (state.selectedFormat == OutputFormat.MP3) {
                    val audioOpts = vm.audioOptionsFor(info)
                    SimpleDropdownSelector(
                        label = "Kualitas Audio (tanpa upscaling)",
                        selectedText = state.selectedAudioQuality.label,
                        options = audioOpts,
                        optionLabel = { it.label },
                        onSelect = vm::setAudioQuality
                    )
                } else {
                    val vidOpts = vm.videoOptionsFor(info)
                    val fpsOpts = vm.fpsOptionsFor(info)
                    SimpleDropdownSelector(
                        label = "Resolusi Video (tersedia di sumber)",
                        selectedText = state.selectedVideoQuality.label,
                        options = vidOpts,
                        optionLabel = { it.label },
                        onSelect = vm::setVideoQuality
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SimpleDropdownSelector(
                            label = "FPS",
                            selectedText = state.selectedVideoFps.label,
                            options = fpsOpts,
                            optionLabel = { it.label },
                            onSelect = vm::setVideoFps,
                            modifier = Modifier.weight(1f)
                        )
                        SimpleDropdownSelector(
                            label = "Codec",
                            selectedText = state.selectedVideoCodec.label,
                            options = VideoCodecOption.entries,
                            optionLabel = { it.label },
                            onSelect = vm::setVideoCodec,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Button(
                    onClick = onDownload,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Download ${state.selectedFormat.name}")
                }
            }
        }
    }
}

@Composable
private fun UnsupportedCard(title: String, status: AnalysisStatus, message: String?) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StatusBadge(status)
            }
            if (!message.isNullOrBlank()) {
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PlaylistSummaryCard(
    result: PlaylistAnalysisResult,
    state: HomeUiState,
    vm: HomeViewModel,
    onDownloadSelected: () -> Unit,
    onDownloadAll: () -> Unit
) {
    val selectedCount = state.playlistSelections.count { it.isSelected }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    result.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge(result.status)
            }

            Text(
                "Total: ${result.items.size} media • Didukung: ${result.supportedCount} • Gagal/Tidak didukung: ${result.unsupportedOrFailedCount} • Estimasi: ${Formatters.formatBytes(result.totalEstimatedBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            result.message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = StatusAmber)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutputFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = state.selectedFormat == fmt,
                        onClick = { vm.setFormat(fmt) },
                        label = { Text(fmt.displayLabel) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.playlistQualityMode == PlaylistQualityMode.APPLY_TO_ALL,
                    onClick = { vm.setPlaylistQualityMode(PlaylistQualityMode.APPLY_TO_ALL) },
                    label = { Text("Apply to All") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = state.playlistQualityMode == PlaylistQualityMode.INDIVIDUAL,
                    onClick = { vm.setPlaylistQualityMode(PlaylistQualityMode.INDIVIDUAL) },
                    label = { Text("Individual Quality") },
                    modifier = Modifier.weight(1f)
                )
            }

            if (state.playlistQualityMode == PlaylistQualityMode.APPLY_TO_ALL) {
                if (state.selectedFormat == OutputFormat.MP3) {
                    SimpleDropdownSelector(
                        label = "Kualitas Audio untuk Semua",
                        selectedText = state.selectedAudioQuality.label,
                        options = AudioQualityOption.entries,
                        optionLabel = { it.label },
                        onSelect = vm::setAudioQuality
                    )
                } else {
                    SimpleDropdownSelector(
                        label = "Resolusi Video untuk Semua",
                        selectedText = state.selectedVideoQuality.label,
                        options = VideoQualityOption.entries,
                        optionLabel = { it.label },
                        onSelect = vm::setVideoQuality
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Gunakan folder playlist otomatis", style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = state.useAutoPlaylistFolder,
                    onCheckedChange = vm::setUseAutoPlaylistFolder
                )
            }

            if (state.useAutoPlaylistFolder) {
                OutlinedTextField(
                    value = state.customPlaylistFolder,
                    onValueChange = vm::setCustomPlaylistFolder,
                    label = { Text("Nama Folder Playlist") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::selectAllSupported, modifier = Modifier.weight(1f)) {
                    Text("Select All")
                }
                OutlinedButton(onClick = vm::deselectAll, modifier = Modifier.weight(1f)) {
                    Text("Deselect All")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onDownloadSelected,
                    enabled = selectedCount > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Download ($selectedCount)")
                }
                OutlinedButton(
                    onClick = onDownloadAll,
                    enabled = result.supportedCount > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Entire Playlist")
                }
            }
        }
    }
}

@Composable
private fun PlaylistItemCard(
    sel: PlaylistItemSelection,
    format: OutputFormat,
    individualMode: Boolean,
    audioOptions: List<AudioQualityOption>,
    videoOptions: List<VideoQualityOption>,
    onToggle: () -> Unit,
    onAudioQChange: (AudioQualityOption) -> Unit,
    onVideoQChange: (VideoQualityOption) -> Unit
) {
    val info = sel.mediaInfo
    val supported = info.status == AnalysisStatus.SUPPORTED

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = sel.isSelected,
                    enabled = supported,
                    onCheckedChange = { onToggle() }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${String.format("%02d", sel.index)} - ${info.title}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${info.originalFormat} • ${Formatters.formatBytes(info.estimatedSizeBytes ?: 0L)} • ${Formatters.formatDuration(info.durationMs ?: 0L)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(info.status)
            }

            info.statusMessage?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }

            if (individualMode && supported) {
                if (format == OutputFormat.MP3) {
                    SimpleDropdownSelector(
                        label = "Kualitas Item #${sel.index}",
                        selectedText = sel.individualAudioQuality.label,
                        options = audioOptions,
                        optionLabel = { it.label },
                        onSelect = onAudioQChange,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                } else {
                    SimpleDropdownSelector(
                        label = "Resolusi Item #${sel.index}",
                        selectedText = sel.individualVideoQuality.label,
                        options = videoOptions,
                        optionLabel = { it.label },
                        onSelect = onVideoQChange,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    }
}
