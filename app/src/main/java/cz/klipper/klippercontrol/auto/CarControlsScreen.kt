package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.model.Toggle
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import cz.klipper.klippercontrol.PrinterSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Locale

class CarControlsScreen(carContext: CarContext) : Screen(carContext) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var lastInvalidateMs: Long = 0L

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                observeJob?.cancel()
                observeJob = scope.launch {
                    combine(
                        PrinterSession.moonraker.state,
                        PrinterSession.powerController.state,
                        PrinterSession.autoPowerOff
                    ) { _, _, _ -> Unit }.collect {
                        val now = System.currentTimeMillis()
                        if (now - lastInvalidateMs >= 1500L) {
                            lastInvalidateMs = now
                            invalidate()
                        }
                    }
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                observeJob?.cancel()
                observeJob = null
            }

            override fun onDestroy(owner: LifecycleOwner) {
                scope.cancel()
            }
        })
    }

    override fun onGetTemplate(): Template {
        val st = PrinterSession.moonraker.state.value
        val power = PrinterSession.powerController.state.value
        val autoOff = PrinterSession.autoPowerOff.value
        val listBuilder = ItemList.Builder()

        // 1. Tiskové akce
        if (st.printState == "printing") {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("Pozastavit tisk")
                    .addText(st.filename.substringAfterLast("/").ifBlank { "Aktivní tisk" })
                    .setOnClickListener {
                        PrinterSession.moonraker.pausePrint()
                        CarToast.makeText(carContext, "Pozastavuji tisk...", CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )
        } else if (st.printState == "paused") {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("Pokračovat v tisku")
                    .addText(st.filename.substringAfterLast("/").ifBlank { "Pozastaveno" })
                    .setOnClickListener {
                        PrinterSession.moonraker.resumePrint()
                        CarToast.makeText(carContext, "Obnovuji tisk...", CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )
        }

        if (st.printState == "printing" || st.printState == "paused") {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("Zrušit tisk")
                    .addText("Vyžaduje potvrzení")
                    .setBrowsable(true)
                    .setOnClickListener {
                        screenManager.push(
                            CarConfirmScreen(
                                carContext = carContext,
                                title = "Zrušit aktuální tisk?",
                                message = "Tisk souboru ${st.filename.substringAfterLast("/").ifBlank { "—" }} bude nenávratně zastaven.",
                                confirmLabel = "Zrušit tisk",
                                isDanger = true
                            ) {
                                PrinterSession.moonraker.cancelPrint()
                                CarToast.makeText(carContext, "Tisk zrušen", CarToast.LENGTH_SHORT).show()
                            }
                        )
                    }
                    .build()
            )
        }

        // 2. Světla (max 2 položky přímo, zbytek šetříme pro limit seznamu)
        st.lights.take(2).forEach { light ->
            val isOn = light.brightness > 0.05f
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(light.label)
                    .addText(if (isOn) "Zapnuto" else "Vypnuto")
                    .setToggle(
                        Toggle.Builder { checked ->
                            PrinterSession.moonraker.setLightBrightness(light, if (checked) 1f else 0f)
                        }.setChecked(isOn).build()
                    )
                    .build()
            )
        }

        // 3. Zásuvka & Auto-OFF
        if (power.configured) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("Napájení zásuvky")
                    .addText(
                        if (power.online) {
                            String.format(Locale.US, "%s • %.0f W", if (power.isOn) "Zapnuto" else "Vypnuto", power.powerW)
                        } else {
                            "Offline"
                        }
                    )
                    .setToggle(
                        Toggle.Builder { checked ->
                            PrinterSession.powerController.setPower(checked)
                        }.setChecked(power.isOn).build()
                    )
                    .build()
            )

            listBuilder.addItem(
                Row.Builder()
                    .setTitle("Auto-OFF po tisku")
                    .addText("Vypne po zchladnutí pod 50 °C")
                    .setToggle(
                        Toggle.Builder { checked ->
                            PrinterSession.setAutoPowerOff(checked)
                        }.setChecked(autoOff).build()
                    )
                    .build()
            )
        }

        // 4. Rychlost / Pohyb / Ohřevy
        listBuilder.addItem(
            Row.Builder()
                .setTitle("Domů všechny osy (G28)")
                .setOnClickListener {
                    PrinterSession.moonraker.home()
                    CarToast.makeText(carContext, "Odesláno G28", CarToast.LENGTH_SHORT).show()
                }
                .build()
        )

        listBuilder.addItem(
            Row.Builder()
                .setTitle("Vypnout všechny ohřevy")
                .setOnClickListener {
                    PrinterSession.moonraker.cooldownAll()
                    CarToast.makeText(carContext, "Ohřevy vypnuty", CarToast.LENGTH_SHORT).show()
                }
                .build()
        )

        listBuilder.addItem(
            Row.Builder()
                .setTitle("Nouzové zastavení (M112)")
                .addText("Okamžitě zastaví tiskárnu")
                .setBrowsable(true)
                .setOnClickListener {
                    screenManager.push(
                        CarConfirmScreen(
                            carContext = carContext,
                            title = "Nouzové zastavení (M112)?",
                            message = "Okamžitě odpojí motory i ohřevy Klipperu.",
                            confirmLabel = "STOP (M112)",
                            isDanger = true
                        ) {
                            PrinterSession.moonraker.emergencyStop()
                            CarToast.makeText(carContext, "Nouzové zastavení odesláno", CarToast.LENGTH_SHORT).show()
                        }
                    )
                }
                .build()
        )

        return ListTemplate.Builder()
            .setTitle("Ovládání tiskárny")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}
