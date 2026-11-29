package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.loadProfiles

class CarPrinterListScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val profiles = loadProfiles(carContext)
        val activeId = PrinterSession.currentProfileId
        val listBuilder = ItemList.Builder()

        profiles.take(6).forEach { profile ->
            val isActive = profile.id == activeId
            val modeLabel = if (profile.useRemote && profile.remoteUrl.isNotBlank()) {
                "Cloudflare (${profile.remoteUrl.removePrefix("https://").removePrefix("http://")})"
            } else {
                "LAN (${profile.host}:${profile.port})"
            }
            listBuilder.addItem(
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

        return ListTemplate.Builder()
            .setTitle("Výběr tiskárny")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}
