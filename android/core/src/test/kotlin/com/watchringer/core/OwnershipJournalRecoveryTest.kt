package com.watchringer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnershipJournalRecoveryTest {
    private fun record(phase: OwnershipPhase) = OwnershipRecord(
        operationGeneration = 3L,
        originalProfile = RingerProfile.NORMAL,
        originalRingVolume = 6,
        expectedProfile = RingerProfile.SILENT,
        phase = phase,
        sessionId = "s1",
        updatedAtEpochMs = 1_000L
    )

    @Test
    fun pendingMuteNotAppliedJustClearsJournal() {
        val decision = evaluateStartupRecovery(
            record = record(OwnershipPhase.PENDING_MUTE),
            current = SystemAudioSnapshot(RingerProfile.NORMAL, 6, dndActive = false, dndPolicyAccessGranted = true)
        )
        assertTrue(decision is RecoveryDecision.ClearOnly)
    }

    @Test
    fun pendingMuteThatWasAppliedRestoresOriginalAndVolume() {
        val decision = evaluateStartupRecovery(
            record = record(OwnershipPhase.PENDING_MUTE),
            current = SystemAudioSnapshot(RingerProfile.SILENT, 0, dndActive = false, dndPolicyAccessGranted = true)
        )
        assertTrue(decision is RecoveryDecision.RestoreOriginal)
        val restore = decision as RecoveryDecision.RestoreOriginal
        assertEquals(RingerProfile.NORMAL, restore.record.originalProfile)
        assertTrue(restore.restoreVolume)
    }

    @Test
    fun confirmedMuteUserChangedManuallyYieldsWithoutOverwriting() {
        val decision = evaluateStartupRecovery(
            record = record(OwnershipPhase.CONFIRMED_MUTE),
            current = SystemAudioSnapshot(RingerProfile.VIBRATE, 0, dndActive = false, dndPolicyAccessGranted = true)
        )
        assertTrue(decision is RecoveryDecision.ClearOnly)
    }

    @Test
    fun activeUserDndPreventsRestore() {
        val decision = evaluateStartupRecovery(
            record = record(OwnershipPhase.CONFIRMED_MUTE),
            current = SystemAudioSnapshot(RingerProfile.SILENT, 0, dndActive = true, dndPolicyAccessGranted = true)
        )
        assertTrue(decision is RecoveryDecision.ClearOnly)
    }

    @Test
    fun pendingRestoreStillSilentRestoresWithoutOverwritingNonZeroVolume() {
        val decision = evaluateStartupRecovery(
            record = record(OwnershipPhase.PENDING_RESTORE),
            current = SystemAudioSnapshot(RingerProfile.SILENT, 4, dndActive = false, dndPolicyAccessGranted = true)
        )
        assertTrue(decision is RecoveryDecision.RestoreOriginal)
        assertFalse((decision as RecoveryDecision.RestoreOriginal).restoreVolume)
    }
}
