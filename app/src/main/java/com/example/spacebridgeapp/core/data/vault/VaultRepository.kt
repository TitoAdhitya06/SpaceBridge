package com.example.spacebridgeapp.core.data.vault

import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.VaultConfig
import com.example.spacebridgeapp.core.model.VaultLockType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface VaultRepository {
    val isUnlocked: StateFlow<Boolean>
    val attemptState: StateFlow<VaultAttemptState>

    fun observeVaultConfig(): Flow<VaultConfig?>

    suspend fun getVaultConfig(): VaultConfig?

    suspend fun setupVault(
        lockType: VaultLockType,
        secret: CharArray,
    ): Result<Unit>

    suspend fun unlockVault(secret: CharArray): Result<Boolean>

    suspend fun changeLock(
        currentSecret: CharArray,
        newLockType: VaultLockType,
        newSecret: CharArray,
    ): Result<Boolean>

    suspend fun resetVault(): Result<Unit>

    fun lockVault()

    fun remainingCooldownSeconds(): Int

    fun observeHiddenNotes(): Flow<List<Note>>

    fun observeHiddenNote(id: String): Flow<Note?>

    fun newHiddenNoteId(): String

    suspend fun saveHiddenNote(
        note: Note,
        isNew: Boolean,
    ): Result<Unit>

    suspend fun setHiddenNotePinned(
        note: Note,
        pinned: Boolean,
    ): Result<Unit>

    suspend fun deleteHiddenNotePermanently(id: String): Result<Unit>

    suspend fun hideNoteFromMain(note: Note): Result<Unit>

    suspend fun unhideNoteToMain(note: Note): Result<Unit>
}
