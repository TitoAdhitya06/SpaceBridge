package com.example.spacebridgeapp.core.data.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.work.WorkManager
import androidx.work.await
import com.example.spacebridgeapp.R
import com.example.spacebridgeapp.core.data.cache.FileCacheManager
import com.example.spacebridgeapp.core.data.commitChunkedBatch
import com.example.spacebridgeapp.core.data.drive.DriveAuthManager
import com.example.spacebridgeapp.core.data.drive.DriveRepository
import com.example.spacebridgeapp.core.data.prefs.PreferencesRepository
import com.example.spacebridgeapp.core.model.AppUser
import com.example.spacebridgeapp.core.work.UploadSessionStore
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class AuthRepositoryImpl(
    private val auth: FirebaseAuth = Firebase.auth,
    private val context: Context,
    private val preferencesRepository: PreferencesRepository? = null,
    private val firestoreProvider: () -> FirebaseFirestore = { Firebase.firestore },
    private val driveRepositoryProvider: (() -> DriveRepository)? = null,
    private val driveAuthManagerProvider: (() -> DriveAuthManager)? = null,
    private val fileCacheManager: FileCacheManager? = null,
    private val uploadSessionStore: UploadSessionStore? = null,
    private val onClearLocalFileData: (() -> Unit)? = null,
    private val onClearVaultSession: (() -> Unit)? = null,
) : AuthRepository {
    private val _currentUser = MutableStateFlow<AppUser?>(auth.currentUser?.toAppUser())
    override val currentUser: StateFlow<AppUser?> = _currentUser.asStateFlow()

    private val authStateListener =
        FirebaseAuth.AuthStateListener { firebaseAuth ->
            _currentUser.value = firebaseAuth.currentUser?.toAppUser()
        }

    init {
        auth.addAuthStateListener(authStateListener)
    }

    override suspend fun signIn(activity: Activity): Result<Unit> =
        withContext(Dispatchers.IO) {
            signInInternal(activity)
        }

    override suspend fun signIn(context: Context): Result<Unit> =
        withContext(Dispatchers.IO) {
            signInInternal(context)
        }

    private suspend fun signInInternal(callContext: Context): Result<Unit> =
        try {
            val webClientId = callContext.getString(R.string.default_web_client_id)
            val option = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request =
                GetCredentialRequest
                    .Builder()
                    .addCredentialOption(option)
                    .build()

            val credentialManager = CredentialManager.create(callContext)
            val credentialResponse = credentialManager.getCredential(callContext, request)
            val credential = credentialResponse.credential

            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val authCredential = GoogleAuthProvider.getCredential(googleCredential.idToken, null)
                val authResult = auth.signInWithCredential(authCredential).await()

                val firebaseUser =
                    authResult.user
                        ?: return Result.failure(IllegalStateException("Pengguna Firebase tidak ditemukan setelah autentikasi Google"))

                upsertUserProfile(firebaseUser)
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Jenis kredensial tidak dikenali"))
            }
        } catch (e: GetCredentialCancellationException) {
            Result.failure(CancellationException("Login dibatalkan oleh pengguna"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    suspend fun upsertUserProfile(user: FirebaseUser) {
        val uid = user.uid
        val currentFirestore = firestoreProvider()
        val userDoc = currentFirestore.collection("users").document(uid)

        val snapshot =
            try {
                userDoc.get(Source.DEFAULT).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                try {
                    userDoc.get(Source.CACHE).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }

        val displayName = (user.displayName ?: "").take(100)
        val email = (user.email ?: "").take(200)
        val photoUrl = user.photoUrl?.toString()?.take(2000)

        val profileData: Map<String, Any?> =
            if (snapshot != null && snapshot.exists()) {
                val existingCreatedAt = snapshot.getTimestamp("createdAt") ?: Timestamp.now()
                val existingDriveFolderId = snapshot.getString("driveFolderId")
                val existingMigratedV3At = snapshot.getTimestamp("migratedV3At")

                mapOf(
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to photoUrl,
                    "driveFolderId" to existingDriveFolderId,
                    "migratedV3At" to existingMigratedV3At,
                    "createdAt" to existingCreatedAt,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "schemaVersion" to 1,
                )
            } else {
                mapOf(
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to photoUrl,
                    "driveFolderId" to null,
                    "migratedV3At" to null,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "schemaVersion" to 1,
                )
            }

        // Tulis profil sekali dan tunggu maksimal 3 detik agar login tetap responsif saat offline.
        val writeTask = userDoc.set(profileData)
        withTimeoutOrNull(3000L) {
            writeTask.await()
        }
    }

    override suspend fun signOut(): Unit =
        withContext(Dispatchers.IO) {
            // Akhiri sesi Auth lebih dulu agar seluruh snapshot listener reaktif tertutup sebelum persistence dibersihkan.
            _currentUser.value = null
            auth.signOut()

            runSafeCleanup { WorkManager.getInstance(context).cancelAllWork().await() }
            runSafeCleanup { uploadSessionStore?.clearAll() }
            runSafeCleanup { onClearLocalFileData?.invoke() }
            runSafeCleanup { onClearVaultSession?.invoke() }
            runSafeCleanup { driveRepositoryProvider?.invoke()?.clearCachedFolder() }
            runSafeCleanup { driveAuthManagerProvider?.invoke()?.revoke() }

            runSafeCleanup {
                val currentFirestore = firestoreProvider()
                currentFirestore.terminate().await()
                currentFirestore.clearPersistence().await()
            }

            runSafeCleanup {
                val manager = fileCacheManager
                if (manager != null) {
                    manager.clearCache()
                } else {
                    context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                    context.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() }
                }
            }

            runSafeCleanup { preferencesRepository?.clearUserPreferences() }
            runSafeCleanup {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            }
        }

    override suspend fun deleteAccount(
        activity: Activity,
        trashDriveFolder: Boolean,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val currentUser =
                    auth.currentUser
                        ?: return@withContext Result.failure(IllegalStateException("Tidak ada pengguna yang sedang login"))

                val uid = currentUser.uid
                val currentFirestore = firestoreProvider()

                if (trashDriveFolder) {
                    val driveRepo = driveRepositoryProvider?.invoke()
                    val folderId = driveRepo?.findRootFolder()?.getOrNull()
                    if (folderId != null) {
                        driveRepo.setFileTrashed(folderId, true).getOrThrow()
                    }
                }

                val userDoc = currentFirestore.collection("users").document(uid)
                coroutineScope {
                    listOf("notes", "files", "labels", "hiddenNotes", "vault")
                        .map { collectionName ->
                            async {
                                val snapshot = userDoc.collection(collectionName).get().await()
                                currentFirestore.commitChunkedBatch(snapshot.documents) { doc ->
                                    delete(doc.reference)
                                }
                            }
                        }.awaitAll()
                }

                userDoc.delete().await()

                try {
                    currentUser.delete().await()
                } catch (e: FirebaseAuthRecentLoginRequiredException) {
                    val reauth = signInInternal(activity)
                    if (reauth.isSuccess) {
                        auth.currentUser?.delete()?.await()
                    } else {
                        return@withContext Result.failure(e)
                    }
                }

                signOut()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private suspend inline fun runSafeCleanup(block: () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}

private fun FirebaseUser.toAppUser(): AppUser =
    AppUser(
        uid = uid,
        displayName = displayName ?: "",
        email = email ?: "",
        photoUrl = photoUrl?.toString(),
    )
