package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import cz.klipper.klippercontrol.PrinterSession

class CarMacrosScreen(carContext: CarContext) : Screen(carContext) {
    private var page: Int = 0

    override fun onGetTemplate(): Template {
        val macros = PrinterSession.moonraker.state.value.macros
        val rows = macros.map { macro ->
            Row.Builder()
                .setTitle(macro)
                .addText("Spustit makro")
                .setOnClickListener {
                    PrinterSession.moonraker.sendGcode(macro)
                    CarToast.makeText(carContext, "Spuštěno: $macro", CarToast.LENGTH_SHORT).show()
                }
                .build()
        }

        return ListTemplate.Builder()
            .setTitle("Makra (${macros.size})")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Žádná Klipper makra nenalezena",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}
