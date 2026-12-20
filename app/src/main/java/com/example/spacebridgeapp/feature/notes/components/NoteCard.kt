package com.example.spacebridgeapp.feature.notes.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.spacebridgeapp.core.model.ChecklistItem
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteType
import com.example.spacebridgeapp.core.util.formatRelativeDateTime
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import com.example.spacebridgeapp.ui.theme.tactilePress
import java.time.Instant

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ModernNoteCard(
    note: Note,
    onClick: () -> Unit,
    onPinClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDeleteClick: (() -> Unit)? = null,
    deleteActionLabel: String = "Hapus",
    secondaryActionLabel: String? = null,
    secondaryActionIcon: ImageVector? = null,
    onSecondaryActionClick: (() -> Unit)? = null,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val interactionSource = remember { MutableInteractionSource() }
    var showMenu by remember { mutableStateOf(false) }

    val isChecklist = note.type == NoteType.CHECKLIST
    val completedCount = note.items.count { it.checked }
    val totalCount = note.items.size
    val displayTitle =
        note.title.ifBlank {
            if (isChecklist) "Daftar Tugas" else "Tanpa Judul"
        }

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .tactilePress(interactionSource)
                .clip(shapes.card)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick,
                    onLongClick = { showMenu = true },
                ),
        shape = shapes.card,
        color = colors.surface,
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (note.pinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Disematkan",
                            tint = colors.primary,
                            modifier =
                                Modifier
                                    .padding(top = 4.dp, end = 2.dp)
                                    .size(14.dp),
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreHoriz,
                                contentDescription = "Opsi catatan",
                                tint = colors.textTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            containerColor = colors.surface,
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (note.pinned) "Lepas sematan" else "Sematkan",
                                        color = colors.textPrimary,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (note.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = null,
                                        tint = colors.primary,
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onPinClick()
                                },
                            )
                            if (secondaryActionLabel != null && onSecondaryActionClick != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = secondaryActionLabel,
                                            color = colors.textPrimary,
                                        )
                                    },
                                    leadingIcon =
                                        secondaryActionIcon?.let { icon ->
                                            {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = null,
                                                    tint = colors.textSecondary,
                                                )
                                            }
                                        },
                                    onClick = {
                                        showMenu = false
                                        onSecondaryActionClick()
                                    },
                                )
                            }
                            if (onDeleteClick != null) {
                                DropdownMenuItem(
                                    text = { Text(deleteActionLabel, color = colors.danger) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = colors.danger,
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onDeleteClick()
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (isChecklist) {
                val previewItems = note.items.take(4)
                if (previewItems.isNotEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        previewItems.forEach { item ->
                            MiniChecklistRow(item = item)
                        }
                        if (note.items.size > 4) {
                            Text(
                                text = "+${note.items.size - 4} lainnya",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textTertiary,
                            )
                        }
                    }
                }
                if (totalCount > 0) {
                    val progress = completedCount.toFloat() / totalCount.toFloat()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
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
                            text = "$completedCount/$totalCount",
                            style = SpaceBridgeTheme.mono.badge,
                            color = colors.textSecondary,
                        )
                    }
                }
            } else if (note.body.isNotBlank()) {
                Text(
                    text = note.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(1.dp))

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
                    Text(
                        text = formatRelativeDateTime(note.updatedAt),
                        style = SpaceBridgeTheme.mono.metricSmall,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (note.labelIds.isNotEmpty()) {
                        Box(
                            modifier =
                                Modifier
                                    .clip(CircleShape)
                                    .background(colors.surfaceMuted)
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = note.labelIds.first(),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (note.hasPendingWrites) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(colors.warning),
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
    }
}

@Composable
private fun MiniChecklistRow(item: ChecklistItem) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(16.dp)
                    .clip(shapes.checkbox)
                    .background(if (item.checked) colors.primary else colors.surfaceMuted)
                    .then(
                        if (!item.checked) {
                            Modifier.border(1.5.dp, colors.borderStrong, shapes.checkbox)
                        } else {
                            Modifier
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            if (item.checked) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = colors.textOnAccent,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        Text(
            text = item.text.ifBlank { "Tugas" },
            style = MaterialTheme.typography.bodySmall,
            color = if (item.checked) colors.textTertiary else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
            modifier = Modifier.weight(1f),
        )
    }
}

@Preview(name = "NoteCard Checklist Dark", widthDp = 220, showBackground = true)
@Composable
private fun NoteCardPreviewDark() {
    SpaceBridgeAppTheme(isDarkTheme = true) {
        Box(modifier = Modifier.background(SpaceBridgeTheme.colors.background).padding(12.dp)) {
            ModernNoteCard(
                note =
                    Note(
                        id = "1",
                        type = NoteType.CHECKLIST,
                        title = "Agenda Rilis",
                        pinned = true,
                        labelIds = listOf("Kerja"),
                        items =
                            listOf(
                                ChecklistItem("a", "Audit skema lokal", true),
                                ChecklistItem("b", "Uji sinkronisasi", false),
                                ChecklistItem("c", "Catatan rilis", false),
                            ),
                        updatedAt = Instant.now(),
                    ),
                onClick = {},
                onPinClick = {},
                onDeleteClick = {},
            )
        }
    }
}
