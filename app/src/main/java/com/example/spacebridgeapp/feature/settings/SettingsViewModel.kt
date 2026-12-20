package com.example.spacebridgeapp.feature.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.spacebridgeapp.core.data.auth.AuthRepository
import com.example.spacebridgeapp.core.data.cache.FileCacheManager
import com.example.spacebridgeapp.core.data.drive.DriveAuthManager
import com.example.spacebridgeapp.core.data.drive.DriveConsentCoordinator
import com.example.spacebridgeapp.core.data.drive.DriveConsentOutcome
import com.example.spacebridgeapp.core.data.network.NetworkObserver
import com.example.spacebridgeapp.core.data.prefs.PreferencesRepository
import com.example.spacebridgeapp.core.data.vault.VaultRepository
import com.example.spacebridgeapp.core.model.AppUser
import com.example.spacebridgeapp.core.model.VaultLockType
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SettingsEvent {
    data class ShowSnackbar(
        val message: String,
    ) : SettingsEvent

    data class LaunchConsent(
        val intentSenderRequest: IntentSenderRequest,
    ) : SettingsEvent

    data object SignedOut : SettingsEvent
}

enum class ThemeOption(
    val modeValue: String?,
    val label: String,
) {
    SYSTEM(null, "Ikuti Sistem"),
    LIGHT("light", "Terang"),
    DARK("dark", "Gelap"),
    ;

    companion object {
        fun fromModeValue(mode: String?): ThemeOption =
            when (mode) {
                "light" -> LIGHT
                "dark" -> DARK
                else -> SYSTEM
            }
    }
}

data class SettingsUiState(
    val currentUser: AppUser? = null,
    val isDriveAuthorized: Boolean = false,
    val isWifiOnlyUpload: Boolean = true,
    val isConnected: Boolean = true,
    val cacheSizeBytes: Long = 0L,
    val isClearingCache: Boolean = false,
    val isCacheClearedSuccess: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val deleteAccountError: String? = null,
    val themeOption: ThemeOption = ThemeOption.SYSTEM,
    val vaultLockType: VaultLockType? = null,
    val isResettingVault: Boolean = false,
    val appVersion: String = "v3.0 (Build 30)",
    val isSignedOut: Boolean = false,
) {
    val isVaultConfigured: Boolean
        get() = vaultLockType != null
}

class SettingsViewModel(
    private val authRepository: AuthRepository,
    private val preferencesRepository: PreferencesRepository,
    private val fileCacheManager: FileCacheManager,
    private val networkObserver: NetworkObserver,
    private val driveAuthManager: DriveAuthManager? = null,
    private val vaultRepository: VaultRepository? = null,
) : ViewModel() {
    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events: Flow<SettingsEvent> = _events.receiveAsFlow()

    private val localState = MutableStateFlow(LocalSettingsState())

    private data class LocalSettingsState(
        val cacheSizeBytes: Long = 0L,
        val isClearingCache: Boolean = false,
        val isCacheClearedSuccess: Boolean = false,
        val isDeletingAccount: Boolean = false,
        val deleteAccountError: String? = null,
        val isResettingVault: Boolean = false,
        val isSignedOut: Boolean = false,
    )

    private data class AccountState(
        val user: AppUser?,
        val isDriveAuthorized: Boolean,
    )

    private data class PrefsState(
        val wifiOnly: Boolean,
        val themeOption: ThemeOption,
    )

    private val driveAuthFlow: Flow<Boolean> =
        driveAuthManager?.isAuthorized ?: preferencesRepository.isDriveAuthorized

    private val accountFlow =
        combine(authRepository.currentUser, driveAuthFlow) { user, isDriveAuthorized ->
            AccountState(user, isDriveAuthorized)
        }

    private val prefsFlow =
        combine(preferencesRepository.isWifiOnlyUpload, preferencesRepository.themeMode) { wifiOnly, themeMode ->
            PrefsState(wifiOnly, ThemeOption.fromModeValue(themeMode))
        }

    private val vaultLockTypeFlow: Flow<VaultLockType?> =
        vaultRepository?.observeVaultConfig()?.let { configFlow ->
            combine(configFlow, flowOf(Unit)) { config, _ -> config?.lockType }
        } ?: flowOf(null)

    val uiState: StateFlow<SettingsUiState> =
        combine(
            accountFlow,
            prefsFlow,
            networkObserver.isConnected,
            localState,
            vaultLockTypeFlow,
        ) { account, prefs, isConnected, local, vaultLockType ->
            SettingsUiState(
                currentUser = account.user,
                isDriveAuthorized = account.isDriveAuthorized,
                isWifiOnlyUpload = prefs.wifiOnly,
                themeOption = prefs.themeOption,
                vaultLockType = vaultLockType,
                isResettingVault = local.isResettingVault,
                isConnected = isConnected,
                cacheSizeBytes = local.cacheSizeBytes,
                isClearingCache = local.isClearingCache,
                isCacheClearedSuccess = local.isCacheClearedSuccess,
                isDeletingAccount = local.isDeletingAccount,
                deleteAccountError = local.deleteAccountError,
                isSignedOut = local.isSignedOut,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = SettingsUiState(),
        )

    init {
        refreshCacheSize()
    }

    fun onToggleWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setWifiOnlyUpload(enabled)
        }
    }

    fun onSelectTheme(option: ThemeOption) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(option.modeValue)
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val size = fileCacheManager.getCacheSizeBytes()
            localState.update { it.copy(cacheSizeBytes = size) }
        }
    }

    fun onClearCache() {
        if (localState.value.isClearingCache) return

        viewModelScope.launch {
            localState.update { it.copy(isClearingCache = true, isCacheClearedSuccess = false) }
            val cleared =
                try {
                    fileCacheManager.clearCache()
                    val newSize = fileCacheManager.getCacheSizeBytes()
                    localState.update {
                        it.copy(
                            isCacheClearedSuccess = true,
                            cacheSizeBytes = newSize,
                        )
                    }
                    true
                } finally {
                    localState.update { it.copy(isClearingCache = false) }
                }

            if (cleared) {
                delay(2000L)
                localState.update { it.copy(isCacheClearedSuccess = false) }
            }
        }
    }

    fun onSignOut() {
        viewModelScope.launch {
            authRepository.signOut()
            localState.update { it.copy(isSignedOut = true) }
            _events.send(SettingsEvent.SignedOut)
        }
    }

    fun onDeleteAccount(
        activity: Activity,
        trashDriveFolder: Boolean,
    ) {
        if (localState.value.isDeletingAccount) return

        viewModelScope.launch {
            localState.update { it.copy(isDeletingAccount = true, deleteAccountError = null) }
            try {
                val result = authRepository.deleteAccount(activity, trashDriveFolder)
                if (result.isSuccess) {
                    localState.update { it.copy(isSignedOut = true) }
                    _events.send(SettingsEvent.SignedOut)
                } else {
                    val error = result.exceptionOrNull()?.message ?: "Gagal menghapus akun"
                    localState.update { it.copy(deleteAccountError = error) }
                }
            } finally {
                localState.update { it.copy(isDeletingAccount = false) }
            }
        }
    }

    fun clearDeleteAccountError() {
        localState.update { it.copy(deleteAccountError = null) }
    }

    fun onVaultNotice(message: String) {
        viewModelScope.launch {
            _events.send(SettingsEvent.ShowSnackbar(message))
        }
    }

    fun onResetVault() {
        val repo = vaultRepository ?: return
        if (localState.value.isResettingVault) return
        viewModelScope.launch {
            localState.update { it.copy(isResettingVault = true) }
            try {
                val result = repo.resetVault()
                if (result.isSuccess) {
                    _events.send(SettingsEvent.ShowSnackbar("Catatan tersembunyi telah diatur ulang."))
                } else {
                    _events.send(SettingsEvent.ShowSnackbar("Gagal mengatur ulang catatan tersembunyi."))
                }
            } finally {
                localState.update { it.copy(isResettingVault = false) }
            }
        }
    }

    fun connectDrive(activity: Activity? = null) {
        val manager = driveAuthManager ?: return
        viewModelScope.launch {
            handleConsentOutcome(DriveConsentCoordinator.authorize(manager, activity))
        }
    }

    fun handleConsentResult(
        resultCode: Int,
        data: Intent?,
    ) {
        val manager = driveAuthManager ?: return
        viewModelScope.launch {
            handleConsentOutcome(DriveConsentCoordinator.handleConsentResult(manager, resultCode, data))
        }
    }

    private suspend fun handleConsentOutcome(outcome: DriveConsentOutcome) {
        when (outcome) {
            is DriveConsentOutcome.Granted -> _events.send(SettingsEvent.ShowSnackbar("Akses Google Drive berhasil terhubung"))
            is DriveConsentOutcome.NeedsConsent -> _events.send(SettingsEvent.LaunchConsent(outcome.request))
            is DriveConsentOutcome.Cancelled -> _events.send(SettingsEvent.ShowSnackbar("Izin akses Google Drive dibatalkan"))
            is DriveConsentOutcome.Failed ->
                _events.send(SettingsEvent.ShowSnackbar("Gagal menghubungkan Google Drive: ${outcome.reason}"))
        }
    }

    companion object {
        fun provideFactory(
            authRepository: AuthRepository,
            preferencesRepository: PreferencesRepository,
            fileCacheManager: FileCacheManager,
            networkObserver: NetworkObserver,
            driveAuthManager: DriveAuthManager? = null,
            vaultRepository: VaultRepository? = null,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    SettingsViewModel(
                        authRepository = authRepository,
                        preferencesRepository = preferencesRepository,
                        fileCacheManager = fileCacheManager,
                        networkObserver = networkObserver,
                        driveAuthManager = driveAuthManager,
                        vaultRepository = vaultRepository,
                    )
                }
            }
    }
}
