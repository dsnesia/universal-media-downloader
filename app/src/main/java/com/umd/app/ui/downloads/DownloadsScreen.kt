package com.umd.app.ui.downloads

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.umd.app.core.util.Formatters
import com.umd.app.di.AppContainer
import com.umd.app.domain.model.BatchSummary
import com.umd.app.domain.model.DownloadStatus
import com.umd.app.domain.model.DownloadTask
import com.umd.app.ui.components.StatusChip
import com.umd.app.ui.theme.BlueAccent
import com.umd.app.ui.theme.StatusAmber
import com.umd.app.ui.theme.StatusGreen
import com.umd.app.ui.theme.StatusRed

@Composable
fun DownloadsScreen(container: AppContainer) {
    val vm: DownloadsViewModel = viewModel(
        factory = DownloadsViewModel.Factory(container.downloadRepository)
    )
    val tasks by vm.tasks.collectAsState()
    val batches by vm.batches.collectAsState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Download Manager",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (tasks.isEmpty() && batches.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "Belum ada antrean unduhan. Analisis URL di tab Home untuk memulai.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        }

        if (batches.isNotEmpty()) {
            item {
                Text("Playlist / Batch Aktif", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(batches, key = { it.batchId }) { batch ->
                BatchCard(
                    batch = batch,
                    onPause = { vm.pauseBatch(batch.batchId) },
                    onResume = { vm.resumeBatch(batch.batchId) },
                    onCancel = { vm.cancelBatch(batch.batchId) },
                    onRetryFailed = { vm.retryFailedInBatch(batch.batchId) }
                )
            }
        }

        if (tasks.isNotEmpty()) {
            item {
                Text("Daftar Item Unduhan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(tasks, key = { it.id }) { task ->
                DownloadTaskCard(
                    task = task,
                    onPause = { vm.pauseTask(task.id) },
                    onResume = { vm.resumeTask(task.id) },
                    onCancel = { vm.cancelTask(task.id) },
                    onRetry = { vm.retryTask(task.id) },
                    onSkip = { vm.skipTask(task.id) }
                )
            }
        }
    }
}

@Composable
private fun BatchCard(
    batch: BatchSummary,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetryFailed: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(batch.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(
                progress = { batch.overallProgress },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "${batch.completedItems}/${batch.totalItems} selesai • ${batch.failedItems} gagal • ${Formatters.formatSpeed(batch.aggregateSpeedBytesPerSec)} • ETA ${Formatters.formatEta(batch.etaSeconds)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onPause) { Text("Pause") }
                TextButton(onClick = onResume) { Text("Resume") }
                if (batch.failedItems > 0) {
                    TextButton(onClick = onRetryFailed) { Text("Retry Gagal") }
                }
                TextButton(onClick = onCancel) { Text("Cancel All", color = StatusRed) }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onSkip: () -> Unit
) {
    val badgeColor = when (task.status) {
        DownloadStatus.COMPLETED -> StatusGreen
        DownloadStatus.RUNNING, DownloadStatus.QUEUED -> BlueAccent
        DownloadStatus.PAUSED, DownloadStatus.SKIPPED -> StatusAmber
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> StatusRed
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    task.fileName,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                StatusChip(task.status.name, badgeColor)
            }

            Text(
                "${task.outputFormat.name} • ${task.effectiveQualityLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.PAUSED) {
                if (task.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { task.progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (task.status == DownloadStatus.RUNNING) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Text(
                    "${Formatters.formatBytes(task.bytesDownloaded)} / ${Formatters.formatBytes(task.totalBytes)} • ${Formatters.formatSpeed(task.speedBytesPerSec)} • ETA ${Formatters.formatEta(task.etaSeconds)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            task.fallbackNotice?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = StatusAmber)
            }

            task.errorMessage?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.status == DownloadStatus.COMPLETED) StatusAmber else StatusRed
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                when (task.status) {
                    DownloadStatus.RUNNING, DownloadStatus.QUEUED -> {
                        IconButton(onClick = onPause) { Icon(Icons.Default.Pause, contentDescription = "Pause") }
                        if (task.batchId != null) {
                            IconButton(onClick = onSkip) { Icon(Icons.Default.SkipNext, contentDescription = "Skip") }
                        }
                        IconButton(onClick = onCancel) { Icon(Icons.Default.Cancel, contentDescription = "Cancel", tint = StatusRed) }
                    }
                    DownloadStatus.PAUSED -> {
                        IconButton(onClick = onResume) { Icon(Icons.Default.PlayArrow, contentDescription = "Resume") }
                        IconButton(onClick = onCancel) { Icon(Icons.Default.Cancel, contentDescription = "Cancel", tint = StatusRed) }
                    }
                    DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                        IconButton(onClick = onRetry) { Icon(Icons.Default.Refresh, contentDescription = "Retry") }
                    }
                    else -> Unit
                }
            }
        }
    }
}
