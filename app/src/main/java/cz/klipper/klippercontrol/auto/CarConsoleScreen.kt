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

class CarConsoleScreen(carContext: CarContext) : Screen(carContext) {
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

    override fun onGetTemplate(): Template {
        val st = PrinterSession.moonraker.state.value
        val rows = buildList {
            if (st.klippyState.lowercase() != "ready" && st.klippyState.isNotBlank()) {
                add(
                    Row.Builder()
                        .setTitle("Klipper: ${st.klippyState.uppercase()}")
                        .addText(st.klippyMessage.lineSequence().firstOrNull().orEmpty().ifBlank { "Vyžaduje restart" })
                        .build()
                )
            }

            add(
                Row.Builder()
                    .setTitle("Firmware Restart")
                    .addText("Restartuje firmware MCU")
                    .setBrowsable(true)
                    .setOnClickListener {
                        screenManager.push(
                            CarConfirmScreen(
                                carContext = carContext,
                                title = "Firmware Restart?",
                                message = "Restartuje Klipper i připojené desky MCU.",
                                confirmLabel = "Restart FW",
                                isDanger = true
                            ) {
                                PrinterSession.moonraker.firmwareRestart()
                                CarToast.makeText(carContext, "Firmware Restart odeslán", CarToast.LENGTH_SHORT).show()
                            }
                        )
                    }
                    .build()
            )

            add(
                Row.Builder()
                    .setTitle("Restart Klipper")
                    .addText("Restartuje službu Klipperu")
                    .setBrowsable(true)
                    .setOnClickListener {
                        screenManager.push(
                            CarConfirmScreen(
                                carContext = carContext,
                                title = "Restart Klipper?",
                                message = "Restartuje Klipper na tiskárně.",
                                confirmLabel = "Restart",
                                isDanger = true
                            ) {
                                PrinterSession.moonraker.restartKlipper()
                                CarToast.makeText(carContext, "Klipper Restart odeslán", CarToast.LENGTH_SHORT).show()
                            }
                        )
                    }
                    .build()
            )

            add(
                Row.Builder()
                    .setTitle("Restart hosta (Linux)")
                    .addText("Rebootuje celý počítač tiskárny")
                    .setBrowsable(true)
                    .setOnClickListener {
                        screenManager.push(
                            CarConfirmScreen(
                                carContext = carContext,
                                title = "Rebootovat hosta?",
                                message = "Restartuje operační systém tiskárny.",
                                confirmLabel = "Reboot",
                                isDanger = true
                            ) {
                                PrinterSession.moonraker.rebootHost()
                                CarToast.makeText(carContext, "Reboot odeslán", CarToast.LENGTH_SHORT).show()
                            }
                        )
                    }
                    .build()
            )

            st.consoleLog.takeLast(15).reversed().forEach { entry ->
                add(
                    Row.Builder()
                        .setTitle(if (entry.isCommand) "Příkaz" else "Klipper")
                        .addText(entry.text.take(120))
                        .build()
                )
            }
        }

        return ListTemplate.Builder()
            .setTitle("Konzole & Systém")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Konzole je prázdná",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}
