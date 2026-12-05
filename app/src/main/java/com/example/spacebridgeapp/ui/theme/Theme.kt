package com.example.spacebridgeapp.ui.theme

import android.app.Activity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class SpaceBridgeColorScheme(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val surfaceHover: Color,
    val border: Color,
    val borderStrong: Color,
    val overlay: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textDisabled: Color,
    val textOnAccent: Color,
    val primary: Color,
    val primaryHover: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val success: Color,
    val successContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
)

val LightSpaceBridgeColors =
    SpaceBridgeColorScheme(
        isDark = false,
        background = OrganicLightBg,
        surface = OrganicLightSurface,
        surfaceMuted = OrganicLightSurfaceMuted,
        surfaceHover = OrganicLightSurfaceHover,
        border = OrganicLightBorder,
        borderStrong = OrganicLightBorderStrong,
        overlay = OrganicLightOverlay,
        textPrimary = OrganicLightTextPrimary,
        textSecondary = OrganicLightTextSecondary,
        textTertiary = OrganicLightTextTertiary,
        textDisabled = OrganicLightTextDisabled,
        textOnAccent = OrganicLightTextOnAccent,
        primary = OrganicLightAccent,
        primaryHover = OrganicLightAccentHover,
        primaryContainer = OrganicLightAccentContainer,
        onPrimaryContainer = OrganicLightOnAccentContainer,
        success = OrganicLightSuccess,
        successContainer = OrganicLightSuccessContainer,
        info = OrganicLightInfo,
        infoContainer = OrganicLightInfoContainer,
        warning = OrganicLightWarning,
        warningContainer = OrganicLightWarningContainer,
        danger = OrganicLightDanger,
        dangerContainer = OrganicLightDangerContainer,
    )

val DarkSpaceBridgeColors =
    SpaceBridgeColorScheme(
        isDark = true,
        background = OrganicDarkBg,
        surface = OrganicDarkSurface,
        surfaceMuted = OrganicDarkSurfaceMuted,
        surfaceHover = OrganicDarkSurfaceHover,
        border = OrganicDarkBorder,
        borderStrong = OrganicDarkBorderStrong,
        overlay = OrganicDarkOverlay,
        textPrimary = OrganicDarkTextPrimary,
        textSecondary = OrganicDarkTextSecondary,
        textTertiary = OrganicDarkTextTertiary,
        textDisabled = OrganicDarkTextDisabled,
        textOnAccent = OrganicDarkTextOnAccent,
        primary = OrganicDarkAccent,
        primaryHover = OrganicDarkAccentHover,
        primaryContainer = OrganicDarkAccentContainer,
        onPrimaryContainer = OrganicDarkOnAccentContainer,
        success = OrganicDarkSuccess,
        successContainer = OrganicDarkSuccessContainer,
        info = OrganicDarkInfo,
        infoContainer = OrganicDarkInfoContainer,
        warning = OrganicDarkWarning,
        warningContainer = OrganicDarkWarningContainer,
        danger = OrganicDarkDanger,
        dangerContainer = OrganicDarkDangerContainer,
    )

val LocalSpaceBridgeColors = staticCompositionLocalOf { LightSpaceBridgeColors }
val LocalSpaceBridgeMono = staticCompositionLocalOf { SpaceBridgeMonoStyles() }
val LocalSpaceBridgeShapes = staticCompositionLocalOf { SpaceBridgeShapeTokens() }

object SpaceBridgeTheme {
    val colors: SpaceBridgeColorScheme
        @Composable
        get() = LocalSpaceBridgeColors.current

    val mono: SpaceBridgeMonoStyles
        @Composable
        get() = LocalSpaceBridgeMono.current

    val shapes: SpaceBridgeShapeTokens
        @Composable
        get() = LocalSpaceBridgeShapes.current

    val isDark: Boolean
        @Composable
        get() = LocalSpaceBridgeColors.current.isDark
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpaceBridgeAppTheme(
    isDarkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val appColors = if (isDarkTheme) DarkSpaceBridgeColors else LightSpaceBridgeColors
    val monoStyles = SpaceBridgeMonoStyles()
    val shapeTokens = SpaceBridgeShapeTokens()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !isDarkTheme
                insetsController.isAppearanceLightNavigationBars = !isDarkTheme
            }
            view.overScrollMode = android.view.View.OVER_SCROLL_NEVER
        }
    }

    val materialColorScheme =
        if (isDarkTheme) {
            darkColorScheme(
                primary = appColors.primary,
                onPrimary = appColors.textOnAccent,
                primaryContainer = appColors.primaryContainer,
                onPrimaryContainer = appColors.onPrimaryContainer,
                secondary = appColors.info,
                onSecondary = appColors.textOnAccent,
                tertiary = appColors.warning,
                background = appColors.background,
                onBackground = appColors.textPrimary,
                surface = appColors.surface,
                onSurface = appColors.textPrimary,
                surfaceVariant = appColors.surfaceMuted,
                onSurfaceVariant = appColors.textSecondary,
                outline = appColors.border,
                outlineVariant = appColors.borderStrong,
                error = appColors.danger,
                onError = appColors.textOnAccent,
                errorContainer = appColors.dangerContainer,
                onErrorContainer = appColors.danger,
            )
        } else {
            lightColorScheme(
                primary = appColors.primary,
                onPrimary = appColors.textOnAccent,
                primaryContainer = appColors.primaryContainer,
                onPrimaryContainer = appColors.onPrimaryContainer,
                secondary = appColors.info,
                onSecondary = appColors.textOnAccent,
                tertiary = appColors.warning,
                background = appColors.background,
                onBackground = appColors.textPrimary,
                surface = appColors.surface,
                onSurface = appColors.textPrimary,
                surfaceVariant = appColors.surfaceMuted,
                onSurfaceVariant = appColors.textSecondary,
                outline = appColors.border,
                outlineVariant = appColors.borderStrong,
                error = appColors.danger,
                onError = appColors.textOnAccent,
                errorContainer = appColors.dangerContainer,
                onErrorContainer = appColors.danger,
            )
        }

    @Suppress("DEPRECATION")
    CompositionLocalProvider(
        LocalSpaceBridgeColors provides appColors,
        LocalSpaceBridgeMono provides monoStyles,
        LocalSpaceBridgeShapes provides shapeTokens,
        LocalOverscrollFactory provides null,
        LocalOverscrollConfiguration provides null,
    ) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = SpaceBridgeTypography,
            shapes = SpaceBridgeShapes,
            content = content,
        )
    }
}

@Preview(name = "Light - Kanvas Organik", showBackground = true)
@Composable
private fun LightOrganicThemePreview() {
    SpaceBridgeAppTheme(isDarkTheme = false) {
        ThemePreviewContent()
    }
}

@Preview(name = "Dark - Hutan Malam", showBackground = true)
@Composable
private fun DarkOrganicThemePreview() {
    SpaceBridgeAppTheme(isDarkTheme = true) {
        ThemePreviewContent()
    }
}

@Composable
private fun ThemePreviewContent() {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    Surface(
        color = colors.background,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "SpaceBridge",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.textPrimary,
            )
            Text(
                text = "Kanvas organik taktil dengan tipografi Bricolage Grotesque, Plus Jakarta Sans, dan JetBrains Mono.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(colors.surface, shapes.card)
                        .border(1.dp, colors.border, shapes.card)
                        .padding(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ringkasan Progres",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "9/12 checklist selesai • 412 MB tersimpan",
                        style = SpaceBridgeTheme.mono.metricMedium,
                        color = colors.primary,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BadgeChip("Tersinkron", colors.successContainer, colors.success)
                BadgeChip("Info Drive", colors.infoContainer, colors.info)
                BadgeChip("Offline", colors.warningContainer, colors.warning)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = {},
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.textOnAccent,
                    ),
                shape = CircleShape,
                modifier = Modifier.height(48.dp),
            ) {
                Text(
                    text = "Catatan Baru",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun BadgeChip(
    label: String,
    bg: Color,
    fg: Color,
) {
    Box(
        modifier =
            Modifier
                .background(bg, SpaceBridgeTheme.shapes.inner)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
