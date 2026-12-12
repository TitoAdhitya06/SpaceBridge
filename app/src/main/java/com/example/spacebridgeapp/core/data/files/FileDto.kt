package com.example.spacebridgeapp.core.data.files

import com.example.spacebridgeapp.core.data.toTimestamp
import com.example.spacebridgeapp.core.model.DriveFile
import com.example.spacebridgeapp.core.model.FileCategory
import com.example.spacebridgeapp.core.model.FileSource
import com.example.spacebridgeapp.core.model.FileStatus
import com.example.spacebridgeapp.core.util.categorizeMimeType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

fun FileCategory.toFirestoreValue(): String =
    when (this) {
        FileCategory.DOCUMENT -> "document"
        FileCategory.IMAGE -> "image"
        FileCategory.SPREADSHEET -> "spreadsheet"
        FileCategory.OTHER -> "other"
    }

fun FileSource.toFirestoreValue(): String =
    when (this) {
        FileSource.DRIVE -> "drive"
        FileSource.EXTERNAL_LINK -> "external_link"
    }

fun FileStatus.toFirestoreValue(): String =
    when (this) {
        FileStatus.UPLOADING -> "uploading"
        FileStatus.READY -> "ready"
        FileStatus.FAILED -> "failed"
        FileStatus.MISSING -> "missing"
        FileStatus.TRASHED -> "trashed"
    }

fun String?.toFileCategory(mimeType: String = "application/octet-stream"): FileCategory =
    when (this?.lowercase()) {
        "document" -> FileCategory.DOCUMENT
        "image" -> FileCategory.IMAGE
        "spreadsheet" -> FileCategory.SPREADSHEET
        "other" -> FileCategory.OTHER
        else -> categorizeMimeType(mimeType)
    }

fun String?.toFileSource(): FileSource =
    if (equals("external_link", ignoreCase = true)) {
        FileSource.EXTERNAL_LINK
    } else {
        FileSource.DRIVE
    }

fun String?.toFileStatus(): FileStatus =
    when (this?.lowercase()) {
        "uploading" -> FileStatus.UPLOADING
        "ready" -> FileStatus.READY
        "failed" -> FileStatus.FAILED
        "missing" -> FileStatus.MISSING
        "trashed" -> FileStatus.TRASHED
        else -> FileStatus.READY
    }

fun DriveFile.toFirestoreMap(): Map<String, Any?> =
    mapOf(
        "name" to name.take(255),
        "mimeType" to mimeType.take(255),
        "sizeBytes" to sizeBytes,
        "category" to category.toFirestoreValue(),
        "source" to source.toFirestoreValue(),
        "driveFileId" to driveFileId?.take(200),
        "webViewLink" to webViewLink?.take(2000),
        "externalUrl" to externalUrl?.take(2000),
        "md5Checksum" to null,
        "status" to status.toFirestoreValue(),
        "uploadDeviceId" to uploadDeviceId?.take(100),
        "pendingDriveOp" to pendingDriveOp,
        "shared" to shared,
        "sharePermissionId" to null,
        "trashedAt" to trashedAt?.toTimestamp(),
        "createdAt" to (createdAt?.toTimestamp() ?: FieldValue.serverTimestamp()),
        "updatedAt" to FieldValue.serverTimestamp(),
        "schemaVersion" to 1,
    )

fun parseDriveFile(
    id: String,
    data: Map<String, Any?>,
    hasPendingWrites: Boolean = false,
): DriveFile {
    val mimeType = data["mimeType"] as? String ?: "application/octet-stream"
    return DriveFile(
        id = id,
        name = data["name"] as? String ?: "",
        mimeType = mimeType,
        sizeBytes = (data["sizeBytes"] as? Number)?.toLong(),
        category = (data["category"] as? String).toFileCategory(mimeType),
        source = (data["source"] as? String).toFileSource(),
        driveFileId = data["driveFileId"] as? String,
        webViewLink = data["webViewLink"] as? String,
        externalUrl = data["externalUrl"] as? String,
        status = (data["status"] as? String).toFileStatus(),
        uploadDeviceId = data["uploadDeviceId"] as? String,
        pendingDriveOp = data["pendingDriveOp"] as? String,
        shared = data["shared"] as? Boolean ?: false,
        trashedAt = (data["trashedAt"] as? Timestamp)?.toInstant(),
        createdAt = (data["createdAt"] as? Timestamp)?.toInstant(),
        updatedAt = (data["updatedAt"] as? Timestamp)?.toInstant(),
        hasPendingWrites = hasPendingWrites,
    )
}

fun DocumentSnapshot.toDriveFile(): DriveFile? {
    if (!exists()) return null
    val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
    return parseDriveFile(
        id = id,
        data = data,
        hasPendingWrites = metadata.hasPendingWrites(),
    )
}
