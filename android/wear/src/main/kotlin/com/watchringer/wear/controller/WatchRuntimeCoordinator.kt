package com.watchringer.wear.controller

import android.content.Context
import com.watchringer.core.ChallengeRequestMessage
import com.watchringer.core.ChallengeResponseMessage
import com.watchringer.core.PairConfirmAckMessage
import com.watchringer.core.PairConfirmRequestMessage
import com.watchringer.core.ProtocolMessage
import com.watchringer.core.WatchSensorEmission
import com.watchringer.core.WatchSensorSnapshot
import com.watchringer.core.WearEventMessage
import com.watchringer.core.WearState
import com.watchringer.wear.sensor.OffBodySensorMonitor
import com.watchringer.wear.service.WatchSensorService
import com.watchringer.wear.wear.ConnectedPhoneNode
import com.watchringer.wear.wear.WearPhoneMessenger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PendingWatchPairConfirm(val sourceNodeId: String, val code: String, val nonce: String)

data class WatchUiState(
    val monitoringEnabled: Boolean = false,
    val foregroundRunning: Boolean = false,
    val sensorPresent: Boolean = false,
    val sensorState: WearState = WearState.UNKNOWN,
    val sessionId: String = "",
    val seq: Long = 0L,
    val startupTimedOut: Boolean = false,
    val sensorReason: String = "IDLE",
    val phoneNode: ConnectedPhoneNode? = null,
    val pendingPair: PendingWatchPairConfirm? = null,
    val lastChallengeNote: String = "Нет запросов",
    val lastSendStatus: String? = null
)

/**
 * Process-wide Wear OS coordinator. Never vibrates or handles calls — Wear OS handles incoming calls natively.
 */
class WatchRuntimeCoordinator(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val messenger = WearPhoneMessenger(context)

    private val sensorMonitor = OffBodySensorMonitor(
        context = context,
        scope = scope,
        onEmission = ::onSensorEmission,
        onSnapshotChanged = ::onSensorSnapshot
    )

    private val _uiState = MutableStateFlow(
        WatchUiState(sensorPresent = sensorMonitor.isSensorPresent)
    )
    val uiState: StateFlow<WatchUiState> = _uiState.asStateFlow()

    fun initialize() {
        refreshPhoneNode()
    }

    fun setMonitoringEnabled(enabled: Boolean) {
        if (enabled) {
            sensorMonitor.start()
            WatchSensorService.start(context)
            _uiState.value = _uiState.value.copy(monitoringEnabled = true)
            refreshPhoneNode()
        } else {
            stopMonitoring()
        }
    }

    fun stopMonitoring() {
        sensorMonitor.stop()
        WatchSensorService.stop(context)
        _uiState.value = _uiState.value.copy(
            monitoringEnabled = false,
            foregroundRunning = false
        )
    }

    fun refreshPhoneNode() {
        scope.launch {
            messenger.findControllerPhone().onSuccess { node ->
                _uiState.value = _uiState.value.copy(phoneNode = node)
            }
        }
    }

    fun pushCurrentStateNow() {
        scope.launch {
            val snap = sensorMonitor.currentSnapshot()
            val phone = _uiState.value.phoneNode ?: messenger.findControllerPhone().getOrNull()
            if (phone == null) {
                _uiState.value = _uiState.value.copy(lastSendStatus = "Телефон не найден")
                return@launch
            }
            val sid = snap.sessionId.ifBlank { "idle" }
            val msg = WearEventMessage(
                sessionId = sid,
                seq = snap.seq,
                state = snap.state,
                sensorAvailable = snap.sensorAvailable
            )
            val res = messenger.sendMessage(phone.id, msg)
            _uiState.value = _uiState.value.copy(
                phoneNode = phone,
                lastSendStatus = if (res.isSuccess) "Отправлено (${snap.state.name})" else "Ошибка отправки"
            )
        }
    }

    fun respondToPairRequest(accepted: Boolean) {
        val pending = _uiState.value.pendingPair ?: return
        _uiState.value = _uiState.value.copy(pendingPair = null)
        scope.launch {
            val snap = sensorMonitor.currentSnapshot()
            val sid = snap.sessionId.ifBlank { "pair-init" }
            val ack = PairConfirmAckMessage(
                code = pending.code,
                challengeNonce = pending.nonce,
                accepted = accepted,
                sessionId = sid
            )
            val res = messenger.sendMessage(pending.sourceNodeId, ack)
            _uiState.value = _uiState.value.copy(
                lastSendStatus = when {
                    !res.isSuccess -> "Ошибка ответа привязки"
                    accepted -> "Привязка подтверждена"
                    else -> "Привязка отклонена"
                }
            )
        }
    }

    fun onIncomingPhoneMessage(sourceNodeId: String, message: ProtocolMessage) {
        when (message) {
            is ChallengeRequestMessage -> {
                scope.launch {
                    val snap = sensorMonitor.currentSnapshot()
                    val response = ChallengeResponseMessage(
                        nonce = message.nonce,
                        sessionId = snap.sessionId.ifBlank { "inactive" },
                        seq = snap.seq,
                        state = if (sensorMonitor.isActive) snap.state else WearState.UNKNOWN,
                        sensorAvailable = snap.sensorAvailable && sensorMonitor.isActive
                    )
                    val res = messenger.sendMessage(sourceNodeId, response)
                    _uiState.value = _uiState.value.copy(
                        lastChallengeNote = if (res.isSuccess) {
                            "Ответ: ${response.state.name} (#${response.seq})"
                        } else {
                            "Ошибка ответа challenge"
                        }
                    )
                }
            }

            is PairConfirmRequestMessage -> {
                _uiState.value = _uiState.value.copy(
                    pendingPair = PendingWatchPairConfirm(
                        sourceNodeId = sourceNodeId,
                        code = message.code,
                        nonce = message.challengeNonce
                    )
                )
            }

            else -> Unit
        }
    }

    fun onForegroundServiceRunning(running: Boolean) {
        _uiState.value = _uiState.value.copy(foregroundRunning = running)
    }

    fun onForegroundStartRejected() {
        _uiState.value = _uiState.value.copy(
            foregroundRunning = false,
            lastSendStatus = "Фоновый сервис ограничен ОС"
        )
    }

    private fun onSensorEmission(emission: WatchSensorEmission) {
        scope.launch {
            val phone = _uiState.value.phoneNode ?: messenger.findControllerPhone().getOrNull() ?: return@launch
            val msg = WearEventMessage(
                sessionId = emission.sessionId,
                seq = emission.seq,
                state = emission.state,
                sensorAvailable = emission.sensorAvailable
            )
            val res = messenger.sendMessage(phone.id, msg)
            _uiState.value = _uiState.value.copy(
                phoneNode = phone,
                lastSendStatus = if (res.isSuccess) {
                    "Отправлено ${emission.state.name} (#${emission.seq})"
                } else {
                    "Нет доставки на телефон"
                }
            )
        }
    }

    private fun onSensorSnapshot(snap: WatchSensorSnapshot) {
        _uiState.value = _uiState.value.copy(
            sensorPresent = sensorMonitor.isSensorPresent,
            sensorState = snap.state,
            sessionId = snap.sessionId,
            seq = snap.seq,
            startupTimedOut = snap.startupTimedOut,
            sensorReason = snap.reason
        )
    }
}
