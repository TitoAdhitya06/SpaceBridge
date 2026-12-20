package com.example.spacebridgeapp.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.spacebridgeapp.core.data.network.NetworkObserver
import com.example.spacebridgeapp.core.data.notes.NoteChanges
import com.example.spacebridgeapp.core.data.notes.NotesRepository
import com.example.spacebridgeapp.core.data.vault.VaultRepository
import com.example.spacebridgeapp.core.model.ChecklistItem
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteStatus
import com.example.spacebridgeapp.core.model.NoteType
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

enum class EditorSaveStatus {
    SAVING,
    SAVED_CLOUD,
    SAVED_LOCAL,
}

data class EditorUiState(
    val noteId: String,
    val type: NoteType = NoteType.TEXT,
    val title: String = "",
    val body: String = "",
    val items: List<ChecklistItem> = emptyList(),
    val pinned: Boolean = false,
    val labelIds: List<String> = emptyList(),
    val attachmentIds: List<String> = emptyList(),
    val saveStatus: EditorSaveStatus = EditorSaveStatus.SAVED_CLOUD,
    val isNewNote: Boolean = false,
    val hasCreatedDocumentInFirestore: Boolean = false,
    val updatedAt: Instant? = null,
    val isOnline: Boolean = true,
    val isLoaded: Boolean = false,
    val isHidden: Boolean = false,
    val focusedItemId: String? = null,
) {
    val wordCount: Int
        get() = if (body.isBlank()) 0 else body.trim().split("\\s+".toRegex()).size

    val charCount: Int
        get() = body.length

    val isBlank: Boolean
        get() = title.isBlank() && body.isBlank() && items.all { it.text.isBlank() }
}

sealed interface EditorEvent {
    data class NoteTrashed(
        val noteId: String,
    ) : EditorEvent

    data object NoteDeletedPermanently : EditorEvent

    data object NoteUnhidden : EditorEvent

    data class RequestHideNote(
        val noteId: String,
    ) : EditorEvent
}

class EditorViewModel(
    private val notesRepository: NotesRepository,
    private val networkObserver: NetworkObserver,
    initialNoteId: String?,
    initialTypeStr: String?,
    private val isHidden: Boolean = false,
    private val vaultRepository: VaultRepository? = null,
) : ViewModel() {
    private val isNew = initialNoteId == null
    private val effectiveNoteId =
        initialNoteId ?: if (isHidden) {
            vaultRepository?.newHiddenNoteId() ?: notesRepository.newId()
        } else {
            notesRepository.newId()
        }
    private val resolvedInitialType =
        if (initialTypeStr.equals("checklist", ignoreCase = true)) {
            NoteType.CHECKLIST
        } else {
            NoteType.TEXT
        }

    private val _uiState =
        MutableStateFlow(
            EditorUiState(
                noteId = effectiveNoteId,
                type = resolvedInitialType,
                isNewNote = isNew,
                hasCreatedDocumentInFirestore = !isNew,
                isLoaded = isNew,
                isHidden = isHidden,
                items =
                    if (isNew && resolvedInitialType == NoteType.CHECKLIST) {
                        listOf(ChecklistItem(id = UUID.randomUUID().toString(), text = ""))
                    } else {
                        emptyList()
                    },
            ),
        )
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _events = Channel<EditorEvent>(Channel.BUFFERED)
    val events: Flow<EditorEvent> = _events.receiveAsFlow()

    private var autosaveJob: Job? = null

    @Volatile
    private var hasPendingChanges = false

    @Volatile
    private var isTrashed = false

    init {
        viewModelScope.launch {
            networkObserver.isConnected.collect { connected ->
                _uiState.update { current ->
                    current.copy(
                        isOnline = connected,
                        saveStatus =
                            if (current.saveStatus != EditorSaveStatus.SAVING) {
                                if (connected) EditorSaveStatus.SAVED_CLOUD else EditorSaveStatus.SAVED_LOCAL
                            } else {
                                current.saveStatus
                            },
                    )
                }
            }
        }

        if (!isNew) {
            viewModelScope.launch {
                val noteFlow =
                    if (isHidden) {
                        vaultRepository?.observeHiddenNote(effectiveNoteId)
                    } else {
                        notesRepository.observeNote(effectiveNoteId)
                    }
                noteFlow?.collect { note ->
                    if (note != null) {
                        _uiState.update { current ->
                            if (!current.isLoaded) {
                                current.copy(
                                    type = note.type,
                                    title = note.title,
                                    body = note.body,
                                    items = note.items,
                                    pinned = note.pinned,
                                    labelIds = note.labelIds,
                                    attachmentIds = note.attachmentIds,
                                    updatedAt = note.updatedAt,
                                    isLoaded = true,
                                    saveStatus =
                                        if (note.hasPendingWrites) {
                                            EditorSaveStatus.SAVED_LOCAL
                                        } else {
                                            EditorSaveStatus.SAVED_CLOUD
                                        },
                                )
                            } else {
                                current.copy(
                                    updatedAt = note.updatedAt ?: current.updatedAt,
                                    attachmentIds = note.attachmentIds,
                                    labelIds = if (hasPendingChanges) current.labelIds else note.labelIds,
                                    pinned = if (hasPendingChanges) current.pinned else note.pinned,
                                    saveStatus =
                                        when {
                                            hasPendingChanges -> EditorSaveStatus.SAVING
                                            note.hasPendingWrites -> EditorSaveStatus.SAVED_LOCAL
                                            else -> EditorSaveStatus.SAVED_CLOUD
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun onTitleChange(newTitle: String) {
        _uiState.update { it.copy(title = newTitle) }
        scheduleAutosave()
    }

    fun onBodyChange(newBody: String) {
        _uiState.update { it.copy(body = newBody) }
        scheduleAutosave()
    }

    fun onTogglePin() {
        _uiState.update { it.copy(pinned = !it.pinned) }
        scheduleAutosave()
    }

    fun onConvertType() {
        _uiState.update { current ->
            if (current.type == NoteType.TEXT) {
                val lines =
                    current.body
                        .lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                val newItems =
                    if (lines.isEmpty()) {
                        listOf(ChecklistItem(id = UUID.randomUUID().toString(), text = ""))
                    } else {
                        lines.map { ChecklistItem(id = UUID.randomUUID().toString(), text = it) }
                    }
                current.copy(
                    type = NoteType.CHECKLIST,
                    body = "",
                    items = newItems,
                )
            } else {
                val newBody = current.items.joinToString("\n") { it.text }
                current.copy(
                    type = NoteType.TEXT,
                    body = newBody,
                    items = emptyList(),
                )
            }
        }
        scheduleAutosave()
    }

    fun onItemTextChange(
        itemId: String,
        newText: String,
    ) {
        _uiState.update { current ->
            current.copy(
                items =
                    current.items.map { item ->
                        if (item.id == itemId) item.copy(text = newText) else item
                    },
            )
        }
        scheduleAutosave()
    }

    fun onToggleItem(itemId: String) {
        _uiState.update { current ->
            current.copy(
                items =
                    current.items.map { item ->
                        if (item.id == itemId) item.copy(checked = !item.checked) else item
                    },
            )
        }
        scheduleAutosave()
    }

    fun onDeleteItem(itemId: String) {
        _uiState.update { current ->
            val activeItems = current.items.filter { !it.checked }
            val itemIndex = activeItems.indexOfFirst { it.id == itemId }
            val nextFocusId =
                if (current.focusedItemId == itemId) {
                    when {
                        itemIndex > 0 -> activeItems[itemIndex - 1].id
                        activeItems.size > 1 -> activeItems[1].id
                        else -> null
                    }
                } else {
                    current.focusedItemId
                }

            current.copy(
                items = current.items.filter { it.id != itemId },
                focusedItemId = nextFocusId,
            )
        }
        scheduleAutosave()
    }

    fun onAddItem(
        text: String = "",
        afterIndex: Int? = null,
        afterItemId: String? = null,
    ) {
        val newItem = ChecklistItem(id = UUID.randomUUID().toString(), text = text)
        _uiState.update { current ->
            val mutable = current.items.toMutableList()
            val targetId =
                afterItemId ?: afterIndex?.let { index ->
                    mutable.filter { !it.checked }.getOrNull(index)?.id
                }
            val realIndex = targetId?.let { id -> mutable.indexOfFirst { it.id == id } } ?: -1
            if (realIndex >= 0) {
                mutable.add(realIndex + 1, newItem)
            } else {
                mutable.add(newItem)
            }
            current.copy(
                items = mutable,
                focusedItemId = newItem.id,
            )
        }
        scheduleAutosave()
    }

    fun onAddLabel(labelId: String) {
        val trimmed = labelId.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { current ->
            if (trimmed !in current.labelIds) {
                current.copy(labelIds = current.labelIds + trimmed)
            } else {
                current
            }
        }
        scheduleAutosave()
    }

    fun onRemoveLabel(labelId: String) {
        _uiState.update { current ->
            current.copy(labelIds = current.labelIds.filter { it != labelId })
        }
        scheduleAutosave()
    }

    fun onMoveToTrash() {
        autosaveJob?.cancel()
        hasPendingChanges = false
        isTrashed = true
        val currentState = _uiState.value
        val noteId = currentState.noteId
        if (isHidden) {
            if (currentState.hasCreatedDocumentInFirestore || !currentState.isNewNote) {
                viewModelScope.launch {
                    vaultRepository?.deleteHiddenNotePermanently(noteId)
                }
            }
            viewModelScope.launch {
                _events.send(EditorEvent.NoteDeletedPermanently)
            }
            return
        }
        if (currentState.hasCreatedDocumentInFirestore || !currentState.isNewNote) {
            notesRepository.setStatus(listOf(noteId), NoteStatus.TRASHED)
        }
        viewModelScope.launch {
            _events.send(EditorEvent.NoteTrashed(noteId))
        }
    }

    fun onRequestHideNote() {
        if (isHidden) return
        val currentState = _uiState.value
        if (currentState.isBlank) return
        autosaveJob?.cancel()
        if (hasPendingChanges || (currentState.isNewNote && !currentState.hasCreatedDocumentInFirestore)) {
            saveChanges()
        }
        viewModelScope.launch {
            _events.send(EditorEvent.RequestHideNote(currentState.noteId))
        }
    }

    fun onUnhideNote() {
        if (!isHidden) return
        autosaveJob?.cancel()
        hasPendingChanges = false
        isTrashed = true
        val currentState = _uiState.value
        val note =
            Note(
                id = currentState.noteId,
                type = currentState.type,
                title = currentState.title,
                body = if (currentState.type == NoteType.TEXT) currentState.body else "",
                items = if (currentState.type == NoteType.CHECKLIST) currentState.items else emptyList(),
                pinned = currentState.pinned,
                labelIds = emptyList(),
                attachmentIds = emptyList(),
                status = NoteStatus.ACTIVE,
            )
        viewModelScope.launch {
            if (currentState.hasCreatedDocumentInFirestore || !currentState.isNewNote) {
                vaultRepository?.unhideNoteToMain(note)
            } else if (!currentState.isBlank) {
                notesRepository.create(note)
            }
            _events.send(EditorEvent.NoteUnhidden)
        }
    }

    /**
     * Dipanggil saat lifecycle ON_PAUSE: simpan perubahan tertunda tanpa menghapus catatan yang sedang dibuka.
     */
    fun flushPendingChanges() {
        autosaveJob?.cancel()
        if (isTrashed) return
        val currentState = _uiState.value
        if (!currentState.isBlank && hasPendingChanges) {
            saveChanges()
        }
    }

    /**
     * Dipanggil saat keluar eksplisit dari editor atau saat ViewModel dibersihkan.
     */
    fun flushAndCleanup() {
        autosaveJob?.cancel()
        if (isTrashed) return
        val currentState = _uiState.value
        if (currentState.isBlank) {
            if (currentState.hasCreatedDocumentInFirestore || !currentState.isNewNote) {
                if (isHidden) {
                    viewModelScope.launch {
                        vaultRepository?.deleteHiddenNotePermanently(currentState.noteId)
                    }
                } else {
                    notesRepository.deletePermanently(listOf(currentState.noteId))
                }
                _uiState.update { it.copy(hasCreatedDocumentInFirestore = false) }
            }
            hasPendingChanges = false
        } else if (hasPendingChanges) {
            saveChanges()
        }
    }

    private fun scheduleAutosave() {
        hasPendingChanges = true
        _uiState.update { it.copy(saveStatus = EditorSaveStatus.SAVING) }
        autosaveJob?.cancel()
        autosaveJob =
            viewModelScope.launch {
                delay(800)
                saveChanges()
            }
    }

    private fun saveChanges() {
        val currentState = _uiState.value
        if (isHidden) {
            val isNewDoc = currentState.isNewNote && !currentState.hasCreatedDocumentInFirestore
            if (isNewDoc && currentState.isBlank) {
                hasPendingChanges = false
                return
            }
            val noteToSave =
                Note(
                    id = currentState.noteId,
                    type = currentState.type,
                    title = currentState.title,
                    body = if (currentState.type == NoteType.TEXT) currentState.body else "",
                    items = if (currentState.type == NoteType.CHECKLIST) currentState.items else emptyList(),
                    pinned = currentState.pinned,
                    labelIds = emptyList(),
                    attachmentIds = emptyList(),
                    status = NoteStatus.ACTIVE,
                )
            hasPendingChanges = false
            if (isNewDoc) {
                _uiState.update { it.copy(hasCreatedDocumentInFirestore = true) }
            }
            viewModelScope.launch {
                val result = vaultRepository?.saveHiddenNote(note = noteToSave, isNew = isNewDoc)
                if (result?.isSuccess == true) {
                    _uiState.update {
                        it.copy(
                            saveStatus = if (it.isOnline) EditorSaveStatus.SAVED_CLOUD else EditorSaveStatus.SAVED_LOCAL,
                        )
                    }
                }
            }
            return
        }
        if (currentState.isNewNote && !currentState.hasCreatedDocumentInFirestore) {
            if (currentState.isBlank) {
                hasPendingChanges = false
                return
            }
            val noteToCreate =
                Note(
                    id = currentState.noteId,
                    type = currentState.type,
                    title = currentState.title,
                    body = if (currentState.type == NoteType.TEXT) currentState.body else "",
                    items = if (currentState.type == NoteType.CHECKLIST) currentState.items else emptyList(),
                    pinned = currentState.pinned,
                    labelIds = currentState.labelIds,
                    attachmentIds = currentState.attachmentIds,
                    status = NoteStatus.ACTIVE,
                )
            notesRepository.create(noteToCreate)
            _uiState.update {
                it.copy(
                    hasCreatedDocumentInFirestore = true,
                    saveStatus = if (it.isOnline) EditorSaveStatus.SAVED_CLOUD else EditorSaveStatus.SAVED_LOCAL,
                )
            }
            hasPendingChanges = false
        } else {
            val changes =
                NoteChanges(
                    type = currentState.type,
                    title = currentState.title,
                    body = if (currentState.type == NoteType.TEXT) currentState.body else "",
                    items = if (currentState.type == NoteType.CHECKLIST) currentState.items else emptyList(),
                    pinned = currentState.pinned,
                    labelIds = currentState.labelIds,
                    attachmentIds = currentState.attachmentIds,
                )
            notesRepository.update(currentState.noteId, changes)
            _uiState.update {
                it.copy(
                    saveStatus = if (it.isOnline) EditorSaveStatus.SAVED_CLOUD else EditorSaveStatus.SAVED_LOCAL,
                )
            }
            hasPendingChanges = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        flushAndCleanup()
    }

    companion object {
        fun provideFactory(
            notesRepository: NotesRepository,
            networkObserver: NetworkObserver,
            noteId: String?,
            initialType: String?,
            isHidden: Boolean = false,
            vaultRepository: VaultRepository? = null,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    EditorViewModel(
                        notesRepository = notesRepository,
                        networkObserver = networkObserver,
                        initialNoteId = noteId,
                        initialTypeStr = initialType,
                        isHidden = isHidden,
                        vaultRepository = vaultRepository,
                    )
                }
            }
    }
}
