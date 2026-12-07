package com.watchringer.wear.wear

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import com.watchringer.core.ProtocolCodec
import com.watchringer.core.ProtocolConstants
import com.watchringer.core.ProtocolMessage
import kotlinx.coroutines.tasks.await

data class ConnectedPhoneNode(val id: String, val displayName: String, val isNearby: Boolean)

class WearPhoneMessenger(context: Context) {
    private val capabilityClient = Wearable.getCapabilityClient(context)
    private val messageClient = Wearable.getMessageClient(context)

    suspend fun findControllerPhone(): Result<ConnectedPhoneNode?> = runCatching {
        val capInfo = capabilityClient
            .getCapability(ProtocolConstants.CAPABILITY_PHONE_CONTROLLER, CapabilityClient.FILTER_ALL)
            .await()
        val chosen = capInfo.nodes.firstOrNull { it.isNearby } ?: capInfo.nodes.firstOrNull()
        chosen?.let {
            ConnectedPhoneNode(
                id = it.id,
                displayName = it.displayName.ifBlank { "Телефон" },
                isNearby = it.isNearby
            )
        }
    }

    suspend fun sendMessage(nodeId: String, message: ProtocolMessage): Result<Int> = runCatching {
        val payload = ProtocolCodec.encode(message)
        messageClient.sendMessage(nodeId, message.path, payload).await()
    }
}
