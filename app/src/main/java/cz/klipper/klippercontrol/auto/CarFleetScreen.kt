package cz.klipper.klippercontrol.auto

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import cz.klipper.klippercontrol.PrinterProfile
import cz.klipper.klippercontrol.PrinterSession
import cz.klipper.klippercontrol.loadProfiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

class CarFleetScreen(carContext: CarContext) : Screen(carContext) {

    private data class FleetRowData(
        val profile: PrinterProfile,
        val online: Boolean,
        val printState: String,
        val progressPct: Int,
        val filename: String,
        val extTemp: Double,
        val bedTemp: Double
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    private var rowsData: List<FleetRowData> = emptyList()
    private var isLoading: Boolean = true
    private var page: Int = 0

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                refreshFleet()
            }

            override fun onDestroy(owner: LifecycleOwner) {
                scope.cancel()
            }
        })
    }

    private fun refreshFleet() {
        isLoading = true
        invalidate()
        val profiles = loadProfiles(carContext)
        scope.launch {
            rowsData = coroutineScope {
                profiles.map { p -> async { queryProfile(p) } }.awaitAll()
            }
            isLoading = false
            invalidate()
        }
    }

    private suspend fun queryProfile(profile: PrinterProfile): FleetRowData = withContext(Dispatchers.IO) {
        if (profile.isSnapmakerCloud) {
            val st = PrinterSession.moonraker.state.value
            return@withContext if (profile.id == PrinterSession.currentProfileId && st.connected) {
                val ext0 = st.toolheads.firstOrNull()
                FleetRowData(
                    profile = profile,
                    online = true,
                    printState = st.printState,
                    progressPct = (st.progress * 100f).toInt().coerceIn(0, 100),
                    filename = st.filename.substringAfterLast("/"),
                    extTemp = ext0?.temp ?: 0.0,
                    bedTemp = st.bedTemp
                )
            } else {
                FleetRowData(profile, false, "SM Cloud", 0, "", 0.0, 0.0)
            }
        }
        val base = profile.effectiveEndpoint()
        if (base.isBlank()) {
            return@withContext FleetRowData(profile, false, "offline", 0, "", 0.0, 0.0)
        }
        val url = "$base/printer/objects/query?print_stats&display_status&virtual_sdcard&heater_bed&extruder"
        val reqBuilder = Request.Builder().url(url).get()
        if (profile.useRemote && profile.remoteToken.isNotBlank()) {
            val tok = profile.remoteToken.trim()
            val authVal = if (tok.startsWith("Bearer ", true) || tok.startsWith("Basic ", true)) tok else "Bearer $tok"
            reqBuilder.header("Authorization", authVal)
        }
        try {
            httpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext FleetRowData(profile, false, "HTTP ${res.code}", 0, "", 0.0, 0.0)
                }
                val status = JSONObject(res.body.string())
                    .optJSONObject("result")
                    ?.optJSONObject("status")
                    ?: return@withContext FleetRowData(profile, false, "offline", 0, "", 0.0, 0.0)

                val ps = status.optJSONObject("print_stats")
                val ds = status.optJSONObject("display_status")
                val vsd = status.optJSONObject("virtual_sdcard")
                val bed = status.optJSONObject("heater_bed")
                val ext = status.optJSONObject("extruder")
                val dsProg = ds?.optDouble("progress", 0.0) ?: 0.0
                val vsdProg = vsd?.optDouble("progress", 0.0) ?: 0.0
                val pct = ((if (dsProg > 0.0) dsProg else vsdProg) * 100.0).toInt().coerceIn(0, 100)

                FleetRowData(
                    profile = profile,
                    online = true,
                    printState = ps?.optString("state", "standby") ?: "standby",
                    progressPct = pct,
                    filename = (ps?.optString("filename", "") ?: "").substringAfterLast("/"),
                    extTemp = ext?.optDouble("temperature", 0.0) ?: 0.0,
                    bedTemp = bed?.optDouble("temperature", 0.0) ?: 0.0
                )
            }
        } catch (_: Exception) {
            FleetRowData(profile, false, "offline", 0, "", 0.0, 0.0)
        }
    }

    override fun onGetTemplate(): Template {
        val activeId = PrinterSession.currentProfileId
        val rows = rowsData.map { d ->
            val isActive = d.profile.id == activeId
            val mode = when {
                d.profile.isSnapmakerCloud -> "SM Cloud"
                d.profile.useRemote && d.profile.remoteUrl.isNotBlank() -> "CF"
                else -> "LAN"
            }
            val title = if (isActive) "● ${d.profile.name} ($mode)" else "${d.profile.name} ($mode)"
            val subtitle = if (!d.online) {
                "Offline (${d.printState})"
            } else if (d.printState == "printing" || d.printState == "paused") {
                String.format(
                    Locale.US,
                    "%s %d%% • T %.0f° B %.0f° • %s",
                    if (d.printState == "paused") "Pozastaveno" else "Tisk",
                    d.progressPct,
                    d.extTemp,
                    d.bedTemp,
                    d.filename.ifBlank { "—" }
                )
            } else {
                String.format(Locale.US, "%s • T %.0f° B %.0f°", d.printState, d.extTemp, d.bedTemp)
            }
            Row.Builder()
                .setTitle(title)
                .addText(subtitle)
                .setOnClickListener {
                    CarPrinterHelper.switchProfile(carContext, d.profile.id)
                    CarToast.makeText(carContext, "Přepnuto na ${d.profile.name}", CarToast.LENGTH_SHORT).show()
                    screenManager.popToRoot()
                }
                .build()
        }

        val builder = ListTemplate.Builder()
            .setTitle("Flotila tiskáren")
            .setHeaderAction(Action.BACK)
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(
                        Action.Builder()
                            .setTitle("Obnovit")
                            .setOnClickListener { refreshFleet() }
                            .build()
                    )
                    .build()
            )

        if (isLoading && rowsData.isEmpty()) {
            builder.setLoading(true)
        } else {
            builder.setSingleList(
                CarPrinterHelper.buildPagedList(
                    carContext = carContext,
                    rows = rows,
                    page = page,
                    emptyMessage = "Žádné tiskárny v konfiguraci",
                    onChangePage = {
                        page = it
                        invalidate()
                    }
                )
            )
        }

        return builder.build()
    }
}
