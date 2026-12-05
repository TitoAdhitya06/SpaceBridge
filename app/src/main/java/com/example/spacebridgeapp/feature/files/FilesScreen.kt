package com.example.spacebridgeapp.feature.files

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.spacebridgeapp.core.data.files.StorageSummary
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.model.FileCategory
import com.example.spacebridgeapp.core.model.FileStatus
import com.example.spacebridgeapp.core.util.formatFileSize
import com.example.spacebridgeapp.core.util.formatRelativeDateTime
import com.example.spacebridgeapp.feature.files.components.FileActionsSheet
import com.example.spacebridgeapp.feature.files.components.getFileVisualMeta
import com.example.spacebridgeapp.ui.components.LocalShellBottomPadding
import com.example.spacebridgeapp.ui.components.OrganicEmptyState
import com.example.spacebridgeapp.ui.components.OrganicInsetDivider
import com.example.spacebridgeapp.ui.components.OrganicLoadingState
import com.example.spacebridgeapp.ui.components.OrganicOfflineBanner
import com.example.spacebridgeapp.ui.components.OrganicPillChip
import com.example.spacebridgeapp.ui.components.OrganicSearchField
import com.example.spacebridgeapp.ui.components.OrganicStatusPill
import com.example.spacebridgeapp.ui.components.OrganicSurfaceGroup
import com.example.spacebridgeapp.ui.components.SpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.components.rememberSpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.theme.CONTROL_DURATION_MS
import com.example.spacebridgeapp.ui.theme.ControlEasing
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import com.example.spacebridgeapp.ui.theme.tactilePress
import kotlinx.coroutines.flow.collectLatest
import java.time.Instant

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
fun FilesScreen(
    viewModel: FilesViewModel,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToTrash: () -> Unit = {},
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
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (_: Exception) {
                }
            }
            viewModel.uploadFiles(uris)
        }

    LaunchedEffect(viewModel.events) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is FilesEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.message)
                is FilesEvent.LaunchConsent -> consentLauncher.launch(event.intentSenderRequest)
                is FilesEvent.OpenUri -> {
                    val intent =
                        Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(event.uri, event.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    try {
                        context.startActivity(Intent.createChooser(intent, "Buka Berkas"))
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar("Aplikasi pembaca berkas tidak ditemukan")
                    }
                }
                is FilesEvent.OpenWebLink -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(event.url))
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        snackbarHostState.showSnackbar("Gagal membuka tautan di browser")
                    }
                }
                is FilesEvent.ShareLink -> {
                    val shareIntent =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, event.url)
                        }
                    context.startActivity(Intent.createChooser(shareIntent, "Bagikan Tautan Berkas"))
                }
            }
        }
    }

    val triggerUploadOrConnect = {
        if (!uiState.isDriveAuthorized) {
            viewModel.connectDrive(context.findActivity())
        } else {
            filePickerLauncher.launch(arrayOf("*/*"))
        }
    }

    FilesContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onRefresh = viewModel::refresh,
        onSearchQueryChange = viewModel::onSearchQueryChanged,
        onCategorySelected = viewModel::onCategorySelected,
        onConnectDrive = { viewModel.connectDrive(context.findActivity()) },
        onUploadClick = triggerUploadOrConnect,
        onCancelUpload = viewModel::cancelUpload,
        onRetryUpload = viewModel::retryUpload,
        onFileClick = viewModel::openLocalCopy,
        onFileMoreClick = { viewModel.onFileSelectedForActions(it) },
        onDismissActions = { viewModel.onFileSelectedForActions(null) },
        onOpenInDrive = viewModel::openInGoogleDrive,
        onSaveToDownloads = { viewModel.saveToDownloads(it.id) },
        onRequestRename = {
            viewModel.onFileSelectedForActions(null)
            viewModel.onFileToRenameSelected(it)
        },
        onDismissRename = { viewModel.onFileToRenameSelected(null) },
        onConfirmRename = viewModel::renameFile,
        onShareFile = { viewModel.shareFile(it.id) },
        onRequestTrash = {
            viewModel.onFileSelectedForActions(null)
            viewModel.onFileToTrashSelected(it)
        },
        onDismissTrash = { viewModel.onFileToTrashSelected(null) },
        onConfirmTrash = viewModel::moveToTrash,
        modifier = modifier,
    )
}

@Composable
fun FilesContent(
    uiState: FilesUiState,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelected: (FileCategory?) -> Unit,
    onConnectDrive: () -> Unit,
    onUploadClick: () -> Unit,
    onCancelUpload: (String) -> Unit,
    onRetryUpload: (String) -> Unit,
    onFileClick: (DriveFile) -> Unit,
    onFileMoreClick: (DriveFile) -> Unit,
    onDismissActions: () -> Unit,
    onOpenInDrive: (DriveFile) -> Unit,
    onSaveToDownloads: (DriveFile) -> Unit,
    onRequestRename: (DriveFile) -> Unit,
    onDismissRename: () -> Unit,
    onConfirmRename: (String, String) -> Unit,
    onShareFile: (DriveFile) -> Unit,
    onRequestTrash: (DriveFile) -> Unit,
    onDismissTrash: () -> Unit,
    onConfirmTrash: (String) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val widthClass = rememberSpaceBridgeWidthClass()
    val shellBottomPadding = LocalShellBottomPadding.current
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isCompact = widthClass == SpaceBridgeWidthClass.COMPACT
    val horizontalPadding =
        when (widthClass) {
            SpaceBridgeWidthClass.COMPACT -> 16.dp
            SpaceBridgeWidthClass.MEDIUM -> 24.dp
            SpaceBridgeWidthClass.EXPANDED -> 32.dp
        }
    val gridColumns = if (isCompact) GridCells.Fixed(1) else GridCells.Fixed(2)
    val contentBottomPadding = navBarBottomPadding + shellBottomPadding + if (isCompact) 92.dp else 28.dp

    var isSearchExpanded by remember { mutableStateOf(uiState.searchQuery.isNotEmpty()) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .navigationBarsPadding()
                        .padding(bottom = shellBottomPadding),
            )
        },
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                onSearchQueryChange("")
                            }
                            isSearchExpanded = !isSearchExpanded
                        },
                        onRefresh = onRefresh,
                        onSearchQueryChange = onSearchQueryChange,
                        onCategorySelected = onCategorySelected,
                        onConnectDrive = onConnectDrive,
                        onUploadClick = onUploadClick,
                        onCancelUpload = onCancelUpload,
                    )
                }

                when {
                    uiState.isLoading && uiState.files.isEmpty() -> {
                        item(key = "files_loading", span = { GridItemSpan(maxLineSpan) }) {
                            OrganicLoadingState(label = "Memuat berkas...")
                        }
                    }

                    uiState.filteredFiles.isEmpty() -> {
                        item(key = "files_empty", span = { GridItemSpan(maxLineSpan) }) {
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
                                        onAction = {
                                            onSearchQueryChange("")
                                            onCategorySelected(null)
                                            isSearchExpanded = false
                                        },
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
                    }

                    isCompact -> {
                        item(key = "files_grouped_list", span = { GridItemSpan(maxLineSpan) }) {
                            OrganicSurfaceGroup {
                                uiState.filteredFiles.forEachIndexed { index, file ->
                                    val uploadProgress = uiState.uploadProgressMap[file.id]
                                    FileRowContent(
                                        file = file,
                                        uploadProgress = uploadProgress,
                                        onClick = { onFileClick(file) },
                                        onMoreClick = { onFileMoreClick(file) },
                                        onRetryUpload = { onRetryUpload(file.id) },
                                        onCancelUpload = { onCancelUpload(file.id) },
                                    )
                                    if (index < uiState.filteredFiles.lastIndex) {
                                        OrganicInsetDivider(startPadding = 68.dp)
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        items(uiState.filteredFiles, key = { it.id }) { file ->
                            val uploadProgress = uiState.uploadProgressMap[file.id]
                            Surface(
                                shape = shapes.card,
                                color = colors.surface,
                                shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                            ) {
                                FileRowContent(
                                    file = file,
                                    uploadProgress = uploadProgress,
                                    onClick = { onFileClick(file) },
                                    onMoreClick = { onFileMoreClick(file) },
                                    onRetryUpload = { onRetryUpload(file.id) },
                                    onCancelUpload = { onCancelUpload(file.id) },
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
                                onClick = onUploadClick,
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

    uiState.selectedFileForActions?.let { file ->
        FileActionsSheet(
            file = file,
            onDismiss = onDismissActions,
            onPreview = { onFileClick(file) },
            onOpenInDrive = { onOpenInDrive(file) },
            onDownload = { onSaveToDownloads(file) },
            onRename = { onRequestRename(file) },
            onShare = { onShareFile(file) },
            onDelete = { onRequestTrash(file) },
        )
    }

    uiState.fileToRename?.let { file ->
        RenameFileDialog(
            initialName = file.name,
            onDismiss = onDismissRename,
            onConfirm = { newName -> onConfirmRename(file.id, newName) },
        )
    }

    uiState.fileToTrash?.let { file ->
        TrashConfirmDialog(
            fileName = file.name,
            onDismiss = onDismissTrash,
            onConfirm = { onConfirmTrash(file.id) },
        )
    }

    if (uiState.isOpeningLocalCopy) {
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
}

@Composable
private fun FilesHeaderBlock(
    uiState: FilesUiState,
    isCompact: Boolean,
    isSearchExpanded: Boolean,
    onToggleSearch: () -> Unit,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCategorySelected: (FileCategory?) -> Unit,
    onConnectDrive: () -> Unit,
    onUploadClick: () -> Unit,
    onCancelUpload: (String) -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val infiniteTransition = rememberInfiniteTransition(label = "drive_sync_rot")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(1000, easing = LinearEasing)),
        label = "drive_sync_angle",
    )

    val subtitleText =
        if (uiState.isDriveAuthorized) {
            "${uiState.storageSummary.fileCount} berkas • ${formatFileSize(uiState.storageSummary.totalSizeBytes)}"
        } else {
            "Drive belum terhubung"
        }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Berkas",
                        style = MaterialTheme.typography.displayMedium,
                        color = colors.textPrimary,
                    )
                    if (!uiState.isOnline) {
                        OrganicStatusPill(
                            label = "Offline",
                            dotColor = colors.warning,
                            containerColor = colors.warningContainer,
                            contentColor = colors.warning,
                        )
                    }
                }
                Text(
                    text = subtitleText,
                    style = SpaceBridgeTheme.mono.metricSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onToggleSearch,
                    modifier =
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (isSearchExpanded) colors.primaryContainer else colors.surfaceMuted),
                ) {
                    Icon(
                        imageVector = if (isSearchExpanded) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = if (isSearchExpanded) "Tutup pencarian" else "Cari berkas",
                        tint = if (isSearchExpanded) colors.onPrimaryContainer else colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !uiState.isSyncing,
                    modifier =
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceMuted),
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = "Segarkan",
                        tint = colors.textSecondary,
                        modifier = if (uiState.isSyncing) Modifier.rotate(rotation) else Modifier,
                    )
                }

                if (!isCompact) {
                    Button(
                        onClick = onUploadClick,
                        shape = CircleShape,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.textOnAccent,
                            ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.isDriveAuthorized) "Unggah" else "Hubungkan",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isSearchExpanded,
            enter = fadeIn(tween(150)) + expandVertically(),
            exit = fadeOut(tween(120)) + shrinkVertically(),
        ) {
            OrganicSearchField(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = "Cari nama berkas...",
            )
        }

        AnimatedVisibility(
            visible = !uiState.isOnline,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            OrganicOfflineBanner()
        }

        if (!uiState.isDriveAuthorized) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = shapes.card,
                color = colors.warningContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Izin Google Drive belum aktif.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = onConnectDrive,
                        shape = CircleShape,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = colors.warning,
                                contentColor = colors.textOnAccent,
                            ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text("Hubungkan", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        uiState.activeUploadingFile?.let { activeFile ->
            ActiveUploadCard(
                file = activeFile,
                progress = uiState.activeUploadProgress,
                onCancel = { onCancelUpload(activeFile.id) },
            )
        }

        val categories =
            listOf(
                null to "Semua",
                FileCategory.DOCUMENT to "Dokumen",
                FileCategory.IMAGE to "Gambar",
                FileCategory.SPREADSHEET to "Spreadsheet",
                FileCategory.OTHER to "Lainnya",
            )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            categories.forEach { (category, label) ->
                OrganicPillChip(
                    label = label,
                    selected = uiState.selectedCategory == category,
                    onClick = { onCategorySelected(category) },
                )
            }
        }
    }
}

@Composable
private fun ActiveUploadCard(
    file: DriveFile,
    progress: Float,
    onCancel: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
        label = "active_upload_progress",
    )
    val percent = (animatedProgress * 100).toInt()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.card,
        color = colors.surface,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "$percent%",
                    style = SpaceBridgeTheme.mono.metricMedium,
                    color = colors.primary,
                )
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Batalkan unggahan",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                color = colors.primary,
                trackColor = colors.surfaceMuted,
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun FileRowContent(
    file: DriveFile,
    uploadProgress: Float?,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    onRetryUpload: () -> Unit,
    onCancelUpload: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val iconMeta = getFileVisualMeta(file.category, file.mimeType, colors)
    val sizeText = formatFileSize(file.sizeBytes)
    val dateText = formatRelativeDateTime(file.createdAt)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(42.dp)
                        .clip(shapes.inner)
                        .background(iconMeta.backgroundColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = iconMeta.icon,
                    contentDescription = null,
                    tint = iconMeta.iconColor,
                    modifier = Modifier.size(21.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "$sizeText • $dateText",
                        style = SpaceBridgeTheme.mono.metricSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (file.shared) {
                        Box(
                            modifier =
                                Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(colors.info),
                        )
                        Text(
                            text = "Dibagikan",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.info,
                        )
                    }
                }
            }

            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.MoreHoriz,
                    contentDescription = "Opsi berkas",
                    tint = colors.textTertiary,
                )
            }
        }

        if (file.status == FileStatus.UPLOADING && uploadProgress != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LinearProgressIndicator(
                    progress = { uploadProgress.coerceIn(0f, 1f) },
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape),
                    color = colors.primary,
                    trackColor = colors.surfaceMuted,
                    strokeCap = StrokeCap.Round,
                )
                Text(
                    text = "${(uploadProgress * 100).toInt()}%",
                    style = SpaceBridgeTheme.mono.badge,
                    color = colors.primary,
                )
                Text(
                    text = "Batal",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.danger,
                    modifier = Modifier.clickable(onClick = onCancelUpload),
                )
            }
        } else if (file.status == FileStatus.FAILED) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Unggahan gagal",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.danger,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onRetryUpload)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Coba lagi",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.danger,
                    )
                }
            }
        }
    }
}

@Composable
private fun RenameFileDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.dialog,
        title = {
            Text(
                text = "Ganti Nama",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                shape = shapes.inner,
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.borderStrong,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank() && name != initialName,
                shape = CircleShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.textOnAccent,
                    ),
            ) {
                Text("Simpan", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = colors.textSecondary)
            }
        },
    )
}

@Composable
private fun TrashConfirmDialog(
    fileName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = shapes.dialog,
        title = {
            Text(
                text = "Pindahkan ke Sampah?",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
            )
        },
        text = {
            Text(
                text = "\"$fileName\" akan dipindahkan ke Sampah.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = colors.danger,
                        contentColor = colors.textOnAccent,
                    ),
            ) {
                Text("Pindahkan", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = colors.textSecondary)
            }
        },
    )
}

@Preview(name = "Files Mobile Dark", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun FilesMobileDarkPreview() {
    SpaceBridgeAppTheme(isDarkTheme = true) {
        FilesContent(
            uiState = sampleFilesState(),
            onRefresh = {},
            onSearchQueryChange = {},
            onCategorySelected = {},
            onConnectDrive = {},
            onUploadClick = {},
            onCancelUpload = {},
            onRetryUpload = {},
            onFileClick = {},
            onFileMoreClick = {},
            onDismissActions = {},
            onOpenInDrive = {},
            onSaveToDownloads = {},
            onRequestRename = {},
            onDismissRename = {},
            onConfirmRename = { _, _ -> },
            onShareFile = {},
            onRequestTrash = {},
            onDismissTrash = {},
            onConfirmTrash = {},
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
        userEmail = "tito@gmail.com",
    )
}
