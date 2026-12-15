package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.loadProfiles

class CarPrinterListScreen(carContext: CarContext) : Screen(carContext) {
    private var page: Int = 0

    override fun onGetTemplate(): Template {
        val profiles = loadProfiles(carContext)
        val activeId = PrinterSession.currentProfileId
        val activeProfile = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()

        val rows = buildList {
            val modes = activeProfile?.availableModes().orEmpty()
            if (activeProfile != null && modes.size > 1) {
                val curMode = when (activeProfile.connectionMode) {
                    cz.klipper.klippercontrol.PrinterConnectionMode.SNAPMAKER_CLOUD -> "Snapmaker Cloud"
                    cz.klipper.klippercontrol.PrinterConnectionMode.CF -> "Cloudflare (Remote)"
                    cz.klipper.klippercontrol.PrinterConnectionMode.LAN -> "LAN (${activeProfile.host})"
                }
                add(
                    Row.Builder()
                        .setTitle("Přepnout režim připojení")
                        .addText("Aktuální pro ${activeProfile.name}: $curMode")
                        .setOnClickListener {
                            val updated = CarPrinterHelper.toggleRemoteMode(carContext, activeProfile.id)
                            val label = when (updated?.connectionMode) {
                                cz.klipper.klippercontrol.PrinterConnectionMode.SNAPMAKER_CLOUD -> "Snapmaker Cloud"
                                cz.klipper.klippercontrol.PrinterConnectionMode.CF -> "Cloudflare"
                                else -> "LAN"
                            }
                            CarToast.makeText(carContext, "Režim: $label", CarToast.LENGTH_SHORT).show()
                            invalidate()
                        }
                        .build()
                )
            }

            profiles.forEach { profile ->
                val isActive = profile.id == activeId
                val modeLabel = when {
                    profile.isSnapmakerCloud -> "Snapmaker Cloud (${profile.snapmakerDeviceName.ifBlank { profile.snapmakerSn }})"
                    profile.useRemote && profile.remoteUrl.isNotBlank() ->
                        "Cloudflare (${profile.remoteUrl.removePrefix("https://").removePrefix("http://")})"
                    else -> "LAN (${profile.host}:${profile.port})"
                }
                add(
                    Row.Builder()
                        .setTitle(if (isActive) "● ${profile.name}" else profile.name)
                        .addText(if (isActive) "Aktivní • $modeLabel" else modeLabel)
                        .setOnClickListener {
                            CarPrinterHelper.switchProfile(carContext, profile.id)
                            CarToast.makeText(
                                carContext,
                                "Přepnuto na ${profile.name}",
                                CarToast.LENGTH_SHORT
                            ).show()
                            screenManager.pop()
                        }
                        .build()
                )
            }
        }

        return ListTemplate.Builder()
            .setTitle("Výběr tiskárny")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Žádné tiskárny",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}
