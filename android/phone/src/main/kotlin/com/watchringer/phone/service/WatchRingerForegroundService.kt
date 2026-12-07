package com.watchringer.phone.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.watchringer.core.OperationMode
import com.watchringer.core.WearState
import com.watchringer.phone.MainActivity
import com.watchringer.phone.WatchRingerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class WatchRingerForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as WatchRingerApp
        if (intent?.action == ACTION_STOP_AND_RESTORE) {
            app.coordinator.stopAndRestore()
            return START_NOT_STICKY
        }

        val initial = buildNotification(app)
        val started = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                initial,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
            true
        }.getOrDefault(false)

        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        app.coordinator.onForegroundServiceStateChanged(true)
        serviceScope.launch {
            app.coordinator.uiState.collectLatest {
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIFICATION_ID, buildNotification(app))
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        (application as? WatchRingerApp)?.coordinator?.onForegroundServiceStateChanged(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Состояние WatchRinger",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Постоянный статус наблюдения часов и быстрая кнопка возврата звука"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(app: WatchRingerApp): Notification {
        val ui = app.coordinator.uiState.value
        val modeLabel = when (ui.settings.mode) {
            OperationMode.ACTIVE -> "Рабочий режим"
            OperationMode.OBSERVATION -> "Режим наблюдения"
            OperationMode.OFF -> "Остановка…"
        }
        val watchName = ui.automation.activeWatch?.displayName ?: "Часы"
        val watchLabel = when (ui.automation.watchState) {
            WearState.WORN -> "$watchName: Надеты"
            WearState.OFF_WRIST -> "$watchName: Сняты"
            WearState.UNKNOWN -> "$watchName: неизвестно"
        }
        val hfpLabel = if (ui.automation.hfpAvailable) "HFP готов" else "HFP нет"
        val audioLabel = if (ui.automation.isOwnedMuted) {
            "Без звука (авто)"
        } else {
            ui.automation.systemAudio.ringerMode.name
        }

        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, WatchRingerForegroundService::class.java).setAction(ACTION_STOP_AND_RESTORE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("WatchRinger · $modeLabel")
            .setContentText("$watchLabel · $hfpLabel · $audioLabel")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Остановить и вернуть звук",
                stopIntent
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "watchringer_status"
        private const val NOTIFICATION_ID = 4101
        const val ACTION_STOP_AND_RESTORE = "com.watchringer.phone.ACTION_STOP_AND_RESTORE"

        fun start(context: Context) {
            val intent = Intent(context, WatchRingerForegroundService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, WatchRingerForegroundService::class.java))
            }
        }
    }
}
