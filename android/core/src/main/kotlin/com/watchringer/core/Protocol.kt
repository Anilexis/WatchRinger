package com.watchringer.core

enum class WearState {
    WORN,
    OFF_WRIST,
    UNKNOWN
}

object ProtocolConstants {
    const val PROTOCOL_VERSION: Int = 1
    const val CAPABILITY_WATCH_SENSOR: String = "watch_ringer_sensor_v1"
    const val CAPABILITY_PHONE_CONTROLLER: String = "watch_ringer_controller_v1"

    const val DEFAULT_REFRESH_INTERVAL_MS: Long = 8_000L
    const val DEFAULT_FRESHNESS_TIMEOUT_MS: Long = 20_000L
    const val DEFAULT_CHALLENGE_TIMEOUT_MS: Long = 4_000L
    const val DEFAULT_WORN_STABILIZATION_MS: Long = 1_000L
    const val DEFAULT_SENSOR_STARTUP_TIMEOUT_MS: Long = 5_000L
}

object ProtocolPaths {
    const val PREFIX: String = "/watchringer/v1"
    const val WEAR_EVENT: String = "$PREFIX/wear_event"
    const val CHALLENGE_REQUEST: String = "$PREFIX/challenge_req"
    const val CHALLENGE_RESPONSE: String = "$PREFIX/challenge_resp"
    const val PAIR_CONFIRM_REQUEST: String = "$PREFIX/pair_req"
    const val PAIR_CONFIRM_ACK: String = "$PREFIX/pair_ack"
}

sealed interface ProtocolMessage {
    val protocolVersion: Int
    val path: String
}

data class WearEventMessage(
    override val protocolVersion: Int = ProtocolConstants.PROTOCOL_VERSION,
    val sessionId: String,
    val seq: Long,
    val state: WearState,
    val sensorAvailable: Boolean = true
) : ProtocolMessage {
    override val path: String = ProtocolPaths.WEAR_EVENT
}

data class ChallengeRequestMessage(
    override val protocolVersion: Int = ProtocolConstants.PROTOCOL_VERSION,
    val nonce: String,
    val expectedSessionId: String? = null
) : ProtocolMessage {
    override val path: String = ProtocolPaths.CHALLENGE_REQUEST
}

data class ChallengeResponseMessage(
    override val protocolVersion: Int = ProtocolConstants.PROTOCOL_VERSION,
    val nonce: String,
    val sessionId: String,
    val seq: Long,
    val state: WearState,
    val sensorAvailable: Boolean = true
) : ProtocolMessage {
    override val path: String = ProtocolPaths.CHALLENGE_RESPONSE
}

data class PairConfirmRequestMessage(
    override val protocolVersion: Int = ProtocolConstants.PROTOCOL_VERSION,
    val code: String,
    val challengeNonce: String
) : ProtocolMessage {
    override val path: String = ProtocolPaths.PAIR_CONFIRM_REQUEST
}

data class PairConfirmAckMessage(
    override val protocolVersion: Int = ProtocolConstants.PROTOCOL_VERSION,
    val code: String,
    val challengeNonce: String,
    val accepted: Boolean,
    val sessionId: String
) : ProtocolMessage {
    override val path: String = ProtocolPaths.PAIR_CONFIRM_ACK
}

object ProtocolCodec {
    fun encode(message: ProtocolMessage): ByteArray {
        val entries = when (message) {
            is WearEventMessage -> listOf(
                "v" to message.protocolVersion.toString(),
                "sid" to sanitizeToken(message.sessionId),
                "seq" to message.seq.toString(),
                "state" to message.state.name,
                "sensor" to message.sensorAvailable.toString()
            )

            is ChallengeRequestMessage -> buildList {
                add("v" to message.protocolVersion.toString())
                add("nonce" to sanitizeToken(message.nonce))
                if (!message.expectedSessionId.isNullOrBlank()) {
                    add("esid" to sanitizeToken(message.expectedSessionId))
                }
            }

            is ChallengeResponseMessage -> listOf(
                "v" to message.protocolVersion.toString(),
                "nonce" to sanitizeToken(message.nonce),
                "sid" to sanitizeToken(message.sessionId),
                "seq" to message.seq.toString(),
                "state" to message.state.name,
                "sensor" to message.sensorAvailable.toString()
            )

            is PairConfirmRequestMessage -> listOf(
                "v" to message.protocolVersion.toString(),
                "code" to sanitizeToken(message.code),
                "nonce" to sanitizeToken(message.challengeNonce)
            )

            is PairConfirmAckMessage -> listOf(
                "v" to message.protocolVersion.toString(),
                "code" to sanitizeToken(message.code),
                "nonce" to sanitizeToken(message.challengeNonce),
                "ok" to message.accepted.toString(),
                "sid" to sanitizeToken(message.sessionId)
            )
        }
        return entries.joinToString("\n") { (k, v) -> "$k=$v" }.encodeToByteArray()
    }

    fun decode(path: String, payload: ByteArray): ProtocolMessage? {
        val text = payload.decodeToString()
        val fields = parseFields(text) ?: return null
        val version = fields["v"]?.toIntOrNull() ?: return null
        if (version != ProtocolConstants.PROTOCOL_VERSION) return null

        return when (path) {
            ProtocolPaths.WEAR_EVENT -> {
                val sid = fields["sid"]?.takeIf { it.isNotBlank() } ?: return null
                val seq = fields["seq"]?.toLongOrNull()?.takeIf { it >= 0L } ?: return null
                val state = parseWearState(fields["state"]) ?: return null
                val sensor = fields["sensor"]?.toBooleanStrictOrNull() ?: true
                WearEventMessage(
                    protocolVersion = version,
                    sessionId = sid,
                    seq = seq,
                    state = state,
                    sensorAvailable = sensor
                )
            }

            ProtocolPaths.CHALLENGE_REQUEST -> {
                val nonce = fields["nonce"]?.takeIf { it.isNotBlank() } ?: return null
                val expectedSid = fields["esid"]?.takeIf { it.isNotBlank() }
                ChallengeRequestMessage(
                    protocolVersion = version,
                    nonce = nonce,
                    expectedSessionId = expectedSid
                )
            }

            ProtocolPaths.CHALLENGE_RESPONSE -> {
                val nonce = fields["nonce"]?.takeIf { it.isNotBlank() } ?: return null
                val sid = fields["sid"]?.takeIf { it.isNotBlank() } ?: return null
                val seq = fields["seq"]?.toLongOrNull()?.takeIf { it >= 0L } ?: return null
                val state = parseWearState(fields["state"]) ?: return null
                val sensor = fields["sensor"]?.toBooleanStrictOrNull() ?: true
                ChallengeResponseMessage(
                    protocolVersion = version,
                    nonce = nonce,
                    sessionId = sid,
                    seq = seq,
                    state = state,
                    sensorAvailable = sensor
                )
            }

            ProtocolPaths.PAIR_CONFIRM_REQUEST -> {
                val code = fields["code"]?.takeIf { it.isNotBlank() } ?: return null
                val nonce = fields["nonce"]?.takeIf { it.isNotBlank() } ?: return null
                PairConfirmRequestMessage(
                    protocolVersion = version,
                    code = code,
                    challengeNonce = nonce
                )
            }

            ProtocolPaths.PAIR_CONFIRM_ACK -> {
                val code = fields["code"]?.takeIf { it.isNotBlank() } ?: return null
                val nonce = fields["nonce"]?.takeIf { it.isNotBlank() } ?: return null
                val accepted = fields["ok"]?.toBooleanStrictOrNull() ?: return null
                val sid = fields["sid"]?.takeIf { it.isNotBlank() } ?: return null
                PairConfirmAckMessage(
                    protocolVersion = version,
                    code = code,
                    challengeNonce = nonce,
                    accepted = accepted,
                    sessionId = sid
                )
            }

            else -> null
        }
    }

    private fun parseFields(raw: String): Map<String, String>? {
        if (raw.isBlank()) return null
        val result = LinkedHashMap<String, String>()
        for (line in raw.lineSequence()) {
            if (line.isBlank()) continue
            val idx = line.indexOf('=')
            if (idx <= 0) return null
            val key = line.substring(0, idx).trim()
            val value = line.substring(idx + 1).trim()
            if (key.isEmpty()) return null
            result[key] = value
        }
        return result
    }

    private fun parseWearState(raw: String?): WearState? = when (raw) {
        WearState.WORN.name -> WearState.WORN
        WearState.OFF_WRIST.name -> WearState.OFF_WRIST
        WearState.UNKNOWN.name -> WearState.UNKNOWN
        else -> null
    }

    private fun sanitizeToken(raw: String): String = raw.replace('\n', ' ').replace('\r', ' ').replace('=', '_').trim()
}
