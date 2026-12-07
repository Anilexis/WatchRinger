package com.watchringer.core

enum class RingerProfile {
    NORMAL,
    VIBRATE,
    SILENT
}

enum class OwnershipPhase {
    PENDING_MUTE,
    CONFIRMED_MUTE,
    PENDING_RESTORE
}

data class OwnershipRecord(
    val operationGeneration: Long,
    val originalProfile: RingerProfile,
    val originalRingVolume: Int,
    val expectedProfile: RingerProfile,
    val phase: OwnershipPhase,
    val sessionId: String,
    val updatedAtEpochMs: Long
)

data class SystemAudioSnapshot(
    val ringerMode: RingerProfile,
    val ringVolume: Int,
    val dndActive: Boolean,
    val dndPolicyAccessGranted: Boolean
)

interface OwnershipJournalStore {
    fun read(): OwnershipRecord?
    fun writeAtomic(record: OwnershipRecord)
    fun clear()
}

sealed interface RecoveryDecision {
    data object NoAction : RecoveryDecision
    data class ClearOnly(val reason: String) : RecoveryDecision
    data class RestoreOriginal(val record: OwnershipRecord, val restoreVolume: Boolean, val reason: String) :
        RecoveryDecision
}

/**
 * Determines safe recovery action when an unclosed ownership journal record exists after
 * process restart or device reboot.
 *
 * Guarantees:
 * - Never overwrites a profile the user changed manually while the app was dead.
 * - Never mutates audio if user DND is currently active.
 * - Restores original profile (and volume if muting changed it) only when actual mode still
 *   matches our mute target.
 */
fun evaluateStartupRecovery(record: OwnershipRecord?, current: SystemAudioSnapshot): RecoveryDecision {
    if (record == null) return RecoveryDecision.NoAction

    if (current.dndActive) {
        return RecoveryDecision.ClearOnly("RECOVERY_YIELD_USER_DND")
    }

    return when (record.phase) {
        OwnershipPhase.PENDING_MUTE -> {
            if (current.ringerMode == record.expectedProfile) {
                RecoveryDecision.RestoreOriginal(
                    record = record,
                    restoreVolume = current.ringVolume == 0 && record.originalRingVolume > 0,
                    reason = "RECOVERY_PENDING_MUTE_WAS_APPLIED"
                )
            } else {
                RecoveryDecision.ClearOnly("RECOVERY_PENDING_MUTE_NOT_APPLIED")
            }
        }

        OwnershipPhase.CONFIRMED_MUTE,
        OwnershipPhase.PENDING_RESTORE -> {
            if (current.ringerMode == record.expectedProfile) {
                RecoveryDecision.RestoreOriginal(
                    record = record,
                    restoreVolume = current.ringVolume == 0 && record.originalRingVolume > 0,
                    reason = "RECOVERY_RESTORE_UNCLOSED_OWNERSHIP"
                )
            } else {
                RecoveryDecision.ClearOnly("RECOVERY_USER_ALREADY_CHANGED_PROFILE")
            }
        }
    }
}
