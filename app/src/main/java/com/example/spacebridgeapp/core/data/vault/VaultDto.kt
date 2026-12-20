package com.example.spacebridgeapp.core.data.vault

import com.example.spacebridgeapp.core.model.EncryptedHiddenNote
import com.example.spacebridgeapp.core.model.VaultConfig
import com.example.spacebridgeapp.core.model.VaultLockType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

fun VaultLockType.toFirestoreValue(): String =
    when (this) {
        VaultLockType.PIN -> "pin"
        VaultLockType.PATTERN -> "pattern"
    }

fun String?.toVaultLockType(): VaultLockType? =
    when (this?.lowercase()) {
        "pin" -> VaultLockType.PIN
        "pattern" -> VaultLockType.PATTERN
        else -> null
    }

fun WrappedDekBundle.toCreateFirestoreMap(): Map<String, Any?> =
    mapOf(
        "lockType" to lockType.toFirestoreValue(),
        "kdfSalt" to kdfSalt,
        "kdfIterations" to kdfIterations,
        "wrappedDek" to wrappedDek,
        "wrappedDekIv" to wrappedDekIv,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "schemaVersion" to 1,
    )

fun WrappedDekBundle.toUpdateFirestoreMap(): Map<String, Any?> =
    mapOf(
        "lockType" to lockType.toFirestoreValue(),
        "kdfSalt" to kdfSalt,
        "kdfIterations" to kdfIterations,
        "wrappedDek" to wrappedDek,
        "wrappedDekIv" to wrappedDekIv,
        "updatedAt" to FieldValue.serverTimestamp(),
        "schemaVersion" to 1,
    )

fun DocumentSnapshot.toVaultConfig(): VaultConfig? {
    if (!exists()) return null
    val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
    val lockType = (data["lockType"] as? String).toVaultLockType() ?: return null
    val kdfSalt = data["kdfSalt"] as? String ?: return null
    val kdfIterations = (data["kdfIterations"] as? Number)?.toInt() ?: return null
    val wrappedDek = data["wrappedDek"] as? String ?: return null
    val wrappedDekIv = data["wrappedDekIv"] as? String ?: return null
    return VaultConfig(
        lockType = lockType,
        kdfSalt = kdfSalt,
        kdfIterations = kdfIterations,
        wrappedDek = wrappedDek,
        wrappedDekIv = wrappedDekIv,
        createdAt = (data["createdAt"] as? Timestamp)?.toInstant(),
        updatedAt = (data["updatedAt"] as? Timestamp)?.toInstant(),
    )
}

fun EncryptedPayload.toCreateFirestoreMap(): Map<String, Any?> =
    mapOf(
        "ciphertext" to ciphertext,
        "iv" to iv,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
        "schemaVersion" to 1,
    )

fun EncryptedPayload.toUpdateFirestoreMap(): Map<String, Any?> =
    mapOf(
        "ciphertext" to ciphertext,
        "iv" to iv,
        "updatedAt" to FieldValue.serverTimestamp(),
        "schemaVersion" to 1,
    )

fun DocumentSnapshot.toEncryptedHiddenNote(): EncryptedHiddenNote? {
    if (!exists()) return null
    val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
    val ciphertext = data["ciphertext"] as? String ?: return null
    val iv = data["iv"] as? String ?: return null
    return EncryptedHiddenNote(
        id = id,
        ciphertext = ciphertext,
        iv = iv,
        createdAt = (data["createdAt"] as? Timestamp)?.toInstant(),
        updatedAt = (data["updatedAt"] as? Timestamp)?.toInstant(),
        hasPendingWrites = metadata.hasPendingWrites(),
    )
}
