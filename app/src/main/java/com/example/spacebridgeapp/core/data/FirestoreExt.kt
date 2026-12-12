package com.example.spacebridgeapp.core.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import java.time.Instant

private const val DEFAULT_BATCH_CHUNK_SIZE = 400

fun Instant.toTimestamp(): Timestamp = Timestamp(epochSecond, nano)

fun FirebaseAuth.currentUidFlow(): Flow<String?> =
    callbackFlow {
        val listener =
            FirebaseAuth.AuthStateListener { fbAuth ->
                trySend(fbAuth.currentUser?.uid)
            }
        addAuthStateListener(listener)
        trySend(currentUser?.uid)
        awaitClose {
            removeAuthStateListener(listener)
        }
    }.distinctUntilChanged()

suspend fun <T> FirebaseFirestore.commitChunkedBatch(
    items: List<T>,
    chunkSize: Int = DEFAULT_BATCH_CHUNK_SIZE,
    apply: WriteBatch.(T) -> Unit,
) {
    if (items.isEmpty()) return
    for (chunk in items.chunked(chunkSize)) {
        val batch = batch()
        for (item in chunk) {
            batch.apply(item)
        }
        try {
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        }
    }
}

fun <T> FirebaseFirestore.commitChunkedBatchAsync(
    items: List<T>,
    chunkSize: Int = DEFAULT_BATCH_CHUNK_SIZE,
    apply: WriteBatch.(T) -> Unit,
) {
    if (items.isEmpty()) return
    for (chunk in items.chunked(chunkSize)) {
        val batch = batch()
        for (item in chunk) {
            batch.apply(item)
        }
        batch.commit()
    }
}
