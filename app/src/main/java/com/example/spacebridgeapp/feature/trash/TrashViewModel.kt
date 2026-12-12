package com.example.spacebridgeapp.feature.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.spacebridgeapp.core.data.auth.AuthRepository
import com.example.spacebridgeapp.core.data.files.FilesRepository
import com.example.spacebridgeapp.core.data.notes.NotesRepository
import com.example.spacebridgeapp.core.model.AppUser
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Instant
import java.time.temporal.ChronoUnit

enum class TrashTab {
    NOTES,
    DRIVE_FILES,
}

data class TrashUiState(
    val selectedTab: TrashTab = TrashTab.NOTES,
    val trashedNotes: List<Note> = emptyList(),
    val trashedFiles: List<DriveFile> = emptyList(),
    val notesCount: Int = 0,
    val filesCount: Int = 0,
    val isLoading: Boolean = true,
    val user: AppUser? = null,
    val actionInProgressId: String? = null,
    val isPurging: Boolean = false,
) {
    val isLoadingNotes: Boolean get() = isLoading
    val isLoadingFiles: Boolean get() = isLoading
}

sealed interface TrashEvent {
    data class ShowSnackbar(
        val message: String,
    ) : TrashEvent
}

class TrashViewModel(
    private val notesRepository: NotesRepository,
    private val filesRepository: FilesRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val selectedTabFlow = MutableStateFlow(TrashTab.NOTES)
    private val actionInProgressIdFlow = MutableStateFlow<String?>(null)
    private val isPurgingFlow = MutableStateFlow(false)

    private val _events = Channel<TrashEvent>(Channel.BUFFERED)
    val events: Flow<TrashEvent> = _events.receiveAsFlow()

    init {
        purgeExpiredTrash(days = 30)
    }

    private data class TrashedItems(
        val notes: List<Note>,
        val files: List<DriveFile>,
    )

    private val trashedItemsFlow: Flow<TrashedItems> =
        combine(
            notesRepository.observeNotes(NoteStatus.TRASHED),
            filesRepository.observeFiles(trashed = true),
        ) { notes, files ->
            TrashedItems(notes, files)
        }

    val uiState: StateFlow<TrashUiState> =
        combine(
            selectedTabFlow,
            trashedItemsFlow,
            authRepository.currentUser,
            actionInProgressIdFlow,
            isPurgingFlow,
        ) { tab, items, user, inProgressId, isPurging ->
            TrashUiState(
                selectedTab = tab,
                trashedNotes = items.notes,
                trashedFiles = items.files,
                notesCount = items.notes.size,
                filesCount = items.files.size,
                isLoading = false,
                user = user,
                actionInProgressId = inProgressId,
                isPurging = isPurging,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = TrashUiState(),
        )

    fun onSelectTab(tab: TrashTab) {
        selectedTabFlow.value = tab
    }

    fun onRestoreNote(
        noteId: String,
        noteTitle: String = "",
    ) {
        runSingleItemAction(noteId) {
            try {
                notesRepository.setStatus(listOf(noteId), NoteStatus.ACTIVE)
                val label = noteTitle.trim().ifBlank { "Catatan" }
                _events.send(TrashEvent.ShowSnackbar("\"$label\" telah dipulihkan"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(TrashEvent.ShowSnackbar("Gagal memulihkan catatan: ${e.localizedMessage ?: "Kesalahan tidak dikenal"}"))
            }
        }
    }

    fun onDeleteNotePermanently(
        noteId: String,
        noteTitle: String = "",
    ) {
        runSingleItemAction(noteId) {
            try {
                notesRepository.deletePermanently(listOf(noteId))
                val label = noteTitle.trim().ifBlank { "Catatan" }
                _events.send(TrashEvent.ShowSnackbar("\"$label\" dihapus permanen"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(
                    TrashEvent.ShowSnackbar("Gagal menghapus catatan permanen: ${e.localizedMessage ?: "Kesalahan tidak dikenal"}"),
                )
            }
        }
    }

    fun onRestoreFile(
        fileId: String,
        fileName: String = "",
    ) {
        runSingleItemAction(fileId) {
            try {
                val result = filesRepository.restore(fileId)
                if (result.isSuccess) {
                    val label = fileName.trim().ifBlank { "Berkas" }
                    _events.send(TrashEvent.ShowSnackbar("\"$label\" telah dipulihkan"))
                } else {
                    _events.send(
                        TrashEvent.ShowSnackbar(
                            "Gagal memulihkan berkas: ${result.exceptionOrNull()?.localizedMessage ?: "Kesalahan tidak dikenal"}",
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(TrashEvent.ShowSnackbar("Gagal memulihkan berkas: ${e.localizedMessage ?: "Kesalahan tidak dikenal"}"))
            }
        }
    }

    fun onDeleteFilePermanently(
        fileId: String,
        fileName: String = "",
    ) {
        runSingleItemAction(fileId) {
            try {
                val result = filesRepository.deletePermanently(fileId)
                if (result.isSuccess) {
                    notesRepository.removeAttachmentEverywhere(fileId)
                    val label = fileName.trim().ifBlank { "Berkas" }
                    _events.send(TrashEvent.ShowSnackbar("\"$label\" dihapus permanen"))
                } else {
                    _events.send(
                        TrashEvent.ShowSnackbar(
                            "Gagal menghapus berkas: ${result.exceptionOrNull()?.localizedMessage ?: "Kesalahan tidak dikenal"}",
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(TrashEvent.ShowSnackbar("Gagal menghapus berkas: ${e.localizedMessage ?: "Kesalahan tidak dikenal"}"))
            }
        }
    }

    fun onEmptyTrash(currentTabOnly: Boolean = false) {
        if (isPurgingFlow.value || actionInProgressIdFlow.value != null) return
        viewModelScope.launch {
            isPurgingFlow.value = true
            try {
                val state = uiState.value
                val purgeNotes = !currentTabOnly || selectedTabFlow.value == TrashTab.NOTES
                val purgeFiles = !currentTabOnly || selectedTabFlow.value == TrashTab.DRIVE_FILES

                if (purgeNotes) {
                    val noteIds = state.trashedNotes.map { it.id }
                    if (noteIds.isNotEmpty()) {
                        notesRepository.deletePermanently(noteIds)
                    }
                }

                val failedFiles = if (purgeFiles) purgeTrashedFiles(state.trashedFiles) else 0

                val message =
                    when {
                        failedFiles > 0 -> "$failedFiles berkas gagal dihapus permanen"
                        currentTabOnly && selectedTabFlow.value == TrashTab.NOTES ->
                            "Semua catatan di Sampah telah dihapus permanen"
                        currentTabOnly -> "Semua berkas di Sampah telah dihapus permanen"
                        else -> "Kotak sampah berhasil dikosongkan"
                    }
                _events.send(TrashEvent.ShowSnackbar(message))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.send(TrashEvent.ShowSnackbar("Gagal mengosongkan sampah: ${e.localizedMessage ?: "Kesalahan tidak dikenal"}"))
            } finally {
                isPurgingFlow.value = false
            }
        }
    }

    private suspend fun purgeTrashedFiles(files: List<DriveFile>): Int {
        if (files.isEmpty()) return 0
        val semaphore = Semaphore(MAX_CONCURRENT_FILE_DELETES)
        return coroutineScope {
            files
                .map { file ->
                    async {
                        semaphore.withPermit {
                            val result = filesRepository.deletePermanently(file.id)
                            if (result.isSuccess) {
                                notesRepository.removeAttachmentEverywhere(file.id)
                                0
                            } else {
                                1
                            }
                        }
                    }
                }.awaitAll()
                .sum()
        }
    }

    fun purgeExpiredTrash(days: Long = 30) {
        viewModelScope.launch {
            try {
                val cutoff = Instant.now().minus(days, ChronoUnit.DAYS)
                notesRepository.purgeTrashOlderThan(cutoff)
                filesRepository.purgeTrashOlderThan(cutoff)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private fun runSingleItemAction(
        itemId: String,
        block: suspend () -> Unit,
    ) {
        if (actionInProgressIdFlow.value != null || isPurgingFlow.value) return
        viewModelScope.launch {
            actionInProgressIdFlow.value = itemId
            try {
                block()
            } finally {
                actionInProgressIdFlow.value = null
            }
        }
    }

    companion object {
        private const val MAX_CONCURRENT_FILE_DELETES = 4

        fun provideFactory(
            notesRepository: NotesRepository,
            filesRepository: FilesRepository,
            authRepository: AuthRepository,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    TrashViewModel(
                        notesRepository = notesRepository,
                        filesRepository = filesRepository,
                        authRepository = authRepository,
                    )
                }
            }
    }
}
