package cz.klipper.klippercontrol.web

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

enum class DryerSource { NONE, KLIPPER, DIRECT_HTTP }

data class SpacePiPreset(
    val label: String,
    val targetC: Double,
    val minutes: Int,
    val rhFinish: Boolean = false,
    val rhTarget: Double = 20.0
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("label", label)
        put("targetC", targetC)
        put("minutes", minutes)
        put("rhFinish", rhFinish)
        put("rhTarget", rhTarget)
    }
}

val defaultSpacePiPresets = listOf(
    SpacePiPreset("PLA", 50.0, 240),
    SpacePiPreset("TPU", 60.0, 360),
    SpacePiPreset("PETG", 65.0, 360),
    SpacePiPreset("ABS", 65.0, 360),
    SpacePiPreset("ASA", 65.0, 360),
    SpacePiPreset("PC", 70.0, 480),
    SpacePiPreset("PA", 70.0, 480)
)

data class SpacePiZoneState(
    val id: Int,
    val name: String,
    val heaterName: String = "",
    val active: Boolean = false,
    val tempC: Double = 0.0,
    val rhPct: Double? = null,
    val targetC: Double = 0.0,
    val minutes: Int = 240,
    val remainingSec: Int = 0,
    val fan: Boolean = false,
    val ptc: Boolean = false,
    val ntcC: Double? = null,
    val phase: String = "IDLE",
    val source: String = "",
    val continuous: Boolean = false,
    val rhFinish: Boolean = false,
    val rhTarget: Double = 20.0,
    val rhValid: Boolean = true,
    val fault: Int = 0,
    val faultStr: String = "NONE",
    val auto: Boolean = false,
    val autoRh: Double = 25.0,
    val autoTargetC: Double = 60.0,
    val online: Boolean = true,
    val standby: Boolean = false
) {
    val hasFault: Boolean
        get() = fault != 0 || (faultStr.isNotBlank() && !faultStr.equals("NONE", ignoreCase = true))

    val isRunning: Boolean
        get() = active || targetC >= 1.0 || remainingSec > 0 ||
            phase.uppercase(Locale.US) in setOf("HEATING", "DRYING", "SOAKING", "COOLDOWN", "HOLD", "AUTO", "RUNNING")

    val zoneCode: String
        get() = if (id == 1 || name.equals("R", true)) "R" else "L"

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("zoneCode", zoneCode)
        put("heaterName", heaterName)
        put("active", active)
        put("isRunning", isRunning)
        put("tempC", tempC)
        put("rhPct", rhPct ?: JSONObject.NULL)
        put("targetC", targetC)
        put("minutes", minutes)
        put("remainingSec", remainingSec)
        put("fan", fan)
        put("ptc", ptc)
        put("ntcC", ntcC ?: JSONObject.NULL)
        put("phase", phase)
        put("source", source)
        put("continuous", continuous)
        put("rhFinish", rhFinish)
        put("rhTarget", rhTarget)
        put("rhValid", rhValid)
        put("fault", fault)
        put("faultStr", faultStr)
        put("hasFault", hasFault)
        put("auto", auto)
        put("autoRh", autoRh)
        put("autoTargetC", autoTargetC)
        put("online", online)
        put("standby", standby)
    }
}

data class SpacePiDryerState(
    val source: DryerSource = DryerSource.NONE,
    val configured: Boolean = false,
    val online: Boolean = false,
    val standby: Boolean = false,
    val hiTemp: Boolean = false,
    val maxTempC: Int = 70,
    val fwVer: String = "",
    val updateAvail: Boolean = false,
    val latestVer: String = "",
    val wifiRssi: Int? = null,
    val zones: List<SpacePiZoneState> = emptyList(),
    val presets: List<SpacePiPreset> = defaultSpacePiPresets,
    val statusText: String = "",
    val endpointLabel: String = ""
) {
    val anyActive: Boolean
        get() = zones.any { it.isRunning }

    val anyFault: Boolean
        get() = !online || zones.any { it.hasFault || !it.online }

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("source", source.name)
        put("configured", configured)
        put("online", online)
        put("standby", standby)
        put("hiTemp", hiTemp)
        put("maxTempC", maxTempC)
        put("fwVer", fwVer)
        put("updateAvail", updateAvail)
        put("latestVer", latestVer)
        put("wifiRssi", wifiRssi ?: JSONObject.NULL)
        put("anyActive", anyActive)
        put("anyFault", anyFault)
        put("statusText", statusText)
        put("endpointLabel", endpointLabel)
        put("zones", JSONArray().apply { zones.forEach { put(it.toJsonObject()) } })
        put("presets", JSONArray().apply { presets.forEach { put(it.toJsonObject()) } })
    }
}

private fun normalizeDryerBaseUrl(raw: String): String {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isBlank()) return ""
    return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
        trimmed
    } else {
        "http://$trimmed"
    }
}

class SpacePiDryerClient {
    @Volatile private var baseUrl: String = ""
    @Volatile private var authToken: String = ""
    @Volatile private var presetsLoadedForUrl: String = ""

    private val httpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val token = authToken
            if (baseUrl.startsWith("https://", true) && token.isNotBlank()) {
                val value = if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) {
                    token
                } else {
                    "Bearer $token"
                }
                chain.proceed(req.newBuilder().header("Authorization", value).build())
            } else {
                chain.proceed(req)
            }
        }
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(SpacePiDryerState())
    val state: StateFlow<SpacePiDryerState> = _state.asStateFlow()

    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private var pollFuture: ScheduledFuture<*>? = null

    fun start(endpointUrl: String, remoteToken: String = "") {
        val normalized = normalizeDryerBaseUrl(endpointUrl)
        val token = remoteToken.trim()
        if (normalized == baseUrl && token == authToken && pollFuture != null) return

        stop()
        baseUrl = normalized
        authToken = token
        presetsLoadedForUrl = ""

        if (normalized.isBlank()) {
            _state.value = SpacePiDryerState(configured = false)
            return
        }

        _state.value = SpacePiDryerState(
            source = DryerSource.DIRECT_HTTP,
            configured = true,
            online = false,
            statusText = "...",
            endpointLabel = normalized.removePrefix("http://").removePrefix("https://")
        )
        pollFuture = scheduler.scheduleWithFixedDelay({
            fetchStatus(normalized)
            if (presetsLoadedForUrl != normalized) {
                fetchPresets(normalized)
            }
        }, 0, 3, TimeUnit.SECONDS)
    }

    fun stop() {
        pollFuture?.cancel(false)
        pollFuture = null
        baseUrl = ""
    }

    fun startZone(
        zoneId: Int?,
        targetC: Double,
        minutes: Int,
        fan: Boolean,
        rhFinish: Boolean,
        rhTarget: Double,
        source: String = "manual",
        continuous: Boolean = false
    ) {
        val base = baseUrl.ifBlank { return }
        val maxT = _state.value.maxTempC.toDouble().coerceAtLeast(70.0)
        val t = targetC.coerceIn(30.0, maxT)
        val m = minutes.coerceIn(1, 1440)
        val f = if (fan) 1 else 0
        val rhEn = if (rhFinish) 1 else 0
        val rhT = rhTarget.coerceIn(5.0, 60.0)
        val zParam = when (zoneId) {
            0 -> "&zone=0"
            1 -> "&zone=1"
            else -> ""
        }
        val contParam = if (continuous) "&continuous=1" else ""
        val path = String.format(
            Locale.US,
            "/api/set?target=%.1f&minutes=%d&fan=%d&rh_finish=%d&rh_target=%.1f&source=%s%s%s",
            t, m, f, rhEn, rhT, source, contParam, zParam
        )
        sendPost(base, path)
    }

    fun stopZone(zoneId: Int?) {
        val base = baseUrl.ifBlank { return }
        val zParam = when (zoneId) {
            0 -> "?zone=0"
            1 -> "?zone=1"
            else -> ""
        }
        sendPost(base, "/api/stop$zParam")
    }

    fun setAuto(zoneId: Int?, enable: Boolean, rh: Double, targetC: Double, minutes: Int) {
        val base = baseUrl.ifBlank { return }
        val maxT = _state.value.maxTempC.toDouble().coerceAtLeast(70.0)
        val zParam = when (zoneId) {
            0 -> "&zone=0"
            1 -> "&zone=1"
            else -> ""
        }
        val path = String.format(
            Locale.US,
            "/api/auto?enable=%d&rh=%.1f&target=%.1f&minutes=%d%s",
            if (enable) 1 else 0,
            rh.coerceIn(15.0, 60.0),
            targetC.coerceIn(35.0, maxT),
            minutes.coerceIn(15, 720),
            zParam
        )
        sendPost(base, path)
    }

    fun setStandby(enable: Boolean) {
        val base = baseUrl.ifBlank { return }
        sendPost(base, "/api/standby?enable=${if (enable) 1 else 0}")
    }

    private fun sendPost(base: String, path: String) {
        val emptyBody = RequestBody.create(null, ByteArray(0))
        val req = Request.Builder().url("$base$path").post(emptyBody).build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                _state.update { it.copy(statusText = e.message ?: "Error") }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (res.isSuccessful) {
                        val body = res.body.string()
                        if (body.trimStart().startsWith("{")) {
                            parseAndPublishStatus(base, body)
                        } else {
                            fetchStatus(base)
                        }
                    } else {
                        _state.update { it.copy(statusText = "HTTP ${res.code}") }
                    }
                }
            }
        })
    }

    private fun fetchStatus(base: String) {
        val req = Request.Builder().url("$base/api/status").get().build()
        try {
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    _state.update { it.copy(online = false, statusText = "HTTP ${res.code}") }
                    return
                }
                parseAndPublishStatus(base, res.body.string())
            }
        } catch (e: Exception) {
            _state.update { it.copy(online = false, statusText = e.message ?: "Offline") }
        }
    }

    private fun fetchPresets(base: String) {
        val req = Request.Builder().url("$base/api/presets").get().build()
        try {
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return
                val root = JSONObject(res.body.string())
                val arr = root.optJSONArray("presets") ?: return
                val list = mutableListOf<SpacePiPreset>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val label = o.optString("label", "").trim()
                    if (label.isBlank()) continue
                    list.add(
                        SpacePiPreset(
                            label = label,
                            targetC = o.optDouble("target_c", 60.0),
                            minutes = o.optInt("minutes", 240).coerceIn(1, 1440),
                            rhFinish = o.optBoolean("rh_finish", false),
                            rhTarget = o.optDouble("rh_target", 20.0)
                        )
                    )
                }
                if (list.isNotEmpty()) {
                    presetsLoadedForUrl = base
                    _state.update { it.copy(presets = list) }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun parseAndPublishStatus(base: String, jsonText: String) {
        if (base != baseUrl) return
        try {
            val o = JSONObject(jsonText)
            val online = o.optBoolean("online", true) && o.optBoolean("link_ok", true)
            val standby = o.optBoolean("standby", false)
            val hiTemp = o.optBoolean("hi_temp", false)
            val maxT = o.optInt("max_t", if (hiTemp) 90 else 70).coerceIn(70, 95)
            val fwVer = o.optString("fw_ver", "")
            val updateAvail = o.optBoolean("update_avail", false)
            val latestVer = o.optString("latest_ver", "")
            val rssi = if (o.has("wifi_rssi") && !o.isNull("wifi_rssi")) o.optInt("wifi_rssi") else null
            val zonesArr = o.optJSONArray("zones")
            val zones = mutableListOf<SpacePiZoneState>()
            if (zonesArr != null) {
                for (i in 0 until zonesArr.length()) {
                    val z = zonesArr.optJSONObject(i) ?: continue
                    val id = z.optInt("id", i)
                    val name = z.optString("name", if (id == 1) "R" else "L").uppercase(Locale.US)
                    val rhValid = z.optBoolean("rh_valid", true)
                    val rhVal = if (rhValid && z.has("rh_pct") && !z.isNull("rh_pct")) {
                        z.optDouble("rh_pct", Double.NaN).takeIf { !it.isNaN() }
                    } else null
                    val ntcVal = if (z.has("ntc_c") && !z.isNull("ntc_c")) {
                        z.optDouble("ntc_c", Double.NaN).takeIf { !it.isNaN() }
                    } else null
                    val rem = z.optInt("remaining_s", 0).coerceAtLeast(0)
                    zones.add(
                        SpacePiZoneState(
                            id = id,
                            name = name,
                            active = z.optBoolean("active", false),
                            tempC = z.optDouble("temp_c", 0.0),
                            rhPct = rhVal,
                            targetC = z.optDouble("target_c", 0.0),
                            minutes = if (rem > 0) ((rem + 59) / 60) else 240,
                            remainingSec = rem,
                            fan = z.optBoolean("fan", false),
                            ptc = z.optBoolean("ptc", false),
                            ntcC = ntcVal,
                            phase = z.optString("phase", "IDLE"),
                            source = z.optString("source", ""),
                            continuous = z.optBoolean("continuous", false),
                            rhFinish = z.optBoolean("rh_finish", false),
                            rhTarget = z.optDouble("rh_target", 20.0),
                            rhValid = rhValid,
                            fault = z.optInt("fault", 0),
                            faultStr = z.optString("fault_str", "NONE"),
                            auto = z.optBoolean("auto", false),
                            autoRh = z.optDouble("auto_rh", 25.0),
                            autoTargetC = z.optDouble("auto_t", 60.0),
                            online = online,
                            standby = standby
                        )
                    )
                }
            }
            _state.update { cur ->
                cur.copy(
                    source = DryerSource.DIRECT_HTTP,
                    configured = true,
                    online = online,
                    standby = standby,
                    hiTemp = hiTemp,
                    maxTempC = maxT,
                    fwVer = fwVer,
                    updateAvail = updateAvail,
                    latestVer = latestVer,
                    wifiRssi = rssi,
                    zones = zones,
                    statusText = "",
                    endpointLabel = base.removePrefix("http://").removePrefix("https://")
                )
            }
        } catch (e: Exception) {
            _state.update { it.copy(statusText = e.message ?: "Parse error") }
        }
    }
}

class DryerController {
    private val directClient = SpacePiDryerClient()
    val directState: StateFlow<SpacePiDryerState> = directClient.state

    @Volatile private var activeMode: DryerSource = DryerSource.NONE

    fun configure(profile: PrinterProfile?, klipperHasDryer: Boolean) {
        if (profile == null) {
            stop()
            return
        }
        if (klipperHasDryer) {
            directClient.stop()
            activeMode = DryerSource.KLIPPER
            return
        }
        val url = profile.effectiveDryerUrl()
        if (url.isNotBlank()) {
            val token = if (profile.useRemote || profile.isSnapmakerCloud) profile.remoteToken else ""
            activeMode = DryerSource.DIRECT_HTTP
            directClient.start(url, token)
        } else {
            stop()
        }
    }

    fun stop() {
        directClient.stop()
        activeMode = DryerSource.NONE
    }

    fun startZone(
        moonraker: WebMoonrakerClient,
        printerState: PrinterState,
        zoneCode: String,
        targetC: Double,
        minutes: Int,
        fan: Boolean,
        rhFinish: Boolean,
        rhTarget: Double,
        source: String = "manual",
        continuous: Boolean = false
    ) {
        val zUpper = zoneCode.trim().uppercase(Locale.US)
        val zoneId = when (zUpper) {
            "0", "L" -> 0
            "1", "R" -> 1
            else -> null
        }
        if (activeMode == DryerSource.KLIPPER) {
            val hasMacro = printerState.macroInfos.any { it.name.equals("DRYER_START", ignoreCase = true) }
            if (hasMacro) {
                val cmd = String.format(
                    Locale.US,
                    "DRYER_START ZONE=%s TEMP=%.1f MINS=%d FAN=%d RH_FINISH=%d RH_TARGET=%.1f SOURCE=%s CONTINUOUS=%d",
                    when (zoneId) { 0 -> "L"; 1 -> "R"; else -> "ALL" },
                    targetC.coerceIn(30.0, 90.0),
                    minutes.coerceIn(1, 1440),
                    if (fan) 1 else 0,
                    if (rhFinish) 1 else 0,
                    rhTarget.coerceIn(5.0, 60.0),
                    source,
                    if (continuous) 1 else 0
                )
                moonraker.sendGcode(cmd)
            } else {
                val matching = printerState.genericHeaters.filter { gh ->
                    gh.isDryer && (zoneId == null || (zoneId == 1 && gh.heaterName.endsWith("_r", true)) || (zoneId == 0 && gh.heaterName.endsWith("_l", true)))
                }
                matching.forEach { moonraker.setChamberTarget(it.heaterName, targetC.toInt()) }
            }
        } else if (activeMode == DryerSource.DIRECT_HTTP) {
            directClient.startZone(zoneId, targetC, minutes, fan, rhFinish, rhTarget, source, continuous)
        }
    }

    fun stopZone(moonraker: WebMoonrakerClient, printerState: PrinterState, zoneCode: String?) {
        val zUpper = zoneCode?.trim()?.uppercase(Locale.US).orEmpty()
        val zoneId = when (zUpper) {
            "0", "L" -> 0
            "1", "R" -> 1
            else -> null
        }
        if (activeMode == DryerSource.KLIPPER) {
            val hasMacro = printerState.macroInfos.any { it.name.equals("DRYER_STOP", ignoreCase = true) }
            if (hasMacro) {
                moonraker.sendGcode("DRYER_STOP ZONE=${when (zoneId) { 0 -> "L"; 1 -> "R"; else -> "ALL" }}")
            } else {
                val matching = printerState.genericHeaters.filter { gh ->
                    gh.isDryer && (zoneId == null || (zoneId == 1 && gh.heaterName.endsWith("_r", true)) || (zoneId == 0 && gh.heaterName.endsWith("_l", true)))
                }
                matching.forEach { moonraker.setChamberTarget(it.heaterName, 0) }
            }
        } else if (activeMode == DryerSource.DIRECT_HTTP) {
            directClient.stopZone(zoneId)
        }
    }

    fun setAuto(
        moonraker: WebMoonrakerClient,
        printerState: PrinterState,
        zoneCode: String,
        enable: Boolean,
        rh: Double,
        targetC: Double,
        minutes: Int
    ) {
        val zUpper = zoneCode.trim().uppercase(Locale.US)
        val zoneId = when (zUpper) {
            "0", "L" -> 0
            "1", "R" -> 1
            else -> null
        }
        if (activeMode == DryerSource.KLIPPER) {
            val cmd = String.format(
                Locale.US,
                "DRYER_AUTO ZONE=%s ENABLE=%d RH=%.1f TEMP=%.1f MINS=%d",
                when (zoneId) { 0 -> "L"; 1 -> "R"; else -> "ALL" },
                if (enable) 1 else 0,
                rh.coerceIn(15.0, 60.0),
                targetC.coerceIn(35.0, 90.0),
                minutes.coerceIn(15, 720)
            )
            moonraker.sendGcode(cmd)
        } else if (activeMode == DryerSource.DIRECT_HTTP) {
            directClient.setAuto(zoneId, enable, rh, targetC, minutes)
        }
    }

    fun setStandby(moonraker: WebMoonrakerClient, printerState: PrinterState, enable: Boolean) {
        if (activeMode == DryerSource.KLIPPER) {
            val hasWake = printerState.macroInfos.any { it.name.equals("DRYER_WAKE", ignoreCase = true) }
            val hasStandby = printerState.macroInfos.any { it.name.equals("DRYER_STANDBY", ignoreCase = true) }
            when {
                !enable && hasWake -> moonraker.sendGcode("DRYER_WAKE")
                hasStandby -> moonraker.sendGcode("DRYER_STANDBY ENABLE=${if (enable) 1 else 0}")
            }
        } else if (activeMode == DryerSource.DIRECT_HTTP) {
            directClient.setStandby(enable)
        }
    }
}

fun buildUnifiedDryerState(
    printerState: PrinterState,
    directState: SpacePiDryerState
): SpacePiDryerState {
    val klipperDryers = printerState.genericHeaters.filter { it.isDryer }
    if (klipperDryers.isNotEmpty()) {
        val zones = klipperDryers.mapIndexed { idx, gh ->
            val low = gh.heaterName.lowercase(Locale.US)
            val isRight = low.endsWith("_r") || low == "right" || low == "r" || (idx == 1 && !low.endsWith("_l"))
            val id = if (isRight) 1 else 0
            val name = if (isRight) "R" else if (low.endsWith("_l") || low == "left" || low == "l") "L" else gh.label
            SpacePiZoneState(
                id = id,
                name = name,
                heaterName = gh.heaterName,
                active = gh.target >= 1.0 || gh.remainingSec > 0,
                tempC = gh.temp,
                rhPct = gh.humidity,
                targetC = gh.target,
                minutes = if (gh.minutes > 0) gh.minutes else 240,
                remainingSec = gh.remainingSec,
                fan = gh.fanOn ?: false,
                ptc = gh.ptcOn ?: (gh.power > 0.01),
                ntcC = gh.ntcTemp,
                phase = gh.phase.ifBlank { if (gh.target >= 1.0) "DRYING" else "IDLE" },
                source = gh.source,
                continuous = gh.continuous ?: false,
                rhFinish = gh.rhFinish ?: false,
                rhTarget = gh.rhTarget ?: 20.0,
                auto = gh.auto ?: false,
                autoRh = gh.autoRh ?: 25.0,
                autoTargetC = gh.autoTargetC ?: 60.0,
                fault = gh.fault,
                faultStr = gh.faultStr.ifBlank { "NONE" },
                online = gh.online ?: printerState.connected,
                standby = gh.standby ?: false
            )
        }
        val anyOnline = printerState.connected && zones.any { it.online }
        val anyStandby = zones.any { it.standby }
        val fwVer = klipperDryers.firstOrNull { it.fwVer.isNotBlank() }?.fwVer.orEmpty()
        val updateAvail = klipperDryers.any { it.updateAvail == true }
        val latestVer = klipperDryers.firstOrNull { it.latestVer.isNotBlank() }?.latestVer.orEmpty()
        return SpacePiDryerState(
            source = DryerSource.KLIPPER,
            configured = true,
            online = anyOnline,
            standby = anyStandby,
            hiTemp = true,
            maxTempC = 90,
            fwVer = fwVer,
            updateAvail = updateAvail,
            latestVer = latestVer,
            zones = zones,
            presets = defaultSpacePiPresets,
            endpointLabel = "Klipper"
        )
    }
    return directState
}
