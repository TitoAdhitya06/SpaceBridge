package com.example.spacebridgeapp.feature.notes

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.spacebridgeapp.core.model.AppUser
import com.example.spacebridgeapp.core.model.ChecklistItem
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteType
import com.example.spacebridgeapp.feature.notes.components.ModernNoteCard
import com.example.spacebridgeapp.ui.components.LocalShellBottomPadding
import com.example.spacebridgeapp.ui.components.OrganicEmptyState
import com.example.spacebridgeapp.ui.components.OrganicErrorBanner
import com.example.spacebridgeapp.ui.components.OrganicLoadingState
import com.example.spacebridgeapp.ui.components.OrganicOfflineBanner
import com.example.spacebridgeapp.ui.components.OrganicPillChip
import com.example.spacebridgeapp.ui.components.OrganicSearchField
import com.example.spacebridgeapp.ui.components.OrganicSectionHeader
import com.example.spacebridgeapp.ui.components.OrganicStatusPill
import com.example.spacebridgeapp.ui.components.SpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.components.rememberSpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.theme.CONTROL_DURATION_MS
import com.example.spacebridgeapp.ui.theme.ControlEasing
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import com.example.spacebridgeapp.ui.theme.tactilePress
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalTime

@Composable
fun NotesScreen(
    viewModel: NotesViewModel,
    onNoteClick: (String) -> Unit,
    onCreateNote: () -> Unit = { onNoteClick("") },
    onCreateChecklist: () -> Unit = onCreateNote,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToTrash: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is NotesEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.message)
                is NotesEvent.ShowUndoSnackbar -> {
                    withTimeoutOrNull(5000L) {
                        val result =
                            snackbarHostState.showSnackbar(
                                message = event.message,
                                actionLabel = "Urungkan",
                                duration = SnackbarDuration.Indefinite,
                            )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.onRestoreNote(event.noteId)
                        }
                    }
                    snackbarHostState.currentSnackbarData?.dismiss()
                }
                is NotesEvent.NavigateToEditor -> onNoteClick(event.noteId ?: "")
            }
        }
    }

    NotesContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNoteClick = onNoteClick,
        onCreateNote = onCreateNote,
        onCreateChecklist = onCreateChecklist,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onFilterSelected = viewModel::onFilterSelected,
        onToggleLayout = viewModel::onToggleLayout,
        onTogglePin = viewModel::onTogglePin,
        onDeleteNote = viewModel::onDeleteNote,
        modifier = modifier,
    )
}

@Composable
fun NotesContent(
    uiState: NotesUiState,
    onNoteClick: (String) -> Unit,
    onCreateNote: () -> Unit,
    onCreateChecklist: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelected: (NoteFilter) -> Unit,
    onToggleLayout: () -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onDeleteNote: (String) -> Unit,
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
    val gridColumns =
        when (widthClass) {
            SpaceBridgeWidthClass.COMPACT -> StaggeredGridCells.Fixed(2)
            SpaceBridgeWidthClass.MEDIUM -> StaggeredGridCells.Fixed(2)
            SpaceBridgeWidthClass.EXPANDED -> StaggeredGridCells.Fixed(3)
        }

    var isSearchExpanded by remember { mutableStateOf(uiState.searchQuery.isNotEmpty()) }
    var isFabMenuOpen by remember { mutableStateOf(false) }

    val contentBottomPadding = navBarBottomPadding + shellBottomPadding + if (isCompact) 92.dp else 28.dp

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
                    .padding(innerPadding),
        ) {
            if (uiState.isGridLayout) {
                LazyVerticalStaggeredGrid(
                    columns = gridColumns,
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
                            .statusBarsPadding(),
                    overscrollEffect = null,
                ) {
                    item(key = "notes_top_header", span = StaggeredGridItemSpan.FullLine) {
                        NotesWorkspaceHeader(
                            uiState = uiState,
                            isCompact = isCompact,
                            isSearchExpanded = isSearchExpanded || uiState.searchQuery.isNotEmpty(),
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
                            item(key = "notes_loading", span = StaggeredGridItemSpan.FullLine) {
                                OrganicLoadingState(label = "Memuat catatan...")
                            }
                        }

                        uiState.pinnedNotes.isEmpty() && uiState.otherNotes.isEmpty() -> {
                            item(key = "notes_empty", span = StaggeredGridItemSpan.FullLine) {
                                NotesEmptyBlock(
                                    hasFilterOrSearch =
                                        uiState.searchQuery.isNotBlank() || uiState.selectedFilter != NoteFilter.All,
                                    searchQuery = uiState.searchQuery,
                                    onResetFilter = {
                                        onSearchQueryChange("")
                                        onFilterSelected(NoteFilter.All)
                                        isSearchExpanded = false
                                    },
                                    onCreateNote = onCreateNote,
                                )
                            }
                        }

                        else -> {
                            if (uiState.pinnedNotes.isNotEmpty()) {
                                item(key = "pinned_header", span = StaggeredGridItemSpan.FullLine) {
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
                                        onPinClick = { onTogglePin(note.id, note.pinned) },
                                        onDeleteClick = { onDeleteNote(note.id) },
                                    )
                                }
                            }

                            if (uiState.otherNotes.isNotEmpty()) {
                                if (uiState.pinnedNotes.isNotEmpty()) {
                                    item(key = "other_header", span = StaggeredGridItemSpan.FullLine) {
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
                                        onPinClick = { onTogglePin(note.id, note.pinned) },
                                        onDeleteClick = { onDeleteNote(note.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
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
                                .widthIn(max = 780.dp),
                        overscrollEffect = null,
                    ) {
                        item(key = "notes_top_header") {
                            NotesWorkspaceHeader(
                                uiState = uiState,
                                isCompact = isCompact,
                                isSearchExpanded = isSearchExpanded || uiState.searchQuery.isNotEmpty(),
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
                                item(key = "notes_loading") {
                                    OrganicLoadingState(label = "Memuat catatan...")
                                }
                            }

                            uiState.pinnedNotes.isEmpty() && uiState.otherNotes.isEmpty() -> {
                                item(key = "notes_empty") {
                                    NotesEmptyBlock(
                                        hasFilterOrSearch =
                                            uiState.searchQuery.isNotBlank() || uiState.selectedFilter != NoteFilter.All,
                                        searchQuery = uiState.searchQuery,
                                        onResetFilter = {
                                            onSearchQueryChange("")
                                            onFilterSelected(NoteFilter.All)
                                            isSearchExpanded = false
                                        },
                                        onCreateNote = onCreateNote,
                                    )
                                }
                            }

                            else -> {
                                if (uiState.pinnedNotes.isNotEmpty()) {
                                    item(key = "pinned_header") {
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
                                            onPinClick = { onTogglePin(note.id, note.pinned) },
                                            onDeleteClick = { onDeleteNote(note.id) },
                                        )
                                    }
                                }

                                if (uiState.otherNotes.isNotEmpty()) {
                                    if (uiState.pinnedNotes.isNotEmpty()) {
                                        item(key = "other_header") {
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
                                            onPinClick = { onTogglePin(note.id, note.pinned) },
                                            onDeleteClick = { onDeleteNote(note.id) },
                                        )
                                    }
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
                            .padding(end = 16.dp, bottom = shellBottomPadding + 16.dp),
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
                            FabMenuOptionPill(
                                label = "Checklist",
                                icon = Icons.Default.Checklist,
                                onClick = {
                                    isFabMenuOpen = false
                                    onCreateChecklist()
                                },
                            )
                            FabMenuOptionPill(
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
                        label = "notes_fab_rotation",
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
                                contentDescription = if (isFabMenuOpen) "Tutup menu buat" else "Buat catatan baru",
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
}

@Composable
private fun FabMenuOptionPill(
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

private fun buildTimeGreeting(
    user: AppUser?,
    hour: Int = LocalTime.now().hour,
): String {
    val salutation =
        when (hour) {
            in 4..10 -> "Selamat pagi"
            in 11..14 -> "Selamat siang"
            in 15..17 -> "Selamat sore"
            else -> "Selamat malam"
        }
    if (user == null) return salutation
    val trimmedDisplay = user.displayName.trim()
    val rawName = trimmedDisplay.ifEmpty { user.email.substringBefore("@").trim() }
    val firstName = rawName.substringBefore(" ").trim()
    return if (firstName.isNotEmpty()) "$salutation, $firstName" else salutation
}

@Composable
private fun NotesWorkspaceHeader(
    uiState: NotesUiState,
    isCompact: Boolean,
    isSearchExpanded: Boolean,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelected: (NoteFilter) -> Unit,
    onToggleLayout: () -> Unit,
    onCreateNote: () -> Unit,
    onCreateChecklist: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val currentHour by
        produceState(initialValue = LocalTime.now().hour) {
            while (true) {
                value = LocalTime.now().hour
                delay(60_000L)
            }
        }
    val greetingText = buildTimeGreeting(user = uiState.user, hour = currentHour)
    val summaryText =
        if (uiState.totalChecklistItems > 0) {
            "${uiState.totalActiveNotes} catatan • ${uiState.completedChecklistItems}/${uiState.totalChecklistItems} selesai"
        } else {
            "${uiState.totalActiveNotes} catatan"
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
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = greetingText,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Catatan",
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
                    text = summaryText,
                    style = SpaceBridgeTheme.mono.metricSmall,
                    color = colors.textSecondary,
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
                        contentDescription = if (isSearchExpanded) "Tutup pencarian" else "Cari catatan",
                        tint = if (isSearchExpanded) colors.onPrimaryContainer else colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onToggleLayout,
                    modifier =
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceMuted),
                ) {
                    Icon(
                        imageVector = if (uiState.isGridLayout) Icons.Default.ViewAgenda else Icons.Default.GridView,
                        contentDescription = if (uiState.isGridLayout) "Tampilan daftar" else "Tampilan grid",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (!isCompact) {
                    Button(
                        onClick = onCreateChecklist,
                        shape = CircleShape,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = colors.surfaceMuted,
                                contentColor = colors.textPrimary,
                            ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Checklist,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Checklist", style = MaterialTheme.typography.labelLarge)
                    }

                    Button(
                        onClick = onCreateNote,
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
                        Text("Catatan", style = MaterialTheme.typography.labelLarge)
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
                placeholder = "Cari judul, isi, atau label...",
            )
        }

        AnimatedVisibility(
            visible = !uiState.isOnline,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            OrganicOfflineBanner()
        }

        AnimatedVisibility(
            visible = uiState.errorMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            uiState.errorMessage?.let { msg ->
                OrganicErrorBanner(message = msg)
            }
        }

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            uiState.availableFilters.forEach { filter ->
                OrganicPillChip(
                    label = filter.displayName,
                    selected = filter == uiState.selectedFilter,
                    onClick = { onFilterSelected(filter) },
                )
            }
        }
    }
}

@Composable
private fun NotesEmptyBlock(
    hasFilterOrSearch: Boolean,
    searchQuery: String,
    onResetFilter: () -> Unit,
    onCreateNote: () -> Unit,
) {
    if (hasFilterOrSearch) {
        val message =
            if (searchQuery.isNotBlank()) {
                "Tidak ada hasil untuk \"$searchQuery\"."
            } else {
                "Belum ada catatan di kategori ini."
            }
        OrganicEmptyState(
            icon = Icons.Outlined.Description,
            title = "Tidak ditemukan",
            message = message,
            actionLabel = "Reset Filter",
            onAction = onResetFilter,
        )
    } else {
        OrganicEmptyState(
            icon = Icons.Outlined.Description,
            title = "Belum ada catatan",
            message = "Ketuk tombol + untuk mulai menulis.",
            actionLabel = "Buat Catatan",
            onAction = onCreateNote,
        )
    }
}

@Preview(name = "Notes Mobile Dark", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun NotesMobileDarkPreview() {
    SpaceBridgeAppTheme(isDarkTheme = true) {
        NotesContent(
            uiState = sampleNotesState(),
            onNoteClick = {},
            onCreateNote = {},
            onCreateChecklist = {},
            onSearchQueryChange = {},
            onFilterSelected = {},
            onToggleLayout = {},
            onTogglePin = { _, _ -> },
            onDeleteNote = {},
        )
    }
}

@Preview(name = "Notes Tablet Light", widthDp = 960, heightDp = 640, showBackground = true)
@Composable
private fun NotesTabletLightPreview() {
    SpaceBridgeAppTheme(isDarkTheme = false) {
        NotesContent(
            uiState = sampleNotesState(),
            onNoteClick = {},
            onCreateNote = {},
            onCreateChecklist = {},
            onSearchQueryChange = {},
            onFilterSelected = {},
            onToggleLayout = {},
            onTogglePin = { _, _ -> },
            onDeleteNote = {},
        )
    }
}

private fun sampleNotesState() =
    NotesUiState(
        user = AppUser("1", "Tito Andika", "tito@gmail.com"),
        isLoading = false,
        totalActiveNotes = 3,
        completedChecklistItems = 5,
        totalChecklistItems = 7,
        pinnedNotes =
            listOf(
                Note(
                    id = "1",
                    type = NoteType.CHECKLIST,
                    title = "Agenda Rilis v2.4",
                    pinned = true,
                    labelIds = listOf("Kerja"),
                    items =
                        listOf(
                            ChecklistItem("1", "Audit skema lokal", true),
                            ChecklistItem("2", "Uji sinkronisasi", true),
                            ChecklistItem("3", "Catatan rilis", false),
                        ),
                    updatedAt = Instant.now(),
                ),
                Note(
                    id = "2",
                    type = NoteType.TEXT,
                    title = "Ringkasan Rapat",
                    pinned = true,
                    labelIds = listOf("Kerja"),
                    body = "Klien menyetujui tata letak baru untuk rilis minggu ini.",
                    updatedAt = Instant.now(),
                ),
            ),
        otherNotes =
            listOf(
                Note(
                    id = "3",
                    type = NoteType.CHECKLIST,
                    title = "Belanja Mingguan",
                    labelIds = listOf("Pribadi"),
                    items =
                        listOf(
                            ChecklistItem("4", "Kopi tubruk", true),
                            ChecklistItem("5", "Kertas A4", false),
                        ),
                    updatedAt = Instant.now(),
                ),
            ),
    )
