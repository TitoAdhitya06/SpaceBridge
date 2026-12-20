package com.example.spacebridgeapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.spacebridgeapp.ui.navigation.SpaceBridgeNavHost
import com.example.spacebridgeapp.ui.theme.SpaceBridgeAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val container = (applicationContext as SpaceBridgeApplication).container
            val themeMode by container.preferencesRepository.themeMode.collectAsStateWithLifecycle(
                initialValue = null,
            )
            val isSystemDark = isSystemInDarkTheme()
            val isDarkTheme =
                when (themeMode) {
                    "light" -> false
                    "dark" -> true
                    else -> isSystemDark
                }

            SpaceBridgeAppTheme(isDarkTheme = isDarkTheme) {
                SpaceBridgeNavHost()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            val container = (applicationContext as SpaceBridgeApplication).container
            container.vaultSessionManager.lock()
        }
    }
}
