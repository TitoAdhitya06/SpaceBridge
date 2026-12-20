package com.example.spacebridgeapp.feature.vault

import com.example.spacebridgeapp.core.data.notes.NoteChanges
import com.example.spacebridgeapp.core.data.notes.NotesRepository
import com.example.spacebridgeapp.core.data.vault.VaultAttemptState
import com.example.spacebridgeapp.core.data.vault.VaultRepository
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteStatus
import com.example.spacebridgeapp.core.model.NoteType
import com.example.spacebridgeapp.core.model.VaultConfig
import com.example.spacebridgeapp.core.model.VaultLockType
import com.example.spacebridgeapp.feature.vault.components.intermediatePatternNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class VaultLockViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `setup flow auto submits on 6th digit and opens hidden notes after confirmation`() =
        runTest(testDispatcher) {
            val fakeVault = FakeVaultRepository(initialConfig = null)
            val viewModel =
                VaultLockViewModel(
                    vaultRepository = fakeVault,
                    notesRepository = FakeNotesRepository(),
                    mode = VaultLockMode.OPEN_VAULT,
                    pendingNoteId = null,
                )
            advanceUntilIdle()

            assertEquals(VaultLockStep.SETUP_CREATE, viewModel.uiState.value.step)

            "123456".forEach { viewModel.onPinDigit(it) }
            advanceUntilIdle()
            assertEquals(VaultLockStep.SETUP_CONFIRM, viewModel.uiState.value.step)
            assertEquals("", viewModel.uiState.value.enteredPin)

            "123456".forEach { viewModel.onPinDigit(it) }
            advanceUntilIdle()

            assertEquals(VaultLockEvent.OpenHiddenNotes, viewModel.events.first())
            assertTrue(fakeVault.isUnlocked.value)
        }

    @Test
    fun `hide note mode verifies PIN, moves note, and immediately locks vault`() =
        runTest(testDispatcher) {
            val existingNote = Note(id = "note-99", type = NoteType.TEXT, title = "Rahasia", body = "Isi")
            val fakeVault =
                FakeVaultRepository(
                    initialConfig =
                        VaultConfig(
                            lockType = VaultLockType.PIN,
                            kdfSalt = "salt",
                            kdfIterations = 210_000,
                            wrappedDek = "dek",
                            wrappedDekIv = "iv",
                        ),
                    validSecret = "pin:654321",
                )
            val viewModel =
                VaultLockViewModel(
                    vaultRepository = fakeVault,
                    notesRepository = FakeNotesRepository(mapOf(existingNote.id to existingNote)),
                    mode = VaultLockMode.HIDE_NOTE,
                    pendingNoteId = existingNote.id,
                )
            advanceUntilIdle()

            assertEquals(VaultLockStep.UNLOCK, viewModel.uiState.value.step)
            "654321".forEach { viewModel.onPinDigit(it) }
            advanceUntilIdle()

            assertEquals(VaultLockEvent.NoteHidden(hadAttachments = false), viewModel.events.first())
            assertEquals(listOf(existingNote.id), fakeVault.hiddenNoteIds)
            assertEquals(false, fakeVault.isUnlocked.value)
        }

    @Test
    fun `intermediatePatternNode connects straight skipped middle points`() {
        assertEquals(1, intermediatePatternNode(0, 2))
        assertEquals(4, intermediatePatternNode(0, 8))
        assertEquals(4, intermediatePatternNode(2, 6))
        assertEquals(3, intermediatePatternNode(0, 6))
        assertNull(intermediatePatternNode(0, 5))
        assertNull(intermediatePatternNode(0, 1))
    }

    private class FakeVaultRepository(
        initialConfig: VaultConfig?,
        private var validSecret: String? = null,
    ) : VaultRepository {
        private val configFlow = MutableStateFlow(initialConfig)
        private val unlockedFlow = MutableStateFlow(false)
        private val attemptsFlow = MutableStateFlow(VaultAttemptState())
        val hiddenNoteIds = mutableListOf<String>()

        override val isUnlocked: StateFlow<Boolean> = unlockedFlow
        override val attemptState: StateFlow<VaultAttemptState> = attemptsFlow

        override fun observeVaultConfig(): Flow<VaultConfig?> = configFlow

        override suspend fun getVaultConfig(): VaultConfig? = configFlow.value

        override suspend fun setupVault(
            lockType: VaultLockType,
            secret: CharArray,
        ): Result<Unit> {
            validSecret = String(secret)
            configFlow.value =
                VaultConfig(
                    lockType = lockType,
                    kdfSalt = "salt",
                    kdfIterations = 210_000,
                    wrappedDek = "dek",
                    wrappedDekIv = "iv",
                )
            unlockedFlow.value = true
            return Result.success(Unit)
        }

        override suspend fun unlockVault(secret: CharArray): Result<Boolean> {
            val matched = String(secret) == validSecret
            if (matched) unlockedFlow.value = true
            return Result.success(matched)
        }

        override suspend fun changeLock(
            currentSecret: CharArray,
            newLockType: VaultLockType,
            newSecret: CharArray,
        ): Result<Boolean> {
            val matched = String(currentSecret) == validSecret
            if (matched) {
                validSecret = String(newSecret)
                configFlow.value = configFlow.value?.copy(lockType = newLockType)
            }
            return Result.success(matched)
        }

        override suspend fun resetVault(): Result<Unit> {
            configFlow.value = null
            validSecret = null
            unlockedFlow.value = false
            return Result.success(Unit)
        }

        override fun lockVault() {
            unlockedFlow.value = false
        }

        override fun remainingCooldownSeconds(): Int = 0

        override fun observeHiddenNotes(): Flow<List<Note>> = flowOf(emptyList())

        override fun observeHiddenNote(id: String): Flow<Note?> = flowOf(null)

        override fun newHiddenNoteId(): String = "hidden-new"

        override suspend fun saveHiddenNote(
            note: Note,
            isNew: Boolean,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun setHiddenNotePinned(
            note: Note,
            pinned: Boolean,
        ): Result<Unit> = Result.success(Unit)

        override suspend fun deleteHiddenNotePermanently(id: String): Result<Unit> = Result.success(Unit)

        override suspend fun hideNoteFromMain(note: Note): Result<Unit> {
            hiddenNoteIds.add(note.id)
            return Result.success(Unit)
        }

        override suspend fun unhideNoteToMain(note: Note): Result<Unit> = Result.success(Unit)
    }

    private class FakeNotesRepository(
        private val notes: Map<String, Note> = emptyMap(),
    ) : NotesRepository {
        override fun observeNotes(status: NoteStatus): Flow<List<Note>> = flowOf(notes.values.toList())

        override fun observeNote(id: String): Flow<Note?> = flowOf(notes[id])

        override fun newId(): String = "new-id"

        override fun create(note: Note) = Unit

        override fun update(
            id: String,
            changes: NoteChanges,
        ) = Unit

        override fun setPinned(
            ids: List<String>,
            pinned: Boolean,
        ) = Unit

        override fun setStatus(
            ids: List<String>,
            status: NoteStatus,
        ) = Unit

        override fun addLabel(
            ids: List<String>,
            labelId: String,
        ) = Unit

        override fun deletePermanently(ids: List<String>) = Unit

        override suspend fun purgeTrashOlderThan(cutoff: Instant) = Unit

        override suspend fun removeLabelEverywhere(labelId: String) = Unit

        override suspend fun removeAttachmentEverywhere(fileId: String) = Unit
    }
}
