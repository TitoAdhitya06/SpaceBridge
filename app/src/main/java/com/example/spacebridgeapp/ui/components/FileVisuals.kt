package com.example.spacebridgeapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.spacebridgeapp.core.model.FileCategory
import com.example.spacebridgeapp.ui.theme.SpaceBridgeColorScheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme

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

@Composable
fun FileTypeIconBadge(
    category: FileCategory,
    mimeType: String,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 21.dp,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val meta = getFileVisualMeta(category, mimeType, colors)

    Box(
        modifier =
            modifier
                .size(size)
                .clip(shapes.inner)
                .background(meta.backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = meta.icon,
            contentDescription = null,
            tint = meta.iconColor,
            modifier = Modifier.size(iconSize),
        )
    }
}
