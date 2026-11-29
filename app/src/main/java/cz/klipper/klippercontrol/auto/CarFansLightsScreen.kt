package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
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
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class CarFansLightsScreen(carContext: CarContext) : Screen(carContext) {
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
            st.lights.forEach { light ->
                val isOn = light.brightness > 0.05f
                add(
                    Row.Builder()
                        .setTitle("Světlo: ${light.label}")
                        .addText(if (isOn) "Zapnuto (${(light.brightness * 100f).roundToInt()}%)" else "Vypnuto")
                        .setToggle(
                            Toggle.Builder { checked ->
                                PrinterSession.moonraker.setLightBrightness(light, if (checked) 1f else 0f)
                            }.setChecked(isOn).build()
                        )
                        .build()
                )
            }

            st.fans.forEach { fan ->
                val pct = (fan.speed * 100f).roundToInt().coerceIn(0, 100)
                val rpmText = fan.rpm?.let { r -> " • ${r.roundToInt()} RPM" }.orEmpty()
                if (fan.controllable) {
                    val nextSpeed = when {
                        pct < 25 -> 0.5f
                        pct < 85 -> 1.0f
                        else -> 0.0f
                    }
                    val nextPct = (nextSpeed * 100f).roundToInt()
                    add(
                        Row.Builder()
                            .setTitle("Ventilátor: ${fan.label}")
                            .addText("$pct%$rpmText • Klepnutím → $nextPct%")
                            .setOnClickListener {
                                PrinterSession.moonraker.setFanSpeed(fan, nextSpeed)
                                CarToast.makeText(carContext, "${fan.label} → $nextPct%", CarToast.LENGTH_SHORT).show()
                            }
                            .build()
                    )
                } else {
                    add(
                        Row.Builder()
                            .setTitle("Ventilátor: ${fan.label} (AUTO)")
                            .addText("$pct%$rpmText • Řízeno firmwarem")
                            .build()
                    )
                }
            }
        }

        return ListTemplate.Builder()
            .setTitle("Ventilátory & Světla")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Žádné ventilátory ani světla",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}
