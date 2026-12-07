package com.watchringer.core

enum class OperationMode {
    OFF,
    OBSERVATION,
    ACTIVE
}

enum class FreshnessStatus {
    IDLE,
    AWAITING_CHALLENGE,
    FRESH,
    EXPIRED
}

enum class PauseReason {
    NONE,
    MODE_OFF,
    OBSERVATION_ONLY,
    MISSING_PERMISSIONS,
    WATCH_NOT_BOUND,
    OHEALTH_UNCONFIRMED,
    TEST_CALL_UNCONFIRMED,
    HFP_UNAVAILABLE,
    MULTI_HFP_CONFLICT,
    WATCH_OFF_WRIST,
    WATCH_UNKNOWN,
    FRESHNESS_EXPIRED,
    ALREADY_SILENT_OR_VIBRATE,
    USER_DND_ACTIVE,
    MANUAL_USER_YIELD,
    UNEXPECTED_DND_SIDE_EFFECT,
    AUDIO_API_ERROR,
    STOPPING
}

enum class AudioOpKind {
    APPLY_MUTE,
    RESTORE
}

data class BoundWatchProfile(
    val nodeId: String,
    val displayName: String,
    val hfpKey: String,
    val hfpDisplayName: String = "",
    val isOnePlusOHealth: Boolean = false
)

data class AutomationConfig(
    val mode: OperationMode = OperationMode.OFF,
    val boundWatches: List<BoundWatchProfile> = emptyList(),
    val permissionsReady: Boolean = false,
    val ohealthConfirmed: Boolean = false,
    val testCallConfirmed: Boolean = false,
    val pauseOnMultiHfp: Boolean = true,
    val refreshIntervalMs: Long = ProtocolConstants.DEFAULT_REFRESH_INTERVAL_MS,
    val freshnessTimeoutMs: Long = ProtocolConstants.DEFAULT_FRESHNESS_TIMEOUT_MS,
    val challengeTimeoutMs: Long = ProtocolConstants.DEFAULT_CHALLENGE_TIMEOUT_MS
) {
    fun findWatchByNode(nodeId: String?): BoundWatchProfile? =
        if (nodeId.isNullOrBlank()) null else boundWatches.firstOrNull { it.nodeId == nodeId }

    val hasAnyOnePlusWatch: Boolean
        get() = boundWatches.any { it.isOnePlusOHealth }
}

data class InFlightAudioOp(val generation: Long, val kind: AudioOpKind, val dndWasActiveBefore: Boolean)

data class AutomationState(
    val config: AutomationConfig = AutomationConfig(),
    val activeWatchNodeId: String? = null,
    val connectedHfpKeys: Set<String> = emptySet(),
    val otherUntrustedHfpCount: Int = 0,
    val watchState: WearState = WearState.UNKNOWN,
    val watchSensorAvailable: Boolean = false,
    val activeSessionId: String? = null,
    val lastSeq: Long = -1L,
    val lastConfirmedWornElapsedMs: Long? = null,
    val freshnessStatus: FreshnessStatus = FreshnessStatus.IDLE,
    val pendingChallengeNonce: String? = null,
    val pendingChallengeExpiresAtElapsedMs: Long? = null,
    val lastChallengeSentElapsedMs: Long? = null,
    val ownership: OwnershipRecord? = null,
    val inFlightOp: InFlightAudioOp? = null,
    val nextGeneration: Long = 1L,
    val manualYieldActive: Boolean = false,
    val pauseReason: PauseReason = PauseReason.MODE_OFF,
    val systemAudio: SystemAudioSnapshot = SystemAudioSnapshot(
        ringerMode = RingerProfile.NORMAL,
        ringVolume = 5,
        dndActive = false,
        dndPolicyAccessGranted = false
    ),
    val stopInProgress: Boolean = false,
    val lastAction: String = "IDLE",
    val lastActionEpochMs: Long = 0L,
    val lastError: String? = null,
    val observationWouldMute: Boolean = false
) {
    val activeWatch: BoundWatchProfile?
        get() = config.findWatchByNode(activeWatchNodeId)

    val hfpAvailable: Boolean
        get() {
            val active = activeWatch
            return if (active != null) {
                active.hfpKey.isNotBlank() &&
                    connectedHfpKeys.any { it.equals(active.hfpKey, ignoreCase = true) }
            } else {
                config.boundWatches.any { watch ->
                    watch.hfpKey.isNotBlank() &&
                        connectedHfpKeys.any { it.equals(watch.hfpKey, ignoreCase = true) }
                }
            }
        }

    val otherHfpDevicesCount: Int
        get() {
            val activeKey = activeWatch?.hfpKey?.takeIf { it.isNotBlank() }
            val otherBoundConnected = if (activeKey != null) {
                connectedHfpKeys.count { !it.equals(activeKey, ignoreCase = true) }
            } else {
                0
            }
            return otherUntrustedHfpCount + otherBoundConnected
        }

    val isOwnedMuted: Boolean
        get() = ownership != null && ownership.phase == OwnershipPhase.CONFIRMED_MUTE
}

sealed interface EngineEvent {
    val nowElapsedMs: Long
    val nowEpochMs: Long

    data class StartupRecovery(
        override val nowElapsedMs: Long,
        override val nowEpochMs: Long,
        val systemAudio: SystemAudioSnapshot,
        val journal: OwnershipRecord?
    ) : EngineEvent

    data class ConfigChanged(
        override val nowElapsedMs: Long,
        override val nowEpochMs: Long,
        val config: AutomationConfig
    ) : EngineEvent

    data class HfpStateChanged(
        override val nowElapsedMs: Long,
        override val nowEpochMs: Long,
        val connectedHfpKeys: Set<String>,
        val otherUntrustedHfpCount: Int = 0
    ) : EngineEvent

    data class PermissionsChanged(
        override val nowElapsedMs: Long,
        override val nowEpochMs: Long,
        val permissionsReady: Boolean,
        val dndPolicyAccessGranted: Boolean
    ) : EngineEvent

    data class IncomingWearEvent(
        override val nowElapsedMs: Long,
        override val nowEpochMs: Long,
        val sourceNodeId: String,
        val message: WearEventMessage
    ) : EngineEvent

    data class IncomingChallengeResponse(
        override val nowElapsedMs: Long,
        override val nowEpochMs: Long,
        val sourceNodeId: String,
        val message: ChallengeResponseMessage
    ) : EngineEvent

    data class SystemRingerChanged(
        override val nowElapsedMs: Long,
        override val nowEpochMs: Long,
        val snapshot: SystemAudioSnapshot
    ) : EngineEvent

    data class TimerTick(override val nowElapsedMs: Long, override val nowEpochMs: Long) : EngineEvent

    data class WatchDisconnected(
        override val nowElapsedMs: Long,
        override val nowEpochMs: Long,
        val nodeId: String? = null
    ) : EngineEvent

    data class StopAndRestoreRequested(override val nowElapsedMs: Long, override val nowEpochMs: Long) : EngineEvent

    data class ResumeAfterManualYield(override val nowElapsedMs: Long, override val nowEpochMs: Long) : EngineEvent

    data class AudioOperationResult(
        override val nowElapsedMs: Long,
        override val nowEpochMs: Long,
        val generation: Long,
        val kind: AudioOpKind,
        val applied: Boolean,
        val postSnapshot: SystemAudioSnapshot,
        val errorCode: String? = null
    ) : EngineEvent
}

sealed interface EngineEffect {
    data class WriteJournal(val record: OwnershipRecord) : EngineEffect
    data object ClearJournal : EngineEffect
    data class ApplyRingerMute(val generation: Long) : EngineEffect
    data class RestoreRinger(
        val generation: Long,
        val targetProfile: RingerProfile,
        val targetRingVolume: Int?,
        val reason: String
    ) : EngineEffect

    data class SendChallengeRequest(val targetNodeId: String, val request: ChallengeRequestMessage) : EngineEffect

    data object StopForegroundService : EngineEffect
    data class LogEvent(
        val category: LogCategory,
        val event: String,
        val reason: String,
        val freshnessMs: Long? = null,
        val apiResult: String? = null
    ) : EngineEffect
}

data class EngineStepResult(val state: AutomationState, val effects: List<EngineEffect>)

/**
 * Pure, deterministic, serialized decision engine for WatchRinger phone automation.
 * Supports multiple trusted Wear OS watches (e.g. OnePlus Watch 4 + TicWatch Pro 5) without
 * letting untrusted devices or a second watch hijack active ownership.
 * All time comparisons use phone's monotonic [EngineEvent.nowElapsedMs].
 */
class PhoneAutomationEngine(
    initialState: AutomationState = AutomationState(),
    private val nonceProvider: () -> String = { "n-${System.nanoTime()}" }
) {
    private var currentState: AutomationState = initialState

    val state: AutomationState
        get() = currentState

    fun process(event: EngineEvent): EngineStepResult {
        val effects = mutableListOf<EngineEffect>()
        var s = currentState

        when (event) {
            is EngineEvent.StartupRecovery -> {
                s = s.copy(
                    systemAudio = event.systemAudio,
                    activeWatchNodeId = null,
                    activeSessionId = null,
                    lastSeq = -1L,
                    lastConfirmedWornElapsedMs = null,
                    freshnessStatus = FreshnessStatus.IDLE,
                    pendingChallengeNonce = null,
                    pendingChallengeExpiresAtElapsedMs = null
                )
                val decision = evaluateStartupRecovery(event.journal, event.systemAudio)
                when (decision) {
                    RecoveryDecision.NoAction -> Unit

                    is RecoveryDecision.ClearOnly -> {
                        effects += EngineEffect.ClearJournal
                        effects += EngineEffect.LogEvent(
                            LogCategory.CONTROLLER,
                            "STARTUP_RECOVERY_CLEAR",
                            decision.reason
                        )
                        s = s.copy(
                            ownership = null,
                            lastAction = decision.reason,
                            lastActionEpochMs = event.nowEpochMs
                        )
                    }

                    is RecoveryDecision.RestoreOriginal -> {
                        val gen = maxOf(s.nextGeneration, decision.record.operationGeneration + 1L)
                        val restoringRecord = decision.record.copy(
                            operationGeneration = gen,
                            phase = OwnershipPhase.PENDING_RESTORE,
                            updatedAtEpochMs = event.nowEpochMs
                        )
                        s = s.copy(
                            ownership = restoringRecord,
                            nextGeneration = gen + 1L,
                            inFlightOp = InFlightAudioOp(gen, AudioOpKind.RESTORE, event.systemAudio.dndActive),
                            lastAction = decision.reason,
                            lastActionEpochMs = event.nowEpochMs
                        )
                        effects += EngineEffect.WriteJournal(restoringRecord)
                        effects += EngineEffect.RestoreRinger(
                            generation = gen,
                            targetProfile = decision.record.originalProfile,
                            targetRingVolume = if (decision.restoreVolume) {
                                decision.record.originalRingVolume
                            } else {
                                null
                            },
                            reason = decision.reason
                        )
                        effects += EngineEffect.LogEvent(
                            LogCategory.CONTROLLER,
                            "STARTUP_RECOVERY_RESTORE",
                            decision.reason
                        )
                    }
                }
            }

            is EngineEvent.ConfigChanged -> {
                val activeRemoved = s.activeWatchNodeId != null &&
                    event.config.findWatchByNode(s.activeWatchNodeId) == null
                s = s.copy(
                    config = event.config,
                    stopInProgress = if (event.config.mode != OperationMode.OFF) false else s.stopInProgress
                )
                if (activeRemoved) {
                    s = s.copy(
                        activeWatchNodeId = null,
                        watchState = WearState.UNKNOWN,
                        activeSessionId = null,
                        lastSeq = -1L,
                        lastConfirmedWornElapsedMs = null,
                        freshnessStatus = FreshnessStatus.IDLE,
                        pendingChallengeNonce = null,
                        pendingChallengeExpiresAtElapsedMs = null,
                        manualYieldActive = false
                    )
                    effects += EngineEffect.LogEvent(
                        LogCategory.CONTROLLER,
                        "ACTIVE_WATCH_REMOVED",
                        "SESSION_RESET"
                    )
                }
                s = evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
            }

            is EngineEvent.HfpStateChanged -> {
                val normalized = event.connectedHfpKeys.map { it.uppercase() }.toSet()
                val prevHfp = s.hfpAvailable
                val prevOthers = s.otherHfpDevicesCount
                s = s.copy(
                    connectedHfpKeys = normalized,
                    otherUntrustedHfpCount = event.otherUntrustedHfpCount
                )
                if (prevHfp != s.hfpAvailable || prevOthers != s.otherHfpDevicesCount) {
                    effects += EngineEffect.LogEvent(
                        LogCategory.HFP,
                        if (s.hfpAvailable) "HFP_AVAILABLE" else "HFP_UNAVAILABLE",
                        "otherHfp=${s.otherHfpDevicesCount}"
                    )
                }
                s = evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
            }

            is EngineEvent.PermissionsChanged -> {
                s = s.copy(
                    config = s.config.copy(permissionsReady = event.permissionsReady),
                    systemAudio = s.systemAudio.copy(dndPolicyAccessGranted = event.dndPolicyAccessGranted)
                )
                if (!event.permissionsReady) {
                    effects += EngineEffect.LogEvent(
                        LogCategory.SYSTEM,
                        "PERMISSIONS_REVOKED",
                        "RESTORE_IF_OWNED"
                    )
                }
                s = evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
            }

            is EngineEvent.IncomingWearEvent -> {
                s = handleIncomingWearEvent(s, event, effects)
            }

            is EngineEvent.IncomingChallengeResponse -> {
                s = handleIncomingChallengeResponse(s, event, effects)
            }

            is EngineEvent.SystemRingerChanged -> {
                s = handleSystemRingerChanged(s, event, effects)
            }

            is EngineEvent.TimerTick -> {
                s = handleTimerTick(s, event, effects)
            }

            is EngineEvent.WatchDisconnected -> {
                if (event.nodeId == null || event.nodeId == s.activeWatchNodeId) {
                    s = s.copy(
                        activeWatchNodeId = null,
                        watchState = WearState.UNKNOWN,
                        lastConfirmedWornElapsedMs = null,
                        freshnessStatus = FreshnessStatus.IDLE,
                        pendingChallengeNonce = null,
                        pendingChallengeExpiresAtElapsedMs = null
                    )
                    effects += EngineEffect.LogEvent(
                        LogCategory.PROTOCOL,
                        "WATCH_DISCONNECTED",
                        "REQUIRES_NEW_CHALLENGE"
                    )
                    s = evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
                }
            }

            is EngineEvent.StopAndRestoreRequested -> {
                s = s.copy(
                    stopInProgress = true,
                    config = s.config.copy(mode = OperationMode.OFF),
                    pendingChallengeNonce = null,
                    pendingChallengeExpiresAtElapsedMs = null,
                    observationWouldMute = false,
                    pauseReason = PauseReason.STOPPING
                )
                effects += EngineEffect.LogEvent(
                    LogCategory.CONTROLLER,
                    "STOP_AND_RESTORE_REQUESTED",
                    "BLOCK_NEW_MUTES"
                )
                if (s.ownership != null) {
                    s = triggerRestoreIfOwned(s, "STOP_AND_RESTORE", event.nowEpochMs, effects)
                } else if (s.inFlightOp == null) {
                    effects += EngineEffect.ClearJournal
                    effects += EngineEffect.StopForegroundService
                    s = s.copy(
                        stopInProgress = false,
                        pauseReason = PauseReason.MODE_OFF,
                        lastAction = "STOPPED_CLEAN",
                        lastActionEpochMs = event.nowEpochMs
                    )
                }
            }

            is EngineEvent.ResumeAfterManualYield -> {
                if (s.manualYieldActive) {
                    s = s.copy(manualYieldActive = false)
                    effects += EngineEffect.LogEvent(
                        LogCategory.CONTROLLER,
                        "MANUAL_YIELD_RESUMED",
                        "USER_EXPLICIT_RESUME"
                    )
                    s = evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
                }
            }

            is EngineEvent.AudioOperationResult -> {
                s = handleAudioOperationResult(s, event, effects)
            }
        }

        currentState = s
        return EngineStepResult(s, effects)
    }

    private fun handleIncomingWearEvent(
        state: AutomationState,
        event: EngineEvent.IncomingWearEvent,
        effects: MutableList<EngineEffect>
    ): AutomationState {
        var s = state
        val senderWatch = s.config.findWatchByNode(event.sourceNodeId)
        if (senderWatch == null) {
            effects += EngineEffect.LogEvent(
                LogCategory.PROTOCOL,
                "WEAR_EVENT_REJECTED",
                "NODE_MISMATCH"
            )
            return s
        }

        val msg = event.message
        val effectiveState = if (msg.sensorAvailable) msg.state else WearState.UNKNOWN
        val isFromActive = s.activeWatchNodeId == event.sourceNodeId

        // If another bound watch is currently active & worn/owned, prevent hijack
        if (s.activeWatchNodeId != null && !isFromActive) {
            val activeStillHolding = s.ownership != null ||
                (s.watchState == WearState.WORN && s.lastConfirmedWornElapsedMs != null)
            if (activeStillHolding || effectiveState != WearState.WORN) {
                effects += EngineEffect.LogEvent(
                    LogCategory.PROTOCOL,
                    "WEAR_EVENT_IGNORED",
                    "ANOTHER_WATCH_ACTIVE"
                )
                return s
            }
            // Previous watch was idle/off-wrist/expired -> switch active watch cleanly
            s = s.copy(
                activeWatchNodeId = event.sourceNodeId,
                activeSessionId = null,
                lastSeq = -1L,
                lastConfirmedWornElapsedMs = null,
                pendingChallengeNonce = null,
                pendingChallengeExpiresAtElapsedMs = null,
                manualYieldActive = false
            )
        }

        val isSameSession = s.activeWatchNodeId == event.sourceNodeId && s.activeSessionId == msg.sessionId
        if (isSameSession && msg.seq <= s.lastSeq) {
            effects += EngineEffect.LogEvent(
                LogCategory.PROTOCOL,
                "WEAR_EVENT_DUPLICATE_IGNORED",
                "seq=${msg.seq}"
            )
            return s
        }

        when (effectiveState) {
            WearState.OFF_WRIST -> {
                s = s.copy(
                    activeWatchNodeId = null,
                    watchState = WearState.OFF_WRIST,
                    watchSensorAvailable = msg.sensorAvailable,
                    activeSessionId = msg.sessionId,
                    lastSeq = msg.seq,
                    lastConfirmedWornElapsedMs = null,
                    freshnessStatus = FreshnessStatus.IDLE,
                    pendingChallengeNonce = null,
                    pendingChallengeExpiresAtElapsedMs = null,
                    manualYieldActive = false
                )
                effects += EngineEffect.LogEvent(
                    LogCategory.SENSOR,
                    "OFF_WRIST_RECEIVED",
                    "seq=${msg.seq}"
                )
                return evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
            }

            WearState.UNKNOWN -> {
                s = s.copy(
                    activeWatchNodeId = null,
                    watchState = WearState.UNKNOWN,
                    watchSensorAvailable = msg.sensorAvailable,
                    activeSessionId = msg.sessionId,
                    lastSeq = msg.seq,
                    lastConfirmedWornElapsedMs = null,
                    freshnessStatus = FreshnessStatus.IDLE,
                    pendingChallengeNonce = null,
                    pendingChallengeExpiresAtElapsedMs = null
                )
                effects += EngineEffect.LogEvent(
                    LogCategory.SENSOR,
                    "UNKNOWN_RECEIVED",
                    "sensorAvailable=${msg.sensorAvailable}"
                )
                return evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
            }

            WearState.WORN -> {
                if (s.stopInProgress || s.config.mode == OperationMode.OFF) {
                    effects += EngineEffect.LogEvent(
                        LogCategory.SENSOR,
                        "WORN_IGNORED",
                        if (s.stopInProgress) "STOP_IN_PROGRESS" else "MODE_OFF"
                    )
                    return s
                }
                val sessionChanged = !isSameSession
                s = s.copy(
                    activeWatchNodeId = event.sourceNodeId,
                    watchState = WearState.WORN,
                    watchSensorAvailable = true,
                    activeSessionId = msg.sessionId,
                    lastSeq = msg.seq,
                    lastConfirmedWornElapsedMs = if (sessionChanged) null else s.lastConfirmedWornElapsedMs
                )
                effects += EngineEffect.LogEvent(
                    LogCategory.SENSOR,
                    "WORN_RECEIVED",
                    if (sessionChanged) "NEW_SESSION_REQUIRES_CHALLENGE" else "seq=${msg.seq}"
                )
                if (s.lastConfirmedWornElapsedMs == null && s.pendingChallengeNonce == null) {
                    s = dispatchChallenge(s, event.sourceNodeId, event.nowElapsedMs, effects)
                }
                return evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
            }
        }
    }

    private fun handleIncomingChallengeResponse(
        state: AutomationState,
        event: EngineEvent.IncomingChallengeResponse,
        effects: MutableList<EngineEffect>
    ): AutomationState {
        var s = state
        val activeId = s.activeWatchNodeId
        if (activeId == null ||
            event.sourceNodeId != activeId ||
            s.config.findWatchByNode(event.sourceNodeId) == null
        ) {
            effects += EngineEffect.LogEvent(
                LogCategory.PROTOCOL,
                "CHALLENGE_RESP_REJECTED",
                "NODE_MISMATCH"
            )
            return s
        }

        val expectedNonce = s.pendingChallengeNonce
        val expiresAt = s.pendingChallengeExpiresAtElapsedMs
        val msg = event.message

        if (expectedNonce == null || msg.nonce != expectedNonce) {
            effects += EngineEffect.LogEvent(
                LogCategory.PROTOCOL,
                "CHALLENGE_RESP_REJECTED",
                "STALE_OR_WRONG_NONCE"
            )
            return s
        }

        if (expiresAt != null && event.nowElapsedMs > expiresAt) {
            s = s.copy(
                pendingChallengeNonce = null,
                pendingChallengeExpiresAtElapsedMs = null
            )
            effects += EngineEffect.LogEvent(
                LogCategory.PROTOCOL,
                "CHALLENGE_RESP_REJECTED",
                "CHALLENGE_EXPIRED"
            )
            return evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
        }

        if (s.stopInProgress || s.config.mode == OperationMode.OFF) {
            s = s.copy(
                pendingChallengeNonce = null,
                pendingChallengeExpiresAtElapsedMs = null
            )
            effects += EngineEffect.LogEvent(
                LogCategory.PROTOCOL,
                "CHALLENGE_RESP_IGNORED",
                if (s.stopInProgress) "STOP_IN_PROGRESS" else "MODE_OFF"
            )
            return s
        }

        val isSameSession = s.activeSessionId == msg.sessionId
        if (isSameSession && msg.seq < s.lastSeq) {
            effects += EngineEffect.LogEvent(
                LogCategory.PROTOCOL,
                "CHALLENGE_RESP_REJECTED",
                "OLD_SEQ"
            )
            return s
        }

        val effectiveState = if (msg.sensorAvailable) msg.state else WearState.UNKNOWN
        val rttMs = s.lastChallengeSentElapsedMs?.let { (event.nowElapsedMs - it).coerceAtLeast(0L) }

        s = s.copy(
            pendingChallengeNonce = null,
            pendingChallengeExpiresAtElapsedMs = null,
            activeSessionId = msg.sessionId,
            lastSeq = msg.seq,
            watchState = effectiveState,
            watchSensorAvailable = msg.sensorAvailable
        )

        if (effectiveState == WearState.WORN) {
            s = s.copy(
                lastConfirmedWornElapsedMs = event.nowElapsedMs,
                freshnessStatus = FreshnessStatus.FRESH
            )
            effects += EngineEffect.LogEvent(
                LogCategory.PROTOCOL,
                "WORN_FRESH_CONFIRMED",
                "seq=${msg.seq}",
                freshnessMs = rttMs
            )
        } else {
            s = s.copy(
                activeWatchNodeId = null,
                lastConfirmedWornElapsedMs = null,
                freshnessStatus = FreshnessStatus.IDLE,
                manualYieldActive = if (effectiveState == WearState.OFF_WRIST) false else s.manualYieldActive
            )
            effects += EngineEffect.LogEvent(
                LogCategory.PROTOCOL,
                "CHALLENGE_NON_WORN",
                "state=${effectiveState.name}",
                freshnessMs = rttMs
            )
        }

        return evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
    }

    private fun handleSystemRingerChanged(
        state: AutomationState,
        event: EngineEvent.SystemRingerChanged,
        effects: MutableList<EngineEffect>
    ): AutomationState {
        var s = state.copy(systemAudio = event.snapshot)

        if (s.inFlightOp != null) {
            return s
        }

        val own = s.ownership
        if (own != null && own.phase == OwnershipPhase.CONFIRMED_MUTE) {
            val externalRingerChange = event.snapshot.ringerMode != own.expectedProfile
            val externalDndEnabled = event.snapshot.dndActive
            if (externalRingerChange || externalDndEnabled) {
                s = s.copy(
                    ownership = null,
                    manualYieldActive = true,
                    pauseReason = PauseReason.MANUAL_USER_YIELD,
                    lastAction = "YIELDED_TO_USER",
                    lastActionEpochMs = event.nowEpochMs
                )
                effects += EngineEffect.ClearJournal
                effects += EngineEffect.LogEvent(
                    LogCategory.AUDIO,
                    "MANUAL_USER_YIELD",
                    if (externalDndEnabled) {
                        "EXTERNAL_DND_ACTIVE"
                    } else {
                        "EXTERNAL_RINGER_${event.snapshot.ringerMode.name}"
                    }
                )
                return s
            }
        }

        return evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
    }

    private fun handleTimerTick(
        state: AutomationState,
        event: EngineEvent.TimerTick,
        effects: MutableList<EngineEffect>
    ): AutomationState {
        var s = state
        val pendingExpires = s.pendingChallengeExpiresAtElapsedMs
        if (s.pendingChallengeNonce != null && pendingExpires != null && event.nowElapsedMs >= pendingExpires) {
            s = s.copy(
                pendingChallengeNonce = null,
                pendingChallengeExpiresAtElapsedMs = null
            )
            effects += EngineEffect.LogEvent(
                LogCategory.PROTOCOL,
                "CHALLENGE_TIMEOUT",
                "NO_RESPONSE_IN_WINDOW"
            )
        }

        val lastConfirmed = s.lastConfirmedWornElapsedMs
        if (lastConfirmed != null) {
            val ageMs = event.nowElapsedMs - lastConfirmed
            if (ageMs >= s.config.freshnessTimeoutMs) {
                s = s.copy(
                    lastConfirmedWornElapsedMs = null,
                    freshnessStatus = FreshnessStatus.EXPIRED
                )
                effects += EngineEffect.LogEvent(
                    LogCategory.PROTOCOL,
                    "FRESHNESS_EXPIRED",
                    "RESTORE_ON_TIMEOUT",
                    freshnessMs = ageMs
                )
            }
        }

        val targetNode = s.activeWatchNodeId
        val shouldPoll = s.config.mode != OperationMode.OFF &&
            !s.stopInProgress &&
            targetNode != null &&
            s.hfpAvailable &&
            (s.ownership != null || s.watchState == WearState.WORN || s.observationWouldMute)

        if (shouldPoll && s.pendingChallengeNonce == null) {
            val lastSent = s.lastChallengeSentElapsedMs
            if (lastSent == null || event.nowElapsedMs - lastSent >= s.config.refreshIntervalMs) {
                s = dispatchChallenge(s, targetNode, event.nowElapsedMs, effects)
            }
        }

        return evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
    }

    private fun handleAudioOperationResult(
        state: AutomationState,
        event: EngineEvent.AudioOperationResult,
        effects: MutableList<EngineEffect>
    ): AutomationState {
        var s = state.copy(systemAudio = event.postSnapshot)
        val inFlight = s.inFlightOp
        if (inFlight == null || inFlight.generation != event.generation) {
            return s
        }
        s = s.copy(inFlightOp = null)

        when (event.kind) {
            AudioOpKind.APPLY_MUTE -> {
                val unexpectedDnd = !inFlight.dndWasActiveBefore && event.postSnapshot.dndActive
                val own = s.ownership
                if (unexpectedDnd) {
                    effects += EngineEffect.LogEvent(
                        LogCategory.AUDIO,
                        "UNEXPECTED_DND_SIDE_EFFECT",
                        "ABORT_MUTE_AND_RESTORE",
                        apiResult = event.errorCode ?: "DND_CHANGED"
                    )
                    s = s.copy(
                        pauseReason = PauseReason.UNEXPECTED_DND_SIDE_EFFECT,
                        lastError = "Переключение режима затронуло DND — приглушение остановлено",
                        lastAction = "ABORT_UNEXPECTED_DND",
                        lastActionEpochMs = event.nowEpochMs
                    )
                    if (own != null) {
                        return triggerRestoreIfOwned(s, "ABORT_UNEXPECTED_DND", event.nowEpochMs, effects)
                    }
                    effects += EngineEffect.ClearJournal
                    return s
                }

                if (event.applied && event.postSnapshot.ringerMode == RingerProfile.SILENT && own != null) {
                    val confirmed = own.copy(
                        phase = OwnershipPhase.CONFIRMED_MUTE,
                        updatedAtEpochMs = event.nowEpochMs
                    )
                    s = s.copy(
                        ownership = confirmed,
                        pauseReason = PauseReason.NONE,
                        lastError = null,
                        lastAction = "MUTED_SILENT_CONFIRMED",
                        lastActionEpochMs = event.nowEpochMs
                    )
                    effects += EngineEffect.WriteJournal(confirmed)
                    effects += EngineEffect.LogEvent(
                        LogCategory.AUDIO,
                        "MUTE_CONFIRMED",
                        "RINGER_MODE_SILENT",
                        apiResult = "OK"
                    )
                    if (s.stopInProgress) {
                        return triggerRestoreIfOwned(s, "STOP_DURING_MUTE", event.nowEpochMs, effects)
                    }
                    return evaluatePolicy(s, event.nowElapsedMs, event.nowEpochMs, effects)
                } else {
                    s = s.copy(
                        ownership = null,
                        pauseReason = PauseReason.AUDIO_API_ERROR,
                        lastError = event.errorCode ?: "Не удалось применить режим Без звука",
                        lastAction = "MUTE_FAILED",
                        lastActionEpochMs = event.nowEpochMs
                    )
                    effects += EngineEffect.ClearJournal
                    effects += EngineEffect.LogEvent(
                        LogCategory.AUDIO,
                        "MUTE_FAILED",
                        event.errorCode ?: "READBACK_MISMATCH",
                        apiResult = "ERROR"
                    )
                    if (s.stopInProgress) {
                        effects += EngineEffect.StopForegroundService
                        s = s.copy(stopInProgress = false, pauseReason = PauseReason.MODE_OFF)
                    }
                    return s
                }
            }

            AudioOpKind.RESTORE -> {
                s = s.copy(
                    ownership = null,
                    lastAction = if (event.applied) "RESTORED_ORIGINAL" else "RESTORE_FAILED",
                    lastActionEpochMs = event.nowEpochMs,
                    lastError = if (event.applied) null else (event.errorCode ?: "Не удалось вернуть звук")
                )
                effects += EngineEffect.ClearJournal
                effects += EngineEffect.LogEvent(
                    LogCategory.AUDIO,
                    if (event.applied) "RESTORE_CONFIRMED" else "RESTORE_FAILED",
                    "ringer=${event.postSnapshot.ringerMode.name}",
                    apiResult = if (event.applied) "OK" else (event.errorCode ?: "ERROR")
                )
                if (s.stopInProgress) {
                    effects += EngineEffect.StopForegroundService
                    s = s.copy(
                        stopInProgress = false,
                        pauseReason = PauseReason.MODE_OFF
                    )
                }
                return s
            }
        }
    }

    private fun evaluatePolicy(
        state: AutomationState,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        effects: MutableList<EngineEffect>
    ): AutomationState {
        var s = state
        if (s.inFlightOp != null) {
            return s
        }

        val blocker = computeBlocker(s, nowElapsedMs)
        val isObservation = s.config.mode == OperationMode.OBSERVATION
        val isActive = s.config.mode == OperationMode.ACTIVE

        if (s.stopInProgress || !isActive) {
            if (s.ownership != null) {
                return triggerRestoreIfOwned(s, blocker.name, nowEpochMs, effects)
            }
            if (isObservation) {
                val obsBlocker = computeObservationBlocker(s, nowElapsedMs)
                val wouldMute = obsBlocker == PauseReason.NONE
                if (wouldMute != s.observationWouldMute) {
                    effects += EngineEffect.LogEvent(
                        LogCategory.CONTROLLER,
                        if (wouldMute) "OBSERVATION_WOULD_MUTE" else "OBSERVATION_WOULD_RESTORE",
                        if (wouldMute) "ELIGIBLE_IN_OBSERVATION" else obsBlocker.name
                    )
                }
                return s.copy(
                    observationWouldMute = wouldMute,
                    pauseReason = if (wouldMute) PauseReason.OBSERVATION_ONLY else obsBlocker,
                    lastAction = if (wouldMute) "OBS_WOULD_MUTE" else "OBS_IDLE",
                    lastActionEpochMs = if (wouldMute != s.observationWouldMute) nowEpochMs else s.lastActionEpochMs
                )
            }
            return s.copy(
                observationWouldMute = false,
                pauseReason = blocker
            )
        }

        // ACTIVE mode
        if (blocker != PauseReason.NONE) {
            if (s.ownership != null) {
                return triggerRestoreIfOwned(s, blocker.name, nowEpochMs, effects)
            }
            return s.copy(
                observationWouldMute = false,
                pauseReason = blocker
            )
        }

        if (s.ownership != null) {
            return s.copy(pauseReason = PauseReason.NONE)
        }

        if (s.systemAudio.dndActive) {
            return s.copy(pauseReason = PauseReason.USER_DND_ACTIVE)
        }
        if (s.systemAudio.ringerMode != RingerProfile.NORMAL) {
            return s.copy(pauseReason = PauseReason.ALREADY_SILENT_OR_VIBRATE)
        }

        val gen = s.nextGeneration
        val record = OwnershipRecord(
            operationGeneration = gen,
            originalProfile = s.systemAudio.ringerMode,
            originalRingVolume = s.systemAudio.ringVolume,
            expectedProfile = RingerProfile.SILENT,
            phase = OwnershipPhase.PENDING_MUTE,
            sessionId = s.activeSessionId ?: "",
            updatedAtEpochMs = nowEpochMs
        )
        s = s.copy(
            ownership = record,
            nextGeneration = gen + 1L,
            inFlightOp = InFlightAudioOp(gen, AudioOpKind.APPLY_MUTE, s.systemAudio.dndActive),
            pauseReason = PauseReason.NONE,
            lastAction = "APPLYING_SILENT",
            lastActionEpochMs = nowEpochMs
        )
        effects += EngineEffect.WriteJournal(record)
        effects += EngineEffect.ApplyRingerMute(gen)
        effects += EngineEffect.LogEvent(
            LogCategory.AUDIO,
            "APPLY_MUTE_STARTED",
            "gen=$gen"
        )
        return s
    }

    private fun triggerRestoreIfOwned(
        state: AutomationState,
        reason: String,
        nowEpochMs: Long,
        effects: MutableList<EngineEffect>
    ): AutomationState {
        val own = state.ownership ?: return state
        if (state.inFlightOp != null) return state

        val gen = state.nextGeneration
        val pendingRestore = own.copy(
            operationGeneration = gen,
            phase = OwnershipPhase.PENDING_RESTORE,
            updatedAtEpochMs = nowEpochMs
        )
        val shouldRestoreVolume = state.systemAudio.ringVolume == 0 && own.originalRingVolume > 0
        effects += EngineEffect.WriteJournal(pendingRestore)
        effects += EngineEffect.RestoreRinger(
            generation = gen,
            targetProfile = own.originalProfile,
            targetRingVolume = if (shouldRestoreVolume) own.originalRingVolume else null,
            reason = reason
        )
        effects += EngineEffect.LogEvent(
            LogCategory.AUDIO,
            "RESTORE_STARTED",
            reason
        )
        return state.copy(
            ownership = pendingRestore,
            nextGeneration = gen + 1L,
            inFlightOp = InFlightAudioOp(gen, AudioOpKind.RESTORE, state.systemAudio.dndActive),
            lastAction = "RESTORING_$reason",
            lastActionEpochMs = nowEpochMs
        )
    }

    private fun dispatchChallenge(
        state: AutomationState,
        targetNode: String,
        nowElapsedMs: Long,
        effects: MutableList<EngineEffect>
    ): AutomationState {
        val nonce = nonceProvider()
        val req = ChallengeRequestMessage(
            nonce = nonce,
            expectedSessionId = state.activeSessionId
        )
        effects += EngineEffect.SendChallengeRequest(targetNode, req)
        return state.copy(
            pendingChallengeNonce = nonce,
            pendingChallengeExpiresAtElapsedMs = nowElapsedMs + state.config.challengeTimeoutMs,
            lastChallengeSentElapsedMs = nowElapsedMs,
            freshnessStatus = when (state.freshnessStatus) {
                FreshnessStatus.FRESH,
                FreshnessStatus.EXPIRED -> state.freshnessStatus

                else -> FreshnessStatus.AWAITING_CHALLENGE
            }
        )
    }

    private fun computeBlocker(state: AutomationState, nowElapsedMs: Long): PauseReason {
        if (state.stopInProgress) return PauseReason.STOPPING
        if (state.config.mode == OperationMode.OFF) return PauseReason.MODE_OFF
        if (state.config.mode == OperationMode.OBSERVATION) return PauseReason.OBSERVATION_ONLY
        if (!state.config.permissionsReady) return PauseReason.MISSING_PERMISSIONS
        if (state.config.boundWatches.none { it.hfpKey.isNotBlank() }) {
            return PauseReason.WATCH_NOT_BOUND
        }
        val active = state.activeWatch
        if (active != null && active.hfpKey.isBlank()) {
            return PauseReason.WATCH_NOT_BOUND
        }
        if (active?.isOnePlusOHealth == true && !state.config.ohealthConfirmed) {
            return PauseReason.OHEALTH_UNCONFIRMED
        }
        if (!state.config.testCallConfirmed) return PauseReason.TEST_CALL_UNCONFIRMED
        return computeCommonRuntimeBlocker(state, nowElapsedMs)
    }

    private fun computeObservationBlocker(state: AutomationState, nowElapsedMs: Long): PauseReason {
        if (state.stopInProgress) return PauseReason.STOPPING
        if (!state.config.permissionsReady) return PauseReason.MISSING_PERMISSIONS
        if (state.config.boundWatches.isEmpty()) return PauseReason.WATCH_NOT_BOUND
        return computeCommonRuntimeBlocker(state, nowElapsedMs)
    }

    private fun computeCommonRuntimeBlocker(state: AutomationState, nowElapsedMs: Long): PauseReason {
        if (!state.hfpAvailable) return PauseReason.HFP_UNAVAILABLE
        if (state.config.pauseOnMultiHfp && state.otherHfpDevicesCount > 0) {
            return PauseReason.MULTI_HFP_CONFLICT
        }
        if (state.manualYieldActive) return PauseReason.MANUAL_USER_YIELD
        if (state.watchState == WearState.OFF_WRIST) return PauseReason.WATCH_OFF_WRIST
        if (state.watchState != WearState.WORN) return PauseReason.WATCH_UNKNOWN
        val lastConfirmed = state.lastConfirmedWornElapsedMs ?: return PauseReason.FRESHNESS_EXPIRED
        if (nowElapsedMs - lastConfirmed >= state.config.freshnessTimeoutMs) {
            return PauseReason.FRESHNESS_EXPIRED
        }
        return PauseReason.NONE
    }
}
