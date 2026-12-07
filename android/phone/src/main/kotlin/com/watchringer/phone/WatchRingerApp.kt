package com.watchringer.phone

import android.app.Application
import com.watchringer.phone.controller.PhoneRuntimeCoordinator

class WatchRingerApp : Application() {
    lateinit var coordinator: PhoneRuntimeCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        coordinator = PhoneRuntimeCoordinator(this)
        coordinator.initialize()
    }
}
