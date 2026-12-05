package com.example.spacebridgeapp.feature.editor.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.spacebridgeapp.core.model.ChecklistItem
import com.example.spacebridgeapp.ui.components.OrganicInsetDivider
import com.example.spacebridgeapp.ui.components.OrganicSurfaceGroup
import com.example.spacebridgeapp.ui.theme.CONTROL_DURATION_MS
import com.example.spacebridgeapp.ui.theme.ControlEasing
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme

@Composable
fun ChecklistSection(
    items: List<ChecklistItem>,
    focusedItemId: String?,
    onItemTextChange: (itemId: String, text: String) -> Unit,
    onToggleItem: (itemId: String) -> Unit,
    onDeleteItem: (itemId: String) -> Unit,
    onAddItem: (text: String, afterIndex: Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SpaceBridgeTheme.colors
    val completedItems = remember(items) { items.filter { it.checked } }
    val activeItems = remember(items) { items.filter { !it.checked } }
    val totalCount = items.size
    val completedCount = completedItems.size
    val rawProgress = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f
    val progress by animateFloatAsState(
        targetValue = rawProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
        label = "checklist_progress",
    )
    val percentage = (rawProgress * 100).toInt()

    var isCompletedExpanded by remember { mutableStateOf(true) }
    var quickAddText by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (totalCount > 0) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$completedCount dari $totalCount selesai",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = "$percentage%",
                        style = SpaceBridgeTheme.mono.metricSmall,
                        color = colors.primary,
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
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

        OrganicSurfaceGroup {
            activeItems.forEachIndexed { index, item ->
                ActiveChecklistItemRow(
                    item = item,
                    isFocused = item.id == focusedItemId,
                    onTextChange = { newText -> onItemTextChange(item.id, newText) },
                    onToggle = { onToggleItem(item.id) },
                    onDelete = { onDeleteItem(item.id) },
                    onEnterPressed = { onAddItem("", index) },
                    onBackspaceOnEmpty = { onDeleteItem(item.id) },
                )
                OrganicInsetDivider(startPadding = 52.dp)
            }

            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                BasicTextField(
                    value = quickAddText,
                    onValueChange = { quickAddText = it },
                    modifier = Modifier.weight(1f),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.primary),
                    singleLine = true,
                    keyboardOptions =
                        KeyboardOptions(
                            imeAction = ImeAction.Done,
                            capitalization = KeyboardCapitalization.Sentences,
                        ),
                    keyboardActions =
                        KeyboardActions(
                            onDone = {
                                if (quickAddText.isNotBlank()) {
                                    onAddItem(quickAddText.trim(), null)
                                    quickAddText = ""
                                }
                            },
                        ),
                    decorationBox = { innerTextField ->
                        if (quickAddText.isEmpty()) {
                            Text(
                                text = "Tambah item...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textTertiary,
                            )
                        }
                        innerTextField()
                    },
                )
                if (quickAddText.isNotBlank()) {
                    Box(
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .background(colors.primary)
                                .clickable {
                                    onAddItem(quickAddText.trim(), null)
                                    quickAddText = ""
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
        }

        if (completedItems.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(SpaceBridgeTheme.shapes.inner)
                            .clickable { isCompletedExpanded = !isCompletedExpanded }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isCompletedExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Selesai (${completedItems.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textSecondary,
                        )
                    }
                }

                AnimatedVisibility(
                    visible = isCompletedExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    OrganicSurfaceGroup(containerColor = colors.surfaceMuted) {
                        completedItems.forEachIndexed { idx, item ->
                            CompletedChecklistItemRow(
                                item = item,
                                onToggle = { onToggleItem(item.id) },
                                onDelete = { onDeleteItem(item.id) },
                            )
                            if (idx < completedItems.lastIndex) {
                                OrganicInsetDivider(startPadding = 52.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveChecklistItemRow(
    item: ChecklistItem,
    isFocused: Boolean,
    onTextChange: (String) -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onEnterPressed: () -> Unit,
    onBackspaceOnEmpty: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isFocused) {
        if (isFocused) {
            focusRequester.requestFocus()
        }
    }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(shapes.inner)
                    .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(20.dp)
                        .clip(shapes.checkbox)
                        .border(1.5.dp, colors.borderStrong, shapes.checkbox),
            )
        }

        BasicTextField(
            value = item.text,
            onValueChange = onTextChange,
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            if (keyEvent.key == Key.Enter) {
                                onEnterPressed()
                                true
                            } else if (keyEvent.key == Key.Backspace && item.text.isEmpty()) {
                                onBackspaceOnEmpty()
                                true
                            } else {
                                false
                            }
                        } else {
                            false
                        }
                    },
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
            cursorBrush = SolidColor(colors.primary),
            singleLine = true,
            keyboardOptions =
                KeyboardOptions(
                    imeAction = ImeAction.Next,
                    capitalization = KeyboardCapitalization.Sentences,
                ),
            keyboardActions = KeyboardActions(onNext = { onEnterPressed() }),
            decorationBox = { innerTextField ->
                if (item.text.isEmpty()) {
                    Text(
                        text = "Tulis tugas...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textTertiary,
                    )
                }
                innerTextField()
            },
        )

        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(38.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Hapus item",
                tint = colors.textTertiary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun CompletedChecklistItemRow(
    item: ChecklistItem,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(shapes.inner)
                    .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(20.dp)
                        .clip(shapes.checkbox)
                        .background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = colors.textOnAccent,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        Text(
            text = item.text.ifBlank { "Tugas" },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textTertiary,
            textDecoration = TextDecoration.LineThrough,
            modifier = Modifier.weight(1f),
        )

        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(38.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Hapus item",
                tint = colors.textTertiary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Preview(name = "Checklist Section Dark", widthDp = 390, showBackground = true)
@Composable
private fun ChecklistSectionPreview() {
    SpaceBridgeAppTheme(isDarkTheme = true) {
        Box(modifier = Modifier.background(SpaceBridgeTheme.colors.background).padding(16.dp)) {
            ChecklistSection(
                items =
                    listOf(
                        ChecklistItem("1", "Audit skema lokal", true),
                        ChecklistItem("2", "Uji sinkronisasi offline", false),
                    ),
                focusedItemId = null,
                onItemTextChange = { _, _ -> },
                onToggleItem = {},
                onDeleteItem = {},
                onAddItem = { _, _ -> },
            )
        }
    }
}
