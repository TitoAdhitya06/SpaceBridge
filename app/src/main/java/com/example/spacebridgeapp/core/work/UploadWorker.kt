package com.example.spacebridgeapp.core.work

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.spacebridgeapp.core.data.drive.DriveApiDisabledException
import com.example.spacebridgeapp.core.data.drive.DriveFileNotFoundException
import com.example.spacebridgeapp.core.data.drive.DriveNeedsConsentException
import com.example.spacebridgeapp.core.data.drive.DriveQuotaExceededException
import com.example.spacebridgeapp.core.data.drive.DriveRepository
import com.example.spacebridgeapp.core.data.files.toFirestoreValue
import com.example.spacebridgeapp.core.model.FileStatus
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.concurrent.TimeUnit

class UploadWorker(
    appContext: Context,
    workerParams: WorkerParameters,
    private val driveRepository: DriveRepository,
    private val firestoreProvider: () -> FirebaseFirestore,
    private val uploader: DriveResumableUploader,
    private val sessionStore: UploadSessionStore,
    private val notificationHelper: UploadNotificationHelper,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val fileId = inputData.getString(KEY_FILE_ID) ?: return@withContext Result.failure()
            val uriString = inputData.getString(KEY_FILE_URI) ?: return@withContext Result.failure()
            val fileName = inputData.getString(KEY_FILE_NAME) ?: "Berkas"
            val mimeType = inputData.getString(KEY_MIME_TYPE) ?: "application/octet-stream"
            val totalBytes = inputData.getLong(KEY_TOTAL_BYTES, 0L)
            val userId = inputData.getString(KEY_USER_ID) ?: return@withContext Result.failure()
            val uri = Uri.parse(uriString)
            val notificationId = fileId.hashCode()

            try {
                applicationContext.contentResolver.openInputStream(uri)?.close()
            } catch (e: Exception) {
                android.util.Log.e("UploadWorker", "URI not readable", e)
                failUpload(userId, fileId, "Berkas lokal tidak dapat dibaca", notificationId)
                return@withContext Result.failure()
            }

            try {
                setForeground(notificationHelper.createForegroundInfo(fileName, 0, notificationId))
            } catch (_: Exception) {
            }

            var session =
                when (val initResult = getOrInitiateSession(fileId, fileName, mimeType, totalBytes)) {
                    is SessionInitResult.Success -> initResult
                    is SessionInitResult.Fatal -> return@withContext failUpload(userId, fileId, initResult.message, notificationId)
                    is SessionInitResult.Retryable ->
                        return@withContext retryOrFail(userId, fileId, "Gagal mengunggah berkas ke Google Drive", notificationId)
                }

            var startByte = 0L
            if (session.isResumed) {
                when (val posResult = uploader.queryCurrentPosition(session.sessionUrl, totalBytes)) {
                    is PositionQueryResult.Incomplete -> startByte = posResult.nextByte
                    is PositionQueryResult.Completed ->
                        return@withContext completeUpload(
                            userId = userId,
                            fileId = fileId,
                            fileName = fileName,
                            driveId = posResult.driveFileId,
                            webViewLink = posResult.webViewLink,
                            notificationId = notificationId,
                        )
                    is PositionQueryResult.NeedsConsent ->
                        return@withContext failUpload(userId, fileId, "Izin Google Drive dibutuhkan", notificationId)
                    is PositionQueryResult.Expired -> {
                        sessionStore.clearSessionUrl(fileId)
                        session =
                            when (val reinitResult = getOrInitiateSession(fileId, fileName, mimeType, totalBytes)) {
                                is SessionInitResult.Success -> reinitResult
                                is SessionInitResult.Fatal ->
                                    return@withContext failUpload(userId, fileId, reinitResult.message, notificationId)
                                is SessionInitResult.Retryable ->
                                    return@withContext retryOrFail(
                                        userId,
                                        fileId,
                                        "Gagal mengunggah berkas ke Google Drive",
                                        notificationId,
                                    )
                            }
                        startByte = 0L
                    }
                    is PositionQueryResult.Retryable ->
                        return@withContext retryOrFail(userId, fileId, "Gagal memeriksa progres unggahan", notificationId)
                }
            }

            if (totalBytes <= 0L) {
                return@withContext handleSingleResult(
                    result = uploader.uploadEmptyFile(session.sessionUrl, mimeType),
                    userId = userId,
                    fileId = fileId,
                    fileName = fileName,
                    notificationId = notificationId,
                )
            }

            val initialRatio = (startByte.toFloat() / totalBytes).coerceIn(0f, 0.99f)
            val initialPercent = ((startByte * 100) / totalBytes).toInt().coerceIn(0, 99)
            setProgress(workDataOf("progress" to initialRatio))
            if (initialPercent > 0) {
                notificationHelper.updateProgress(fileName, initialPercent, notificationId)
            }

            var lastNotificationUpdateMs = 0L
            var currentOffset = startByte
            while (currentOffset < totalBytes) {
                val chunkResult =
                    uploader.streamRemainingBytes(
                        uri = uri,
                        sessionUrl = session.sessionUrl,
                        startByte = currentOffset,
                        totalBytes = totalBytes,
                        mimeType = mimeType,
                        onProgress = { ratio, percent ->
                            setProgressAsync(workDataOf("progress" to ratio))
                            val now = System.currentTimeMillis()
                            if (now - lastNotificationUpdateMs >= NOTIFICATION_THROTTLE_MS) {
                                lastNotificationUpdateMs = now
                                notificationHelper.updateProgress(fileName, percent, notificationId)
                            }
                        },
                    )

                when (chunkResult) {
                    is UploadChunkResult.Incomplete -> {
                        currentOffset = chunkResult.nextByte
                        val progressRatio = (currentOffset.toFloat() / totalBytes).coerceIn(0f, 0.99f)
                        val progressPercent = ((currentOffset * 100) / totalBytes).toInt().coerceIn(0, 99)
                        setProgress(workDataOf("progress" to progressRatio))
                        notificationHelper.updateProgress(fileName, progressPercent, notificationId)
                    }
                    is UploadChunkResult.Success ->
                        return@withContext completeUpload(
                            userId = userId,
                            fileId = fileId,
                            fileName = fileName,
                            driveId = chunkResult.driveFileId,
                            webViewLink = chunkResult.webViewLink,
                            notificationId = notificationId,
                        )
                    is UploadChunkResult.QuotaExceeded ->
                        return@withContext failUpload(userId, fileId, "Penyimpanan Google Drive penuh", notificationId)
                    is UploadChunkResult.NeedsConsent ->
                        return@withContext failUpload(userId, fileId, "Izin Google Drive dibutuhkan", notificationId)
                    is UploadChunkResult.SessionExpired -> {
                        sessionStore.clearSessionUrl(fileId)
                        return@withContext retryOrFail(userId, fileId, "Sesi unggahan kedaluwarsa", notificationId)
                    }
                    is UploadChunkResult.FatalError ->
                        return@withContext failUpload(userId, fileId, "Gagal mengunggah berkas ke Google Drive", notificationId)
                    is UploadChunkResult.Retryable -> {
                        when (val posResult = uploader.queryCurrentPosition(session.sessionUrl, totalBytes)) {
                            is PositionQueryResult.Completed ->
                                return@withContext completeUpload(
                                    userId = userId,
                                    fileId = fileId,
                                    fileName = fileName,
                                    driveId = posResult.driveFileId,
                                    webViewLink = posResult.webViewLink,
                                    notificationId = notificationId,
                                )
                            is PositionQueryResult.Incomplete -> {
                                if (posResult.nextByte > currentOffset && posResult.nextByte < totalBytes) {
                                    currentOffset = posResult.nextByte
                                    val progressRatio = (currentOffset.toFloat() / totalBytes).coerceIn(0f, 0.99f)
                                    val progressPercent = ((currentOffset * 100) / totalBytes).toInt().coerceIn(0, 99)
                                    setProgress(workDataOf("progress" to progressRatio))
                                    notificationHelper.updateProgress(fileName, progressPercent, notificationId)
                                } else {
                                    return@withContext retryOrFail(userId, fileId, "Unggahan terputus", notificationId)
                                }
                            }
                            is PositionQueryResult.NeedsConsent ->
                                return@withContext failUpload(userId, fileId, "Izin Google Drive dibutuhkan", notificationId)
                            is PositionQueryResult.Expired -> {
                                sessionStore.clearSessionUrl(fileId)
                                return@withContext retryOrFail(userId, fileId, "Sesi unggahan kedaluwarsa", notificationId)
                            }
                            is PositionQueryResult.Retryable ->
                                return@withContext retryOrFail(userId, fileId, "Gangguan jaringan saat mengunggah", notificationId)
                        }
                    }
                }
            }

            failUpload(userId, fileId, "Unggahan berakhir tanpa konfirmasi Google Drive", notificationId)
        }

    private suspend fun handleSingleResult(
        result: UploadChunkResult,
        userId: String,
        fileId: String,
        fileName: String,
        notificationId: Int,
    ): Result =
        when (result) {
            is UploadChunkResult.Success ->
                completeUpload(userId, fileId, fileName, result.driveFileId, result.webViewLink, notificationId)
            is UploadChunkResult.QuotaExceeded -> failUpload(userId, fileId, "Penyimpanan Google Drive penuh", notificationId)
            is UploadChunkResult.NeedsConsent -> failUpload(userId, fileId, "Izin Google Drive dibutuhkan", notificationId)
            is UploadChunkResult.SessionExpired -> {
                sessionStore.clearSessionUrl(fileId)
                retryOrFail(userId, fileId, "Sesi unggahan kedaluwarsa", notificationId)
            }
            is UploadChunkResult.Retryable -> retryOrFail(userId, fileId, "Gangguan jaringan saat mengunggah", notificationId)
            is UploadChunkResult.Incomplete, is UploadChunkResult.FatalError ->
                failUpload(userId, fileId, "Gagal mengunggah berkas ke Google Drive", notificationId)
        }

    private suspend fun retryOrFail(
        userId: String,
        fileId: String,
        failureMessage: String,
        notificationId: Int,
    ): Result =
        if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
            Result.retry()
        } else {
            failUpload(userId, fileId, failureMessage, notificationId)
        }

    private suspend fun failUpload(
        userId: String,
        fileId: String,
        message: String,
        notificationId: Int,
    ): Result {
        updateFirestoreFileStatus(userId, fileId, FileStatus.FAILED)
        notificationHelper.showError(message, notificationId)
        return Result.failure()
    }

    private suspend fun completeUpload(
        userId: String,
        fileId: String,
        fileName: String,
        driveId: String,
        webViewLink: String,
        notificationId: Int,
    ): Result {
        val synced = updateFirestoreFileSuccess(userId, fileId, driveId, webViewLink)
        if (!synced && runAttemptCount < MAX_RETRY_ATTEMPTS) {
            return Result.retry()
        }
        setProgress(workDataOf("progress" to 1.0f))
        sessionStore.clearSessionUrl(fileId)
        notificationHelper.showSuccess(fileName, notificationId)
        return Result.success()
    }

    private suspend fun getOrInitiateSession(
        fileId: String,
        fileName: String,
        mimeType: String,
        totalBytes: Long,
    ): SessionInitResult {
        val saved = sessionStore.getSessionUrl(fileId)
        if (!saved.isNullOrBlank()) {
            return SessionInitResult.Success(saved, isResumed = true)
        }

        val rootFolderResult = driveRepository.getOrCreateRootFolder()
        val rootFolderId = rootFolderResult.getOrNull()
        if (rootFolderId.isNullOrBlank()) {
            val ex = rootFolderResult.exceptionOrNull()
            android.util.Log.e("UploadWorker", "getOrCreateRootFolder failed for $fileId", ex)
            return mapSessionInitError(ex)
        }

        var sessionResult =
            driveRepository.createResumableUploadSession(
                name = fileName,
                mimeType = mimeType,
                totalBytes = totalBytes,
                folderId = rootFolderId,
                fileId = fileId,
            )
        if (sessionResult.exceptionOrNull() is DriveFileNotFoundException) {
            android.util.Log.w("UploadWorker", "Cached root folder $rootFolderId not found, refreshing folder")
            driveRepository.clearCachedFolder()
            val refreshedFolder = driveRepository.getOrCreateRootFolder()
            val refreshedFolderId = refreshedFolder.getOrNull()
            if (refreshedFolderId.isNullOrBlank()) {
                val ex = refreshedFolder.exceptionOrNull()
                android.util.Log.e("UploadWorker", "Re-resolving root folder failed for $fileId", ex)
                return mapSessionInitError(ex)
            }
            sessionResult =
                driveRepository.createResumableUploadSession(
                    name = fileName,
                    mimeType = mimeType,
                    totalBytes = totalBytes,
                    folderId = refreshedFolderId,
                    fileId = fileId,
                )
        }
        val sessionUrl = sessionResult.getOrNull()
        return if (!sessionUrl.isNullOrBlank()) {
            sessionStore.saveSessionUrl(fileId, sessionUrl)
            SessionInitResult.Success(sessionUrl, isResumed = false)
        } else {
            val ex = sessionResult.exceptionOrNull()
            android.util.Log.e("UploadWorker", "createResumableUploadSession failed for $fileId", ex)
            mapSessionInitError(ex)
        }
    }

    private fun mapSessionInitError(ex: Throwable?): SessionInitResult =
        when (ex) {
            is DriveApiDisabledException -> SessionInitResult.Fatal("Google Drive API belum diaktifkan pada konsol pengembang")
            is DriveQuotaExceededException -> SessionInitResult.Fatal("Penyimpanan Google Drive penuh")
            is DriveNeedsConsentException -> SessionInitResult.Fatal("Izin Google Drive dibutuhkan")
            else -> SessionInitResult.Retryable
        }

    private suspend fun updateFirestoreFileStatus(
        userId: String,
        fileId: String,
        status: FileStatus,
    ) {
        try {
            firestoreProvider()
                .collection("users")
                .document(userId)
                .collection("files")
                .document(fileId)
                .set(
                    mapOf(
                        "status" to status.toFirestoreValue(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("UploadWorker", "Failed to update status for $fileId", e)
        }
    }

    private suspend fun updateFirestoreFileSuccess(
        userId: String,
        fileId: String,
        driveId: String,
        link: String,
    ): Boolean =
        try {
            firestoreProvider()
                .collection("users")
                .document(userId)
                .collection("files")
                .document(fileId)
                .set(
                    mapOf(
                        "status" to FileStatus.READY.toFirestoreValue(),
                        "driveFileId" to driveId,
                        "webViewLink" to link,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                ).await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("UploadWorker", "Failed to write upload success metadata for $fileId", e)
            false
        }

    private sealed interface SessionInitResult {
        data class Success(
            val sessionUrl: String,
            val isResumed: Boolean,
        ) : SessionInitResult

        data class Fatal(
            val message: String,
        ) : SessionInitResult

        data object Retryable : SessionInitResult
    }

    companion object {
        const val TAG_UPLOAD = "spacebridge_upload"
        const val KEY_FILE_ID = "file_id"
        const val KEY_FILE_URI = "file_uri"
        const val KEY_FILE_NAME = "file_name"
        const val KEY_MIME_TYPE = "mime_type"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_USER_ID = "user_id"
        const val NOTIFICATION_THROTTLE_MS = 500L
        const val MAX_RETRY_ATTEMPTS = 10

        fun skipFully(
            input: InputStream,
            bytesToSkip: Long,
        ): Boolean = DriveResumableUploader.skipFully(input, bytesToSkip)

        fun parseNextByteFromRange(rangeHeader: String?): Long = DriveResumableUploader.parseNextByteFromRange(rangeHeader)

        fun createWorkRequest(
            fileId: String,
            fileUri: Uri,
            fileName: String,
            mimeType: String,
            totalBytes: Long,
            userId: String,
            isWifiOnly: Boolean,
        ): OneTimeWorkRequest =
            createWorkRequest(
                fileId = fileId,
                fileUriString = fileUri.toString(),
                fileName = fileName,
                mimeType = mimeType,
                totalBytes = totalBytes,
                userId = userId,
                isWifiOnly = isWifiOnly,
            )

        fun createWorkRequest(
            fileId: String,
            fileUriString: String,
            fileName: String,
            mimeType: String,
            totalBytes: Long,
            userId: String,
            isWifiOnly: Boolean,
        ): OneTimeWorkRequest {
            val constraints =
                Constraints
                    .Builder()
                    .setRequiredNetworkType(if (isWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build()

            val data =
                workDataOf(
                    KEY_FILE_ID to fileId,
                    KEY_FILE_URI to fileUriString,
                    KEY_FILE_NAME to fileName,
                    KEY_MIME_TYPE to mimeType,
                    KEY_TOTAL_BYTES to totalBytes,
                    KEY_USER_ID to userId,
                )

            return OneTimeWorkRequestBuilder<UploadWorker>()
                .setConstraints(constraints)
                .setInputData(data)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .addTag(TAG_UPLOAD)
                .addTag("upload-$fileId")
                .build()
        }
    }
}
