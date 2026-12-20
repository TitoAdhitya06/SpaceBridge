package com.example.spacebridgeapp.feature.files.components

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.util.formatFileSize
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

internal const val IMAGE_PREVIEW_MAX_EDGE_PX = 2048
private const val MIN_ZOOM_SCALE = 1f
private const val DOUBLE_TAP_ZOOM_SCALE = 2.5f
private const val MAX_ZOOM_SCALE = 4f

private sealed interface ImageLoadState {
    data object Loading : ImageLoadState

    data class Ready(
        val bitmap: ImageBitmap,
    ) : ImageLoadState

    data object Error : ImageLoadState
}

@Composable
fun ImagePreviewDialog(
    file: DriveFile,
    uri: Uri,
    onDismiss: () -> Unit,
    onOpenExternally: () -> Unit,
) {
    val context = LocalContext.current
    val colors = SpaceBridgeTheme.colors
    var loadState by remember(uri) { mutableStateOf<ImageLoadState>(ImageLoadState.Loading) }
    var showControls by remember(uri) { mutableStateOf(true) }
    var scale by remember(uri) { mutableFloatStateOf(MIN_ZOOM_SCALE) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(uri) {
        loadState = ImageLoadState.Loading
        loadState =
            try {
                ImageLoadState.Ready(decodePreviewImageBitmap(context, uri, IMAGE_PREVIEW_MAX_EDGE_PX))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                ImageLoadState.Error
            }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A0D0B)),
        ) {
            when (val current = loadState) {
                ImageLoadState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            modifier = Modifier.size(36.dp),
                            strokeWidth = 3.dp,
                        )
                    }
                }

                is ImageLoadState.Ready -> {
                    ZoomablePreviewImage(
                        bitmap = current.bitmap,
                        contentDescription = file.name,
                        scale = scale,
                        offset = offset,
                        onScaleAndOffsetChange = { nextScale, nextOffset ->
                            scale = nextScale
                            offset = nextOffset
                        },
                        onToggleControls = { showControls = !showControls },
                    )
                }

                ImageLoadState.Error -> {
                    ImagePreviewErrorContent(
                        onOpenExternally = onOpenExternally,
                    )
                }
            }

            AnimatedVisibility(
                visible = showControls || loadState !is ImageLoadState.Ready,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                ImagePreviewTopBar(
                    fileName = file.name,
                    sizeText = formatFileSize(file.sizeBytes),
                    onDismiss = onDismiss,
                    onOpenExternally = onOpenExternally,
                )
            }

            AnimatedVisibility(
                visible = showControls && loadState is ImageLoadState.Ready && scale > 1.05f,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .clickable {
                                scale = MIN_ZOOM_SCALE
                                offset = Offset.Zero
                            },
                ) {
                    Text(
                        text = "${String.format(Locale.US, "%.1f", scale)}x • Reset",
                        style = SpaceBridgeTheme.mono.metricSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomablePreviewImage(
    bitmap: ImageBitmap,
    contentDescription: String,
    scale: Float,
    offset: Offset,
    onScaleAndOffsetChange: (Float, Offset) -> Unit,
    onToggleControls: () -> Unit,
) {
    val density = LocalDensity.current
    val currentScale by rememberUpdatedState(scale)
    val currentOffset by rememberUpdatedState(offset)
    val currentOnScaleAndOffsetChange by rememberUpdatedState(onScaleAndOffsetChange)
    val currentOnToggleControls by rememberUpdatedState(onToggleControls)

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .pointerInput(bitmap, containerWidthPx, containerHeightPx) {
                        detectTapGestures(
                            onTap = { currentOnToggleControls() },
                            onDoubleTap = { tapOffset ->
                                if (currentScale > 1.05f) {
                                    currentOnScaleAndOffsetChange(MIN_ZOOM_SCALE, Offset.Zero)
                                } else {
                                    val targetScale = DOUBLE_TAP_ZOOM_SCALE
                                    val centerOffset = Offset(containerWidthPx / 2f, containerHeightPx / 2f)
                                    val desiredOffset = (centerOffset - tapOffset) * (targetScale - 1f)
                                    val clamped =
                                        clampPreviewOffset(
                                            offset = desiredOffset,
                                            scale = targetScale,
                                            containerWidth = containerWidthPx,
                                            containerHeight = containerHeightPx,
                                        )
                                    currentOnScaleAndOffsetChange(targetScale, clamped)
                                }
                            },
                        )
                    }.pointerInput(bitmap, containerWidthPx, containerHeightPx) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (currentScale * zoom).coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
                            val nextOffset =
                                if (nextScale <= 1.01f) {
                                    Offset.Zero
                                } else {
                                    clampPreviewOffset(
                                        offset = currentOffset + pan,
                                        scale = nextScale,
                                        containerWidth = containerWidthPx,
                                        containerHeight = containerHeightPx,
                                    )
                                }
                            currentOnScaleAndOffsetChange(nextScale, nextOffset)
                        }
                    },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
            )
        }
    }
}

@Composable
private fun ImagePreviewTopBar(
    fileName: String,
    sizeText: String,
    onDismiss: () -> Unit,
    onOpenExternally: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors =
                            listOf(
                                Color.Black.copy(alpha = 0.82f),
                                Color.Black.copy(alpha = 0.36f),
                                Color.Transparent,
                            ),
                    ),
                ).statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Tutup pratinjau",
                tint = Color.White,
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = fileName,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sizeText,
                style = SpaceBridgeTheme.mono.metricSmall,
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(onClick = onOpenExternally) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Buka di aplikasi lain",
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun ImagePreviewErrorContent(onOpenExternally: () -> Unit) {
    val colors = SpaceBridgeTheme.colors
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Default.BrokenImage,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Pratinjau gambar tidak dapat dimuat",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Format berkas mungkin tidak didukung atau rusak. Coba buka lewat aplikasi lain di perangkat.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onOpenExternally,
            shape = RoundedCornerShape(12.dp),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.textOnAccent,
                ),
        ) {
            Text(text = "Buka di aplikasi lain")
        }
    }
}

private fun clampPreviewOffset(
    offset: Offset,
    scale: Float,
    containerWidth: Float,
    containerHeight: Float,
): Offset {
    val maxX = ((containerWidth * (scale - 1f)) / 2f).coerceAtLeast(0f)
    val maxY = ((containerHeight * (scale - 1f)) / 2f).coerceAtLeast(0f)
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY),
    )
}

internal fun calculateDownsampledSize(
    width: Int,
    height: Int,
    maxEdgePx: Int = IMAGE_PREVIEW_MAX_EDGE_PX,
): Pair<Int, Int> {
    if (width <= 0 || height <= 0 || maxEdgePx <= 0) return width to height
    val longest = maxOf(width, height)
    if (longest <= maxEdgePx) return width to height
    val ratio = maxEdgePx.toDouble() / longest.toDouble()
    val targetWidth = (width * ratio).roundToInt().coerceIn(1, maxEdgePx)
    val targetHeight = (height * ratio).roundToInt().coerceIn(1, maxEdgePx)
    return targetWidth to targetHeight
}

private suspend fun decodePreviewImageBitmap(
    context: Context,
    uri: Uri,
    maxEdgePx: Int = IMAGE_PREVIEW_MAX_EDGE_PX,
): ImageBitmap =
    withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap =
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val (targetWidth, targetHeight) =
                    calculateDownsampledSize(
                        width = info.size.width,
                        height = info.size.height,
                        maxEdgePx = maxEdgePx,
                    )
                if (targetWidth != info.size.width || targetHeight != info.size.height) {
                    decoder.setTargetSize(targetWidth, targetHeight)
                }
            }
        bitmap.asImageBitmap()
    }
