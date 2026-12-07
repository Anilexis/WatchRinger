package com.watchringer.wear.wear

import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.watchringer.core.ProtocolCodec
import com.watchringer.wear.WatchWearApp

class WatchWearListenerService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        val app = application as? WatchWearApp ?: return
        val decoded = ProtocolCodec.decode(messageEvent.path, messageEvent.data) ?: return
        app.coordinator.onIncomingPhoneMessage(messageEvent.sourceNodeId, decoded)
    }

    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        val app = application as? WatchWearApp ?: return
        app.coordinator.refreshPhoneNode()
    }
}
