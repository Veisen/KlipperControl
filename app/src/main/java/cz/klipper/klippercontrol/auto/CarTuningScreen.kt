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

class CarTuningScreen(carContext: CarContext) : Screen(carContext) {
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
        val zText = String.format(Locale.US, "%+.3f mm", st.zOffset)

        val rows = buildList {
            if (st.excludeObjects.isNotEmpty()) {
                val activeCount = st.excludeObjects.count { it.name !in st.excludedObjectNames }
                add(
                    Row.Builder()
                        .setTitle("Vynechat objekt (Exclude Object)")
                        .addText("Aktivní: $activeCount / ${st.excludeObjects.size} • Teď: ${st.currentObject ?: "—"}")
                        .setBrowsable(true)
                        .setOnClickListener {
                            screenManager.push(CarExcludeObjectScreen(carContext))
                        }
                        .build()
                )
            }

            add(
                Row.Builder()
                    .setTitle("Z-offset: -0.05 mm (blíž podložce)")
                    .addText("Aktuální Z-offset: $zText")
                    .setOnClickListener {
                        PrinterSession.moonraker.adjustZOffset(-0.05)
                        CarToast.makeText(carContext, "Z-offset -0.05 mm", CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )
            add(
                Row.Builder()
                    .setTitle("Z-offset: -0.01 mm")
                    .addText("Aktuální Z-offset: $zText")
                    .setOnClickListener {
                        PrinterSession.moonraker.adjustZOffset(-0.01)
                        CarToast.makeText(carContext, "Z-offset -0.01 mm", CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )
            add(
                Row.Builder()
                    .setTitle("Z-offset: +0.01 mm")
                    .addText("Aktuální Z-offset: $zText")
                    .setOnClickListener {
                        PrinterSession.moonraker.adjustZOffset(0.01)
                        CarToast.makeText(carContext, "Z-offset +0.01 mm", CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )
            add(
                Row.Builder()
                    .setTitle("Z-offset: +0.05 mm (dál od podložky)")
                    .addText("Aktuální Z-offset: $zText")
                    .setOnClickListener {
                        PrinterSession.moonraker.adjustZOffset(0.05)
                        CarToast.makeText(carContext, "Z-offset +0.05 mm", CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )

            listOf(50, 100, 125, 150).forEach { spd ->
                add(
                    Row.Builder()
                        .setTitle("Rychlost tisku: $spd%")
                        .addText("Aktuálně: ${st.speedFactor}%")
                        .setOnClickListener {
                            PrinterSession.moonraker.setSpeedFactor(spd)
                            CarToast.makeText(carContext, "Rychlost → $spd%", CarToast.LENGTH_SHORT).show()
                        }
                        .build()
                )
            }

            listOf(95, 100, 105).forEach { flw ->
                add(
                    Row.Builder()
                        .setTitle("Průtok filamentu: $flw%")
                        .addText("Aktuálně: ${st.extrudeFactor}%")
                        .setOnClickListener {
                            PrinterSession.moonraker.setExtrudeFactor(flw)
                            CarToast.makeText(carContext, "Průtok → $flw%", CarToast.LENGTH_SHORT).show()
                        }
                        .build()
                )
            }
        }

        return ListTemplate.Builder()
            .setTitle("Live Tuning")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Žádné ladění",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}

class CarExcludeObjectScreen(carContext: CarContext) : Screen(carContext) {
    private var page: Int = 0

    override fun onGetTemplate(): Template {
        val st = PrinterSession.moonraker.state.value
        val rows = st.excludeObjects.map { obj ->
            val excluded = obj.name in st.excludedObjectNames
            val isCurrent = obj.name == st.currentObject
            val subtitle = when {
                excluded -> "Již vynecháno"
                isCurrent -> "Právě se tiskne • Klepnutím vynechat"
                else -> "Aktivní • Klepnutím vynechat"
            }
            val builder = Row.Builder()
                .setTitle(obj.name)
                .addText(subtitle)
            if (!excluded) {
                builder.setBrowsable(true).setOnClickListener {
                    screenManager.push(
                        CarConfirmScreen(
                            carContext = carContext,
                            title = "Vynechat objekt?",
                            message = "Objekt '${obj.name}' se přestane tisknout po zbytek tohoto tisku.",
                            confirmLabel = "Vynechat",
                            isDanger = true
                        ) {
                            PrinterSession.moonraker.excludeObject(obj.name)
                            CarToast.makeText(carContext, "Vynecháno: ${obj.name}", CarToast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
            builder.build()
        }

        return ListTemplate.Builder()
            .setTitle("Vynechat objekt")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Žádné objekty v aktuálním tisku",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}
