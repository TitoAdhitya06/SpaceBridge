package com.example.spacebridgeapp.core.data.drive

import android.app.Activity
import android.content.Intent
import androidx.activity.result.IntentSenderRequest

sealed interface DriveConsentOutcome {
    data object Granted : DriveConsentOutcome

    data class NeedsConsent(
        val request: IntentSenderRequest,
    ) : DriveConsentOutcome

    data object Cancelled : DriveConsentOutcome

    data class Failed(
        val reason: String,
    ) : DriveConsentOutcome
}

object DriveConsentCoordinator {
    suspend fun authorize(
        manager: DriveAuthManager,
        activity: Activity? = null,
    ): DriveConsentOutcome {
        val result = if (activity != null) manager.authorize(activity) else manager.authorize()
        return result.toOutcome()
    }

    suspend fun handleConsentResult(
        manager: DriveAuthManager,
        resultCode: Int,
        data: Intent?,
    ): DriveConsentOutcome {
        if (resultCode != Activity.RESULT_OK) {
            return DriveConsentOutcome.Cancelled
        }
        return manager.handleConsentResult(data).toOutcome()
    }

    private fun DriveAuthResult.toOutcome(): DriveConsentOutcome =
        when (this) {
            is DriveAuthResult.Granted -> DriveConsentOutcome.Granted
            is DriveAuthResult.NeedsConsent ->
                DriveConsentOutcome.NeedsConsent(
                    IntentSenderRequest.Builder(pendingIntent).build(),
                )
            is DriveAuthResult.Failed -> DriveConsentOutcome.Failed(reason)
        }
}
