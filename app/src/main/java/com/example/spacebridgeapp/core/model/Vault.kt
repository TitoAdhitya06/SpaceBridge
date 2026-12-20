package com.example.spacebridgeapp.core.model

import java.time.Instant

enum class VaultLockType {
    PIN,
    PATTERN,
}

data class VaultConfig(
    val lockType: VaultLockType,
    val kdfSalt: String,
    val kdfIterations: Int,
    val wrappedDek: String,
    val wrappedDekIv: String,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
)

data class EncryptedHiddenNote(
    val id: String,
    val ciphertext: String,
    val iv: String,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
    val hasPendingWrites: Boolean = false,
)
