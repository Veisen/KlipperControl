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

class CarMacrosScreen(carContext: CarContext) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val macros = PrinterSession.moonraker.state.value.macros
        val listBuilder = ItemList.Builder()

        if (macros.isEmpty()) {
            listBuilder.setNoItemsMessage("Žádná Klipper makra nenalezena")
        } else {
            // Car App Library omezuje počet položek v jednom seznamu (typicky max 6 za jízdy na některých hostech)
            macros.take(6).forEach { macro ->
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(macro)
                        .addText("Spustit makro")
                        .setOnClickListener {
                            PrinterSession.moonraker.sendGcode(macro)
                            CarToast.makeText(carContext, "Spuštěno: $macro", CarToast.LENGTH_SHORT).show()
                        }
                        .build()
                )
            }
        }

        return ListTemplate.Builder()
            .setTitle("Makra & Rychlost")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}
