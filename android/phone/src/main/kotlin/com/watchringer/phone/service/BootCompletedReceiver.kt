package com.watchringer.phone.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.watchringer.phone.WatchRingerApp

/**
 * On boot or package update, triggers startup ownership journal recovery so any unclosed
 * mute operation is safely restored without automatically forcing active mode.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val app = context.applicationContext as? WatchRingerApp ?: return
            app.coordinator.runStartupRecovery()
        }
    }
}
