package com.example.spacebridgeapp.feature.files.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.model.FileStatus
import com.example.spacebridgeapp.core.util.formatFileSize
import com.example.spacebridgeapp.core.util.formatRelativeDateTime
import com.example.spacebridgeapp.ui.components.FileTypeIconBadge
import com.example.spacebridgeapp.ui.components.OrganicInsetDivider
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme

@Composable
internal fun CompactGroupedFileRow(
    file: DriveFile,
    uploadProgress: Float?,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    onRetryUpload: () -> Unit,
    onCancelUpload: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val topRadius = if (isFirst) 18.dp else 0.dp
    val bottomRadius = if (isLast) 18.dp else 0.dp
    val shape =
        RoundedCornerShape(
            topStart = topRadius,
            topEnd = topRadius,
            bottomStart = bottomRadius,
            bottomEnd = bottomRadius,
        )

    Surface(
        shape = shape,
        color = colors.surface,
        shadowElevation = if (colors.isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            FileRowContent(
                file = file,
                uploadProgress = uploadProgress,
                onClick = onClick,
                onMoreClick = onMoreClick,
                onRetryUpload = onRetryUpload,
                onCancelUpload = onCancelUpload,
            )
            if (!isLast) {
                OrganicInsetDivider(startPadding = 68.dp)
            }
        }
    }
}

@Composable
internal fun FileRowContent(
    file: DriveFile,
    uploadProgress: Float?,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    onRetryUpload: () -> Unit,
    onCancelUpload: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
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
            FileTypeIconBadge(
                category = file.category,
                mimeType = file.mimeType,
                size = 42.dp,
                iconSize = 21.dp,
            )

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
