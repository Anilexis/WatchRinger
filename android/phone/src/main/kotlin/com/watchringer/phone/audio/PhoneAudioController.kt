package com.watchringer.phone.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import com.watchringer.core.RingerProfile
import com.watchringer.core.SystemAudioSnapshot

data class AudioCommandOutcome(
    val applied: Boolean,
    val postSnapshot: SystemAudioSnapshot,
    val errorCode: String? = null
)

/**
 * Wraps AudioManager.setRingerMode() and NotificationManager read-only DND inspection.
 * Never mutates DND (setInterruptionFilter) or calls requestListenerHints().
 */
class PhoneAudioController(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)

    fun readSnapshot(): SystemAudioSnapshot {
        val ringer = when (audioManager.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> RingerProfile.SILENT
            AudioManager.RINGER_MODE_VIBRATE -> RingerProfile.VIBRATE
            else -> RingerProfile.NORMAL
        }
        val ringVolume = runCatching {
            audioManager.getStreamVolume(AudioManager.STREAM_RING)
        }.getOrDefault(0)
        val filter = runCatching { notificationManager.currentInterruptionFilter }
            .getOrDefault(NotificationManager.INTERRUPTION_FILTER_ALL)
        val dndActive = filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        val policyGranted = runCatching {
            notificationManager.isNotificationPolicyAccessGranted
        }.getOrDefault(false)

        return SystemAudioSnapshot(
            ringerMode = ringer,
            ringVolume = ringVolume,
            dndActive = dndActive,
            dndPolicyAccessGranted = policyGranted
        )
    }

    fun applySilent(): AudioCommandOutcome = try {
        audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
        val post = readSnapshot()
        AudioCommandOutcome(
            applied = post.ringerMode == RingerProfile.SILENT,
            postSnapshot = post,
            errorCode = if (post.ringerMode == RingerProfile.SILENT) null else "READBACK_NOT_SILENT"
        )
    } catch (_: SecurityException) {
        AudioCommandOutcome(
            applied = false,
            postSnapshot = readSnapshot(),
            errorCode = "DND_POLICY_ACCESS_REQUIRED"
        )
    } catch (e: Exception) {
        AudioCommandOutcome(
            applied = false,
            postSnapshot = readSnapshot(),
            errorCode = e.javaClass.simpleName
        )
    }

    fun restore(targetProfile: RingerProfile, targetRingVolume: Int?): AudioCommandOutcome = try {
        audioManager.ringerMode = when (targetProfile) {
            RingerProfile.NORMAL -> AudioManager.RINGER_MODE_NORMAL
            RingerProfile.VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
            RingerProfile.SILENT -> AudioManager.RINGER_MODE_SILENT
        }
        if (targetProfile == RingerProfile.NORMAL && targetRingVolume != null && targetRingVolume > 0) {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_RING)
            val clamped = targetRingVolume.coerceIn(1, maxVol)
            audioManager.setStreamVolume(AudioManager.STREAM_RING, clamped, 0)
        }
        val post = readSnapshot()
        AudioCommandOutcome(
            applied = post.ringerMode == targetProfile,
            postSnapshot = post,
            errorCode = if (post.ringerMode == targetProfile) null else "RESTORE_READBACK_MISMATCH"
        )
    } catch (_: SecurityException) {
        AudioCommandOutcome(
            applied = false,
            postSnapshot = readSnapshot(),
            errorCode = "DND_POLICY_ACCESS_REQUIRED"
        )
    } catch (e: Exception) {
        AudioCommandOutcome(
            applied = false,
            postSnapshot = readSnapshot(),
            errorCode = e.javaClass.simpleName
        )
    }
}
