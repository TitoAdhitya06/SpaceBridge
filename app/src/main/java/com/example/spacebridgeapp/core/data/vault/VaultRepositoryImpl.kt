package com.example.spacebridgeapp.core.data.vault

import com.example.spacebridgeapp.core.data.commitChunkedBatch
import com.example.spacebridgeapp.core.data.currentUidFlow
import com.example.spacebridgeapp.core.data.notes.toFirestoreMap
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteStatus
import com.example.spacebridgeapp.core.model.VaultConfig
import com.example.spacebridgeapp.core.model.VaultLockType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalCoroutinesApi::class)
class VaultRepositoryImpl(
    private val sessionManager: VaultSessionManager,
    private val auth: FirebaseAuth = Firebase.auth,
    private val firestoreProvider: () -> FirebaseFirestore = { Firebase.firestore },
    private val uidFlow: Flow<String?> = auth.currentUidFlow(),
) : VaultRepository {
    override val isUnlocked: StateFlow<Boolean> = sessionManager.isUnlocked
    override val attemptState: StateFlow<VaultAttemptState> = sessionManager.attemptState

    private val currentUid: String?
        get() = auth.currentUser?.uid

    private fun vaultConfigDoc(uid: String) =
        firestoreProvider()
            .collection("users")
            .document(uid)
            .collection("vault")
            .document("config")

    private fun hiddenNotesCollection(uid: String) =
        firestoreProvider()
            .collection("users")
            .document(uid)
            .collection("hiddenNotes")

    private fun notesCollection(uid: String) =
        firestoreProvider()
            .collection("users")
            .document(uid)
            .collection("notes")

    override fun observeVaultConfig(): Flow<VaultConfig?> =
        uidFlow.flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(null)
            } else {
                callbackFlow {
                    val registration =
                        vaultConfigDoc(uid).addSnapshotListener { snapshot, error ->
                            if (error != null) {
                                trySend(null)
                                return@addSnapshotListener
                            }
                            trySend(snapshot?.toVaultConfig())
                        }
                    awaitClose { registration.remove() }
                }
            }
        }

    override suspend fun getVaultConfig(): VaultConfig? =
        withContext(Dispatchers.IO) {
            val uid = currentUid ?: return@withContext null
            val docRef = vaultConfigDoc(uid)
            val snapshot =
                try {
                    docRef.get(Source.DEFAULT).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    try {
                        docRef.get(Source.CACHE).await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
            snapshot?.toVaultConfig()
        }

    override suspend fun setupVault(
        lockType: VaultLockType,
        secret: CharArray,
    ): Result<Unit> {
        return try {
            val uid =
                currentUid
                    ?: return Result.failure(IllegalStateException("Pengguna belum masuk"))
            val dek = VaultCrypto.generateDek()
            try {
                val bundle =
                    withContext(Dispatchers.Default) {
                        VaultCrypto.wrapDek(
                            dek = dek,
                            secret = secret,
                            lockType = lockType,
                        )
                    }
                withContext(Dispatchers.IO) {
                    val writeTask = vaultConfigDoc(uid).set(bundle.toCreateFirestoreMap())
                    withTimeoutOrNull(4_000L) { writeTask.await() }
                }
                sessionManager.unlock(dek)
                Result.success(Unit)
            } finally {
                dek.fill(0)
                secret.fill('\u0000')
            }
        } catch (e: CancellationException) {
            secret.fill('\u0000')
            throw e
        } catch (e: Exception) {
            secret.fill('\u0000')
            Result.failure(e)
        }
    }

    override suspend fun unlockVault(secret: CharArray): Result<Boolean> {
        return try {
            if (sessionManager.isCoolingDown()) {
                return Result.failure(
                    IllegalStateException("Terlalu banyak percobaan. Tunggu ${sessionManager.remainingCooldownSeconds()} detik."),
                )
            }
            val config =
                getVaultConfig()
                    ?: return Result.failure(IllegalStateException("Kunci catatan tersembunyi belum diatur"))
            val dek =
                withContext(Dispatchers.Default) {
                    VaultCrypto.unwrapDek(config = config, secret = secret)
                }
            if (dek == null) {
                sessionManager.recordFailedAttempt()
                Result.success(false)
            } else {
                try {
                    sessionManager.unlock(dek)
                    Result.success(true)
                } finally {
                    dek.fill(0)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            secret.fill('\u0000')
        }
    }

    override suspend fun changeLock(
        currentSecret: CharArray,
        newLockType: VaultLockType,
        newSecret: CharArray,
    ): Result<Boolean> {
        return try {
            val uid =
                currentUid
                    ?: return Result.failure(IllegalStateException("Pengguna belum masuk"))
            if (sessionManager.isCoolingDown()) {
                return Result.failure(
                    IllegalStateException("Terlalu banyak percobaan. Tunggu ${sessionManager.remainingCooldownSeconds()} detik."),
                )
            }
            val config =
                getVaultConfig()
                    ?: return Result.failure(IllegalStateException("Kunci catatan tersembunyi belum diatur"))
            val dek =
                withContext(Dispatchers.Default) {
                    VaultCrypto.unwrapDek(config = config, secret = currentSecret)
                }
            if (dek == null) {
                sessionManager.recordFailedAttempt()
                Result.success(false)
            } else {
                try {
                    val bundle =
                        withContext(Dispatchers.Default) {
                            VaultCrypto.wrapDek(
                                dek = dek,
                                secret = newSecret,
                                lockType = newLockType,
                            )
                        }
                    withContext(Dispatchers.IO) {
                        val updateTask = vaultConfigDoc(uid).update(bundle.toUpdateFirestoreMap())
                        withTimeoutOrNull(4_000L) { updateTask.await() }
                    }
                    sessionManager.clearFailedAttempts()
                    Result.success(true)
                } finally {
                    dek.fill(0)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            currentSecret.fill('\u0000')
            newSecret.fill('\u0000')
        }
    }

    override suspend fun resetVault(): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val uid =
                    currentUid
                        ?: return@withContext Result.failure(IllegalStateException("Pengguna belum masuk"))
                val firestore = firestoreProvider()
                val snapshot = hiddenNotesCollection(uid).get().await()
                if (!snapshot.isEmpty) {
                    firestore.commitChunkedBatch(snapshot.documents) { doc ->
                        delete(doc.reference)
                    }
                }
                vaultConfigDoc(uid).delete().await()
                sessionManager.lock()
                sessionManager.clearFailedAttempts()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override fun lockVault() {
        sessionManager.lock()
    }

    override fun remainingCooldownSeconds(): Int = sessionManager.remainingCooldownSeconds()

    override fun observeHiddenNotes(): Flow<List<Note>> =
        combine(uidFlow, sessionManager.isUnlocked) { uid, unlocked ->
            uid to unlocked
        }.flatMapLatest { (uid, unlocked) ->
            if (uid.isNullOrBlank() || !unlocked) {
                flowOf(emptyList())
            } else {
                callbackFlow {
                    val query =
                        hiddenNotesCollection(uid)
                            .orderBy("updatedAt", Query.Direction.DESCENDING)
                    val registration =
                        query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                            if (error != null) {
                                trySend(emptyList())
                                return@addSnapshotListener
                            }
                            val encrypted =
                                snapshot?.documents?.mapNotNull { it.toEncryptedHiddenNote() } ?: emptyList()
                            trySend(encrypted)
                        }
                    awaitClose { registration.remove() }
                }.mapLatest { encryptedNotes ->
                    val dek = sessionManager.getDekCopy() ?: return@mapLatest emptyList()
                    try {
                        withContext(Dispatchers.Default) {
                            encryptedNotes.mapNotNull { VaultCrypto.decryptNote(it, dek) }
                        }
                    } finally {
                        dek.fill(0)
                    }
                }
            }
        }

    override fun observeHiddenNote(id: String): Flow<Note?> =
        combine(uidFlow, sessionManager.isUnlocked) { uid, unlocked ->
            uid to unlocked
        }.flatMapLatest { (uid, unlocked) ->
            if (uid.isNullOrBlank() || !unlocked) {
                flowOf(null)
            } else {
                callbackFlow {
                    val registration =
                        hiddenNotesCollection(uid)
                            .document(id)
                            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                                if (error != null) {
                                    trySend(null)
                                    return@addSnapshotListener
                                }
                                trySend(snapshot?.toEncryptedHiddenNote())
                            }
                    awaitClose { registration.remove() }
                }.mapLatest { encrypted ->
                    if (encrypted == null) return@mapLatest null
                    val dek = sessionManager.getDekCopy() ?: return@mapLatest null
                    try {
                        withContext(Dispatchers.Default) {
                            VaultCrypto.decryptNote(encrypted, dek)
                        }
                    } finally {
                        dek.fill(0)
                    }
                }
            }
        }

    override fun newHiddenNoteId(): String {
        val uid = currentUid ?: "default"
        return hiddenNotesCollection(uid).document().id
    }

    override suspend fun saveHiddenNote(
        note: Note,
        isNew: Boolean,
    ): Result<Unit> {
        return try {
            val uid =
                currentUid
                    ?: return Result.failure(IllegalStateException("Pengguna belum masuk"))
            val dek =
                sessionManager.getDekCopy()
                    ?: return Result.failure(IllegalStateException("Brankas dalam keadaan terkunci"))
            val payload =
                try {
                    withContext(Dispatchers.Default) {
                        VaultCrypto.encryptNote(note = note, dek = dek)
                    }
                } finally {
                    dek.fill(0)
                }
            val docRef = hiddenNotesCollection(uid).document(note.id)
            if (isNew) {
                docRef.set(payload.toCreateFirestoreMap())
            } else {
                docRef.update(payload.toUpdateFirestoreMap())
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun setHiddenNotePinned(
        note: Note,
        pinned: Boolean,
    ): Result<Unit> = saveHiddenNote(note = note.copy(pinned = pinned), isNew = false)

    override suspend fun deleteHiddenNotePermanently(id: String): Result<Unit> {
        return try {
            val uid =
                currentUid
                    ?: return Result.failure(IllegalStateException("Pengguna belum masuk"))
            hiddenNotesCollection(uid).document(id).delete()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun hideNoteFromMain(note: Note): Result<Unit> {
        return try {
            val uid =
                currentUid
                    ?: return Result.failure(IllegalStateException("Pengguna belum masuk"))
            val dek =
                sessionManager.getDekCopy()
                    ?: return Result.failure(IllegalStateException("Brankas dalam keadaan terkunci"))
            val sanitized =
                note.copy(
                    labelIds = emptyList(),
                    attachmentIds = emptyList(),
                    status = NoteStatus.ACTIVE,
                    trashedAt = null,
                )
            val payload =
                try {
                    withContext(Dispatchers.Default) {
                        VaultCrypto.encryptNote(note = sanitized, dek = dek)
                    }
                } finally {
                    dek.fill(0)
                }
            val batch = firestoreProvider().batch()
            batch.set(hiddenNotesCollection(uid).document(note.id), payload.toCreateFirestoreMap())
            batch.delete(notesCollection(uid).document(note.id))
            val commitTask = batch.commit()
            withContext(Dispatchers.IO) {
                withTimeoutOrNull(3_000L) { commitTask.await() }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun unhideNoteToMain(note: Note): Result<Unit> {
        return try {
            val uid =
                currentUid
                    ?: return Result.failure(IllegalStateException("Pengguna belum masuk"))
            val restored =
                note.copy(
                    labelIds = emptyList(),
                    attachmentIds = emptyList(),
                    status = NoteStatus.ACTIVE,
                    trashedAt = null,
                    createdAt = null,
                )
            val batch = firestoreProvider().batch()
            batch.set(notesCollection(uid).document(note.id), restored.toFirestoreMap())
            batch.delete(hiddenNotesCollection(uid).document(note.id))
            val commitTask = batch.commit()
            withContext(Dispatchers.IO) {
                withTimeoutOrNull(3_000L) { commitTask.await() }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
