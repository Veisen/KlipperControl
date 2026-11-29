package cz.klipper.klippercontrol.wear.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import cz.klipper.klippercontrol.wear.data.WearRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WearWidgetUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WearRepository.init(context)
                WearRepository.requestSyncFromPhone(context)
                KlipperWearWidget().triggerUpdateAll(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
