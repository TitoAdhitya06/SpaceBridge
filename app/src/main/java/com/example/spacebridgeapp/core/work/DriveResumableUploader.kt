package com.example.spacebridgeapp.core.work

import android.content.ContentResolver
import android.net.Uri
import com.example.spacebridgeapp.core.data.drive.DriveApiDisabledException
import com.example.spacebridgeapp.core.data.drive.DriveNeedsConsentException
import com.example.spacebridgeapp.core.data.drive.DriveQuotaExceededException
import com.example.spacebridgeapp.core.data.drive.DriveRateLimitException
import com.example.spacebridgeapp.core.data.drive.DriveRepositoryImpl
import com.example.spacebridgeapp.core.data.drive.DriveServerException
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream

sealed interface UploadChunkResult {
    data class Incomplete(
        val nextByte: Long,
    ) : UploadChunkResult

    data class Success(
        val driveFileId: String,
        val webViewLink: String,
    ) : UploadChunkResult

    data object QuotaExceeded : UploadChunkResult

    data object NeedsConsent : UploadChunkResult

    data object SessionExpired : UploadChunkResult

    data object Retryable : UploadChunkResult

    data object FatalError : UploadChunkResult
}

sealed interface PositionQueryResult {
    data class Incomplete(
        val nextByte: Long,
    ) : PositionQueryResult

    data class Completed(
        val driveFileId: String,
        val webViewLink: String,
    ) : PositionQueryResult

    data object NeedsConsent : PositionQueryResult

    data object Expired : PositionQueryResult

    data object Retryable : PositionQueryResult
}

class DriveResumableUploader(
    private val contentResolver: ContentResolver,
    private val httpClient: OkHttpClient,
) {
    fun queryCurrentPosition(
        sessionUrl: String,
        totalBytes: Long,
    ): PositionQueryResult {
        val emptyBody = ByteArray(0).toRequestBody(null)
        val request =
            Request
                .Builder()
                .url(sessionUrl)
                .put(emptyBody)
                .header("Content-Range", "bytes */$totalBytes")
                .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                when (response.code) {
                    308 -> PositionQueryResult.Incomplete(parseNextByteFromRange(response.header("Range")))
                    200, 201 -> {
                        val (driveId, link) = parseDriveCompletionJson(response.body?.string().orEmpty())
                        PositionQueryResult.Completed(driveId, link)
                    }
                    401 -> PositionQueryResult.NeedsConsent
                    404, 410 -> PositionQueryResult.Expired
                    else -> {
                        android.util.Log.w("DriveResumableUploader", "queryCurrentPosition unexpected HTTP ${response.code}")
                        PositionQueryResult.Retryable
                    }
                }
            }
        } catch (e: IOException) {
            android.util.Log.w("DriveResumableUploader", "queryCurrentPosition IO error", e)
            PositionQueryResult.Retryable
        }
    }

    fun uploadEmptyFile(
        sessionUrl: String,
        mimeType: String,
    ): UploadChunkResult {
        val emptyBody = ByteArray(0).toRequestBody(safeMediaType(mimeType))
        val request =
            Request
                .Builder()
                .url(sessionUrl)
                .put(emptyBody)
                .header("Content-Length", "0")
                .build()

        return executeUploadRequest(request, startByte = 0L)
    }

    fun streamRemainingBytes(
        uri: Uri,
        sessionUrl: String,
        startByte: Long,
        totalBytes: Long,
        mimeType: String,
        onProgress: (ratio: Float, percent: Int) -> Unit,
    ): UploadChunkResult {
        val endByte = totalBytes - 1
        val contentLength = totalBytes - startByte
        var lastReportedPercent = ((startByte * 100) / totalBytes).toInt()
        var lastReportedRatio = startByte.toFloat() / totalBytes
        var lastProgressUpdateMs = 0L

        val body =
            object : RequestBody() {
                override fun contentType() = safeMediaType(mimeType)

                override fun contentLength(): Long = contentLength

                override fun isOneShot(): Boolean = true

                override fun writeTo(sink: BufferedSink) {
                    val stream =
                        contentResolver.openInputStream(uri)
                            ?: throw IOException("Gagal membuka berkas untuk diunggah")
                    stream.use { input ->
                        if (!skipFully(input, startByte)) {
                            throw IOException("Gagal melompati posisi awal berkas")
                        }
                        val buffer = ByteArray(STREAM_BUFFER_SIZE)
                        var bytesSent = 0L
                        while (bytesSent < contentLength) {
                            val toRead = minOf(buffer.size.toLong(), contentLength - bytesSent).toInt()
                            val read = input.read(buffer, 0, toRead)
                            if (read == -1) break
                            sink.write(buffer, 0, read)
                            bytesSent += read

                            val currentTotal = startByte + bytesSent
                            val ratio = (currentTotal.toFloat() / totalBytes).coerceIn(0f, 0.99f)
                            val percent = ((currentTotal * 100) / totalBytes).toInt().coerceIn(0, 99)
                            val now = System.currentTimeMillis()
                            val hasMeaningfulStep = percent > lastReportedPercent || (ratio - lastReportedRatio) >= 0.002f
                            if (hasMeaningfulStep && now - lastProgressUpdateMs >= PROGRESS_THROTTLE_MS) {
                                lastReportedRatio = ratio
                                lastReportedPercent = percent
                                lastProgressUpdateMs = now
                                onProgress(ratio, percent)
                            }
                        }
                        sink.flush()
                        if (bytesSent < contentLength) {
                            throw IOException("Ukuran berkas yang terbaca kurang dari total ukuran yang diharapkan")
                        }
                    }
                }
            }

        val request =
            Request
                .Builder()
                .url(sessionUrl)
                .put(body)
                .header("Content-Range", "bytes $startByte-$endByte/$totalBytes")
                .header("Content-Length", contentLength.toString())
                .build()

        return executeUploadRequest(request, startByte)
    }

    private fun executeUploadRequest(
        request: Request,
        startByte: Long,
    ): UploadChunkResult =
        try {
            httpClient.newCall(request).execute().use { response ->
                when (response.code) {
                    308 -> {
                        val nextByte = parseNextByteFromRange(response.header("Range")).coerceAtLeast(startByte)
                        if (nextByte <= startByte) {
                            UploadChunkResult.Retryable
                        } else {
                            UploadChunkResult.Incomplete(nextByte)
                        }
                    }
                    200, 201 -> {
                        val (driveId, link) = parseDriveCompletionJson(response.body?.string().orEmpty())
                        UploadChunkResult.Success(driveId, link)
                    }
                    404, 410 -> {
                        android.util.Log.w("DriveResumableUploader", "Upload session expired with HTTP ${response.code}")
                        UploadChunkResult.SessionExpired
                    }
                    else -> {
                        val errorBody = response.body?.string().orEmpty()
                        android.util.Log.e("DriveResumableUploader", "Upload PUT failed HTTP ${response.code}: $errorBody")
                        when (DriveRepositoryImpl.mapDriveHttpError(response.code, errorBody)) {
                            is DriveNeedsConsentException -> UploadChunkResult.NeedsConsent
                            is DriveQuotaExceededException -> UploadChunkResult.QuotaExceeded
                            is DriveRateLimitException, is DriveServerException -> UploadChunkResult.Retryable
                            is DriveApiDisabledException -> UploadChunkResult.FatalError
                            else -> if (response.code == 403) UploadChunkResult.Retryable else UploadChunkResult.FatalError
                        }
                    }
                }
            }
        } catch (e: IOException) {
            android.util.Log.w("DriveResumableUploader", "Upload PUT IO error", e)
            UploadChunkResult.Retryable
        }

    companion object {
        const val STREAM_BUFFER_SIZE = 64 * 1024
        const val SKIP_BUFFER_SIZE = 32 * 1024
        const val PROGRESS_THROTTLE_MS = 120L
        private val DEFAULT_MEDIA_TYPE: MediaType = "application/octet-stream".toMediaType()

        fun safeMediaType(mimeType: String): MediaType = mimeType.toMediaTypeOrNull() ?: DEFAULT_MEDIA_TYPE

        fun parseDriveCompletionJson(bodyStr: String): Pair<String, String> {
            if (bodyStr.isBlank()) return "" to ""
            return try {
                val json = JSONObject(bodyStr)
                json.optString("id") to json.optString("webViewLink")
            } catch (_: Exception) {
                "" to ""
            }
        }

        fun skipFully(
            input: InputStream,
            bytesToSkip: Long,
        ): Boolean {
            if (bytesToSkip <= 0L) return true
            var remaining = bytesToSkip
            var skipBuffer: ByteArray? = null
            while (remaining > 0L) {
                val skipped = input.skip(remaining)
                if (skipped > 0L) {
                    remaining -= skipped
                } else {
                    val buf = skipBuffer ?: ByteArray(SKIP_BUFFER_SIZE).also { skipBuffer = it }
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val read = input.read(buf, 0, toRead)
                    if (read == -1) return false
                    remaining -= read
                }
            }
            return true
        }

        fun parseNextByteFromRange(rangeHeader: String?): Long {
            if (rangeHeader.isNullOrBlank()) return 0L
            val trimmed = rangeHeader.trim()
            val cleaned =
                when {
                    trimmed.startsWith("bytes=", ignoreCase = true) -> trimmed.substringAfter("=")
                    trimmed.startsWith("bytes ", ignoreCase = true) -> trimmed.substringAfter(" ")
                    else -> trimmed
                }
            val parts = cleaned.substringBefore("/").split("-")
            if (parts.size >= 2) {
                val end = parts[1].trim().toLongOrNull()
                if (end != null) return end + 1
            }
            return 0L
        }
    }
}
