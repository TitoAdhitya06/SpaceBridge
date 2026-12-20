package com.example.spacebridgeapp.feature.vault.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.spacebridgeapp.core.data.vault.VaultCrypto
import com.example.spacebridgeapp.ui.theme.CONTROL_DURATION_MS
import com.example.spacebridgeapp.ui.theme.ControlEasing
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import com.example.spacebridgeapp.ui.theme.tactilePress
import kotlin.math.roundToInt

@Composable
fun PinPadView(
    pinLength: Int,
    errorSignal: Int,
    isError: Boolean,
    enabled: Boolean,
    onDigitClick: (Char) -> Unit,
    onBackspaceClick: () -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SpaceBridgeTheme.colors
    val haptic = LocalHapticFeedback.current
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(errorSignal) {
        if (errorSignal > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val offsets = listOf(-18f, 18f, -12f, 12f, -6f, 6f, 0f)
            offsets.forEach { target ->
                shakeOffset.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 36),
                )
            }
        }
    }

    Column(
        modifier = modifier.widthIn(max = 310.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier =
                Modifier.offset {
                    IntOffset(shakeOffset.value.roundToInt(), 0)
                },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(VaultCrypto.PIN_LENGTH) { index ->
                val filled = index < pinLength
                val dotColor by animateColorAsState(
                    targetValue =
                        when {
                            isError -> colors.danger
                            filled -> colors.primary
                            else -> colors.surfaceMuted
                        },
                    animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
                    label = "pin_dot_color_$index",
                )
                val dotScale by animateFloatAsState(
                    targetValue = if (filled) 1.15f else 1f,
                    animationSpec =
                        spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    label = "pin_dot_scale_$index",
                )
                Box(
                    modifier =
                        Modifier
                            .size(14.dp)
                            .graphicsLayer {
                                scaleX = dotScale
                                scaleY = dotScale
                            }.clip(CircleShape)
                            .background(dotColor),
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        val rows =
            listOf(
                listOf('1', '2', '3'),
                listOf('4', '5', '6'),
                listOf('7', '8', '9'),
            )

        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
        ) {
            rows.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.forEach { digit ->
                        PinDigitButton(
                            digit = digit,
                            enabled = enabled,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDigitClick(digit)
                            },
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = enabled && pinLength > 0,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onClearClick()
                                },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (pinLength > 0) {
                        Text(
                            text = "Hapus",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                        )
                    }
                }

                PinDigitButton(
                    digit = '0',
                    enabled = enabled,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDigitClick('0')
                    },
                )

                val backspaceInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier =
                        Modifier
                            .size(68.dp)
                            .tactilePress(backspaceInteraction, enabled = enabled && pinLength > 0)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = backspaceInteraction,
                                indication = ripple(),
                                enabled = enabled && pinLength > 0,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onBackspaceClick()
                                },
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Backspace,
                        contentDescription = "Hapus satu digit",
                        tint = if (pinLength > 0 && enabled) colors.textPrimary else colors.textDisabled,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PinDigitButton(
    digit: Char,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier =
            Modifier
                .size(68.dp)
                .tactilePress(interactionSource, enabled = enabled, pressedScale = 0.94f)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    enabled = enabled,
                    onClick = onClick,
                ),
        shape = CircleShape,
        color = colors.surface,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit.toString(),
                style =
                    MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                color = if (enabled) colors.textPrimary else colors.textDisabled,
            )
        }
    }
}
