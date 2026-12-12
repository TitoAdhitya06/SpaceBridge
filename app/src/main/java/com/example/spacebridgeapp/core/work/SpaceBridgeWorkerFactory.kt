package com.example.spacebridgeapp.core.work

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.example.spacebridgeapp.di.AppContainer

class SpaceBridgeWorkerFactory(
    private val container: AppContainer,
) : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? =
        when (workerClassName) {
            UploadWorker::class.java.name ->
                UploadWorker(
                    appContext = appContext,
                    workerParams = workerParameters,
                    driveRepository = container.driveRepository,
                    firestoreProvider = { container.firestore },
                    uploader = container.driveResumableUploader,
                    sessionStore = container.uploadSessionStore,
                    notificationHelper = container.uploadNotificationHelper,
                )
            else -> null
        }
}
