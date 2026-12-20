package com.example.spacebridgeapp.feature.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.spacebridgeapp.core.data.network.NetworkObserver
import com.example.spacebridgeapp.core.data.prefs.PreferencesRepository
import com.example.spacebridgeapp.core.data.vault.VaultRepository
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteType
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HiddenNoteFilter(
    val displayName: String,
) {
    ALL("Semua"),
    TEXT("Catatan Teks"),
    CHECKLIST("Checklist"),
}

data class HiddenNotesUiState(
    val pinnedNotes: List<Note> = emptyList(),
    val otherNotes: List<Note> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: HiddenNoteFilter = HiddenNoteFilter.ALL,
    val isGridLayout: Boolean = true,
    val isLoading: Boolean = true,
    val isOnline: Boolean = true,
    val totalHiddenNotes: Int = 0,
)

sealed interface HiddenNotesEvent {
    data class ShowSnackbar(
        val message: String,
    ) : HiddenNotesEvent

    data object Locked : HiddenNotesEvent
}

class HiddenNotesViewModel(
    private val vaultRepository: VaultRepository,
    private val networkObserver: NetworkObserver,
    private val preferencesRepository: PreferencesRepository? = null,
) : ViewModel() {
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedFilterFlow = MutableStateFlow(HiddenNoteFilter.ALL)
    private val fallbackGridLayoutFlow = MutableStateFlow(true)
    private val gridLayoutFlow: Flow<Boolean> = preferencesRepository?.isGridLayout ?: fallbackGridLayoutFlow

    private val _events = Channel<HiddenNotesEvent>(Channel.BUFFERED)
    val events: Flow<HiddenNotesEvent> = _events.receiveAsFlow()

    val isUnlocked: StateFlow<Boolean> = vaultRepository.isUnlocked

    val uiState: StateFlow<HiddenNotesUiState> =
        combine(
            vaultRepository.observeHiddenNotes(),
            searchQueryFlow,
            selectedFilterFlow,
            gridLayoutFlow,
            networkObserver.isConnected,
        ) { rawNotes, query, filter, isGrid, isOnline ->
            val filteredByType =
                when (filter) {
                    HiddenNoteFilter.ALL -> rawNotes
                    HiddenNoteFilter.TEXT -> rawNotes.filter { it.type == NoteType.TEXT }
                    HiddenNoteFilter.CHECKLIST -> rawNotes.filter { it.type == NoteType.CHECKLIST }
                }

            val trimmed = query.trim()
            val filtered =
                if (trimmed.isEmpty()) {
                    filteredByType
                } else {
                    filteredByType.filter { note ->
                        note.title.contains(trimmed, ignoreCase = true) ||
                            note.body.contains(trimmed, ignoreCase = true) ||
                            note.items.any { it.text.contains(trimmed, ignoreCase = true) }
                    }
                }

            HiddenNotesUiState(
                pinnedNotes = filtered.filter { it.pinned },
                otherNotes = filtered.filter { !it.pinned },
                searchQuery = query,
                selectedFilter = filter,
                isGridLayout = isGrid,
                isLoading = false,
                isOnline = isOnline,
                totalHiddenNotes = rawNotes.size,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = HiddenNotesUiState(),
        )

    fun onSearchQueryChange(query: String) {
        searchQueryFlow.value = query
    }

    fun onFilterSelected(filter: HiddenNoteFilter) {
        selectedFilterFlow.value = filter
    }

    fun onToggleLayout() {
        val nextValue = !uiState.value.isGridLayout
        if (preferencesRepository != null) {
            viewModelScope.launch {
                preferencesRepository.setGridLayout(nextValue)
            }
        } else {
            fallbackGridLayoutFlow.value = nextValue
        }
    }

    fun onTogglePin(note: Note) {
        viewModelScope.launch {
            vaultRepository.setHiddenNotePinned(note = note, pinned = !note.pinned)
        }
    }

    fun onUnhideNote(note: Note) {
        viewModelScope.launch {
            val result = vaultRepository.unhideNoteToMain(note)
            if (result.isSuccess) {
                _events.send(HiddenNotesEvent.ShowSnackbar("Catatan dipindahkan kembali ke daftar utama."))
            } else {
                _events.send(HiddenNotesEvent.ShowSnackbar("Gagal memindahkan catatan."))
            }
        }
    }

    fun onDeleteNotePermanently(noteId: String) {
        viewModelScope.launch {
            val result = vaultRepository.deleteHiddenNotePermanently(noteId)
            if (result.isSuccess) {
                _events.send(HiddenNotesEvent.ShowSnackbar("Catatan dihapus secara permanen."))
            } else {
                _events.send(HiddenNotesEvent.ShowSnackbar("Gagal menghapus catatan."))
            }
        }
    }

    fun onNoteActionNotice(message: String) {
        viewModelScope.launch {
            _events.send(HiddenNotesEvent.ShowSnackbar(message))
        }
    }

    fun onLockAndExit() {
        vaultRepository.lockVault()
        viewModelScope.launch {
            _events.send(HiddenNotesEvent.Locked)
        }
    }

    companion object {
        fun provideFactory(
            vaultRepository: VaultRepository,
            networkObserver: NetworkObserver,
            preferencesRepository: PreferencesRepository? = null,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    HiddenNotesViewModel(
                        vaultRepository = vaultRepository,
                        networkObserver = networkObserver,
                        preferencesRepository = preferencesRepository,
                    )
                }
            }
    }
}
