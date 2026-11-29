package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template

class CarConfirmScreen(
    carContext: CarContext,
    private val title: String,
    private val message: String,
    private val confirmLabel: String,
    private val isDanger: Boolean = false,
    private val onConfirm: () -> Unit
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        return MessageTemplate.Builder(message)
            .setTitle(title)
            .setHeaderAction(Action.BACK)
            .addAction(
                Action.Builder()
                    .setTitle(confirmLabel)
                    .setBackgroundColor(if (isDanger) CarColor.RED else CarColor.PRIMARY)
                    .setOnClickListener {
                        onConfirm()
                        screenManager.pop()
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle("Zpět")
                    .setOnClickListener {
                        screenManager.pop()
                    }
                    .build()
            )
            .build()
    }
}
