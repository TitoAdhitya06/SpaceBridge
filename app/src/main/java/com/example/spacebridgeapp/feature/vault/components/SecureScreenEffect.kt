package com.example.spacebridgeapp.feature.vault.components

import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import com.example.spacebridgeapp.core.util.findActivity
import java.util.WeakHashMap

/**
 * Mengelola FLAG_SECURE berbasis reference count per Window agar transisi antar-layar
 * privat tidak pernah mencabut perlindungan layar di tengah animasi navigasi.
 */
object SecureWindowController {
    private val activeCounts = WeakHashMap<Window, Int>()

    @Synchronized
    fun acquire(window: Window) {
        val current = activeCounts[window] ?: 0
        if (current == 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        activeCounts[window] = current + 1
    }

    @Synchronized
    fun release(window: Window) {
        val current = activeCounts[window] ?: 0
        val next = (current - 1).coerceAtLeast(0)
        if (next == 0) {
            activeCounts.remove(window)
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activeCounts[window] = next
        }
    }
}

@Composable
fun SecureScreenEffect(enabled: Boolean = true) {
    val context = LocalContext.current
    DisposableEffect(context, enabled) {
        val window = if (enabled) context.findActivity()?.window else null
        if (window != null) {
            SecureWindowController.acquire(window)
        }
        onDispose {
            if (window != null) {
                SecureWindowController.release(window)
            }
        }
    }
}
