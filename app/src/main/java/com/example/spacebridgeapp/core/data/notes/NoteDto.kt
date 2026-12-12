package com.example.spacebridgeapp.core.data.notes

import com.example.spacebridgeapp.core.data.toTimestamp
import com.example.spacebridgeapp.core.model.ChecklistItem
import com.example.spacebridgeapp.core.model.Note
import com.example.spacebridgeapp.core.model.NoteStatus
import com.example.spacebridgeapp.core.model.NoteType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

fun NoteType.toFirestoreValue(): String =
    when (this) {
        NoteType.CHECKLIST -> "checklist"
        NoteType.TEXT -> "text"
    }

fun NoteStatus.toFirestoreValue(): String =
    when (this) {
        NoteStatus.ACTIVE -> "active"
        NoteStatus.ARCHIVED -> "archived"
        NoteStatus.TRASHED -> "trashed"
    }

fun String?.toNoteType(): NoteType =
    if (equals("checklist", ignoreCase = true)) {
        NoteType.CHECKLIST
    } else {
        NoteType.TEXT
    }

fun String?.toNoteStatus(): NoteStatus =
    when (this?.lowercase()) {
        "archived" -> NoteStatus.ARCHIVED
        "trashed" -> NoteStatus.TRASHED
        else -> NoteStatus.ACTIVE
    }

fun Note.toFirestoreMap(): Map<String, Any?> =
    mapOf(
        "type" to type.toFirestoreValue(),
        "title" to title.take(200),
        "body" to if (type == NoteType.CHECKLIST) "" else body.take(20000),
        "items" to
            if (type == NoteType.TEXT) {
                emptyList<Map<String, Any>>()
            } else {
                items.take(500).map { item ->
                    mapOf(
                        "id" to item.id,
                        "text" to item.text.take(1000),
                        "checked" to item.checked,
                    )
                }
            },
        "pinned" to pinned,
        "labelIds" to labelIds.take(10),
        "attachmentIds" to attachmentIds.take(20),
        "status" to status.toFirestoreValue(),
        "trashedAt" to trashedAt?.toTimestamp(),
        "createdAt" to (createdAt?.toTimestamp() ?: FieldValue.serverTimestamp()),
        "updatedAt" to FieldValue.serverTimestamp(),
        "schemaVersion" to 1,
    )

fun parseNote(
    id: String,
    data: Map<String, Any?>,
    hasPendingWrites: Boolean = false,
): Note {
    val rawItems = data["items"] as? List<*> ?: emptyList<Any>()
    val items =
        rawItems.mapNotNull { raw ->
            val map = raw as? Map<*, *> ?: return@mapNotNull null
            ChecklistItem(
                id = map["id"] as? String ?: "",
                text = map["text"] as? String ?: "",
                checked = map["checked"] as? Boolean ?: false,
            )
        }
    return Note(
        id = id,
        type = (data["type"] as? String).toNoteType(),
        title = data["title"] as? String ?: "",
        body = data["body"] as? String ?: "",
        items = items,
        pinned = data["pinned"] as? Boolean ?: false,
        labelIds = (data["labelIds"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        attachmentIds = (data["attachmentIds"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        status = (data["status"] as? String).toNoteStatus(),
        trashedAt = (data["trashedAt"] as? Timestamp)?.toInstant(),
        createdAt = (data["createdAt"] as? Timestamp)?.toInstant(),
        updatedAt = (data["updatedAt"] as? Timestamp)?.toInstant(),
        hasPendingWrites = hasPendingWrites,
    )
}

fun DocumentSnapshot.toNote(): Note? {
    if (!exists()) return null
    val data = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
    return parseNote(
        id = id,
        data = data,
        hasPendingWrites = metadata.hasPendingWrites(),
    )
}
