package com.watchringer.phone.wear

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import com.watchringer.core.ProtocolCodec
import com.watchringer.core.ProtocolConstants
import com.watchringer.core.ProtocolMessage
import kotlinx.coroutines.tasks.await

data class DiscoveredWatchNode(
    val id: String,
    val displayName: String,
    val isNearby: Boolean,
    val hasSensorCapability: Boolean
)

/**
 * Wear OS Data Layer transport wrapper using MessageClient and CapabilityClient.
 * Explicitly exposes [DiscoveredWatchNode.isNearby] so cloud-only reachability is never mistaken for HFP readiness.
 */
class WearDataLayerClient(context: Context) {
    private val capabilityClient = Wearable.getCapabilityClient(context)
    private val nodeClient = Wearable.getNodeClient(context)
    private val messageClient = Wearable.getMessageClient(context)

    suspend fun discoverWatchNodes(): Result<List<DiscoveredWatchNode>> = runCatching {
        val capInfo = capabilityClient
            .getCapability(ProtocolConstants.CAPABILITY_WATCH_SENSOR, CapabilityClient.FILTER_ALL)
            .await()
        val capNodes = capInfo.nodes.associateBy { it.id }
        val connectedNodes = nodeClient.connectedNodes.await()

        val merged = LinkedHashMap<String, DiscoveredWatchNode>()
        for (node in capNodes.values) {
            merged[node.id] = DiscoveredWatchNode(
                id = node.id,
                displayName = node.displayName.ifBlank { "Wear OS часы" },
                isNearby = node.isNearby,
                hasSensorCapability = true
            )
        }
        for (node in connectedNodes) {
            if (!merged.containsKey(node.id)) {
                merged[node.id] = DiscoveredWatchNode(
                    id = node.id,
                    displayName = node.displayName.ifBlank { "Wear OS узел" },
                    isNearby = node.isNearby,
                    hasSensorCapability = false
                )
            }
        }
        merged.values.sortedWith(
            compareByDescending<DiscoveredWatchNode> { it.hasSensorCapability }
                .thenByDescending { it.isNearby }
                .thenBy { it.displayName }
        )
    }

    suspend fun sendMessage(nodeId: String, message: ProtocolMessage): Result<Int> = runCatching {
        val bytes = ProtocolCodec.encode(message)
        messageClient.sendMessage(nodeId, message.path, bytes).await()
    }
}
