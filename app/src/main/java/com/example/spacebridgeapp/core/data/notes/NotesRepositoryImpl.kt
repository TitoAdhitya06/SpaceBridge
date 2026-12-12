package com.example.spacebridgeapp.core.data.notes

import com.example.spacebridgeapp.core.data.commitChunkedBatch
import com.example.spacebridgeapp.core.data.commitChunkedBatchAsync
import com.example.spacebridgeapp.core.data.currentUidFlow
import com.example.spacebridgeapp.core.data.toTimestamp
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class NotesRepositoryImpl(
    private val auth: FirebaseAuth = Firebase.auth,
    private val firestoreProvider: () -> FirebaseFirestore = { Firebase.firestore },
    private val uidFlow: Flow<String?> = auth.currentUidFlow(),
) : NotesRepository {
    constructor(
        auth: FirebaseAuth,
        firestore: FirebaseFirestore,
    ) : this(
        auth = auth,
        firestoreProvider = { firestore },
    )

    private val currentUid: String?
        get() = auth.currentUser?.uid

    private fun notesCollection(uid: String) =
        firestoreProvider()
            .collection("users")
            .document(uid)
            .collection("notes")

    override fun observeNotes(status: NoteStatus): Flow<List<Note>> =
        uidFlow.flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                callbackFlow {
                    val query =
                        notesCollection(uid)
                            .whereEqualTo("status", status.toFirestoreValue())
                            .orderBy("updatedAt", Query.Direction.DESCENDING)

                    val registration =
                        query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                            if (error != null) {
                                android.util.Log.e("NotesRepository", "Firestore snapshot error: ${error.message}", error)
                                trySend(emptyList())
                                return@addSnapshotListener
                            }
                            if (snapshot != null) {
                                trySend(snapshot.documents.mapNotNull { it.toNote() })
                            }
                        }

                    awaitClose {
                        registration.remove()
                    }
                }
            }
        }

    override fun observeNote(id: String): Flow<Note?> =
        uidFlow.flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(null)
            } else {
                callbackFlow {
                    val registration =
                        notesCollection(uid)
                            .document(id)
                            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                                if (error != null) {
                                    android.util.Log.e("NotesRepository", "Firestore doc snapshot error: ${error.message}", error)
                                    trySend(null)
                                    return@addSnapshotListener
                                }
                                trySend(if (snapshot != null && snapshot.exists()) snapshot.toNote() else null)
                            }

                    awaitClose {
                        registration.remove()
                    }
                }
            }
        }

    override fun newId(): String {
        val uid = currentUid ?: "default"
        return notesCollection(uid).document().id
    }

    override fun create(note: Note) {
        val uid = currentUid ?: return
        notesCollection(uid).document(note.id).set(note.toFirestoreMap())
    }

    override fun update(
        id: String,
        changes: NoteChanges,
    ) {
        val uid = currentUid ?: return
        val updates = mutableMapOf<String, Any?>()

        changes.type?.let { updates["type"] = it.toFirestoreValue() }
        changes.title?.let { updates["title"] = it.take(200) }
        changes.body?.let { updates["body"] = it.take(20000) }
        changes.items?.let { items ->
            updates["items"] =
                items.take(500).map { item ->
                    mapOf(
                        "id" to item.id,
                        "text" to item.text.take(1000),
                        "checked" to item.checked,
                    )
                }
        }
        changes.pinned?.let { updates["pinned"] = it }
        changes.labelIds?.let { updates["labelIds"] = it.take(10) }
        changes.attachmentIds?.let { updates["attachmentIds"] = it.take(20) }
        changes.status?.let { status ->
            updates["status"] = status.toFirestoreValue()
            if (status != NoteStatus.TRASHED && changes.trashedAt == null) {
                updates["trashedAt"] = null
            }
        }
        changes.trashedAt?.let { updates["trashedAt"] = it.toTimestamp() }
        updates["updatedAt"] = FieldValue.serverTimestamp()

        notesCollection(uid).document(id).update(updates)
    }

    override fun setPinned(
        ids: List<String>,
        pinned: Boolean,
    ) {
        val uid = currentUid ?: return
        val col = notesCollection(uid)
        firestoreProvider().commitChunkedBatchAsync(ids) { id ->
            update(
                col.document(id),
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
    }

    override fun setStatus(
        ids: List<String>,
        status: NoteStatus,
    ) {
        val uid = currentUid ?: return
        val col = notesCollection(uid)
        val statusStr = status.toFirestoreValue()
        val trashedAtVal = if (status == NoteStatus.TRASHED) FieldValue.serverTimestamp() else null

        firestoreProvider().commitChunkedBatchAsync(ids) { id ->
            update(
                col.document(id),
                mapOf(
                    "status" to statusStr,
                    "trashedAt" to trashedAtVal,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
    }

    override fun deletePermanently(ids: List<String>) {
        val uid = currentUid ?: return
        val col = notesCollection(uid)
        firestoreProvider().commitChunkedBatchAsync(ids) { id ->
            delete(col.document(id))
        }
    }

    override fun addLabel(
        ids: List<String>,
        labelId: String,
    ) {
        val uid = currentUid ?: return
        val col = notesCollection(uid)
        firestoreProvider().commitChunkedBatchAsync(ids) { id ->
            update(
                col.document(id),
                mapOf(
                    "labelIds" to FieldValue.arrayUnion(labelId),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
    }

    override suspend fun purgeTrashOlderThan(cutoff: Instant) =
        withContext(Dispatchers.IO) {
            val uid = currentUid ?: return@withContext
            val cutoffTs = cutoff.toTimestamp()
            try {
                val snapshot =
                    notesCollection(uid)
                        .whereEqualTo("status", NoteStatus.TRASHED.toFirestoreValue())
                        .whereLessThanOrEqualTo("trashedAt", cutoffTs)
                        .get()
                        .await()

                firestoreProvider().commitChunkedBatch(snapshot.documents) { doc ->
                    delete(doc.reference)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }

    override suspend fun removeAttachmentEverywhere(fileId: String) =
        withContext(Dispatchers.IO) {
            val uid = currentUid ?: return@withContext
            try {
                val snapshot =
                    notesCollection(uid)
                        .whereArrayContains("attachmentIds", fileId)
                        .get()
                        .await()

                firestoreProvider().commitChunkedBatch(snapshot.documents) { doc ->
                    update(
                        doc.reference,
                        mapOf(
                            "attachmentIds" to FieldValue.arrayRemove(fileId),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }

    override suspend fun removeLabelEverywhere(labelId: String) =
        withContext(Dispatchers.IO) {
            val uid = currentUid ?: return@withContext
            try {
                val snapshot =
                    notesCollection(uid)
                        .whereArrayContains("labelIds", labelId)
                        .get()
                        .await()

                firestoreProvider().commitChunkedBatch(snapshot.documents) { doc ->
                    update(
                        doc.reference,
                        mapOf(
                            "labelIds" to FieldValue.arrayRemove(labelId),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
}
