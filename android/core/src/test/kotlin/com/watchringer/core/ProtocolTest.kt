package com.watchringer.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {
    @Test
    fun wearEventRoundTrip() {
        val original = WearEventMessage(
            sessionId = "sess-1",
            seq = 42L,
            state = WearState.WORN,
            sensorAvailable = true
        )
        val decoded = ProtocolCodec.decode(original.path, ProtocolCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun challengeRequestAndResponseRoundTrip() {
        val req = ChallengeRequestMessage(nonce = "nonce-123", expectedSessionId = "sess-7")
        assertEquals(req, ProtocolCodec.decode(req.path, ProtocolCodec.encode(req)))

        val resp = ChallengeResponseMessage(
            nonce = "nonce-123",
            sessionId = "sess-7",
            seq = 5L,
            state = WearState.OFF_WRIST,
            sensorAvailable = true
        )
        assertEquals(resp, ProtocolCodec.decode(resp.path, ProtocolCodec.encode(resp)))
    }

    @Test
    fun pairConfirmRoundTrip() {
        val req = PairConfirmRequestMessage(code = "482915", challengeNonce = "n-1")
        assertEquals(req, ProtocolCodec.decode(req.path, ProtocolCodec.encode(req)))

        val ack = PairConfirmAckMessage(
            code = "482915",
            challengeNonce = "n-1",
            accepted = true,
            sessionId = "sess-watch-9"
        )
        assertEquals(ack, ProtocolCodec.decode(ack.path, ProtocolCodec.encode(ack)))
    }

    @Test
    fun rejectsWrongProtocolVersionAndMalformedPayloads() {
        val wrongVersion = "v=99\nsid=s1\nseq=1\nstate=WORN\nsensor=true".encodeToByteArray()
        assertNull(ProtocolCodec.decode(ProtocolPaths.WEAR_EVENT, wrongVersion))

        val negativeSeq = "v=1\nsid=s1\nseq=-5\nstate=WORN\nsensor=true".encodeToByteArray()
        assertNull(ProtocolCodec.decode(ProtocolPaths.WEAR_EVENT, negativeSeq))

        val unknownState = "v=1\nsid=s1\nseq=1\nstate=FLYING\nsensor=true".encodeToByteArray()
        assertNull(ProtocolCodec.decode(ProtocolPaths.WEAR_EVENT, unknownState))

        assertNull(ProtocolCodec.decode("/unknown/path", "v=1".encodeToByteArray()))
    }

    @Test
    fun diagnosticLogSanitizesMacAndPhoneNumbers() {
        val buf = DiagnosticLogBuffer(maxEntries = 10)
        val entry = buf.record(
            timestampMs = 1_700_000_000_000L,
            category = LogCategory.HFP,
            event = "CHECK AA:BB:CC:DD:EE:FF",
            reason = "caller +79991234567"
        )
        assertTrue(entry.event.contains("[REDACTED_MAC]"))
        assertTrue(entry.reason.contains("[REDACTED_NUM]"))
    }
}
