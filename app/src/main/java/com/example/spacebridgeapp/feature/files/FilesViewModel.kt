package com.example.spacebridgeapp.feature.files

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.spacebridgeapp.core.data.auth.AuthRepository
import com.example.spacebridgeapp.core.data.drive.DriveAuthManager
import com.example.spacebridgeapp.core.data.drive.DriveConsentCoordinator
import com.example.spacebridgeapp.core.data.drive.DriveConsentOutcome
import com.example.spacebridgeapp.core.data.files.FilesRepository
import com.example.spacebridgeapp.core.data.files.StorageSummary
import com.example.spacebridgeapp.core.data.network.NetworkObserver
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.model.FileCategory
import com.example.spacebridgeapp.core.model.FileStatus
import com.example.spacebridgeapp.core.util.isInlinePreviewableImage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface FilesDialogState {
    data object None : FilesDialogState

    data class Actions(
        val file: DriveFile,
    ) : FilesDialogState

    data class Rename(
        val file: DriveFile,
    ) : FilesDialogState

    data class Trash(
        val file: DriveFile,
    ) : FilesDialogState

    data class ImagePreview(
        val file: DriveFile,
        val uri: Uri,
    ) : FilesDialogState
}

data class FilesUiState(
    val files: List<DriveFile> = emptyList(),
    val filteredFiles: List<DriveFile> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: FileCategory? = null,
    val uploadProgressMap: Map<String, Float> = emptyMap(),
    val activeUploadingFile: DriveFile? = null,
    val activeUploadProgress: Float = 0f,
    val storageSummary: StorageSummary = StorageSummary(0, 0L),
    val isDriveAuthorized: Boolean = false,
    val userEmail: String? = null,
    val isOnline: Boolean = true,
    val isLoading: Boolean = true,
    val isSyncing: Boolean = false,
    val isOpeningLocalCopy: Boolean = false,
    val dialogState: FilesDialogState = FilesDialogState.None,
) {
    val selectedFileForActions: DriveFile?
        get() = (dialogState as? FilesDialogState.Actions)?.file

    val fileToRename: DriveFile?
        get() = (dialogState as? FilesDialogState.Rename)?.file

    val fileToTrash: DriveFile?
        get() = (dialogState as? FilesDialogState.Trash)?.file
}

sealed interface FilesEvent {
    data class ShowSnackbar(
        val message: String,
    ) : FilesEvent

    data class OpenUri(
        val uri: Uri,
        val mimeType: String,
    ) : FilesEvent

    data class OpenWebLink(
        val url: String,
    ) : FilesEvent

    data class ShareLink(
        val url: String,
    ) : FilesEvent

    data class LaunchConsent(
        val intentSenderRequest: IntentSenderRequest,
    ) : FilesEvent
}

class FilesViewModel(
    private val filesRepository: FilesRepository,
    private val driveAuthManager: DriveAuthManager,
    private val authRepository: AuthRepository,
    private val networkObserver: NetworkObserver,
) : ViewModel() {
    private data class LocalFilesState(
        val searchQuery: String = "",
        val selectedCategory: FileCategory? = null,
        val isSyncing: Boolean = false,
        val isOpeningLocalCopy: Boolean = false,
        val dialogState: FilesDialogState = FilesDialogState.None,
    )

    private data class ExternalFilesState(
        val files: List<DriveFile>,
        val progressMap: Map<String, Float>,
        val isAuth: Boolean,
        val userEmail: String?,
        val isOnline: Boolean,
    )

    private val localState = MutableStateFlow(LocalFilesState())

    private val _events = Channel<FilesEvent>(Channel.BUFFERED)
    val events: Flow<FilesEvent> = _events.receiveAsFlow()

    private val externalFlow =
        combine(
            filesRepository.observeFiles(trashed = false),
            filesRepository.observeUploadProgress(),
            driveAuthManager.isAuthorized,
            authRepository.currentUser,
            networkObserver.isConnected,
        ) { files, progressMap, isAuth, user, isOnline ->
            ExternalFilesState(
                files = files,
                progressMap = progressMap,
                isAuth = isAuth,
                userEmail = user?.email,
                isOnline = isOnline,
            )
        }

    val uiState: StateFlow<FilesUiState> =
        combine(externalFlow, localState) { external, local ->
            val trimmedQuery = local.searchQuery.trim().lowercase()
            val filtered =
                external.files.filter { file ->
                    val matchesQuery = trimmedQuery.isEmpty() || file.name.lowercase().contains(trimmedQuery)
                    val matchesCategory = local.selectedCategory == null || file.category == local.selectedCategory
                    matchesQuery && matchesCategory
                }

            val activeUpload =
                external.files.firstOrNull { file ->
                    file.status == FileStatus.UPLOADING && external.progressMap.containsKey(file.id)
                }
            val activeProgress = if (activeUpload != null) external.progressMap[activeUpload.id] ?: 0f else 0f

            val activeSummaryFiles =
                external.files.filter {
                    it.status == FileStatus.READY || it.status == FileStatus.UPLOADING
                }
            val derivedSummary =
                StorageSummary(
                    fileCount = activeSummaryFiles.size,
                    totalSizeBytes = activeSummaryFiles.sumOf { it.sizeBytes ?: 0L },
                )

            FilesUiState(
                files = external.files,
                filteredFiles = filtered,
                searchQuery = local.searchQuery,
                selectedCategory = local.selectedCategory,
                uploadProgressMap = external.progressMap,
                activeUploadingFile = activeUpload,
                activeUploadProgress = activeProgress,
                storageSummary = derivedSummary,
                isDriveAuthorized = external.isAuth,
                userEmail = external.userEmail,
                isOnline = external.isOnline,
                isLoading = false,
                isSyncing = local.isSyncing,
                isOpeningLocalCopy = local.isOpeningLocalCopy,
                dialogState = local.dialogState,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = FilesUiState(),
        )

    fun onSearchQueryChanged(query: String) {
        localState.update { it.copy(searchQuery = query) }
    }

    fun onCategorySelected(category: FileCategory?) {
        localState.update { it.copy(selectedCategory = category) }
    }

    fun onFileSelectedForActions(file: DriveFile?) {
        localState.update {
            it.copy(dialogState = if (file != null) FilesDialogState.Actions(file) else FilesDialogState.None)
        }
    }

    fun onFileToRenameSelected(file: DriveFile?) {
        localState.update {
            it.copy(dialogState = if (file != null) FilesDialogState.Rename(file) else FilesDialogState.None)
        }
    }

    fun onFileToTrashSelected(file: DriveFile?) {
        localState.update {
            it.copy(dialogState = if (file != null) FilesDialogState.Trash(file) else FilesDialogState.None)
        }
    }

    fun dismissDialog() {
        localState.update { it.copy(dialogState = FilesDialogState.None) }
    }

    fun uploadFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val result = filesRepository.enqueueUploads(uris)
            if (result.failedCount > 0) {
                val reasonMsg = result.failureReason?.let { " ($it)" } ?: ""
                _events.send(
                    FilesEvent.ShowSnackbar(
                        "${result.queuedCount} berkas dimasukkan antrean, ${result.failedCount} gagal$reasonMsg",
                    ),
                )
            } else {
                _events.send(FilesEvent.ShowSnackbar("${result.queuedCount} berkas dimasukkan antrean pengunggahan"))
            }
        }
    }

    fun cancelUpload(fileId: String) {
        viewModelScope.launch {
            filesRepository.cancelUpload(fileId)
            _events.send(FilesEvent.ShowSnackbar("Pengunggahan berkas dibatalkan"))
        }
    }

    fun retryUpload(fileId: String) {
        viewModelScope.launch {
            filesRepository
                .retryUpload(fileId)
                .onSuccess {
                    _events.send(FilesEvent.ShowSnackbar("Mencoba ulang pengunggahan berkas"))
                }.onFailure { err ->
                    _events.send(FilesEvent.ShowSnackbar(err.localizedMessage ?: "Gagal mengunggah ulang berkas"))
                }
        }
    }

    fun renameFile(
        fileId: String,
        newName: String,
    ) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            val result = filesRepository.rename(fileId, trimmed)
            dismissDialog()
            result
                .onSuccess {
                    _events.send(FilesEvent.ShowSnackbar("Nama berkas berhasil diperbarui"))
                }.onFailure { err ->
                    _events.send(FilesEvent.ShowSnackbar(err.localizedMessage ?: "Gagal mengubah nama berkas"))
                }
        }
    }

    fun moveToTrash(fileId: String) {
        viewModelScope.launch {
            val result = filesRepository.moveToTrash(fileId)
            dismissDialog()
            result
                .onSuccess {
                    _events.send(FilesEvent.ShowSnackbar("Berkas dipindahkan ke Sampah"))
                }.onFailure { err ->
                    _events.send(FilesEvent.ShowSnackbar(err.localizedMessage ?: "Gagal memindahkan ke Sampah"))
                }
        }
    }

    fun shareFile(fileId: String) {
        viewModelScope.launch {
            val result = filesRepository.share(fileId)
            result
                .onSuccess { link ->
                    if (link.isNotBlank()) {
                        _events.send(FilesEvent.ShareLink(link))
                    } else {
                        _events.send(FilesEvent.ShowSnackbar("Tautan berbagi publik berhasil diaktifkan"))
                    }
                }.onFailure { err ->
                    _events.send(FilesEvent.ShowSnackbar(err.localizedMessage ?: "Gagal membagikan tautan"))
                }
        }
    }

    fun saveToDownloads(fileId: String) {
        viewModelScope.launch {
            val result = filesRepository.saveToDownloads(fileId)
            dismissDialog()
            result
                .onSuccess {
                    _events.send(FilesEvent.ShowSnackbar("Salinan berkas disimpan ke folder Download"))
                }.onFailure { err ->
                    _events.send(FilesEvent.ShowSnackbar(err.localizedMessage ?: "Gagal mengunduh berkas"))
                }
        }
    }

    fun openLocalCopy(file: DriveFile) {
        if (localState.value.isOpeningLocalCopy) return
        viewModelScope.launch {
            localState.update { it.copy(isOpeningLocalCopy = true) }
            try {
                val result = filesRepository.openLocalCopy(file.id) { }
                result
                    .onSuccess { uri ->
                        if (isInlinePreviewableImage(file.mimeType)) {
                            localState.update {
                                it.copy(dialogState = FilesDialogState.ImagePreview(file = file, uri = uri))
                            }
                        } else {
                            dismissDialog()
                            _events.send(FilesEvent.OpenUri(uri, file.mimeType))
                        }
                    }.onFailure { err ->
                        dismissDialog()
                        _events.send(FilesEvent.ShowSnackbar(err.localizedMessage ?: "Gagal membuka salinan lokal"))
                    }
            } finally {
                localState.update { it.copy(isOpeningLocalCopy = false) }
            }
        }
    }

    fun openUriExternally(
        uri: Uri,
        mimeType: String,
    ) {
        viewModelScope.launch {
            _events.send(FilesEvent.OpenUri(uri, mimeType))
        }
    }

    fun openInGoogleDrive(file: DriveFile) {
        dismissDialog()
        val link = file.webViewLink
        viewModelScope.launch {
            if (!link.isNullOrBlank()) {
                _events.send(FilesEvent.OpenWebLink(link))
            } else {
                _events.send(FilesEvent.ShowSnackbar("Tautan Google Drive belum tersedia untuk berkas ini"))
            }
        }
    }

    fun connectDrive(activity: Activity? = null) {
        viewModelScope.launch {
            handleConsentOutcome(DriveConsentCoordinator.authorize(driveAuthManager, activity))
        }
    }

    fun handleConsentResult(
        resultCode: Int,
        data: Intent?,
    ) {
        viewModelScope.launch {
            handleConsentOutcome(DriveConsentCoordinator.handleConsentResult(driveAuthManager, resultCode, data))
        }
    }

    private suspend fun handleConsentOutcome(outcome: DriveConsentOutcome) {
        when (outcome) {
            is DriveConsentOutcome.Granted -> {
                _events.send(FilesEvent.ShowSnackbar("Akses Google Drive berhasil terhubung"))
                refresh()
            }
            is DriveConsentOutcome.NeedsConsent -> _events.send(FilesEvent.LaunchConsent(outcome.request))
            is DriveConsentOutcome.Cancelled -> _events.send(FilesEvent.ShowSnackbar("Izin akses Google Drive dibatalkan"))
            is DriveConsentOutcome.Failed ->
                _events.send(FilesEvent.ShowSnackbar("Gagal menghubungkan Google Drive: ${outcome.reason}"))
        }
    }

    fun refresh() {
        if (localState.value.isSyncing) return
        viewModelScope.launch {
            localState.update { it.copy(isSyncing = true) }
            try {
                filesRepository.reconcile(force = true).onFailure { err ->
                    _events.send(FilesEvent.ShowSnackbar(err.localizedMessage ?: "Gagal menyinkronkan berkas"))
                }
            } finally {
                localState.update { it.copy(isSyncing = false) }
            }
        }
    }

    companion object {
        fun provideFactory(
            filesRepository: FilesRepository,
            driveAuthManager: DriveAuthManager,
            authRepository: AuthRepository,
            networkObserver: NetworkObserver,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    FilesViewModel(
                        filesRepository = filesRepository,
                        driveAuthManager = driveAuthManager,
                        authRepository = authRepository,
                        networkObserver = networkObserver,
                    )
                }
            }
    }
}
