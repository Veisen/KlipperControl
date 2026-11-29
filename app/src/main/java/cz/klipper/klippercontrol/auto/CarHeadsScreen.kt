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
import cz.klipper.klippercontrol.FilamentSlotInfo
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.resolveFilamentSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

class CarHeadsScreen(carContext: CarContext) : Screen(carContext) {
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
        val localSlots = CarPrinterHelper.loadLocalFilamentSlots(carContext)

        val rows = st.toolheads.mapIndexed { idx, tool ->
            val slot = resolveFilamentSlot(tool, localSlots.getOrElse(idx) { FilamentSlotInfo() })
            val isActive = st.activeExtruder == tool.objectName
            val star = if (st.toolheads.size > 1 && isActive) " ★" else ""
            val sub = tool.filamentSubType?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            val rfid = if (tool.filamentOfficial) " • RFID" else ""
            val loaded = when (tool.filamentLoaded) {
                true -> " • Zavedeno"
                false -> " • Prázdné"
                null -> ""
            }
            val colorStr = String.format(Locale.US, "#%06X", slot.colorHex and 0xFFFFFFL)
            Row.Builder()
                .setTitle("${tool.label}$star • ${slot.material}$sub$rfid")
                .addText(
                    String.format(
                        Locale.US,
                        "%.0f° / %.0f°C • Preset %d°C • %s%s",
                        tool.temp,
                        tool.target,
                        slot.temp,
                        colorStr,
                        loaded
                    )
                )
                .setBrowsable(true)
                .setOnClickListener {
                    screenManager.push(CarHeadDetailScreen(carContext, tool.index))
                }
                .build()
        }

        return ListTemplate.Builder()
            .setTitle("Hlavy & Filamenty")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Žádné tiskové hlavy",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}

class CarHeadDetailScreen(
    carContext: CarContext,
    private val toolIndex: Int
) : Screen(carContext) {
    private var page: Int = 0

    override fun onGetTemplate(): Template {
        val st = PrinterSession.moonraker.state.value
        val tool = st.toolheads.firstOrNull { it.index == toolIndex }
            ?: st.toolheads.getOrNull(toolIndex)
            ?: st.toolheads.firstOrNull()
        val localSlots = CarPrinterHelper.loadLocalFilamentSlots(carContext)
        val slot = resolveFilamentSlot(tool, localSlots.getOrElse(toolIndex) { FilamentSlotInfo() })
        val objName = tool?.objectName ?: "extruder"
        val label = tool?.label ?: "T$toolIndex"

        val rows = buildList {
            if (st.toolheads.size > 1) {
                add(
                    Row.Builder()
                        .setTitle("Vybrat hlavu $label")
                        .addText("Aktivní: ${st.activeExtruder}")
                        .setOnClickListener {
                            PrinterSession.moonraker.selectToolhead(toolIndex)
                            CarToast.makeText(carContext, "Odesláno $label", CarToast.LENGTH_SHORT).show()
                        }
                        .build()
                )
            }

            add(
                Row.Builder()
                    .setTitle("Předehřát $label na ${slot.temp} °C (${slot.material})")
                    .addText(String.format(Locale.US, "Aktuálně %.0f° / %.0f°C", tool?.temp ?: 0.0, tool?.target ?: 0.0))
                    .setOnClickListener {
                        PrinterSession.moonraker.setToolheadTemp(objName, slot.temp)
                        CarToast.makeText(carContext, "$label → ${slot.temp} °C", CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )

            add(
                Row.Builder()
                    .setTitle("Vypnout ohřev $label (0 °C)")
                    .setOnClickListener {
                        PrinterSession.moonraker.setToolheadTemp(objName, 0)
                        CarToast.makeText(carContext, "$label → 0 °C", CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )

            add(
                Row.Builder()
                    .setTitle("Zavést filament (${slot.temp} °C)")
                    .addText("Ohřeje a vysune 60 mm")
                    .setOnClickListener {
                        PrinterSession.moonraker.loadFilament(toolIndex, slot.temp)
                        CarToast.makeText(carContext, "Zavádím filament $label...", CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )

            add(
                Row.Builder()
                    .setTitle("Vysunout filament (${slot.temp} °C)")
                    .addText("Ohřeje a vytáhne 60 mm")
                    .setOnClickListener {
                        PrinterSession.moonraker.unloadFilament(toolIndex, slot.temp)
                        CarToast.makeText(carContext, "Vysouvám filament $label...", CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )

            val editable = tool?.filamentEditable ?: true
            if (editable) {
                val carMaterialPresets = listOf(
                    "PLA" to 210,
                    "PETG" to 240,
                    "ABS" to 255,
                    "ASA" to 255,
                    "TPU" to 220,
                    "PC" to 275
                )
                carMaterialPresets.forEach { (mat, presetTemp) ->
                    add(
                        Row.Builder()
                            .setTitle("Nastavit materiál: $mat ($presetTemp °C)")
                            .addText(if (st.supportsPrinterFilamentConfig) "Zapíše do tiskárny" else "Uloží lokální slot")
                            .setOnClickListener {
                                val nextSlot = slot.copy(material = mat, temp = presetTemp)
                                CarPrinterHelper.saveLocalFilamentSlot(carContext, toolIndex, nextSlot)
                                if (st.supportsPrinterFilamentConfig) {
                                    PrinterSession.moonraker.setFilamentConfig(toolIndex, mat, slot.colorHex)
                                }
                                CarToast.makeText(carContext, "$label: $mat ($presetTemp °C)", CarToast.LENGTH_SHORT).show()
                                invalidate()
                            }
                            .build()
                    )
                }
            }
        }

        return ListTemplate.Builder()
            .setTitle("$label • ${slot.material}")
            .setHeaderAction(Action.BACK)
            .setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Žádné akce",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
            .build()
    }
}
