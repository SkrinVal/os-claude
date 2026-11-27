package app.orbit.wear

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class WatchListener : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        PhoneLink.onMessage(this, event.path, event.data, event.sourceNodeId)
    }
}
