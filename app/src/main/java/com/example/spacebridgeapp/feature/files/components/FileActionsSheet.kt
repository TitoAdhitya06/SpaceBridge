package com.example.spacebridgeapp.feature.files.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.model.FileCategory
import com.example.spacebridgeapp.core.util.formatFileSize
import com.example.spacebridgeapp.core.util.formatRelativeDateTime
import com.example.spacebridgeapp.ui.components.OrganicInsetDivider
import com.example.spacebridgeapp.ui.components.OrganicSurfaceGroup
import com.example.spacebridgeapp.ui.theme.SpaceBridgeColorScheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileActionsSheet(
    file: DriveFile,
    onDismiss: () -> Unit,
    onPreview: () -> Unit,
    onOpenInDrive: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val iconMeta = getFileVisualMeta(file.category, file.mimeType, colors)
    val sizeText = formatFileSize(file.sizeBytes)
    val dateText = formatRelativeDateTime(file.createdAt)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = shapes.sheet,
        containerColor = colors.surface,
        dragHandle = {
            Box(
                modifier =
                    Modifier
                        .padding(top = 12.dp, bottom = 6.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(colors.borderStrong),
            )
        },
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(44.dp)
                                .clip(shapes.inner)
                                .background(iconMeta.backgroundColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = iconMeta.icon,
                            contentDescription = null,
                            tint = iconMeta.iconColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$sizeText • $dateText",
                            style = SpaceBridgeTheme.mono.metricSmall,
                            color = colors.textSecondary,
                        )
                    }
                }

                OrganicSurfaceGroup(containerColor = colors.surfaceMuted) {
                    FileActionRow(
                        icon = Icons.Default.Visibility,
                        title = "Buka berkas",
                        onClick = onPreview,
                    )
                    OrganicInsetDivider(startPadding = 52.dp)
                    FileActionRow(
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        iconTint = colors.primary,
                        title = "Buka di Google Drive",
                        enabled = !file.webViewLink.isNullOrBlank(),
                        onClick = onOpenInDrive,
                    )
                    OrganicInsetDivider(startPadding = 52.dp)
                    FileActionRow(
                        icon = Icons.Default.FileDownload,
                        title = "Simpan ke Download",
                        onClick = onDownload,
                    )
                    OrganicInsetDivider(startPadding = 52.dp)
                    FileActionRow(
                        icon = Icons.Default.Edit,
                        title = "Ganti nama",
                        onClick = onRename,
                    )
                    OrganicInsetDivider(startPadding = 52.dp)
                    FileActionRow(
                        icon = Icons.Default.Link,
                        title = "Bagikan tautan",
                        onClick = onShare,
                    )
                }

                Surface(
                    shape = shapes.card,
                    color = colors.dangerContainer,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(shapes.card)
                            .clickable(onClick = onDelete),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = colors.danger,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Pindahkan ke Sampah",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.danger,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun FileActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    iconTint: Color = SpaceBridgeTheme.colors.textPrimary,
    enabled: Boolean = true,
) {
    val colors = SpaceBridgeTheme.colors
    val alpha = if (enabled) 1f else 0.4f

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint.copy(alpha = alpha),
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary.copy(alpha = alpha),
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = colors.textTertiary.copy(alpha = alpha),
            modifier = Modifier.size(18.dp),
        )
    }
}

data class FileVisualMeta(
    val icon: ImageVector,
    val iconColor: Color,
    val backgroundColor: Color,
)

fun getFileVisualMeta(
    category: FileCategory,
    mimeType: String,
    colors: SpaceBridgeColorScheme,
): FileVisualMeta =
    when (category) {
        FileCategory.DOCUMENT -> {
            if (mimeType.contains("pdf", ignoreCase = true)) {
                FileVisualMeta(
                    icon = Icons.Default.PictureAsPdf,
                    iconColor = colors.danger,
                    backgroundColor = colors.dangerContainer,
                )
            } else {
                FileVisualMeta(
                    icon = Icons.Default.Description,
                    iconColor = colors.info,
                    backgroundColor = colors.infoContainer,
                )
            }
        }
        FileCategory.SPREADSHEET ->
            FileVisualMeta(
                icon = Icons.Default.TableChart,
                iconColor = colors.success,
                backgroundColor = colors.successContainer,
            )
        FileCategory.IMAGE ->
            FileVisualMeta(
                icon = Icons.Default.Image,
                iconColor = colors.warning,
                backgroundColor = colors.warningContainer,
            )
        FileCategory.OTHER ->
            FileVisualMeta(
                icon = Icons.AutoMirrored.Filled.InsertDriveFile,
                iconColor = colors.textSecondary,
                backgroundColor = colors.surfaceMuted,
            )
    }
