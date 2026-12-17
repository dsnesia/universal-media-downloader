package com.umd.app.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.umd.app.domain.model.BatchSummary
import com.umd.app.domain.model.DownloadTask
import com.umd.app.domain.repository.DownloadRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DownloadsViewModel(
    private val downloadRepository: DownloadRepository
) : ViewModel() {

    val tasks: StateFlow<List<DownloadTask>> = downloadRepository.observeAllTasks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val batches: StateFlow<List<BatchSummary>> = downloadRepository.observeBatches()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun pauseTask(id: String) = viewModelScope.launch { downloadRepository.pauseTask(id) }
    fun resumeTask(id: String) = viewModelScope.launch { downloadRepository.resumeTask(id) }
    fun cancelTask(id: String) = viewModelScope.launch { downloadRepository.cancelTask(id) }
    fun retryTask(id: String) = viewModelScope.launch { downloadRepository.retryTask(id) }
    fun skipTask(id: String) = viewModelScope.launch { downloadRepository.skipTask(id) }

    fun pauseBatch(batchId: String) = viewModelScope.launch { downloadRepository.pauseBatch(batchId) }
    fun resumeBatch(batchId: String) = viewModelScope.launch { downloadRepository.resumeBatch(batchId) }
    fun cancelBatch(batchId: String) = viewModelScope.launch { downloadRepository.cancelBatch(batchId) }
    fun retryFailedInBatch(batchId: String) = viewModelScope.launch { downloadRepository.retryFailedInBatch(batchId) }

    class Factory(private val repo: DownloadRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = DownloadsViewModel(repo) as T
    }
}
