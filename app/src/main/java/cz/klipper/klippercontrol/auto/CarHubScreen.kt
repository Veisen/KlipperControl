package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import cz.klipper.klippercontrol.PrinterSession
import java.util.Locale

class CarHubScreen(carContext: CarContext) : Screen(carContext) {
    private var page: Int = 0

    override fun onGetTemplate(): Template {
        val st = PrinterSession.moonraker.state.value
        val profile = CarPrinterHelper.activeProfile(carContext)
        val camsCount = CarSnapshotHelper.availableCameras(st, profile).size

        val rows = listOf(
            Row.Builder()
                .setTitle("Kamera (Snapshot)")
                .addText(if (camsCount > 1) "$camsCount kamer • Živý snímek + auto-refresh" else "Živý JPEG snímek + auto-refresh")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarCameraScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Hlavy & Filamenty (${st.toolheads.size})")
                .addText("Materiál, barvy, předehřev, zavést/vysunout")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarHeadsScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Teploty & Ohřevy")
                .addText(CarPrinterHelper.formatTempsSummary(st))
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarTempsScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Ventilátory & Světla")
                .addText("${st.fans.size} ventilátorů • ${st.lights.size} světel")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarFansLightsScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Live Tuning & Exclude Object")
                .addText(String.format(Locale.US, "Rychlost %d%% • Průtok %d%% • Z %+.2f mm", st.speedFactor, st.extrudeFactor, st.zOffset))
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarTuningScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Soubory (G-code)")
                .addText("Procházet a spustit tisk")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarFilesScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Pohyb os & Kalibrace")
                .addText("Home G28, krokování X/Y/Z, motory OFF, Bed Mesh")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarMotionScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Makra (${st.macros.size})")
                .addText("Spuštění Klipper maker")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarMacrosScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Konzole & Systém")
                .addText("Log Klipperu, Firmware/Klipper Restart, Reboot")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarConsoleScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Flotila tiskáren")
                .addText("Přehled všech tiskáren a přepínání")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarFleetScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Výběr tiskárny & LAN / CF")
                .addText("Přepnout LAN ↔ Cloudflare nebo změnit profil")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarPrinterListScreen(carContext)) }
                .build(),
            Row.Builder()
                .setTitle("Historie & Spotřeba")
                .addText("Dokončené tisky a měsíční náklady v kWh")
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(CarHistoryScreen(carContext)) }
                .build()
        )

        return ListTemplate.Builder()
            .setTitle("${profile?.name?.ifBlank { "Klipper" } ?: "KlipperControl"} • Menu")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Prázdné menu",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}
