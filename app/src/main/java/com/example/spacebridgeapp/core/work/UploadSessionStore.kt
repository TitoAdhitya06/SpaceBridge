package com.example.spacebridgeapp.core.work

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map

private val Context.uploadSessionDataStore by preferencesDataStore(name = "spacebridge_upload_sessions")

interface UploadSessionStore {
    suspend fun getSessionUrl(fileId: String): String?

    suspend fun saveSessionUrl(
        fileId: String,
        url: String,
    )

    suspend fun clearSessionUrl(fileId: String)

    suspend fun clearAll()
}

class DataStoreUploadSessionStore(
    private val context: Context,
) : UploadSessionStore {
    override suspend fun getSessionUrl(fileId: String): String? {
        val key = stringPreferencesKey("session_$fileId")
        return context.uploadSessionDataStore.data
            .map { it[key] }
            .firstOrNull()
    }

    override suspend fun saveSessionUrl(
        fileId: String,
        url: String,
    ) {
        val key = stringPreferencesKey("session_$fileId")
        context.uploadSessionDataStore.edit { it[key] = url }
    }

    override suspend fun clearSessionUrl(fileId: String) {
        val key = stringPreferencesKey("session_$fileId")
        context.uploadSessionDataStore.edit { it.remove(key) }
    }

    override suspend fun clearAll() {
        context.uploadSessionDataStore.edit { it.clear() }
    }
}
