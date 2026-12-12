package com.example.spacebridgeapp.feature.files.components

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.model.FileCategory
import com.example.spacebridgeapp.core.util.formatFileSize
import com.example.spacebridgeapp.core.util.toDisplayName
import com.example.spacebridgeapp.feature.files.FilesUiState
import com.example.spacebridgeapp.ui.components.OrganicOfflineBanner
import com.example.spacebridgeapp.ui.components.OrganicPillChip
import com.example.spacebridgeapp.ui.components.OrganicSearchField
import com.example.spacebridgeapp.ui.components.OrganicStatusPill
import com.example.spacebridgeapp.ui.theme.CONTROL_DURATION_MS
import com.example.spacebridgeapp.ui.theme.ControlEasing
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme

@Composable
internal fun FilesHeaderBlock(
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
                    if (uiState.isSyncing) {
                        SpinningSyncIcon()
                    } else {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Segarkan",
                            tint = colors.textSecondary,
                        )
                    }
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

        val categories = listOf<FileCategory?>(null) + FileCategory.entries
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            categories.forEach { category ->
                OrganicPillChip(
                    label = category?.toDisplayName() ?: "Semua",
                    selected = uiState.selectedCategory == category,
                    onClick = { onCategorySelected(category) },
                )
            }
        }
    }
}

@Composable
private fun SpinningSyncIcon() {
    val colors = SpaceBridgeTheme.colors
    val infiniteTransition = rememberInfiniteTransition(label = "drive_sync_rot")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(1000, easing = LinearEasing)),
        label = "drive_sync_angle",
    )
    Icon(
        imageVector = Icons.Default.Sync,
        contentDescription = "Menyinkronkan",
        tint = colors.primary,
        modifier = Modifier.rotate(rotation),
    )
}

@Composable
internal fun ActiveUploadCard(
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
