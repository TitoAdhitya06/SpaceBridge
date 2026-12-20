package com.example.spacebridgeapp.core.data.vault

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VaultAttemptState(
    val failedAttempts: Int = 0,
    val lockoutUntilEpochMs: Long = 0L,
) {
    fun remainingCooldownSeconds(nowEpochMs: Long = System.currentTimeMillis()): Int {
        val remainingMs = lockoutUntilEpochMs - nowEpochMs
        return if (remainingMs <= 0L) 0 else ((remainingMs + 999L) / 1000L).toInt()
    }
}

class VaultSessionManager(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val lockObj = Any()
    private var activeDek: ByteArray? = null

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _attemptState = MutableStateFlow(VaultAttemptState())
    val attemptState: StateFlow<VaultAttemptState> = _attemptState.asStateFlow()

    fun unlock(dek: ByteArray) {
        synchronized(lockObj) {
            activeDek?.fill(0)
            activeDek = dek.copyOf()
            _isUnlocked.value = true
            _attemptState.value = VaultAttemptState()
        }
    }

    fun getDekCopy(): ByteArray? =
        synchronized(lockObj) {
            activeDek?.copyOf()
        }

    fun lock() {
        synchronized(lockObj) {
            activeDek?.fill(0)
            activeDek = null
            _isUnlocked.value = false
        }
    }

    fun isCoolingDown(): Boolean = _attemptState.value.remainingCooldownSeconds(clockMs()) > 0

    fun remainingCooldownSeconds(): Int = _attemptState.value.remainingCooldownSeconds(clockMs())

    fun recordFailedAttempt(): VaultAttemptState =
        synchronized(lockObj) {
            val nextAttempts = _attemptState.value.failedAttempts + 1
            val cooldownSeconds =
                when {
                    nextAttempts < MAX_ATTEMPTS_BEFORE_COOLDOWN -> 0L
                    nextAttempts < MAX_ATTEMPTS_BEFORE_COOLDOWN * 2 -> 30L
                    else -> 60L
                }
            val lockoutUntil =
                if (cooldownSeconds > 0L) {
                    clockMs() + cooldownSeconds * 1000L
                } else {
                    0L
                }
            val updated =
                VaultAttemptState(
                    failedAttempts = nextAttempts,
                    lockoutUntilEpochMs = lockoutUntil,
                )
            _attemptState.value = updated
            updated
        }

    fun clearFailedAttempts() {
        synchronized(lockObj) {
            _attemptState.value = VaultAttemptState()
        }
    }

    companion object {
        const val MAX_ATTEMPTS_BEFORE_COOLDOWN = 5
    }
}
