package com.example.spacebridgeapp.feature.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.spacebridgeapp.core.data.notes.NotesRepository
import com.example.spacebridgeapp.core.data.vault.VaultCrypto
import com.example.spacebridgeapp.core.data.vault.VaultRepository
import com.example.spacebridgeapp.core.model.VaultLockType
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VaultLockMode {
    OPEN_VAULT,
    HIDE_NOTE,
    SETUP_ONLY,
    CHANGE_LOCK,
    ;

    companion object {
        fun fromString(value: String?): VaultLockMode = entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: OPEN_VAULT
    }
}

enum class VaultLockStep {
    LOADING,
    SETUP_CREATE,
    SETUP_CONFIRM,
    UNLOCK,
    CHANGE_VERIFY_CURRENT,
    CHANGE_CREATE_NEW,
    CHANGE_CONFIRM_NEW,
}

data class VaultLockUiState(
    val mode: VaultLockMode = VaultLockMode.OPEN_VAULT,
    val step: VaultLockStep = VaultLockStep.LOADING,
    val selectedLockType: VaultLockType = VaultLockType.PIN,
    val enteredPin: String = "",
    val errorMessage: String? = null,
    val errorSignal: Int = 0,
    val patternResetSignal: Int = 0,
    val isProcessing: Boolean = false,
    val cooldownSeconds: Int = 0,
    val showResetDialog: Boolean = false,
    val isResetting: Boolean = false,
) {
    val canSwitchLockType: Boolean
        get() = step == VaultLockStep.SETUP_CREATE || step == VaultLockStep.CHANGE_CREATE_NEW

    val showIrrecoverableWarning: Boolean
        get() =
            step == VaultLockStep.SETUP_CREATE ||
                step == VaultLockStep.SETUP_CONFIRM ||
                step == VaultLockStep.CHANGE_CREATE_NEW ||
                step == VaultLockStep.CHANGE_CONFIRM_NEW

    val showForgotKeyAction: Boolean
        get() = step == VaultLockStep.UNLOCK || step == VaultLockStep.CHANGE_VERIFY_CURRENT

    val isInputEnabled: Boolean
        get() = !isProcessing && !isResetting && cooldownSeconds == 0 && step != VaultLockStep.LOADING
}

sealed interface VaultLockEvent {
    data object OpenHiddenNotes : VaultLockEvent

    data class NoteHidden(
        val hadAttachments: Boolean,
    ) : VaultLockEvent

    data object SetupCompleted : VaultLockEvent

    data object LockChanged : VaultLockEvent

    data object VaultReset : VaultLockEvent

    data class ShowErrorAndClose(
        val message: String,
    ) : VaultLockEvent
}

class VaultLockViewModel(
    private val vaultRepository: VaultRepository,
    private val notesRepository: NotesRepository,
    private val mode: VaultLockMode,
    private val pendingNoteId: String?,
) : ViewModel() {
    private val _uiState = MutableStateFlow(VaultLockUiState(mode = mode))
    val uiState: StateFlow<VaultLockUiState> = _uiState.asStateFlow()

    private val _events = Channel<VaultLockEvent>(Channel.BUFFERED)
    val events: Flow<VaultLockEvent> = _events.receiveAsFlow()

    private var draftSecret: CharArray? = null
    private var verifiedCurrentSecret: CharArray? = null
    private var cooldownJob: Job? = null

    init {
        loadInitialConfig()
    }

    private fun loadInitialConfig() {
        viewModelScope.launch {
            val config = vaultRepository.getVaultConfig()
            val remaining = vaultRepository.remainingCooldownSeconds()
            when (mode) {
                VaultLockMode.OPEN_VAULT,
                VaultLockMode.HIDE_NOTE,
                -> {
                    if (config == null) {
                        _uiState.update {
                            it.copy(
                                step = VaultLockStep.SETUP_CREATE,
                                selectedLockType = VaultLockType.PIN,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                step = VaultLockStep.UNLOCK,
                                selectedLockType = config.lockType,
                                cooldownSeconds = remaining,
                            )
                        }
                        if (remaining > 0) startCooldownTicker()
                    }
                }

                VaultLockMode.SETUP_ONLY -> {
                    if (config != null) {
                        _events.send(VaultLockEvent.SetupCompleted)
                    } else {
                        _uiState.update {
                            it.copy(
                                step = VaultLockStep.SETUP_CREATE,
                                selectedLockType = VaultLockType.PIN,
                            )
                        }
                    }
                }

                VaultLockMode.CHANGE_LOCK -> {
                    if (config == null) {
                        _uiState.update {
                            it.copy(
                                step = VaultLockStep.SETUP_CREATE,
                                selectedLockType = VaultLockType.PIN,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                step = VaultLockStep.CHANGE_VERIFY_CURRENT,
                                selectedLockType = config.lockType,
                                cooldownSeconds = remaining,
                            )
                        }
                        if (remaining > 0) startCooldownTicker()
                    }
                }
            }
        }
    }

    fun onSelectLockType(type: VaultLockType) {
        if (!_uiState.value.canSwitchLockType || _uiState.value.isProcessing) return
        clearDraftSecret()
        _uiState.update {
            it.copy(
                selectedLockType = type,
                enteredPin = "",
                errorMessage = null,
                patternResetSignal = it.patternResetSignal + 1,
            )
        }
    }

    fun onPinDigit(digit: Char) {
        val state = _uiState.value
        if (!state.isInputEnabled || state.selectedLockType != VaultLockType.PIN) return
        if (!digit.isDigit() || state.enteredPin.length >= VaultCrypto.PIN_LENGTH) return

        val nextPin = state.enteredPin + digit
        _uiState.update { it.copy(enteredPin = nextPin, errorMessage = null) }
        if (nextPin.length == VaultCrypto.PIN_LENGTH) {
            submitSecret(VaultCrypto.formatPinSecret(nextPin))
        }
    }

    fun onPinBackspace() {
        val state = _uiState.value
        if (!state.isInputEnabled || state.enteredPin.isEmpty()) return
        _uiState.update {
            it.copy(
                enteredPin = it.enteredPin.dropLast(1),
                errorMessage = null,
            )
        }
    }

    fun onPinClear() {
        val state = _uiState.value
        if (!state.isInputEnabled) return
        _uiState.update { it.copy(enteredPin = "", errorMessage = null) }
    }

    fun onPatternComplete(nodes: List<Int>) {
        val state = _uiState.value
        if (!state.isInputEnabled || state.selectedLockType != VaultLockType.PATTERN) return
        if (!VaultCrypto.isValidPattern(nodes)) {
            triggerError("Hubungkan minimal ${VaultCrypto.MIN_PATTERN_NODES} titik.")
            return
        }
        submitSecret(VaultCrypto.formatPatternSecret(nodes))
    }

    fun onBackFromConfirmStep() {
        val state = _uiState.value
        if (state.isProcessing) return
        clearDraftSecret()
        val previousStep =
            when (state.step) {
                VaultLockStep.SETUP_CONFIRM -> VaultLockStep.SETUP_CREATE
                VaultLockStep.CHANGE_CONFIRM_NEW -> VaultLockStep.CHANGE_CREATE_NEW
                else -> return
            }
        _uiState.update {
            it.copy(
                step = previousStep,
                enteredPin = "",
                errorMessage = null,
                patternResetSignal = it.patternResetSignal + 1,
            )
        }
    }

    fun onRequestResetDialog() {
        _uiState.update { it.copy(showResetDialog = true) }
    }

    fun onDismissResetDialog() {
        if (_uiState.value.isResetting) return
        _uiState.update { it.copy(showResetDialog = false) }
    }

    fun onConfirmResetVault() {
        if (_uiState.value.isResetting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isResetting = true, errorMessage = null) }
            val result = vaultRepository.resetVault()
            if (result.isSuccess) {
                _uiState.update { it.copy(isResetting = false, showResetDialog = false) }
                _events.send(VaultLockEvent.VaultReset)
            } else {
                _uiState.update {
                    it.copy(
                        isResetting = false,
                        showResetDialog = false,
                        errorMessage = "Gagal mengatur ulang. Periksa koneksi internet Anda.",
                    )
                }
            }
        }
    }

    private fun submitSecret(secret: CharArray) {
        val state = _uiState.value
        when (state.step) {
            VaultLockStep.SETUP_CREATE -> {
                clearDraftSecret()
                draftSecret = secret.copyOf()
                secret.fill('\u0000')
                _uiState.update {
                    it.copy(
                        step = VaultLockStep.SETUP_CONFIRM,
                        enteredPin = "",
                        errorMessage = null,
                        patternResetSignal = it.patternResetSignal + 1,
                    )
                }
            }

            VaultLockStep.SETUP_CONFIRM -> {
                val expected = draftSecret
                if (expected == null || !expected.contentEquals(secret)) {
                    secret.fill('\u0000')
                    val label = if (state.selectedLockType == VaultLockType.PIN) "PIN" else "Pola"
                    triggerError("$label konfirmasi tidak cocok. Coba lagi.")
                } else {
                    performSetup(state.selectedLockType, secret)
                }
            }

            VaultLockStep.UNLOCK -> {
                performUnlock(secret)
            }

            VaultLockStep.CHANGE_VERIFY_CURRENT -> {
                performVerifyCurrentForChange(secret)
            }

            VaultLockStep.CHANGE_CREATE_NEW -> {
                clearDraftSecret()
                draftSecret = secret.copyOf()
                secret.fill('\u0000')
                _uiState.update {
                    it.copy(
                        step = VaultLockStep.CHANGE_CONFIRM_NEW,
                        enteredPin = "",
                        errorMessage = null,
                        patternResetSignal = it.patternResetSignal + 1,
                    )
                }
            }

            VaultLockStep.CHANGE_CONFIRM_NEW -> {
                val expected = draftSecret
                if (expected == null || !expected.contentEquals(secret)) {
                    secret.fill('\u0000')
                    val label = if (state.selectedLockType == VaultLockType.PIN) "PIN" else "Pola"
                    triggerError("$label konfirmasi tidak cocok. Coba lagi.")
                } else {
                    performChangeLock(state.selectedLockType, secret)
                }
            }

            VaultLockStep.LOADING -> {
                secret.fill('\u0000')
            }
        }
    }

    private fun performSetup(
        lockType: VaultLockType,
        secret: CharArray,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val result = vaultRepository.setupVault(lockType = lockType, secret = secret)
            clearDraftSecret()
            if (result.isFailure) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        enteredPin = "",
                        patternResetSignal = it.patternResetSignal + 1,
                        errorMessage = "Gagal menyimpan kunci. Periksa koneksi lalu coba lagi.",
                    )
                }
                return@launch
            }
            when (mode) {
                VaultLockMode.OPEN_VAULT -> {
                    _uiState.update { it.copy(isProcessing = false) }
                    _events.send(VaultLockEvent.OpenHiddenNotes)
                }

                VaultLockMode.HIDE_NOTE -> {
                    completeHidePendingNote()
                }

                VaultLockMode.SETUP_ONLY,
                VaultLockMode.CHANGE_LOCK,
                -> {
                    vaultRepository.lockVault()
                    _uiState.update { it.copy(isProcessing = false) }
                    _events.send(VaultLockEvent.SetupCompleted)
                }
            }
        }
    }

    private fun performUnlock(secret: CharArray) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val result = vaultRepository.unlockVault(secret)
            result.fold(
                onSuccess = { unlocked ->
                    if (unlocked) {
                        if (mode == VaultLockMode.HIDE_NOTE) {
                            completeHidePendingNote()
                        } else {
                            _uiState.update { it.copy(isProcessing = false) }
                            _events.send(VaultLockEvent.OpenHiddenNotes)
                        }
                    } else {
                        handleWrongAttempt()
                    }
                },
                onFailure = { error ->
                    val cooldown = vaultRepository.remainingCooldownSeconds()
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            enteredPin = "",
                            cooldownSeconds = cooldown,
                            errorMessage = error.message ?: "Verifikasi gagal.",
                            errorSignal = it.errorSignal + 1,
                        )
                    }
                    if (cooldown > 0) startCooldownTicker()
                },
            )
        }
    }

    private fun performVerifyCurrentForChange(secret: CharArray) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val secretCopy = secret.copyOf()
            val result = vaultRepository.unlockVault(secret)
            result.fold(
                onSuccess = { unlocked ->
                    if (unlocked) {
                        vaultRepository.lockVault()
                        clearVerifiedCurrentSecret()
                        verifiedCurrentSecret = secretCopy
                        _uiState.update {
                            it.copy(
                                isProcessing = false,
                                step = VaultLockStep.CHANGE_CREATE_NEW,
                                enteredPin = "",
                                errorMessage = null,
                                patternResetSignal = it.patternResetSignal + 1,
                            )
                        }
                    } else {
                        secretCopy.fill('\u0000')
                        handleWrongAttempt()
                    }
                },
                onFailure = { error ->
                    secretCopy.fill('\u0000')
                    val cooldown = vaultRepository.remainingCooldownSeconds()
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            enteredPin = "",
                            cooldownSeconds = cooldown,
                            errorMessage = error.message ?: "Verifikasi gagal.",
                            errorSignal = it.errorSignal + 1,
                        )
                    }
                    if (cooldown > 0) startCooldownTicker()
                },
            )
        }
    }

    private fun performChangeLock(
        newLockType: VaultLockType,
        newSecret: CharArray,
    ) {
        val currentSecret = verifiedCurrentSecret
        if (currentSecret == null) {
            newSecret.fill('\u0000')
            _uiState.update {
                it.copy(
                    step = VaultLockStep.CHANGE_VERIFY_CURRENT,
                    enteredPin = "",
                    errorMessage = "Sesi verifikasi berakhir. Masukkan kunci saat ini.",
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val result =
                vaultRepository.changeLock(
                    currentSecret = currentSecret.copyOf(),
                    newLockType = newLockType,
                    newSecret = newSecret,
                )
            clearDraftSecret()
            clearVerifiedCurrentSecret()
            result.fold(
                onSuccess = { changed ->
                    vaultRepository.lockVault()
                    _uiState.update { it.copy(isProcessing = false) }
                    if (changed) {
                        _events.send(VaultLockEvent.LockChanged)
                    } else {
                        _events.send(VaultLockEvent.ShowErrorAndClose("Verifikasi kunci lama gagal."))
                    }
                },
                onFailure = {
                    vaultRepository.lockVault()
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            enteredPin = "",
                            patternResetSignal = it.patternResetSignal + 1,
                            errorMessage = "Gagal memperbarui kunci. Coba lagi.",
                        )
                    }
                },
            )
        }
    }

    private suspend fun completeHidePendingNote() {
        val targetId = pendingNoteId
        if (targetId.isNullOrBlank()) {
            vaultRepository.lockVault()
            _uiState.update { it.copy(isProcessing = false) }
            _events.send(VaultLockEvent.ShowErrorAndClose("Catatan tidak ditemukan."))
            return
        }
        val note = notesRepository.observeNote(targetId).first()
        if (note == null) {
            vaultRepository.lockVault()
            _uiState.update { it.copy(isProcessing = false) }
            _events.send(VaultLockEvent.ShowErrorAndClose("Catatan tidak ditemukan."))
            return
        }
        val hadAttachments = note.attachmentIds.isNotEmpty()
        val hideResult = vaultRepository.hideNoteFromMain(note)
        vaultRepository.lockVault()
        _uiState.update { it.copy(isProcessing = false) }
        if (hideResult.isSuccess) {
            _events.send(VaultLockEvent.NoteHidden(hadAttachments = hadAttachments))
        } else {
            _events.send(VaultLockEvent.ShowErrorAndClose("Gagal menyembunyikan catatan."))
        }
    }

    private fun handleWrongAttempt() {
        val cooldown = vaultRepository.remainingCooldownSeconds()
        val label = if (_uiState.value.selectedLockType == VaultLockType.PIN) "PIN" else "Pola"
        val message =
            if (cooldown > 0) {
                "Terlalu banyak percobaan. Coba lagi dalam $cooldown detik."
            } else {
                "$label salah. Silakan coba lagi."
            }
        _uiState.update {
            it.copy(
                isProcessing = false,
                enteredPin = "",
                cooldownSeconds = cooldown,
                errorMessage = message,
                errorSignal = it.errorSignal + 1,
            )
        }
        if (cooldown > 0) startCooldownTicker()
    }

    private fun triggerError(message: String) {
        _uiState.update {
            it.copy(
                enteredPin = "",
                errorMessage = message,
                errorSignal = it.errorSignal + 1,
            )
        }
    }

    private fun startCooldownTicker() {
        cooldownJob?.cancel()
        cooldownJob =
            viewModelScope.launch {
                while (true) {
                    val remaining = vaultRepository.remainingCooldownSeconds()
                    _uiState.update {
                        it.copy(
                            cooldownSeconds = remaining,
                            errorMessage =
                                if (remaining > 0) {
                                    "Terlalu banyak percobaan. Coba lagi dalam $remaining detik."
                                } else {
                                    null
                                },
                        )
                    }
                    if (remaining <= 0) break
                    delay(1_000L)
                }
            }
    }

    private fun clearDraftSecret() {
        draftSecret?.fill('\u0000')
        draftSecret = null
    }

    private fun clearVerifiedCurrentSecret() {
        verifiedCurrentSecret?.fill('\u0000')
        verifiedCurrentSecret = null
    }

    override fun onCleared() {
        super.onCleared()
        cooldownJob?.cancel()
        clearDraftSecret()
        clearVerifiedCurrentSecret()
    }

    companion object {
        fun provideFactory(
            vaultRepository: VaultRepository,
            notesRepository: NotesRepository,
            mode: VaultLockMode,
            pendingNoteId: String? = null,
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    VaultLockViewModel(
                        vaultRepository = vaultRepository,
                        notesRepository = notesRepository,
                        mode = mode,
                        pendingNoteId = pendingNoteId,
                    )
                }
            }
    }
}
