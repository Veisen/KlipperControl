package cz.klipper.klippercontrol.auto

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator
import cz.klipper.klippercontrol.CrashLogger

class KlipperCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(sessionInfo: SessionInfo): Session {
        return KlipperCarSession()
    }
}

class KlipperCarSession : Session() {

    override fun onCreateScreen(intent: Intent): Screen {
        CrashLogger.install(carContext.applicationContext)
        CarPrinterHelper.ensureSessionInitialized(carContext)
        CarMediaBridge.syncFromPrefs(carContext)
        return CarFullAppScreen(carContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        CarPrinterHelper.ensureSessionInitialized(carContext)
    }
}
