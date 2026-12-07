package com.watchringer.phone.controller

import android.Manifest
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.watchringer.core.AudioOpKind
import com.watchringer.core.AutomationConfig
import com.watchringer.core.AutomationState
import com.watchringer.core.BoundWatchProfile
import com.watchringer.core.ChallengeRequestMessage
import com.watchringer.core.ChallengeResponseMessage
import com.watchringer.core.DiagnosticEntry
import com.watchringer.core.DiagnosticLogBuffer
import com.watchringer.core.EngineEffect
import com.watchringer.core.EngineEvent
import com.watchringer.core.LogCategory
import com.watchringer.core.OperationMode
import com.watchringer.core.PairConfirmAckMessage
import com.watchringer.core.PairConfirmRequestMessage
import com.watchringer.core.PhoneAutomationEngine
import com.watchringer.core.ProtocolMessage
import com.watchringer.core.WearEventMessage
import com.watchringer.phone.audio.PhoneAudioController
import com.watchringer.phone.bluetooth.HfpMonitor
import com.watchringer.phone.bluetooth.HfpSnapshot
import com.watchringer.phone.service.WatchRingerForegroundService
import com.watchringer.phone.storage.AppSettings
import com.watchringer.phone.storage.AppSettingsStore
import com.watchringer.phone.storage.AtomicOwnershipJournalStore
import com.watchringer.phone.storage.detectOnePlusOHealth
import com.watchringer.phone.wear.DiscoveredWatchNode
import com.watchringer.phone.wear.WearDataLayerClient
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PendingPairChallenge(
    val targetNodeId: String,
    val targetNodeName: String,
    val code: String,
    val nonce: String
)

data class PhoneUiState(
    val settings: AppSettings = AppSettings(),
    val automation: AutomationState = AutomationState(),
    val hfp: HfpSnapshot = HfpSnapshot(),
    val discoveredNodes: List<DiscoveredWatchNode> = emptyList(),
    val nearbyNodeIds: Set<String> = emptySet(),
    val bluetoothPermissionGranted: Boolean = false,
    val notificationsPermissionGranted: Boolean = false,
    val pendingPair: PendingPairChallenge? = null,
    val lastPingRttMs: Long? = null,
    val lastPingStatus: String? = null,
    val foregroundRunning: Boolean = false,
    val logs: List<DiagnosticEntry> = emptyList()
)

/**
 * Single process-wide serialized controller owning [PhoneAutomationEngine], audio transitions,
 * atomic ownership journal, HFP monitoring across multiple trusted watches, and Wear OS Data Layer messaging.
 */
class PhoneRuntimeCoordinator(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val random = SecureRandom()

    private val journalStore = AtomicOwnershipJournalStore(context)
    private val settingsStore = AppSettingsStore(context)
    private val audioController = PhoneAudioController(context)
    private val wearClient = WearDataLayerClient(context)
    private val logBuffer = DiagnosticLogBuffer(maxEntries = 300)
    private val engine = PhoneAutomationEngine(
        nonceProvider = { "n-${SystemClock.elapsedRealtime()}-${random.nextInt(100_000)}" }
    )

    private val hfpMonitor = HfpMonitor(context) { hfpSnapshot ->
        scope.launch {
            onHfpUpdated(hfpSnapshot)
        }
    }

    private val _uiState = MutableStateFlow(PhoneUiState(settings = settingsStore.load()))
    val uiState: StateFlow<PhoneUiState> = _uiState.asStateFlow()

    @Volatile
    private var initialized = false

    @Volatile
    private var lastPingSentElapsedMs: Long? = null

    private val audioReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION,
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    scope.launch {
                        mutex.withLock {
                            val snap = audioController.readSnapshot()
                            dispatchLocked(
                                EngineEvent.SystemRingerChanged(
                                    nowElapsedMs = SystemClock.elapsedRealtime(),
                                    nowEpochMs = System.currentTimeMillis(),
                                    snapshot = snap
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun initialize() {
        if (initialized) return
        initialized = true

        val audioFilter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }
        ContextCompat.registerReceiver(context, audioReceiver, audioFilter, ContextCompat.RECEIVER_EXPORTED)

        scope.launch {
            runStartupRecovery()
            val settings = settingsStore.load()
            hfpMonitor.start(settings.boundWatches.map { it.hfpKey }.toSet())
            refreshPermissions()
            refreshWatchNodes()
            startTickerLoop()
        }
    }

    fun runStartupRecovery() {
        scope.launch {
            mutex.withLock {
                val journal = journalStore.read()
                val audioSnap = audioController.readSnapshot()
                val settings = settingsStore.load()
                dispatchLocked(
                    EngineEvent.StartupRecovery(
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        nowEpochMs = System.currentTimeMillis(),
                        systemAudio = audioSnap,
                        journal = journal
                    )
                )
                dispatchLocked(
                    EngineEvent.ConfigChanged(
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        nowEpochMs = System.currentTimeMillis(),
                        config = buildConfig(settings)
                    )
                )
                syncForegroundServiceLocked(settings.mode)
            }
        }
    }

    fun refreshPermissions() {
        scope.launch {
            mutex.withLock {
                val btOk = hasBluetoothPermission()
                val notifOk = hasNotificationPermission()
                val audioSnap = audioController.readSnapshot()
                _uiState.value = _uiState.value.copy(
                    bluetoothPermissionGranted = btOk,
                    notificationsPermissionGranted = notifOk
                )
                dispatchLocked(
                    EngineEvent.PermissionsChanged(
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        nowEpochMs = System.currentTimeMillis(),
                        permissionsReady = btOk,
                        dndPolicyAccessGranted = audioSnap.dndPolicyAccessGranted
                    )
                )
                if (btOk) {
                    hfpMonitor.refresh()
                }
            }
        }
    }

    fun refreshHfp() {
        scope.launch {
            hfpMonitor.refresh()
        }
    }

    fun refreshWatchNodes() {
        scope.launch {
            val result = wearClient.discoverWatchNodes()
            mutex.withLock {
                result.onSuccess { nodes ->
                    val nearbyIds = nodes.filter { it.isNearby }.map { it.id }.toSet()
                    _uiState.value = _uiState.value.copy(
                        discoveredNodes = nodes,
                        nearbyNodeIds = nearbyIds
                    )
                    logBuffer.record(
                        timestampMs = System.currentTimeMillis(),
                        category = LogCategory.PROTOCOL,
                        event = "NODES_DISCOVERED",
                        reason = "count=${nodes.size}, nearbyCount=${nearbyIds.size}"
                    )
                    publishUiLocked()
                }.onFailure { err ->
                    logBuffer.record(
                        timestampMs = System.currentTimeMillis(),
                        category = LogCategory.PROTOCOL,
                        event = "NODES_DISCOVERY_FAILED",
                        reason = err.javaClass.simpleName,
                        apiResult = "ERROR"
                    )
                    publishUiLocked()
                }
            }
        }
    }

    fun setMode(mode: OperationMode) {
        updateSettings { it.copy(mode = mode) }
    }

    fun setOhealthConfirmed(confirmed: Boolean) {
        updateSettings {
            val needOhealth = it.hasAnyOnePlusWatch
            val nextMode = if (!confirmed && needOhealth && it.mode == OperationMode.ACTIVE) {
                OperationMode.OBSERVATION
            } else {
                it.mode
            }
            it.copy(ohealthConfirmed = confirmed, mode = nextMode)
        }
    }

    fun setTestCallConfirmed(confirmed: Boolean) {
        updateSettings {
            val nextMode = if (!confirmed && it.mode == OperationMode.ACTIVE) OperationMode.OBSERVATION else it.mode
            it.copy(testCallConfirmed = confirmed, mode = nextMode)
        }
    }

    fun setPauseOnMultiHfp(enabled: Boolean) {
        updateSettings { it.copy(pauseOnMultiHfp = enabled) }
    }

    fun setAppearance(themeMode: String, amoledDark: Boolean, dynamicColor: Boolean) {
        updateSettings {
            it.copy(themeMode = themeMode, amoledDark = amoledDark, dynamicColor = dynamicColor)
        }
    }

    fun completeOnboarding(startObservation: Boolean) {
        updateSettings {
            it.copy(
                onboardingCompleted = true,
                mode = if (startObservation && it.mode == OperationMode.OFF) OperationMode.OBSERVATION else it.mode
            )
        }
    }

    fun bindHfpToWatch(nodeId: String, address: String, displayName: String) {
        updateSettings { current ->
            val updated = current.boundWatches.map { watch ->
                if (watch.nodeId == nodeId) {
                    watch.copy(
                        hfpKey = address,
                        hfpDisplayName = displayName,
                        isOnePlusOHealth =
                            watch.isOnePlusOHealth || detectOnePlusOHealth(watch.displayName, displayName)
                    )
                } else {
                    watch
                }
            }
            current.copy(boundWatches = updated)
        }
    }

    fun setWatchOnePlusOHealth(nodeId: String, isOnePlus: Boolean) {
        updateSettings { current ->
            val updated = current.boundWatches.map { watch ->
                if (watch.nodeId == nodeId) watch.copy(isOnePlusOHealth = isOnePlus) else watch
            }
            current.copy(boundWatches = updated)
        }
    }

    fun removeBoundWatch(nodeId: String) {
        updateSettings { current ->
            val remaining = current.boundWatches.filterNot { it.nodeId == nodeId }
            val nextMode = if (remaining.isEmpty()) OperationMode.OFF else current.mode
            current.copy(boundWatches = remaining, mode = nextMode)
        }
    }

    fun clearAllWatchBindings() {
        updateSettings {
            it.copy(
                mode = OperationMode.OFF,
                boundWatches = emptyList(),
                testCallConfirmed = false
            )
        }
    }

    fun startPairVerification(node: DiscoveredWatchNode) {
        scope.launch {
            val code = String.format("%06d", random.nextInt(1_000_000))
            val nonce = "pair-${SystemClock.elapsedRealtime()}-${random.nextInt(10_000)}"
            mutex.withLock {
                _uiState.value = _uiState.value.copy(
                    pendingPair = PendingPairChallenge(
                        targetNodeId = node.id,
                        targetNodeName = node.displayName,
                        code = code,
                        nonce = nonce
                    )
                )
            }
            val msg = PairConfirmRequestMessage(code = code, challengeNonce = nonce)
            val result = wearClient.sendMessage(node.id, msg)
            mutex.withLock {
                logBuffer.record(
                    timestampMs = System.currentTimeMillis(),
                    category = LogCategory.PROTOCOL,
                    event = "PAIR_CODE_SENT",
                    reason = if (result.isSuccess) "AWAITING_WATCH_CONFIRM" else "SEND_FAILED",
                    apiResult = if (result.isSuccess) "OK" else result.exceptionOrNull()?.javaClass?.simpleName
                )
                publishUiLocked()
            }
        }
    }

    fun cancelPairVerification() {
        scope.launch {
            mutex.withLock {
                _uiState.value = _uiState.value.copy(pendingPair = null)
            }
        }
    }

    fun sendManualPing() {
        scope.launch {
            val ui = _uiState.value
            val targetWatch = ui.automation.activeWatch
                ?: ui.settings.boundWatches.firstOrNull { it.nodeId in ui.nearbyNodeIds }
                ?: ui.settings.boundWatches.firstOrNull()
                ?: return@launch

            lastPingSentElapsedMs = SystemClock.elapsedRealtime()
            mutex.withLock {
                _uiState.value = _uiState.value.copy(lastPingStatus = "Запрос к ${targetWatch.displayName}…")
            }
            val nonce = "ping-${SystemClock.elapsedRealtime()}-${random.nextInt(10_000)}"
            val req = ChallengeRequestMessage(
                nonce = nonce,
                expectedSessionId = engine.state.activeSessionId
            )
            val res = wearClient.sendMessage(targetWatch.nodeId, req)
            mutex.withLock {
                if (res.isFailure) {
                    _uiState.value = _uiState.value.copy(
                        lastPingStatus = "Ошибка отправки: ${res.exceptionOrNull()?.javaClass?.simpleName}"
                    )
                    logBuffer.record(
                        timestampMs = System.currentTimeMillis(),
                        category = LogCategory.PROTOCOL,
                        event = "MANUAL_PING_FAILED",
                        reason = res.exceptionOrNull()?.javaClass?.simpleName ?: "ERROR",
                        apiResult = "ERROR"
                    )
                } else {
                    logBuffer.record(
                        timestampMs = System.currentTimeMillis(),
                        category = LogCategory.PROTOCOL,
                        event = "MANUAL_PING_SENT",
                        reason = "AWAITING_RESPONSE",
                        apiResult = "OK"
                    )
                }
                publishUiLocked()
            }
        }
    }

    fun stopAndRestore() {
        scope.launch {
            mutex.withLock {
                val updated = _uiState.value.settings.copy(mode = OperationMode.OFF)
                settingsStore.save(updated)
                _uiState.value = _uiState.value.copy(settings = updated)
                dispatchLocked(
                    EngineEvent.StopAndRestoreRequested(
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        nowEpochMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun resumeAfterManualYield() {
        scope.launch {
            mutex.withLock {
                dispatchLocked(
                    EngineEvent.ResumeAfterManualYield(
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        nowEpochMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun onIncomingWearMessage(sourceNodeId: String, message: ProtocolMessage) {
        scope.launch {
            mutex.withLock {
                val nowElapsed = SystemClock.elapsedRealtime()
                val nowEpoch = System.currentTimeMillis()
                when (message) {
                    is WearEventMessage -> {
                        dispatchLocked(
                            EngineEvent.IncomingWearEvent(
                                nowElapsedMs = nowElapsed,
                                nowEpochMs = nowEpoch,
                                sourceNodeId = sourceNodeId,
                                message = message
                            )
                        )
                    }

                    is ChallengeResponseMessage -> {
                        val pingStart = lastPingSentElapsedMs
                        if (pingStart != null && message.nonce.startsWith("ping-")) {
                            val rtt = (nowElapsed - pingStart).coerceAtLeast(0L)
                            lastPingSentElapsedMs = null
                            val watchName = _uiState.value.settings.boundWatches
                                .firstOrNull { it.nodeId == sourceNodeId }?.displayName ?: "Часы"
                            _uiState.value = _uiState.value.copy(
                                lastPingRttMs = rtt,
                                lastPingStatus = "$watchName: $rtt мс (${message.state.name})"
                            )
                            logBuffer.record(
                                timestampMs = nowEpoch,
                                category = LogCategory.PROTOCOL,
                                event = "MANUAL_PING_OK",
                                reason = "state=${message.state.name}",
                                freshnessMs = rtt,
                                apiResult = "OK"
                            )
                            publishUiLocked()
                        } else {
                            dispatchLocked(
                                EngineEvent.IncomingChallengeResponse(
                                    nowElapsedMs = nowElapsed,
                                    nowEpochMs = nowEpoch,
                                    sourceNodeId = sourceNodeId,
                                    message = message
                                )
                            )
                        }
                    }

                    is PairConfirmAckMessage -> {
                        val pending = _uiState.value.pendingPair
                        if (pending != null &&
                            pending.targetNodeId == sourceNodeId &&
                            pending.nonce == message.challengeNonce &&
                            pending.code == message.code
                        ) {
                            if (message.accepted) {
                                val currentList = _uiState.value.settings.boundWatches
                                val existing = currentList.firstOrNull { it.nodeId == pending.targetNodeId }
                                val newProfile = existing?.copy(displayName = pending.targetNodeName)
                                    ?: BoundWatchProfile(
                                        nodeId = pending.targetNodeId,
                                        displayName = pending.targetNodeName,
                                        hfpKey = "",
                                        hfpDisplayName = "",
                                        isOnePlusOHealth = detectOnePlusOHealth(pending.targetNodeName)
                                    )
                                val merged = currentList.filterNot { it.nodeId == pending.targetNodeId } + newProfile
                                val nextSettings = _uiState.value.settings.copy(boundWatches = merged)
                                settingsStore.save(nextSettings)
                                _uiState.value = _uiState.value.copy(
                                    settings = nextSettings,
                                    pendingPair = null
                                )
                                logBuffer.record(
                                    timestampMs = nowEpoch,
                                    category = LogCategory.PROTOCOL,
                                    event = "PAIR_CONFIRMED",
                                    reason = "WATCH_ADDED_TOTAL_${merged.size}",
                                    apiResult = "OK"
                                )
                                dispatchLocked(
                                    EngineEvent.ConfigChanged(
                                        nowElapsedMs = nowElapsed,
                                        nowEpochMs = nowEpoch,
                                        config = buildConfig(nextSettings)
                                    )
                                )
                            } else {
                                _uiState.value = _uiState.value.copy(pendingPair = null)
                                logBuffer.record(
                                    timestampMs = nowEpoch,
                                    category = LogCategory.PROTOCOL,
                                    event = "PAIR_REJECTED_ON_WATCH",
                                    reason = "USER_DECLINED"
                                )
                                publishUiLocked()
                            }
                        }
                    }

                    else -> Unit
                }
            }
        }
    }

    fun onCapabilityChanged(nodes: List<Pair<String, Boolean>>) {
        scope.launch {
            mutex.withLock {
                val presentIds = nodes.map { it.first }.toSet()
                val nearbyIds = nodes.filter { it.second }.map { it.first }.toSet()
                _uiState.value = _uiState.value.copy(nearbyNodeIds = nearbyIds)
                val activeId = engine.state.activeWatchNodeId
                if (activeId != null && activeId !in presentIds) {
                    dispatchLocked(
                        EngineEvent.WatchDisconnected(
                            nowElapsedMs = SystemClock.elapsedRealtime(),
                            nowEpochMs = System.currentTimeMillis(),
                            nodeId = activeId
                        )
                    )
                }
            }
        }
    }

    fun onForegroundServiceStateChanged(running: Boolean) {
        _uiState.value = _uiState.value.copy(foregroundRunning = running)
    }

    fun clearLogs() {
        logBuffer.clear()
        _uiState.value = _uiState.value.copy(logs = emptyList())
    }

    fun exportLogsPreview(): String = logBuffer.formatForExport()

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        scope.launch {
            mutex.withLock {
                val next = transform(_uiState.value.settings)
                settingsStore.save(next)
                _uiState.value = _uiState.value.copy(settings = next)
                hfpMonitor.updateBoundAddresses(next.boundWatches.map { it.hfpKey }.toSet())
                dispatchLocked(
                    EngineEvent.ConfigChanged(
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        nowEpochMs = System.currentTimeMillis(),
                        config = buildConfig(next)
                    )
                )
                syncForegroundServiceLocked(next.mode)
            }
        }
    }

    private suspend fun onHfpUpdated(snapshot: HfpSnapshot) {
        mutex.withLock {
            _uiState.value = _uiState.value.copy(hfp = snapshot)
            val boundKeysUpper = _uiState.value.settings.boundWatches
                .map { it.hfpKey.uppercase() }
                .filter { it.isNotBlank() }
                .toSet()
            val connectedBound = if (snapshot.bluetoothEnabled && snapshot.proxyConnected) {
                snapshot.connectedAddresses.filter { it in boundKeysUpper }.toSet()
            } else {
                emptySet()
            }
            dispatchLocked(
                EngineEvent.HfpStateChanged(
                    nowElapsedMs = SystemClock.elapsedRealtime(),
                    nowEpochMs = System.currentTimeMillis(),
                    connectedHfpKeys = connectedBound,
                    otherUntrustedHfpCount = if (snapshot.bluetoothEnabled && snapshot.proxyConnected) {
                        snapshot.untrustedConnectedCount
                    } else {
                        0
                    }
                )
            )
        }
    }

    private fun startTickerLoop() {
        scope.launch {
            while (isActive) {
                delay(2_000L)
                mutex.withLock {
                    if (engine.state.config.mode != OperationMode.OFF || engine.state.ownership != null) {
                        dispatchLocked(
                            EngineEvent.TimerTick(
                                nowElapsedMs = SystemClock.elapsedRealtime(),
                                nowEpochMs = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
        }
    }

    private fun buildConfig(settings: AppSettings): AutomationConfig = AutomationConfig(
        mode = settings.mode,
        boundWatches = settings.boundWatches,
        permissionsReady = hasBluetoothPermission(),
        ohealthConfirmed = settings.ohealthConfirmed,
        testCallConfirmed = settings.testCallConfirmed,
        pauseOnMultiHfp = settings.pauseOnMultiHfp
    )

    private fun hasBluetoothPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_CONNECT
    ) == PackageManager.PERMISSION_GRANTED

    private fun hasNotificationPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED

    private fun dispatchLocked(event: EngineEvent) {
        val result = engine.process(event)
        for (effect in result.effects) {
            executeEffectLocked(effect)
        }
        publishUiLocked()
    }

    private fun executeEffectLocked(effect: EngineEffect) {
        when (effect) {
            is EngineEffect.WriteJournal -> journalStore.writeAtomic(effect.record)

            EngineEffect.ClearJournal -> journalStore.clear()

            is EngineEffect.ApplyRingerMute -> {
                val outcome = audioController.applySilent()
                dispatchLocked(
                    EngineEvent.AudioOperationResult(
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        nowEpochMs = System.currentTimeMillis(),
                        generation = effect.generation,
                        kind = AudioOpKind.APPLY_MUTE,
                        applied = outcome.applied,
                        postSnapshot = outcome.postSnapshot,
                        errorCode = outcome.errorCode
                    )
                )
            }

            is EngineEffect.RestoreRinger -> {
                val outcome = audioController.restore(effect.targetProfile, effect.targetRingVolume)
                dispatchLocked(
                    EngineEvent.AudioOperationResult(
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        nowEpochMs = System.currentTimeMillis(),
                        generation = effect.generation,
                        kind = AudioOpKind.RESTORE,
                        applied = outcome.applied,
                        postSnapshot = outcome.postSnapshot,
                        errorCode = outcome.errorCode
                    )
                )
            }

            is EngineEffect.SendChallengeRequest -> {
                scope.launch {
                    val res = wearClient.sendMessage(effect.targetNodeId, effect.request)
                    if (res.isFailure) {
                        mutex.withLock {
                            logBuffer.record(
                                timestampMs = System.currentTimeMillis(),
                                category = LogCategory.PROTOCOL,
                                event = "CHALLENGE_SEND_FAILED",
                                reason = res.exceptionOrNull()?.javaClass?.simpleName ?: "ERROR",
                                apiResult = "ERROR"
                            )
                            publishUiLocked()
                        }
                    }
                }
            }

            EngineEffect.StopForegroundService -> {
                WatchRingerForegroundService.stop(context)
            }

            is EngineEffect.LogEvent -> {
                logBuffer.record(
                    timestampMs = System.currentTimeMillis(),
                    category = effect.category,
                    event = effect.event,
                    reason = effect.reason,
                    freshnessMs = effect.freshnessMs,
                    apiResult = effect.apiResult
                )
            }
        }
    }

    private fun syncForegroundServiceLocked(mode: OperationMode) {
        if (mode == OperationMode.OBSERVATION || mode == OperationMode.ACTIVE) {
            if (hasBluetoothPermission()) {
                WatchRingerForegroundService.start(context)
            }
        } else if (engine.state.ownership == null && !engine.state.stopInProgress) {
            WatchRingerForegroundService.stop(context)
        }
    }

    private fun publishUiLocked() {
        _uiState.value = _uiState.value.copy(
            automation = engine.state,
            logs = logBuffer.snapshot()
        )
    }
}
