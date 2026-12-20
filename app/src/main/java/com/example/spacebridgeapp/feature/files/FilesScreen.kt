package com.example.spacebridgeapp.feature.files

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.spacebridgeapp.core.data.files.StorageSummary
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.model.FileCategory
import com.example.spacebridgeapp.core.model.FileStatus
import com.example.spacebridgeapp.core.util.ExternalIntentLauncher
import com.example.spacebridgeapp.core.util.findActivity
import com.example.spacebridgeapp.feature.files.components.CompactGroupedFileRow
import com.example.spacebridgeapp.feature.files.components.FileActionsSheet
import com.example.spacebridgeapp.feature.files.components.FileRowContent
import com.example.spacebridgeapp.feature.files.components.FilesHeaderBlock
import com.example.spacebridgeapp.feature.files.components.ImagePreviewDialog
import com.example.spacebridgeapp.feature.files.components.RenameFileDialog
import com.example.spacebridgeapp.ui.components.LocalShellBottomPadding
import com.example.spacebridgeapp.ui.components.OrganicConfirmDialog
import com.example.spacebridgeapp.ui.components.OrganicEmptyState
import com.example.spacebridgeapp.ui.components.OrganicLoadingState
import com.example.spacebridgeapp.ui.components.OrganicScreenScaffold
import com.example.spacebridgeapp.ui.components.SpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.components.horizontalPadding
import com.example.spacebridgeapp.ui.components.rememberSpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import com.example.spacebridgeapp.ui.theme.tactilePress
import kotlinx.coroutines.launch
import java.time.Instant

@Immutable
data class FilesActions(
    val onRefresh: () -> Unit = {},
    val onSearchQueryChange: (String) -> Unit = {},
    val onCategorySelected: (FileCategory?) -> Unit = {},
    val onConnectDrive: () -> Unit = {},
    val onUploadClick: () -> Unit = {},
    val onCancelUpload: (String) -> Unit = {},
    val onRetryUpload: (String) -> Unit = {},
    val onFileClick: (DriveFile) -> Unit = {},
    val onFileMoreClick: (DriveFile) -> Unit = {},
    val onDismissDialog: () -> Unit = {},
    val onOpenImageExternally: (Uri, String) -> Unit = { _, _ -> },
    val onOpenInDrive: (DriveFile) -> Unit = {},
    val onSaveToDownloads: (DriveFile) -> Unit = {},
    val onRequestRename: (DriveFile) -> Unit = {},
    val onConfirmRename: (String, String) -> Unit = { _, _ -> },
    val onShareFile: (DriveFile) -> Unit = {},
    val onRequestTrash: (DriveFile) -> Unit = {},
    val onConfirmTrash: (String) -> Unit = {},
)

@Composable
fun FilesScreen(
    viewModel: FilesViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val consentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult(),
        ) { result ->
            viewModel.handleConsentResult(result.resultCode, result.data)
        }

    val filePickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris: List<Uri> ->
            for (uri in uris) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            viewModel.uploadFiles(uris)
        }

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is FilesEvent.ShowSnackbar -> launch { snackbarHostState.showSnackbar(event.message) }
                is FilesEvent.LaunchConsent -> consentLauncher.launch(event.intentSenderRequest)
                is FilesEvent.OpenUri -> {
                    if (!ExternalIntentLauncher.openUri(context, event.uri, event.mimeType)) {
                        launch { snackbarHostState.showSnackbar("Aplikasi pembaca berkas tidak ditemukan") }
                    }
                }
                is FilesEvent.OpenWebLink -> {
                    if (!ExternalIntentLauncher.openWebLink(context, event.url)) {
                        launch { snackbarHostState.showSnackbar("Gagal membuka tautan di browser") }
                    }
                }
                is FilesEvent.ShareLink -> {
                    if (!ExternalIntentLauncher.shareLink(context, event.url)) {
                        launch { snackbarHostState.showSnackbar("Gagal membuka menu berbagi") }
                    }
                }
            }
        }
    }

    val actions =
        remember(viewModel, uiState.isDriveAuthorized, context) {
            FilesActions(
                onRefresh = viewModel::refresh,
                onSearchQueryChange = viewModel::onSearchQueryChanged,
                onCategorySelected = viewModel::onCategorySelected,
                onConnectDrive = { viewModel.connectDrive(context.findActivity()) },
                onUploadClick = {
                    if (!uiState.isDriveAuthorized) {
                        viewModel.connectDrive(context.findActivity())
                    } else {
                        filePickerLauncher.launch(arrayOf("*/*"))
                    }
                },
                onCancelUpload = viewModel::cancelUpload,
                onRetryUpload = viewModel::retryUpload,
                onFileClick = viewModel::openLocalCopy,
                onFileMoreClick = viewModel::onFileSelectedForActions,
                onDismissDialog = viewModel::dismissDialog,
                onOpenImageExternally = viewModel::openUriExternally,
                onOpenInDrive = viewModel::openInGoogleDrive,
                onSaveToDownloads = { viewModel.saveToDownloads(it.id) },
                onRequestRename = viewModel::onFileToRenameSelected,
                onConfirmRename = viewModel::renameFile,
                onShareFile = { viewModel.shareFile(it.id) },
                onRequestTrash = viewModel::onFileToTrashSelected,
                onConfirmTrash = viewModel::moveToTrash,
            )
        }

    FilesContent(
        uiState = uiState,
        actions = actions,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

@Composable
fun FilesContent(
    uiState: FilesUiState,
    actions: FilesActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val widthClass = rememberSpaceBridgeWidthClass()
    val shellBottomPadding = LocalShellBottomPadding.current
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isCompact = widthClass == SpaceBridgeWidthClass.COMPACT
    val horizontalPadding = widthClass.horizontalPadding
    val gridColumns = if (isCompact) GridCells.Fixed(1) else GridCells.Fixed(2)
    val contentBottomPadding = navBarBottomPadding + shellBottomPadding + if (isCompact) 92.dp else 28.dp

    var isSearchExpanded by remember { mutableStateOf(uiState.searchQuery.isNotEmpty()) }

    OrganicScreenScaffold(
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyVerticalGrid(
                columns = gridColumns,
                verticalArrangement = Arrangement.spacedBy(if (isCompact) 0.dp else 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding =
                    PaddingValues(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = 12.dp,
                        bottom = contentBottomPadding,
                    ),
                modifier =
                    Modifier
                        .widthIn(max = 1040.dp)
                        .fillMaxSize(),
                overscrollEffect = null,
            ) {
                item(key = "files_header", span = { GridItemSpan(maxLineSpan) }) {
                    FilesHeaderBlock(
                        uiState = uiState,
                        isCompact = isCompact,
                        isSearchExpanded = isSearchExpanded || uiState.searchQuery.isNotEmpty(),
                        onToggleSearch = {
                            if (isSearchExpanded && uiState.searchQuery.isNotEmpty()) {
                                actions.onSearchQueryChange("")
                            }
                            isSearchExpanded = !isSearchExpanded
                        },
                        onRefresh = actions.onRefresh,
                        onSearchQueryChange = actions.onSearchQueryChange,
                        onCategorySelected = actions.onCategorySelected,
                        onConnectDrive = actions.onConnectDrive,
                        onUploadClick = actions.onUploadClick,
                        onCancelUpload = actions.onCancelUpload,
                    )
                }

                if (isCompact) {
                    item(key = "files_header_spacer", span = { GridItemSpan(maxLineSpan) }) {
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                when {
                    uiState.isLoading && uiState.files.isEmpty() -> {
                        item(key = "files_loading", span = { GridItemSpan(maxLineSpan) }) {
                            OrganicLoadingState(label = "Memuat berkas...")
                        }
                    }

                    uiState.filteredFiles.isEmpty() -> {
                        item(key = "files_empty", span = { GridItemSpan(maxLineSpan) }) {
                            FilesEmptySection(
                                uiState = uiState,
                                onConnectDrive = actions.onConnectDrive,
                                onUploadClick = actions.onUploadClick,
                                onResetFilters = {
                                    actions.onSearchQueryChange("")
                                    actions.onCategorySelected(null)
                                    isSearchExpanded = false
                                },
                            )
                        }
                    }

                    isCompact -> {
                        itemsIndexed(
                            items = uiState.filteredFiles,
                            key = { _, file -> file.id },
                        ) { index, file ->
                            CompactGroupedFileRow(
                                file = file,
                                uploadProgress = uiState.uploadProgressMap[file.id],
                                isFirst = index == 0,
                                isLast = index == uiState.filteredFiles.lastIndex,
                                onClick = { actions.onFileClick(file) },
                                onMoreClick = { actions.onFileMoreClick(file) },
                                onRetryUpload = { actions.onRetryUpload(file.id) },
                                onCancelUpload = { actions.onCancelUpload(file.id) },
                            )
                        }
                    }

                    else -> {
                        items(uiState.filteredFiles, key = { it.id }) { file ->
                            Surface(
                                shape = shapes.card,
                                color = colors.surface,
                                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                            ) {
                                FileRowContent(
                                    file = file,
                                    uploadProgress = uiState.uploadProgressMap[file.id],
                                    onClick = { actions.onFileClick(file) },
                                    onMoreClick = { actions.onFileMoreClick(file) },
                                    onRetryUpload = { actions.onRetryUpload(file.id) },
                                    onCancelUpload = { actions.onCancelUpload(file.id) },
                                )
                            }
                        }
                    }
                }
            }

            if (isCompact) {
                val uploadInteraction = remember { MutableInteractionSource() }
                Surface(
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 16.dp, bottom = shellBottomPadding + 16.dp)
                            .size(56.dp)
                            .tactilePress(uploadInteraction)
                            .clip(shapes.fab)
                            .clickable(
                                interactionSource = uploadInteraction,
                                indication = ripple(),
                                onClick = actions.onUploadClick,
                            ),
                    shape = shapes.fab,
                    color = colors.primary,
                    shadowElevation = 4.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.CloudUpload,
                            contentDescription = if (uiState.isDriveAuthorized) "Unggah Berkas" else "Hubungkan Drive",
                            tint = colors.textOnAccent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }

    when (val dialog = uiState.dialogState) {
        FilesDialogState.None -> Unit
        is FilesDialogState.Actions -> {
            FileActionsSheet(
                file = dialog.file,
                onDismiss = actions.onDismissDialog,
                onPreview = { actions.onFileClick(dialog.file) },
                onOpenInDrive = { actions.onOpenInDrive(dialog.file) },
                onDownload = { actions.onSaveToDownloads(dialog.file) },
                onRename = { actions.onRequestRename(dialog.file) },
                onShare = { actions.onShareFile(dialog.file) },
                onDelete = { actions.onRequestTrash(dialog.file) },
            )
        }
        is FilesDialogState.Rename -> {
            RenameFileDialog(
                initialName = dialog.file.name,
                onDismiss = actions.onDismissDialog,
                onConfirm = { newName -> actions.onConfirmRename(dialog.file.id, newName) },
            )
        }
        is FilesDialogState.Trash -> {
            OrganicConfirmDialog(
                title = "Pindahkan ke Sampah?",
                message = "\"${dialog.file.name}\" akan dipindahkan ke Sampah.",
                confirmLabel = "Pindahkan",
                isDestructive = true,
                onDismiss = actions.onDismissDialog,
                onConfirm = { actions.onConfirmTrash(dialog.file.id) },
            )
        }
        is FilesDialogState.ImagePreview -> {
            ImagePreviewDialog(
                file = dialog.file,
                uri = dialog.uri,
                onDismiss = actions.onDismissDialog,
                onOpenExternally = { actions.onOpenImageExternally(dialog.uri, dialog.file.mimeType) },
            )
        }
    }

    if (uiState.isOpeningLocalCopy) {
        OpeningLocalCopyOverlay()
    }
}

@Composable
private fun FilesEmptySection(
    uiState: FilesUiState,
    onConnectDrive: () -> Unit,
    onUploadClick: () -> Unit,
    onResetFilters: () -> Unit,
) {
    val isFiltered = uiState.searchQuery.isNotBlank() || uiState.selectedCategory != null
    when {
        !uiState.isDriveAuthorized && uiState.files.isEmpty() ->
            OrganicEmptyState(
                icon = Icons.Outlined.FolderOpen,
                title = "Google Drive belum terhubung",
                message = "Izinkan akses folder /SpaceBridge untuk mengunggah berkas.",
                actionLabel = "Hubungkan",
                onAction = onConnectDrive,
            )
        isFiltered ->
            OrganicEmptyState(
                icon = Icons.Outlined.FolderOpen,
                title = "Tidak ditemukan",
                message = "Tidak ada berkas yang sesuai dengan filter saat ini.",
                actionLabel = "Reset Filter",
                onAction = onResetFilters,
            )
        else ->
            OrganicEmptyState(
                icon = Icons.Outlined.FolderOpen,
                title = "Belum ada berkas",
                message = "Unggah dokumen atau gambar ke folder /SpaceBridge.",
                actionLabel = "Unggah Berkas",
                onAction = onUploadClick,
            )
    }
}

@Composable
private fun OpeningLocalCopyOverlay() {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.overlay),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = shapes.card,
            color = colors.surface,
            modifier = Modifier.padding(24.dp),
        ) {
            Row(
                modifier = Modifier.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CircularProgressIndicator(
                    color = colors.primary,
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.5.dp,
                )
                Text(
                    text = "Menyiapkan berkas...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
            }
        }
    }
}

@Preview(name = "Files Mobile Dark", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun FilesMobileDarkPreview() {
    SpaceBridgeAppTheme(isDarkTheme = true) {
        FilesContent(
            uiState = sampleFilesState(),
            actions = FilesActions(),
        )
    }
}

private fun sampleFilesState(): FilesUiState {
    val uploading =
        DriveFile(
            id = "u1",
            name = "Laporan_Q4.pdf",
            mimeType = "application/pdf",
            sizeBytes = 3_600_000L,
            category = FileCategory.DOCUMENT,
            status = FileStatus.UPLOADING,
            createdAt = Instant.now(),
        )
    val files =
        listOf(
            uploading,
            DriveFile(
                id = "f1",
                name = "Proposal_2026.pdf",
                mimeType = "application/pdf",
                sizeBytes = 4_800_000L,
                category = FileCategory.DOCUMENT,
                shared = true,
                createdAt = Instant.now(),
            ),
            DriveFile(
                id = "f2",
                name = "Wireframe_v2.png",
                mimeType = "image/png",
                sizeBytes = 2_400_000L,
                category = FileCategory.IMAGE,
                createdAt = Instant.now(),
            ),
        )
    return FilesUiState(
        files = files,
        filteredFiles = files,
        uploadProgressMap = mapOf("u1" to 0.68f),
        activeUploadingFile = uploading,
        activeUploadProgress = 0.68f,
        storageSummary = StorageSummary(28, 432_000_000L),
        isDriveAuthorized = true,
        isLoading = false,
        userEmail = "tito@gmail.com",
    )
}
