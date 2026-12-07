package com.watchringer.core

data class WatchSensorEmission(
    val sessionId: String,
    val seq: Long,
    val state: WearState,
    val sensorAvailable: Boolean,
    val reason: String
)

data class WatchSensorSnapshot(
    val sessionId: String,
    val seq: Long,
    val state: WearState,
    val sensorAvailable: Boolean,
    val startupTimedOut: Boolean,
    val pendingWornDeadlineMs: Long?,
    val reason: String
)

/**
 * Pure event-driven state machine for Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT (34).
 *
 * - OFF_WRIST (0.0f) is emitted immediately and cancels any pending WORN stabilization.
 * - WORN (1.0f) is stabilized for [wornStabilizationMs] (default 1000 ms) to filter brief 0->1->0 jitter.
 * - Any unexpected value, unavailable sensor, or stopped monitoring transitions immediately to UNKNOWN.
 * - If no valid sensor reading arrives within [startupTimeoutMs] (default 5000 ms), reports startup timeout
 *   while keeping state UNKNOWN.
 */
class WatchSensorFilter(
    private val wornStabilizationMs: Long = ProtocolConstants.DEFAULT_WORN_STABILIZATION_MS,
    private val startupTimeoutMs: Long = ProtocolConstants.DEFAULT_SENSOR_STARTUP_TIMEOUT_MS
) {
    private var sessionId: String = ""
    private var seq: Long = 0L
    private var currentState: WearState = WearState.UNKNOWN
    private var sensorAvailable: Boolean = false
    private var receivedFirstValidEvent: Boolean = false
    private var startupDeadlineMs: Long? = null
    private var startupTimedOut: Boolean = false
    private var pendingWornDeadlineMs: Long? = null
    private var lastReason: String = "IDLE"

    fun startSession(newSessionId: String, nowElapsedMs: Long, sensorPresent: Boolean): WatchSensorEmission? {
        sessionId = newSessionId
        seq = 0L
        currentState = WearState.UNKNOWN
        sensorAvailable = sensorPresent
        receivedFirstValidEvent = false
        pendingWornDeadlineMs = null
        startupTimedOut = false
        if (!sensorPresent) {
            startupDeadlineMs = null
            lastReason = "SENSOR_UNAVAILABLE"
            return nextEmission("SENSOR_UNAVAILABLE")
        }
        startupDeadlineMs = nowElapsedMs + startupTimeoutMs
        lastReason = "AWAITING_FIRST_SENSOR_EVENT"
        return null
    }

    fun onRawSensorValue(value: Float, nowElapsedMs: Long): WatchSensorEmission? {
        if (!sensorAvailable || sessionId.isEmpty()) return null
        return when {
            value == 0.0f -> {
                receivedFirstValidEvent = true
                startupDeadlineMs = null
                startupTimedOut = false
                pendingWornDeadlineMs = null
                emitIfChanged(WearState.OFF_WRIST, "SENSOR_OFF_WRIST")
            }

            value == 1.0f -> {
                receivedFirstValidEvent = true
                startupDeadlineMs = null
                startupTimedOut = false
                if (currentState == WearState.WORN) {
                    pendingWornDeadlineMs = null
                    null
                } else {
                    if (pendingWornDeadlineMs == null) {
                        pendingWornDeadlineMs = nowElapsedMs + wornStabilizationMs
                        lastReason = "WORN_STABILIZING"
                    }
                    if (wornStabilizationMs <= 0L) {
                        pendingWornDeadlineMs = null
                        emitIfChanged(WearState.WORN, "SENSOR_WORN_CONFIRMED")
                    } else {
                        null
                    }
                }
            }

            else -> {
                pendingWornDeadlineMs = null
                emitIfChanged(WearState.UNKNOWN, "UNEXPECTED_SENSOR_VALUE")
            }
        }
    }

    fun onTick(nowElapsedMs: Long): WatchSensorEmission? {
        if (sessionId.isEmpty()) return null

        val wornDeadline = pendingWornDeadlineMs
        if (wornDeadline != null && nowElapsedMs >= wornDeadline) {
            pendingWornDeadlineMs = null
            return emitIfChanged(WearState.WORN, "SENSOR_WORN_STABILIZED")
        }

        val startDeadline = startupDeadlineMs
        if (startDeadline != null && !receivedFirstValidEvent && nowElapsedMs >= startDeadline) {
            startupDeadlineMs = null
            startupTimedOut = true
            lastReason = "SENSOR_STARTUP_TIMEOUT"
            return nextEmission("SENSOR_STARTUP_TIMEOUT")
        }

        return null
    }

    fun onSensorUnavailable(): WatchSensorEmission? {
        if (sessionId.isEmpty()) return null
        sensorAvailable = false
        pendingWornDeadlineMs = null
        startupDeadlineMs = null
        return emitIfChanged(WearState.UNKNOWN, "SENSOR_UNAVAILABLE")
    }

    fun stopSession(): WatchSensorEmission? {
        if (sessionId.isEmpty()) return null
        pendingWornDeadlineMs = null
        startupDeadlineMs = null
        return if (currentState != WearState.UNKNOWN) {
            emitIfChanged(WearState.UNKNOWN, "MONITORING_STOPPED")
        } else {
            lastReason = "MONITORING_STOPPED"
            null
        }
    }

    fun snapshot(): WatchSensorSnapshot = WatchSensorSnapshot(
        sessionId = sessionId,
        seq = seq,
        state = currentState,
        sensorAvailable = sensorAvailable,
        startupTimedOut = startupTimedOut,
        pendingWornDeadlineMs = pendingWornDeadlineMs,
        reason = lastReason
    )

    private fun emitIfChanged(target: WearState, reason: String): WatchSensorEmission? {
        lastReason = reason
        if (currentState == target && seq > 0L) {
            return null
        }
        currentState = target
        return nextEmission(reason)
    }

    private fun nextEmission(reason: String): WatchSensorEmission {
        seq += 1L
        lastReason = reason
        return WatchSensorEmission(
            sessionId = sessionId,
            seq = seq,
            state = currentState,
            sensorAvailable = sensorAvailable,
            reason = reason
        )
    }
}
