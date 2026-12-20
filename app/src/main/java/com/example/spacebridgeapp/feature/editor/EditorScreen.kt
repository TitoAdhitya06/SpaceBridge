package com.example.spacebridgeapp.feature.editor

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.spacebridgeapp.core.model.NoteType
import com.example.spacebridgeapp.core.util.formatRelativeDateTime
import com.example.spacebridgeapp.feature.editor.components.ChecklistSection
import com.example.spacebridgeapp.feature.vault.components.SecureScreenEffect
import com.example.spacebridgeapp.ui.components.OrganicConfirmDialog
import com.example.spacebridgeapp.ui.components.OrganicLoadingState
import com.example.spacebridgeapp.ui.components.OrganicOfflineBanner
import com.example.spacebridgeapp.ui.components.SpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.components.rememberSpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import java.time.Instant

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNoteTrashed: ((String) -> Unit)? = null,
    onRequestHideNote: ((String) -> Unit)? = null,
    onHiddenNoteAction: ((String) -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current

    SecureScreenEffect(enabled = uiState.isHidden)

    val handleExit = {
        viewModel.flushAndCleanup()
        onNavigateBack()
    }

    BackHandler { handleExit() }

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) {
                    viewModel.flushPendingChanges()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is EditorEvent.NoteTrashed -> {
                    if (onNoteTrashed != null) {
                        onNoteTrashed(event.noteId)
                    } else {
                        onNavigateBack()
                    }
                }

                EditorEvent.NoteDeletedPermanently -> {
                    if (onHiddenNoteAction != null) {
                        onHiddenNoteAction("Catatan dihapus secara permanen.")
                    } else {
                        onNavigateBack()
                    }
                }

                EditorEvent.NoteUnhidden -> {
                    if (onHiddenNoteAction != null) {
                        onHiddenNoteAction("Catatan dipindahkan kembali ke daftar utama.")
                    } else {
                        onNavigateBack()
                    }
                }

                is EditorEvent.RequestHideNote -> {
                    onRequestHideNote?.invoke(event.noteId)
                }
            }
        }
    }

    EditorContent(
        uiState = uiState,
        onBackClick = handleExit,
        onTitleChange = viewModel::onTitleChange,
        onBodyChange = viewModel::onBodyChange,
        onTogglePin = viewModel::onTogglePin,
        onConvertType = viewModel::onConvertType,
        onAddLabel = viewModel::onAddLabel,
        onRemoveLabel = viewModel::onRemoveLabel,
        onItemTextChange = viewModel::onItemTextChange,
        onToggleItem = viewModel::onToggleItem,
        onDeleteItem = viewModel::onDeleteItem,
        onAddItem = viewModel::onAddItem,
        onCopyNote = {
            val fullContent =
                buildString {
                    if (uiState.title.isNotBlank()) appendLine(uiState.title)
                    if (uiState.type == NoteType.TEXT) {
                        append(uiState.body)
                    } else {
                        uiState.items.forEach { item ->
                            appendLine("${if (item.checked) "[x]" else "[ ]"} ${item.text}")
                        }
                    }
                }
            if (uiState.isHidden) {
                val systemClipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = ClipData.newPlainText("Catatan Tersembunyi", fullContent)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    clip.description.extras =
                        PersistableBundle().apply {
                            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                        }
                }
                systemClipboard?.setPrimaryClip(clip)
            } else {
                clipboardManager.setText(AnnotatedString(fullContent))
            }
            Toast.makeText(context, "Disalin", Toast.LENGTH_SHORT).show()
        },
        onMoveToTrash = viewModel::onMoveToTrash,
        onHideOrUnhideNote = {
            if (uiState.isHidden) {
                viewModel.onUnhideNote()
            } else {
                viewModel.onRequestHideNote()
            }
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorContent(
    uiState: EditorUiState,
    onBackClick: () -> Unit,
    onTitleChange: (String) -> Unit,
    onBodyChange: (String) -> Unit,
    onTogglePin: () -> Unit,
    onConvertType: () -> Unit,
    onAddLabel: (String) -> Unit,
    onRemoveLabel: (String) -> Unit,
    onItemTextChange: (String, String) -> Unit,
    onToggleItem: (String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onAddItem: (String, Int?) -> Unit,
    onCopyNote: () -> Unit,
    onMoveToTrash: () -> Unit,
    modifier: Modifier = Modifier,
    onHideOrUnhideNote: (() -> Unit)? = null,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val widthClass = rememberSpaceBridgeWidthClass()
    val horizontalPadding = if (widthClass == SpaceBridgeWidthClass.COMPACT) 20.dp else 32.dp

    var showMenu by remember { mutableStateOf(false) }
    var showLabelSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        modifier =
            modifier
                .fillMaxSize()
                .imePadding(),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            EditorTopBar(
                saveStatus = uiState.saveStatus,
                isPinned = uiState.pinned,
                isHidden = uiState.isHidden,
                canHideNote = !uiState.isBlank,
                onBackClick = onBackClick,
                onTogglePin = onTogglePin,
                onMenuClick = { showMenu = true },
                showMenu = showMenu,
                onDismissMenu = { showMenu = false },
                noteType = uiState.type,
                onConvertType = onConvertType,
                onOpenLabels = { showLabelSheet = true },
                onCopyNote = onCopyNote,
                onHideOrUnhideNote = onHideOrUnhideNote,
                onMoveToTrash = {
                    if (uiState.isHidden) {
                        showDeleteConfirm = true
                    } else {
                        onMoveToTrash()
                    }
                },
            )
        },
        bottomBar = {
            EditorBottomToolbar(
                uiState = uiState,
                onConvertType = onConvertType,
                onOpenLabels = { showLabelSheet = true },
            )
        },
    ) { paddingValues ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (!uiState.isLoaded) {
                OrganicLoadingState(label = "Membuka catatan...")
            } else {
                Column(
                    modifier =
                        Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = horizontalPadding, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AnimatedVisibility(
                        visible = !uiState.isOnline,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        OrganicOfflineBanner()
                    }

                    BasicTextField(
                        value = uiState.title,
                        onValueChange = onTitleChange,
                        modifier = Modifier.fillMaxWidth(),
                        textStyle =
                            MaterialTheme.typography.headlineLarge.copy(
                                color = colors.textPrimary,
                            ),
                        cursorBrush = SolidColor(colors.primary),
                        singleLine = false,
                        maxLines = 4,
                        decorationBox = { innerTextField ->
                            if (uiState.title.isEmpty()) {
                                Text(
                                    text = "Judul",
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = colors.textTertiary,
                                )
                            }
                            innerTextField()
                        },
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = uiState.updatedAt?.let { formatRelativeDateTime(it) } ?: "Baru saja",
                            style = SpaceBridgeTheme.mono.metricSmall,
                            color = colors.textTertiary,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )

                        if (uiState.isHidden) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier =
                                    Modifier
                                        .clip(CircleShape)
                                        .background(colors.primaryContainer)
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = colors.onPrimaryContainer,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "Tersembunyi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onPrimaryContainer,
                                )
                            }
                        } else {
                            uiState.labelIds.forEach { label ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier =
                                        Modifier
                                            .clip(CircleShape)
                                            .background(colors.primaryContainer)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onPrimaryContainer,
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Hapus $label",
                                        tint = colors.onPrimaryContainer,
                                        modifier =
                                            Modifier
                                                .size(12.dp)
                                                .clickable { onRemoveLabel(label) },
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier =
                                    Modifier
                                        .clip(CircleShape)
                                        .background(colors.surfaceMuted)
                                        .clickable { showLabelSheet = true }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "Label",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }

                    if (!uiState.isHidden && uiState.attachmentIds.isNotEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = shapes.inner,
                            color = colors.surfaceMuted,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "${uiState.attachmentIds.size} lampiran Drive",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    if (uiState.type == NoteType.TEXT) {
                        BasicTextField(
                            value = uiState.body,
                            onValueChange = onBodyChange,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 340.dp),
                            textStyle =
                                MaterialTheme.typography.bodyLarge.copy(
                                    color = colors.textPrimary,
                                    lineHeight = 26.sp,
                                ),
                            cursorBrush = SolidColor(colors.primary),
                            decorationBox = { innerTextField ->
                                if (uiState.body.isEmpty()) {
                                    Text(
                                        text = "Tulis sesuatu...",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = colors.textTertiary,
                                    )
                                }
                                innerTextField()
                            },
                        )
                    } else {
                        ChecklistSection(
                            items = uiState.items,
                            focusedItemId = uiState.focusedItemId,
                            onItemTextChange = onItemTextChange,
                            onToggleItem = onToggleItem,
                            onDeleteItem = onDeleteItem,
                            onAddItem = onAddItem,
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    if (showLabelSheet) {
        val sheetState = rememberModalBottomSheetState()
        var newLabelInput by remember { mutableStateOf("") }
        val presetLabels = listOf("Kerja", "Pribadi", "Keluarga", "Belanja", "Penting")

        ModalBottomSheet(
            onDismissRequest = { showLabelSheet = false },
            sheetState = sheetState,
            shape = shapes.sheet,
            containerColor = colors.surface,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Label",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presetLabels.forEach { label ->
                        val isSelected = label in uiState.labelIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier =
                                Modifier
                                    .heightIn(min = 38.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) colors.primaryContainer else colors.surfaceMuted)
                                    .clickable {
                                        if (isSelected) onRemoveLabel(label) else onAddLabel(label)
                                    }.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = colors.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) colors.onPrimaryContainer else colors.textPrimary,
                            )
                        }
                    }
                }

                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(colors.surfaceMuted)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BasicTextField(
                        value = newLabelInput,
                        onValueChange = { newLabelInput = it },
                        modifier = Modifier.weight(1f),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                        cursorBrush = SolidColor(colors.primary),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions =
                            KeyboardActions(
                                onDone = {
                                    if (newLabelInput.isNotBlank()) {
                                        onAddLabel(newLabelInput.trim())
                                        newLabelInput = ""
                                    }
                                },
                            ),
                        decorationBox = { inner ->
                            if (newLabelInput.isEmpty()) {
                                Text(
                                    text = "Label baru...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textTertiary,
                                )
                            }
                            inner()
                        },
                    )
                    if (newLabelInput.isNotBlank()) {
                        Box(
                            modifier =
                                Modifier
                                    .clip(CircleShape)
                                    .background(colors.primary)
                                    .clickable {
                                        onAddLabel(newLabelInput.trim())
                                        newLabelInput = ""
                                    }.padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = "Tambah",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textOnAccent,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
    if (showDeleteConfirm) {
        OrganicConfirmDialog(
            title = "Hapus catatan secara permanen?",
            message = "Catatan tersembunyi ini akan dihapus permanen dan tidak dapat dipulihkan.",
            confirmLabel = "Hapus Permanen",
            dismissLabel = "Batal",
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                onMoveToTrash()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}

@Composable
private fun EditorTopBar(
    saveStatus: EditorSaveStatus,
    isPinned: Boolean,
    isHidden: Boolean,
    canHideNote: Boolean,
    onBackClick: () -> Unit,
    onTogglePin: () -> Unit,
    onMenuClick: () -> Unit,
    showMenu: Boolean,
    onDismissMenu: () -> Unit,
    noteType: NoteType,
    onConvertType: () -> Unit,
    onOpenLabels: () -> Unit,
    onCopyNote: () -> Unit,
    onHideOrUnhideNote: (() -> Unit)?,
    onMoveToTrash: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(colors.background)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBackClick,
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali",
                tint = colors.textPrimary,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SaveStatusIndicator(saveStatus = saveStatus)

            IconButton(
                onClick = onTogglePin,
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (isPinned) colors.primaryContainer else colors.background),
            ) {
                Icon(
                    imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                    contentDescription = if (isPinned) "Lepas sematan" else "Sematkan",
                    tint = if (isPinned) colors.onPrimaryContainer else colors.textSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Box {
                IconButton(
                    onClick = onMenuClick,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Menu",
                        tint = colors.textSecondary,
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = onDismissMenu,
                    containerColor = colors.surface,
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (noteType == NoteType.TEXT) "Ubah ke Checklist" else "Ubah ke Teks",
                                color = colors.textPrimary,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (noteType == NoteType.TEXT) Icons.Default.Checklist else Icons.Default.Description,
                                contentDescription = null,
                                tint = colors.primary,
                            )
                        },
                        onClick = {
                            onDismissMenu()
                            onConvertType()
                        },
                    )
                    if (!isHidden) {
                        DropdownMenuItem(
                            text = { Text("Kelola Label", color = colors.textPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Label,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                )
                            },
                            onClick = {
                                onDismissMenu()
                                onOpenLabels()
                            },
                        )
                    }
                    if (onHideOrUnhideNote != null && (isHidden || canHideNote)) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isHidden) "Tampilkan kembali" else "Sembunyikan",
                                    color = colors.textPrimary,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isHidden) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                )
                            },
                            onClick = {
                                onDismissMenu()
                                onHideOrUnhideNote()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Salin", color = colors.textPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = colors.textSecondary,
                            )
                        },
                        onClick = {
                            onDismissMenu()
                            onCopyNote()
                        },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = colors.border)
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (isHidden) "Hapus permanen" else "Pindahkan ke Sampah",
                                color = colors.danger,
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = colors.danger,
                            )
                        },
                        onClick = {
                            onDismissMenu()
                            onMoveToTrash()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SaveStatusIndicator(saveStatus: EditorSaveStatus) {
    val colors = SpaceBridgeTheme.colors
    when (saveStatus) {
        EditorSaveStatus.SAVING -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                CircularProgressIndicator(
                    strokeWidth = 1.5.dp,
                    color = colors.primary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "Menyimpan",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                )
            }
        }
        EditorSaveStatus.SAVED_CLOUD -> {
            Icon(
                imageVector = Icons.Default.CloudDone,
                contentDescription = "Tersimpan",
                tint = colors.success,
                modifier =
                    Modifier
                        .padding(horizontal = 8.dp)
                        .size(18.dp),
            )
        }
        EditorSaveStatus.SAVED_LOCAL -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(colors.warningContainer)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.CloudQueue,
                    contentDescription = null,
                    tint = colors.warning,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "Lokal",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.warning,
                )
            }
        }
    }
}

@Composable
private fun EditorBottomToolbar(
    uiState: EditorUiState,
    onConvertType: () -> Unit,
    onOpenLabels: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    Surface(
        color = colors.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.5.dp, color = colors.border)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier =
                            Modifier
                                .heightIn(min = 36.dp)
                                .clip(CircleShape)
                                .background(colors.primaryContainer)
                                .clickable(onClick = onConvertType)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            imageVector = if (uiState.type == NoteType.TEXT) Icons.Default.Checklist else Icons.Default.Description,
                            contentDescription = null,
                            tint = colors.onPrimaryContainer,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (uiState.type == NoteType.TEXT) "Checklist" else "Teks",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onPrimaryContainer,
                        )
                    }

                    if (!uiState.isHidden) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier =
                                Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceMuted)
                                    .clickable(onClick = onOpenLabels)
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Label,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "Label",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }

                val metricText =
                    if (uiState.type == NoteType.TEXT) {
                        "${uiState.wordCount} kata"
                    } else {
                        val done = uiState.items.count { it.checked }
                        "$done/${uiState.items.size}"
                    }

                Text(
                    text = metricText,
                    style = SpaceBridgeTheme.mono.metricSmall,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Preview(name = "Editor Mobile Dark", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun EditorMobileDarkPreview() {
    SpaceBridgeAppTheme(isDarkTheme = true) {
        EditorContent(
            uiState =
                EditorUiState(
                    noteId = "1",
                    title = "Ringkasan Rapat",
                    body = "Klien menyetujui tata letak baru yang lebih ringkas.",
                    labelIds = listOf("Kerja"),
                    isLoaded = true,
                    updatedAt = Instant.now(),
                ),
            onBackClick = {},
            onTitleChange = {},
            onBodyChange = {},
            onTogglePin = {},
            onConvertType = {},
            onAddLabel = {},
            onRemoveLabel = {},
            onItemTextChange = { _, _ -> },
            onToggleItem = {},
            onDeleteItem = {},
            onAddItem = { _, _ -> },
            onCopyNote = {},
            onMoveToTrash = {},
        )
    }
}
