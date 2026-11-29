package cz.klipper.klippercontrol.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.wear.compose.foundation.LocalAmbientModeManager
import androidx.wear.compose.foundation.rememberAmbientModeManager
import cz.klipper.klippercontrol.wear.data.WearRepository
import cz.klipper.klippercontrol.wear.ui.KlipperWearApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WearRepository.init(this)

        setContent {
            val ambientModeManager = rememberAmbientModeManager()
            CompositionLocalProvider(LocalAmbientModeManager provides ambientModeManager) {
                KlipperWearApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        WearRepository.requestSyncFromPhone(this)
    }
}
