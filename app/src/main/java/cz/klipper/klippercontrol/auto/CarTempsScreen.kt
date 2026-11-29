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

class CarTempsScreen(carContext: CarContext) : Screen(carContext) {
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
        val activeTool = st.toolheads.firstOrNull { it.objectName == st.activeExtruder }
            ?: st.toolheads.firstOrNull()
        val extObj = activeTool?.objectName ?: "extruder"
        val extLabel = activeTool?.label ?: "T0"
        val curExtTarget = (activeTool?.target ?: 0.0).toInt()
        val curBedTarget = st.bedTarget.toInt()

        val rows = listOf(
            Row.Builder()
                .setTitle("Vypnout všechny ohřevy (Cooldown)")
                .addText(CarPrinterHelper.formatTempsSummary(st))
                .setOnClickListener {
                    PrinterSession.moonraker.cooldownAll()
                    CarToast.makeText(carContext, "Všechny ohřevy vypnuty", CarToast.LENGTH_SHORT).show()
                }
                .build(),
            Row.Builder()
                .setTitle("$extLabel: 210 °C (PLA)")
                .addText(String.format(Locale.US, "Aktuálně %.0f° / %d°C", activeTool?.temp ?: 0.0, curExtTarget))
                .setOnClickListener {
                    PrinterSession.moonraker.setToolheadTemp(extObj, 210)
                    CarToast.makeText(carContext, "$extLabel → 210 °C", CarToast.LENGTH_SHORT).show()
                }
                .build(),
            Row.Builder()
                .setTitle("$extLabel: 240 °C (PETG)")
                .setOnClickListener {
                    PrinterSession.moonraker.setToolheadTemp(extObj, 240)
                    CarToast.makeText(carContext, "$extLabel → 240 °C", CarToast.LENGTH_SHORT).show()
                }
                .build(),
            Row.Builder()
                .setTitle("$extLabel: 255 °C (ABS / ASA)")
                .setOnClickListener {
                    PrinterSession.moonraker.setToolheadTemp(extObj, 255)
                    CarToast.makeText(carContext, "$extLabel → 255 °C", CarToast.LENGTH_SHORT).show()
                }
                .build(),
            Row.Builder()
                .setTitle("$extLabel: +10 °C / -10 °C (teď $curExtTarget °C)")
                .addText("Zvýší o 10 °C (nebo vyber 0 °C v hlavách)")
                .setOnClickListener {
                    val next = (curExtTarget + 10).coerceIn(0, 320)
                    PrinterSession.moonraker.setToolheadTemp(extObj, next)
                    CarToast.makeText(carContext, "$extLabel → $next °C", CarToast.LENGTH_SHORT).show()
                }
                .build(),
            Row.Builder()
                .setTitle("Podložka: 60 °C (PLA)")
                .addText(String.format(Locale.US, "Aktuálně %.0f° / %d°C", st.bedTemp, curBedTarget))
                .setOnClickListener {
                    PrinterSession.moonraker.setBedTemp(60)
                    CarToast.makeText(carContext, "Podložka → 60 °C", CarToast.LENGTH_SHORT).show()
                }
                .build(),
            Row.Builder()
                .setTitle("Podložka: 80 °C (PETG)")
                .setOnClickListener {
                    PrinterSession.moonraker.setBedTemp(80)
                    CarToast.makeText(carContext, "Podložka → 80 °C", CarToast.LENGTH_SHORT).show()
                }
                .build(),
            Row.Builder()
                .setTitle("Podložka: 100 °C (ABS / ASA)")
                .setOnClickListener {
                    PrinterSession.moonraker.setBedTemp(100)
                    CarToast.makeText(carContext, "Podložka → 100 °C", CarToast.LENGTH_SHORT).show()
                }
                .build(),
            Row.Builder()
                .setTitle("Podložka: 0 °C (Vypnout)")
                .setOnClickListener {
                    PrinterSession.moonraker.setBedTemp(0)
                    CarToast.makeText(carContext, "Podložka → 0 °C", CarToast.LENGTH_SHORT).show()
                }
                .build()
        )

        return ListTemplate.Builder()
            .setTitle("Teploty & Ohřevy")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Žádné předvolby",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}
