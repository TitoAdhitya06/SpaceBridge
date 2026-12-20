package com.example.spacebridgeapp.feature.vault

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.feature.notes.components.ModernNoteCard
import com.example.spacebridgeapp.feature.vault.components.SecureScreenEffect
import com.example.spacebridgeapp.ui.components.OrganicConfirmDialog
import com.example.spacebridgeapp.ui.components.OrganicEmptyState
import com.example.spacebridgeapp.ui.components.OrganicLoadingState
import com.example.spacebridgeapp.ui.components.OrganicOfflineBanner
import com.example.spacebridgeapp.ui.components.OrganicPillChip
import com.example.spacebridgeapp.ui.components.OrganicScreenScaffold
import com.example.spacebridgeapp.ui.components.OrganicSearchField
import com.example.spacebridgeapp.ui.components.OrganicSectionHeader
import com.example.spacebridgeapp.ui.components.SpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.components.horizontalPadding
import com.example.spacebridgeapp.ui.components.rememberSpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.theme.CONTROL_DURATION_MS
import com.example.spacebridgeapp.ui.theme.ControlEasing
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import com.example.spacebridgeapp.ui.theme.tactilePress
import kotlinx.coroutines.launch

@Composable
fun HiddenNotesScreen(
    viewModel: HiddenNotesViewModel,
    onNoteClick: (String) -> Unit,
    onCreateNote: () -> Unit,
    onCreateChecklist: () -> Unit,
    onExitVault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SecureScreenEffect(enabled = true)

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler {
        viewModel.onLockAndExit()
    }

    LaunchedEffect(isUnlocked) {
        if (!isUnlocked) {
            onExitVault()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HiddenNotesEvent.ShowSnackbar -> launch { snackbarHostState.showSnackbar(event.message) }
                HiddenNotesEvent.Locked -> onExitVault()
            }
        }
    }

    HiddenNotesContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBackClick = viewModel::onLockAndExit,
        onNoteClick = onNoteClick,
        onCreateNote = onCreateNote,
        onCreateChecklist = onCreateChecklist,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onFilterSelected = viewModel::onFilterSelected,
        onToggleLayout = viewModel::onToggleLayout,
        onTogglePin = viewModel::onTogglePin,
        onUnhideNote = viewModel::onUnhideNote,
        onDeleteNotePermanently = viewModel::onDeleteNotePermanently,
        modifier = modifier,
    )
}

@Composable
fun HiddenNotesContent(
    uiState: HiddenNotesUiState,
    onBackClick: () -> Unit,
    onNoteClick: (String) -> Unit,
    onCreateNote: () -> Unit,
    onCreateChecklist: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelected: (HiddenNoteFilter) -> Unit,
    onToggleLayout: () -> Unit,
    onTogglePin: (Note) -> Unit,
    onUnhideNote: (Note) -> Unit,
    onDeleteNotePermanently: (String) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val widthClass = rememberSpaceBridgeWidthClass()
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isCompact = widthClass == SpaceBridgeWidthClass.COMPACT
    val horizontalPadding = widthClass.horizontalPadding
    val gridColumns =
        when (widthClass) {
            SpaceBridgeWidthClass.COMPACT -> StaggeredGridCells.Fixed(2)
            SpaceBridgeWidthClass.MEDIUM -> StaggeredGridCells.Fixed(2)
            SpaceBridgeWidthClass.EXPANDED -> StaggeredGridCells.Fixed(3)
        }
    val activeColumns = if (uiState.isGridLayout) gridColumns else StaggeredGridCells.Fixed(1)

    var isSearchExpanded by remember { mutableStateOf(uiState.searchQuery.isNotEmpty()) }
    var isFabMenuOpen by remember { mutableStateOf(false) }
    var pendingDeleteNote by remember { mutableStateOf<Note?>(null) }

    val contentBottomPadding = navBarBottomPadding + if (isCompact) 92.dp else 28.dp

    OrganicScreenScaffold(
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyVerticalStaggeredGrid(
                    columns = activeColumns,
                    verticalItemSpacing = 12.dp,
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
                            .fillMaxSize()
                            .widthIn(max = if (uiState.isGridLayout) Dp.Unspecified else 780.dp),
                    overscrollEffect = null,
                ) {
                    item(key = "hidden_top_header", span = StaggeredGridItemSpan.FullLine) {
                        HiddenNotesHeader(
                            uiState = uiState,
                            isCompact = isCompact,
                            isSearchExpanded = isSearchExpanded || uiState.searchQuery.isNotEmpty(),
                            onBackClick = onBackClick,
                            onToggleSearch = {
                                if (isSearchExpanded && uiState.searchQuery.isNotEmpty()) {
                                    onSearchQueryChange("")
                                }
                                isSearchExpanded = !isSearchExpanded
                            },
                            onSearchQueryChange = onSearchQueryChange,
                            onFilterSelected = onFilterSelected,
                            onToggleLayout = onToggleLayout,
                            onCreateNote = onCreateNote,
                            onCreateChecklist = onCreateChecklist,
                        )
                    }

                    when {
                        uiState.isLoading && uiState.pinnedNotes.isEmpty() && uiState.otherNotes.isEmpty() -> {
                            item(key = "hidden_loading", span = StaggeredGridItemSpan.FullLine) {
                                OrganicLoadingState(label = "Membuka catatan tersembunyi...")
                            }
                        }

                        uiState.pinnedNotes.isEmpty() && uiState.otherNotes.isEmpty() -> {
                            item(key = "hidden_empty", span = StaggeredGridItemSpan.FullLine) {
                                val hasQueryOrFilter =
                                    uiState.searchQuery.isNotBlank() || uiState.selectedFilter != HiddenNoteFilter.ALL
                                OrganicEmptyState(
                                    icon = if (hasQueryOrFilter) Icons.Default.Search else Icons.Outlined.Lock,
                                    title =
                                        if (hasQueryOrFilter) {
                                            "Tidak ada hasil"
                                        } else {
                                            "Belum ada catatan tersembunyi"
                                        },
                                    message =
                                        if (hasQueryOrFilter) {
                                            "Tidak ditemukan catatan yang cocok dengan pencarian Anda."
                                        } else {
                                            "Buat catatan baru di sini atau sembunyikan catatan dari daftar utama."
                                        },
                                    actionLabel = if (hasQueryOrFilter) "Atur Ulang Filter" else "Buat Catatan",
                                    onAction = {
                                        if (hasQueryOrFilter) {
                                            onSearchQueryChange("")
                                            onFilterSelected(HiddenNoteFilter.ALL)
                                            isSearchExpanded = false
                                        } else {
                                            onCreateNote()
                                        }
                                    },
                                )
                            }
                        }

                        else -> {
                            if (uiState.pinnedNotes.isNotEmpty()) {
                                item(key = "hidden_pinned_header", span = StaggeredGridItemSpan.FullLine) {
                                    OrganicSectionHeader(
                                        title = "Disematkan",
                                        trailingLabel = "${uiState.pinnedNotes.size}",
                                        icon = Icons.Default.PushPin,
                                    )
                                }
                                items(uiState.pinnedNotes, key = { it.id }) { note ->
                                    ModernNoteCard(
                                        note = note,
                                        onClick = { onNoteClick(note.id) },
                                        onPinClick = { onTogglePin(note) },
                                        onDeleteClick = { pendingDeleteNote = note },
                                        deleteActionLabel = "Hapus permanen",
                                        secondaryActionLabel = "Tampilkan kembali",
                                        secondaryActionIcon = Icons.Outlined.LockOpen,
                                        onSecondaryActionClick = { onUnhideNote(note) },
                                    )
                                }
                            }

                            if (uiState.otherNotes.isNotEmpty()) {
                                if (uiState.pinnedNotes.isNotEmpty()) {
                                    item(key = "hidden_other_header", span = StaggeredGridItemSpan.FullLine) {
                                        OrganicSectionHeader(
                                            title = "Lainnya",
                                            trailingLabel = "${uiState.otherNotes.size}",
                                        )
                                    }
                                }
                                items(uiState.otherNotes, key = { it.id }) { note ->
                                    ModernNoteCard(
                                        note = note,
                                        onClick = { onNoteClick(note.id) },
                                        onPinClick = { onTogglePin(note) },
                                        onDeleteClick = { pendingDeleteNote = note },
                                        deleteActionLabel = "Hapus permanen",
                                        secondaryActionLabel = "Tampilkan kembali",
                                        secondaryActionIcon = Icons.Outlined.LockOpen,
                                        onSecondaryActionClick = { onUnhideNote(note) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isCompact) {
                AnimatedVisibility(
                    visible = isFabMenuOpen,
                    enter = fadeIn(tween(140)),
                    exit = fadeOut(tween(120)),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(colors.overlay)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { isFabMenuOpen = false },
                    )
                }

                Column(
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 16.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnimatedVisibility(
                        visible = isFabMenuOpen,
                        enter = fadeIn(tween(160)) + expandVertically(),
                        exit = fadeOut(tween(120)) + shrinkVertically(),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HiddenFabOptionPill(
                                label = "Checklist",
                                icon = Icons.Default.Checklist,
                                onClick = {
                                    isFabMenuOpen = false
                                    onCreateChecklist()
                                },
                            )
                            HiddenFabOptionPill(
                                label = "Catatan Teks",
                                icon = Icons.Default.Description,
                                onClick = {
                                    isFabMenuOpen = false
                                    onCreateNote()
                                },
                            )
                        }
                    }

                    val fabRotation by animateFloatAsState(
                        targetValue = if (isFabMenuOpen) 45f else 0f,
                        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
                        label = "hidden_fab_rotation",
                    )
                    val fabInteraction = remember { MutableInteractionSource() }
                    Surface(
                        modifier =
                            Modifier
                                .size(56.dp)
                                .tactilePress(fabInteraction)
                                .clip(shapes.fab)
                                .clickable(
                                    interactionSource = fabInteraction,
                                    indication = ripple(),
                                    onClick = { isFabMenuOpen = !isFabMenuOpen },
                                ),
                        shape = shapes.fab,
                        color = colors.primary,
                        shadowElevation = 4.dp,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = if (isFabMenuOpen) "Tutup menu buat" else "Buat catatan tersembunyi",
                                tint = colors.textOnAccent,
                                modifier =
                                    Modifier
                                        .size(26.dp)
                                        .rotate(fabRotation),
                            )
                        }
                    }
                }
            }
        }
    }

    val deleteTarget = pendingDeleteNote
    if (deleteTarget != null) {
        OrganicConfirmDialog(
            title = "Hapus catatan secara permanen?",
            message = "Catatan tersembunyi ini akan dihapus permanen dan tidak dapat dipulihkan.",
            confirmLabel = "Hapus Permanen",
            dismissLabel = "Batal",
            isDestructive = true,
            onConfirm = {
                pendingDeleteNote = null
                onDeleteNotePermanently(deleteTarget.id)
            },
            onDismiss = { pendingDeleteNote = null },
        )
    }
}

@Composable
private fun HiddenNotesHeader(
    uiState: HiddenNotesUiState,
    isCompact: Boolean,
    isSearchExpanded: Boolean,
    onBackClick: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelected: (HiddenNoteFilter) -> Unit,
    onToggleLayout: () -> Unit,
    onCreateNote: () -> Unit,
    onCreateChecklist: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kunci dan kembali",
                        tint = colors.textPrimary,
                    )
                }

                Column {
                    Text(
                        text = "Catatan Tersembunyi",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "${uiState.totalHiddenNotes} catatan terenkripsi",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onToggleSearch,
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (isSearchExpanded) colors.primaryContainer else colors.surfaceMuted),
                ) {
                    Icon(
                        imageVector = if (isSearchExpanded) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = if (isSearchExpanded) "Tutup pencarian" else "Cari catatan tersembunyi",
                        tint = if (isSearchExpanded) colors.onPrimaryContainer else colors.textSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }

                IconButton(
                    onClick = onToggleLayout,
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceMuted),
                ) {
                    Icon(
                        imageVector = if (uiState.isGridLayout) Icons.Default.ViewAgenda else Icons.Default.GridView,
                        contentDescription = if (uiState.isGridLayout) "Tampilan daftar" else "Tampilan grid",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }

                IconButton(
                    onClick = onBackClick,
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.primaryContainer),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Kunci sekarang",
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        if (!isCompact) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onCreateNote,
                    shape = CircleShape,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.textOnAccent,
                        ),
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Catatan Teks")
                }
                Button(
                    onClick = onCreateChecklist,
                    shape = CircleShape,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceMuted,
                            contentColor = colors.textPrimary,
                        ),
                ) {
                    Icon(Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Checklist")
                }
            }
        }

        AnimatedVisibility(visible = !uiState.isOnline) {
            OrganicOfflineBanner()
        }

        AnimatedVisibility(visible = isSearchExpanded) {
            OrganicSearchField(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = "Cari catatan tersembunyi...",
            )
        }

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HiddenNoteFilter.entries.forEach { filter ->
                OrganicPillChip(
                    label = filter.displayName,
                    selected = uiState.selectedFilter == filter,
                    onClick = { onFilterSelected(filter) },
                )
            }
        }
    }
}

@Composable
private fun HiddenFabOptionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier =
            Modifier
                .tactilePress(interactionSource)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick,
                ),
        shape = CircleShape,
        color = colors.surface,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
            )
        }
    }
}
