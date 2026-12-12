package com.example.spacebridgeapp

import android.app.Application
import android.content.Context
import androidx.work.Configuration
import com.example.spacebridgeapp.core.work.SpaceBridgeWorkerFactory
import com.example.spacebridgeapp.di.AppContainer
import com.example.spacebridgeapp.di.DefaultAppContainer

class SpaceBridgeApplication :
    Application(),
    Configuration.Provider {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
    }

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(SpaceBridgeWorkerFactory(container))
                .build()
}

val Context.appContainer: AppContainer
    get() = (applicationContext as SpaceBridgeApplication).container
