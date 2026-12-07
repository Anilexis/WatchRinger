package com.watchringer.phone.wear

import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.watchringer.core.ProtocolCodec
import com.watchringer.phone.WatchRingerApp

class PhoneWearListenerService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        val app = application as? WatchRingerApp ?: return
        val decoded = ProtocolCodec.decode(messageEvent.path, messageEvent.data) ?: return
        app.coordinator.onIncomingWearMessage(messageEvent.sourceNodeId, decoded)
    }

    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        val app = application as? WatchRingerApp ?: return
        app.coordinator.onCapabilityChanged(capabilityInfo.nodes.map { it.id to it.isNearby })
    }
}
