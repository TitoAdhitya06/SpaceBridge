package com.example.spacebridgeapp.core.data.vault

import com.example.spacebridgeapp.core.model.ChecklistItem
import com.example.spacebridgeapp.core.model.EncryptedHiddenNote
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteType
import com.example.spacebridgeapp.core.model.VaultConfig
import com.example.spacebridgeapp.core.model.VaultLockType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultCryptoTest {
    @Test
    fun `wrapDek and unwrapDek roundtrip succeeds for valid 6 digit PIN`() {
        val dek = VaultCrypto.generateDek()
        val bundle =
            VaultCrypto.wrapDek(
                dek = dek,
                secret = VaultCrypto.formatPinSecret("123456"),
                lockType = VaultLockType.PIN,
                iterations = 10_000,
            )
        val config =
            VaultConfig(
                lockType = bundle.lockType,
                kdfSalt = bundle.kdfSalt,
                kdfIterations = bundle.kdfIterations,
                wrappedDek = bundle.wrappedDek,
                wrappedDekIv = bundle.wrappedDekIv,
            )

        val unwrapped = VaultCrypto.unwrapDek(config, VaultCrypto.formatPinSecret("123456"))
        assertNotNull(unwrapped)
        assertArrayEquals(dek, unwrapped)
    }

    @Test
    fun `unwrapDek returns null for wrong PIN or pattern`() {
        val dek = VaultCrypto.generateDek()
        val bundle =
            VaultCrypto.wrapDek(
                dek = dek,
                secret = VaultCrypto.formatPatternSecret(listOf(0, 1, 2, 5, 8)),
                lockType = VaultLockType.PATTERN,
                iterations = 10_000,
            )
        val config =
            VaultConfig(
                lockType = bundle.lockType,
                kdfSalt = bundle.kdfSalt,
                kdfIterations = bundle.kdfIterations,
                wrappedDek = bundle.wrappedDek,
                wrappedDekIv = bundle.wrappedDekIv,
            )

        assertNull(VaultCrypto.unwrapDek(config, VaultCrypto.formatPatternSecret(listOf(0, 1, 2, 5, 7))))
        assertNull(VaultCrypto.unwrapDek(config, VaultCrypto.formatPinSecret("012580")))
    }

    @Test
    fun `encryptNote and decryptNote roundtrip preserves text and checklist content without leaking plaintext`() {
        val dek = VaultCrypto.generateDek()
        val checklistNote =
            Note(
                id = "hidden-1",
                type = NoteType.CHECKLIST,
                title = "Kode Akses Server",
                items =
                    listOf(
                        ChecklistItem(id = "i1", text = "Token produksi", checked = true),
                        ChecklistItem(id = "i2", text = "Cadangan kunci", checked = false),
                    ),
                pinned = true,
                labelIds = listOf("Rahasia"),
            )

        val encrypted = VaultCrypto.encryptNote(checklistNote, dek)
        assertFalse(encrypted.ciphertext.contains("Kode Akses Server"))
        assertFalse(encrypted.ciphertext.contains("Token produksi"))

        val decrypted =
            VaultCrypto.decryptNote(
                encrypted =
                    EncryptedHiddenNote(
                        id = checklistNote.id,
                        ciphertext = encrypted.ciphertext,
                        iv = encrypted.iv,
                    ),
                dek = dek,
            )

        assertNotNull(decrypted)
        assertEquals(checklistNote.id, decrypted?.id)
        assertEquals(NoteType.CHECKLIST, decrypted?.type)
        assertEquals("Kode Akses Server", decrypted?.title)
        assertEquals(true, decrypted?.pinned)
        assertEquals(2, decrypted?.items?.size)
        assertEquals("Token produksi", decrypted?.items?.first()?.text)
        assertTrue(decrypted?.items?.first()?.checked == true)
        assertTrue(decrypted?.labelIds?.isEmpty() == true)
    }

    @Test
    fun `encryptNote uses unique IV per encryption`() {
        val dek = VaultCrypto.generateDek()
        val note = Note(id = "n1", type = NoteType.TEXT, title = "Rahasia", body = "Isi yang sama")
        val first = VaultCrypto.encryptNote(note, dek)
        val second = VaultCrypto.encryptNote(note, dek)

        assertNotEquals(first.iv, second.iv)
        assertNotEquals(first.ciphertext, second.ciphertext)
    }

    @Test
    fun `decryptNote returns null with wrong DEK`() {
        val dekA = VaultCrypto.generateDek()
        val dekB = VaultCrypto.generateDek()
        val note = Note(id = "n2", type = NoteType.TEXT, title = "Judul", body = "Rahasia")
        val payload = VaultCrypto.encryptNote(note, dekA)

        val decrypted =
            VaultCrypto.decryptNote(
                EncryptedHiddenNote(id = "n2", ciphertext = payload.ciphertext, iv = payload.iv),
                dekB,
            )
        assertNull(decrypted)
    }

    @Test
    fun `PIN and pattern validators enforce 6 digits and min 4 unique nodes`() {
        assertTrue(VaultCrypto.isValidPin("004819"))
        assertFalse(VaultCrypto.isValidPin("1234"))
        assertFalse(VaultCrypto.isValidPin("12345a"))

        assertTrue(VaultCrypto.isValidPattern(listOf(0, 1, 2, 4)))
        assertFalse(VaultCrypto.isValidPattern(listOf(0, 1, 2)))
        assertFalse(VaultCrypto.isValidPattern(listOf(0, 1, 1, 2)))
        assertFalse(VaultCrypto.isValidPattern(listOf(0, 1, 2, 9)))
    }
}
