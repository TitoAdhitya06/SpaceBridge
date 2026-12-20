package com.example.spacebridgeapp.core.data.files

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.spacebridgeapp.core.data.commitChunkedBatch
import com.example.spacebridgeapp.core.data.currentUidFlow
import com.example.spacebridgeapp.core.data.drive.DriveRepository
import com.example.spacebridgeapp.core.data.drive.StorageQuota
import com.example.spacebridgeapp.core.data.prefs.PreferencesRepository
import com.example.spacebridgeapp.core.data.toTimestamp
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.model.FileSource
import com.example.spacebridgeapp.core.model.FileStatus
import com.example.spacebridgeapp.core.util.categorizeMimeType
import com.example.spacebridgeapp.core.work.UploadWorker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class FilesRepositoryImpl(
    private val context: Context,
    private val auth: FirebaseAuth,
    private val firestoreProvider: () -> FirebaseFirestore,
    private val preferencesRepository: PreferencesRepository,
    private val driveRepository: DriveRepository,
    private val uidFlow: Flow<String?> = auth.currentUidFlow(),
    workManager: WorkManager? = null,
) : FilesRepository {
    private val localUriPrefs by lazy {
        context.getSharedPreferences(LOCAL_URI_PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val firestore get() = firestoreProvider()
    private val workManager: WorkManager by lazy {
        workManager ?: WorkManager.getInstance(context)
    }

    private fun userFilesCollection(uid: String) =
        firestore
            .collection("users")
            .document(uid)
            .collection("files")

    override fun clearLocalData() {
        try {
            localUriPrefs.edit().clear().apply()
        } catch (_: Exception) {
        }
    }

    override fun observeFiles(trashed: Boolean): Flow<List<DriveFile>> =
        uidFlow.flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                callbackFlow {
                    val query =
                        if (trashed) {
                            userFilesCollection(uid)
                                .whereEqualTo("status", FileStatus.TRASHED.toFirestoreValue())
                        } else {
                            userFilesCollection(uid)
                                .whereIn(
                                    "status",
                                    listOf(
                                        FileStatus.READY.toFirestoreValue(),
                                        FileStatus.UPLOADING.toFirestoreValue(),
                                        FileStatus.FAILED.toFirestoreValue(),
                                        FileStatus.MISSING.toFirestoreValue(),
                                    ),
                                )
                        }

                    val registration =
                        query.addSnapshotListener { snapshot, error ->
                            if (error != null) {
                                android.util.Log.e("FilesRepository", "Firestore observeFiles error: ${error.message}", error)
                                trySend(emptyList())
                                return@addSnapshotListener
                            }
                            if (snapshot != null) {
                                val files = snapshot.documents.mapNotNull { it.toDriveFile() }
                                val sorted =
                                    if (trashed) {
                                        files.sortedWith(compareByDescending(nullsLast()) { it.trashedAt })
                                    } else {
                                        files.sortedWith(compareByDescending(nullsLast()) { it.createdAt })
                                    }
                                trySend(sorted)
                            }
                        }

                    awaitClose {
                        registration.remove()
                    }
                }
            }
        }

    override fun observeFile(id: String): Flow<DriveFile?> =
        uidFlow.flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(null)
            } else {
                callbackFlow {
                    val registration =
                        userFilesCollection(uid)
                            .document(id)
                            .addSnapshotListener { snapshot, error ->
                                if (error != null) {
                                    return@addSnapshotListener
                                }
                                trySend(snapshot?.toDriveFile())
                            }

                    awaitClose {
                        registration.remove()
                    }
                }
            }
        }

    override suspend fun enqueueUploads(uris: List<Uri>): UploadEnqueueResult =
        withContext(Dispatchers.IO) {
            val uid = auth.currentUser?.uid ?: return@withContext UploadEnqueueResult(0, uris.size, "pengguna belum login")
            val isWifiOnly = preferencesRepository.isWifiOnlyUpload.first()

            val quota = driveRepository.getStorageQuota().getOrNull()
            var remainingBytes = calculateRemainingQuota(quota)

            var queued = 0
            var failed = 0
            var quotaExceeded = false
            var lastFailureReason: String? = null

            for (uri in uris) {
                val fileMeta = queryFileMetadata(uri)
                if (fileMeta == null) {
                    failed++
                    lastFailureReason = lastFailureReason ?: "berkas lokal tidak dapat dibaca"
                    continue
                }

                val currentRemaining = remainingBytes
                if (currentRemaining != null && fileMeta.sizeBytes > currentRemaining) {
                    failed++
                    quotaExceeded = true
                    continue
                }

                if (remainingBytes != null) {
                    remainingBytes = (remainingBytes - fileMeta.sizeBytes).coerceAtLeast(0L)
                }

                val fileId = UUID.randomUUID().toString()
                val newFile =
                    DriveFile(
                        id = fileId,
                        name = fileMeta.name,
                        mimeType = fileMeta.mimeType,
                        sizeBytes = fileMeta.sizeBytes,
                        category = categorizeMimeType(fileMeta.mimeType),
                        source = FileSource.DRIVE,
                        status = FileStatus.UPLOADING,
                        createdAt = null,
                        updatedAt = null,
                    )

                var metadataWritten = false
                try {
                    // Tulis metadata Firestore sebelum mendaftarkan worker agar update status tidak mengalami race condition.
                    userFilesCollection(uid)
                        .document(fileId)
                        .set(newFile.toFirestoreMap())
                        .await()
                    metadataWritten = true

                    localUriPrefs.edit().putString(fileId, uri.toString()).apply()
                    val workRequest =
                        UploadWorker.createWorkRequest(
                            fileId = fileId,
                            fileUri = uri,
                            fileName = fileMeta.name,
                            mimeType = fileMeta.mimeType,
                            totalBytes = fileMeta.sizeBytes,
                            userId = uid,
                            isWifiOnly = isWifiOnly,
                        )

                    workManager.enqueueUniqueWork(
                        "upload-$fileId",
                        ExistingWorkPolicy.KEEP,
                        workRequest,
                    )

                    queued++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("FilesRepository", "Failed to enqueue upload for $uri", e)
                    localUriPrefs.edit().remove(fileId).apply()
                    if (metadataWritten) {
                        runCatching { userFilesCollection(uid).document(fileId).delete().await() }
                    }
                    lastFailureReason = lastFailureReason ?: (e.localizedMessage ?: "gagal menyimpan metadata")
                    failed++
                }
            }

            val failureReason = if (quotaExceeded) "melebihi kapasitas Google Drive" else lastFailureReason
            UploadEnqueueResult(queued, failed, failureReason)
        }

    override fun cancelUpload(id: String) {
        val uid = auth.currentUser?.uid ?: return
        workManager.cancelUniqueWork("upload-$id")
        userFilesCollection(uid)
            .document(id)
            .update(
                mapOf(
                    "status" to FileStatus.FAILED.toFirestoreValue(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
    }

    override suspend fun retryUpload(id: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val uid = auth.currentUser?.uid ?: return@withContext Result.failure(IllegalStateException("Belum login"))
            try {
                val localUriStr =
                    localUriPrefs.getString(id, null)
                        ?: return@withContext Result.failure(IllegalStateException("Berkas lokal tidak lagi tersedia untuk diunggah ulang"))

                val docRef = userFilesCollection(uid).document(id)
                val snapshot = docRef.get().await()
                if (!snapshot.exists()) {
                    return@withContext Result.failure(IllegalStateException("Metadata berkas tidak ditemukan"))
                }

                val fileName = snapshot.getString("name") ?: "file"
                val mimeType = snapshot.getString("mimeType") ?: "application/octet-stream"
                val totalBytes = snapshot.getLong("sizeBytes") ?: 0L
                val isWifiOnly = preferencesRepository.isWifiOnlyUpload.first()

                docRef
                    .update(
                        mapOf(
                            "status" to FileStatus.UPLOADING.toFirestoreValue(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()

                val workRequest =
                    UploadWorker.createWorkRequest(
                        fileId = id,
                        fileUriString = localUriStr,
                        fileName = fileName,
                        mimeType = mimeType,
                        totalBytes = totalBytes,
                        userId = uid,
                        isWifiOnly = isWifiOnly,
                    )
                workManager.enqueueUniqueWork(
                    "upload-$id",
                    ExistingWorkPolicy.REPLACE,
                    workRequest,
                )
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override suspend fun rename(
        id: String,
        newName: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        return try {
            val docRef = userFilesCollection(uid).document(id)
            val snapshot = docRef.get().await()
            val driveFileId = snapshot.getString("driveFileId")

            if (!driveFileId.isNullOrBlank()) {
                driveRepository.renameFile(driveFileId, newName).getOrThrow()
            }

            docRef
                .update(
                    mapOf(
                        "name" to newName,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun moveToTrash(id: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        return try {
            val docRef = userFilesCollection(uid).document(id)
            val snapshot = docRef.get().await()
            val driveFileId = snapshot.getString("driveFileId")

            if (!driveFileId.isNullOrBlank()) {
                driveRepository.setFileTrashed(driveFileId, true).getOrThrow()
            }

            docRef
                .update(
                    mapOf(
                        "status" to FileStatus.TRASHED.toFirestoreValue(),
                        "trashedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun restore(id: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        return try {
            val docRef = userFilesCollection(uid).document(id)
            val snapshot = docRef.get().await()
            val driveFileId = snapshot.getString("driveFileId")

            if (!driveFileId.isNullOrBlank()) {
                driveRepository.setFileTrashed(driveFileId, false).getOrThrow()
            }

            docRef
                .update(
                    mapOf(
                        "status" to FileStatus.READY.toFirestoreValue(),
                        "trashedAt" to null,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deletePermanently(id: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        return try {
            val docRef = userFilesCollection(uid).document(id)
            val snapshot = docRef.get().await()
            val driveFileId = snapshot.getString("driveFileId")

            if (!driveFileId.isNullOrBlank()) {
                driveRepository.deleteFilePermanently(driveFileId).getOrThrow()
            }
            docRef.delete().await()
            localUriPrefs.edit().remove(id).apply()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun share(id: String): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        return try {
            val docRef = userFilesCollection(uid).document(id)
            val snapshot = docRef.get().await()
            val driveFileId =
                snapshot.getString("driveFileId")
                    ?: return Result.failure(IllegalStateException("Berkas belum siap di Google Drive"))

            val permissionId = driveRepository.shareFile(driveFileId).getOrThrow()

            try {
                docRef
                    .update(
                        mapOf(
                            "shared" to true,
                            "sharePermissionId" to permissionId,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
            } catch (firestoreError: Exception) {
                // Cabut kembali izin Drive agar tidak menyisakan tautan publik tanpa catatan metadata.
                runCatching { driveRepository.unshareFile(driveFileId, permissionId) }
                throw firestoreError
            }

            val webViewLink = snapshot.getString("webViewLink").orEmpty()
            Result.success(webViewLink)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun unshare(id: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        return try {
            val docRef = userFilesCollection(uid).document(id)
            val snapshot = docRef.get().await()
            val driveFileId = snapshot.getString("driveFileId")
            val permissionId = snapshot.getString("sharePermissionId")

            if (!driveFileId.isNullOrBlank() && !permissionId.isNullOrBlank()) {
                driveRepository.unshareFile(driveFileId, permissionId).getOrThrow()
            }

            docRef
                .update(
                    mapOf(
                        "shared" to false,
                        "sharePermissionId" to null,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun openLocalCopy(
        id: String,
        onProgress: (Float) -> Unit,
    ): Result<Uri> =
        withContext(Dispatchers.IO) {
            val uid = auth.currentUser?.uid ?: return@withContext Result.failure(IllegalStateException("Belum login"))
            try {
                val snapshot = userFilesCollection(uid).document(id).get().await()
                val driveFileId =
                    snapshot.getString("driveFileId")
                        ?: return@withContext Result.failure(IllegalStateException("Berkas belum tersedia di Drive"))
                val safeName = sanitizeFileName(snapshot.getString("name") ?: "temp_file")
                val expectedSize = snapshot.getLong("sizeBytes") ?: -1L

                val previewDir = File(context.cacheDir, "preview/$id").apply { mkdirs() }
                val cacheFile = File(previewDir, safeName)

                if (!isValidPreviewCache(cacheFile, expectedSize)) {
                    val responseBody = driveRepository.downloadFile(driveFileId).getOrThrow()
                    val tempFile = File(previewDir, "$safeName.tmp")
                    try {
                        responseBody.use { body ->
                            val totalBytes = body.contentLength().takeIf { it > 0L } ?: expectedSize
                            body.byteStream().use { input ->
                                FileOutputStream(tempFile).use { output ->
                                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                                    var copied = 0L
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read == -1) break
                                        output.write(buffer, 0, read)
                                        copied += read
                                        if (totalBytes > 0L) {
                                            onProgress((copied.toFloat() / totalBytes).coerceIn(0f, 1f))
                                        }
                                    }
                                    output.flush()
                                }
                            }
                        }
                        previewDir.listFiles()?.forEach { existing ->
                            if (existing != tempFile) {
                                existing.delete()
                            }
                        }
                        if (!tempFile.renameTo(cacheFile)) {
                            tempFile.copyTo(cacheFile, overwrite = true)
                            tempFile.delete()
                        }
                    } catch (e: Throwable) {
                        tempFile.delete()
                        throw e
                    }
                }
                onProgress(1f)

                val uri =
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        cacheFile,
                    )
                Result.success(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override suspend fun saveToDownloads(id: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val uid = auth.currentUser?.uid ?: return@withContext Result.failure(IllegalStateException("Belum login"))
            try {
                val snapshot = userFilesCollection(uid).document(id).get().await()
                val driveFileId =
                    snapshot.getString("driveFileId")
                        ?: return@withContext Result.failure(IllegalStateException("Berkas belum tersedia di Drive"))
                val safeName = sanitizeFileName(snapshot.getString("name") ?: "downloaded_file")
                val mimeType = snapshot.getString("mimeType") ?: "application/octet-stream"

                val responseBody = driveRepository.downloadFile(driveFileId).getOrThrow()
                val contentValues =
                    ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                        put(MediaStore.Downloads.MIME_TYPE, mimeType)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                val resolver = context.contentResolver
                val targetUri =
                    resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                        ?: return@withContext Result.failure(IllegalStateException("Gagal membuat berkas di folder Download"))

                try {
                    responseBody.use { body ->
                        body.byteStream().use { input ->
                            resolver.openOutputStream(targetUri)?.use { output ->
                                input.copyTo(output, COPY_BUFFER_SIZE)
                            } ?: throw IllegalStateException("Gagal menulis ke folder Download")
                        }
                    }
                    contentValues.clear()
                    contentValues.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(targetUri, contentValues, null, null)
                    Result.success(Unit)
                } catch (e: Exception) {
                    resolver.delete(targetUri, null, null)
                    throw e
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override suspend fun reconcile(force: Boolean): Result<ReconcileReport> =
        withContext(Dispatchers.IO) {
            val uid = auth.currentUser?.uid ?: return@withContext Result.success(ReconcileReport(0, 0, 0))
            try {
                val snapshot =
                    userFilesCollection(uid)
                        .whereEqualTo("status", FileStatus.UPLOADING.toFirestoreValue())
                        .get()
                        .await()

                val stalledIds = mutableListOf<String>()
                for (doc in snapshot.documents) {
                    val workInfos = workManager.getWorkInfosForUniqueWork("upload-${doc.id}").get()
                    val isActive =
                        workInfos.any {
                            it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
                        }
                    if (!isActive) {
                        stalledIds.add(doc.id)
                    }
                }

                if (stalledIds.isNotEmpty()) {
                    val col = userFilesCollection(uid)
                    firestore.commitChunkedBatch(stalledIds) { fileId ->
                        update(
                            col.document(fileId),
                            mapOf(
                                "status" to FileStatus.FAILED.toFirestoreValue(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                }
                Result.success(ReconcileReport(added = 0, removed = 0, updated = stalledIds.size))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override fun observeUploadProgress(): Flow<Map<String, Float>> =
        workManager
            .getWorkInfosByTagFlow(UploadWorker.TAG_UPLOAD)
            .map { workInfos ->
                val progressMap = mutableMapOf<String, Float>()
                for (info in workInfos) {
                    val fileIdTag = info.tags.firstOrNull { it.startsWith("upload-") }?.removePrefix("upload-")
                    if (fileIdTag != null && (info.state == WorkInfo.State.RUNNING || info.state == WorkInfo.State.ENQUEUED)) {
                        progressMap[fileIdTag] = info.progress.getFloat("progress", 0f)
                    }
                }
                progressMap
            }

    override suspend fun storageSummary(): StorageSummary {
        val uid = auth.currentUser?.uid ?: return StorageSummary(0, 0L)
        return try {
            val snapshot =
                userFilesCollection(uid)
                    .whereIn("status", listOf(FileStatus.READY.toFirestoreValue(), FileStatus.UPLOADING.toFirestoreValue()))
                    .get()
                    .await()

            var count = 0
            var totalBytes = 0L
            for (doc in snapshot.documents) {
                count++
                totalBytes += doc.getLong("sizeBytes") ?: 0L
            }
            StorageSummary(count, totalBytes)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            StorageSummary(0, 0L)
        }
    }

    override suspend fun purgeTrashOlderThan(cutoff: Instant) =
        withContext(Dispatchers.IO) {
            val uid = auth.currentUser?.uid ?: return@withContext
            val cutoffTs = cutoff.toTimestamp()
            try {
                val snapshot =
                    userFilesCollection(uid)
                        .whereEqualTo("status", FileStatus.TRASHED.toFirestoreValue())
                        .get()
                        .await()

                val expiredDocs =
                    snapshot.documents.filter { doc ->
                        val trashedTs = doc.getTimestamp("trashedAt")
                        trashedTs != null && trashedTs <= cutoffTs
                    }
                if (expiredDocs.isEmpty()) return@withContext

                val semaphore = Semaphore(MAX_CONCURRENT_DRIVE_DELETES)
                val deletedRefs =
                    coroutineScope {
                        expiredDocs
                            .map { doc ->
                                async {
                                    semaphore.withPermit {
                                        val driveFileId = doc.getString("driveFileId")
                                        val driveDeleted =
                                            if (driveFileId.isNullOrBlank()) {
                                                true
                                            } else {
                                                driveRepository.deleteFilePermanently(driveFileId).isSuccess
                                            }
                                        if (driveDeleted) doc.reference else null
                                    }
                                }
                            }.awaitAll()
                            .filterNotNull()
                    }

                firestore.commitChunkedBatch(deletedRefs) { ref ->
                    delete(ref)
                }
                deletedRefs.forEach { ref -> localUriPrefs.edit().remove(ref.id).apply() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }

    private fun queryFileMetadata(uri: Uri): LocalFileMeta? {
        val contentResolver = context.contentResolver
        var name = "file"
        var sizeBytes = -1L
        val mimeType = contentResolver.getType(uri)?.takeIf { it.isNotBlank() } ?: "application/octet-stream"

        return try {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex != -1) {
                        val queriedName = cursor.getString(nameIndex)?.trim()
                        if (!queriedName.isNullOrBlank()) {
                            name = queriedName
                        }
                    }
                    if (sizeIndex != -1 && !cursor.isNull(sizeIndex)) {
                        sizeBytes = cursor.getLong(sizeIndex)
                    }
                }
            }
            if (sizeBytes < 0L) {
                sizeBytes =
                    runCatching {
                        contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
                    }.getOrNull()?.takeIf { it >= 0L } ?: 0L
            }
            LocalFileMeta(name.ifBlank { "file" }, mimeType, sizeBytes)
        } catch (e: Exception) {
            android.util.Log.e("FilesRepository", "Failed to query metadata for $uri", e)
            null
        }
    }

    private data class LocalFileMeta(
        val name: String,
        val mimeType: String,
        val sizeBytes: Long,
    )

    companion object {
        private const val LOCAL_URI_PREFS_NAME = "spacebridge_local_file_uris"
        private const val COPY_BUFFER_SIZE = 64 * 1024
        private const val MAX_CONCURRENT_DRIVE_DELETES = 4

        fun calculateRemainingQuota(quota: StorageQuota?): Long? {
            val limit = quota?.limit ?: return null
            val usage = quota.usage ?: return null
            return (limit - usage).coerceAtLeast(0L)
        }

        fun sanitizeFileName(rawName: String): String {
            val baseName = File(rawName).name.trim()
            val sanitized = baseName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            return sanitized.ifBlank { "file" }
        }

        fun isValidPreviewCache(
            file: File,
            expectedSizeBytes: Long,
        ): Boolean {
            if (!file.isFile) return false
            val length = file.length()
            if (length <= 0L) return false
            return expectedSizeBytes <= 0L || length == expectedSizeBytes
        }
    }
}
