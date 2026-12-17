package com.umd.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.umd.app.domain.model.LibraryCategory
import com.umd.app.domain.model.LibraryItem
import com.umd.app.domain.model.LibrarySort
import com.umd.app.domain.repository.LibraryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
    val category: LibraryCategory = LibraryCategory.ALL,
    val sort: LibrarySort = LibrarySort.DATE_DESC,
    val searchQuery: String = "",
    val items: List<LibraryItem> = emptyList(),
    val isLoading: Boolean = false,
    val activePlayerItem: LibraryItem? = null,
    val renameTarget: LibraryItem? = null,
    val feedbackMessage: String? = null
)

class LibraryViewModel(
    private val libraryRepository: LibraryRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun setCategory(category: LibraryCategory) {
        _uiState.update { it.copy(category = category) }
        refresh()
    }

    fun setSort(sort: LibrarySort) {
        _uiState.update { it.copy(sort = sort) }
        refresh()
    }

    fun setQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        refresh()
    }

    fun refresh() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val loaded = libraryRepository.loadFiles(state.category, state.searchQuery, state.sort)
            _uiState.update { it.copy(items = loaded, isLoading = false) }
        }
    }

    fun openPlayer(item: LibraryItem) = _uiState.update { it.copy(activePlayerItem = item) }
    fun closePlayer() = _uiState.update { it.copy(activePlayerItem = null) }
    fun openRename(item: LibraryItem) = _uiState.update { it.copy(renameTarget = item) }
    fun closeRename() = _uiState.update { it.copy(renameTarget = null) }

    fun confirmRename(item: LibraryItem, newName: String) {
        viewModelScope.launch {
            val ok = libraryRepository.renameItem(item.contentUri, newName)
            _uiState.update {
                it.copy(
                    renameTarget = null,
                    feedbackMessage = if (ok) "Nama file diperbarui." else "Gagal mengubah nama (cek izin MediaStore)."
                )
            }
            refresh()
        }
    }

    fun deleteItem(item: LibraryItem) {
        viewModelScope.launch {
            val ok = libraryRepository.deleteItem(item.contentUri)
            _uiState.update {
                it.copy(feedbackMessage = if (ok) "File dihapus." else "Gagal menghapus file.")
            }
            refresh()
        }
    }

    class Factory(private val repo: LibraryRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LibraryViewModel(repo) as T
    }
}
