package com.example.spacebridgeapp.core.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo

class UploadNotificationHelper(
    private val context: Context,
) {
    private val manager: NotificationManager
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun ensureChannels() {
        val progressChannel =
            NotificationChannel(
                PROGRESS_CHANNEL_ID,
                "Progres Pengunggahan SpaceBridge",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Progres pengunggahan berkas ke Google Drive"
            }
        val resultChannel =
            NotificationChannel(
                RESULT_CHANNEL_ID,
                "Status Pengunggahan SpaceBridge",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Notifikasi berhasil atau gagal saat mengunggah berkas"
            }
        manager.createNotificationChannel(progressChannel)
        manager.createNotificationChannel(resultChannel)
    }

    fun createForegroundInfo(
        fileName: String,
        progressPercent: Int,
        notificationId: Int,
    ): ForegroundInfo {
        ensureChannels()
        val notification =
            NotificationCompat
                .Builder(context, PROGRESS_CHANNEL_ID)
                .setContentTitle("Mengunggah $fileName")
                .setContentText("$progressPercent% selesai")
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setProgress(100, progressPercent, false)
                .setOngoing(true)
                .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    fun updateProgress(
        fileName: String,
        progressPercent: Int,
        notificationId: Int,
    ) {
        notifySafely(notificationId) {
            ensureChannels()
            NotificationCompat
                .Builder(context, PROGRESS_CHANNEL_ID)
                .setContentTitle("Mengunggah $fileName")
                .setContentText("$progressPercent% selesai")
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setProgress(100, progressPercent, false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
        }
    }

    fun showError(
        message: String,
        notificationId: Int,
    ) {
        notifySafely(notificationId) {
            ensureChannels()
            NotificationCompat
                .Builder(context, RESULT_CHANNEL_ID)
                .setContentTitle("Unggahan Gagal")
                .setContentText(message)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setAutoCancel(true)
                .build()
        }
    }

    fun showSuccess(
        fileName: String,
        notificationId: Int,
    ) {
        notifySafely(notificationId) {
            ensureChannels()
            NotificationCompat
                .Builder(context, RESULT_CHANNEL_ID)
                .setContentTitle("Unggahan Berhasil")
                .setContentText("$fileName berhasil diunggah ke Google Drive")
                .setSmallIcon(android.R.drawable.stat_sys_upload_done)
                .setAutoCancel(true)
                .build()
        }
    }

    private inline fun notifySafely(
        notificationId: Int,
        buildNotification: () -> android.app.Notification,
    ) {
        try {
            manager.notify(notificationId, buildNotification())
        } catch (_: Exception) {
        }
    }

    companion object {
        const val PROGRESS_CHANNEL_ID = "spacebridge_upload_channel"
        const val RESULT_CHANNEL_ID = "spacebridge_upload_result_channel"
    }
}
