package com.example.spacebridgeapp.feature.settings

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
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.example.spacebridgeapp.core.model.VaultLockType
import com.example.spacebridgeapp.core.util.findActivity
import com.example.spacebridgeapp.core.util.formatFileSize
import com.example.spacebridgeapp.feature.settings.components.DeleteAccountDialog
import com.example.spacebridgeapp.ui.components.LocalShellBottomPadding
import com.example.spacebridgeapp.ui.components.OrganicConfirmDialog
import com.example.spacebridgeapp.ui.components.OrganicInsetDivider
import com.example.spacebridgeapp.ui.components.OrganicScreenScaffold
import com.example.spacebridgeapp.ui.components.OrganicSectionHeader
import com.example.spacebridgeapp.ui.components.OrganicStatusPill
import com.example.spacebridgeapp.ui.components.OrganicSurfaceGroup
import com.example.spacebridgeapp.ui.components.UserAvatarBadge
import com.example.spacebridgeapp.ui.components.horizontalPadding
import com.example.spacebridgeapp.ui.components.rememberSpaceBridgeWidthClass
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme
import com.example.spacebridgeapp.ui.theme.tactilePress
import kotlinx.coroutines.launch

private sealed interface SettingsDialog {
    data object SignOut : SettingsDialog

    data object DeleteAccount : SettingsDialog

    data object ResetVault : SettingsDialog

    data class Info(
        val title: String,
        val body: String,
    ) : SettingsDialog
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
    onSetupVaultLock: () -> Unit = {},
    onChangeVaultLock: () -> Unit = {},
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

    LaunchedEffect(viewModel.events) {
        viewModel.events.collect { event ->
            when (event) {
                is SettingsEvent.ShowSnackbar -> launch { snackbarHostState.showSnackbar(event.message) }
                is SettingsEvent.LaunchConsent -> consentLauncher.launch(event.intentSenderRequest)
                SettingsEvent.SignedOut -> onSignedOut()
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
        onSetupVaultLock = onSetupVaultLock,
        onChangeVaultLock = onChangeVaultLock,
        onResetVault = viewModel::onResetVault,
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
    onSetupVaultLock: () -> Unit = {},
    onChangeVaultLock: () -> Unit = {},
    onResetVault: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes
    val widthClass = rememberSpaceBridgeWidthClass()
    val shellBottomPadding = LocalShellBottomPadding.current
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val horizontalPadding = widthClass.horizontalPadding

    var activeDialog by remember { mutableStateOf<SettingsDialog?>(null) }

    OrganicScreenScaffold(
        snackbarHostState = snackbarHostState,
        modifier = modifier,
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
                    OrganicSectionHeader(title = "Keamanan")
                    OrganicSurfaceGroup {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 58.dp)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Catatan Tersembunyi",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text =
                                        when (uiState.vaultLockType) {
                                            VaultLockType.PIN -> "Aktif · PIN 6 digit"
                                            VaultLockType.PATTERN -> "Aktif · Pola 3x3"
                                            null -> "Belum diatur"
                                        },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            OrganicStatusPill(
                                label = if (uiState.isVaultConfigured) "Aktif" else "Nonaktif",
                                dotColor = if (uiState.isVaultConfigured) colors.success else colors.textTertiary,
                                containerColor =
                                    if (uiState.isVaultConfigured) colors.successContainer else colors.surfaceMuted,
                                contentColor = if (uiState.isVaultConfigured) colors.success else colors.textSecondary,
                            )
                        }
                        OrganicInsetDivider(startPadding = 48.dp)
                        SettingsActionRow(
                            icon = Icons.Outlined.Key,
                            title = if (uiState.isVaultConfigured) "Ubah PIN atau Pola" else "Atur Kunci Privasi",
                            tint = colors.textPrimary,
                            onClick = {
                                if (uiState.isVaultConfigured) {
                                    onChangeVaultLock()
                                } else {
                                    onSetupVaultLock()
                                }
                            },
                        )
                        OrganicInsetDivider(startPadding = 16.dp)
                        SettingsNavRow(
                            title = "Cara Membuka Catatan Tersembunyi",
                            onClick = {
                                activeDialog =
                                    SettingsDialog.Info(
                                        title = "Cara Membuka Catatan Tersembunyi",
                                        body =
                                            "Tarik daftar catatan ke bawah dari posisi teratas hingga ikon gembok terkunci, lalu lepaskan. Anda juga dapat menyembunyikan catatan lewat menu opsi pada kartu catatan atau editor.",
                                    )
                            },
                        )
                        if (uiState.isVaultConfigured) {
                            OrganicInsetDivider(startPadding = 48.dp)
                            SettingsActionRow(
                                icon = Icons.Outlined.RestartAlt,
                                title =
                                    if (uiState.isResettingVault) {
                                        "Mengatur ulang..."
                                    } else {
                                        "Atur Ulang Catatan Tersembunyi"
                                    },
                                tint = colors.danger,
                                onClick = {
                                    if (!uiState.isResettingVault) {
                                        activeDialog = SettingsDialog.ResetVault
                                    }
                                },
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
                                activeDialog =
                                    SettingsDialog.Info(
                                        title = "Kebijakan Privasi",
                                        body =
                                            "Catatan disimpan di partisi pribadi Firebase Firestore akun Anda. Berkas disimpan di folder /SpaceBridge Google Drive Anda.",
                                    )
                            },
                        )
                        OrganicInsetDivider(startPadding = 16.dp)
                        SettingsNavRow(
                            title = "Lisensi Open Source",
                            onClick = {
                                activeDialog =
                                    SettingsDialog.Info(
                                        title = "Lisensi Open Source",
                                        body =
                                            "Menggunakan Jetpack Compose, Material 3, Coroutines, DataStore, WorkManager, Firebase SDK, Retrofit, dan OkHttp.",
                                    )
                            },
                        )
                        OrganicInsetDivider(startPadding = 16.dp)
                        SettingsNavRow(
                            title = "Panduan Singkat",
                            onClick = {
                                activeDialog =
                                    SettingsDialog.Info(
                                        title = "Panduan Singkat",
                                        body =
                                            "1. Catatan: Buat catatan teks atau checklist tersinkron.\n2. Berkas: Unggah ke folder /SpaceBridge Google Drive.\n3. Sampah: Item bertahan 30 hari.",
                                    )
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
                            onClick = { activeDialog = SettingsDialog.SignOut },
                        )
                        OrganicInsetDivider(startPadding = 48.dp)
                        SettingsActionRow(
                            icon = Icons.Default.DeleteForever,
                            title = "Hapus Akun",
                            tint = colors.danger,
                            onClick = { activeDialog = SettingsDialog.DeleteAccount },
                        )
                    }
                }
            }
        }
    }

    when (val dialog = activeDialog) {
        null -> Unit
        SettingsDialog.SignOut -> {
            OrganicConfirmDialog(
                title = "Keluar dari Akun?",
                message = "Sesi login akan diakhiri dan cache lokal dibersihkan.",
                confirmLabel = "Keluar",
                onDismiss = { activeDialog = null },
                onConfirm = {
                    activeDialog = null
                    onSignOut()
                },
            )
        }
        SettingsDialog.ResetVault -> {
            OrganicConfirmDialog(
                title = "Atur ulang catatan tersembunyi?",
                message = "Kunci lama dan seluruh catatan tersembunyi akan dihapus secara permanen dan tidak dapat dipulihkan.",
                confirmLabel = "Hapus & Atur Ulang",
                dismissLabel = "Batal",
                isDestructive = true,
                onDismiss = { activeDialog = null },
                onConfirm = {
                    activeDialog = null
                    onResetVault()
                },
            )
        }
        SettingsDialog.DeleteAccount -> {
            DeleteAccountDialog(
                isDeleting = uiState.isDeletingAccount,
                errorMessage = uiState.deleteAccountError,
                onConfirmDelete = onConfirmDeleteAccount,
                onDismiss = {
                    activeDialog = null
                    onDismissDeleteError()
                },
            )
        }
        is SettingsDialog.Info -> {
            OrganicConfirmDialog(
                title = dialog.title,
                message = dialog.body,
                confirmLabel = "Tutup",
                dismissLabel = null,
                onDismiss = { activeDialog = null },
                onConfirm = { activeDialog = null },
            )
        }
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
