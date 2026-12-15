package cz.klipper.klippercontrol.wear.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class WearMoonrakerClient {
    @Volatile private var remoteToken: String = ""
    @Volatile private var isHttps: Boolean = false
    @Volatile private var activeEndpoint: String = ""
    @Volatile private var activeProfileId: String = ""
    @Volatile private var activeProfileName: String = "Klipper"
    @Volatile private var activeTransport: WearTransportMode = WearTransportMode.DIRECT_LAN
    @Volatile private var activeExtruder: String = "extruder"
    @Volatile private var shouldReconnect: Boolean = false

    private val httpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val token = remoteToken
            if (isHttps && token.isNotBlank()) {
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
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val _snapshot = MutableStateFlow(WearPrinterSnapshot())
    val snapshot: StateFlow<WearPrinterSnapshot> = _snapshot.asStateFlow()

    private var webSocket: WebSocket? = null
    private val reqCounter = AtomicInteger(1)
    private var listObjectsReqId = -1
    private var tempStoreReqId = -1
    private val reconnectExecutor = Executors.newSingleThreadScheduledExecutor()
    private var reconnectFuture: ScheduledFuture<*>? = null

    fun connect(profile: WearPrinterProfile, endpointOverride: String? = null) {
        val endpoint = (endpointOverride ?: profile.effectiveEndpoint()).trim()
        if (endpoint.isBlank()) {
            disconnect()
            return
        }
        reconnectFuture?.cancel(false)
        shouldReconnect = true
        val sameHost = endpoint == activeEndpoint && profile.id == activeProfileId
        activeEndpoint = endpoint
        activeProfileId = profile.id
        activeProfileName = profile.name.ifBlank { "Klipper" }
        remoteToken = profile.remoteToken.trim()
        isHttps = endpoint.startsWith("https://", true) || endpoint.startsWith("wss://", true)
        activeTransport = if (isHttps) WearTransportMode.DIRECT_CF else WearTransportMode.DIRECT_LAN

        webSocket?.close(1000, "Reconnect")
        webSocket = null

        val clean = endpoint
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("wss://")
            .removePrefix("ws://")
            .trimEnd('/')

        val wsScheme = if (isHttps) "wss" else "ws"
        val wsUrl = "$wsScheme://$clean/websocket"

        if (sameHost) {
            _snapshot.update { it.copy(connected = false, statusText = "Připojuji...") }
        } else {
            _snapshot.value = WearPrinterSnapshot(
                profileId = activeProfileId,
                profileName = activeProfileName,
                connected = false,
                statusText = "Připojuji..."
            )
        }

        val req = Request.Builder().url(wsUrl).build()
        webSocket = httpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== this@WearMoonrakerClient.webSocket) return
                reconnectFuture?.cancel(false)
                _snapshot.update {
                    it.copy(
                        profileId = activeProfileId,
                        profileName = activeProfileName,
                        connected = true,
                        statusText = "Připojeno",
                        transportMode = activeTransport,
                        timestampMs = System.currentTimeMillis()
                    )
                }
                listObjectsReqId = sendRpc("printer.objects.list")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== this@WearMoonrakerClient.webSocket) return
                handleMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== this@WearMoonrakerClient.webSocket) return
                _snapshot.update {
                    it.copy(
                        connected = false,
                        transportMode = WearTransportMode.OFFLINE,
                        statusText = "Nedostupné přímo"
                    )
                }
                scheduleReconnect(profile, endpointOverride)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== this@WearMoonrakerClient.webSocket) return
                _snapshot.update {
                    it.copy(
                        connected = false,
                        transportMode = WearTransportMode.OFFLINE,
                        statusText = "Odpojeno"
                    )
                }
                scheduleReconnect(profile, endpointOverride)
            }
        })
    }

    private fun scheduleReconnect(profile: WearPrinterProfile, endpointOverride: String?) {
        if (!shouldReconnect || activeEndpoint.isBlank()) return
        reconnectFuture?.cancel(false)
        reconnectFuture = reconnectExecutor.schedule({
            if (shouldReconnect) {
                connect(profile, endpointOverride)
            }
        }, 5, TimeUnit.SECONDS)
    }

    fun disconnect() {
        shouldReconnect = false
        reconnectFuture?.cancel(false)
        webSocket?.close(1000, "Disconnect")
        webSocket = null
        _snapshot.update { it.copy(connected = false, transportMode = WearTransportMode.OFFLINE) }
    }

    private fun baseHttpUrl(): String {
        val clean = activeEndpoint
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("wss://")
            .removePrefix("ws://")
            .trimEnd('/')
        if (clean.isBlank()) return ""
        return "${if (isHttps) "https" else "http"}://$clean"
    }

    private fun sendRpc(method: String, params: JSONObject? = null): Int {
        val id = reqCounter.getAndIncrement()
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("method", method)
            put("id", id)
            if (params != null) put("params", params)
        }
        webSocket?.send(payload.toString())
        return id
    }

    fun sendGcode(script: String) {
        sendRpc("printer.gcode.script", JSONObject().put("script", script))
    }

    fun pausePrint() = sendRpc("printer.print.pause")
    fun resumePrint() = sendRpc("printer.print.resume")
    fun cancelPrint() = sendRpc("printer.print.cancel")
    fun emergencyStop() = sendRpc("printer.emergency_stop")
    fun home() = sendGcode("G28")
    fun cooldownAll() = sendGcode("TURN_OFF_HEATERS")
    fun setSpeedFactor(percent: Int) = sendGcode("M220 S${percent.coerceIn(10, 300)}")

    fun toggleLight(light: WearLight) {
        val next = if (light.brightness > 0.05f) 0f else 1f
        val formatted = String.format(Locale.US, "%.2f", next)
        if (light.isOutputPin) {
            sendGcode("SET_PIN PIN=${light.objectName.removePrefix("output_pin ")} VALUE=$formatted")
        } else {
            val ledName = light.objectName.substringAfter(" ")
            sendGcode("SET_LED LED=$ledName RED=$formatted GREEN=$formatted BLUE=$formatted WHITE=$formatted")
        }
    }

    private fun handleMessage(text: String) {
        try {
            val json = JSONObject(text)
            val id = json.optInt("id", -1)
            val method = json.optString("method", "")

            if (id == listObjectsReqId) {
                val objs = json.optJSONObject("result")?.optJSONArray("objects") ?: return
                val extruders = mutableListOf<String>()
                val sensors = mutableListOf<String>()
                val lights = mutableListOf<String>()
                val macros = mutableListOf<String>()

                for (i in 0 until objs.length()) {
                    val obj = objs.optString(i, "")
                    when {
                        obj == "extruder" || obj.matches(Regex("extruder\\d+")) -> extruders.add(obj)
                        obj.startsWith("temperature_sensor ") || obj.startsWith("temperature_fan ") -> sensors.add(obj)
                        obj.startsWith("output_pin ") -> {
                            val lower = obj.lowercase()
                            if (lower.contains("light") || lower.contains("led") || lower.contains("lamp") || lower.contains("caselight")) {
                                lights.add(obj)
                            }
                        }
                        obj.startsWith("led ") || obj.startsWith("neopixel ") -> lights.add(obj)
                        obj.startsWith("gcode_macro ") -> {
                            val name = obj.removePrefix("gcode_macro ").trim()
                            if (name.isNotBlank() && !name.startsWith("_")) macros.add(name)
                        }
                    }
                }
                extruders.sort()
                if (extruders.isEmpty()) extruders.add("extruder")
                macros.sort()

                val toolStates = extruders.mapIndexed { idx, obj ->
                    val label = if (obj == "extruder") "T0" else "T${obj.removePrefix("extruder")}"
                    WearToolhead(objectName = obj, label = label, active = idx == 0)
                }
                val sensorStates = sensors.take(6).map { s ->
                    WearSensor(label = s.substringAfter(" ").replace('_', ' '), temp = 0.0)
                }
                val lightStates = lights.take(6).map { l ->
                    WearLight(
                        objectName = l,
                        label = l.substringAfter(" ").replace('_', ' '),
                        isOutputPin = l.startsWith("output_pin ")
                    )
                }

                _snapshot.update {
                    it.copy(
                        tools = toolStates,
                        sensors = sensorStates,
                        lights = lightStates,
                        macros = macros.take(12)
                    )
                }

                val sub = JSONObject().apply {
                    put("toolhead", JSONArray(listOf("extruder")))
                    put("heater_bed", JSONArray(listOf("temperature", "target")))
                    put("display_status", JSONArray(listOf("progress")))
                    put("virtual_sdcard", JSONArray(listOf("progress")))
                    put("print_stats", JSONArray(listOf("state", "filename", "message", "print_duration", "info")))
                    put("gcode_move", JSONArray(listOf("homing_origin", "speed_factor", "extrude_factor")))
                    extruders.forEach { put(it, JSONArray(listOf("temperature", "target"))) }
                    sensors.take(6).forEach { put(it, JSONArray(listOf("temperature"))) }
                    lights.take(6).forEach { l ->
                        put(l, JSONArray(listOf(if (l.startsWith("output_pin ")) "value" else "color_data")))
                    }
                }
                sendRpc("printer.objects.subscribe", JSONObject().put("objects", sub))
                tempStoreReqId = sendRpc("server.temperature_store")
                return
            }

            if (id == tempStoreReqId) return

            val status = when {
                method == "notify_status_update" -> json.optJSONArray("params")?.optJSONObject(0)
                json.has("result") -> json.optJSONObject("result")?.optJSONObject("status")
                else -> null
            } ?: return

            applyStatus(status)
        } catch (_: Exception) { }
    }

    private fun applyStatus(status: JSONObject) {
        var cur = _snapshot.value.copy(
            profileId = activeProfileId,
            profileName = activeProfileName,
            connected = true,
            transportMode = activeTransport,
            timestampMs = System.currentTimeMillis()
        )

        status.optJSONObject("toolhead")?.let { th ->
            activeExtruder = th.optString("extruder", activeExtruder)
        }

        status.optJSONObject("display_status")?.let { ds ->
            if (ds.has("progress")) {
                cur = cur.copy(progress = ds.optDouble("progress", cur.progress.toDouble()).toFloat())
            }
        }
        status.optJSONObject("virtual_sdcard")?.let { vsd ->
            if (vsd.has("progress")) {
                val p = vsd.optDouble("progress", 0.0).toFloat()
                if (p > 0f || cur.progress == 0f) cur = cur.copy(progress = p)
            }
        }

        status.optJSONObject("heater_bed")?.let { bed ->
            cur = cur.copy(
                bedTemp = bed.optDouble("temperature", cur.bedTemp),
                bedTarget = bed.optDouble("target", cur.bedTarget)
            )
        }

        val updatedTools = cur.tools.map { t ->
            val tj = status.optJSONObject(t.objectName)
            t.copy(
                temp = tj?.optDouble("temperature", t.temp) ?: t.temp,
                target = tj?.optDouble("target", t.target) ?: t.target,
                active = t.objectName == activeExtruder
            )
        }
        cur = cur.copy(tools = updatedTools)

        if (cur.sensors.isNotEmpty()) {
            val updatedSensors = cur.sensors.map { s ->
                val matchKey = status.keys().asSequence().firstOrNull { k ->
                    k.substringAfter(" ").replace('_', ' ') == s.label
                }
                val sj = matchKey?.let { status.optJSONObject(it) }
                if (sj != null) s.copy(temp = sj.optDouble("temperature", s.temp)) else s
            }
            cur = cur.copy(sensors = updatedSensors)
        }

        if (cur.lights.isNotEmpty()) {
            val updatedLights = cur.lights.map { l ->
                val lj = status.optJSONObject(l.objectName) ?: return@map l
                val b = if (l.isOutputPin) {
                    lj.optDouble("value", l.brightness.toDouble()).toFloat()
                } else {
                    val arr = lj.optJSONArray("color_data")?.optJSONArray(0)
                    var mx = 0f
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            mx = maxOf(mx, arr.optDouble(i, 0.0).toFloat())
                        }
                    }
                    mx
                }
                l.copy(brightness = b)
            }
            cur = cur.copy(lights = updatedLights)
        }

        status.optJSONObject("print_stats")?.let { ps ->
            val newFile = ps.optString("filename", cur.filename)
            val info = ps.optJSONObject("info")
            if (newFile.isNotBlank() && newFile != cur.filename) {
                fetchFileMetadata(newFile)
            }
            cur = cur.copy(
                printState = ps.optString("state", cur.printState),
                filename = newFile,
                printMessage = ps.optString("message", cur.printMessage),
                printDurationSec = ps.optDouble("print_duration", cur.printDurationSec),
                currentLayer = info?.optInt("current_layer", cur.currentLayer) ?: cur.currentLayer,
                totalLayers = info?.optInt("total_layer", cur.totalLayers) ?: cur.totalLayers
            )
        }

        status.optJSONObject("gcode_move")?.let { gm ->
            val origin = gm.optJSONArray("homing_origin")
            val zOff = if (origin != null && origin.length() >= 3) origin.optDouble(2, cur.zOffset) else cur.zOffset
            val spd = if (gm.has("speed_factor")) (gm.optDouble("speed_factor", 1.0) * 100).toInt() else cur.speedFactor
            val flw = if (gm.has("extrude_factor")) (gm.optDouble("extrude_factor", 1.0) * 100).toInt() else cur.extrudeFactor
            cur = cur.copy(zOffset = zOff, speedFactor = spd, extrudeFactor = flw)
        }

        _snapshot.value = cur
    }

    fun fetchOneShotSnapshot(profile: WearPrinterProfile): WearPrinterSnapshot? {
        if (profile.isSnapmakerCloud) return null
        val candidates = buildList {
            val primary = profile.effectiveEndpoint().trim()
            if (primary.isNotBlank()) add(primary)
            val fallback = profile.fallbackRemoteEndpoint().trim()
            if (fallback.isNotBlank() && fallback != primary) add(fallback)
        }
        if (candidates.isEmpty()) return null

        val oneShotClient = httpClient.newBuilder()
            .connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .callTimeout(3, TimeUnit.SECONDS)
            .build()

        for (rawEndpoint in candidates) {
            val https = rawEndpoint.startsWith("https://", true) || rawEndpoint.startsWith("wss://", true)
            val clean = rawEndpoint
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("wss://")
                .removePrefix("ws://")
                .trimEnd('/')
            val baseUrl = "${if (https) "https" else "http"}://$clean"
            val reqBuilder = Request.Builder()
                .url("$baseUrl/printer/objects/query?heater_bed&display_status&virtual_sdcard&print_stats&toolhead&extruder")
                .get()
            if (https && profile.remoteToken.isNotBlank()) {
                val tok = profile.remoteToken.trim()
                val auth = if (tok.startsWith("Bearer ", true) || tok.startsWith("Basic ", true)) tok else "Bearer $tok"
                reqBuilder.header("Authorization", auth)
            }
            try {
                oneShotClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val body = resp.body?.string().orEmpty()
                    val status = JSONObject(body).optJSONObject("result")?.optJSONObject("status") ?: continue
                    val bed = status.optJSONObject("heater_bed")
                    val ds = status.optJSONObject("display_status")
                    val vsd = status.optJSONObject("virtual_sdcard")
                    val ps = status.optJSONObject("print_stats")
                    val ext = status.optJSONObject("extruder")
                    val psInfo = ps?.optJSONObject("info")
                    val progress = when {
                        ds?.has("progress") == true -> ds.optDouble("progress", 0.0).toFloat()
                        vsd?.has("progress") == true -> vsd.optDouble("progress", 0.0).toFloat()
                        else -> 0f
                    }
                    val filename = ps?.optString("filename", "").orEmpty()
                    var estSec = 0.0
                    var totalLayers = psInfo?.optInt("total_layer", 0) ?: 0

                    if (filename.isNotBlank()) {
                        try {
                            val enc = URLEncoder.encode(filename, "UTF-8")
                            val metaReq = Request.Builder().url("$baseUrl/server/files/metadata?filename=$enc").get()
                            if (https && profile.remoteToken.isNotBlank()) {
                                val tok = profile.remoteToken.trim()
                                val auth = if (tok.startsWith("Bearer ", true) || tok.startsWith("Basic ", true)) tok else "Bearer $tok"
                                metaReq.header("Authorization", auth)
                            }
                            oneShotClient.newCall(metaReq.build()).execute().use { mResp ->
                                if (mResp.isSuccessful) {
                                    val mr = JSONObject(mResp.body?.string().orEmpty()).optJSONObject("result")
                                    if (mr != null) {
                                        estSec = mr.optDouble("estimated_time", 0.0)
                                        if (totalLayers <= 0) totalLayers = mr.optInt("layer_count", 0)
                                    }
                                }
                            }
                        } catch (_: Exception) { }
                    }

                    val tool = WearToolhead(
                        objectName = "extruder",
                        label = "T0",
                        temp = ext?.optDouble("temperature", 0.0) ?: 0.0,
                        target = ext?.optDouble("target", 0.0) ?: 0.0,
                        active = true
                    )

                    return WearPrinterSnapshot(
                        profileId = profile.id,
                        profileName = profile.name.ifBlank { "Klipper" },
                        connected = true,
                        statusText = "Připojeno",
                        printState = ps?.optString("state", "standby") ?: "standby",
                        filename = filename,
                        printMessage = ps?.optString("message", "").orEmpty(),
                        progress = progress,
                        printDurationSec = ps?.optDouble("print_duration", 0.0) ?: 0.0,
                        estimatedTimeSec = estSec,
                        currentLayer = psInfo?.optInt("current_layer", 0) ?: 0,
                        totalLayers = totalLayers,
                        bedTemp = bed?.optDouble("temperature", 0.0) ?: 0.0,
                        bedTarget = bed?.optDouble("target", 0.0) ?: 0.0,
                        tools = listOf(tool),
                        transportMode = if (https) WearTransportMode.DIRECT_CF else WearTransportMode.DIRECT_LAN,
                        timestampMs = System.currentTimeMillis()
                    )
                }
            } catch (_: Exception) { }
        }
        return null
    }

    private fun fetchFileMetadata(filename: String) {
        val base = baseHttpUrl()
        if (base.isBlank()) return
        val encoded = URLEncoder.encode(filename, "UTF-8")
        val req = Request.Builder().url("$base/server/files/metadata?filename=$encoded").get().build()
        httpClient.newCall(req).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {}
            override fun onResponse(call: okhttp3.Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) return
                    try {
                        val result = JSONObject(res.body?.string().orEmpty()).optJSONObject("result") ?: return
                        val est = result.optDouble("estimated_time", 0.0)
                        val layers = result.optInt("layer_count", 0)
                        _snapshot.update {
                            it.copy(
                                estimatedTimeSec = est,
                                totalLayers = if (it.totalLayers > 0) it.totalLayers else layers
                            )
                        }
                    } catch (_: Exception) { }
                }
            }
        })
    }
}
