package com.umd.app.ui.library

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.umd.app.core.util.Formatters
import com.umd.app.di.AppContainer
import com.umd.app.domain.model.LibraryCategory
import com.umd.app.domain.model.LibraryItem
import com.umd.app.domain.model.LibrarySort
import com.umd.app.ui.components.SimpleDropdownSelector
import com.umd.app.ui.theme.StatusRed

@Composable
fun LibraryScreen(container: AppContainer) {
    val vm: LibraryViewModel = viewModel(
        factory = LibraryViewModel.Factory(container.libraryRepository)
    )
    val state by vm.uiState.collectAsState()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Library",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = vm::refresh) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Library")
            }
        }

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = vm::setQuery,
            label = { Text("Cari file...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LibraryCategory.entries) { cat ->
                FilterChip(
                    selected = state.category == cat,
                    onClick = { vm.setCategory(cat) },
                    label = { Text(cat.label) }
                )
            }
        }

        SimpleDropdownSelector(
            label = "Urutkan",
            selectedText = state.sort.label,
            options = LibrarySort.entries,
            optionLabel = { it.label },
            onSelect = vm::setSort
        )

        state.feedbackMessage?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.items.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Belum ada file di kategori ini dalam folder UniversalMediaDownloader.",
                    modifier = Modifier.padding(20.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(state.items, key = { it.contentUri }) { item ->
                    LibraryItemCard(
                        item = item,
                        onPlay = { vm.openPlayer(item) },
                        onShare = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = item.mimeType
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(item.contentUri))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Bagikan File"))
                            }
                        },
                        onRename = { vm.openRename(item) },
                        onDelete = { vm.deleteItem(item) },
                        onOpenFolder = {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                data = Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload%2FUniversalMediaDownloader")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }.onFailure {
                                val fallback = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(item.contentUri))
                                }
                                runCatching { context.startActivity(fallback) }
                            }
                        }
                    )
                }
            }
        }
    }

    state.activePlayerItem?.let { item ->
        MediaPlayerDialog(
            title = item.displayName,
            contentUri = item.contentUri,
            onDismiss = vm::closePlayer
        )
    }

    state.renameTarget?.let { target ->
        var text by remember(target) { mutableStateOf(target.displayName) }
        AlertDialog(
            onDismissRequest = vm::closeRename,
            title = { Text("Ubah Nama File") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmRename(target, text) }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = vm::closeRename) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun LibraryItemCard(
    item: LibraryItem,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onOpenFolder: () -> Unit
) {
    val qualityInfo = item.resolution ?: item.bitrateKbps?.let { "~$it kbps" } ?: item.mimeType

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                item.displayName,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${Formatters.formatBytes(item.sizeBytes)} • $qualityInfo • ${Formatters.formatDuration(item.durationMs ?: 0L)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                Formatters.formatDate(item.dateModifiedSec * 1000L),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onPlay) { Icon(Icons.Default.PlayArrow, contentDescription = "Play") }
                IconButton(onClick = onShare) { Icon(Icons.Default.Share, contentDescription = "Share") }
                IconButton(onClick = onRename) { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename") }
                IconButton(onClick = onOpenFolder) { Icon(Icons.Default.FolderOpen, contentDescription = "Open Folder") }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete", tint = StatusRed) }
            }
        }
    }
}
