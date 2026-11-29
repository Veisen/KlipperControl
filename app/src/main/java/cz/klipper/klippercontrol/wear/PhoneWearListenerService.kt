package cz.klipper.klippercontrol.wear

import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.auto.CarPrinterHelper
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONObject

class PhoneWearListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        super.onMessageReceived(messageEvent)
        val payload = messageEvent.data.toString(Charsets.UTF_8)

        when (messageEvent.path) {
            "/klipper/request_sync" -> {
                CarPrinterHelper.ensureSessionInitialized(this)
                PhoneWearSyncManager.syncConfig(this)
                PhoneWearSyncManager.pushStateToWatches(this, force = true)
            }

            "/klipper/request_state" -> {
                CarPrinterHelper.ensureSessionInitialized(this)
                PhoneWearSyncManager.pushStateToWatches(this, force = true)
            }

            "/klipper/select_profile" -> {
                val profileId = payload.trim()
                if (profileId.isNotBlank()) {
                    CarPrinterHelper.switchProfile(this, profileId)
                    PhoneWearSyncManager.pushStateToWatches(this, force = true)
                }
            }

            "/klipper/command" -> {
                CarPrinterHelper.ensureSessionInitialized(this)
                handleWatchCommand(payload)
                PhoneWearSyncManager.pushStateToWatches(this, force = true)
            }
        }
    }

    private fun handleWatchCommand(rawJson: String) {
        try {
            val obj = JSONObject(rawJson)
            val action = obj.optString("action", "")
            val moonraker = PrinterSession.moonraker

            when (action) {
                "pause" -> moonraker.pausePrint()
                "resume" -> moonraker.resumePrint()
                "cancel" -> moonraker.cancelPrint()
                "emergency_stop" -> moonraker.emergencyStop()
                "home" -> moonraker.home()
                "cooldown" -> moonraker.cooldownAll()
                "set_speed" -> {
                    val pct = obj.optInt("percent", 100)
                    moonraker.setSpeedFactor(pct)
                }
                "toggle_light" -> {
                    val lightName = obj.optString("objectName", "")
                    val light = moonraker.state.value.lights.firstOrNull { it.objectName == lightName }
                    if (light != null) {
                        val next = if (light.brightness > 0.05f) 0f else 1f
                        moonraker.setLightBrightness(light, next)
                    }
                }
                "set_power" -> {
                    val on = obj.optBoolean("on", false)
                    PrinterSession.powerController.setPower(on)
                }
                "toggle_auto_off" -> {
                    PrinterSession.setAutoPowerOff(!PrinterSession.autoPowerOff.value)
                }
                "run_macro" -> {
                    val macro = obj.optString("macro", "").trim()
                    if (macro.isNotBlank()) {
                        moonraker.sendGcode(macro)
                    }
                }
            }
        } catch (_: Exception) { }
    }
}
