package com.example.spacebridgeapp.feature.trash

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.spacebridgeapp.core.model.ChecklistItem
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.model.FileCategory
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteStatus
import com.example.spacebridgeapp.core.model.NoteType
import com.example.spacebridgeapp.core.util.formatDateTime
import com.example.spacebridgeapp.core.util.formatFileSize
import com.example.spacebridgeapp.feature.files.components.getFileVisualMeta
import com.example.spacebridgeapp.ui.components.LocalShellBottomPadding
import com.example.spacebridgeapp.ui.components.OrganicEmptyState
import com.example.spacebridgeapp.ui.components.OrganicLoadingState
import com.example.spacebridgeapp.ui.components.SpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.components.rememberSpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import com.example.spacebridgeapp.ui.theme.tactilePress
import kotlinx.coroutines.flow.collectLatest
import java.time.Instant

@Composable
fun TrashScreen(
    viewModel: TrashViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is TrashEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    TrashContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSelectTab = viewModel::onSelectTab,
        onRestoreNote = viewModel::onRestoreNote,
        onDeleteNotePermanently = viewModel::onDeleteNotePermanently,
        onRestoreFile = viewModel::onRestoreFile,
        onDeleteFilePermanently = viewModel::onDeleteFilePermanently,
        onEmptyTrash = { viewModel.onEmptyTrash(currentTabOnly = false) },
        modifier = modifier,
    )
}

@Composable
fun TrashContent(
    uiState: TrashUiState,
    onSelectTab: (TrashTab) -> Unit,
    onRestoreNote: (String, String) -> Unit,
    onDeleteNotePermanently: (String, String) -> Unit,
    onRestoreFile: (String, String) -> Unit,
    onDeleteFilePermanently: (String, String) -> Unit,
    onEmptyTrash: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = SpaceBridgeTheme.colors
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

    var notePendingDelete by remember { mutableStateOf<Note?>(null) }
    var filePendingDelete by remember { mutableStateOf<DriveFile?>(null) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }

    val totalItemsCount = uiState.notesCount + uiState.filesCount
    val canEmptyTrash = totalItemsCount > 0 && !uiState.isPurging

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
                        bottom = navBarBottomPadding + shellBottomPadding + 28.dp,
                    ),
                modifier =
                    Modifier
                        .widthIn(max = 960.dp)
                        .fillMaxSize(),
                overscrollEffect = null,
            ) {
                item(key = "trash_header", span = { GridItemSpan(maxLineSpan) }) {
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
                                Text(
                                    text = "Sampah",
                                    style = MaterialTheme.typography.displayMedium,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = "Dihapus otomatis setelah 30 hari",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }

                            TextButton(
                                onClick = { showEmptyTrashDialog = true },
                                enabled = canEmptyTrash,
                            ) {
                                Text(
                                    text = if (uiState.isPurging) "Menghapus..." else "Kosongkan",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (canEmptyTrash) colors.danger else colors.textDisabled,
                                )
                            }
                        }

                        TrashSegmentedTabs(
                            selectedTab = uiState.selectedTab,
                            notesCount = uiState.notesCount,
                            filesCount = uiState.filesCount,
                            onTabSelected = onSelectTab,
                        )
                    }
                }

                when (uiState.selectedTab) {
                    TrashTab.NOTES -> {
                        if (uiState.isLoadingNotes && uiState.trashedNotes.isEmpty()) {
                            item(key = "notes_loading", span = { GridItemSpan(maxLineSpan) }) {
                                OrganicLoadingState(label = "Memuat...")
                            }
                        } else if (uiState.trashedNotes.isEmpty()) {
                            item(key = "notes_empty", span = { GridItemSpan(maxLineSpan) }) {
                                OrganicEmptyState(
                                    icon = Icons.Outlined.DeleteOutline,
                                    title = "Sampah catatan kosong",
                                    message = "Catatan yang dihapus tampil di sini selama 30 hari.",
                                )
                            }
                        } else {
                            items(uiState.trashedNotes, key = { it.id }) { note ->
                                TrashedNoteCard(
                                    note = note,
                                    isProcessing = uiState.actionInProgressId == note.id,
                                    onRestore = { onRestoreNote(note.id, note.title) },
                                    onDeletePermanently = { notePendingDelete = note },
                                )
                            }
                        }
                    }
                    TrashTab.DRIVE_FILES -> {
                        if (uiState.isLoadingFiles && uiState.trashedFiles.isEmpty()) {
                            item(key = "files_loading", span = { GridItemSpan(maxLineSpan) }) {
                                OrganicLoadingState(label = "Memuat...")
                            }
                        } else if (uiState.trashedFiles.isEmpty()) {
                            item(key = "files_empty", span = { GridItemSpan(maxLineSpan) }) {
                                OrganicEmptyState(
                                    icon = Icons.Outlined.DeleteOutline,
                                    title = "Sampah berkas kosong",
                                    message = "Berkas Drive yang dihapus tampil di sini selama 30 hari.",
                                )
                            }
                        } else {
                            items(uiState.trashedFiles, key = { it.id }) { file ->
                                TrashedFileCard(
                                    file = file,
                                    isProcessing = uiState.actionInProgressId == file.id,
                                    onRestore = { onRestoreFile(file.id, file.name) },
                                    onDeletePermanently = { filePendingDelete = file },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    notePendingDelete?.let { note ->
        val title = note.title.trim().ifBlank { "Tanpa Judul" }
        TrashConfirmDialog(
            title = "Hapus permanen?",
            message = "\"$title\" akan dihapus permanen.",
            confirmLabel = "Hapus",
            onDismiss = { notePendingDelete = null },
            onConfirm = {
                onDeleteNotePermanently(note.id, note.title)
                notePendingDelete = null
            },
        )
    }

    filePendingDelete?.let { file ->
        val name = file.name.trim().ifBlank { "Berkas" }
        TrashConfirmDialog(
            title = "Hapus permanen?",
            message = "\"$name\" akan dihapus permanen dari Drive.",
            confirmLabel = "Hapus",
            onDismiss = { filePendingDelete = null },
            onConfirm = {
                onDeleteFilePermanently(file.id, file.name)
                filePendingDelete = null
            },
        )
    }

    if (showEmptyTrashDialog) {
        TrashConfirmDialog(
            title = "Kosongkan Sampah?",
            message = "Semua catatan dan berkas di Sampah akan dihapus permanen.",
            confirmLabel = "Kosongkan",
            onDismiss = { showEmptyTrashDialog = false },
            onConfirm = {
                onEmptyTrash()
                showEmptyTrashDialog = false
            },
        )
    }
}

@Composable
private fun TrashSegmentedTabs(
    selectedTab: TrashTab,
    notesCount: Int,
    filesCount: Int,
    onTabSelected: (TrashTab) -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        color = colors.surfaceMuted,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SegmentedTabPill(
                selected = selectedTab == TrashTab.NOTES,
                title = "Catatan",
                count = notesCount,
                onClick = { onTabSelected(TrashTab.NOTES) },
                modifier = Modifier.weight(1f),
            )
            SegmentedTabPill(
                selected = selectedTab == TrashTab.DRIVE_FILES,
                title = "Berkas",
                count = filesCount,
                onClick = { onTabSelected(TrashTab.DRIVE_FILES) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SegmentedTabPill(
    selected: Boolean,
    title: String,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SpaceBridgeTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor = if (selected) colors.surface else Color.Transparent
    val fgColor = if (selected) colors.textPrimary else colors.textSecondary

    Row(
        modifier =
            modifier
                .heightIn(min = 42.dp)
                .tactilePress(interactionSource)
                .clip(CircleShape)
                .background(bgColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick,
                ).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = count.toString(),
            style = SpaceBridgeTheme.mono.badge,
            color = if (selected) colors.primary else colors.textTertiary,
        )
    }
}

@Composable
private fun TrashedNoteCard(
    note: Note,
    isProcessing: Boolean,
    onRestore: () -> Unit,
    onDeletePermanently: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val deletedDate = formatDateTime(note.trashedAt ?: note.updatedAt)
    val isChecklist = note.type == NoteType.CHECKLIST

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.card,
        color = colors.surface,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isChecklist) "Checklist" else "Catatan",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.primary,
                )
                Text(
                    text = deletedDate,
                    style = SpaceBridgeTheme.mono.metricSmall,
                    color = colors.textTertiary,
                )
            }

            Text(
                text = note.title.trim().ifBlank { "(Tanpa judul)" },
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!isChecklist && note.body.isNotBlank()) {
                Text(
                    text = note.body.trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else if (isChecklist && note.items.isNotEmpty()) {
                Text(
                    text = "${note.items.size} item tugas",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }

            Spacer(modifier = Modifier.heightIn(min = 2.dp))

            TrashActionRow(
                isProcessing = isProcessing,
                onRestore = onRestore,
                onDeletePermanently = onDeletePermanently,
            )
        }
    }
}

@Composable
private fun TrashedFileCard(
    file: DriveFile,
    isProcessing: Boolean,
    onRestore: () -> Unit,
    onDeletePermanently: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val visualMeta = getFileVisualMeta(file.category, file.mimeType, colors)
    val deletedDate = formatDateTime(file.trashedAt ?: file.updatedAt)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.card,
        color = colors.surface,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                            .background(visualMeta.backgroundColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = visualMeta.icon,
                        contentDescription = null,
                        tint = visualMeta.iconColor,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${formatFileSize(file.sizeBytes)} • $deletedDate",
                        style = SpaceBridgeTheme.mono.metricSmall,
                        color = colors.textSecondary,
                    )
                }
            }

            TrashActionRow(
                isProcessing = isProcessing,
                onRestore = onRestore,
                onDeletePermanently = onDeletePermanently,
            )
        }
    }
}

@Composable
private fun TrashActionRow(
    isProcessing: Boolean,
    onRestore: () -> Unit,
    onDeletePermanently: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val restoreInteraction = remember { MutableInteractionSource() }
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .tactilePress(restoreInteraction, enabled = !isProcessing)
                    .clip(CircleShape)
                    .background(colors.primaryContainer)
                    .clickable(
                        interactionSource = restoreInteraction,
                        indication = ripple(),
                        enabled = !isProcessing,
                        onClick = onRestore,
                    ).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Default.RestoreFromTrash,
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Pulihkan",
                style = MaterialTheme.typography.labelLarge,
                color = colors.onPrimaryContainer,
            )
        }

        val deleteInteraction = remember { MutableInteractionSource() }
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .tactilePress(deleteInteraction, enabled = !isProcessing)
                    .clip(CircleShape)
                    .background(colors.dangerContainer)
                    .clickable(
                        interactionSource = deleteInteraction,
                        indication = ripple(),
                        enabled = !isProcessing,
                        onClick = onDeletePermanently,
                    ).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Default.DeleteForever,
                contentDescription = null,
                tint = colors.danger,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Hapus",
                style = MaterialTheme.typography.labelLarge,
                color = colors.danger,
            )
        }
    }
}

@Composable
private fun TrashConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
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
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
            )
        },
        text = {
            Text(
                text = message,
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
                Text(text = confirmLabel, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = colors.textSecondary)
            }
        },
    )
}

@Preview(name = "Trash Mobile Dark", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun TrashMobileDarkPreview() {
    SpaceBridgeAppTheme(isDarkTheme = true) {
        TrashContent(
            uiState = sampleTrashState(),
            onSelectTab = {},
            onRestoreNote = { _, _ -> },
            onDeleteNotePermanently = { _, _ -> },
            onRestoreFile = { _, _ -> },
            onDeleteFilePermanently = { _, _ -> },
            onEmptyTrash = {},
        )
    }
}

private fun sampleTrashState() =
    TrashUiState(
        selectedTab = TrashTab.NOTES,
        isLoadingNotes = false,
        isLoadingFiles = false,
        notesCount = 1,
        filesCount = 1,
        trashedNotes =
            listOf(
                Note(
                    id = "n1",
                    type = NoteType.CHECKLIST,
                    title = "Daftar Lama",
                    status = NoteStatus.TRASHED,
                    items = listOf(ChecklistItem("1", "Item arsip", true)),
                    trashedAt = Instant.now(),
                ),
            ),
        trashedFiles =
            listOf(
                DriveFile(
                    id = "f1",
                    name = "Draft_2025.pdf",
                    mimeType = "application/pdf",
                    sizeBytes = 1_450_000L,
                    category = FileCategory.DOCUMENT,
                    trashedAt = Instant.now(),
                ),
            ),
    )
