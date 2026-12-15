package cz.klipper.klippercontrol.auto

import android.graphics.Bitmap
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import cz.klipper.klippercontrol.PrinterSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CarCameraScreen(carContext: CarContext) : Screen(carContext) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var refreshJob: Job? = null
    private var camIndex: Int = 0
    private var latestBitmap: Bitmap? = null
    private var cameraName: String = "Kamera"
    private var cameraCount: Int = 0
    private var updatedAt: String = "Načítám..."
    private var errorText: String? = null
    private var autoRefreshEnabled: Boolean = true
    private var isFetching: Boolean = false

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                startLoop()
            }

            override fun onStop(owner: LifecycleOwner) {
                refreshJob?.cancel()
                refreshJob = null
                if (CarPrinterHelper.activeProfile(carContext)?.isSnapmakerCloud == true) {
                    PrinterSession.moonraker.stopSnapmakerCameraMonitor()
                }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                scope.cancel()
            }
        })
    }

    private fun startLoop() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            while (isActive) {
                fetchNow()
                if (!autoRefreshEnabled) break
                delay(5000L)
            }
        }
    }

    private fun triggerManualRefresh() {
        scope.launch {
            fetchNow()
        }
    }

    private suspend fun fetchNow() {
        if (isFetching) return
        isFetching = true
        val res = CarSnapshotHelper.fetchSnapshot(
            context = carContext,
            camIndex = camIndex,
            maxWidth = 640,
            maxHeight = 360
        )
        isFetching = false
        cameraName = res.cameraName
        cameraCount = res.cameraCount
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        if (res.bitmap != null) {
            latestBitmap = res.bitmap
            errorText = null
            updatedAt = "Snímek $timeStr"
        } else {
            errorText = res.error ?: "Snapshot nedostupný"
            updatedAt = "Chyba $timeStr"
        }
        invalidate()
    }

    override fun onGetTemplate(): Template {
        val st = PrinterSession.moonraker.state.value
        val profile = CarPrinterHelper.activeProfile(carContext)
        val pct = (st.progress * 100f).toInt().coerceIn(0, 100)
        val modeLabel = when {
            profile?.isSnapmakerCloud == true -> "SM Cloud"
            profile != null && profile.useRemote && profile.remoteUrl.isNotBlank() -> "CF"
            else -> "LAN"
        }

        val paneBuilder = Pane.Builder()
        val bmp = latestBitmap
        if (bmp != null) {
            paneBuilder.setImage(CarIcon.Builder(IconCompat.createWithBitmap(bmp)).build())
        } else {
            paneBuilder.setLoading(isFetching)
        }

        val statusTitle = if (st.printState == "printing" || st.printState == "paused") {
            "${CarPrinterHelper.localizedStateLabel(st)} • $pct%"
        } else {
            CarPrinterHelper.localizedStateLabel(st)
        }

        paneBuilder.addRow(
            Row.Builder()
                .setTitle("$cameraName ($modeLabel)")
                .addText(errorText ?: "$updatedAt • ${if (autoRefreshEnabled) "Auto 5 s" else "Ruční"}")
                .build()
        )

        paneBuilder.addRow(
            Row.Builder()
                .setTitle(statusTitle)
                .addText(CarPrinterHelper.formatTempsSummary(st))
                .build()
        )

        paneBuilder.addAction(
            Action.Builder()
                .setTitle("Obnovit")
                .setBackgroundColor(CarColor.PRIMARY)
                .setOnClickListener { triggerManualRefresh() }
                .build()
        )

        paneBuilder.addAction(
            Action.Builder()
                .setTitle(if (autoRefreshEnabled) "Auto: ZAP" else "Auto: VYP")
                .setOnClickListener {
                    autoRefreshEnabled = !autoRefreshEnabled
                    if (autoRefreshEnabled) {
                        startLoop()
                    } else {
                        refreshJob?.cancel()
                        invalidate()
                    }
                }
                .build()
        )

        val stripBuilder = ActionStrip.Builder()
        if (cameraCount > 1) {
            stripBuilder.addAction(
                Action.Builder()
                    .setTitle("Další kamera")
                    .setOnClickListener {
                        camIndex = (camIndex + 1) % cameraCount
                        latestBitmap = null
                        triggerManualRefresh()
                    }
                    .build()
            )
        }
        stripBuilder.addAction(
            Action.Builder()
                .setTitle("Menu")
                .setOnClickListener { screenManager.push(CarHubScreen(carContext)) }
                .build()
        )

        return PaneTemplate.Builder(paneBuilder.build())
            .setTitle("${profile?.name?.ifBlank { "Klipper" } ?: "KlipperControl"} • Kamera")
            .setHeaderAction(Action.BACK)
            .setActionStrip(stripBuilder.build())
            .build()
    }
}
