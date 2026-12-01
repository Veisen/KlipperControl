package cz.klipper.klippercontrol.web

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.http.content.staticResources
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.request.httpMethod
import io.ktor.server.request.receiveMultipart
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondOutputStream
import io.ktor.server.response.respondText
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.head
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket
import io.ktor.utils.io.toByteArray
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readBytes
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

private fun isLanReachable(host: String, port: String, timeoutMs: Int = 900): Boolean {
    val cleanHost = host.removePrefix("http://").removePrefix("https://").trim().trimEnd('/').substringBefore(":")
    if (cleanHost.isBlank()) return false
    val portNum = port.trim().toIntOrNull() ?: 7125
    return try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(cleanHost, portNum), timeoutMs)
            true
        }
    } catch (_: Exception) {
        false
    }
}

private fun isLanOrProfileHost(host: String?, profileHost: String?): Boolean {
    val h = host?.lowercase()?.trim().orEmpty()
    if (h.isBlank()) return true
    val cleanProfileHost = profileHost.orEmpty()
        .removePrefix("http://")
        .removePrefix("https://")
        .trim()
        .trimEnd('/')
        .substringBefore(":")
        .lowercase()
    if (cleanProfileHost.isNotBlank() && h == cleanProfileHost) return true
    return h == "localhost" ||
        h == "127.0.0.1" ||
        h.endsWith(".local") ||
        h.startsWith("192.168.") ||
        h.startsWith("10.") ||
        Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(h)
}

private fun formatAuthHeader(rawToken: String): String {
    val token = rawToken.trim()
    if (token.isBlank()) return ""
    return if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) {
        token
    } else {
        "Bearer $token"
    }
}

class KlipperWebBackend {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile var config: WebConfig = WebConfigStore.load()
        private set

    val moonraker = WebMoonrakerClient()
    val powerController = PowerController()
    val autoPowerOffFlow = MutableStateFlow(false)
    val eventBus = MutableSharedFlow<JSONObject>(extraBufferCapacity = 32)
    val stateChangeTick = MutableSharedFlow<Unit>(extraBufferCapacity = 64)

    private val generalHttp = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val camStreamHttp = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    val slicer = WebSlicerService(generalHttp)

    private var lastAppliedEndpoint = ""
    private var lastAppliedToken = ""
    private var lastAppliedProfileId = ""

    fun activeProfile(): PrinterProfile? =
        config.profiles.firstOrNull { it.id == config.activeProfileId } ?: config.profiles.firstOrNull()

    fun start() {
        applyActiveConnections(resetAutoOff = true)

        scope.launch {
            moonraker.state.collect { st ->
                stateChangeTick.tryEmit(Unit)
                val pid = activeProfile()?.id.orEmpty()
                if (pid.isNotBlank()) {
                    WebEnergyTracker.onPrintStateUpdate(
                        profileId = pid,
                        printState = st.printState,
                        filename = st.filename,
                        powerState = powerController.state.value
                    )
                }
            }
        }

        scope.launch {
            powerController.state.collect {
                stateChangeTick.tryEmit(Unit)
            }
        }

        // Auto-switch LAN / Cloudflare every 15s
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(15.seconds)
                val cfg = config
                val prof = activeProfile()
                if (cfg.autoSwitchLanCf && prof != null && prof.remoteUrl.isNotBlank() && prof.host.isNotBlank()) {
                    val lanOk = isLanReachable(prof.host, prof.port)
                    val desiredRemote = !lanOk
                    if (prof.useRemote != desiredRemote) {
                        val updated = prof.copy(useRemote = desiredRemote)
                        updateConfig(
                            cfg.copy(profiles = cfg.profiles.map { if (it.id == updated.id) updated else it }),
                            resetAutoOff = false
                        )
                    }
                }
            }
        }

        // Auto-OFF after cooldown + Power alert monitor + Print state event notifications
        scope.launch {
            var cooledSinceMs = 0L
            var lastPowerAlertMs = 0L
            var lastNotifiedPrintState = moonraker.state.value.printState

            while (isActive) {
                delay(2000L)
                val now = System.currentTimeMillis()
                val st = moonraker.state.value
                val pwr = powerController.state.value
                val prof = activeProfile()
                val profileName = prof?.name ?: "Klipper"
                val energyCfg = WebEnergyTracker.loadSettings(config.language)

                if (st.printState != lastNotifiedPrintState) {
                    val prev = lastNotifiedPrintState
                    lastNotifiedPrintState = st.printState
                    if (prev == "printing" && st.printState in listOf("complete", "paused", "error")) {
                        val level = when (st.printState) {
                            "complete" -> "success"
                            "paused" -> "warning"
                            else -> "error"
                        }
                        val pct = (st.progress * 100f).toInt().coerceIn(0, 100)
                        val file = st.filename.substringAfterLast("/").ifBlank { "—" }
                        val reason = st.printMessage.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                        eventBus.tryEmit(
                            JSONObject().apply {
                                put("type", "notification")
                                put("level", level)
                                put("title", "$profileName: ${st.printState.uppercase()}")
                                put("message", "$file ($pct%)$reason")
                            }
                        )
                    }
                }

                if (energyCfg.maxWattsAlert > 0.0 && pwr.online && pwr.powerW > energyCfg.maxWattsAlert) {
                    if (now - lastPowerAlertMs >= 5 * 60_000L) {
                        lastPowerAlertMs = now
                        eventBus.tryEmit(
                            JSONObject().apply {
                                put("type", "notification")
                                put("level", "warning")
                                put("title", "$profileName: Limit příkonu")
                                put("message", String.format(Locale.US, "%.0f W (limit %.0f W)", pwr.powerW, energyCfg.maxWattsAlert))
                            }
                        )
                    }
                }

                val canAutoOffState = st.printState in listOf("complete", "cancelled", "standby")
                val allCooled = st.toolheads.all { it.temp < 50.0 && it.target <= 0.0 } &&
                    st.bedTemp < 50.0 && st.bedTarget <= 0.0
                val isIdle = st.liveVelocity < 0.5 && st.liveExtruderVelocity < 0.1

                if (autoPowerOffFlow.value && st.connected && canAutoOffState && allCooled && isIdle) {
                    if (cooledSinceMs == 0L) {
                        cooledSinceMs = now
                    } else if (now - cooledSinceMs >= 3 * 60_000L && pwr.configured && pwr.online && pwr.isOn) {
                        cooledSinceMs = 0L
                        autoPowerOffFlow.value = false
                        powerController.setPower(false)
                        stateChangeTick.tryEmit(Unit)
                        eventBus.tryEmit(
                            JSONObject().apply {
                                put("type", "notification")
                                put("level", "info")
                                put("title", "$profileName: Auto-OFF")
                                put("message", "Tiskárna vychladla pod 50 °C a byla automaticky vypnuta.")
                            }
                        )
                    }
                } else {
                    cooledSinceMs = 0L
                }
            }
        }
    }

    @Synchronized
    fun updateConfig(newCfg: WebConfig, resetAutoOff: Boolean = false) {
        val prevActiveId = config.activeProfileId
        config = newCfg
        WebConfigStore.save(newCfg)
        applyActiveConnections(resetAutoOff = resetAutoOff || prevActiveId != newCfg.activeProfileId)
        stateChangeTick.tryEmit(Unit)
    }

    private fun applyActiveConnections(resetAutoOff: Boolean) {
        val prof = activeProfile()
        if (resetAutoOff) {
            autoPowerOffFlow.value = false
        }
        if (prof == null) {
            lastAppliedProfileId = ""
            lastAppliedEndpoint = ""
            lastAppliedToken = ""
            moonraker.disconnect()
            powerController.stop()
            return
        }

        val token = if (prof.useRemote) prof.remoteToken else ""
        val endpoint = prof.effectiveEndpoint()
        if (prof.id != lastAppliedProfileId || endpoint != lastAppliedEndpoint || token != lastAppliedToken) {
            lastAppliedProfileId = prof.id
            lastAppliedEndpoint = endpoint
            lastAppliedToken = token
            moonraker.setRemoteToken(token)
            if (endpoint.isNotBlank()) moonraker.connect(endpoint) else moonraker.disconnect()
        }
        powerController.configure(prof, config.mqttConfig)
    }

    fun buildBootstrapJson(): JSONObject {
        val cfg = config
        val active = activeProfile()
        val energySettings = WebEnergyTracker.loadSettings(cfg.language)
        return JSONObject().apply {
            put("config", JSONObject().apply {
                put("activeProfileId", cfg.activeProfileId)
                put("language", cfg.languageCode)
                put("snapshotIntervalMs", cfg.snapshotIntervalMs)
                put("autoSwitchLanCf", cfg.autoSwitchLanCf)
                put("mqtt", JSONObject().apply {
                    put("host", cfg.mqttConfig.host)
                    put("port", cfg.mqttConfig.port)
                    put("user", cfg.mqttConfig.user)
                    put("pass", cfg.mqttConfig.pass)
                })
                put("profiles", JSONArray().apply {
                    cfg.profiles.forEach { put(it.toJsonObject()) }
                })
                put("dashboardCards", WebConfigStore.dashboardCardsToJsonArray(cfg.dashboardCards))
                put("orcaSlicerPath", cfg.orcaSlicerPath)
            })
            put("customLanguages", WebLanguageStore.toJsonArray())
            put("theme", WebThemeStore.toJsonObject(WebThemeStore.load()))
            put("plugins", WebPluginStore.toJsonArray())
            put("activeProfile", active?.toJsonObject() ?: JSONObject.NULL)
            put("printer", moonraker.state.value.toJsonObject())
            put("power", powerController.state.value.toJsonObject())
            put("autoPowerOff", autoPowerOffFlow.value)
            put("filaments", WebFilamentStore.toJsonArray())
            put("energySettings", JSONObject().apply {
                put("pricePerKwh", energySettings.pricePerKwh)
                put("estimatedAvgWatts", energySettings.estimatedAvgWatts)
                put("currency", energySettings.currency)
                put("maxWattsAlert", energySettings.maxWattsAlert)
            })
        }
    }

    fun buildLivePayloadJson(): JSONObject = JSONObject().apply {
        put("type", "state")
        put("activeProfileId", activeProfile()?.id.orEmpty())
        put("useRemote", activeProfile()?.useRemote ?: false)
        put("autoPowerOff", autoPowerOffFlow.value)
        put("printer", moonraker.state.value.toJsonObject())
        put("power", powerController.state.value.toJsonObject())
    }

    private val cachedFfmpegPath: String? by lazy {
        val candidates = listOf(
            "ffmpeg",
            "ffmpeg.exe",
            "C:\\ffmpeg\\bin\\ffmpeg.exe",
            "C:\\ProgramData\\chocolatey\\bin\\ffmpeg.exe",
            "/usr/bin/ffmpeg",
            "/usr/local/bin/ffmpeg",
            "/opt/homebrew/bin/ffmpeg"
        )
        for (c in candidates) {
            if (c.contains(File.separator) && !File(c).exists()) continue
            val ok = runCatching {
                val p = ProcessBuilder(c, "-version").redirectErrorStream(true).start()
                val finished = p.waitFor(2, TimeUnit.SECONDS)
                if (!finished) {
                    p.destroyForcibly()
                    false
                } else {
                    p.exitValue() == 0
                }
            }.getOrDefault(false)
            if (ok) return@lazy c
        }
        null
    }

    fun ffmpegPath(): String? = cachedFfmpegPath

    fun resolveCamBase(profile: PrinterProfile?): String {
        if (profile == null) return ""
        if (profile.useRemote && profile.remoteUrl.isNotBlank()) {
            return profile.effectiveEndpoint().trimEnd('/')
        }
        val cleanHost = profile.host
            .removePrefix("http://")
            .removePrefix("https://")
            .trim()
            .trimEnd('/')
            .substringBefore("/")
        val hostPart = cleanHost.substringBefore(":")
        if (hostPart.isBlank()) return ""
        val portNum = cleanHost.substringAfter(":", profile.port).toIntOrNull()
        return if (portNum != null && portNum !in 7125..7135 && portNum != 80) {
            "http://$hostPart:$portNum"
        } else {
            "http://$hostPart"
        }
    }

    fun resolveWebcamList(profile: PrinterProfile?): List<WebcamInfo> {
        val cams = moonraker.state.value.webcams
        if (cams.isNotEmpty()) return cams
        val fallback = profile?.fallbackCamUrl?.trim().orEmpty()
        if (fallback.isBlank()) return emptyList()
        val svc = when (profile?.fallbackCamMode) {
            WebRtcMode.WHEP, WebRtcMode.GO2RTC_WS -> "webrtc-go2rtc"
            WebRtcMode.JANUS -> "webrtc-janus"
            WebRtcMode.UV4L -> "webrtc-uv4l"
            else -> "webrtc-camerastreamer"
        }
        return listOf(WebcamInfo("Camera", fallback, svc, ""))
    }

    fun resolveCamSnapshotUrl(cam: WebcamInfo, profile: PrinterProfile?): String {
        val base = resolveCamBase(profile)
        val raw = cam.snapshotUrl.ifBlank {
            when {
                cam.streamUrl.contains("action=stream") -> cam.streamUrl.replace("action=stream", "action=snapshot")
                cam.streamUrl.contains("/api/webrtc") -> cam.streamUrl.replace("/api/webrtc", "/api/frame.jpeg")
                base.isNotBlank() && cam.detectedProtocol != WebcamProtocol.RTSP -> "$base/webcam/?action=snapshot"
                else -> ""
            }
        }
        return rewriteLanUrlIfRemote(raw, profile)
    }

    fun resolveCamMjpegUrl(cam: WebcamInfo, profile: PrinterProfile?): String {
        val base = resolveCamBase(profile)
        val raw = when {
            cam.detectedProtocol == WebcamProtocol.MJPEG || cam.detectedProtocol == WebcamProtocol.ADAPTIVE_MJPEG ->
                cam.streamUrl.ifBlank { if (base.isNotBlank()) "$base/webcam/?action=stream" else "" }
            cam.streamUrl.contains("/webrtc") -> cam.streamUrl.substringBefore("/webrtc") + "/?action=stream"
            cam.streamUrl.contains("/api/webrtc") -> cam.streamUrl.replace("/api/webrtc", "/api/stream.mjpeg")
            base.isNotBlank() -> "$base/webcam/?action=stream"
            else -> cam.streamUrl
        }
        return rewriteLanUrlIfRemote(raw, profile)
    }

    fun resolveWebRtcUrl(cam: WebcamInfo, profile: PrinterProfile?): String {
        return rewriteLanUrlIfRemote(cam.streamUrl, profile)
    }

    fun resolveWhepUrl(cam: WebcamInfo, profile: PrinterProfile?): String {
        val u = rewriteLanUrlIfRemote(cam.streamUrl, profile)
        val uri = runCatching { URI(u) }.getOrNull() ?: return u
        val path = uri.rawPath.orEmpty()
        val q = uri.rawQuery?.let { "?$it" }.orEmpty()
        val scheme = uri.scheme ?: "http"
        val auth = uri.rawAuthority ?: return u
        if (path.endsWith("/webrtc.html", true) || path.endsWith("/stream.html", true)) {
            val prefix = path.substringBeforeLast("/")
            return "$scheme://$auth$prefix/api/webrtc$q"
        }
        if (uri.port == 8889 && !path.trimEnd('/').endsWith("/whep", true)) {
            return "$scheme://$auth${path.trimEnd('/')}/whep$q"
        }
        return u
    }

    fun resolveCamWsUrl(cam: WebcamInfo, profile: PrinterProfile?): String {
        val u = rewriteLanUrlIfRemote(cam.streamUrl, profile)
        val uri = runCatching { URI(u) }.getOrNull() ?: return ""
        val scheme = when (uri.scheme?.lowercase()) {
            "https", "wss" -> "wss"
            "http", "ws" -> "ws"
            else -> return ""
        }
        val auth = uri.rawAuthority ?: return ""
        val path = uri.rawPath.orEmpty()
        val q = uri.rawQuery?.let { "?$it" }.orEmpty()
        val outPath = if (cam.webrtcMode == WebRtcMode.UV4L) {
            path.ifBlank { "/stream/webrtc" }
        } else {
            when {
                path.endsWith("/api/ws", true) -> path
                path.endsWith("/api/webrtc", true) -> path.replace("/api/webrtc", "/api/ws", true)
                path.endsWith("/webrtc.html", true) -> path.replace("/webrtc.html", "/api/ws", true)
                path.endsWith("/stream.html", true) -> path.replace("/stream.html", "/api/ws", true)
                else -> "${path.trimEnd('/')}/api/ws"
            }
        }
        return "$scheme://$auth$outPath$q"
    }

    fun resolveCamDirectUrl(cam: WebcamInfo, profile: PrinterProfile?): String {
        val raw = cam.streamUrl.trim()
        if (raw.startsWith("rtsp://", true) || raw.startsWith("rtsps://", true)) {
            val uri = runCatching { URI(raw) }.getOrNull()
            if (uri != null && (uri.host.equals("localhost", true) || uri.host == "127.0.0.1") && profile != null) {
                val pHost = profile.host.removePrefix("http://").removePrefix("https://").trim().substringBefore(":")
                if (pHost.isNotBlank() && !pHost.equals("localhost", true) && pHost != "127.0.0.1") {
                    val portPart = if (uri.port > 0) ":${uri.port}" else ""
                    val path = uri.rawPath?.takeIf { it.isNotBlank() } ?: "/"
                    val q = uri.rawQuery?.let { "?$it" }.orEmpty()
                    return "${uri.scheme}://$pHost$portPart$path$q"
                }
            }
            return raw
        }
        return rewriteLanUrlIfRemote(raw, profile)
    }

    private fun rewriteLanUrlIfRemote(rawUrl: String, profile: PrinterProfile?): String {
        val u = rawUrl.trim()
        if (u.isBlank() || profile == null) return u
        val base = resolveCamBase(profile)
        if (u.startsWith("/")) return "$base$u"
        if (profile.useRemote && profile.remoteUrl.isNotBlank() && u.startsWith("http", true)) {
            val uri = runCatching { URI(u) }.getOrNull()
            if (uri != null && isLanOrProfileHost(uri.host, profile.host)) {
                val path = uri.rawPath?.takeIf { it.isNotBlank() } ?: "/"
                val q = uri.rawQuery?.let { "?$it" }.orEmpty()
                return "$base$path$q"
            }
        }
        return u
    }

    fun buildTargetRequest(url: String, profile: PrinterProfile?): Request.Builder {
        val b = Request.Builder().url(url)
        val token = if (profile?.useRemote == true) profile.remoteToken.trim() else ""
        if (url.startsWith("https://", true) && token.isNotBlank()) {
            b.header("Authorization", formatAuthHeader(token))
        }
        return b
    }

    fun resolveProxyTargetOrigin(kind: String, profile: PrinterProfile): Pair<String, String> {
        val auth = if (profile.useRemote) formatAuthHeader(profile.remoteToken) else ""
        if (profile.useRemote && profile.remoteUrl.isNotBlank()) {
            val trimmed = profile.remoteUrl.trim().trimEnd('/')
            val origin = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
            return origin to auth
        }

        if (kind == "screen") {
            val guiCam = moonraker.state.value.webcams.firstOrNull { it.isRemoteScreen }
            val raw = guiCam?.streamUrl?.trim().orEmpty()
            if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
                val uri = runCatching { URI(raw) }.getOrNull()
                if (uri != null && !uri.host.isNullOrBlank()) {
                    val portPart = if (uri.port > 0) ":${uri.port}" else ""
                    return "${uri.scheme}://${uri.host}$portPart" to ""
                }
            }
        }

        val cleanHost = profile.host
            .removePrefix("http://")
            .removePrefix("https://")
            .trim()
            .trimEnd('/')
            .substringBefore(":")
        val origin = if (cleanHost.isBlank()) "" else "http://$cleanHost"
        return origin to ""
    }

    suspend fun fetchFleetSnapshots(): List<JSONObject> = coroutineScope {
        config.profiles.map { profile ->
            async(Dispatchers.IO) {
                val ep = profile.effectiveEndpoint()
                if (ep.isBlank()) {
                    return@async JSONObject().apply {
                        put("profile", profile.toJsonObject())
                        put("online", false)
                        put("printState", "offline")
                    }
                }
                val url = "$ep/printer/objects/query?print_stats&display_status&virtual_sdcard&heater_bed&extruder"
                val req = buildTargetRequest(url, profile).get().build()
                try {
                    generalHttp.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) {
                            return@async JSONObject().apply {
                                put("profile", profile.toJsonObject())
                                put("online", false)
                                put("printState", "offline")
                            }
                        }
                        val status = JSONObject(res.body.string())
                            .optJSONObject("result")
                            ?.optJSONObject("status")
                            ?: return@async JSONObject().apply {
                                put("profile", profile.toJsonObject())
                                put("online", false)
                                put("printState", "offline")
                            }
                        val ps = status.optJSONObject("print_stats")
                        val ds = status.optJSONObject("display_status")
                        val vsd = status.optJSONObject("virtual_sdcard")
                        val bed = status.optJSONObject("heater_bed")
                        val ext = status.optJSONObject("extruder")
                        val dsProg = ds?.optDouble("progress", 0.0)?.toFloat() ?: 0f
                        val vsdProg = vsd?.optDouble("progress", 0.0)?.toFloat() ?: 0f
                        val prog = (if (dsProg > 0f) dsProg else vsdProg).coerceIn(0f, 1f)
                        JSONObject().apply {
                            put("profile", profile.toJsonObject())
                            put("online", true)
                            put("printState", ps?.optString("state", "standby") ?: "standby")
                            put("filename", ps?.optString("filename", "") ?: "")
                            put("progress", prog)
                            put("extruderTemp", ext?.optDouble("temperature", 0.0) ?: 0.0)
                            put("extruderTarget", ext?.optDouble("target", 0.0) ?: 0.0)
                            put("bedTemp", bed?.optDouble("temperature", 0.0) ?: 0.0)
                            put("bedTarget", bed?.optDouble("target", 0.0) ?: 0.0)
                        }
                    }
                } catch (_: Exception) {
                    JSONObject().apply {
                        put("profile", profile.toJsonObject())
                        put("online", false)
                        put("printState", "offline")
                    }
                }
            }
        }.awaitAll()
    }

    fun httpClient() = generalHttp
    fun streamClient() = camStreamHttp
}

private suspend fun ApplicationCall.respondJson(obj: JSONObject, status: HttpStatusCode = HttpStatusCode.OK) {
    respondText(obj.toString(), ContentType.Application.Json, status)
}

fun main(args: Array<String>) {
    val portArg = args.firstOrNull { it.startsWith("--port=") }?.substringAfter("=")?.toIntOrNull()
    val port = portArg
        ?: System.getenv("KLIPPER_WEB_PORT")?.toIntOrNull()
        ?: System.getenv("PORT")?.toIntOrNull()
        ?: 8080
    val host = System.getenv("KLIPPER_WEB_HOST")?.ifBlank { null } ?: "0.0.0.0"

    val backend = KlipperWebBackend()
    backend.start()

    println("=================================================")
    println("  KlipperControl Web Server běží na http://$host:$port")
    println("  Data složka: ${WebDataPaths.dataDir().absolutePath}")
    println("=================================================")

    embeddedServer(Netty, port = port, host = host) {
        install(WebSockets) {
            pingPeriod = 15.seconds
            timeout = 20.seconds
            maxFrameSize = Long.MAX_VALUE
        }
        install(CORS) {
            anyHost()
            allowMethod(HttpMethod.Options)
            allowMethod(HttpMethod.Get)
            allowMethod(HttpMethod.Post)
            allowMethod(HttpMethod.Put)
            allowMethod(HttpMethod.Delete)
            allowHeader(HttpHeaders.ContentType)
            allowHeader(HttpHeaders.Authorization)
        }

        routing {
            webSocket("/ws") {
                send(Frame.Text(backend.buildLivePayloadJson().toString()))

                val stateJob = launch {
                    var lastSentMs = 0L
                    backend.stateChangeTick.collect {
                        val now = System.currentTimeMillis()
                        if (now - lastSentMs < 350L) {
                            delay(350L - (now - lastSentMs))
                        }
                        lastSentMs = System.currentTimeMillis()
                        runCatching { send(Frame.Text(backend.buildLivePayloadJson().toString())) }
                    }
                }
                val eventJob = launch {
                    backend.eventBus.collect { ev ->
                        runCatching { send(Frame.Text(ev.toString())) }
                    }
                }
                try {
                    for (frame in incoming) {
                        if (frame is Frame.Text && frame.readText() == "ping") {
                            send(Frame.Text("{\"type\":\"pong\"}"))
                        }
                    }
                } finally {
                    stateJob.cancel()
                    eventJob.cancel()
                }
            }

            route("/api") {
                get("/bootstrap") {
                    call.respondJson(backend.buildBootstrapJson())
                }

                get("/fleet") {
                    val snapshots = backend.fetchFleetSnapshots()
                    call.respondJson(JSONObject().put("items", JSONArray(snapshots)))
                }

                post("/profiles/select") {
                    val body = JSONObject(call.receiveText())
                    val id = body.optString("id", "")
                    val cfg = backend.config
                    if (cfg.profiles.none { it.id == id }) {
                        call.respondJson(JSONObject().put("error", "Profil nenalezen"), HttpStatusCode.NotFound)
                        return@post
                    }
                    backend.updateConfig(cfg.copy(activeProfileId = id), resetAutoOff = true)
                    call.respondJson(backend.buildBootstrapJson())
                }

                post("/profiles/toggle-remote") {
                    val body = JSONObject(call.receiveText())
                    val id = body.optString("id", backend.activeProfile()?.id.orEmpty())
                    val cfg = backend.config
                    val target = cfg.profiles.firstOrNull { it.id == id }
                    if (target == null) {
                        call.respondJson(JSONObject().put("error", "Profil nenalezen"), HttpStatusCode.NotFound)
                        return@post
                    }
                    val desired = if (body.has("useRemote")) body.optBoolean("useRemote") else !target.useRemote
                    val updated = target.copy(useRemote = desired)
                    backend.updateConfig(
                        cfg.copy(profiles = cfg.profiles.map { if (it.id == id) updated else it }),
                        resetAutoOff = false
                    )
                    call.respondJson(backend.buildBootstrapJson())
                }

                post("/profiles/save") {
                    val o = JSONObject(call.receiveText())
                    val rawId = o.optString("id", "").trim()
                    val id = rawId.ifBlank { UUID.randomUUID().toString() }
                    val profile = PrinterProfile(
                        id = id,
                        name = o.optString("name", "Klipper").trim().ifBlank { "Klipper" },
                        host = o.optString("host", "").trim(),
                        port = o.optString("port", "7125").trim().ifBlank { "7125" },
                        remoteUrl = o.optString("remote_url", o.optString("remoteUrl", "")).trim(),
                        useRemote = o.optBoolean("use_remote", o.optBoolean("useRemote", false)),
                        remoteToken = o.optString("remote_token", o.optString("remoteToken", "")).trim(),
                        fallbackCamUrl = o.optString("cam_url", o.optString("fallbackCamUrl", "")).trim(),
                        fallbackCamMode = WebRtcMode.entries.firstOrNull {
                            it.name == o.optString("cam_mode", o.optString("fallbackCamMode", ""))
                        } ?: WebRtcMode.CAMERA_STREAMER,
                        powerMode = PowerMode.entries.firstOrNull {
                            it.name == o.optString("power_mode", o.optString("powerMode", "NONE"))
                        } ?: PowerMode.NONE,
                        shellyHost = o.optString("shelly_host", o.optString("shellyHost", "")).trim(),
                        shellyRemoteUrl = o.optString("shelly_remote_url", o.optString("shellyRemoteUrl", "")).trim(),
                        mqttPrefix = o.optString("mqtt_prefix", o.optString("mqttPrefix", "")).trim()
                    )
                    val cfg = backend.config
                    val exists = cfg.profiles.any { it.id == id }
                    val updatedList = if (exists) {
                        cfg.profiles.map { if (it.id == id) profile else it }
                    } else {
                        cfg.profiles + profile
                    }
                    val activeId = if (cfg.activeProfileId.isBlank() || !exists) id else cfg.activeProfileId
                    backend.updateConfig(cfg.copy(profiles = updatedList, activeProfileId = activeId))
                    call.respondJson(backend.buildBootstrapJson())
                }

                delete("/profiles/{id}") {
                    val id = call.parameters["id"].orEmpty()
                    val cfg = backend.config
                    val remaining = cfg.profiles.filterNot { it.id == id }
                    val nextActive = if (cfg.activeProfileId == id) remaining.firstOrNull()?.id.orEmpty() else cfg.activeProfileId
                    backend.updateConfig(cfg.copy(profiles = remaining, activeProfileId = nextActive), resetAutoOff = true)
                    call.respondJson(backend.buildBootstrapJson())
                }

                post("/settings") {
                    val o = JSONObject(call.receiveText())
                    var cfg = backend.config

                    o.optJSONObject("mqtt")?.let { m ->
                        cfg = cfg.copy(
                            mqttConfig = MqttConfig(
                                host = m.optString("host", cfg.mqttConfig.host).trim(),
                                port = m.optString("port", cfg.mqttConfig.port).trim().ifBlank { "1883" },
                                user = m.optString("user", cfg.mqttConfig.user).trim(),
                                pass = m.optString("pass", cfg.mqttConfig.pass)
                            )
                        )
                    }
                    if (o.has("language")) {
                        val langCode = o.optString("language", "auto").trim().ifBlank { "auto" }.lowercase()
                        cfg = cfg.copy(languageCode = langCode)
                    }
                    if (o.has("snapshotIntervalMs")) {
                        cfg = cfg.copy(snapshotIntervalMs = o.optLong("snapshotIntervalMs", cfg.snapshotIntervalMs).coerceIn(250L, 10000L))
                    }
                    if (o.has("autoSwitchLanCf")) {
                        cfg = cfg.copy(autoSwitchLanCf = o.optBoolean("autoSwitchLanCf", cfg.autoSwitchLanCf))
                    }
                    if (o.has("dashboardCards") || o.has("dashboard_cards")) {
                        val arr = o.optJSONArray("dashboardCards") ?: o.optJSONArray("dashboard_cards")
                        cfg = cfg.copy(dashboardCards = WebConfigStore.parseDashboardCardsJsonArray(arr))
                    }
                    if (o.has("orcaSlicerPath") || o.has("orca_slicer_path")) {
                        val p = o.optString("orcaSlicerPath", o.optString("orca_slicer_path", "")).trim()
                        cfg = cfg.copy(orcaSlicerPath = p)
                    }
                    o.optJSONObject("energySettings")?.let { e ->
                        WebEnergyTracker.saveSettings(
                            EnergySettings(
                                pricePerKwh = e.optDouble("pricePerKwh", 6.0).coerceAtLeast(0.0),
                                estimatedAvgWatts = e.optDouble("estimatedAvgWatts", 150.0).coerceAtLeast(1.0),
                                currency = e.optString("currency", "Kč").ifBlank { "Kč" },
                                maxWattsAlert = e.optDouble("maxWattsAlert", 0.0).coerceAtLeast(0.0)
                            )
                        )
                    }

                    backend.updateConfig(cfg)
                    call.respondJson(backend.buildBootstrapJson())
                }

                get("/languages") {
                    call.respondJson(JSONObject().put("languages", WebLanguageStore.toJsonArray()))
                }

                post("/languages/upload") {
                    val rawText = call.receiveText()
                    val parsedBody = runCatching { JSONObject(rawText) }.getOrNull()
                    if (parsedBody == null) {
                        call.respondJson(JSONObject().put("error", "Neplatný JSON"), HttpStatusCode.BadRequest)
                        return@post
                    }
                    val contentJson = if (parsedBody.has("content")) parsedBody.optString("content", "") else rawText
                    val fileNameHint = parsedBody.optString("fileName", "")
                    val codeOverride = parsedBody.optString("code", "")
                    val nameOverride = parsedBody.optString("name", "")
                    val activate = parsedBody.optBoolean("activate", false)
                    WebLanguageStore.savePack(
                        rawJson = contentJson,
                        fileNameHint = fileNameHint,
                        codeOverride = codeOverride,
                        nameOverride = nameOverride
                    ).onSuccess { pack ->
                        if (activate) {
                            backend.updateConfig(backend.config.copy(languageCode = pack.code))
                        }
                        call.respondJson(backend.buildBootstrapJson().apply {
                            put("savedLanguageCode", pack.code)
                        })
                    }.onFailure { err ->
                        call.respondJson(
                            JSONObject().put("error", err.message ?: "Neplatný jazykový soubor"),
                            HttpStatusCode.BadRequest
                        )
                    }
                }

                delete("/languages/{code}") {
                    val code = call.parameters["code"].orEmpty()
                    WebLanguageStore.deletePack(code)
                    if (backend.config.languageCode.equals(code, ignoreCase = true)) {
                        backend.updateConfig(backend.config.copy(languageCode = "auto"))
                    }
                    call.respondJson(backend.buildBootstrapJson())
                }

                get("/theme") {
                    call.respondJson(WebThemeStore.toJsonObject(WebThemeStore.load()))
                }

                post("/theme") {
                    val obj = runCatching { JSONObject(call.receiveText()) }.getOrNull()
                    if (obj == null) {
                        call.respondJson(JSONObject().put("error", "Neplatný JSON"), HttpStatusCode.BadRequest)
                        return@post
                    }
                    val theme = WebThemeStore.fromJsonObject(obj)
                    WebThemeStore.save(theme)
                    call.respondJson(backend.buildBootstrapJson())
                }

                post("/theme/reset") {
                    WebThemeStore.reset()
                    call.respondJson(backend.buildBootstrapJson())
                }

                get("/plugins") {
                    call.respondJson(JSONObject().put("plugins", WebPluginStore.toJsonArray()))
                }

                post("/plugins/install") {
                    val rawText = call.receiveText()
                    val body = runCatching { JSONObject(rawText) }.getOrNull()
                    if (body == null) {
                        call.respondJson(JSONObject().put("error", "Neplatný JSON"), HttpStatusCode.BadRequest)
                        return@post
                    }
                    val contentJson = if (body.has("content")) body.optString("content", "") else rawText
                    val fileNameHint = body.optString("fileName", "")
                    WebPluginStore.installPluginBundleJson(contentJson, fileNameHint)
                        .onSuccess { plugin ->
                            call.respondJson(backend.buildBootstrapJson().apply {
                                put("savedPluginId", plugin.id)
                            })
                        }
                        .onFailure { err ->
                            call.respondJson(
                                JSONObject().put("error", err.message ?: "Neplatný plugin"),
                                HttpStatusCode.BadRequest
                            )
                        }
                }

                post("/plugins/toggle") {
                    val body = runCatching { JSONObject(call.receiveText()) }.getOrNull()
                    val id = body?.optString("id", "")?.trim().orEmpty()
                    val enabled = body?.optBoolean("enabled", true) ?: true
                    if (id.isBlank() || !WebPluginStore.togglePlugin(id, enabled)) {
                        call.respondJson(JSONObject().put("error", "Plugin nenalezen"), HttpStatusCode.NotFound)
                        return@post
                    }
                    call.respondJson(backend.buildBootstrapJson())
                }

                delete("/plugins/{id}") {
                    val id = call.parameters["id"].orEmpty()
                    WebPluginStore.deletePlugin(id)
                    call.respondJson(backend.buildBootstrapJson())
                }

                get("/moonraker/proxy") {
                    val rawPath = call.request.queryParameters["path"].orEmpty().trim()
                    val allowedPrefixes = listOf("/printer/", "/server/", "/machine/", "/api/")
                    if (!rawPath.startsWith("/") || rawPath.contains("..") || allowedPrefixes.none { rawPath.startsWith(it) }) {
                        call.respondJson(JSONObject().put("error", "Nepovolená Moonraker cesta"), HttpStatusCode.BadRequest)
                        return@get
                    }
                    val profile = backend.activeProfile()
                    val ep = profile?.effectiveEndpoint()?.trimEnd('/').orEmpty()
                    if (ep.isBlank()) {
                        call.respondJson(JSONObject().put("error", "Offline"), HttpStatusCode.BadGateway)
                        return@get
                    }
                    val req = backend.buildTargetRequest("$ep$rawPath", profile).get().build()
                    val (code, bodyStr) = withContext(Dispatchers.IO) {
                        runCatching {
                            backend.httpClient().newCall(req).execute().use { res ->
                                res.code to res.body.string()
                            }
                        }.getOrElse { 502 to JSONObject().put("error", it.message ?: "Proxy error").toString() }
                    }
                    call.respondText(bodyStr.ifBlank { "{}" }, ContentType.Application.Json, HttpStatusCode.fromValue(code))
                }

                post("/moonraker/proxy") {
                    val o = runCatching { JSONObject(call.receiveText()) }.getOrNull()
                    val rawPath = o?.optString("path", "")?.trim().orEmpty()
                    val allowedPrefixes = listOf("/printer/", "/server/", "/machine/", "/api/")
                    if (!rawPath.startsWith("/") || rawPath.contains("..") || allowedPrefixes.none { rawPath.startsWith(it) }) {
                        call.respondJson(JSONObject().put("error", "Nepovolená Moonraker cesta"), HttpStatusCode.BadRequest)
                        return@post
                    }
                    val profile = backend.activeProfile()
                    val ep = profile?.effectiveEndpoint()?.trimEnd('/').orEmpty()
                    if (ep.isBlank()) {
                        call.respondJson(JSONObject().put("error", "Offline"), HttpStatusCode.BadGateway)
                        return@post
                    }
                    val payloadObj = o?.opt("body")
                    val bodyStr = when (payloadObj) {
                        is JSONObject, is JSONArray -> payloadObj.toString()
                        is String -> payloadObj
                        else -> "{}"
                    }
                    val req = backend.buildTargetRequest("$ep$rawPath", profile)
                        .post(bodyStr.toRequestBody("application/json".toMediaType()))
                        .build()
                    val (code, respStr) = withContext(Dispatchers.IO) {
                        runCatching {
                            backend.httpClient().newCall(req).execute().use { res ->
                                res.code to res.body.string()
                            }
                        }.getOrElse { 502 to JSONObject().put("error", it.message ?: "Proxy error").toString() }
                    }
                    call.respondText(respStr.ifBlank { "{}" }, ContentType.Application.Json, HttpStatusCode.fromValue(code))
                }

                get("/backup/export") {
                    val jsonStr = WebConfigStore.toJson(backend.config)
                    call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"klippercontrol-backup.json\"")
                    call.respondText(jsonStr, ContentType.Application.Json)
                }

                post("/backup/import") {
                    val raw = call.receiveText()
                    val parsed = WebConfigStore.importBackupJson(raw)
                    parsed.onSuccess { imported ->
                        backend.updateConfig(imported, resetAutoOff = true)
                        call.respondJson(backend.buildBootstrapJson())
                    }.onFailure { err ->
                        call.respondJson(JSONObject().put("error", err.message ?: "Neplatná záloha"), HttpStatusCode.BadRequest)
                    }
                }

                post("/printer/command") {
                    val o = JSONObject(call.receiveText())
                    val action = o.optString("action", "")
                    val m = backend.moonraker
                    when (action) {
                        "pause" -> m.pausePrint()
                        "resume" -> m.resumePrint()
                        "cancel" -> m.cancelPrint()
                        "estop" -> m.emergencyStop()
                        "restart_klipper" -> m.restartKlipper()
                        "firmware_restart" -> m.firmwareRestart()
                        "reboot_host" -> m.rebootHost()
                        "bed_mesh" -> m.bedMeshCalibrate()
                        "motors_off" -> m.motorsOff()
                        "save_config" -> m.saveConfig()
                        "cooldown" -> m.cooldownAll()
                        "detach_tool" -> m.detachToolhead()
                        "clear_console" -> m.clearConsole()
                        "gcode" -> m.sendGcode(o.optString("script", ""))
                        "home" -> m.home(o.optString("axes", ""))
                        "jog" -> m.jog(
                            axis = o.optString("axis", "X"),
                            dist = o.optDouble("dist", 0.0).toFloat(),
                            feedrate = o.optInt("feedrate", 6000)
                        )
                        "extrude" -> m.extrude(
                            dist = o.optDouble("dist", 0.0).toFloat(),
                            feedrate = o.optInt("feedrate", 300)
                        )
                        "tool_temp" -> m.setToolheadTemp(o.optString("objectName", "extruder"), o.optInt("temp", 0))
                        "bed_temp" -> m.setBedTemp(o.optInt("temp", 0))
                        "select_tool" -> m.selectToolhead(o.optInt("index", 0))
                        "load_filament" -> m.loadFilament(o.optInt("index", 0), o.optInt("temp", 210))
                        "unload_filament" -> m.unloadFilament(o.optInt("index", 0), o.optInt("temp", 210))
                        "fan" -> {
                            val obj = o.optString("objectName", "fan")
                            val fan = m.state.value.fans.firstOrNull { it.objectName == obj }
                                ?: FanState(
                                    objectName = obj,
                                    label = obj,
                                    speed = 0f,
                                    isGeneric = obj.startsWith("fan_generic "),
                                    controllable = obj == "fan" || obj.startsWith("fan_generic ")
                                )
                            m.setFanSpeed(fan, o.optDouble("speed", 0.0).toFloat())
                        }
                        "light" -> {
                            val obj = o.optString("objectName", "")
                            val light = m.state.value.lights.firstOrNull { it.objectName == obj }
                            if (light != null) m.setLightBrightness(light, o.optDouble("brightness", 0.0).toFloat())
                        }
                        "z_offset" -> m.adjustZOffset(o.optDouble("delta", 0.0))
                        "speed_factor" -> m.setSpeedFactor(o.optInt("percent", 100))
                        "extrude_factor" -> m.setExtrudeFactor(o.optInt("percent", 100))
                        "velocity_limit" -> m.setVelocityLimit(
                            velocity = if (o.has("velocity")) o.optDouble("velocity") else null,
                            accel = if (o.has("accel")) o.optDouble("accel") else null,
                            minCruiseRatio = if (o.has("minCruiseRatio") && !o.isNull("minCruiseRatio")) o.optDouble("minCruiseRatio") else null,
                            accelToDecel = if (o.has("accelToDecel") && !o.isNull("accelToDecel")) o.optDouble("accelToDecel") else null,
                            scv = if (o.has("scv")) o.optDouble("scv") else null
                        )
                        "pressure_advance" -> m.setPressureAdvance(
                            advance = o.optDouble("advance", 0.0),
                            smoothTime = if (o.has("smoothTime")) o.optDouble("smoothTime") else null,
                            extruder = o.optString("extruder", "").ifBlank { null }
                        )
                        "retraction" -> m.setFirmwareRetraction(
                            retractLength = if (o.has("retractLength")) o.optDouble("retractLength") else null,
                            retractSpeed = if (o.has("retractSpeed")) o.optDouble("retractSpeed") else null,
                            unretractExtra = if (o.has("unretractExtra")) o.optDouble("unretractExtra") else null,
                            unretractSpeed = if (o.has("unretractSpeed")) o.optDouble("unretractSpeed") else null
                        )
                        "exclude_object" -> m.excludeObject(o.optString("name", ""))
                        "pid_calibrate" -> m.pidCalibrate(o.optString("heater", "extruder"), o.optInt("target", 200))
                        "bed_mesh_load" -> m.loadBedMeshProfile(o.optString("name", ""))
                        "bed_mesh_save" -> m.saveBedMeshProfile(o.optString("name", "default"))
                        "bed_mesh_remove" -> m.removeBedMeshProfile(o.optString("name", ""))
                        "bed_mesh_clear" -> m.clearBedMesh()
                        "probe_calibrate" -> m.probeCalibrate()
                        "testz" -> m.testZ(o.optDouble("delta", 0.0))
                        "probe_accept" -> m.probeAccept()
                        "probe_abort" -> m.probeAbort()
                        "screws_tilt" -> m.screwsTiltCalculate()
                        "shaper_calibrate" -> m.shaperCalibrate(o.optString("axis", "").ifBlank { null })
                        "z_tilt_adjust" -> m.zTiltAdjust()
                        "quad_gantry_level" -> m.quadGantryLevel()
                        "preheat" -> m.preheat(o.optInt("nozzle", 210), o.optInt("bed", 60))
                        "chamber_temp" -> m.setChamberTarget(o.optString("heaterName", ""), o.optInt("target", 0))
                        "chamber_wait" -> m.waitChamberTemp(o.optString("heaterName", ""), o.optInt("target", 0))
                        "breath_reset" -> m.resetPandaBreath()
                        "breath_filter" -> m.setBreathFilter(o.optBoolean("on", false))
                        "ace_feed" -> m.aceFeed(o.optInt("unit", 0), o.optInt("slot", 0), o.optInt("length", 50))
                        "ace_retract" -> m.aceRetract(o.optInt("unit", 0), o.optInt("slot", 0), o.optInt("length", 50))
                        "ace_stop" -> m.aceStop(o.optInt("unit", 0), o.optInt("slot", 0))
                        "ace_park" -> m.aceParkToToolhead(o.optInt("unit", 0), o.optInt("slot", 0))
                        "ace_change_tool" -> m.aceChangeTool(o.optInt("tool", 0))
                        "ace_start_dryer" -> m.aceStartDryer(o.optInt("unit", 0), o.optInt("temp", 50), o.optInt("duration", 240))
                        "ace_stop_dryer" -> m.aceStopDryer(o.optInt("unit", 0))
                        "ace_feed_assist" -> m.aceSetFeedAssist(o.optInt("unit", 0), o.optInt("slot", 0), o.optBoolean("enable", true))
                        else -> {
                            call.respondJson(JSONObject().put("error", "Neznámá akce: $action"), HttpStatusCode.BadRequest)
                            return@post
                        }
                    }
                    call.respondJson(JSONObject().put("ok", true))
                }

                post("/power/toggle") {
                    val o = JSONObject(call.receiveText())
                    val on = if (o.has("on")) o.optBoolean("on") else !backend.powerController.state.value.isOn
                    backend.powerController.setPower(on)
                    call.respondJson(JSONObject().put("ok", true))
                }

                post("/power/auto-off") {
                    val o = JSONObject(call.receiveText())
                    val enabled = if (o.has("enabled")) o.optBoolean("enabled") else !backend.autoPowerOffFlow.value
                    backend.autoPowerOffFlow.value = enabled
                    backend.stateChangeTick.tryEmit(Unit)
                    call.respondJson(JSONObject().put("autoPowerOff", enabled))
                }

                post("/power/device") {
                    val o = JSONObject(call.receiveText())
                    val device = o.optString("device", "")
                    val action = o.optString("action", "toggle")
                    val (ok, err) = backend.moonraker.setDevicePower(device, action)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Chyba napájení"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("ok", true))
                    }
                }

                post("/power/device/refresh") {
                    backend.moonraker.fetchDevicePower()
                    call.respondJson(JSONObject().put("ok", true))
                }

                get("/system/stats") {
                    val stats = backend.moonraker.fetchSystemStatsJson()
                    if (stats == null) {
                        call.respondJson(JSONObject().put("error", "Statistiky nejsou dostupné"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(stats)
                    }
                }

                get("/system/log") {
                    val name = call.request.queryParameters["name"]?.trim().orEmpty()
                    val clean = if (name == "moonraker.log") "moonraker.log" else "klippy.log"
                    val (content, err) = backend.moonraker.fetchLogTail(clean)
                    if (content == null) {
                        call.respondJson(JSONObject().put("error", err ?: "Log není dostupný"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("name", clean).put("content", content))
                    }
                }

                post("/system/service") {
                    val o = JSONObject(call.receiveText())
                    val service = o.optString("service", "")
                    val action = o.optString("action", "restart")
                    if (service.isBlank()) {
                        call.respondJson(JSONObject().put("error", "Chybí název služby"), HttpStatusCode.BadRequest)
                        return@post
                    }
                    val (ok, err) = backend.moonraker.controlService(service, action)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Chyba služby"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("ok", true))
                    }
                }

                get("/system/updates") {
                    val updates = backend.moonraker.fetchUpdateStatusJson()
                    call.respondJson(updates)
                }

                post("/system/upgrade") {
                    val o = JSONObject(call.receiveText())
                    val target = o.optString("target", "all").ifBlank { "all" }
                    val (ok, err) = backend.moonraker.upgradeUpdateTarget(target)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Aktualizace selhala"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("ok", true))
                    }
                }

                get("/timelapse/settings") {
                    val cfg = backend.moonraker.fetchTimelapseSettingsJson()
                    if (cfg == null) {
                        call.respondJson(JSONObject().put("supported", false))
                    } else {
                        call.respondJson(JSONObject().put("supported", true).put("settings", cfg))
                    }
                }

                post("/timelapse/settings") {
                    val o = JSONObject(call.receiveText())
                    val (ok, err) = backend.moonraker.updateTimelapseSettingsJson(o)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Timelapse chyba"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("ok", true))
                    }
                }

                post("/timelapse/render") {
                    val (ok, err) = backend.moonraker.renderTimelapse()
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Timelapse render chyba"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("ok", true))
                    }
                }

                post("/job-queue/enqueue") {
                    val o = JSONObject(call.receiveText())
                    val list = mutableListOf<String>()
                    o.optJSONArray("filenames")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val fn = arr.optString(i, "").trim()
                            if (fn.isNotBlank()) list.add(fn)
                        }
                    }
                    if (list.isEmpty()) {
                        val single = o.optString("filename", "").trim()
                        if (single.isNotBlank()) list.add(single)
                    }
                    val reset = o.optBoolean("reset", false)
                    val (ok, err) = backend.moonraker.enqueueJobs(list, reset)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Přidání do fronty selhalo"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("ok", true))
                    }
                }

                post("/job-queue/start") {
                    val (ok, err) = backend.moonraker.startJobQueue()
                    if (!ok) call.respondJson(JSONObject().put("error", err ?: "Chyba fronty"), HttpStatusCode.BadGateway)
                    else call.respondJson(JSONObject().put("ok", true))
                }

                post("/job-queue/pause") {
                    val (ok, err) = backend.moonraker.pauseJobQueue()
                    if (!ok) call.respondJson(JSONObject().put("error", err ?: "Chyba fronty"), HttpStatusCode.BadGateway)
                    else call.respondJson(JSONObject().put("ok", true))
                }

                post("/job-queue/remove") {
                    val o = JSONObject(call.receiveText())
                    val ids = mutableListOf<String>()
                    o.optJSONArray("jobIds")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val id = arr.optString(i, "").trim()
                            if (id.isNotBlank()) ids.add(id)
                        }
                    }
                    if (ids.isEmpty()) {
                        val single = o.optString("jobId", "").trim()
                        if (single.isNotBlank()) ids.add(single)
                    }
                    val (ok, err) = backend.moonraker.removeJobQueue(ids)
                    if (!ok) call.respondJson(JSONObject().put("error", err ?: "Chyba odebrání"), HttpStatusCode.BadGateway)
                    else call.respondJson(JSONObject().put("ok", true))
                }

                post("/job-queue/clear") {
                    val (ok, err) = backend.moonraker.clearJobQueue()
                    if (!ok) call.respondJson(JSONObject().put("error", err ?: "Chyba vymazání"), HttpStatusCode.BadGateway)
                    else call.respondJson(JSONObject().put("ok", true))
                }

                post("/job-queue/refresh") {
                    backend.moonraker.fetchJobQueue()
                    call.respondJson(JSONObject().put("ok", true))
                }

                post("/spoolman/select") {
                    val o = JSONObject(call.receiveText())
                    val spoolId = if (o.isNull("spoolId") || !o.has("spoolId")) null else o.optInt("spoolId", -1).takeIf { it > 0 }
                    val (ok, err) = backend.moonraker.setActiveSpool(spoolId)
                    if (!ok) call.respondJson(JSONObject().put("error", err ?: "Chyba Spoolmanu"), HttpStatusCode.BadGateway)
                    else call.respondJson(JSONObject().put("ok", true))
                }

                post("/spoolman/refresh") {
                    backend.moonraker.fetchSpoolman()
                    call.respondJson(JSONObject().put("ok", true))
                }

                post("/announcements/dismiss") {
                    val o = JSONObject(call.receiveText())
                    val entryId = o.optString("entryId", "")
                    val (ok, err) = backend.moonraker.dismissAnnouncement(entryId)
                    if (!ok) call.respondJson(JSONObject().put("error", err ?: "Chyba oznámení"), HttpStatusCode.BadGateway)
                    else call.respondJson(JSONObject().put("ok", true))
                }

                post("/announcements/refresh") {
                    backend.moonraker.fetchAnnouncements()
                    call.respondJson(JSONObject().put("ok", true))
                }

                post("/filaments") {
                    val o = JSONObject(call.receiveText())
                    val idx = o.optInt("index", 0).coerceIn(0, 3)
                    val colorHex = when {
                        o.has("colorHex") -> o.optLong("colorHex")
                        o.has("colorCss") -> {
                            val clean = o.optString("colorCss", "#3B82F6").removePrefix("#")
                            (clean.toLongOrNull(16) ?: 0x3B82F6L) or 0xFF000000L
                        }
                        else -> FilamentPalette[idx % FilamentPalette.size]
                    }
                    val material = o.optString("material", "PLA").ifBlank { "PLA" }
                    val temp = o.optInt("temp", 210).coerceIn(150, 350)
                    WebFilamentStore.updateSlot(
                        idx,
                        FilamentSlotInfo(
                            material = material,
                            colorHex = colorHex,
                            temp = temp
                        )
                    )
                    val tool = backend.moonraker.state.value.toolheads.getOrNull(idx)
                    if (backend.moonraker.state.value.supportsPrinterFilamentConfig && tool?.filamentEditable != false) {
                        backend.moonraker.setFilamentConfig(idx, material, colorHex)
                    }
                    call.respondJson(JSONObject().put("filaments", WebFilamentStore.toJsonArray()))
                }

                get("/files") {
                    val root = call.request.queryParameters["root"] ?: "gcodes"
                    val (items, err) = backend.moonraker.listFiles(root)
                    if (err != null) {
                        call.respondJson(JSONObject().put("error", err), HttpStatusCode.BadGateway)
                        return@get
                    }
                    val arr = JSONArray().apply {
                        items.forEach { f ->
                            put(JSONObject().apply {
                                put("path", f.path)
                                put("size", f.size)
                                put("modified", f.modified)
                            })
                        }
                    }
                    call.respondJson(JSONObject().put("items", arr))
                }

                get("/files/thumbnail") {
                    val path = call.request.queryParameters["path"].orEmpty()
                    if (path.isBlank()) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val bytes = backend.moonraker.fetchGcodeThumbnailBytes(path)
                    if (bytes == null || bytes.isEmpty()) {
                        call.respond(HttpStatusCode.NotFound)
                    } else {
                        val ctype = if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) {
                            ContentType.Image.JPEG
                        } else {
                            ContentType.Image.PNG
                        }
                        call.respondBytes(bytes, ctype)
                    }
                }

                get("/files/download") {
                    val root = call.request.queryParameters["root"] ?: "gcodes"
                    val path = call.request.queryParameters["path"].orEmpty()
                    val (bytes, err) = backend.moonraker.downloadFileBytes(root, path)
                    if (bytes == null) {
                        call.respondJson(JSONObject().put("error", err ?: "Nenalezeno"), HttpStatusCode.NotFound)
                        return@get
                    }
                    val filename = path.substringAfterLast("/").ifBlank { "file" }
                    val ctype = when {
                        filename.endsWith(".mp4", true) -> ContentType.Video.MP4
                        filename.endsWith(".webm", true) -> ContentType.parse("video/webm")
                        filename.endsWith(".jpg", true) || filename.endsWith(".jpeg", true) -> ContentType.Image.JPEG
                        filename.endsWith(".png", true) -> ContentType.Image.PNG
                        filename.endsWith(".webp", true) -> ContentType.parse("image/webp")
                        filename.endsWith(".cfg", true) || filename.endsWith(".conf", true) || filename.endsWith(".txt", true) || filename.endsWith(".log", true) -> ContentType.Text.Plain
                        else -> ContentType.Application.OctetStream
                    }
                    if (call.request.queryParameters["inline"] != "1") {
                        call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"$filename\"")
                    }
                    call.respondBytes(bytes, ctype)
                }

                get("/files/gcode-preview") {
                    val path = call.request.queryParameters["path"].orEmpty().trim()
                    if (path.isBlank()) {
                        call.respondJson(JSONObject().put("error", "Chybí cesta"), HttpStatusCode.BadRequest)
                        return@get
                    }
                    val (obj, err) = backend.moonraker.fetchGcodeToolpathJson(path)
                    if (obj == null) {
                        call.respondJson(JSONObject().put("error", err ?: "Náhled není dostupný"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(obj)
                    }
                }

                post("/files/upload") {
                    val multipart = call.receiveMultipart()
                    var root = "gcodes"
                    var targetDir = ""
                    var startPrint = false
                    var fileName = ""
                    var fileBytes: ByteArray? = null

                    multipart.forEachPart { part ->
                        when (part) {
                            is PartData.FormItem -> {
                                when (part.name) {
                                    "root" -> root = part.value.ifBlank { "gcodes" }
                                    "path" -> targetDir = part.value.trim().trim('/')
                                    "print" -> startPrint = part.value.equals("true", true)
                                }
                            }
                            is PartData.FileItem -> {
                                fileName = part.originalFileName ?: "upload.gcode"
                                fileBytes = part.provider().toByteArray()
                            }
                            else -> {}
                        }
                        part.dispose()
                    }

                    val bytes = fileBytes
                    if (bytes == null || fileName.isBlank()) {
                        call.respondJson(JSONObject().put("error", "Chybí soubor"), HttpStatusCode.BadRequest)
                        return@post
                    }
                    val fullPath = if (targetDir.isNotBlank()) "$targetDir/$fileName" else fileName
                    val (ok, err) = backend.moonraker.uploadFileBytes(root, fullPath, bytes, startPrint)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Nahrání selhalo"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("ok", true))
                    }
                }

                post("/files/start") {
                    val o = JSONObject(call.receiveText())
                    val path = o.optString("path", "")
                    if (path.isBlank()) {
                        call.respondJson(JSONObject().put("error", "Chybí cesta"), HttpStatusCode.BadRequest)
                        return@post
                    }
                    backend.moonraker.startPrint(path)
                    call.respondJson(JSONObject().put("ok", true))
                }

                post("/files/delete") {
                    val o = JSONObject(call.receiveText())
                    val root = o.optString("root", "gcodes")
                    val path = o.optString("path", "")
                    val (ok, err) = backend.moonraker.deleteFile(root, path)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Mazání selhalo"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("ok", true))
                    }
                }

                post("/files/move") {
                    val o = JSONObject(call.receiveText())
                    val source = o.optString("source", "")
                    val dest = o.optString("dest", "")
                    val (ok, err) = backend.moonraker.moveFile(source, dest)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Přesun selhal"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("ok", true))
                    }
                }

                get("/files/metadata") {
                    val path = call.request.queryParameters["path"].orEmpty()
                    if (path.isBlank()) {
                        call.respondJson(JSONObject().put("error", "Chybí cesta"), HttpStatusCode.BadRequest)
                        return@get
                    }
                    val meta = backend.moonraker.fetchFileMetadataJson(path)
                    call.respondJson(meta ?: JSONObject())
                }

                post("/files/save-text") {
                    val o = JSONObject(call.receiveText())
                    val root = o.optString("root", "config").ifBlank { "config" }
                    val path = o.optString("path", "").trim().trimStart('/')
                    val content = o.optString("content", "")
                    val restart = o.optBoolean("restart", false)
                    if (path.isBlank()) {
                        call.respondJson(JSONObject().put("error", "Chybí cesta"), HttpStatusCode.BadRequest)
                        return@post
                    }
                    val (ok, err) = backend.moonraker.uploadFileBytes(
                        root = root,
                        path = path,
                        bytes = content.toByteArray(Charsets.UTF_8),
                        startPrint = false
                    )
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Uložení selhalo"), HttpStatusCode.BadGateway)
                        return@post
                    }
                    if (restart && root == "config") {
                        backend.moonraker.firmwareRestart()
                    }
                    call.respondJson(JSONObject().put("ok", true))
                }

                post("/files/mkdir") {
                    val o = JSONObject(call.receiveText())
                    val root = o.optString("root", "gcodes").ifBlank { "gcodes" }
                    val path = o.optString("path", "").trim().trim('/')
                    val (ok, err) = backend.moonraker.createDirectory(root, path)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Vytvoření složky selhalo"), HttpStatusCode.BadGateway)
                    } else {
                        call.respondJson(JSONObject().put("ok", true))
                    }
                }

                route("/slicer") {
                    get("/status") {
                        val pName = backend.activeProfile()?.name.orEmpty()
                        val pKey = backend.activeProfile()?.id.orEmpty().ifBlank { pName }
                        val statusJson = backend.slicer.buildStatusJson(
                            customPath = backend.config.orcaSlicerPath,
                            profileName = pName,
                            state = backend.moonraker.state.value,
                            printerKey = pKey
                        )
                        call.respondJson(statusJson)
                    }

                    post("/config") {
                        val o = runCatching { JSONObject(call.receiveText()) }.getOrNull() ?: JSONObject()
                        val path = o.optString("orcaSlicerPath", "").trim()
                        backend.updateConfig(backend.config.copy(orcaSlicerPath = path))
                        val pName = backend.activeProfile()?.name.orEmpty()
                        val pKey = backend.activeProfile()?.id.orEmpty().ifBlank { pName }
                        val statusJson = backend.slicer.buildStatusJson(
                            customPath = path,
                            profileName = pName,
                            state = backend.moonraker.state.value,
                            printerKey = pKey
                        )
                        call.respondJson(statusJson)
                    }

                    get("/presets") {
                        val pKey = backend.activeProfile()?.id.orEmpty().ifBlank { backend.activeProfile()?.name.orEmpty() }
                        call.respondJson(backend.slicer.getPresetsJson(pKey))
                    }

                    post("/presets") {
                        val o = runCatching { JSONObject(call.receiveText()) }.getOrNull() ?: JSONObject()
                        val pKey = backend.activeProfile()?.id.orEmpty().ifBlank { backend.activeProfile()?.name.orEmpty() }
                        call.respondJson(backend.slicer.savePresetJson(pKey, o))
                    }

                    delete("/presets") {
                        val id = call.request.queryParameters["id"].orEmpty().trim()
                        val pKey = backend.activeProfile()?.id.orEmpty().ifBlank { backend.activeProfile()?.name.orEmpty() }
                        if (id.isBlank()) {
                            call.respondJson(JSONObject().put("error", "Missing preset id"), HttpStatusCode.BadRequest)
                            return@delete
                        }
                        call.respondJson(backend.slicer.deletePresetJson(pKey, id))
                    }

                    post("/parse-model") {
                        val multipart = call.receiveMultipart()
                        var fileName = "model.stl"
                        var fileBytes: ByteArray? = null
                        multipart.forEachPart { part ->
                            if (part is PartData.FileItem) {
                                fileName = part.originalFileName ?: "model.stl"
                                fileBytes = part.provider().toByteArray()
                            }
                            part.dispose()
                        }
                        val bytes = fileBytes
                        if (bytes == null || bytes.isEmpty()) {
                            call.respondJson(JSONObject().put("error", "Missing model file"), HttpStatusCode.BadRequest)
                            return@post
                        }
                        backend.slicer.parseModelForPreviewJson(fileName, bytes)
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondJson(JSONObject().put("error", it.message ?: "Parse failed"), HttpStatusCode.BadRequest) }
                    }

                    get("/profiles/vendors") {
                        val force = call.request.queryParameters["refresh"] == "1"
                        val vendorsJson = backend.slicer.fetchVendorsJson(force)
                        call.respondJson(vendorsJson)
                    }

                    get("/profiles/bundle") {
                        val vendor = call.request.queryParameters["vendor"].orEmpty().trim()
                        val force = call.request.queryParameters["refresh"] == "1"
                        if (vendor.isBlank()) {
                            call.respondJson(JSONObject().put("error", "Chybí vendor"), HttpStatusCode.BadRequest)
                            return@get
                        }
                        backend.slicer.fetchBundleJson(vendor, force)
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondJson(JSONObject().put("error", it.message ?: "Chyba profilu"), HttpStatusCode.BadGateway) }
                    }

                    post("/profiles/resolve") {
                        val o = runCatching { JSONObject(call.receiveText()) }.getOrNull() ?: JSONObject()
                        val vendor = o.optString("vendor", "").trim()
                        val name = o.optString("name", "").trim()
                        val type = o.optString("type", "PROCESS").trim()
                        val force = o.optBoolean("forceRefresh", false)
                        if (vendor.isBlank() || name.isBlank()) {
                            call.respondJson(JSONObject().put("error", "Chybí vendor nebo název profilu"), HttpStatusCode.BadRequest)
                            return@post
                        }
                        backend.slicer.resolveProfileJson(vendor, name, type, force)
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondJson(JSONObject().put("error", it.message ?: "Nelze načíst profil"), HttpStatusCode.BadGateway) }
                    }

                    post("/slice") {
                        val multipart = call.receiveMultipart()
                        var fileName = "model.stl"
                        var fileBytes: ByteArray? = null
                        var useCube = false
                        var paramsRaw = "{}"

                        multipart.forEachPart { part ->
                            when (part) {
                                is PartData.FormItem -> {
                                    when (part.name) {
                                        "params" -> paramsRaw = part.value
                                        "useCalibrationCube" -> useCube = part.value.equals("true", true)
                                    }
                                }
                                is PartData.FileItem -> {
                                    fileName = part.originalFileName ?: "model.stl"
                                    fileBytes = part.provider().toByteArray()
                                }
                                else -> {}
                            }
                            part.dispose()
                        }

                        val paramsJson = runCatching { JSONObject(paramsRaw) }.getOrDefault(JSONObject())
                        backend.slicer.slice(
                            customBinaryPath = backend.config.orcaSlicerPath,
                            profileName = backend.activeProfile()?.name.orEmpty(),
                            state = backend.moonraker.state.value,
                            fileName = fileName,
                            fileBytes = fileBytes,
                            useCalibrationCube = useCube || fileBytes == null,
                            paramsJson = paramsJson
                        ).onSuccess { resJson ->
                            call.respondJson(resJson)
                        }.onFailure { err ->
                            call.respondJson(
                                JSONObject().put("error", err.message ?: "Slicování selhalo"),
                                HttpStatusCode.BadRequest
                            )
                        }
                    }

                    get("/gcode-preview") {
                        val jobId = call.request.queryParameters["jobId"].orEmpty().trim()
                        val job = backend.slicer.getJob(jobId)
                        if (job == null || !job.gcodeFile.exists()) {
                            call.respondJson(JSONObject().put("error", "Slicovaný G-code nenalezen"), HttpStatusCode.NotFound)
                            return@get
                        }
                        val json = withContext(Dispatchers.IO) {
                            job.gcodeFile.inputStream().use { input ->
                                WebGcodeToolpathParser.parseToJson(job.outputName, input)
                            }
                        }
                        call.respondJson(json)
                    }

                    get("/download") {
                        val jobId = call.request.queryParameters["jobId"].orEmpty().trim()
                        val job = backend.slicer.getJob(jobId)
                        if (job == null || !job.gcodeFile.exists()) {
                            call.respondJson(JSONObject().put("error", "Slicovaný G-code nenalezen"), HttpStatusCode.NotFound)
                            return@get
                        }
                        call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"${job.outputName}\"")
                        call.respondBytes(job.gcodeFile.readBytes(), ContentType.Text.Plain)
                    }

                    post("/upload") {
                        val o = runCatching { JSONObject(call.receiveText()) }.getOrNull() ?: JSONObject()
                        val jobId = o.optString("jobId", "").trim()
                        val job = backend.slicer.getJob(jobId)
                        if (job == null || !job.gcodeFile.exists()) {
                            call.respondJson(JSONObject().put("error", "Slicovaný G-code nenalezen"), HttpStatusCode.NotFound)
                            return@post
                        }
                        val targetName = o.optString("filename", job.outputName).trim().ifBlank { job.outputName }
                        val startPrint = o.optBoolean("startPrint", false)
                        val bytes = withContext(Dispatchers.IO) { job.gcodeFile.readBytes() }
                        val (ok, err) = backend.moonraker.uploadFileBytes("gcodes", targetName, bytes, startPrint)
                        if (!ok) {
                            call.respondJson(JSONObject().put("error", err ?: "Nahrání do tiskárny selhalo"), HttpStatusCode.BadGateway)
                        } else {
                            call.respondJson(JSONObject().put("ok", true).put("filename", targetName))
                        }
                    }
                }

                get("/history") {
                    val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 100
                    val (jobs, totals, err) = backend.moonraker.fetchPrintHistory(limit)
                    if (err != null) {
                        call.respondJson(JSONObject().put("error", err), HttpStatusCode.BadGateway)
                        return@get
                    }
                    val profileId = backend.activeProfile()?.id.orEmpty()
                    val records = WebEnergyTracker.loadRecords()
                    val settings = WebEnergyTracker.loadSettings(backend.config.language)
                    val autoAvgWatts = WebEnergyTracker.calculateAutoAvgWatts(profileId, records)
                    val monthKwh = WebEnergyTracker.calculateCurrentMonthKwh(profileId, jobs, records, settings)

                    val jobsArr = JSONArray().apply {
                        jobs.forEach { job ->
                            val (kwh, isMeasured) = WebEnergyTracker.resolveEnergyKwh(profileId, job, records, settings)
                            put(JSONObject().apply {
                                put("jobId", job.jobId)
                                put("filename", job.filename)
                                put("status", job.status)
                                put("startTimeSec", job.startTimeSec)
                                put("endTimeSec", job.endTimeSec)
                                put("printDurationSec", job.printDurationSec)
                                put("totalDurationSec", job.totalDurationSec)
                                put("filamentUsedMm", job.filamentUsedMm)
                                put("kwh", kwh)
                                put("isMeasured", isMeasured)
                                put("cost", kwh * settings.pricePerKwh)
                            })
                        }
                    }
                    call.respondJson(JSONObject().apply {
                        put("jobs", jobsArr)
                        put("totals", if (totals != null) JSONObject().apply {
                            put("totalJobs", totals.totalJobs)
                            put("totalTimeSec", totals.totalTimeSec)
                            put("totalPrintTimeSec", totals.totalPrintTimeSec)
                            put("totalFilamentMm", totals.totalFilamentMm)
                        } else JSONObject.NULL)
                        put("monthKwh", monthKwh)
                        put("monthCost", monthKwh * settings.pricePerKwh)
                        put("autoAvgWatts", autoAvgWatts ?: JSONObject.NULL)
                        put("energySettings", JSONObject().apply {
                            put("pricePerKwh", settings.pricePerKwh)
                            put("estimatedAvgWatts", settings.estimatedAvgWatts)
                            put("currency", settings.currency)
                            put("maxWattsAlert", settings.maxWattsAlert)
                        })
                    })
                }

                get("/cam/snapshot") {
                    val profile = backend.activeProfile()
                    val cams = backend.resolveWebcamList(profile)
                    val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    if (cam == null) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val snapUrl = backend.resolveCamSnapshotUrl(cam, profile)
                    if (snapUrl.isBlank() && cam.detectedProtocol == WebcamProtocol.RTSP) {
                        val ffmpeg = backend.ffmpegPath()
                        val rtspUrl = backend.resolveCamDirectUrl(cam, profile)
                        if (ffmpeg != null && rtspUrl.isNotBlank()) {
                            val bytes = withContext(Dispatchers.IO) {
                                runCatching {
                                    val p = ProcessBuilder(
                                        ffmpeg, "-nostdin", "-loglevel", "error",
                                        "-rtsp_transport", "tcp", "-i", rtspUrl,
                                        "-frames:v", "1", "-f", "image2", "pipe:1"
                                    ).start()
                                    val data = p.inputStream.readBytes()
                                    p.waitFor(4, TimeUnit.SECONDS)
                                    p.destroyForcibly()
                                    data
                                }.getOrNull()
                            }
                            if (bytes != null && bytes.isNotEmpty()) {
                                call.respondBytes(bytes, ContentType.Image.JPEG)
                                return@get
                            }
                        }
                    }
                    if (snapUrl.isBlank()) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val sep = if (snapUrl.contains("?")) "&" else "?"
                    val req = backend.buildTargetRequest("$snapUrl${sep}_t=${System.currentTimeMillis()}", profile).get().build()
                    val bytes = withContext(Dispatchers.IO) {
                        runCatching {
                            backend.httpClient().newCall(req).execute().use { res ->
                                if (res.isSuccessful) res.body.bytes() else null
                            }
                        }.getOrNull()
                    }
                    if (bytes == null || bytes.isEmpty()) {
                        call.respond(HttpStatusCode.BadGateway)
                    } else {
                        call.respondBytes(bytes, ContentType.Image.JPEG)
                    }
                }

                get("/cam/stream") {
                    val profile = backend.activeProfile()
                    val cams = backend.resolveWebcamList(profile)
                    val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    if (cam == null) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    if (cam.detectedProtocol == WebcamProtocol.RTSP || call.request.queryParameters["mode"] == "rtsp") {
                        val ffmpeg = backend.ffmpegPath()
                        val rtspUrl = backend.resolveCamDirectUrl(cam, profile)
                        if (ffmpeg == null || rtspUrl.isBlank()) {
                            call.respondJson(
                                JSONObject().put("error", if (ffmpeg == null) "ffmpeg_missing" else "missing_rtsp_url"),
                                HttpStatusCode.NotImplemented
                            )
                            return@get
                        }
                        call.respondOutputStream(contentType = ContentType.parse("multipart/x-mixed-replace; boundary=ffmpeg")) {
                            val proc = ProcessBuilder(
                                ffmpeg, "-nostdin", "-loglevel", "error",
                                "-rtsp_transport", "tcp", "-i", rtspUrl,
                                "-an", "-f", "mpjpeg", "-q:v", "5", "-r", "15", "pipe:1"
                            ).start()
                            try {
                                proc.inputStream.use { input ->
                                    val buf = ByteArray(8192)
                                    while (true) {
                                        val n = input.read(buf)
                                        if (n <= 0) break
                                        write(buf, 0, n)
                                        flush()
                                    }
                                }
                            } finally {
                                runCatching { proc.destroyForcibly() }
                            }
                        }
                        return@get
                    }
                    val mjpegUrl = backend.resolveCamMjpegUrl(cam, profile)
                    if (mjpegUrl.isBlank()) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val req = backend.buildTargetRequest(mjpegUrl, profile).get().build()
                    val upstreamRes = withContext(Dispatchers.IO) {
                        runCatching { backend.streamClient().newCall(req).execute() }.getOrNull()
                    }
                    if (upstreamRes == null || !upstreamRes.isSuccessful) {
                        upstreamRes?.close()
                        call.respond(HttpStatusCode.BadGateway)
                        return@get
                    }
                    val ctype = upstreamRes.header("Content-Type") ?: "multipart/x-mixed-replace; boundary=frame"
                    call.respondOutputStream(contentType = ContentType.parse(ctype)) {
                        upstreamRes.use { resp ->
                            resp.body.byteStream().use { input ->
                                val buf = ByteArray(8192)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    write(buf, 0, n)
                                    flush()
                                }
                            }
                        }
                    }
                }

                get("/cam/hls") {
                    val profile = backend.activeProfile()
                    val cams = backend.resolveWebcamList(profile)
                    val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    if (cam == null) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val baseTarget = backend.resolveCamDirectUrl(cam, profile)
                    val targetParam = call.request.queryParameters["target"]?.trim().orEmpty()
                    val targetUrl = if (targetParam.isNotBlank()) targetParam else baseTarget
                    if (targetUrl.isBlank()) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val req = backend.buildTargetRequest(targetUrl, profile).get().build()
                    val upstreamRes = withContext(Dispatchers.IO) {
                        runCatching { backend.streamClient().newCall(req).execute() }.getOrNull()
                    }
                    if (upstreamRes == null || !upstreamRes.isSuccessful) {
                        upstreamRes?.close()
                        call.respond(HttpStatusCode.BadGateway)
                        return@get
                    }
                    val ctype = upstreamRes.header("Content-Type").orEmpty()
                    val isPlaylist = ctype.contains("mpegurl", true) ||
                        targetUrl.substringBefore("?").endsWith(".m3u8", true)
                    if (isPlaylist) {
                        val playlistText = upstreamRes.use { it.body.string() }
                        val baseUri = runCatching { URI(targetUrl) }.getOrNull()
                        val uriAttrRegex = Regex("""URI="([^"]+)"""")
                        val rewritten = playlistText.lines().joinToString("\n") { line ->
                            val t = line.trim()
                            when {
                                t.isBlank() -> line
                                t.startsWith("#") -> uriAttrRegex.replace(line) { m ->
                                    val rawRef = m.groupValues[1]
                                    val abs = runCatching { baseUri?.resolve(rawRef)?.toString() }.getOrNull() ?: rawRef
                                    val enc = java.net.URLEncoder.encode(abs, "UTF-8")
                                    """URI="/api/cam/hls?index=$idx&target=$enc""""
                                }
                                else -> {
                                    val abs = runCatching { baseUri?.resolve(t)?.toString() }.getOrNull() ?: t
                                    val enc = java.net.URLEncoder.encode(abs, "UTF-8")
                                    "/api/cam/hls?index=$idx&target=$enc"
                                }
                            }
                        }
                        call.response.header(HttpHeaders.CacheControl, "no-cache")
                        call.respondText(rewritten, ContentType.parse("application/vnd.apple.mpegurl"))
                    } else {
                        val outType = runCatching { ContentType.parse(ctype) }.getOrDefault(ContentType.Application.OctetStream)
                        call.respondOutputStream(contentType = outType) {
                            upstreamRes.use { resp ->
                                resp.body.byteStream().use { input ->
                                    val buf = ByteArray(16384)
                                    while (true) {
                                        val n = input.read(buf)
                                        if (n <= 0) break
                                        write(buf, 0, n)
                                        flush()
                                    }
                                }
                            }
                        }
                    }
                }

                get("/cam/video") {
                    val profile = backend.activeProfile()
                    val cams = backend.resolveWebcamList(profile)
                    val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    if (cam == null) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val videoUrl = backend.resolveCamDirectUrl(cam, profile)
                    if (videoUrl.isBlank()) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val reqB = backend.buildTargetRequest(videoUrl, profile).get()
                    call.request.headers[HttpHeaders.Range]?.let { reqB.header("Range", it) }
                    val upstreamRes = withContext(Dispatchers.IO) {
                        runCatching { backend.streamClient().newCall(reqB.build()).execute() }.getOrNull()
                    }
                    if (upstreamRes == null || (!upstreamRes.isSuccessful && upstreamRes.code != 206)) {
                        upstreamRes?.close()
                        call.respond(HttpStatusCode.BadGateway)
                        return@get
                    }
                    val ctype = upstreamRes.header("Content-Type") ?: "video/mp4"
                    upstreamRes.header("Content-Range")?.let { call.response.header(HttpHeaders.ContentRange, it) }
                    upstreamRes.header("Accept-Ranges")?.let { call.response.header(HttpHeaders.AcceptRanges, it) }
                    call.respondOutputStream(
                        contentType = runCatching { ContentType.parse(ctype) }.getOrDefault(ContentType.Video.MP4),
                        status = HttpStatusCode.fromValue(upstreamRes.code)
                    ) {
                        upstreamRes.use { resp ->
                            resp.body.byteStream().use { input ->
                                val buf = ByteArray(16384)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    write(buf, 0, n)
                                    flush()
                                }
                            }
                        }
                    }
                }

                post("/cam/webrtc/request") {
                    val profile = backend.activeProfile()
                    val cams = backend.resolveWebcamList(profile)
                    val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    if (cam == null) {
                        call.respondJson(JSONObject().put("error", "Kamera nenalezena"), HttpStatusCode.NotFound)
                        return@post
                    }
                    val url = backend.resolveWebRtcUrl(cam, profile)
                    val body = JSONObject().put("type", "request").toString()
                        .toRequestBody("application/json".toMediaType())
                    val req = backend.buildTargetRequest(url, profile).post(body).build()
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            backend.httpClient().newCall(req).execute().use { res ->
                                res.code to res.body.string()
                            }
                        }.getOrElse { 502 to JSONObject().put("error", it.message ?: "Chyba").toString() }
                    }
                    val statusCode = runCatching {
                        val parsed = JSONObject(result.second)
                        if (result.first in 200..299 && parsed.has("error") && !parsed.has("sdp")) {
                            503
                        } else {
                            result.first
                        }
                    }.getOrDefault(result.first)
                    call.respondText(result.second, ContentType.Application.Json, HttpStatusCode.fromValue(statusCode))
                }

                post("/cam/webrtc/answer") {
                    val profile = backend.activeProfile()
                    val cams = backend.resolveWebcamList(profile)
                    val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    if (cam == null) {
                        call.respondJson(JSONObject().put("error", "Kamera nenalezena"), HttpStatusCode.NotFound)
                        return@post
                    }
                    val payload = JSONObject(call.receiveText())
                    val ansJson = JSONObject().apply {
                        put("type", "answer")
                        put("id", payload.opt("id"))
                        put("sdp", payload.optString("sdp", ""))
                    }
                    val url = backend.resolveWebRtcUrl(cam, profile)
                    val req = backend.buildTargetRequest(url, profile)
                        .post(ansJson.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            backend.httpClient().newCall(req).execute().use { res ->
                                res.code to res.body.string()
                            }
                        }.getOrElse { 502 to JSONObject().put("error", it.message ?: "Chyba").toString() }
                    }
                    val statusCode = runCatching {
                        val parsed = JSONObject(result.second)
                        if (result.first in 200..299 && parsed.has("error")) 502 else result.first
                    }.getOrDefault(result.first)
                    call.respondText(result.second.ifBlank { "{}" }, ContentType.Application.Json, HttpStatusCode.fromValue(statusCode))
                }

                post("/cam/webrtc/whep") {
                    val profile = backend.activeProfile()
                    val cams = backend.resolveWebcamList(profile)
                    val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    if (cam == null) {
                        call.respondJson(JSONObject().put("error", "Kamera nenalezena"), HttpStatusCode.NotFound)
                        return@post
                    }
                    val payload = JSONObject(call.receiveText())
                    val offerSdp = payload.optString("sdp", "")
                    val url = backend.resolveWhepUrl(cam, profile)
                    val req = backend.buildTargetRequest(url, profile)
                        .post(offerSdp.toRequestBody("application/sdp".toMediaType()))
                        .build()
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            backend.httpClient().newCall(req).execute().use { res ->
                                res.code to res.body.string()
                            }
                        }.getOrElse { 502 to (it.message ?: "Chyba") }
                    }
                    if (result.first in 200..299) {
                        call.respondJson(JSONObject().put("sdp", result.second))
                    } else {
                        call.respondJson(JSONObject().put("error", "WHEP HTTP ${result.first}: ${result.second}"), HttpStatusCode.fromValue(result.first))
                    }
                }

                post("/cam/webrtc/janus") {
                    val profile = backend.activeProfile()
                    val cams = backend.resolveWebcamList(profile)
                    val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    if (cam == null) {
                        call.respondJson(JSONObject().put("error", "Kamera nenalezena"), HttpStatusCode.NotFound)
                        return@post
                    }
                    val payload = JSONObject(call.receiveText())
                    val method = payload.optString("method", "POST").uppercase()
                    val suffix = payload.optString("suffix", "")
                    val bodyStr = payload.opt("body")?.toString().orEmpty()
                    val baseJanus = backend.resolveWebRtcUrl(cam, profile).substringBefore("?").trimEnd('/')
                    val targetUrl = if (suffix.isBlank()) baseJanus else "$baseJanus/${suffix.trimStart('/')}"
                    val reqB = backend.buildTargetRequest(targetUrl, profile)
                    if (method == "GET") {
                        reqB.get()
                    } else {
                        reqB.post(bodyStr.toRequestBody("application/json".toMediaType()))
                    }
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            backend.httpClient().newCall(reqB.build()).execute().use { res ->
                                res.code to res.body.string()
                            }
                        }.getOrElse { 502 to JSONObject().put("error", it.message ?: "Janus chyba").toString() }
                    }
                    call.respondText(result.second.ifBlank { "{}" }, ContentType.Application.Json, HttpStatusCode.fromValue(result.first))
                }
            }

            webSocket("/api/cam/ws") {
                val profile = backend.activeProfile()
                val cams = backend.resolveWebcamList(profile)
                val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                val cam = cams.getOrNull(idx)
                val wsUrl = if (cam != null) backend.resolveCamWsUrl(cam, profile) else ""
                if (wsUrl.isBlank()) {
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "No WebRTC WS URL"))
                    return@webSocket
                }
                val reqBuilder = backend.buildTargetRequest(
                    wsUrl.replaceFirst("wss://", "https://").replaceFirst("ws://", "http://"),
                    profile
                ).url(wsUrl)
                val session: DefaultWebSocketServerSession = this
                val upstreamWs = backend.streamClient().newWebSocket(reqBuilder.build(), object : WebSocketListener() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        launch { runCatching { session.send(Frame.Text(text)) } }
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        launch { runCatching { session.close() } }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        launch { runCatching { session.close() } }
                    }
                })
                try {
                    incoming.consumeEach { frame ->
                        if (frame is Frame.Text) {
                            upstreamWs.send(frame.readText())
                        }
                    }
                } finally {
                    upstreamWs.close(1000, "Client closed")
                }
            }

            // Reverse proxy for Extended FW (/firmware-config/) & Remote Screen (/screen/) inside <iframe>
            route("/proxy/{kind}/{profileId}/{path...}") {
                val proxyHandler: suspend (ApplicationCall) -> Unit = { call ->
                    val kind = call.parameters["kind"] ?: "fw"
                    val profileId = call.parameters["profileId"].orEmpty()
                    val profile = backend.config.profiles.firstOrNull { it.id == profileId } ?: backend.activeProfile()
                    if (profile == null) {
                        call.respond(HttpStatusCode.NotFound, "Profile not found")
                    } else {
                        val (targetOrigin, authHeader) = backend.resolveProxyTargetOrigin(kind, profile)
                        if (targetOrigin.isBlank()) {
                            call.respond(HttpStatusCode.BadGateway, "Target offline")
                        } else {
                            val relSegments = call.parameters.getAll("path").orEmpty().joinToString("/")
                            val rawQuery = call.request.local.uri.substringAfter("?", "")
                            val queryPart = if (rawQuery.isNotBlank()) "?$rawQuery" else ""
                            val trailingSlash = if (call.request.local.uri.substringBefore("?").endsWith("/") && relSegments.isNotBlank()) "/" else ""
                            val upstreamPath = if (relSegments.isBlank()) "/" else "/$relSegments$trailingSlash"
                            val upstreamUrl = "$targetOrigin$upstreamPath$queryPart"
                            val method = call.request.httpMethod.value
                            val ctype = call.request.headers[HttpHeaders.ContentType]
                            val bodyBytes = if (method == "GET" || method == "HEAD") {
                                ByteArray(0)
                            } else {
                                call.receiveText().toByteArray(Charsets.UTF_8)
                            }
                            val reqBuilder = Request.Builder().url(upstreamUrl)
                            if (authHeader.isNotBlank()) reqBuilder.header("Authorization", authHeader)
                            val reqBody = when {
                                method == "GET" || method == "HEAD" -> null
                                else -> bodyBytes.toRequestBody(ctype?.toMediaTypeOrNull())
                            }
                            reqBuilder.method(method, reqBody)

                            withContext(Dispatchers.IO) {
                                try {
                                    backend.httpClient().newCall(reqBuilder.build()).execute().use { resp ->
                                        val respCtype = resp.header("Content-Type") ?: "application/octet-stream"
                                        val lowerCtype = respCtype.lowercase()
                                        val prefixBase = "/proxy/$kind/$profileId"
                                        if (lowerCtype.contains("text/html")) {
                                            var html = resp.body.string()
                                            // Rewrite root-relative links so assets & API calls stay under /proxy/{kind}/{profileId}
                                            html = html.replace(
                                                Regex("""(href|src|action)=["']/(?!/)"""),
                                                "$1=\"$prefixBase/"
                                            )
                                            val baseInject = """<base href="$prefixBase$upstreamPath"><script>(function(){var p="$prefixBase";var oFetch=window.fetch;if(oFetch){window.fetch=function(u,i){if(typeof u==="string"&&u.startsWith("/")&&!u.startsWith(p)){u=p+u;}return oFetch.call(this,u,i);};}var oOpen=XMLHttpRequest.prototype.open;XMLHttpRequest.prototype.open=function(m,u){if(typeof u==="string"&&u.startsWith("/")&&!u.startsWith(p)){arguments[1]=p+u;}return oOpen.apply(this,arguments);};})();</script>"""
                                            html = if (html.contains("<head>", ignoreCase = true)) {
                                                html.replaceFirst(Regex("<head>", RegexOption.IGNORE_CASE), "<head>$baseInject")
                                            } else {
                                                "$baseInject$html"
                                            }
                                            call.respondText(html, ContentType.Text.Html, HttpStatusCode.fromValue(resp.code))
                                        } else {
                                            val bytes = if (method == "HEAD") ByteArray(0) else resp.body.bytes()
                                            call.respondBytes(bytes, ContentType.parse(respCtype), HttpStatusCode.fromValue(resp.code))
                                        }
                                    }
                                } catch (e: Exception) {
                                    call.respondText("Proxy error: ${e.message}", ContentType.Text.Plain, HttpStatusCode.BadGateway)
                                }
                            }
                        }
                    }
                }
                get { proxyHandler(call) }
                post { proxyHandler(call) }
                put { proxyHandler(call) }
                delete { proxyHandler(call) }
                head { proxyHandler(call) }
            }

            webSocket("/proxy/{kind}/{profileId}/{path...}") {
                val kind = call.parameters["kind"] ?: "fw"
                val profileId = call.parameters["profileId"].orEmpty()
                val profile = backend.config.profiles.firstOrNull { it.id == profileId } ?: backend.activeProfile()
                if (profile == null) {
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "No profile"))
                    return@webSocket
                }
                val (targetOrigin, authHeader) = backend.resolveProxyTargetOrigin(kind, profile)
                if (targetOrigin.isBlank()) {
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "No upstream"))
                    return@webSocket
                }
                val relSegments = call.parameters.getAll("path").orEmpty().joinToString("/")
                val wsOrigin = targetOrigin.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
                val wsUrl = "$wsOrigin/$relSegments"
                val reqBuilder = Request.Builder().url(wsUrl)
                if (authHeader.isNotBlank()) reqBuilder.header("Authorization", authHeader)

                val session: DefaultWebSocketServerSession = this
                val upstreamWs = backend.streamClient().newWebSocket(reqBuilder.build(), object : WebSocketListener() {
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        launch { runCatching { session.send(Frame.Text(text)) } }
                    }

                    override fun onMessage(webSocket: WebSocket, bytes: okio.ByteString) {
                        launch { runCatching { session.send(Frame.Binary(true, bytes.toByteArray())) } }
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        launch { runCatching { session.close() } }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        launch { runCatching { session.close() } }
                    }
                })
                try {
                    incoming.consumeEach { frame ->
                        when (frame) {
                            is Frame.Text -> upstreamWs.send(frame.readText())
                            is Frame.Binary -> upstreamWs.send(frame.readBytes().toByteString())
                            else -> {}
                        }
                    }
                } finally {
                    upstreamWs.close(1000, "Client closed")
                }
            }

            get("/plugins/{id}/{file}") {
                val id = call.parameters["id"].orEmpty()
                val file = call.parameters["file"].orEmpty()
                val content = WebPluginStore.readPluginAsset(id, file)
                if (content == null) {
                    call.respond(HttpStatusCode.NotFound)
                    return@get
                }
                val ctype = when (file) {
                    "index.js" -> ContentType.Application.JavaScript
                    "style.css" -> ContentType.Text.CSS
                    else -> ContentType.Text.Plain
                }
                call.response.header(HttpHeaders.CacheControl, "no-cache")
                call.respondText(content, ctype)
            }

            staticResources("/", "static") {
                default("index.html")
            }
        }
    }.start(wait = true)
}
