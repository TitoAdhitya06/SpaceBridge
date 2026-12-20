package com.example.spacebridgeapp.feature.vault

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.spacebridgeapp.core.model.VaultLockType
import com.example.spacebridgeapp.feature.vault.components.PatternLockView
import com.example.spacebridgeapp.feature.vault.components.PinPadView
import com.example.spacebridgeapp.feature.vault.components.SecureScreenEffect
import com.example.spacebridgeapp.ui.components.OrganicConfirmDialog
import com.example.spacebridgeapp.ui.components.OrganicLoadingState
import com.example.spacebridgeapp.ui.theme.SpaceBridgeTheme

@Composable
fun VaultLockScreen(
    viewModel: VaultLockViewModel,
    onNavigateBack: () -> Unit,
    onOpenHiddenNotes: () -> Unit,
    onNoteHidden: (hadAttachments: Boolean) -> Unit,
    onSetupCompleted: () -> Unit,
    onLockChanged: () -> Unit,
    onVaultReset: () -> Unit,
    onErrorAndClose: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SecureScreenEffect(enabled = true)

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                VaultLockEvent.OpenHiddenNotes -> onOpenHiddenNotes()
                is VaultLockEvent.NoteHidden -> onNoteHidden(event.hadAttachments)
                VaultLockEvent.SetupCompleted -> onSetupCompleted()
                VaultLockEvent.LockChanged -> onLockChanged()
                VaultLockEvent.VaultReset -> onVaultReset()
                is VaultLockEvent.ShowErrorAndClose -> onErrorAndClose(event.message)
            }
        }
    }

    VaultLockContent(
        uiState = uiState,
        onBackClick = {
            if (uiState.step == VaultLockStep.SETUP_CONFIRM || uiState.step == VaultLockStep.CHANGE_CONFIRM_NEW) {
                viewModel.onBackFromConfirmStep()
            } else {
                onNavigateBack()
            }
        },
        onSelectLockType = viewModel::onSelectLockType,
        onPinDigit = viewModel::onPinDigit,
        onPinBackspace = viewModel::onPinBackspace,
        onPinClear = viewModel::onPinClear,
        onPatternComplete = viewModel::onPatternComplete,
        onRequestResetDialog = viewModel::onRequestResetDialog,
        onDismissResetDialog = viewModel::onDismissResetDialog,
        onConfirmResetVault = viewModel::onConfirmResetVault,
        modifier = modifier,
    )
}

@Composable
fun VaultLockContent(
    uiState: VaultLockUiState,
    onBackClick: () -> Unit,
    onSelectLockType: (VaultLockType) -> Unit,
    onPinDigit: (Char) -> Unit,
    onPinBackspace: () -> Unit,
    onPinClear: () -> Unit,
    onPatternComplete: (List<Int>) -> Unit,
    onRequestResetDialog: () -> Unit,
    onDismissResetDialog: () -> Unit,
    onConfirmResetVault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SpaceBridgeTheme.colors
    val shapes = SpaceBridgeTheme.shapes

    val (title, subtitle) =
        resolveLockHeaderCopy(
            mode = uiState.mode,
            step = uiState.step,
            lockType = uiState.selectedLockType,
        )

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        IconButton(
            onClick = onBackClick,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Kembali",
                tint = colors.textPrimary,
            )
        }

        if (uiState.step == VaultLockStep.LOADING) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                OrganicLoadingState(label = "Memeriksa keamanan...")
            }
        } else {
            Column(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.primaryContainer,
                    modifier = Modifier.size(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (uiState.isProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                                color = colors.onPrimaryContainer,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                )

                AnimatedVisibility(visible = uiState.showIrrecoverableWarning) {
                    Surface(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp),
                        shape = shapes.inner,
                        color = colors.warningContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = colors.warning,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text =
                                    "Kunci tidak dapat dipulihkan jika lupa. " +
                                        "Pengaturan ulang akan menghapus seluruh catatan tersembunyi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary,
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = uiState.canSwitchLockType) {
                    LockTypeSegmentedToggle(
                        selected = uiState.selectedLockType,
                        onSelect = onSelectLockType,
                        modifier = Modifier.padding(top = 18.dp),
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Box(
                    modifier = Modifier.height(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val errorText = uiState.errorMessage
                    if (errorText != null) {
                        Text(
                            text = errorText,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.danger,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (uiState.selectedLockType == VaultLockType.PIN) {
                    PinPadView(
                        pinLength = uiState.enteredPin.length,
                        errorSignal = uiState.errorSignal,
                        isError = uiState.errorMessage != null,
                        enabled = uiState.isInputEnabled,
                        onDigitClick = onPinDigit,
                        onBackspaceClick = onPinBackspace,
                        onClearClick = onPinClear,
                    )
                } else {
                    PatternLockView(
                        enabled = uiState.isInputEnabled,
                        isError = uiState.errorMessage != null,
                        resetSignal = uiState.patternResetSignal,
                        onPatternComplete = onPatternComplete,
                    )
                }

                if (uiState.showForgotKeyAction) {
                    Spacer(modifier = Modifier.height(20.dp))
                    TextButton(
                        onClick = onRequestResetDialog,
                        enabled = !uiState.isProcessing && !uiState.isResetting,
                    ) {
                        Text(
                            text = "Lupa kunci?",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary,
                        )
                    }
                }
            }
        }
    }

    if (uiState.showResetDialog) {
        OrganicConfirmDialog(
            title = "Atur ulang catatan tersembunyi?",
            message =
                "Kunci lama tidak dapat dipulihkan. Pengaturan ulang akan menghapus kunci dan seluruh catatan tersembunyi secara permanen.",
            confirmLabel = if (uiState.isResetting) "Menghapus..." else "Hapus & Atur Ulang",
            dismissLabel = "Batal",
            isDestructive = true,
            onConfirm = onConfirmResetVault,
            onDismiss = onDismissResetDialog,
        )
    }
}

@Composable
private fun LockTypeSegmentedToggle(
    selected: VaultLockType,
    onSelect: (VaultLockType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SpaceBridgeTheme.colors
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = colors.surfaceMuted,
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LockTypeOptionPill(
                label = "PIN 6 Digit",
                selected = selected == VaultLockType.PIN,
                onClick = { onSelect(VaultLockType.PIN) },
            )
            LockTypeOptionPill(
                label = "Pola 3x3",
                selected = selected == VaultLockType.PATTERN,
                onClick = { onSelect(VaultLockType.PATTERN) },
            )
        }
    }
}

@Composable
private fun LockTypeOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = SpaceBridgeTheme.colors
    Surface(
        modifier =
            Modifier
                .clip(CircleShape)
                .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) colors.surface else colors.surfaceMuted,
    ) {
        Text(
            text = label,
            style =
                MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
            color = if (selected) colors.textPrimary else colors.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

private fun resolveLockHeaderCopy(
    mode: VaultLockMode,
    step: VaultLockStep,
    lockType: VaultLockType,
): Pair<String, String> {
    val isPin = lockType == VaultLockType.PIN
    return when (step) {
        VaultLockStep.LOADING -> "Catatan Tersembunyi" to "Memeriksa status keamanan."
        VaultLockStep.SETUP_CREATE ->
            "Buat Kunci Privasi" to
                if (isPin) {
                    "Masukkan 6 digit PIN baru untuk catatan tersembunyi."
                } else {
                    "Gambar pola baru dengan minimal 4 titik."
                }

        VaultLockStep.SETUP_CONFIRM ->
            "Konfirmasi Kunci" to
                if (isPin) {
                    "Masukkan kembali 6 digit PIN yang sama."
                } else {
                    "Gambar kembali pola yang sama untuk konfirmasi."
                }

        VaultLockStep.UNLOCK -> {
            val title =
                if (mode == VaultLockMode.HIDE_NOTE) {
                    "Verifikasi untuk Menyembunyikan"
                } else {
                    "Catatan Tersembunyi"
                }
            val sub =
                if (isPin) {
                    "Masukkan 6 digit PIN Anda."
                } else {
                    "Gambar pola Anda untuk melanjutkan."
                }
            title to sub
        }

        VaultLockStep.CHANGE_VERIFY_CURRENT ->
            "Verifikasi Kunci Saat Ini" to
                if (isPin) {
                    "Masukkan 6 digit PIN yang aktif saat ini."
                } else {
                    "Gambar pola yang aktif saat ini."
                }

        VaultLockStep.CHANGE_CREATE_NEW ->
            "Buat Kunci Baru" to
                if (isPin) {
                    "Masukkan 6 digit PIN baru Anda."
                } else {
                    "Gambar pola baru dengan minimal 4 titik."
                }

        VaultLockStep.CHANGE_CONFIRM_NEW ->
            "Konfirmasi Kunci Baru" to
                if (isPin) {
                    "Masukkan kembali 6 digit PIN baru."
                } else {
                    "Gambar kembali pola baru untuk konfirmasi."
                }
    }
}
