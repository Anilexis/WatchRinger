package com.watchringer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAutomationEngineTest {
    private var nonceCounter = 0

    private val onePlusWatch = BoundWatchProfile(
        nodeId = "oneplus-node",
        displayName = "OnePlus Watch 4",
        hfpKey = "AA:11:22:33:44:01",
        hfpDisplayName = "OnePlus Watch 4",
        isOnePlusOHealth = true
    )

    private val ticWatch = BoundWatchProfile(
        nodeId = "ticwatch-node",
        displayName = "TicWatch Pro 5",
        hfpKey = "AA:11:22:33:44:02",
        hfpDisplayName = "TicWatch Pro 5",
        isOnePlusOHealth = false
    )

    private fun newEngine(): PhoneAutomationEngine = PhoneAutomationEngine(
        nonceProvider = { "nonce-${++nonceCounter}" }
    )

    private fun activeConfig(
        mode: OperationMode = OperationMode.ACTIVE,
        watches: List<BoundWatchProfile> = listOf(onePlusWatch),
        ohealthConfirmed: Boolean = true,
        pauseOnMultiHfp: Boolean = true
    ) = AutomationConfig(
        mode = mode,
        boundWatches = watches,
        permissionsReady = true,
        ohealthConfirmed = ohealthConfirmed,
        testCallConfirmed = true,
        pauseOnMultiHfp = pauseOnMultiHfp,
        refreshIntervalMs = 8_000L,
        freshnessTimeoutMs = 20_000L,
        challengeTimeoutMs = 4_000L
    )

    private fun confirmWornAndMute(
        engine: PhoneAutomationEngine,
        watch: BoundWatchProfile = onePlusWatch,
        watches: List<BoundWatchProfile> = listOf(onePlusWatch),
        ohealthConfirmed: Boolean = true,
        startMs: Long = 1_000L,
        sessionId: String = "s1"
    ): Long {
        engine.process(
            EngineEvent.ConfigChanged(
                startMs,
                startMs,
                activeConfig(watches = watches, ohealthConfirmed = ohealthConfirmed)
            )
        )
        engine.process(EngineEvent.HfpStateChanged(startMs + 10, startMs + 10, connectedHfpKeys = setOf(watch.hfpKey)))

        val r1 = engine.process(
            EngineEvent.IncomingWearEvent(
                nowElapsedMs = startMs + 20,
                nowEpochMs = startMs + 20,
                sourceNodeId = watch.nodeId,
                message = WearEventMessage(sessionId = sessionId, seq = 1L, state = WearState.WORN)
            )
        )
        val challenge = r1.effects.filterIsInstance<EngineEffect.SendChallengeRequest>().single()
        assertEquals(watch.nodeId, challenge.targetNodeId)
        assertTrue(r1.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().isEmpty())

        val r2 = engine.process(
            EngineEvent.IncomingChallengeResponse(
                nowElapsedMs = startMs + 120,
                nowEpochMs = startMs + 120,
                sourceNodeId = watch.nodeId,
                message = ChallengeResponseMessage(
                    nonce = challenge.request.nonce,
                    sessionId = sessionId,
                    seq = 1L,
                    state = WearState.WORN
                )
            )
        )
        val apply = r2.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().single()
        val journalPending = r2.effects.filterIsInstance<EngineEffect.WriteJournal>().single()
        assertEquals(OwnershipPhase.PENDING_MUTE, journalPending.record.phase)

        val r3 = engine.process(
            EngineEvent.AudioOperationResult(
                nowElapsedMs = startMs + 150,
                nowEpochMs = startMs + 150,
                generation = apply.generation,
                kind = AudioOpKind.APPLY_MUTE,
                applied = true,
                postSnapshot = SystemAudioSnapshot(
                    RingerProfile.SILENT,
                    0,
                    dndActive = false,
                    dndPolicyAccessGranted = true
                )
            )
        )
        assertTrue(r3.state.isOwnedMuted)
        assertEquals(watch.nodeId, r3.state.activeWatchNodeId)
        return startMs + 150
    }

    @Test
    fun fullHappyPathMutesOnConfirmedWornAndRestoresImmediatelyOnOffWrist() {
        val engine = newEngine()
        val t = confirmWornAndMute(engine)

        val offRes = engine.process(
            EngineEvent.IncomingWearEvent(
                nowElapsedMs = t + 500,
                nowEpochMs = t + 500,
                sourceNodeId = onePlusWatch.nodeId,
                message = WearEventMessage(sessionId = "s1", seq = 2L, state = WearState.OFF_WRIST)
            )
        )
        val restore = offRes.effects.filterIsInstance<EngineEffect.RestoreRinger>().single()
        assertEquals(RingerProfile.NORMAL, restore.targetProfile)
        assertEquals(5, restore.targetRingVolume)

        val done = engine.process(
            EngineEvent.AudioOperationResult(
                nowElapsedMs = t + 530,
                nowEpochMs = t + 530,
                generation = restore.generation,
                kind = AudioOpKind.RESTORE,
                applied = true,
                postSnapshot = SystemAudioSnapshot(
                    RingerProfile.NORMAL,
                    5,
                    dndActive = false,
                    dndPolicyAccessGranted = true
                )
            )
        )
        assertNull(done.state.ownership)
        assertTrue(done.effects.any { it is EngineEffect.ClearJournal })
    }

    @Test
    fun rejectsUnboundOrSpoofedNode() {
        val engine = newEngine()
        engine.process(EngineEvent.ConfigChanged(100, 100, activeConfig(watches = listOf(onePlusWatch))))
        engine.process(EngineEvent.HfpStateChanged(110, 110, connectedHfpKeys = setOf(onePlusWatch.hfpKey)))

        val res = engine.process(
            EngineEvent.IncomingWearEvent(
                nowElapsedMs = 120,
                nowEpochMs = 120,
                sourceNodeId = "unknown-watch",
                message = WearEventMessage(sessionId = "s1", seq = 1L, state = WearState.WORN)
            )
        )
        assertTrue(res.effects.filterIsInstance<EngineEffect.SendChallengeRequest>().isEmpty())
        assertTrue(res.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().isEmpty())
        assertEquals(WearState.UNKNOWN, res.state.watchState)
    }

    @Test
    fun rejectsDelayedOrWrongNonceChallengeResponse() {
        val engine = newEngine()
        engine.process(EngineEvent.ConfigChanged(100, 100, activeConfig()))
        engine.process(EngineEvent.HfpStateChanged(110, 110, connectedHfpKeys = setOf(onePlusWatch.hfpKey)))
        val r1 = engine.process(
            EngineEvent.IncomingWearEvent(
                nowElapsedMs = 1_000,
                nowEpochMs = 1_000,
                sourceNodeId = onePlusWatch.nodeId,
                message = WearEventMessage(sessionId = "s1", seq = 1L, state = WearState.WORN)
            )
        )
        val challenge = r1.effects.filterIsInstance<EngineEffect.SendChallengeRequest>().single()

        val wrong = engine.process(
            EngineEvent.IncomingChallengeResponse(
                nowElapsedMs = 1_200,
                nowEpochMs = 1_200,
                sourceNodeId = onePlusWatch.nodeId,
                message = ChallengeResponseMessage(
                    nonce = "wrong-nonce",
                    sessionId = "s1",
                    seq = 1L,
                    state = WearState.WORN
                )
            )
        )
        assertTrue(wrong.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().isEmpty())

        val late = engine.process(
            EngineEvent.IncomingChallengeResponse(
                nowElapsedMs = 5_500,
                nowEpochMs = 5_500,
                sourceNodeId = onePlusWatch.nodeId,
                message = ChallengeResponseMessage(
                    nonce = challenge.request.nonce,
                    sessionId = "s1",
                    seq = 1L,
                    state = WearState.WORN
                )
            )
        )
        assertTrue(late.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().isEmpty())
    }

    @Test
    fun restoresAutomaticallyWhenFreshnessExpiresAtTwentySeconds() {
        val engine = newEngine()
        val t = confirmWornAndMute(engine, startMs = 1_000L)

        val expired = engine.process(EngineEvent.TimerTick(nowElapsedMs = 21_200L, nowEpochMs = 21_200L))
        assertEquals(FreshnessStatus.EXPIRED, expired.state.freshnessStatus)
        assertEquals(1, expired.effects.filterIsInstance<EngineEffect.RestoreRinger>().size)
        assertTrue(t < 21_200L)
    }

    @Test
    fun restoresImmediatelyOnHfpLossAndMultiHfpConflict() {
        val engine = newEngine()
        val t = confirmWornAndMute(engine)

        val hfpLost = engine.process(EngineEvent.HfpStateChanged(t + 100, t + 100, connectedHfpKeys = emptySet()))
        assertEquals(1, hfpLost.effects.filterIsInstance<EngineEffect.RestoreRinger>().size)

        val engine2 = newEngine()
        val t2 = confirmWornAndMute(engine2)
        val multi = engine2.process(
            EngineEvent.HfpStateChanged(
                t2 + 100,
                t2 + 100,
                connectedHfpKeys = setOf(onePlusWatch.hfpKey),
                otherUntrustedHfpCount = 1
            )
        )
        assertEquals(1, multi.effects.filterIsInstance<EngineEffect.RestoreRinger>().size)
    }

    @Test
    fun manualUserRingerChangeYieldsAndDoesNotReMuteInSameWearSession() {
        val engine = newEngine()
        val t = confirmWornAndMute(engine)

        val yielded = engine.process(
            EngineEvent.SystemRingerChanged(
                nowElapsedMs = t + 200,
                nowEpochMs = t + 200,
                snapshot = SystemAudioSnapshot(
                    RingerProfile.NORMAL,
                    5,
                    dndActive = false,
                    dndPolicyAccessGranted = true
                )
            )
        )
        assertTrue(yielded.state.manualYieldActive)
        assertNull(yielded.state.ownership)
        assertTrue(yielded.effects.any { it is EngineEffect.ClearJournal })

        val tick = engine.process(EngineEvent.TimerTick(t + 9_000, t + 9_000))
        assertTrue(tick.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().isEmpty())
    }

    @Test
    fun simultaneousStopAndIncomingWornNeverMutesAndStopsServiceOnlyAfterRestore() {
        val engine = newEngine()
        val t = confirmWornAndMute(engine)

        val stopRes = engine.process(EngineEvent.StopAndRestoreRequested(t + 100, t + 100))
        val restore = stopRes.effects.filterIsInstance<EngineEffect.RestoreRinger>().single()
        assertTrue(stopRes.effects.none { it is EngineEffect.StopForegroundService })

        val raceWorn = engine.process(
            EngineEvent.IncomingWearEvent(
                nowElapsedMs = t + 110,
                nowEpochMs = t + 110,
                sourceNodeId = onePlusWatch.nodeId,
                message = WearEventMessage(sessionId = "s2", seq = 1L, state = WearState.WORN)
            )
        )
        assertTrue(raceWorn.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().isEmpty())

        val finished = engine.process(
            EngineEvent.AudioOperationResult(
                nowElapsedMs = t + 150,
                nowEpochMs = t + 150,
                generation = restore.generation,
                kind = AudioOpKind.RESTORE,
                applied = true,
                postSnapshot = SystemAudioSnapshot(
                    RingerProfile.NORMAL,
                    5,
                    dndActive = false,
                    dndPolicyAccessGranted = true
                )
            )
        )
        assertTrue(finished.effects.any { it is EngineEffect.StopForegroundService })
        assertFalse(finished.state.stopInProgress)
    }

    @Test
    fun alreadyVibrateOrUserDndDoesNotClaimOwnership() {
        val engine = newEngine()
        engine.process(EngineEvent.ConfigChanged(100, 100, activeConfig()))
        engine.process(EngineEvent.HfpStateChanged(110, 110, connectedHfpKeys = setOf(onePlusWatch.hfpKey)))
        engine.process(
            EngineEvent.SystemRingerChanged(
                115,
                115,
                SystemAudioSnapshot(RingerProfile.VIBRATE, 0, dndActive = false, dndPolicyAccessGranted = true)
            )
        )
        val r1 = engine.process(
            EngineEvent.IncomingWearEvent(
                120,
                120,
                onePlusWatch.nodeId,
                WearEventMessage(sessionId = "s1", seq = 1L, state = WearState.WORN)
            )
        )
        val ch = r1.effects.filterIsInstance<EngineEffect.SendChallengeRequest>().single()
        val r2 = engine.process(
            EngineEvent.IncomingChallengeResponse(
                150,
                150,
                onePlusWatch.nodeId,
                ChallengeResponseMessage(nonce = ch.request.nonce, sessionId = "s1", seq = 1L, state = WearState.WORN)
            )
        )
        assertEquals(PauseReason.ALREADY_SILENT_OR_VIBRATE, r2.state.pauseReason)
        assertNull(r2.state.ownership)
        assertTrue(r2.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().isEmpty())
    }

    @Test
    fun observationModeNeverMutatesAudio() {
        val engine = newEngine()
        engine.process(EngineEvent.ConfigChanged(100, 100, activeConfig(mode = OperationMode.OBSERVATION)))
        engine.process(EngineEvent.HfpStateChanged(110, 110, connectedHfpKeys = setOf(onePlusWatch.hfpKey)))
        val r1 = engine.process(
            EngineEvent.IncomingWearEvent(
                120,
                120,
                onePlusWatch.nodeId,
                WearEventMessage(sessionId = "s1", seq = 1L, state = WearState.WORN)
            )
        )
        val ch = r1.effects.filterIsInstance<EngineEffect.SendChallengeRequest>().single()
        val r2 = engine.process(
            EngineEvent.IncomingChallengeResponse(
                150,
                150,
                onePlusWatch.nodeId,
                ChallengeResponseMessage(nonce = ch.request.nonce, sessionId = "s1", seq = 1L, state = WearState.WORN)
            )
        )
        assertTrue(r2.state.observationWouldMute)
        assertTrue(r2.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().isEmpty())
        assertTrue(r2.effects.filterIsInstance<EngineEffect.WriteJournal>().isEmpty())
    }

    @Test
    fun unexpectedDndSideEffectAbortsAndRestores() {
        val engine = newEngine()
        engine.process(EngineEvent.ConfigChanged(100, 100, activeConfig()))
        engine.process(EngineEvent.HfpStateChanged(110, 110, connectedHfpKeys = setOf(onePlusWatch.hfpKey)))
        val r1 = engine.process(
            EngineEvent.IncomingWearEvent(
                120,
                120,
                onePlusWatch.nodeId,
                WearEventMessage(sessionId = "s1", seq = 1L, state = WearState.WORN)
            )
        )
        val ch = r1.effects.filterIsInstance<EngineEffect.SendChallengeRequest>().single()
        val r2 = engine.process(
            EngineEvent.IncomingChallengeResponse(
                150,
                150,
                onePlusWatch.nodeId,
                ChallengeResponseMessage(nonce = ch.request.nonce, sessionId = "s1", seq = 1L, state = WearState.WORN)
            )
        )
        val apply = r2.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().single()
        val r3 = engine.process(
            EngineEvent.AudioOperationResult(
                nowElapsedMs = 180,
                nowEpochMs = 180,
                generation = apply.generation,
                kind = AudioOpKind.APPLY_MUTE,
                applied = true,
                postSnapshot = SystemAudioSnapshot(
                    RingerProfile.SILENT,
                    0,
                    dndActive = true,
                    dndPolicyAccessGranted = true
                )
            )
        )
        assertEquals(PauseReason.UNEXPECTED_DND_SIDE_EFFECT, r3.state.pauseReason)
        assertNotNull(r3.state.lastError)
        assertEquals(1, r3.effects.filterIsInstance<EngineEffect.RestoreRinger>().size)
    }

    @Test
    fun startupRecoveryRestoresUnclosedConfirmedMute() {
        val engine = newEngine()
        val unclosed = OwnershipRecord(
            operationGeneration = 4L,
            originalProfile = RingerProfile.NORMAL,
            originalRingVolume = 7,
            expectedProfile = RingerProfile.SILENT,
            phase = OwnershipPhase.CONFIRMED_MUTE,
            sessionId = "old-session",
            updatedAtEpochMs = 500L
        )
        val res = engine.process(
            EngineEvent.StartupRecovery(
                nowElapsedMs = 10_000L,
                nowEpochMs = 10_000L,
                systemAudio = SystemAudioSnapshot(
                    RingerProfile.SILENT,
                    0,
                    dndActive = false,
                    dndPolicyAccessGranted = true
                ),
                journal = unclosed
            )
        )
        val restore = res.effects.filterIsInstance<EngineEffect.RestoreRinger>().single()
        assertEquals(RingerProfile.NORMAL, restore.targetProfile)
        assertEquals(7, restore.targetRingVolume)
    }

    @Test
    fun switchesBetweenTwoTrustedWatchesAfterFirstIsRemoved() {
        val engine = newEngine()
        val both = listOf(onePlusWatch, ticWatch)
        val t1 = confirmWornAndMute(engine, watch = onePlusWatch, watches = both, startMs = 1_000L, sessionId = "op-1")

        // Take off OnePlus Watch 4 -> restores audio
        val off = engine.process(
            EngineEvent.IncomingWearEvent(
                t1 + 200,
                t1 + 200,
                onePlusWatch.nodeId,
                WearEventMessage(sessionId = "op-1", seq = 2L, state = WearState.OFF_WRIST)
            )
        )
        val restore = off.effects.filterIsInstance<EngineEffect.RestoreRinger>().single()
        engine.process(
            EngineEvent.AudioOperationResult(
                t1 + 230,
                t1 + 230,
                restore.generation,
                AudioOpKind.RESTORE,
                applied = true,
                postSnapshot = SystemAudioSnapshot(
                    RingerProfile.NORMAL,
                    5,
                    dndActive = false,
                    dndPolicyAccessGranted = true
                )
            )
        )

        // Put on TicWatch Pro 5 (now only TicWatch HFP connected) -> fresh challenge -> mutes
        val t2 = confirmWornAndMute(engine, watch = ticWatch, watches = both, startMs = t1 + 500, sessionId = "tw-1")
        assertEquals(ticWatch.nodeId, engine.state.activeWatchNodeId)
        assertTrue(engine.state.isOwnedMuted)
        assertTrue(t2 > t1)
    }

    @Test
    fun secondTrustedWatchCannotHijackWhileFirstOwnsAudio() {
        val engine = newEngine()
        val both = listOf(onePlusWatch, ticWatch)
        val t1 = confirmWornAndMute(engine, watch = onePlusWatch, watches = both)

        val hijackAttempt = engine.process(
            EngineEvent.IncomingWearEvent(
                t1 + 100,
                t1 + 100,
                ticWatch.nodeId,
                WearEventMessage(sessionId = "tw-1", seq = 1L, state = WearState.WORN)
            )
        )
        assertEquals(onePlusWatch.nodeId, hijackAttempt.state.activeWatchNodeId)
        assertTrue(hijackAttempt.effects.filterIsInstance<EngineEffect.SendChallengeRequest>().isEmpty())
    }

    @Test
    fun ohealthGateAppliesOnlyToOnePlusWatchAndNotTicWatch() {
        val engine = newEngine()
        val both = listOf(onePlusWatch, ticWatch)

        // OnePlus Watch 4 blocked when ohealthConfirmed = false
        engine.process(EngineEvent.ConfigChanged(100, 100, activeConfig(watches = both, ohealthConfirmed = false)))
        engine.process(EngineEvent.HfpStateChanged(110, 110, connectedHfpKeys = setOf(onePlusWatch.hfpKey)))
        val r1 = engine.process(
            EngineEvent.IncomingWearEvent(
                120,
                120,
                onePlusWatch.nodeId,
                WearEventMessage(sessionId = "op-1", seq = 1L, state = WearState.WORN)
            )
        )
        val ch1 = r1.effects.filterIsInstance<EngineEffect.SendChallengeRequest>().single()
        val r2 = engine.process(
            EngineEvent.IncomingChallengeResponse(
                150,
                150,
                onePlusWatch.nodeId,
                ChallengeResponseMessage(
                    nonce = ch1.request.nonce,
                    sessionId = "op-1",
                    seq = 1L,
                    state = WearState.WORN
                )
            )
        )
        assertEquals(PauseReason.OHEALTH_UNCONFIRMED, r2.state.pauseReason)
        assertTrue(r2.effects.filterIsInstance<EngineEffect.ApplyRingerMute>().isEmpty())

        // TicWatch Pro 5 works cleanly even with ohealthConfirmed = false
        val engine2 = newEngine()
        confirmWornAndMute(engine2, watch = ticWatch, watches = both, ohealthConfirmed = false)
        assertTrue(engine2.state.isOwnedMuted)
    }

    @Test
    fun untrustedWatchIsStillRejectedWithMultipleBoundWatches() {
        val engine = newEngine()
        engine.process(EngineEvent.ConfigChanged(100, 100, activeConfig(watches = listOf(onePlusWatch, ticWatch))))
        engine.process(EngineEvent.HfpStateChanged(110, 110, connectedHfpKeys = setOf(ticWatch.hfpKey)))

        val res = engine.process(
            EngineEvent.IncomingWearEvent(
                120,
                120,
                "stranger-node",
                WearEventMessage(sessionId = "s1", seq = 1L, state = WearState.WORN)
            )
        )
        assertNull(res.state.activeWatchNodeId)
        assertTrue(res.effects.filterIsInstance<EngineEffect.SendChallengeRequest>().isEmpty())
    }

    @Test
    fun removingActiveWatchRestoresAudioImmediately() {
        val engine = newEngine()
        val t1 = confirmWornAndMute(engine, watch = onePlusWatch, watches = listOf(onePlusWatch, ticWatch))

        val removed = engine.process(
            EngineEvent.ConfigChanged(t1 + 100, t1 + 100, activeConfig(watches = listOf(ticWatch)))
        )
        assertNull(removed.state.activeWatchNodeId)
        assertEquals(1, removed.effects.filterIsInstance<EngineEffect.RestoreRinger>().size)
    }
}
