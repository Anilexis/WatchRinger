package com.watchringer.phone

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.watchringer.core.OperationMode
import com.watchringer.phone.ui.components.OneUITopHeader
import com.watchringer.phone.ui.components.WatchTrafficLightRow
import com.watchringer.phone.ui.screens.DashboardScreen
import com.watchringer.phone.ui.screens.DiagnosticsScreen
import com.watchringer.phone.ui.screens.OnboardingWizardDialog
import com.watchringer.phone.ui.screens.PairingScreen
import com.watchringer.phone.ui.screens.SettingsScreen
import com.watchringer.phone.ui.theme.WatchRingerTheme

class MainActivity : ComponentActivity() {
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        (application as? WatchRingerApp)?.coordinator?.refreshPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as WatchRingerApp

        setContent {
            val uiState by app.coordinator.uiState.collectAsStateWithLifecycle()

            WatchRingerTheme(
                themeMode = uiState.settings.themeMode,
                amoledDark = uiState.settings.amoledDark,
                dynamicColor = uiState.settings.dynamicColor
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    WatchRingerMainScreen(
                        app = app,
                        onRequestBluetooth = {
                            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        },
                        onRequestNotifications = {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        onOpenDndPolicySettings = {
                            runCatching {
                                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                            }
                        },
                        onOpenBatterySettings = {
                            runCatching {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", packageName, null)
                                )
                                startActivity(intent)
                            }
                        },
                        onCopyText = { text ->
                            val cm = getSystemService(ClipboardManager::class.java)
                            cm.setPrimaryClip(ClipData.newPlainText("WatchRinger Log", text))
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as? WatchRingerApp)?.coordinator?.refreshPermissions()
    }
}

private data class NavTab(val title: String, val selectedIcon: ImageVector, val unselectedIcon: ImageVector)

@Composable
private fun WatchRingerMainScreen(
    app: WatchRingerApp,
    onRequestBluetooth: () -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenDndPolicySettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onCopyText: (String) -> Unit
) {
    val coordinator = app.coordinator
    val uiState by coordinator.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showWizard by remember { mutableStateOf(!uiState.settings.onboardingCompleted) }

    val tabs = remember {
        listOf(
            NavTab("Главная", Icons.Filled.Home, Icons.Outlined.Home),
            NavTab("Часы", Icons.Filled.Watch, Icons.Outlined.Watch),
            NavTab("Журнал", Icons.AutoMirrored.Filled.ListAlt, Icons.AutoMirrored.Outlined.ListAlt),
            NavTab("Настройки", Icons.Filled.Settings, Icons.Outlined.Settings)
        )
    }

    val isRunning = uiState.settings.mode != OperationMode.OFF
    val subtitle = when (uiState.settings.mode) {
        OperationMode.OFF -> "Автоматизация выключена"

        OperationMode.OBSERVATION -> "Режим наблюдения (диагностика)"

        OperationMode.ACTIVE -> {
            val activeName = uiState.automation.activeWatch?.displayName
            if (activeName != null) "Рабочий режим · $activeName" else "Рабочий режим"
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(modifier = Modifier.statusBarsPadding()) {
                OneUITopHeader(
                    title = "WatchRinger",
                    subtitle = subtitle,
                    running = isRunning,
                    onToggleRunning = {
                        if (isRunning) {
                            coordinator.stopAndRestore()
                        } else {
                            coordinator.setMode(OperationMode.OBSERVATION)
                        }
                    },
                    statusRow = {
                        WatchTrafficLightRow(
                            wearState = uiState.automation.watchState,
                            hfpAvailable = uiState.automation.hfpAvailable,
                            isOwnedMuted = uiState.automation.isOwnedMuted,
                            ringerProfile = uiState.automation.systemAudio.ringerMode
                        )
                    }
                )
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer
            ) {
                tabs.forEachIndexed { index, tab ->
                    val selected = selectedTab == index
                    NavigationBarItem(
                        selected = selected,
                        onClick = { selectedTab = index },
                        icon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.title
                            )
                        },
                        label = { Text(tab.title, maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> DashboardScreen(
                    uiState = uiState,
                    onSelectMode = coordinator::setMode,
                    onStopAndRestore = coordinator::stopAndRestore,
                    onResumeManualYield = coordinator::resumeAfterManualYield,
                    onManualPing = coordinator::sendManualPing,
                    onRefreshHfp = coordinator::refreshHfp,
                    onOpenWizard = { showWizard = true },
                    onOpenPairingTab = { selectedTab = 1 }
                )

                1 -> PairingScreen(
                    uiState = uiState,
                    onRefreshNodes = coordinator::refreshWatchNodes,
                    onStartPairNode = coordinator::startPairVerification,
                    onCancelPair = coordinator::cancelPairVerification,
                    onRefreshHfp = coordinator::refreshHfp,
                    onBindHfpToWatch = coordinator::bindHfpToWatch,
                    onToggleOnePlusOHealth = coordinator::setWatchOnePlusOHealth,
                    onRemoveWatch = coordinator::removeBoundWatch,
                    onClearAllBindings = coordinator::clearAllWatchBindings,
                    onOhealthConfirmedChange = coordinator::setOhealthConfirmed,
                    onTestCallConfirmedChange = coordinator::setTestCallConfirmed
                )

                2 -> DiagnosticsScreen(
                    uiState = uiState,
                    onExportPreview = coordinator::exportLogsPreview,
                    onCopyText = onCopyText,
                    onClearLogs = coordinator::clearLogs
                )

                3 -> SettingsScreen(
                    uiState = uiState,
                    onRequestBluetoothPermission = onRequestBluetooth,
                    onRequestNotificationsPermission = onRequestNotifications,
                    onOpenDndPolicySettings = onOpenDndPolicySettings,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onPauseOnMultiHfpChange = coordinator::setPauseOnMultiHfp,
                    onAppearanceChange = coordinator::setAppearance,
                    onOpenWizard = { showWizard = true }
                )
            }
        }
    }

    if (showWizard) {
        OnboardingWizardDialog(
            uiState = uiState,
            onRequestBluetooth = onRequestBluetooth,
            onRequestNotifications = onRequestNotifications,
            onOhealthConfirmedChange = coordinator::setOhealthConfirmed,
            onGoToPairing = { selectedTab = 1 },
            onFinish = { startObs ->
                coordinator.completeOnboarding(startObs)
                showWizard = false
            },
            onDismiss = {
                coordinator.completeOnboarding(false)
                showWizard = false
            }
        )
    }
}
