package com.watchringer.wear

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.watchringer.wear.ui.WatchMainScreen
import com.watchringer.wear.ui.theme.WatchRingerWearTheme

class MainActivity : ComponentActivity() {
    private val notificationsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WatchWearApp

        setContent {
            val uiState by app.coordinator.uiState.collectAsStateWithLifecycle()

            WatchRingerWearTheme {
                WatchMainScreen(
                    uiState = uiState,
                    onToggleMonitoring = { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        app.coordinator.setMonitoringEnabled(enabled)
                    },
                    onPushStatus = app.coordinator::pushCurrentStateNow,
                    onRespondPair = app.coordinator::respondToPairRequest
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as? WatchWearApp)?.coordinator?.refreshPhoneNode()
    }
}
