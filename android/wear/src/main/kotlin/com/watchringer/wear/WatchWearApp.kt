package com.watchringer.wear

import android.app.Application
import com.watchringer.wear.controller.WatchRuntimeCoordinator

class WatchWearApp : Application() {
    lateinit var coordinator: WatchRuntimeCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        coordinator = WatchRuntimeCoordinator(this)
        coordinator.initialize()
    }
}
