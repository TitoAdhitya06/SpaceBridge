package com.example.spacebridgeapp.feature.vault.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.example.spacebridgeapp.ui.theme.CONTROL_DURATION_MS
import com.example.spacebridgeapp.ui.theme.ControlEasing
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import kotlinx.coroutines.launch

/**
 * Menggambar ikon gembok vektor yang beranimasi halus dari posisi terbuka (progress = 0f)
 * menuju posisi terkunci (progress = 1f), lengkap dengan cincin progres melingkar.
 */
@Composable
fun AnimatedVaultPadlock(
    lockProgress: Float,
    modifier: Modifier = Modifier,
    isReady: Boolean = lockProgress >= 1f,
) {
    val colors = SpaceBridgeTheme.colors
    val clampedProgress = lockProgress.coerceIn(0f, 1f)

    val badgeColor by animateColorAsState(
        targetValue = if (isReady) colors.primaryContainer else colors.surfaceMuted,
        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
        label = "vault_padlock_badge",
    )
    val strokeColor by animateColorAsState(
        targetValue = if (isReady) colors.primary else colors.textSecondary,
        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
        label = "vault_padlock_stroke",
    )
    val ringColor by animateColorAsState(
        targetValue = if (isReady) colors.primary else colors.primary.copy(alpha = 0.65f),
        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
        label = "vault_padlock_ring",
    )
    val popScale by animateFloatAsState(
        targetValue = if (isReady) 1.08f else 0.94f + (0.06f * clampedProgress),
        animationSpec =
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        label = "vault_padlock_scale",
    )

    Canvas(
        modifier =
            modifier
                .size(48.dp)
                .graphicsLayer {
                    scaleX = popScale
                    scaleY = popScale
                },
    ) {
        val diameter = size.minDimension
        val radius = diameter / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        // Latar bulat tonal
        drawCircle(
            color = badgeColor,
            radius = radius - 2.dp.toPx(),
            center = center,
        )

        // Cincin progres di tepi lingkaran
        val ringStroke = 2.dp.toPx()
        val ringInset = ringStroke / 2f
        drawArc(
            color = ringColor,
            startAngle = -90f,
            sweepAngle = 360f * clampedProgress,
            useCenter = false,
            topLeft = Offset(ringInset, ringInset),
            size = Size(diameter - ringStroke, diameter - ringStroke),
            style = Stroke(width = ringStroke, cap = StrokeCap.Round),
        )

        // Dimensi badan gembok dan shackle
        val strokeWidth = 2.1.dp.toPx()
        val bodyWidth = diameter * 0.42f
        val bodyHeight = diameter * 0.30f
        val bodyLeft = center.x - bodyWidth / 2f
        val bodyTop = center.y + diameter * 0.01f

        val shackleRadius = bodyWidth * 0.31f
        val shackleLeft = center.x - shackleRadius
        val shackleRight = center.x + shackleRadius
        val shackleClosedBottom = bodyTop + strokeWidth * 0.25f

        // Saat progress = 0 (terbuka), shackle terangkat ke atas dan sedikit memutar terbuka.
        // Saat progress = 1 (terkunci), shackle turun rapat masuk ke badan gembok.
        val openAmount = 1f - clampedProgress
        val liftOffsetY = openAmount * (diameter * 0.09f)
        val openRotationDeg = openAmount * 26f
        val shackleTopY = bodyTop - shackleRadius * 1.45f - liftOffsetY

        val shacklePath =
            Path().apply {
                val leftLegBottom = shackleClosedBottom - (openAmount * diameter * 0.08f)
                moveTo(shackleLeft, leftLegBottom)
                lineTo(shackleLeft, shackleTopY + shackleRadius)
                arcTo(
                    rect =
                        Rect(
                            left = shackleLeft,
                            top = shackleTopY,
                            right = shackleRight,
                            bottom = shackleTopY + shackleRadius * 2f,
                        ),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo = false,
                )
                lineTo(shackleRight, shackleClosedBottom)
            }

        withTransform({
            rotate(
                degrees = openRotationDeg,
                pivot = Offset(shackleRight, shackleClosedBottom),
            )
        }) {
            drawPath(
                path = shacklePath,
                color = strokeColor,
                style =
                    Stroke(
                        width = strokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
            )
        }

        // Badan gembok
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx()),
            style =
                Stroke(
                    width = strokeWidth,
                    join = StrokeJoin.Round,
                ),
        )

        // Lubang kunci di tengah badan gembok
        drawCircle(
            color = strokeColor,
            radius = strokeWidth * 0.65f,
            center = Offset(center.x, bodyTop + bodyHeight * 0.46f),
        )
        drawLine(
            color = strokeColor,
            start = Offset(center.x, bodyTop + bodyHeight * 0.50f),
            end = Offset(center.x, bodyTop + bodyHeight * 0.72f),
            strokeWidth = strokeWidth * 0.75f,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Pembungkus daftar catatan untuk menangkap gestur tarik ke bawah dari posisi scroll teratas
 * guna membuka akses catatan tersembunyi.
 */
@Composable
fun VaultPullToOpenContainer(
    onTriggerOpenVault: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val triggerThresholdPx = with(density) { 112.dp.toPx() }
    val maxPullPx = with(density) { 156.dp.toPx() }
    val pullOffsetPx = remember { Animatable(0f) }
    var hasTriggeredHaptic by remember { mutableStateOf(false) }

    val progress = (pullOffsetPx.value / triggerThresholdPx).coerceIn(0f, 1f)
    val isReady = progress >= 1f

    LaunchedEffect(isReady) {
        if (isReady && !hasTriggeredHaptic) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            hasTriggeredHaptic = true
        } else if (!isReady && pullOffsetPx.value < triggerThresholdPx * 0.65f) {
            hasTriggeredHaptic = false
        }
    }

    val nestedScrollConnection =
        remember(enabled, triggerThresholdPx, maxPullPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (!enabled || source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y < 0f && pullOffsetPx.value > 0f) {
                        val next = (pullOffsetPx.value + available.y * 0.65f).coerceAtLeast(0f)
                        val consumedY = (next - pullOffsetPx.value) / 0.65f
                        scope.launch { pullOffsetPx.snapTo(next) }
                        return Offset(0f, consumedY)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (!enabled || source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y > 0f) {
                        val dragFactor = 0.48f
                        val next = (pullOffsetPx.value + available.y * dragFactor).coerceIn(0f, maxPullPx)
                        scope.launch { pullOffsetPx.snapTo(next) }
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (pullOffsetPx.value > 0f) {
                        val shouldOpen = enabled && pullOffsetPx.value >= triggerThresholdPx
                        pullOffsetPx.animateTo(
                            targetValue = 0f,
                            animationSpec =
                                spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                        )
                        hasTriggeredHaptic = false
                        if (shouldOpen) {
                            onTriggerOpenVault()
                        }
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

    val currentPullDp = with(density) { pullOffsetPx.value.toDp() }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection),
    ) {
        if (pullOffsetPx.value > 2f) {
            val revealAlpha = (progress * 1.35f).coerceIn(0f, 1f)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(currentPullDp.coerceAtLeast(0.dp))
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 24.dp)
                        .graphicsLayer { alpha = revealAlpha },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AnimatedVaultPadlock(
                    lockProgress = progress,
                    isReady = isReady,
                )
                if (currentPullDp >= 64.dp) {
                    Text(
                        text =
                            if (isReady) {
                                "Lepas untuk membuka catatan tersembunyi"
                            } else {
                                "Tarik ke bawah untuk catatan tersembunyi"
                            },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isReady) colors.primary else colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = pullOffsetPx.value
                    },
        ) {
            content()
        }
    }
}
