package com.example.spacebridgeapp.core.data.vault

import com.example.spacebridgeapp.core.model.ChecklistItem
import com.example.spacebridgeapp.core.model.EncryptedHiddenNote
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteStatus
import com.example.spacebridgeapp.core.model.NoteType
import com.example.spacebridgeapp.core.model.VaultConfig
import com.example.spacebridgeapp.core.model.VaultLockType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class WrappedDekBundle(
    val lockType: VaultLockType,
    val kdfSalt: String,
    val kdfIterations: Int,
    val wrappedDek: String,
    val wrappedDekIv: String,
)

data class EncryptedPayload(
    val ciphertext: String,
    val iv: String,
)

@Serializable
internal data class HiddenChecklistItemPayload(
    val id: String,
    val text: String,
    val checked: Boolean = false,
)

@Serializable
internal data class HiddenNotePayload(
    val type: String,
    val title: String = "",
    val body: String = "",
    val items: List<HiddenChecklistItemPayload> = emptyList(),
    val pinned: Boolean = false,
)

object VaultCrypto {
    const val PIN_LENGTH = 6
    const val MIN_PATTERN_NODES = 4
    const val DEFAULT_KDF_ITERATIONS = 210_000
    private const val KEY_LENGTH_BITS = 256
    private const val DEK_LENGTH_BYTES = 32
    private const val SALT_LENGTH_BYTES = 16
    private const val IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

    private val secureRandom = SecureRandom()
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun isValidPin(pin: String): Boolean = pin.length == PIN_LENGTH && pin.all { it.isDigit() }

    fun isValidPattern(nodes: List<Int>): Boolean =
        nodes.size >= MIN_PATTERN_NODES &&
            nodes.all { it in 0..8 } &&
            nodes.distinct().size == nodes.size

    fun formatPinSecret(pin: String): CharArray = "pin:$pin".toCharArray()

    fun formatPatternSecret(nodes: List<Int>): CharArray = "pattern:${nodes.joinToString("-")}".toCharArray()

    fun generateDek(): ByteArray = ByteArray(DEK_LENGTH_BYTES).also { secureRandom.nextBytes(it) }

    fun wrapDek(
        dek: ByteArray,
        secret: CharArray,
        lockType: VaultLockType,
        iterations: Int = DEFAULT_KDF_ITERATIONS,
    ): WrappedDekBundle {
        val salt = ByteArray(SALT_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val kek = deriveKek(secret = secret, salt = salt, iterations = iterations)
        return try {
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(kek, "AES"),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv),
            )
            val wrapped = cipher.doFinal(dek)
            WrappedDekBundle(
                lockType = lockType,
                kdfSalt = encodeBase64(salt),
                kdfIterations = iterations,
                wrappedDek = encodeBase64(wrapped),
                wrappedDekIv = encodeBase64(iv),
            )
        } finally {
            kek.fill(0)
        }
    }

    fun unwrapDek(
        config: VaultConfig,
        secret: CharArray,
    ): ByteArray? {
        val salt = decodeBase64(config.kdfSalt) ?: return null
        val iv = decodeBase64(config.wrappedDekIv) ?: return null
        val wrapped = decodeBase64(config.wrappedDek) ?: return null
        val kek = deriveKek(secret = secret, salt = salt, iterations = config.kdfIterations)
        return try {
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(kek, "AES"),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv),
            )
            cipher.doFinal(wrapped)
        } catch (_: GeneralSecurityException) {
            null
        } finally {
            kek.fill(0)
        }
    }

    fun encryptNote(
        note: Note,
        dek: ByteArray,
    ): EncryptedPayload {
        val payload =
            HiddenNotePayload(
                type = if (note.type == NoteType.CHECKLIST) "checklist" else "text",
                title = note.title.take(200),
                body = if (note.type == NoteType.CHECKLIST) "" else note.body.take(20_000),
                items =
                    if (note.type == NoteType.TEXT) {
                        emptyList()
                    } else {
                        note.items.take(500).map { item ->
                            HiddenChecklistItemPayload(
                                id = item.id,
                                text = item.text.take(1_000),
                                checked = item.checked,
                            )
                        }
                    },
                pinned = note.pinned,
            )
        val plainBytes = json.encodeToString(HiddenNotePayload.serializer(), payload).toByteArray(Charsets.UTF_8)
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(dek, "AES"),
            GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv),
        )
        val ciphertext = cipher.doFinal(plainBytes)
        plainBytes.fill(0)
        return EncryptedPayload(
            ciphertext = encodeBase64(ciphertext),
            iv = encodeBase64(iv),
        )
    }

    fun decryptNote(
        encrypted: EncryptedHiddenNote,
        dek: ByteArray,
    ): Note? {
        val iv = decodeBase64(encrypted.iv) ?: return null
        val ciphertext = decodeBase64(encrypted.ciphertext) ?: return null
        return try {
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(dek, "AES"),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv),
            )
            val plainBytes = cipher.doFinal(ciphertext)
            val payload =
                try {
                    json.decodeFromString(
                        HiddenNotePayload.serializer(),
                        plainBytes.toString(Charsets.UTF_8),
                    )
                } finally {
                    plainBytes.fill(0)
                }
            Note(
                id = encrypted.id,
                type = if (payload.type.equals("checklist", ignoreCase = true)) NoteType.CHECKLIST else NoteType.TEXT,
                title = payload.title,
                body = payload.body,
                items =
                    payload.items.map { item ->
                        ChecklistItem(
                            id = item.id,
                            text = item.text,
                            checked = item.checked,
                        )
                    },
                pinned = payload.pinned,
                labelIds = emptyList(),
                attachmentIds = emptyList(),
                status = NoteStatus.ACTIVE,
                trashedAt = null,
                createdAt = encrypted.createdAt,
                updatedAt = encrypted.updatedAt,
                hasPendingWrites = encrypted.hasPendingWrites,
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun deriveKek(
        secret: CharArray,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray {
        val spec = PBEKeySpec(secret, salt, iterations, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encodeBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    private fun decodeBase64(value: String): ByteArray? =
        try {
            Base64.getDecoder().decode(value)
        } catch (_: IllegalArgumentException) {
            null
        }
}
