package com.example.spacebridgeapp.core.data.vault

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultSessionManagerTest {
    @Test
    fun `unlock stores defensive copy and lock immediately clears session`() {
        val manager = VaultSessionManager()
        val dek = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        assertFalse(manager.isUnlocked.value)
        assertNull(manager.getDekCopy())

        manager.unlock(dek)
        dek.fill(0)

        assertTrue(manager.isUnlocked.value)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8), manager.getDekCopy())

        manager.lock()
        assertFalse(manager.isUnlocked.value)
        assertNull(manager.getDekCopy())
    }

    @Test
    fun `failed attempts trigger 30 second cooldown on fifth failure`() {
        var nowMs = 10_000L
        val manager = VaultSessionManager(clockMs = { nowMs })

        repeat(4) {
            manager.recordFailedAttempt()
            assertFalse(manager.isCoolingDown())
        }

        manager.recordFailedAttempt()
        assertTrue(manager.isCoolingDown())
        assertEquals(30, manager.remainingCooldownSeconds())

        nowMs += 30_000L
        assertFalse(manager.isCoolingDown())
        assertEquals(0, manager.remainingCooldownSeconds())
    }
}
