package com.example.spacebridgeapp.feature.vault.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import kotlinx.coroutines.delay
import kotlin.math.hypot

/**
 * Mengembalikan node perantara (jika ada) di antara dua titik pada grid pola 3x3
 * agar garis lurus yang melewati titik tengah otomatis terhubung.
 */
internal fun intermediatePatternNode(
    from: Int,
    to: Int,
): Int? {
    val r1 = from / 3
    val c1 = from % 3
    val r2 = to / 3
    val c2 = to % 3
    val dr = r2 - r1
    val dc = c2 - c1
    if (dr % 2 == 0 && dc % 2 == 0 && (dr != 0 || dc != 0)) {
        val midRow = (r1 + r2) / 2
        val midCol = (c1 + c2) / 2
        return midRow * 3 + midCol
    }
    return null
}

@Composable
fun PatternLockView(
    enabled: Boolean,
    isError: Boolean,
    resetSignal: Int,
    onPatternComplete: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SpaceBridgeTheme.colors
    val haptic = LocalHapticFeedback.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnComplete by rememberUpdatedState(onPatternComplete)

    val selectedNodes = remember { mutableStateListOf<Int>() }
    var currentTouch by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(resetSignal) {
        if (resetSignal > 0) {
            selectedNodes.clear()
            currentTouch = null
        }
    }

    LaunchedEffect(isError, selectedNodes.size) {
        if (isError && selectedNodes.isNotEmpty() && currentTouch == null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(550L)
            selectedNodes.clear()
        }
    }

    val activeLineColor = if (isError) colors.danger else colors.primary
    val activeHaloColor = if (isError) colors.dangerContainer else colors.primaryContainer
    val inactiveDotColor = if (enabled) colors.textTertiary else colors.textDisabled
    val inactiveRingColor = colors.surfaceMuted

    Canvas(
        modifier =
            modifier
                .sizeIn(maxWidth = 280.dp, maxHeight = 280.dp)
                .aspectRatio(1f)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentEnabled) return@awaitEachGesture

                        val cellW = size.width / 3f
                        val cellH = size.height / 3f
                        val hitRadius = minOf(cellW, cellH) * 0.34f

                        fun nodeCenter(index: Int): Offset =
                            Offset(
                                x = (index % 3) * cellW + cellW / 2f,
                                y = (index / 3) * cellH + cellH / 2f,
                            )

                        fun hitTest(point: Offset): Int? {
                            for (i in 0 until 9) {
                                val c = nodeCenter(i)
                                if (hypot(point.x - c.x, point.y - c.y) <= hitRadius) {
                                    return i
                                }
                            }
                            return null
                        }

                        fun appendNode(node: Int) {
                            if (selectedNodes.contains(node)) return
                            val last = selectedNodes.lastOrNull()
                            if (last != null) {
                                val mid = intermediatePatternNode(last, node)
                                if (mid != null && !selectedNodes.contains(mid)) {
                                    selectedNodes.add(mid)
                                }
                            }
                            selectedNodes.add(node)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        selectedNodes.clear()
                        currentTouch = down.position
                        hitTest(down.position)?.let { appendNode(it) }
                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            currentTouch = change.position
                            hitTest(change.position)?.let { appendNode(it) }
                            change.consume()
                        }

                        currentTouch = null
                        if (selectedNodes.isNotEmpty()) {
                            currentOnComplete(selectedNodes.toList())
                        }
                    }
                },
    ) {
        val cellW = size.width / 3f
        val cellH = size.height / 3f
        val centers =
            List(9) { index ->
                Offset(
                    x = (index % 3) * cellW + cellW / 2f,
                    y = (index / 3) * cellH + cellH / 2f,
                )
            }

        // Garis penghubung antar titik terpilih
        if (selectedNodes.size >= 2) {
            for (i in 0 until selectedNodes.lastIndex) {
                drawLine(
                    color = activeLineColor.copy(alpha = 0.85f),
                    start = centers[selectedNodes[i]],
                    end = centers[selectedNodes[i + 1]],
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        // Garis aktif mengikuti jari
        val touch = currentTouch
        val lastNode = selectedNodes.lastOrNull()
        if (touch != null && lastNode != null) {
            drawLine(
                color = activeLineColor.copy(alpha = 0.5f),
                start = centers[lastNode],
                end = touch,
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // 9 titik grid
        val haloRadius = 22.dp.toPx()
        val baseDotRadius = 6.dp.toPx()
        val activeDotRadius = 8.dp.toPx()

        for (i in 0 until 9) {
            val center = centers[i]
            val isSelected = selectedNodes.contains(i)
            if (isSelected) {
                drawCircle(
                    color = activeHaloColor,
                    radius = haloRadius,
                    center = center,
                )
                drawCircle(
                    color = activeLineColor,
                    radius = haloRadius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = activeLineColor,
                    radius = activeDotRadius,
                    center = center,
                )
            } else {
                drawCircle(
                    color = inactiveRingColor,
                    radius = 18.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    color = inactiveDotColor,
                    radius = baseDotRadius,
                    center = center,
                )
            }
        }
    }
}
