package com.example.spacebridgeapp.feature.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.spacebridgeapp.core.model.AppUser
import com.example.spacebridgeapp.core.util.formatFileSize
import com.example.spacebridgeapp.feature.settings.components.DeleteAccountDialog
import com.example.spacebridgeapp.ui.components.LocalShellBottomPadding
import com.example.spacebridgeapp.ui.components.OrganicInsetDivider
import com.example.spacebridgeapp.ui.components.OrganicSectionHeader
import com.example.spacebridgeapp.ui.components.OrganicStatusPill
import com.example.spacebridgeapp.ui.components.OrganicSurfaceGroup
import com.example.spacebridgeapp.ui.components.SpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.components.UserAvatarBadge
import com.example.spacebridgeapp.ui.components.computeInitials
import com.example.spacebridgeapp.ui.components.rememberSpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import com.example.spacebridgeapp.ui.theme.tactilePress
import kotlinx.coroutines.flow.collectLatest

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onSignedOut: () -> Unit,
    onDeleteAccountClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val consentLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult(),
        ) { result ->
            viewModel.handleConsentResult(result.resultCode, result.data)
        }

    LaunchedEffect(uiState.isSignedOut) {
        if (uiState.isSignedOut) onSignedOut()
    }

    LaunchedEffect(viewModel.events) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is SettingsEvent.ShowSnackbar -> snackbarHostState.showSnackbar(event.message)
                is SettingsEvent.LaunchConsent -> consentLauncher.launch(event.intentSenderRequest)
            }
        }
    }

    SettingsContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onConnectDrive = { viewModel.connectDrive(context.findActivity()) },
        onToggleWifiOnly = viewModel::onToggleWifiOnly,
        onSelectTheme = viewModel::onSelectTheme,
        onClearCache = viewModel::onClearCache,
        onSignOut = viewModel::onSignOut,
        onConfirmDeleteAccount = { trashDriveFolder ->
            val activity = context.findActivity()
            if (activity != null) {
                viewModel.onDeleteAccount(activity, trashDriveFolder)
            }
        },
        onDismissDeleteError = viewModel::clearDeleteAccountError,
        onDeleteAccountClick = onDeleteAccountClick,
        modifier = modifier,
    )
}

@Composable
fun SettingsContent(
    uiState: SettingsUiState,
    onConnectDrive: () -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onSelectTheme: (ThemeOption) -> Unit,
    onClearCache: () -> Unit,
    onSignOut: () -> Unit,
    onConfirmDeleteAccount: (Boolean) -> Unit,
    onDismissDeleteError: () -> Unit,
    modifier: Modifier = Modifier,
    onDeleteAccountClick: (() -> Unit)? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val widthClass = rememberSpaceBridgeWidthClass()
    val shellBottomPadding = LocalShellBottomPadding.current
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val horizontalPadding =
        when (widthClass) {
            SpaceBridgeWidthClass.COMPACT -> 16.dp
            SpaceBridgeWidthClass.MEDIUM -> 24.dp
            SpaceBridgeWidthClass.EXPANDED -> 32.dp
        }

    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var infoDialogTitle by remember { mutableStateOf<String?>(null) }
    var infoDialogBody by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .navigationBarsPadding()
                        .padding(bottom = shellBottomPadding),
            )
        },
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = 12.dp,
                            bottom = navBarBottomPadding + shellBottomPadding + 28.dp,
                        ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Pengaturan",
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.textPrimary,
                )

                AccountProfileGroup(
                    user = uiState.currentUser,
                    isDriveAuthorized = uiState.isDriveAuthorized,
                    onConnectDrive = onConnectDrive,
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrganicSectionHeader(title = "Sinkronisasi")
                    OrganicSurfaceGroup {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Wifi,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Unggah via Wi-Fi",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = "Hemat data seluler",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            Switch(
                                checked = uiState.isWifiOnlyUpload,
                                onCheckedChange = onToggleWifiOnly,
                                colors =
                                    SwitchDefaults.colors(
                                        checkedThumbColor = colors.textOnAccent,
                                        checkedTrackColor = colors.primary,
                                        uncheckedThumbColor = colors.textSecondary,
                                        uncheckedTrackColor = colors.surfaceMuted,
                                    ),
                            )
                        }
                        OrganicInsetDivider(startPadding = 48.dp)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Jaringan",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            OrganicStatusPill(
                                label = if (uiState.isConnected) "Online" else "Offline",
                                dotColor = if (uiState.isConnected) colors.success else colors.warning,
                                containerColor = if (uiState.isConnected) colors.successContainer else colors.warningContainer,
                                contentColor = if (uiState.isConnected) colors.success else colors.warning,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrganicSectionHeader(title = "Tampilan")
                    OrganicSurfaceGroup {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ThemeOption.entries.forEach { option ->
                                val isSelected = option == uiState.themeOption
                                val interactionSource = remember { MutableInteractionSource() }
                                val shortLabel =
                                    when (option) {
                                        ThemeOption.SYSTEM -> "Sistem"
                                        ThemeOption.LIGHT -> "Terang"
                                        ThemeOption.DARK -> "Gelap"
                                    }
                                Box(
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .heightIn(min = 42.dp)
                                            .tactilePress(interactionSource)
                                            .clip(CircleShape)
                                            .background(if (isSelected) colors.primaryContainer else Color.Transparent)
                                            .clickable(
                                                interactionSource = interactionSource,
                                                indication = ripple(),
                                                onClick = { onSelectTheme(option) },
                                            ).padding(horizontal = 8.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = shortLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) colors.onPrimaryContainer else colors.textSecondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrganicSectionHeader(title = "Penyimpanan")
                    OrganicSurfaceGroup {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 58.dp)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Cache lokal",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = formatFileSize(uiState.cacheSizeBytes),
                                    style = SpaceBridgeTheme.mono.metricSmall,
                                    color = colors.textSecondary,
                                )
                            }

                            val btnBg =
                                if (uiState.isCacheClearedSuccess) colors.successContainer else colors.surfaceMuted
                            val btnFg =
                                if (uiState.isCacheClearedSuccess) colors.success else colors.textPrimary
                            Button(
                                onClick = onClearCache,
                                enabled = !uiState.isClearingCache,
                                shape = CircleShape,
                                colors =
                                    ButtonDefaults.buttonColors(
                                        containerColor = btnBg,
                                        contentColor = btnFg,
                                    ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                when {
                                    uiState.isClearingCache ->
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(15.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.primary,
                                        )
                                    uiState.isCacheClearedSuccess -> {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Bersih", style = MaterialTheme.typography.labelMedium)
                                    }
                                    else -> Text("Bersihkan", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrganicSectionHeader(title = "Tentang")
                    OrganicSurfaceGroup {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Versi aplikasi",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = uiState.appVersion,
                                style = SpaceBridgeTheme.mono.metricSmall,
                                color = colors.textSecondary,
                            )
                        }
                        OrganicInsetDivider(startPadding = 16.dp)
                        SettingsNavRow(
                            title = "Kebijakan Privasi",
                            onClick = {
                                infoDialogTitle = "Kebijakan Privasi"
                                infoDialogBody =
                                    "Catatan disimpan di partisi pribadi Firebase Firestore akun Anda. Berkas disimpan di folder /SpaceBridge Google Drive Anda."
                            },
                        )
                        OrganicInsetDivider(startPadding = 16.dp)
                        SettingsNavRow(
                            title = "Lisensi Open Source",
                            onClick = {
                                infoDialogTitle = "Lisensi Open Source"
                                infoDialogBody =
                                    "Menggunakan Jetpack Compose, Material 3, Coroutines, DataStore, WorkManager, Firebase SDK, Retrofit, dan OkHttp."
                            },
                        )
                        OrganicInsetDivider(startPadding = 16.dp)
                        SettingsNavRow(
                            title = "Panduan Singkat",
                            onClick = {
                                infoDialogTitle = "Panduan Singkat"
                                infoDialogBody =
                                    "1. Catatan: Buat catatan teks atau checklist tersinkron.\n2. Berkas: Unggah ke folder /SpaceBridge Google Drive.\n3. Sampah: Item bertahan 30 hari."
                            },
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrganicSectionHeader(title = "Akun")
                    OrganicSurfaceGroup {
                        SettingsActionRow(
                            icon = Icons.AutoMirrored.Filled.Logout,
                            title = "Keluar atau Ganti Akun",
                            tint = colors.textPrimary,
                            onClick = { showSignOutDialog = true },
                        )
                        OrganicInsetDivider(startPadding = 48.dp)
                        SettingsActionRow(
                            icon = Icons.Default.DeleteForever,
                            title = "Hapus Akun",
                            tint = colors.danger,
                            onClick = {
                                if (onDeleteAccountClick != null) {
                                    onDeleteAccountClick()
                                } else {
                                    showDeleteAccountDialog = true
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = colors.surface,
            shape = shapes.dialog,
            title = {
                Text(
                    text = "Keluar dari Akun?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                )
            },
            text = {
                Text(
                    text = "Sesi login akan diakhiri dan cache lokal dibersihkan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    shape = CircleShape,
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.textOnAccent,
                        ),
                ) {
                    Text("Keluar", style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Batal", color = colors.textSecondary)
                }
            },
        )
    }

    if (showDeleteAccountDialog) {
        DeleteAccountDialog(
            isDeleting = uiState.isDeletingAccount,
            errorMessage = uiState.deleteAccountError,
            onConfirmDelete = onConfirmDeleteAccount,
            onDismiss = {
                showDeleteAccountDialog = false
                onDismissDeleteError()
            },
        )
    }

    infoDialogTitle?.let { title ->
        AlertDialog(
            onDismissRequest = {
                infoDialogTitle = null
                infoDialogBody = null
            },
            containerColor = colors.surface,
            shape = shapes.dialog,
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                )
            },
            text = {
                Text(
                    text = infoDialogBody.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        infoDialogTitle = null
                        infoDialogBody = null
                    },
                ) {
                    Text("Tutup", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }
}

@Composable
private fun AccountProfileGroup(
    user: AppUser?,
    isDriveAuthorized: Boolean,
    onConnectDrive: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    OrganicSurfaceGroup {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            UserAvatarBadge(
                displayName = user?.displayName,
                email = user?.email,
                size = 50.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user?.displayName?.ifBlank { "Akun Google" } ?: "Akun Google",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = user?.email?.ifBlank { "-" } ?: "-",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        OrganicInsetDivider(startPadding = 16.dp)
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = if (isDriveAuthorized) colors.primary else colors.textTertiary,
                    modifier = Modifier.size(19.dp),
                )
                Text(
                    text = "Google Drive",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
            }
            if (isDriveAuthorized) {
                OrganicStatusPill(
                    label = "Terhubung",
                    dotColor = colors.success,
                    containerColor = colors.successContainer,
                    contentColor = colors.success,
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(colors.primary)
                            .clickable(onClick = onConnectDrive)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "Hubungkan",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textOnAccent,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    onClick: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = tint,
        )
    }
}

fun getInitials(
    name: String,
    email: String,
): String = computeInitials(name, email)

@Preview(name = "Settings Mobile Dark", widthDp = 390, heightDp = 960, showBackground = true)
@Composable
private fun SettingsMobileDarkPreview() {
    SpaceBridgeAppTheme(isDarkTheme = true) {
        SettingsContent(
            uiState =
                SettingsUiState(
                    currentUser = AppUser("1", "Tito Andika", "tito@gmail.com"),
                    isDriveAuthorized = true,
                    cacheSizeBytes = 24_500_000L,
                ),
            onConnectDrive = {},
            onToggleWifiOnly = {},
            onSelectTheme = {},
            onClearCache = {},
            onSignOut = {},
            onConfirmDeleteAccount = {},
            onDismissDeleteError = {},
        )
    }
}
