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
            if (activeProfile != null && activeProfile.remoteUrl.isNotBlank()) {
                val curMode = if (activeProfile.useRemote) "Cloudflare (Remote)" else "LAN (${activeProfile.host})"
                add(
                    Row.Builder()
                        .setTitle("Přepnout režim LAN ↔ Cloudflare")
                        .addText("Aktuální pro ${activeProfile.name}: $curMode")
                        .setOnClickListener {
                            val updated = CarPrinterHelper.toggleRemoteMode(carContext, activeProfile.id)
                            val label = if (updated?.useRemote == true) "Cloudflare" else "LAN"
                            CarToast.makeText(carContext, "Režim: $label", CarToast.LENGTH_SHORT).show()
                            invalidate()
                        }
                        .build()
                )
            }

            profiles.forEach { profile ->
                val isActive = profile.id == activeId
                val modeLabel = if (profile.useRemote && profile.remoteUrl.isNotBlank()) {
                    "Cloudflare (${profile.remoteUrl.removePrefix("https://").removePrefix("http://")})"
                } else {
                    "LAN (${profile.host}:${profile.port})"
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
