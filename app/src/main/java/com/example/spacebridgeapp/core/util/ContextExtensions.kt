package com.example.spacebridgeapp.core.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri

tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

object ExternalIntentLauncher {
    fun openUri(
        context: Context,
        uri: Uri,
        mimeType: String,
    ): Boolean =
        runCatching {
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            context.startActivity(Intent.createChooser(intent, "Buka berkas dengan"))
        }.isSuccess

    fun openWebLink(
        context: Context,
        url: String,
    ): Boolean =
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.isSuccess

    fun shareLink(
        context: Context,
        url: String,
    ): Boolean =
        runCatching {
            val shareIntent =
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, url)
                }
            context.startActivity(Intent.createChooser(shareIntent, "Bagikan tautan berkas"))
        }.isSuccess
}
