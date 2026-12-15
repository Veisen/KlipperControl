package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Locale

class CarDashboardScreen(carContext: CarContext) : Screen(carContext) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var lastInvalidateMs: Long = 0L
    private var lastPrintState: String = ""
    private var lastConnected: Boolean = false
    private var lastProfileId: String = ""

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                CarPrinterHelper.ensureSessionInitialized(carContext)
                startObserving()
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

    private fun startObserving() {
        observeJob?.cancel()
        observeJob = scope.launch {
            combine(
                PrinterSession.moonraker.state,
                PrinterSession.powerController.state,
                PrinterSession.autoPowerOff
            ) { st, power, autoOff ->
                Triple(st, power, autoOff)
            }.collect { (st, _, _) ->
                val now = System.currentTimeMillis()
                val importantChange = st.printState != lastPrintState ||
                    st.connected != lastConnected ||
                    PrinterSession.currentProfileId != lastProfileId
                if (importantChange || now - lastInvalidateMs >= 1500L) {
                    lastInvalidateMs = now
                    lastPrintState = st.printState
                    lastConnected = st.connected
                    lastProfileId = PrinterSession.currentProfileId
                    invalidate()
                }
            }
        }
    }

    override fun onGetTemplate(): Template {
        val st = PrinterSession.moonraker.state.value
        val power = PrinterSession.powerController.state.value
        val autoOff = PrinterSession.autoPowerOff.value
        val profile = CarPrinterHelper.activeProfile(carContext)
        val profileName = profile?.name?.ifBlank { "Klipper" } ?: "KlipperControl"
        val modeTag = when {
            profile?.isSnapmakerCloud == true -> "SM Cloud"
            profile != null && profile.useRemote && profile.remoteUrl.isNotBlank() -> "CF"
            else -> "LAN"
        }
        val pct = (st.progress * 100f).toInt().coerceIn(0, 100)
        val fileShort = st.filename.substringAfterLast("/").ifBlank { "—" }

        val paneBuilder = Pane.Builder()

        // Klipper error řádek pokud není ready
        val kState = st.klippyState.lowercase()
        if (st.connected && kState.isNotBlank() && kState != "ready") {
            paneBuilder.addRow(
                Row.Builder()
                    .setTitle("Klipper: ${st.klippyState.uppercase()}")
                    .addText(st.klippyMessage.lineSequence().firstOrNull().orEmpty().ifBlank { "Otevři Menu → Konzole pro restart" })
                    .build()
            )
        }

        // Řádek 1: Stav & Průběh & Soubor
        val statusTitle = when {
            !st.connected -> "Odpojeno ($modeTag)"
            st.printState == "printing" -> "Tisk: $pct % • $fileShort"
            st.printState == "paused" -> "Pozastaveno: $pct % • $fileShort"
            st.printState == "complete" -> "Dokončeno ($pct %) • $fileShort"
            st.printState == "error" -> "Chyba tisku • $fileShort"
            else -> "${CarPrinterHelper.localizedStateLabel(st)} ($modeTag)"
        }
        val remSec = CarPrinterHelper.computeRemainingSeconds(st)
        val statusLine2 = when {
            !st.connected -> st.statusText.ifBlank { "Zkontroluj připojení" }
            st.printState == "printing" || st.printState == "paused" -> buildString {
                append("Čas: ${CarPrinterHelper.formatDuration(st.printDurationSec)}")
                if (remSec != null) append(" • Zbývá ~${CarPrinterHelper.formatDuration(remSec)}")
                if (st.totalLayers > 0) append(" • Vrstva ${st.currentLayer}/${st.totalLayers}")
            }
            st.printMessage.isNotBlank() -> st.printMessage
            else -> "Připraveno k tisku"
        }
        paneBuilder.addRow(
            Row.Builder()
                .setTitle(statusTitle)
                .addText(statusLine2)
                .build()
        )

        // Řádek 2: Teploty
        paneBuilder.addRow(
            Row.Builder()
                .setTitle("Teploty")
                .addText(CarPrinterHelper.formatTempsSummary(st))
                .build()
        )

        // Řádek 3: Rychlost, Průtok, Z & Napájení (pokud není chybový řádek, aby max 4 řádky)
        if (!(st.connected && kState.isNotBlank() && kState != "ready")) {
            val tuningLine = buildString {
                append("Rychlost ${st.speedFactor}% • Průtok ${st.extrudeFactor}%")
                append(String.format(Locale.US, " • Z %+.2f mm", st.zOffset))
                if (power.configured && power.online) {
                    val watts = String.format(Locale.US, "%.0f W", power.powerW)
                    append(" • Zásuvka ${if (power.isOn) "ON" else "OFF"} ($watts)")
                }
                if (autoOff) append(" • Auto-OFF")
            }
            paneBuilder.addRow(
                Row.Builder()
                    .setTitle("Ladění & Energie")
                    .addText(tuningLine)
                    .build()
            )
        }

        // Kontextové primární tlačítko (max 2 tlačítka v Pane)
        val primaryAction = when {
            !st.connected -> Action.Builder()
                .setTitle("Znovu připojit")
                .setBackgroundColor(CarColor.PRIMARY)
                .setOnClickListener {
                    CarPrinterHelper.ensureSessionInitialized(carContext)
                    invalidate()
                }
                .build()

            st.printState == "printing" -> Action.Builder()
                .setTitle("Pozastavit")
                .setBackgroundColor(CarColor.PRIMARY)
                .setOnClickListener {
                    PrinterSession.moonraker.pausePrint()
                    invalidate()
                }
                .build()

            st.printState == "paused" -> Action.Builder()
                .setTitle("Pokračovat")
                .setBackgroundColor(CarColor.GREEN)
                .setOnClickListener {
                    PrinterSession.moonraker.resumePrint()
                    invalidate()
                }
                .build()

            else -> Action.Builder()
                .setTitle("Domů (G28)")
                .setBackgroundColor(CarColor.PRIMARY)
                .setOnClickListener {
                    PrinterSession.moonraker.home()
                    invalidate()
                }
                .build()
        }

        val controlsAction = Action.Builder()
            .setTitle("Ovládání")
            .setOnClickListener {
                screenManager.push(CarControlsScreen(carContext))
            }
            .build()

        paneBuilder.addAction(primaryAction)
        paneBuilder.addAction(controlsAction)

        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle("Kamera")
                    .setOnClickListener {
                        screenManager.push(CarCameraScreen(carContext))
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle("Menu")
                    .setOnClickListener {
                        screenManager.push(CarHubScreen(carContext))
                    }
                    .build()
            )
            .build()

        return PaneTemplate.Builder(paneBuilder.build())
            .setTitle(profileName)
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(actionStrip)
            .build()
    }
}
