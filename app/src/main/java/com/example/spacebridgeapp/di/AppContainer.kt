package com.example.spacebridgeapp.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.example.spacebridgeapp.core.data.auth.AuthRepository
import com.example.spacebridgeapp.core.data.auth.AuthRepositoryImpl
import com.example.spacebridgeapp.core.data.cache.DefaultFileCacheManager
import com.example.spacebridgeapp.core.data.cache.FileCacheManager
import com.example.spacebridgeapp.core.data.drive.DriveApi
import com.example.spacebridgeapp.core.data.drive.DriveAuthManager
import com.example.spacebridgeapp.core.data.drive.DriveAuthManagerImpl
import com.example.spacebridgeapp.core.data.drive.DriveRepository
import com.example.spacebridgeapp.core.data.drive.DriveRepositoryImpl
import com.example.spacebridgeapp.core.data.files.FilesRepository
import com.example.spacebridgeapp.core.data.files.FilesRepositoryImpl
import com.example.spacebridgeapp.core.data.migration.LegacyMigrator
import com.example.spacebridgeapp.core.data.network.NetworkConnectivityObserver
import com.example.spacebridgeapp.core.data.network.NetworkObserver
import com.example.spacebridgeapp.core.data.notes.NotesRepository
import com.example.spacebridgeapp.core.data.notes.NotesRepositoryImpl
import com.example.spacebridgeapp.core.data.prefs.DefaultPreferencesRepository
import com.example.spacebridgeapp.core.data.prefs.PreferencesRepository
import com.example.spacebridgeapp.core.data.vault.VaultRepository
import com.example.spacebridgeapp.core.data.vault.VaultRepositoryImpl
import com.example.spacebridgeapp.core.data.vault.VaultSessionManager
import com.example.spacebridgeapp.core.work.DataStoreUploadSessionStore
import com.example.spacebridgeapp.core.work.DriveResumableUploader
import com.example.spacebridgeapp.core.work.UploadNotificationHelper
import com.example.spacebridgeapp.core.work.UploadSessionStore
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "spacebridge_preferences")

interface AppContainer {
    val firestore: FirebaseFirestore
    val auth: FirebaseAuth
    val dataStore: DataStore<Preferences>
    val okHttpClient: OkHttpClient
    val networkObserver: NetworkObserver
    val preferencesRepository: PreferencesRepository
    val authRepository: AuthRepository
    val driveAuthManager: DriveAuthManager
    val driveApi: DriveApi
    val driveRepository: DriveRepository
    val notesRepository: NotesRepository
    val vaultSessionManager: VaultSessionManager
    val vaultRepository: VaultRepository
    val filesRepository: FilesRepository
    val legacyMigrator: LegacyMigrator
    val fileCacheManager: FileCacheManager
    val uploadSessionStore: UploadSessionStore
    val uploadNotificationHelper: UploadNotificationHelper
    val driveResumableUploader: DriveResumableUploader
}

class DefaultAppContainer(
    private val context: Context,
) : AppContainer {
    private val appContext = context.applicationContext

    override val firestore: FirebaseFirestore
        get() = Firebase.firestore

    override val auth: FirebaseAuth by lazy {
        Firebase.auth
    }

    override val dataStore: DataStore<Preferences> by lazy {
        appContext.dataStore
    }

    override val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder().build()
    }

    override val networkObserver: NetworkObserver by lazy {
        NetworkConnectivityObserver(appContext)
    }

    override val preferencesRepository: PreferencesRepository by lazy {
        DefaultPreferencesRepository(dataStore)
    }

    override val fileCacheManager: FileCacheManager by lazy {
        DefaultFileCacheManager(appContext)
    }

    override val uploadSessionStore: UploadSessionStore by lazy {
        DataStoreUploadSessionStore(appContext)
    }

    override val uploadNotificationHelper: UploadNotificationHelper by lazy {
        UploadNotificationHelper(appContext)
    }

    override val authRepository: AuthRepository by lazy {
        AuthRepositoryImpl(
            auth = auth,
            context = appContext,
            preferencesRepository = preferencesRepository,
            firestoreProvider = { firestore },
            driveRepositoryProvider = { driveRepository },
            driveAuthManagerProvider = { driveAuthManager },
            fileCacheManager = fileCacheManager,
            uploadSessionStore = uploadSessionStore,
            onClearLocalFileData = { filesRepository.clearLocalData() },
            onClearVaultSession = {
                vaultSessionManager.lock()
                vaultSessionManager.clearFailedAttempts()
            },
        )
    }

    private val currentUidFlow by lazy {
        authRepository.currentUser.map { it?.uid }.distinctUntilChanged()
    }

    override val driveAuthManager: DriveAuthManager by lazy {
        DriveAuthManagerImpl(
            context = appContext,
            auth = auth,
            preferencesRepository = preferencesRepository,
        )
    }

    @OptIn(ExperimentalSerializationApi::class)
    override val driveApi: DriveApi by lazy {
        val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
                explicitNulls = false
                isLenient = true
                coerceInputValues = true
            }
        val contentType = "application/json".toMediaType()
        Retrofit
            .Builder()
            .baseUrl("https://www.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(DriveApi::class.java)
    }

    override val driveRepository: DriveRepository by lazy {
        DriveRepositoryImpl(
            driveApi = driveApi,
            driveAuthManager = driveAuthManager,
            userKeyProvider = { auth.currentUser?.uid },
            onRootFolderResolved = { folderId ->
                val uid = auth.currentUser?.uid ?: return@DriveRepositoryImpl
                firestore
                    .collection("users")
                    .document(uid)
                    .update("driveFolderId", folderId)
                    .await()
            },
        )
    }

    override val driveResumableUploader: DriveResumableUploader by lazy {
        val uploadClient =
            okHttpClient
                .newBuilder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()
        DriveResumableUploader(
            contentResolver = appContext.contentResolver,
            httpClient = uploadClient,
        )
    }

    override val notesRepository: NotesRepository by lazy {
        NotesRepositoryImpl(
            auth = auth,
            firestoreProvider = { firestore },
            uidFlow = currentUidFlow,
        )
    }

    override val vaultSessionManager: VaultSessionManager by lazy {
        VaultSessionManager()
    }

    override val vaultRepository: VaultRepository by lazy {
        VaultRepositoryImpl(
            sessionManager = vaultSessionManager,
            auth = auth,
            firestoreProvider = { firestore },
            uidFlow = currentUidFlow,
        )
    }

    override val legacyMigrator: LegacyMigrator by lazy {
        LegacyMigrator(
            firestoreProvider = { firestore },
        )
    }

    override val filesRepository: FilesRepository by lazy {
        FilesRepositoryImpl(
            context = appContext,
            auth = auth,
            firestoreProvider = { firestore },
            preferencesRepository = preferencesRepository,
            driveRepository = driveRepository,
            uidFlow = currentUidFlow,
        )
    }
}
