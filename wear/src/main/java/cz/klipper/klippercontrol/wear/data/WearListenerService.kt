package cz.klipper.klippercontrol.wear.data

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

class WearListenerService : WearableListenerService() {

    override fun onCreate() {
        super.onCreate()
        WearRepository.init(this)
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        super.onDataChanged(dataEvents)
        dataEvents.use { buffer ->
            for (event in buffer) {
                if (event.type == DataEvent.TYPE_CHANGED) {
                    val path = event.dataItem.uri.path
                    val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                    when (path) {
                        "/klipper/config" -> {
                            WearRepository.updateConfigFromPhone(
                                this,
                                dataMap.getString("profiles_json"),
                                dataMap.getString("active_profile_id")
                            )
                        }
                        "/klipper/state" -> {
                            WearRepository.updatePhoneSnapshot(
                                this,
                                dataMap.getString("state_json")
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        if (messageEvent.path == "/klipper/state") {
            val json = messageEvent.data.toString(Charsets.UTF_8)
            WearRepository.updatePhoneSnapshot(this, json)
        }
    }
}
