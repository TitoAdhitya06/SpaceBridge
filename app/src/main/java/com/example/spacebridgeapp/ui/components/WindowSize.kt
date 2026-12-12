package com.example.spacebridgeapp.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class SpaceBridgeWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
}

val SpaceBridgeWidthClass.horizontalPadding: Dp
    get() =
        when (this) {
            SpaceBridgeWidthClass.COMPACT -> 16.dp
            SpaceBridgeWidthClass.MEDIUM -> 24.dp
            SpaceBridgeWidthClass.EXPANDED -> 32.dp
        }

@Composable
fun rememberSpaceBridgeWidthClass(): SpaceBridgeWidthClass {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    return when {
        screenWidthDp < 600 -> SpaceBridgeWidthClass.COMPACT
        screenWidthDp < 840 -> SpaceBridgeWidthClass.MEDIUM
        else -> SpaceBridgeWidthClass.EXPANDED
    }
}

val LocalShellBottomPadding = staticCompositionLocalOf<Dp> { 0.dp }
