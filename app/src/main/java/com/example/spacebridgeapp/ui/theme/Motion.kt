package com.example.spacebridgeapp.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

val ControlEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
val SheetEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

const val TACTILE_PRESS_MS = 100
const val CONTROL_DURATION_MS = 160
const val PANEL_ENTER_MS = 220
const val PANEL_EXIT_MS = 140

fun Modifier.tactilePress(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
): Modifier =
    composed {
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (enabled && isPressed) pressedScale else 1f,
            animationSpec = tween(durationMillis = TACTILE_PRESS_MS, easing = ControlEasing),
            label = "tactile_press_scale",
        )
        graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    }
