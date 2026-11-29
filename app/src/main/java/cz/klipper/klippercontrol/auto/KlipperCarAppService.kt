package cz.klipper.klippercontrol.auto

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator

class KlipperCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }
    }

    override fun onCreateSession(sessionInfo: SessionInfo): Session {
        return KlipperCarSession()
    }
}

class KlipperCarSession : Session() {

    override fun onCreateScreen(intent: Intent): Screen {
        CarPrinterHelper.ensureSessionInitialized(carContext)
        CarMediaBridge.syncFromPrefs(carContext)
        return CarDashboardScreen(carContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        CarPrinterHelper.ensureSessionInitialized(carContext)
    }
}
