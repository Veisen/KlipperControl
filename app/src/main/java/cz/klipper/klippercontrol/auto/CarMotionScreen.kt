package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import cz.klipper.klippercontrol.PrinterSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

class CarMotionScreen(carContext: CarContext) : Screen(carContext) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var lastInvalidateMs: Long = 0L
    private var page: Int = 0

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                observeJob?.cancel()
                observeJob = scope.launch {
                    PrinterSession.moonraker.state.collect {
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

    private fun runSafeMotion(printingBlocked: Boolean, action: () -> Unit, toastMsg: String) {
        val st = PrinterSession.moonraker.state.value
        if (printingBlocked && (st.printState == "printing" || st.printState == "paused")) {
            CarToast.makeText(carContext, "Nelze během tisku", CarToast.LENGTH_SHORT).show()
            return
        }
        action()
        CarToast.makeText(carContext, toastMsg, CarToast.LENGTH_SHORT).show()
    }

    override fun onGetTemplate(): Template {
        val st = PrinterSession.moonraker.state.value
        val posStr = if (st.toolheadX != null && st.toolheadY != null && st.toolheadZ != null) {
            String.format(Locale.US, "X:%.1f Y:%.1f Z:%.2f", st.toolheadX, st.toolheadY, st.toolheadZ)
        } else {
            "Pozice neznámá"
        }
        val homedStr = if (st.homedAxes.isBlank()) "Nehomed" else "Homed: ${st.homedAxes.uppercase()}"

        val rows = listOf(
            Row.Builder()
                .setTitle("Home vše (G28)")
                .addText("$homedStr • $posStr")
                .setOnClickListener {
                    runSafeMotion(true, { PrinterSession.moonraker.home("") }, "Odesláno G28")
                }
                .build(),
            Row.Builder()
                .setTitle("Home X / Y / Z jednotlivě")
                .addText("Odeslat G28 X Y")
                .setOnClickListener {
                    runSafeMotion(true, { PrinterSession.moonraker.home("X Y") }, "Odesláno G28 X Y")
                }
                .build(),
            Row.Builder()
                .setTitle("Motory OFF (M84)")
                .addText("Uvolní všechny krokové motory")
                .setOnClickListener {
                    runSafeMotion(true, { PrinterSession.moonraker.motorsOff() }, "Motory vypnuty (M84)")
                }
                .build(),
            Row.Builder()
                .setTitle("Posun Z +5 mm (stůl dolů / tryska nahoru)")
                .addText(posStr)
                .setOnClickListener {
                    runSafeMotion(true, { PrinterSession.moonraker.jog("Z", 5f, 1200) }, "Z +5 mm")
                }
                .build(),
            Row.Builder()
                .setTitle("Posun Z -5 mm")
                .addText(posStr)
                .setOnClickListener {
                    runSafeMotion(true, { PrinterSession.moonraker.jog("Z", -5f, 1200) }, "Z -5 mm")
                }
                .build(),
            Row.Builder()
                .setTitle("Posun X +10 mm / Y +10 mm")
                .setOnClickListener {
                    runSafeMotion(true, {
                        PrinterSession.moonraker.jog("X", 10f, 6000)
                        PrinterSession.moonraker.jog("Y", 10f, 6000)
                    }, "X +10, Y +10 mm")
                }
                .build(),
            Row.Builder()
                .setTitle("Posun X -10 mm / Y -10 mm")
                .setOnClickListener {
                    runSafeMotion(true, {
                        PrinterSession.moonraker.jog("X", -10f, 6000)
                        PrinterSession.moonraker.jog("Y", -10f, 6000)
                    }, "X -10, Y -10 mm")
                }
                .build(),
            Row.Builder()
                .setTitle("Kalibrace podložky (BED_MESH_CALIBRATE)")
                .setBrowsable(true)
                .setOnClickListener {
                    val isPrint = st.printState == "printing" || st.printState == "paused"
                    if (isPrint) {
                        CarToast.makeText(carContext, "Nelze během tisku", CarToast.LENGTH_SHORT).show()
                    } else {
                        screenManager.push(
                            CarConfirmScreen(
                                carContext = carContext,
                                title = "Kalibrovat Bed Mesh?",
                                message = "Spustí BED_MESH_CALIBRATE na tiskárně.",
                                confirmLabel = "Spustit",
                                isDanger = false
                            ) {
                                PrinterSession.moonraker.bedMeshCalibrate()
                                CarToast.makeText(carContext, "Bed Mesh spuštěn", CarToast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
                .build(),
            Row.Builder()
                .setTitle("Uložit konfiguraci (SAVE_CONFIG)")
                .setBrowsable(true)
                .setOnClickListener {
                    screenManager.push(
                        CarConfirmScreen(
                            carContext = carContext,
                            title = "Uložit konfiguraci?",
                            message = "Odeslat SAVE_CONFIG (restartuje Klipper).",
                            confirmLabel = "SAVE_CONFIG",
                            isDanger = false
                        ) {
                            PrinterSession.moonraker.saveConfig()
                            CarToast.makeText(carContext, "Odesláno SAVE_CONFIG", CarToast.LENGTH_SHORT).show()
                        }
                    )
                }
                .build()
        )

        return ListTemplate.Builder()
            .setTitle("Pohyb os & Kalibrace")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Žádné příkazy pohybu",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}
