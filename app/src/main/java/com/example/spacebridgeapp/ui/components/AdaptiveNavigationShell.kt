package com.example.spacebridgeapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.spacebridgeapp.core.model.AppUser
import com.example.spacebridgeapp.ui.theme.CONTROL_DURATION_MS
import com.example.spacebridgeapp.ui.theme.ControlEasing
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import com.example.spacebridgeapp.ui.theme.tactilePress

enum class TopLevelDestination(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    NOTES("Catatan", Icons.Outlined.Description, Icons.Filled.Description),
    FILES("Berkas", Icons.Outlined.Folder, Icons.Filled.Folder),
    TRASH("Sampah", Icons.Outlined.Delete, Icons.Filled.Delete),
    SETTINGS("Pengaturan", Icons.Outlined.Settings, Icons.Filled.Settings),
}

@Composable
fun AdaptiveNavigationShell(
    currentDestination: TopLevelDestination,
    onDestinationSelected: (TopLevelDestination) -> Unit,
    user: AppUser?,
    widthClass: SpaceBridgeWidthClass,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors

    when (widthClass) {
        SpaceBridgeWidthClass.COMPACT -> {
            CompositionLocalProvider(LocalShellBottomPadding provides 76.dp) {
                Box(
                    modifier =
                        modifier
                            .fillMaxSize()
                            .background(colors.background),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        content()
                    }
                    CompactDockedNavigationBar(
                        currentDestination = currentDestination,
                        onDestinationSelected = onDestinationSelected,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
        SpaceBridgeWidthClass.MEDIUM -> {
            CompositionLocalProvider(LocalShellBottomPadding provides 0.dp) {
                Row(
                    modifier =
                        modifier
                            .fillMaxSize()
                            .background(colors.background),
                ) {
                    TabletNavigationRail(
                        currentDestination = currentDestination,
                        onDestinationSelected = onDestinationSelected,
                        user = user,
                    )
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                    ) {
                        content()
                    }
                }
            }
        }
        SpaceBridgeWidthClass.EXPANDED -> {
            CompositionLocalProvider(LocalShellBottomPadding provides 0.dp) {
                Row(
                    modifier =
                        modifier
                            .fillMaxSize()
                            .background(colors.background),
                ) {
                    TabletPermanentDrawer(
                        currentDestination = currentDestination,
                        onDestinationSelected = onDestinationSelected,
                        user = user,
                    )
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactDockedNavigationBar(
    currentDestination: TopLevelDestination,
    onDestinationSelected: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SpaceBridgeTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.5.dp, color = colors.border)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = destination == currentDestination
                    val interactionSource = remember { MutableInteractionSource() }
                    val indicatorColor by animateColorAsState(
                        targetValue = if (selected) colors.primaryContainer else Color.Transparent,
                        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
                        label = "dock_pill_bg",
                    )
                    val iconColor by animateColorAsState(
                        targetValue = if (selected) colors.onPrimaryContainer else colors.textSecondary,
                        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
                        label = "dock_icon_fg",
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) colors.textPrimary else colors.textSecondary,
                        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
                        label = "dock_label_fg",
                    )

                    Column(
                        modifier =
                            Modifier
                                .weight(1f)
                                .tactilePress(interactionSource)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = { onDestinationSelected(destination) },
                                ).padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(width = 60.dp, height = 32.dp)
                                    .clip(CircleShape)
                                    .background(indicatorColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (selected) destination.selectedIcon else destination.icon,
                                contentDescription = destination.label,
                                tint = iconColor,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Text(
                            text = destination.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = labelColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabletNavigationRail(
    currentDestination: TopLevelDestination,
    onDestinationSelected: (TopLevelDestination) -> Unit,
    user: AppUser?,
) {
    val colors = SpaceBridgeTheme.colors
    Row(
        modifier =
            Modifier
                .width(84.dp)
                .fillMaxHeight()
                .background(colors.surface),
    ) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(vertical = 20.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            SpaceBridgeBrandMark(size = 40.dp)

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = destination == currentDestination
                    val interactionSource = remember { MutableInteractionSource() }
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) colors.primaryContainer else Color.Transparent,
                        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
                        label = "rail_bg",
                    )
                    val fgColor by animateColorAsState(
                        targetValue = if (selected) colors.onPrimaryContainer else colors.textSecondary,
                        animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
                        label = "rail_fg",
                    )

                    Column(
                        modifier =
                            Modifier
                                .width(68.dp)
                                .heightIn(min = 56.dp)
                                .tactilePress(interactionSource)
                                .clip(RoundedCornerShape(16.dp))
                                .background(pillColor)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(),
                                    onClick = { onDestinationSelected(destination) },
                                ).padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        Icon(
                            imageVector = if (selected) destination.selectedIcon else destination.icon,
                            contentDescription = destination.label,
                            tint = fgColor,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = destination.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = fgColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            UserAvatarBadge(
                displayName = user?.displayName,
                email = user?.email,
                size = 40.dp,
                onClick = { onDestinationSelected(TopLevelDestination.SETTINGS) },
            )
        }

        Box(
            modifier =
                Modifier
                    .width(0.5.dp)
                    .fillMaxHeight()
                    .background(colors.border),
        )
    }
}

@Composable
private fun TabletPermanentDrawer(
    currentDestination: TopLevelDestination,
    onDestinationSelected: (TopLevelDestination) -> Unit,
    user: AppUser?,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes

    Row(
        modifier =
            Modifier
                .width(244.dp)
                .fillMaxHeight()
                .background(colors.surface),
    ) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    SpaceBridgeBrandMark(size = 36.dp)
                    Text(
                        text = "SpaceBridge",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = destination == currentDestination
                        val interactionSource = remember { MutableInteractionSource() }
                        val bgColor by animateColorAsState(
                            targetValue = if (selected) colors.primaryContainer else Color.Transparent,
                            animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
                            label = "drawer_bg",
                        )
                        val fgColor by animateColorAsState(
                            targetValue = if (selected) colors.onPrimaryContainer else colors.textSecondary,
                            animationSpec = tween(durationMillis = CONTROL_DURATION_MS, easing = ControlEasing),
                            label = "drawer_fg",
                        )

                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .tactilePress(interactionSource)
                                    .clip(CircleShape)
                                    .background(bgColor)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = ripple(),
                                        onClick = { onDestinationSelected(destination) },
                                    ).padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = if (selected) destination.selectedIcon else destination.icon,
                                contentDescription = null,
                                tint = fgColor,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = destination.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = fgColor,
                            )
                        }
                    }
                }
            }

            Surface(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(shapes.card)
                        .clickable { onDestinationSelected(TopLevelDestination.SETTINGS) },
                shape = shapes.card,
                color = colors.surfaceMuted,
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    UserAvatarBadge(
                        displayName = user?.displayName,
                        email = user?.email,
                        size = 36.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user?.displayName?.ifBlank { "Akun Google" } ?: "Akun Google",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = user?.email?.ifBlank { "" } ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Box(
            modifier =
                Modifier
                    .width(0.5.dp)
                    .fillMaxHeight()
                    .background(colors.border),
        )
    }
}

@Preview(name = "Compact Docked Bar", widthDp = 390, heightDp = 700, showBackground = true)
@Composable
private fun CompactShellPreview() {
    SpaceBridgeAppTheme(isDarkTheme = true) {
        AdaptiveNavigationShell(
            currentDestination = TopLevelDestination.NOTES,
            onDestinationSelected = {},
            user = AppUser("1", "Tito Andika", "tito@gmail.com"),
            widthClass = SpaceBridgeWidthClass.COMPACT,
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Konten Utama", color = SpaceBridgeTheme.colors.textPrimary)
            }
        }
    }
}
