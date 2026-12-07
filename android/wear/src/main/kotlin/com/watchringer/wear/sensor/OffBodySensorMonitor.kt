package com.watchringer.wear.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.watchringer.core.WatchSensorEmission
import com.watchringer.core.WatchSensorFilter
import com.watchringer.core.WatchSensorSnapshot
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Event-driven monitor for Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT (34).
 * Uses [WatchSensorFilter] for immediate OFF_WRIST, 1s WORN stabilization, and 5s startup timeout.
 * Never polls heart rate/accelerometer and never holds a permanent wake lock.
 */
class OffBodySensorMonitor(
    context: Context,
    private val scope: CoroutineScope,
    private val onEmission: (WatchSensorEmission) -> Unit,
    private val onSnapshotChanged: (WatchSensorSnapshot) -> Unit
) {
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val offBodySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_LOW_LATENCY_OFFBODY_DETECT)
    private val filter = WatchSensorFilter()

    private var timerJob: Job? = null

    @Volatile
    private var active = false

    val isSensorPresent: Boolean
        get() = offBodySensor != null

    val isActive: Boolean
        get() = active

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.values.isEmpty()) return
            val raw = event.values[0]
            val now = SystemClock.elapsedRealtime()
            val emission = synchronized(filter) {
                filter.onRawSensorValue(raw, now)
            }
            val snap = synchronized(filter) { filter.snapshot() }
            onSnapshotChanged(snap)
            if (emission != null) {
                onEmission(emission)
            }
            scheduleNextTickIfNeeded(snap, now)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start(): WatchSensorSnapshot {
        if (active) return synchronized(filter) { filter.snapshot() }
        val now = SystemClock.elapsedRealtime()
        val sessionId = "ws-${UUID.randomUUID().toString().take(8)}"
        val sensor = offBodySensor
        val emission = synchronized(filter) {
            filter.startSession(sessionId, now, sensorPresent = sensor != null)
        }
        if (sensor != null) {
            val registered = sensorManager?.registerListener(
                listener,
                sensor,
                SensorManager.SENSOR_DELAY_NORMAL
            ) == true
            if (registered) {
                active = true
                scheduleStartupTimeout()
            } else {
                val unavailable = synchronized(filter) { filter.onSensorUnavailable() }
                if (unavailable != null) onEmission(unavailable)
            }
        } else if (emission != null) {
            onEmission(emission)
        }

        val snap = synchronized(filter) { filter.snapshot() }
        onSnapshotChanged(snap)
        return snap
    }

    fun stop(): WatchSensorSnapshot {
        timerJob?.cancel()
        timerJob = null
        if (active) {
            active = false
            runCatching { sensorManager?.unregisterListener(listener) }
        }
        val emission = synchronized(filter) { filter.stopSession() }
        val snap = synchronized(filter) { filter.snapshot() }
        onSnapshotChanged(snap)
        if (emission != null) {
            onEmission(emission)
        }
        return snap
    }

    fun currentSnapshot(): WatchSensorSnapshot = synchronized(filter) { filter.snapshot() }

    private fun scheduleStartupTimeout() {
        timerJob?.cancel()
        timerJob = scope.launch {
            delay(5_050L)
            val now = SystemClock.elapsedRealtime()
            val emission = synchronized(filter) { filter.onTick(now) }
            val snap = synchronized(filter) { filter.snapshot() }
            onSnapshotChanged(snap)
            if (emission != null) {
                onEmission(emission)
            }
        }
    }

    private fun scheduleNextTickIfNeeded(snap: WatchSensorSnapshot, nowElapsedMs: Long) {
        val deadline = snap.pendingWornDeadlineMs ?: return
        val delayMs = (deadline - nowElapsedMs).coerceAtLeast(10L)
        timerJob?.cancel()
        timerJob = scope.launch {
            delay(delayMs)
            val now = SystemClock.elapsedRealtime()
            val emission = synchronized(filter) { filter.onTick(now) }
            val updated = synchronized(filter) { filter.snapshot() }
            onSnapshotChanged(updated)
            if (emission != null) {
                onEmission(emission)
            }
        }
    }
}
