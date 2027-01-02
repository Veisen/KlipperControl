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
import java.util.Properties
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

private fun isLanReachable(host: String, port: String, timeoutMs: Int = 3000): Boolean {
    val trimmed = host.removePrefix("http://").removePrefix("https://").trim().trimEnd('/')
    if (trimmed.isBlank()) return false
    val cleanHost = trimmed.substringBefore(":")
    val inlinePort = trimmed.substringAfter(":", "").substringBefore("/").toIntOrNull()
    val portNum = inlinePort ?: port.trim().toIntOrNull() ?: 7125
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

object WebBuildInfo {
    private val props: Properties by lazy {
        val p = Properties()
        WebBuildInfo::class.java.getResourceAsStream("/build-info.properties")?.use { p.load(it) }
        p
    }

    val name: String
        get() = props.getProperty("name")?.takeIf { it.isNotBlank() } ?: "KlipperControl Web"
    val version: String
        get() = (System.getenv("APP_VERSION") ?: props.getProperty("version"))
            ?.trim()?.removePrefix("v")?.takeIf { it.isNotBlank() } ?: "1.3.8"
    val build: String
        get() = (System.getenv("APP_BUILD") ?: props.getProperty("build"))?.trim().orEmpty()
    val commit: String
        get() = (System.getenv("APP_COMMIT") ?: props.getProperty("commit"))?.trim()?.take(7).orEmpty()
    val builtAt: String
        get() = props.getProperty("builtAt")?.trim().orEmpty()
    val repoUrl: String
        get() = props.getProperty("repoUrl")?.takeIf { it.isNotBlank() } ?: "https://github.com/Veisen/KlipperControl"
    val license: String
        get() = props.getProperty("license")?.takeIf { it.isNotBlank() } ?: "GPL-3.0"

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("name", name)
        put("version", version)
        put("build", build)
        put("commit", commit)
        put("builtAt", builtAt)
        put("author", "Veisen")
        put("repoUrl", repoUrl)
        put("license", license)
    }
}

class KlipperWebBackend {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile var config: WebConfig = WebConfigStore.load()
        private set

    val moonraker = WebMoonrakerClient()
    val snapmakerCloud = SnapmakerCloudAccount()
    val powerController = PowerController()
    val dryerController = DryerController()
    val autoPowerOffFlow = MutableStateFlow(false)
    val mjpegFailCooldownUntil = ConcurrentHashMap<String, Long>()
    val eventBus = MutableSharedFlow<JSONObject>(extraBufferCapacity = 256)
    val stateChangeTick = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    val manualCfOverrideProfiles: MutableSet<String> = ConcurrentHashMap.newKeySet()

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

    private var lastAppliedEndpoint = ""
    private var lastAppliedToken = ""
    private var lastAppliedProfileId = ""
    private var lastAppliedConnectionMode: PrinterConnectionMode? = null
    private var lastAppliedSnapmakerSn = ""
    private var lastAppliedSnapmakerDeviceId = ""
    private var lastAppliedSnapmakerSignedIn = false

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
        scope.launch {
            dryerController.directState.collect {
                stateChangeTick.tryEmit(Unit)
            }
        }
        scope.launch {
            moonraker.state.collect { st ->
                val hasDryer = st.genericHeaters.any { it.isDryer }
                dryerController.configure(activeProfile(), hasDryer)
            }
        }

        // Auto-switch LAN / Cloudflare every 15s (never overrides explicit Snapmaker Cloud mode or manual CF hold)
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(15.seconds)
                val cfg = config
                val prof = activeProfile()
                if (cfg.autoSwitchLanCf && prof != null && !prof.isSnapmakerCloud && prof.remoteUrl.isNotBlank() && prof.host.isNotBlank()) {
                    if (prof.connectionMode == PrinterConnectionMode.CF && prof.id in manualCfOverrideProfiles) {
                        continue
                    }
                    var lanOk = isLanReachable(prof.host, prof.port)
                    if (!lanOk) {
                        delay(1200)
                        lanOk = isLanReachable(prof.host, prof.port)
                    }
                    val desiredMode = if (lanOk) PrinterConnectionMode.LAN else PrinterConnectionMode.CF
                    if (prof.connectionMode != desiredMode) {
                        val updated = prof.withConnectionMode(desiredMode)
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

    @Synchronized
    fun refreshConnections(resetAutoOff: Boolean = false) {
        applyActiveConnections(resetAutoOff = resetAutoOff)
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
            lastAppliedConnectionMode = null
            lastAppliedSnapmakerSn = ""
            lastAppliedSnapmakerDeviceId = ""
            lastAppliedSnapmakerSignedIn = false
            moonraker.disconnect()
            powerController.stop()
            dryerController.stop()
            return
        }

        val mode = prof.connectionMode
        val signedIn = snapmakerCloud.isSignedIn
        val token = if (mode == PrinterConnectionMode.CF) prof.remoteToken else ""
        val endpoint = prof.effectiveEndpoint()
        val sn = prof.snapmakerSn.trim()
        val devId = prof.snapmakerDeviceId.trim()

        val connectionChanged = prof.id != lastAppliedProfileId ||
            mode != lastAppliedConnectionMode ||
            endpoint != lastAppliedEndpoint ||
            token != lastAppliedToken ||
            sn != lastAppliedSnapmakerSn ||
            devId != lastAppliedSnapmakerDeviceId ||
            (mode == PrinterConnectionMode.SNAPMAKER_CLOUD && signedIn != lastAppliedSnapmakerSignedIn)

        if (connectionChanged) {
            lastAppliedProfileId = prof.id
            lastAppliedConnectionMode = mode
            lastAppliedEndpoint = endpoint
            lastAppliedToken = token
            lastAppliedSnapmakerSn = sn
            lastAppliedSnapmakerDeviceId = devId
            lastAppliedSnapmakerSignedIn = signedIn

            if (mode == PrinterConnectionMode.SNAPMAKER_CLOUD) {
                moonraker.setRemoteToken("")
                if (signedIn && sn.isNotBlank()) {
                    moonraker.connectSnapmakerCloud(snapmakerCloud, sn, devId, prof.snapmakerDeviceName)
                } else {
                    moonraker.disconnect()
                }
            } else {
                moonraker.setRemoteToken(token)
                if (endpoint.isNotBlank()) moonraker.connect(endpoint) else moonraker.disconnect()
            }
        }
        powerController.configure(prof, config.mqttConfig)
        dryerController.configure(prof, moonraker.state.value.genericHeaters.any { it.isDryer })
    }

    fun effectiveDryerJson(): JSONObject =
        buildUnifiedDryerState(moonraker.state.value, dryerController.directState.value).toJsonObject()

    fun buildBootstrapJson(): JSONObject {
        val cfg = config
        val active = activeProfile()
        val energySettings = WebEnergyTracker.loadSettings(cfg.language)
        return JSONObject().apply {
            put("app", WebBuildInfo.toJsonObject())
            put("config", JSONObject().apply {
                put("activeProfileId", cfg.activeProfileId)
                put("language", cfg.languageCode)
                put("snapshotIntervalMs", cfg.snapshotIntervalMs)
                put("mjpegFps", cfg.mjpegFps.coerceIn(0, 60))
                put("cfCamMode", if (cfg.cfCamMode.equals("snapshot", true)) "snapshot" else "mjpeg")
                put("autoSwitchLanCf", cfg.autoSwitchLanCf)
                put("multiacePreflight", cfg.multiacePreflight)
                put("multiaceSelect", cfg.multiaceSelect)
                put("multiaceTolerance", cfg.multiaceTolerance)
                put("slicerMode", cfg.slicerMode)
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
            })
            put("customLanguages", WebLanguageStore.toJsonArray())
            put("theme", WebThemeStore.toJsonObject(WebThemeStore.load()))
            put("plugins", WebPluginStore.toJsonArray())
            put("snapmakerCloud", snapmakerCloud.statusJson())
            put("activeProfile", active?.toJsonObject() ?: JSONObject.NULL)
            put("printer", effectivePrinterJson(active))
            put("power", powerController.state.value.toJsonObject())
            put("dryer", effectiveDryerJson())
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

    private fun effectivePrinterJson(active: PrinterProfile?): JSONObject {
        val obj = moonraker.state.value.toJsonObject()
        if (active?.isSnapmakerCloud == true) {
            val arr = obj.optJSONArray("webcams")
            val hasUsable = arr != null && (0 until arr.length()).any { i ->
                val w = arr.optJSONObject(i)
                val isRs = w?.optBoolean("isRemoteScreen", false) == true
                val u = w?.optString("streamUrl", "")?.trim().orEmpty()
                !isRs && (u.startsWith("http://", true) || u.startsWith("https://", true) || u.startsWith("rtsp://", true) || u.startsWith("rtsps://", true))
            }
            if (!hasUsable && active.fallbackCamUrl.isBlank()) {
                val outArr = JSONArray()
                outArr.put(JSONObject().apply {
                    put("name", "Snapmaker Cloud")
                    put("streamUrl", "http://snapmaker-cloud/snapshot")
                    put("service", "snapmaker-cloud")
                    put("snapshotUrl", "http://snapmaker-cloud/snapshot")
                    put("flipHorizontal", false)
                    put("flipVertical", false)
                    put("rotation", 0)
                    put("targetFps", 1)
                    put("isRemoteScreen", false)
                    put("detectedProtocol", "SNAPSHOT")
                    put("isWebRtc", false)
                    put("webrtcMode", "CAMERA_STREAMER")
                })
                obj.put("webcams", outArr)
            }
        }
        return obj
    }

    fun buildLivePayloadJson(): JSONObject = JSONObject().apply {
        val active = activeProfile()
        put("type", "state")
        put("activeProfileId", active?.id.orEmpty())
        put("connectionMode", active?.connectionMode?.wire ?: PrinterConnectionMode.LAN.wire)
        put("useRemote", active?.connectionMode == PrinterConnectionMode.CF)
        put("autoPowerOff", autoPowerOffFlow.value)
        put("printer", effectivePrinterJson(active))
        put("power", powerController.state.value.toJsonObject())
        put("dryer", effectiveDryerJson())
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
        if (profile.isSnapmakerCloud) {
            val cleanHost = profile.host
                .removePrefix("http://")
                .removePrefix("https://")
                .trim()
                .trimEnd('/')
                .substringBefore("/")
            val hostPart = cleanHost.substringBefore(":")
            if (hostPart.isNotBlank()) {
                val portNum = cleanHost.substringAfter(":", profile.port).toIntOrNull()
                return if (portNum != null && portNum !in 7125..7135 && portNum != 80) {
                    "http://$hostPart:$portNum"
                } else {
                    "http://$hostPart"
                }
            }
            if (profile.remoteUrl.isNotBlank()) {
                return profile.remoteUrl.trim().trimEnd('/').let {
                    if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it"
                }
            }
            val fb = profile.fallbackCamUrl.trim()
            if (fb.startsWith("http://", true) || fb.startsWith("https://", true)) {
                val uri = runCatching { URI(fb) }.getOrNull()
                if (uri != null && !uri.host.isNullOrBlank()) {
                    val portPart = if (uri.port > 0) ":${uri.port}" else ""
                    return "${uri.scheme}://${uri.host}$portPart"
                }
            }
            return ""
        }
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
        val rawCams = moonraker.state.value.webcams
        val cams = if (profile?.isSnapmakerCloud == true) {
            val hasBase = resolveCamBase(profile).isNotBlank()
            rawCams.filter { c ->
                if (c.isRemoteScreen) return@filter false
                val u = c.streamUrl.trim()
                u.startsWith("http://", true) ||
                    u.startsWith("https://", true) ||
                    u.startsWith("rtsp://", true) ||
                    u.startsWith("rtsps://", true) ||
                    (hasBase && u.startsWith("/"))
            }
        } else {
            rawCams
        }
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

    fun withMjpegFps(url: String, fps: Int): String {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return ""
        val pathOnly = cleanUrl.substringBefore("?").lowercase()
        if (!pathOnly.contains(".mjpg") && !pathOnly.contains(".mjpeg")) return cleanUrl
        val base = cleanUrl.substringBefore("?")
        val query = cleanUrl.substringAfter("?", "")
        val params = if (query.isBlank()) {
            mutableListOf()
        } else {
            query.split("&")
                .filter { it.isNotBlank() && !it.startsWith("fps=", ignoreCase = true) }
                .toMutableList()
        }
        val clamped = fps.coerceIn(0, 60)
        if (clamped > 0) params.add("fps=$clamped")
        else if (pathOnly.contains("/stream.mjpg")) params.add("fps=5")
        return if (params.isEmpty()) base else "$base?${params.joinToString("&")}"
    }

    fun resolveCamSnapshotUrls(cam: WebcamInfo, profile: PrinterProfile?): Pair<String, String> {
        val base = resolveCamBase(profile)
        val rawStream = cam.streamUrl.trim()
        val raw = cam.snapshotUrl.ifBlank {
            when {
                rawStream.contains("action=stream", true) -> rawStream.replace("action=stream", "action=snapshot", true)
                rawStream.contains("/stream.mjpg", true) ->
                    rawStream.substringBefore("?").replace("/stream.mjpg", "/snapshot.jpg", true)
                rawStream.contains("/webrtc", true) && !rawStream.contains("/api/webrtc", true) ->
                    rawStream.substringBefore("/webrtc").trimEnd('/') + "/snapshot.jpg"
                rawStream.contains("/api/webrtc", true) -> rawStream.replace("/api/webrtc", "/api/frame.jpeg", true)
                base.isNotBlank() && cam.detectedProtocol != WebcamProtocol.RTSP -> "$base/webcam/snapshot.jpg"
                else -> ""
            }
        }
        val primary = rewriteLanUrlIfRemote(raw, profile)
        if (primary.isBlank()) return "" to ""
        val alt = when {
            primary.contains("/?action=snapshot", true) -> primary.replace("/?action=snapshot", "/snapshot.jpg", true)
            primary.contains("?action=snapshot", true) -> primary.replace("?action=snapshot", "/snapshot.jpg", true)
            primary.contains("/snapshot.jpg", true) -> primary.replace("/snapshot.jpg", "/?action=snapshot", true)
            else -> ""
        }.let { if (it == primary) "" else it }
        return primary to alt
    }

    fun resolveCamMjpegUrls(cam: WebcamInfo, profile: PrinterProfile?, fps: Int = config.mjpegFps): Pair<String, String> {
        val base = resolveCamBase(profile)
        val rawStream = cam.streamUrl.trim()
        val rawSnap = cam.snapshotUrl.trim()
        val (primaryRaw, altRaw) = when {
            cam.detectedProtocol == WebcamProtocol.MJPEG || cam.detectedProtocol == WebcamProtocol.ADAPTIVE_MJPEG -> {
                val p = rawStream.ifBlank { if (base.isNotBlank()) "$base/webcam/stream.mjpg" else "" }
                val a = when {
                    p.contains("/stream.mjpg", true) -> p.replace("/stream.mjpg", "/?action=stream", true)
                    p.contains("/?action=stream", true) -> p.replace("/?action=stream", "/stream.mjpg", true)
                    p.contains("?action=stream", true) -> p.replace("?action=stream", "/stream.mjpg", true)
                    else -> ""
                }
                p to a
            }
            rawStream.contains("/webrtc", true) && !rawStream.contains("/api/webrtc", true) -> {
                val prefix = rawStream.substringBefore("/webrtc").trimEnd('/')
                if (rawSnap.contains("action=snapshot", true)) {
                    "$prefix/?action=stream" to "$prefix/stream.mjpg"
                } else {
                    "$prefix/stream.mjpg" to "$prefix/?action=stream"
                }
            }
            rawStream.contains("/api/webrtc", true) -> {
                rawStream.replace("/api/webrtc", "/api/stream.mjpeg", true) to ""
            }
            base.isNotBlank() -> "$base/webcam/stream.mjpg" to "$base/webcam/?action=stream"
            else -> rawStream to ""
        }
        val pOut = withMjpegFps(rewriteLanUrlIfRemote(primaryRaw, profile), fps)
        val aOut = withMjpegFps(rewriteLanUrlIfRemote(altRaw, profile), fps).let { if (it == pOut) "" else it }
        return pOut to aOut
    }

    fun resolveCamControlUrl(cam: WebcamInfo?, profile: PrinterProfile?): String {
        if (profile?.isSnapmakerCloud == true || cam?.isRemoteScreen == true) return ""
        val candidates = listOf(cam?.streamUrl.orEmpty(), cam?.snapshotUrl.orEmpty())
        for (raw in candidates) {
            val u = rewriteLanUrlIfRemote(raw.trim(), profile)
            if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) continue
            val low = u.lowercase()
            if (low.contains("/api/webrtc") || low.contains("/api/frame.jpeg") || low.contains("/api/stream.") ||
                low.contains("/janus") || low.contains("/screen") || low.endsWith("/gui") || low.contains("/multiace")
            ) continue
            val uri = runCatching { URI(u) }.getOrNull() ?: continue
            val scheme = uri.scheme ?: continue
            val auth = uri.rawAuthority ?: continue
            var path = uri.rawPath.orEmpty().trimEnd('/')
            val suffixes = listOf("/stream.mjpg", "/stream.mjpeg", "/webrtc", "/snapshot.jpg", "/control")
            for (sfx in suffixes) {
                if (path.endsWith(sfx, true)) {
                    path = path.dropLast(sfx.length)
                    break
                }
            }
            val cleanPrefix = "$scheme://$auth${path.trimEnd('/')}"
            return if (path.isBlank()) "$cleanPrefix/webcam/control" else "$cleanPrefix/control"
        }
        val base = resolveCamBase(profile)
        return if (base.isNotBlank()) "$base/webcam/control" else ""
    }

    fun executeV4l2Rpc(
        controlUrl: String,
        profile: PrinterProfile?,
        method: String,
        params: JSONObject? = null
    ): Result<JSONObject> {
        if (!controlUrl.startsWith("http://", true) && !controlUrl.startsWith("https://", true)) {
            return Result.failure(IllegalArgumentException("Missing camera URL"))
        }
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", method)
            if (params != null) put("params", params)
        }
        val req = buildTargetRequest(controlUrl, profile)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return runCatching {
            generalHttp.newCall(req).execute().use { res ->
                val bodyStr = res.body.string()
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val trimmed = bodyStr.trim()
                if (!trimmed.startsWith("{")) error("Invalid server response")
                val json = JSONObject(trimmed)
                val errObj = json.optJSONObject("error")
                if (errObj != null) error(errObj.optString("message", "JSON-RPC error"))
                json.optJSONObject("result") ?: JSONObject()
            }
        }
    }

    fun fetchV4l2ControlsSnapshot(controlUrl: String, profile: PrinterProfile?): JSONObject {
        val listRes = executeV4l2Rpc(controlUrl, profile, "list")
        if (listRes.isFailure) {
            return JSONObject()
                .put("supported", false)
                .put("driverInfo", "")
                .put("controls", JSONArray())
                .put("error", listRes.exceptionOrNull()?.message ?: "Control endpoint unavailable")
        }
        val controls = listRes.getOrThrow().optJSONArray("controls") ?: JSONArray()
        val info = executeV4l2Rpc(controlUrl, profile, "info")
            .getOrNull()
            ?.optString("info", "")
            ?.trim()
            .orEmpty()
        return JSONObject()
            .put("supported", true)
            .put("driverInfo", info)
            .put("controls", controls)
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
        if (u.startsWith("/")) return if (base.isNotBlank()) "$base$u" else ""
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
        val token = if (profile?.useRemote == true || profile?.isSnapmakerCloud == true) profile.remoteToken.trim() else ""
        if (url.startsWith("https://", true) && token.isNotBlank()) {
            b.header("Authorization", formatAuthHeader(token))
        }
        return b
    }

    fun resolveProxyTargetOrigin(kind: String, profile: PrinterProfile): Pair<String, String> {
        if (profile.isSnapmakerCloud) return "" to ""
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
            val cams = moonraker.state.value.webcams
            val guiCam = cams.firstOrNull {
                it.isRemoteScreen && (it.streamUrl.contains("/screen", true) || it.name.equals("gui", true))
            } ?: cams.firstOrNull { it.isRemoteScreen }
            val raw = guiCam?.streamUrl?.trim().orEmpty()
            if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
                val uri = runCatching { URI(raw) }.getOrNull()
                if (uri != null && !uri.host.isNullOrBlank()) {
                    val portPart = if (uri.port > 0) ":${uri.port}" else ""
                    return "${uri.scheme}://${uri.host}$portPart" to ""
                }
            }
        }

        val rawHost = profile.host
            .removePrefix("http://")
            .removePrefix("https://")
            .trim()
            .trimEnd('/')
        val cleanHost = rawHost.substringBefore(":")
        val hostPort = rawHost.substringAfter(":", "").ifBlank { profile.port.trim() }
        val origin = if (cleanHost.isBlank()) {
            ""
        } else if (hostPort.isNotBlank() && hostPort != "7125" && hostPort != "7126") {
            "http://$cleanHost:$hostPort"
        } else {
            "http://$cleanHost"
        }
        return origin to ""
    }

    suspend fun fetchFleetSnapshots(): List<JSONObject> = coroutineScope {
        val activeId = activeProfile()?.id
        config.profiles.map { profile ->
            async(Dispatchers.IO) {
                if (profile.isSnapmakerCloud) {
                    if (profile.id == activeId && snapmakerCloud.isSignedIn && profile.snapmakerSn.isNotBlank()) {
                        val st = moonraker.state.value
                        val activeTool = st.toolheads.firstOrNull { it.objectName == st.activeExtruder }
                            ?: st.toolheads.firstOrNull()
                        return@async JSONObject().apply {
                            put("profile", profile.toJsonObject())
                            put("connectionMode", profile.connectionMode.wire)
                            put("online", st.connected)
                            put("printState", if (st.connected) st.printState else "offline")
                            put("filename", st.filename)
                            put("progress", st.progress.coerceIn(0f, 1f))
                            put("extruderTemp", activeTool?.temp ?: 0.0)
                            put("extruderTarget", activeTool?.target ?: 0.0)
                            put("bedTemp", st.bedTemp)
                            put("bedTarget", st.bedTarget)
                        }
                    }
                    return@async JSONObject().apply {
                        put("profile", profile.toJsonObject())
                        put("connectionMode", profile.connectionMode.wire)
                        put("online", false)
                        put("printState", "offline")
                    }
                }
                val ep = profile.effectiveEndpoint()
                if (ep.isBlank()) {
                    return@async JSONObject().apply {
                        put("profile", profile.toJsonObject())
                        put("connectionMode", profile.connectionMode.wire)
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
                                put("connectionMode", profile.connectionMode.wire)
                                put("online", false)
                                put("printState", "offline")
                            }
                        }
                        val status = JSONObject(res.body.string())
                            .optJSONObject("result")
                            ?.optJSONObject("status")
                            ?: return@async JSONObject().apply {
                                put("profile", profile.toJsonObject())
                                put("connectionMode", profile.connectionMode.wire)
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
                            put("connectionMode", profile.connectionMode.wire)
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
                        put("connectionMode", profile.connectionMode.wire)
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
    val orcaService = WebOrcaService(backend)
    orcaService.startCollectorAndWarmup()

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

        intercept(io.ktor.server.application.ApplicationCallPipeline.Plugins) {
            val reqPath = context.request.local.uri.substringBefore("?")
            if (reqPath == "/" || reqPath == "/index.html" || reqPath == "/app.js" ||
                reqPath == "/styles.css" || reqPath == "/i18n.js" || reqPath == "/sw.js" ||
                reqPath == "/manifest.webmanifest"
            ) {
                context.response.header(HttpHeaders.CacheControl, "no-cache, no-store, must-revalidate")
                context.response.header(HttpHeaders.Pragma, "no-cache")
            }
        }

        routing {
            webSocket("/ws") {
                send(Frame.Text(backend.buildLivePayloadJson().toString()))
                send(Frame.Text(JSONObject().put("type", "slicer").put("state", orcaService.buildStateJson()).toString()))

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
                fun resolveRequestLang(call: ApplicationCall): String? {
                    val q = call.request.queryParameters["lang"]?.trim().orEmpty()
                    if (q.isNotEmpty() && !q.equals("auto", ignoreCase = true)) return q
                    val hdr = call.request.headers[HttpHeaders.AcceptLanguage]?.trim().orEmpty()
                    if (hdr.isEmpty()) return null
                    return hdr.split(',').firstOrNull()?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() }
                }

                get("/bootstrap") {
                    orcaService.updateClientHintLanguage(resolveRequestLang(call))
                    call.respondJson(backend.buildBootstrapJson())
                }

                get("/version") {
                    call.respondJson(WebBuildInfo.toJsonObject())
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
                    backend.manualCfOverrideProfiles.clear()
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
                    val nextMode = when {
                        body.has("mode") || body.has("connection_mode") || body.has("connectionMode") -> {
                            val rawMode = body.optString("mode", body.optString("connection_mode", body.optString("connectionMode", "")))
                            PrinterConnectionMode.fromWire(rawMode, target.useRemote)
                        }
                        body.has("useRemote") -> {
                            if (body.optBoolean("useRemote")) PrinterConnectionMode.CF else PrinterConnectionMode.LAN
                        }
                        else -> {
                            val avail = target.availableModes().ifEmpty { listOf(PrinterConnectionMode.LAN, PrinterConnectionMode.CF) }
                            val idx = avail.indexOf(target.connectionMode)
                            if (idx >= 0 && avail.size > 1) {
                                avail[(idx + 1) % avail.size]
                            } else if (avail.isNotEmpty() && idx < 0) {
                                avail.first()
                            } else if (target.connectionMode == PrinterConnectionMode.LAN) {
                                PrinterConnectionMode.CF
                            } else {
                                PrinterConnectionMode.LAN
                            }
                        }
                    }
                    when (nextMode) {
                        PrinterConnectionMode.LAN -> if (target.host.isBlank()) {
                            call.respondJson(JSONObject().put("error", "Profil nemá nastavenou LAN IP / Host."), HttpStatusCode.BadRequest)
                            return@post
                        }
                        PrinterConnectionMode.CF -> if (target.remoteUrl.isBlank()) {
                            call.respondJson(JSONObject().put("error", "Profil nemá nastavenou Cloudflare / Remote URL."), HttpStatusCode.BadRequest)
                            return@post
                        }
                        PrinterConnectionMode.SNAPMAKER_CLOUD -> if (target.snapmakerSn.isBlank()) {
                            call.respondJson(JSONObject().put("error", "Profil nemá přiřazené Snapmaker SN."), HttpStatusCode.BadRequest)
                            return@post
                        }
                    }
                    if (nextMode == PrinterConnectionMode.CF) {
                        backend.manualCfOverrideProfiles.add(id)
                    } else {
                        backend.manualCfOverrideProfiles.remove(id)
                    }
                    val updated = target.withConnectionMode(nextMode)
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
                    val legacyRemote = o.optBoolean("use_remote", o.optBoolean("useRemote", false))
                    val rawConnMode = o.optString("connection_mode", o.optString("connectionMode", ""))
                    val connMode = PrinterConnectionMode.fromWire(rawConnMode, legacyRemote)
                    val profile = PrinterProfile(
                        id = id,
                        name = o.optString("name", "Klipper").trim().ifBlank { "Klipper" },
                        host = o.optString("host", "").trim(),
                        port = o.optString("port", "7125").trim().ifBlank { "7125" },
                        remoteUrl = o.optString("remote_url", o.optString("remoteUrl", "")).trim(),
                        useRemote = (connMode == PrinterConnectionMode.CF),
                        connectionMode = connMode,
                        remoteToken = o.optString("remote_token", o.optString("remoteToken", "")).trim(),
                        snapmakerSn = o.optString("snapmaker_sn", o.optString("snapmakerSn", "")).trim(),
                        snapmakerDeviceId = o.optString("snapmaker_device_id", o.optString("snapmakerDeviceId", "")).trim(),
                        snapmakerDeviceName = o.optString("snapmaker_device_name", o.optString("snapmakerDeviceName", "")).trim(),
                        fallbackCamUrl = o.optString("cam_url", o.optString("fallbackCamUrl", "")).trim(),
                        fallbackCamMode = WebRtcMode.entries.firstOrNull {
                            it.name == o.optString("cam_mode", o.optString("fallbackCamMode", ""))
                        } ?: WebRtcMode.CAMERA_STREAMER,
                        powerMode = PowerMode.entries.firstOrNull {
                            it.name == o.optString("power_mode", o.optString("powerMode", "NONE"))
                        } ?: PowerMode.NONE,
                        shellyHost = o.optString("shelly_host", o.optString("shellyHost", "")).trim(),
                        shellyRemoteUrl = o.optString("shelly_remote_url", o.optString("shellyRemoteUrl", "")).trim(),
                        mqttPrefix = o.optString("mqtt_prefix", o.optString("mqttPrefix", "")).trim(),
                        dryerHost = o.optString("dryer_host", o.optString("dryerHost", "")).trim(),
                        dryerRemoteUrl = o.optString("dryer_remote_url", o.optString("dryerRemoteUrl", "")).trim()
                    )
                    val cfg = backend.config
                    val exists = cfg.profiles.any { it.id == id }
                    val updatedList = if (exists) {
                        cfg.profiles.map { if (it.id == id) profile else it }
                    } else {
                        cfg.profiles + profile
                    }
                    val activeId = if (cfg.activeProfileId.isBlank() || !exists) id else cfg.activeProfileId
                    if (connMode == PrinterConnectionMode.CF) {
                        backend.manualCfOverrideProfiles.add(id)
                    } else {
                        backend.manualCfOverrideProfiles.remove(id)
                    }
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
                    var langChanged: String? = null
                    if (o.has("language")) {
                        val langCode = o.optString("language", "auto").trim().ifBlank { "auto" }.lowercase()
                        cfg = cfg.copy(languageCode = langCode)
                        langChanged = langCode
                    }
                    if (o.has("snapshotIntervalMs")) {
                        cfg = cfg.copy(snapshotIntervalMs = o.optLong("snapshotIntervalMs", cfg.snapshotIntervalMs).coerceIn(250L, 10000L))
                    }
                    if (o.has("mjpegFps") || o.has("mjpeg_fps")) {
                        val fpsVal = if (o.has("mjpegFps")) o.optInt("mjpegFps", cfg.mjpegFps) else o.optInt("mjpeg_fps", cfg.mjpegFps)
                        cfg = cfg.copy(mjpegFps = fpsVal.coerceIn(0, 60))
                    }
                    if (o.has("cfCamMode") || o.has("cf_cam_mode")) {
                        val rawMode = (if (o.has("cfCamMode")) o.optString("cfCamMode") else o.optString("cf_cam_mode")).trim().lowercase()
                        cfg = cfg.copy(cfCamMode = if (rawMode == "snapshot") "snapshot" else "mjpeg")
                    }
                    if (o.has("autoSwitchLanCf")) {
                        backend.manualCfOverrideProfiles.clear()
                        cfg = cfg.copy(autoSwitchLanCf = o.optBoolean("autoSwitchLanCf", cfg.autoSwitchLanCf))
                    }
                    if (o.has("multiacePreflight") || o.has("multiace_preflight")) {
                        val v = if (o.has("multiacePreflight")) o.optBoolean("multiacePreflight", cfg.multiacePreflight)
                        else o.optBoolean("multiace_preflight", cfg.multiacePreflight)
                        cfg = cfg.copy(multiacePreflight = v)
                    }
                    if (o.has("multiaceSelect") || o.has("multiace_select")) {
                        val raw = (if (o.has("multiaceSelect")) o.optString("multiaceSelect") else o.optString("multiace_select"))
                            .trim().lowercase()
                        val normalized = when (raw) {
                            "auto", "on_mismatch", "manual" -> raw
                            else -> "auto"
                        }
                        cfg = cfg.copy(multiaceSelect = normalized)
                    }
                    if (o.has("multiaceTolerance") || o.has("multiace_tolerance")) {
                        val raw = (if (o.has("multiaceTolerance")) o.optString("multiaceTolerance") else o.optString("multiace_tolerance"))
                            .trim().lowercase()
                        val normalized = when (raw) {
                            "exact", "near", "material" -> raw
                            else -> "exact"
                        }
                        cfg = cfg.copy(multiaceTolerance = normalized)
                    }
                    if (o.has("slicerMode") || o.has("slicer_mode")) {
                        val raw = (if (o.has("slicerMode")) o.optString("slicerMode") else o.optString("slicer_mode")).trim().lowercase()
                        cfg = cfg.copy(slicerMode = if (raw == "full") "full" else "quick")
                    }
                    if (o.has("dashboardCards") || o.has("dashboard_cards")) {
                        val arr = o.optJSONArray("dashboardCards") ?: o.optJSONArray("dashboard_cards")
                        cfg = cfg.copy(dashboardCards = WebConfigStore.parseDashboardCardsJsonArray(arr))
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
                    if (langChanged != null) {
                        resolveRequestLang(call)?.let { orcaService.updateClientHintLanguage(it) }
                        orcaService.setLanguage(langChanged)
                    }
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
                            orcaService.setLanguage(pack.code)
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
                        orcaService.setLanguage("auto")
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
                    if (profile?.isSnapmakerCloud == true) {
                        call.respondJson(
                            JSONObject().put("error", "Přímý Moonraker HTTP proxy vyžaduje LAN nebo Cloudflare připojení."),
                            HttpStatusCode.BadRequest
                        )
                        return@get
                    }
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
                    if (profile?.isSnapmakerCloud == true) {
                        call.respondJson(
                            JSONObject().put("error", "Přímý Moonraker HTTP proxy vyžaduje LAN nebo Cloudflare připojení."),
                            HttpStatusCode.BadRequest
                        )
                        return@post
                    }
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
                    val jsonStr = WebConfigStore.exportBackupJson(backend.config)
                    call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"klippercontrol-backup.json\"")
                    call.respondText(jsonStr, ContentType.Application.Json)
                }

                post("/backup/import") {
                    val raw = call.receiveText()
                    val parsed = WebConfigStore.importBackupJson(raw)
                    parsed.onSuccess { imported ->
                        backend.snapmakerCloud.reloadFromDisk()
                        backend.updateConfig(imported, resetAutoOff = true)
                        orcaService.setLanguage(imported.languageCode)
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
                        "ace_set_auto_dry" -> m.aceSetAutoDry(
                            unitIdx = o.optInt("unit", 0),
                            enable = o.optBoolean("enable", false),
                            rhStart = if (o.has("rhStart")) o.optInt("rhStart", 45) else o.optInt("rh_start", 45),
                            rhEnd = if (o.has("rhEnd")) o.optInt("rhEnd", 35) else o.optInt("rh_end", 35),
                            temp = o.optInt("temp", 50),
                            addTime = if (o.has("addTime")) o.optInt("addTime", 60) else o.optInt("add_time", 60)
                        )
                        "ace_feed_assist" -> m.aceSetFeedAssist(o.optInt("unit", 0), o.optInt("slot", 0), o.optBoolean("enable", true))
                        else -> {
                            call.respondJson(JSONObject().put("error", "Neznámá akce: $action"), HttpStatusCode.BadRequest)
                            return@post
                        }
                    }
                    call.respondJson(JSONObject().put("ok", true))
                }

                post("/printer/refresh-ace") {
                    backend.moonraker.refreshAceStateNow()
                    call.respondJson(backend.moonraker.state.value.toJsonObject())
                }

                get("/multiace/materials") {
                    val raw = backend.moonraker.fetchMultiAceMaterialsRaw()
                    if (raw != null) {
                        call.respondJson(raw)
                    } else {
                        val mats = backend.moonraker.state.value.multiAce.availableMaterials
                            .ifEmpty { listOf("PLA", "PLA-CF", "PETG", "PETG-CF", "ABS", "ASA", "TPU", "PA", "PA-CF", "PC") }
                        call.respondJson(JSONObject().put("materials", JSONArray(mats)).put("db", JSONObject()))
                    }
                }

                post("/multiace/slot-override") {
                    val o = JSONObject(call.receiveText())
                    val unit = o.optInt("unit", o.optInt("ace", 0)).coerceAtLeast(0)
                    val slot = o.optInt("slot", 0).coerceIn(0, 3)
                    val material = o.optString("material", "").trim()
                    val brand = o.optString("brand", o.optString("vendor", "Generic")).trim()
                    val subType = o.optString("subType", o.optString("subtype", "Basic")).trim()
                    val colorHex = when {
                        o.has("colorHex") && !o.isNull("colorHex") -> o.optLong("colorHex")
                        else -> {
                            val clean = o.optString("colorCss", o.optString("color", "#ffffff")).removePrefix("#").take(6)
                            (clean.toLongOrNull(16) ?: 0xFFFFFFL) or 0xFF000000L
                        }
                    }
                    val (ok, err) = backend.moonraker.aceSetSlotOverrideNow(unit, slot, material, colorHex, brand, subType)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Slot override failed"), HttpStatusCode.BadGateway)
                        return@post
                    }
                    call.respondJson(JSONObject().put("ok", true).put("printer", backend.moonraker.state.value.toJsonObject()))
                }

                delete("/multiace/slot-override/{unit}/{slot}") {
                    val unit = call.parameters["unit"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    val slot = call.parameters["slot"]?.toIntOrNull()?.coerceIn(0, 3) ?: 0
                    val (ok, err) = backend.moonraker.aceClearSlotOverrideNow(unit, slot)
                    if (!ok) {
                        call.respondJson(JSONObject().put("error", err ?: "Clear override failed"), HttpStatusCode.BadGateway)
                        return@delete
                    }
                    call.respondJson(JSONObject().put("ok", true).put("printer", backend.moonraker.state.value.toJsonObject()))
                }

                post("/multiace/settings") {
                    val o = JSONObject(call.receiveText())
                    val m = backend.moonraker
                    when (val action = o.optString("action", "")) {
                        "mode" -> m.multiAceSetMode(o.optString("mode", ""))
                        "head_ace" -> m.multiAceSetHeadAce(o.optInt("head", 0), o.optInt("ace", 0))
                        "head_feeder" -> m.multiAceSetHeadFeeder(o.optInt("head", 0), o.optBoolean("enable", false))
                        "head_manual" -> m.multiAceSetHeadManual(o.optInt("head", 0), o.optBoolean("enable", false))
                        "toggle" -> m.multiAceSetToggle(o.optString("key", ""), o.optBoolean("enable", false))
                        "purge" -> m.multiAceSetPurge(
                            scale = if (o.has("scale") && !o.isNull("scale")) o.optInt("scale") else null,
                            floor = if (o.has("floor") && !o.isNull("floor")) o.optInt("floor") else null,
                            cap = if (o.has("cap") && !o.isNull("cap")) o.optInt("cap") else null,
                            matrix = if (o.has("matrix") && !o.isNull("matrix")) o.optBoolean("matrix") else null,
                            defaults = o.optBoolean("defaults", false)
                        )
                        "preflight_copies" -> m.multiAceSetPreflightCopies(
                            maxCopies = o.optInt("max", 1),
                            strict = if (o.has("strict") && !o.isNull("strict")) o.optBoolean("strict") else null
                        )
                        "eject_lock" -> m.multiAceSetEjectLock(
                            unitIdx = o.optInt("unit", o.optInt("ace", 0)),
                            slotIdx = o.optInt("slot", 0),
                            locked = o.optBoolean("lock", false)
                        )
                        else -> {
                            call.respondJson(JSONObject().put("error", "Unknown multiACE setting action: $action"), HttpStatusCode.BadRequest)
                            return@post
                        }
                    }
                    delay(250)
                    m.refreshAceStateNow(1200L)
                    call.respondJson(JSONObject().put("ok", true).put("printer", m.state.value.toJsonObject()))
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

                post("/dryer/start") {
                    val o = JSONObject(call.receiveText().ifBlank { "{}" })
                    backend.dryerController.startZone(
                        moonraker = backend.moonraker,
                        printerState = backend.moonraker.state.value,
                        zoneCode = o.optString("zone", "L"),
                        targetC = o.optDouble("target", 55.0),
                        minutes = o.optInt("minutes", 240),
                        fan = o.optBoolean("fan", true),
                        rhFinish = o.optBoolean("rhFinish", false),
                        rhTarget = o.optDouble("rhTarget", 20.0),
                        source = o.optString("source", "manual"),
                        continuous = o.optBoolean("continuous", false)
                    )
                    call.respondJson(JSONObject().put("ok", true).put("dryer", backend.effectiveDryerJson()))
                }

                post("/dryer/stop") {
                    val o = JSONObject(call.receiveText().ifBlank { "{}" })
                    val zone = if (o.has("zone") && !o.isNull("zone")) o.optString("zone") else null
                    backend.dryerController.stopZone(
                        moonraker = backend.moonraker,
                        printerState = backend.moonraker.state.value,
                        zoneCode = zone
                    )
                    call.respondJson(JSONObject().put("ok", true).put("dryer", backend.effectiveDryerJson()))
                }

                post("/dryer/auto") {
                    val o = JSONObject(call.receiveText().ifBlank { "{}" })
                    backend.dryerController.setAuto(
                        moonraker = backend.moonraker,
                        printerState = backend.moonraker.state.value,
                        zoneCode = o.optString("zone", "L"),
                        enable = o.optBoolean("enable", true),
                        rh = o.optDouble("rh", 25.0),
                        targetC = o.optDouble("target", 60.0),
                        minutes = o.optInt("minutes", 180)
                    )
                    call.respondJson(JSONObject().put("ok", true).put("dryer", backend.effectiveDryerJson()))
                }

                post("/dryer/standby") {
                    val o = JSONObject(call.receiveText().ifBlank { "{}" })
                    backend.dryerController.setStandby(
                        moonraker = backend.moonraker,
                        printerState = backend.moonraker.state.value,
                        enable = o.optBoolean("enable", true)
                    )
                    call.respondJson(JSONObject().put("ok", true).put("dryer", backend.effectiveDryerJson()))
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
                    val subType = o.optString("subType", o.optString("subtype", "")).trim()
                    val vendor = o.optString("vendor", o.optString("brand", "")).trim()
                    val temp = o.optInt("temp", 210).coerceIn(150, 350)
                    WebFilamentStore.updateSlot(
                        idx,
                        FilamentSlotInfo(
                            material = material,
                            colorHex = colorHex,
                            temp = temp
                        )
                    )
                    val st = backend.moonraker.state.value
                    val tool = st.toolheads.getOrNull(idx)
                    val aceIdx = tool?.aceIndex
                    val aceSlot = tool?.aceSlot
                    val aceDriven = tool != null && aceIdx != null && aceSlot != null && !tool.feeder && !tool.manual && st.multiAce.detected
                    if (aceDriven) {
                        backend.moonraker.aceSetSlotOverrideNow(
                            unitIdx = aceIdx,
                            slotIdx = aceSlot,
                            material = material,
                            colorHex = colorHex,
                            brand = vendor.ifBlank { tool.filamentVendor ?: "Generic" },
                            subType = subType.ifBlank { tool.filamentSubType ?: "Basic" }
                        )
                    } else if (st.supportsPrinterFilamentConfig && tool?.filamentEditable != false) {
                        backend.moonraker.setFilamentConfig(idx, material, colorHex, subType = subType, vendor = vendor)
                    }
                    call.respondJson(
                        JSONObject()
                            .put("filaments", WebFilamentStore.toJsonArray())
                            .put("printer", backend.moonraker.state.value.toJsonObject())
                    )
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
                    if (profile?.isSnapmakerCloud == true) {
                        if (!backend.moonraker.state.value.connected) {
                            call.respond(HttpStatusCode.ServiceUnavailable)
                            return@get
                        }
                        val bytes = backend.moonraker.fetchSnapmakerCloudSnapshotBytes().getOrNull()
                        if (bytes == null || bytes.isEmpty()) {
                            call.respond(HttpStatusCode.BadGateway)
                        } else {
                            val isPng = bytes.size >= 4 &&
                                bytes[0] == 0x89.toByte() &&
                                bytes[1] == 0x50.toByte() &&
                                bytes[2] == 0x4E.toByte() &&
                                bytes[3] == 0x47.toByte()
                            call.respondBytes(bytes, if (isPng) ContentType.Image.PNG else ContentType.Image.JPEG)
                        }
                        return@get
                    }
                    val cams = backend.resolveWebcamList(profile)
                    val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    if (cam == null) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    val (snapUrl, altSnapUrl) = backend.resolveCamSnapshotUrls(cam, profile)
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
                    if (!snapUrl.startsWith("http://", true) && !snapUrl.startsWith("https://", true)) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    fun fetchSnap(url: String): Pair<Int, ByteArray?> {
                        val sep = if (url.contains("?")) "&" else "?"
                        val req = backend.buildTargetRequest("$url${sep}_t=${System.currentTimeMillis()}", profile).get().build()
                        return runCatching {
                            backend.httpClient().newCall(req).execute().use { res ->
                                res.code to (if (res.isSuccessful) res.body.bytes() else null)
                            }
                        }.getOrElse { 502 to null }
                    }
                    val bytes = withContext(Dispatchers.IO) {
                        val (code, firstBytes) = fetchSnap(snapUrl)
                        if (firstBytes != null && firstBytes.isNotEmpty()) {
                            firstBytes
                        } else if ((code == 404 || code == 502) && altSnapUrl.isNotBlank()) {
                            fetchSnap(altSnapUrl).second
                        } else {
                            null
                        }
                    }
                    if (bytes == null || bytes.isEmpty()) {
                        call.respond(HttpStatusCode.BadGateway)
                    } else {
                        call.respondBytes(bytes, ContentType.Image.JPEG)
                    }
                }

                post("/cam/stop") {
                    backend.moonraker.stopSnapmakerCameraMonitor()
                    call.respondJson(JSONObject().put("ok", true))
                }

                get("/cam/control") {
                    val profile = backend.activeProfile()
                    if (profile?.isSnapmakerCloud == true) {
                        call.respondJson(
                            JSONObject()
                                .put("supported", false)
                                .put("driverInfo", "")
                                .put("controls", JSONArray())
                        )
                        return@get
                    }
                    val cams = backend.resolveWebcamList(profile)
                    val idx = (call.request.queryParameters["index"]?.toIntOrNull() ?: 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    val controlUrl = backend.resolveCamControlUrl(cam, profile)
                    if (controlUrl.isBlank()) {
                        call.respondJson(
                            JSONObject()
                                .put("supported", false)
                                .put("driverInfo", "")
                                .put("controls", JSONArray())
                        )
                        return@get
                    }
                    val snapJson = withContext(Dispatchers.IO) {
                        backend.fetchV4l2ControlsSnapshot(controlUrl, profile)
                    }
                    call.respondJson(snapJson)
                }

                post("/cam/control") {
                    val profile = backend.activeProfile()
                    val body = runCatching { JSONObject(call.receiveText()) }.getOrNull() ?: JSONObject()
                    val cams = backend.resolveWebcamList(profile)
                    val idx = body.optInt("index", 0).coerceIn(0, (cams.size - 1).coerceAtLeast(0))
                    val cam = cams.getOrNull(idx)
                    val controlUrl = backend.resolveCamControlUrl(cam, profile)
                    if (controlUrl.isBlank()) {
                        call.respondJson(JSONObject().put("error", "Control endpoint unavailable"), HttpStatusCode.NotFound)
                        return@post
                    }
                    val action = body.optString("action", "set").trim().lowercase()
                    val rpcRes = withContext(Dispatchers.IO) {
                        when (action) {
                            "reset" -> backend.executeV4l2Rpc(controlUrl, profile, "reset")
                            else -> {
                                val name = body.optString("name", "").trim()
                                if (name.isBlank()) {
                                    Result.failure(IllegalArgumentException("Missing control name"))
                                } else {
                                    val rawVal = body.opt("value") ?: 0
                                    backend.executeV4l2Rpc(
                                        controlUrl,
                                        profile,
                                        "set",
                                        JSONObject().put("name", name).put("value", rawVal)
                                    )
                                }
                            }
                        }
                    }
                    if (rpcRes.isFailure) {
                        call.respondJson(
                            JSONObject().put("error", rpcRes.exceptionOrNull()?.message ?: "Control error"),
                            HttpStatusCode.BadGateway
                        )
                        return@post
                    }
                    val snapJson = withContext(Dispatchers.IO) {
                        backend.fetchV4l2ControlsSnapshot(controlUrl, profile)
                    }
                    call.respondJson(snapJson.put("ok", true))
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
                    val cooldownKey = "${profile?.id.orEmpty()}:$idx"
                    val nowMs = System.currentTimeMillis()
                    if (nowMs < (backend.mjpegFailCooldownUntil[cooldownKey] ?: 0L)) {
                        call.respond(HttpStatusCode.BadGateway)
                        return@get
                    }
                    val reqFps = call.request.queryParameters["fps"]?.toIntOrNull()?.coerceIn(0, 60)
                        ?: backend.config.mjpegFps
                    val (mjpegUrl, altMjpegUrl) = backend.resolveCamMjpegUrls(cam, profile, reqFps)
                    if (!mjpegUrl.startsWith("http://", true) && !mjpegUrl.startsWith("https://", true)) {
                        call.respond(HttpStatusCode.NotFound)
                        return@get
                    }
                    var activeCall: okhttp3.Call? = null
                    fun openMjpeg(url: String): okhttp3.Response? {
                        val r = backend.buildTargetRequest(url, profile).get().build()
                        val c = backend.streamClient().newCall(r)
                        activeCall = c
                        return runCatching { c.execute() }.getOrElse {
                            c.cancel()
                            null
                        }
                    }
                    var upstreamRes = withContext(Dispatchers.IO) { openMjpeg(mjpegUrl) }
                    if ((upstreamRes == null || upstreamRes.code == 404 || upstreamRes.code == 502) && altMjpegUrl.isNotBlank()) {
                        upstreamRes?.close()
                        activeCall?.cancel()
                        upstreamRes = withContext(Dispatchers.IO) { openMjpeg(altMjpegUrl) }
                    }
                    if (upstreamRes == null || !upstreamRes.isSuccessful) {
                        upstreamRes?.close()
                        activeCall?.cancel()
                        backend.mjpegFailCooldownUntil[cooldownKey] = System.currentTimeMillis() + 2500L
                        call.respond(HttpStatusCode.BadGateway)
                        return@get
                    }
                    backend.mjpegFailCooldownUntil.remove(cooldownKey)
                    val ctype = upstreamRes.header("Content-Type") ?: "multipart/x-mixed-replace; boundary=frame"
                    try {
                        call.respondOutputStream(contentType = ContentType.parse(ctype)) {
                            try {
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
                            } finally {
                                activeCall?.cancel()
                            }
                        }
                    } catch (t: Throwable) {
                        activeCall?.cancel()
                        upstreamRes.close()
                        throw t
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
                    if (!targetUrl.startsWith("http://", true) && !targetUrl.startsWith("https://", true)) {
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
                        try {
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
                        } catch (t: Throwable) {
                            upstreamRes.close()
                            throw t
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
                    if (!videoUrl.startsWith("http://", true) && !videoUrl.startsWith("https://", true)) {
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
                    try {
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
                    } catch (t: Throwable) {
                        upstreamRes.close()
                        throw t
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
                    if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                        call.respondJson(JSONObject().put("error", "Kamera není dostupná"), HttpStatusCode.NotFound)
                        return@post
                    }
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
                    if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                        call.respondJson(JSONObject().put("error", "Kamera není dostupná"), HttpStatusCode.NotFound)
                        return@post
                    }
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
                    if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
                        call.respondJson(JSONObject().put("error", "Kamera není dostupná"), HttpStatusCode.NotFound)
                        return@post
                    }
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
                    if (!targetUrl.startsWith("http://", true) && !targetUrl.startsWith("https://", true)) {
                        call.respondJson(JSONObject().put("error", "Kamera není dostupná"), HttpStatusCode.NotFound)
                        return@post
                    }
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

                route("/slicer") {
                    suspend fun ApplicationCall.respondSlicerError(t: Throwable) {
                        val available = org.orcaport.mobile.engine.Native.isAvailable
                        val status = if (!available) HttpStatusCode.ServiceUnavailable else HttpStatusCode.BadRequest
                        respondJson(
                            JSONObject()
                                .put("error", t.message ?: t.javaClass.simpleName)
                                .put("available", available),
                            status
                        )
                    }

                    get("/state") {
                        orcaService.updateClientHintLanguage(resolveRequestLang(call))
                        call.respondJson(orcaService.buildStateJson())
                    }

                    post("/init") {
                        val hint = resolveRequestLang(call)
                        val ok = orcaService.ensureStarted(hint)
                        val st = orcaService.buildStateJson()
                        if (!ok && !org.orcaport.mobile.engine.Native.isAvailable) {
                            call.respondJson(st.put("error", org.orcaport.mobile.engine.Native.loadError ?: "OrcaSlicer unavailable"), HttpStatusCode.ServiceUnavailable)
                        } else {
                            call.respondJson(st)
                        }
                    }

                    post("/project/action") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            val action = o.optString("action", "")
                            orcaService.projectAction(action, o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/primitive") {
                        runCatching {
                            val raw = call.receiveText()
                            val o = if (raw.isBlank()) JSONObject() else JSONObject(raw)
                            val shape = o.optString("shape").ifBlank { o.optString("type", "Cube") }
                            orcaService.addCubePrimitive(shape)
                        }
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/import") {
                        runCatching {
                            val multipart = call.receiveMultipart()
                            var fileName = ""
                            var bytes: ByteArray? = null
                            var newProject = false
                            multipart.forEachPart { part ->
                                when (part) {
                                    is PartData.FormItem -> {
                                        if (part.name == "newProject") {
                                            newProject = part.value.equals("true", true)
                                        }
                                    }
                                    is PartData.FileItem -> {
                                        fileName = part.originalFileName ?: "model.stl"
                                        bytes = part.provider().toByteArray()
                                    }
                                    else -> {}
                                }
                                part.dispose()
                            }
                            val fileBytes = bytes ?: throw IllegalArgumentException("Missing model file")
                            orcaService.importUploadedFile(fileName, fileBytes, newProject)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/zip/import") {
                        runCatching {
                            val o = JSONObject(call.receiveText())
                            val path = o.optString("path", "")
                            val entries = o.optJSONArray("entries") ?: JSONArray()
                            orcaService.importZipEntries(path, entries)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/presets") {
                        runCatching {
                            val type = call.request.queryParameters["type"]?.ifBlank { "print" } ?: "print"
                            val all = call.request.queryParameters["all"] == "true" || call.request.queryParameters["all"] == "1"
                            JSONObject().put("items", orcaService.listPresets(type, all))
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/presets/select") {
                        runCatching {
                            val o = JSONObject(call.receiveText())
                            val type = o.optString("type", "print")
                            val name = o.optString("name", "")
                            val slot = if (o.has("slot") && !o.isNull("slot")) o.optInt("slot") else null
                            orcaService.selectPreset(type, name, slot)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/presets/save") {
                        runCatching {
                            val o = JSONObject(call.receiveText())
                            val type = o.optString("type", "print")
                            val name = o.optString("name", "")
                            val toProject = o.optBoolean("toProject", false)
                            orcaService.savePreset(type, name, toProject)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/presets/delete") {
                        runCatching {
                            val o = JSONObject(call.receiveText())
                            val type = o.optString("type", "print")
                            val name = o.optString("name", "")
                            orcaService.deletePreset(type, name)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/presets/discard") {
                        runCatching {
                            val o = JSONObject(call.receiveText())
                            val type = o.optString("type", "print")
                            orcaService.discardPreset(type)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/presets/color") {
                        runCatching {
                            val o = JSONObject(call.receiveText())
                            val slot = o.optInt("slot", 0)
                            val color = o.optString("color", "#009688")
                            orcaService.setFilamentColor(slot, color)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/presets/filaments") {
                        runCatching {
                            val o = JSONObject(call.receiveText())
                            val action = o.optString("action", "add")
                            orcaService.manageFilaments(action)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/schema") {
                        orcaService.updateClientHintLanguage(resolveRequestLang(call))
                        runCatching { orcaService.getSchema() }
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/layout") {
                        orcaService.updateClientHintLanguage(resolveRequestLang(call))
                        runCatching { orcaService.getLayout() }
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/config") {
                        runCatching {
                            val type = call.request.queryParameters["type"]?.ifBlank { "print" } ?: "print"
                            val obj = call.request.queryParameters["obj"]?.toIntOrNull()
                            val vol = call.request.queryParameters["vol"]?.toIntOrNull()
                            val rangeParam = call.request.queryParameters["range"]?.takeIf { it.isNotBlank() }
                            val range = rangeParam?.let { rp ->
                                if (rp.startsWith("[")) JSONArray(rp)
                                else JSONArray().apply {
                                    rp.split(",").mapNotNull { it.trim().toDoubleOrNull() }.forEach { put(it) }
                                }
                            }?.takeIf { it.length() == 2 }
                            orcaService.getConfig(type, obj, vol, range)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/config/set") {
                        runCatching {
                            val o = JSONObject(call.receiveText())
                            val type = o.optString("type", "print")
                            val key = o.optString("key", "")
                            val value = o.opt("value") ?: ""
                            val idx = if (o.has("index") && !o.isNull("index")) o.optInt("index") else null
                            val obj = if (o.has("obj") && !o.isNull("obj")) o.optInt("obj") else null
                            val vol = if (o.has("vol") && !o.isNull("vol")) o.optInt("vol") else null
                            val range = o.optJSONArray("range")?.takeIf { it.length() == 2 }
                            orcaService.setConfig(type, key, value, idx, obj, vol, range)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/config/reset") {
                        runCatching {
                            val o = JSONObject(call.receiveText())
                            val type = o.optString("type", "print")
                            val key = o.optString("key", "")
                            val to = o.optString("to", "preset")
                            val obj = if (o.has("obj") && !o.isNull("obj")) o.optInt("obj") else null
                            val vol = if (o.has("vol") && !o.isNull("vol")) o.optInt("vol") else null
                            val range = o.optJSONArray("range")?.takeIf { it.length() == 2 }
                            orcaService.resetConfig(type, key, to, obj, vol, range)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/mode") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.setSettingsMode(o.optString("mode", "expert"))
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/prefs") {
                        runCatching { orcaService.getPreferences() }
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/prefs") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.setPreference(o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/app-config") {
                        runCatching {
                            val key = call.request.queryParameters["key"].orEmpty()
                            orcaService.getAppConfig(key)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/app-config") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.setAppConfig(o.optString("key"), o.optString("value"))
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/custom/bedshape") {
                        runCatching { orcaService.getBedShapeStrings() }
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/custom/imex") {
                        runCatching { orcaService.getImexState() }
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/custom/imex") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.editImex(o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/presets/bed-type") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.setBedType(o.optInt("value", 1))
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/presets/purge-mode") {
                        runCatching { orcaService.getPurgeMode() }
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/presets/purge-mode") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.setPurgeMode(o.optInt("mode", 0))
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/presets/mixed") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.mixedFilamentAction(o.optString("action", ""), o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/printhost") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.printerHostAction(o.optString("action", "open"), o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/objects/layers") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.objectLayersAction(o.optString("action", "state"), o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/objects/menu") {
                        runCatching { orcaService.objectMenuGet() }
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/objects/menu") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.objectMenuRun(o.optString("id", ""), o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/gizmo") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.gizmoAction(o.optString("action", "info"), o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/section") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.sectionAction(o.optString("action", "state"), o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/calib") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.calibrationAction(o.optString("action", "dialog"), o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/plugins/pick") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.pluginPick(o.optString("key", ""))
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/cloud") {
                        runCatching { orcaService.cloudAction("state") }
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/cloud") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.cloudAction(o.optString("action", "state"), o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/sync") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            val mode = o.optString("mode", "all")
                            orcaService.syncWithKlipper(mode)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/create-klipper-printer") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.createKlipperPrinter(o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/wizard") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.wizardAction(o.optString("action", "open_models"), o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/create-printer") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            orcaService.createPrinterAction(o.optString("action", "open"), o)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/slice") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            val curPlate = orcaService.buildStateJson().optInt("currentPlate", 0)
                            val plate = if (o.has("plate")) o.optInt("plate", curPlate) else curPlate
                            val printAfter = o.optBoolean("printAfter", false)
                            orcaService.sliceStart(plate, printAfter)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/slice/cancel") {
                        runCatching { orcaService.sliceCancel() }
                            .onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/upload-klipper") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            val curPlate = orcaService.buildStateJson().optInt("currentPlate", 0)
                            val plate = if (o.has("plate")) o.optInt("plate", curPlate) else curPlate
                            val startPrint = o.optBoolean("startPrint", false)
                            orcaService.uploadToKlipper(plate, startPrint)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/preflight/confirm") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            val sessionId = o.optString("sessionId", "")
                            val assignObj = o.optJSONObject("assignment") ?: JSONObject()
                            val assignment = buildMap<String, String> {
                                for (k in assignObj.keys()) {
                                    put(k, assignObj.optString(k, ""))
                                }
                            }
                            val plan = o.optString("plan", "").ifBlank { null }
                            orcaService.confirmPreflight(sessionId, assignment, plan)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    post("/preflight/cancel") {
                        runCatching {
                            val o = JSONObject(call.receiveText().ifBlank { "{}" })
                            val sessionId = o.optString("sessionId", "")
                            orcaService.cancelPreflight(sessionId)
                        }.onSuccess { call.respondJson(it) }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/export/gcode") {
                        runCatching {
                            val curPlate = orcaService.buildStateJson().optInt("currentPlate", 0)
                            val plate = call.request.queryParameters["plate"]?.toIntOrNull() ?: curPlate
                            orcaService.exportGcodeFile(plate)
                        }.onSuccess { (fileName, bytes) ->
                            call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"$fileName\"")
                            call.respondBytes(bytes, ContentType.Text.Plain)
                        }.onFailure { call.respondSlicerError(it) }
                    }

                    get("/export/3mf") {
                        runCatching { orcaService.exportProject3mf() }
                            .onSuccess { (fileName, bytes) ->
                                call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"$fileName\"")
                                call.respondBytes(bytes, ContentType.Application.OctetStream)
                            }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/export/stl") {
                        runCatching {
                            val drc = call.request.queryParameters["format"]?.equals("drc", ignoreCase = true) == true
                            val selectionOnly = call.request.queryParameters["selectionOnly"] == "true" ||
                                call.request.queryParameters["selectionOnly"] == "1"
                            orcaService.exportStlFile(drc, selectionOnly)
                        }.onSuccess { (fileName, bytes) ->
                            call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"$fileName\"")
                            call.respondBytes(bytes, ContentType.Application.OctetStream)
                        }.onFailure { call.respondSlicerError(it) }
                    }

                    get("/export/generic-3mf") {
                        runCatching { orcaService.exportGeneric3mf() }
                            .onSuccess { (fileName, bytes) ->
                                call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"$fileName\"")
                                call.respondBytes(bytes, ContentType.Application.OctetStream)
                            }
                            .onFailure { call.respondSlicerError(it) }
                    }

                    get("/export/sliced-3mf") {
                        runCatching {
                            val allPlates = call.request.queryParameters["all"] == "true" || call.request.queryParameters["all"] == "1"
                            val curPlate = orcaService.buildStateJson().optInt("currentPlate", 0)
                            val plate = call.request.queryParameters["plate"]?.toIntOrNull() ?: curPlate
                            orcaService.exportSliced3mf(allPlates, plate)
                        }.onSuccess { (fileName, bytes) ->
                            call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"$fileName\"")
                            call.respondBytes(bytes, ContentType.Application.OctetStream)
                        }.onFailure { call.respondSlicerError(it) }
                    }

                    get("/viewport/frame") {
                        runCatching {
                            val w = call.request.queryParameters["w"]?.toIntOrNull() ?: 960
                            val h = call.request.queryParameters["h"]?.toIntOrNull() ?: 600
                            val q = call.request.queryParameters["q"]?.toIntOrNull() ?: 82
                            val interactive = call.request.queryParameters["interactive"]?.let { it == "1" || it.equals("true", true) } ?: false
                            val bytes = orcaService.renderViewportFrame(w, h, q, interactive)
                            bytes to orcaService.currentViewportVersion()
                        }.onSuccess { (bytes, ver) ->
                            if (bytes == null || bytes.isEmpty()) {
                                call.respond(HttpStatusCode.ServiceUnavailable)
                            } else {
                                call.response.header(HttpHeaders.CacheControl, "no-cache, no-store, must-revalidate")
                                call.response.header("X-Viewport-Version", ver.toString())
                                call.respondBytes(bytes, ContentType.Image.JPEG)
                            }
                        }.onFailure { call.respondSlicerError(it) }
                    }

                    post("/viewport/action") {
                        runCatching {
                            val o = JSONObject(call.receiveText())
                            orcaService.viewportActionEx(o)
                        }.onSuccess { outcome ->
                            val jpg = outcome.jpegBytes
                            if (jpg != null && jpg.isNotEmpty()) {
                                call.response.header(HttpHeaders.CacheControl, "no-cache, no-store, must-revalidate")
                                call.response.header("X-Viewport-Version", outcome.viewportVersion.toString())
                                outcome.overlay?.let { ov ->
                                    runCatching {
                                        val encoded = java.net.URLEncoder.encode(ov.toString(), "UTF-8").replace("+", "%20")
                                        if (encoded.length <= 16384) {
                                            call.response.header("X-Viewport-Overlay", encoded)
                                        }
                                    }
                                }
                                call.respondBytes(jpg, ContentType.Image.JPEG)
                            } else {
                                call.respondJson(outcome.json)
                            }
                        }.onFailure { call.respondSlicerError(it) }
                    }

                    post("/ask/reply") {
                        val o = JSONObject(call.receiveText())
                        val id = o.optString("id", "")
                        val answer = o.optJSONObject("answer") ?: JSONObject()
                        val ok = orcaService.replyAsk(id, answer)
                        if (ok) {
                            call.respondJson(JSONObject().put("ok", true))
                        } else {
                            call.respondJson(JSONObject().put("error", "Ask not found"), HttpStatusCode.NotFound)
                        }
                    }
                }

                get("/snapmaker-cloud") {
                    call.respondJson(backend.snapmakerCloud.statusJson())
                }

                post("/snapmaker-cloud") {
                    val o = runCatching { JSONObject(call.receiveText().ifBlank { "{}" }) }.getOrElse { JSONObject() }
                    val action = o.optString("action", "state").trim().lowercase()
                    val region = o.optString("region", "global")
                    try {
                        when (action) {
                            "state" -> {
                                call.respondJson(backend.snapmakerCloud.statusJson())
                            }
                            "login_password" -> {
                                withContext(Dispatchers.IO) {
                                    backend.snapmakerCloud.signInPassword(
                                        email = o.optString("email", ""),
                                        password = o.optString("password", ""),
                                        region = region
                                    )
                                }
                                backend.refreshConnections()
                                call.respondJson(backend.buildBootstrapJson())
                            }
                            "send_code" -> {
                                withContext(Dispatchers.IO) {
                                    backend.snapmakerCloud.sendVerificationCode(
                                        email = o.optString("email", ""),
                                        region = region
                                    )
                                }
                                call.respondJson(
                                    JSONObject()
                                        .put("ok", true)
                                        .put("snapmakerCloud", backend.snapmakerCloud.statusJson())
                                )
                            }
                            "login_code" -> {
                                withContext(Dispatchers.IO) {
                                    backend.snapmakerCloud.signInCode(
                                        email = o.optString("email", ""),
                                        code = o.optString("code", ""),
                                        region = region
                                    )
                                }
                                backend.refreshConnections()
                                call.respondJson(backend.buildBootstrapJson())
                            }
                            "login_token" -> {
                                withContext(Dispatchers.IO) {
                                    backend.snapmakerCloud.signInWebToken(
                                        rawTokenOrUrl = o.optString("token", ""),
                                        region = region
                                    )
                                }
                                backend.refreshConnections()
                                call.respondJson(backend.buildBootstrapJson())
                            }
                            "logout" -> {
                                backend.snapmakerCloud.signOut()
                                backend.refreshConnections()
                                call.respondJson(backend.buildBootstrapJson())
                            }
                            "devices" -> {
                                val devices = withContext(Dispatchers.IO) { backend.snapmakerCloud.devices() }
                                call.respondJson(
                                    JSONObject()
                                        .put("devices", JSONArray().apply { devices.forEach { put(it.toJsonObject()) } })
                                        .put("snapmakerCloud", backend.snapmakerCloud.statusJson())
                                )
                            }
                            "bind_profile" -> {
                                val sn = o.optString("sn", "").trim()
                                val deviceId = o.optString("deviceId", "").trim()
                                val deviceName = o.optString("deviceName", "").trim()
                                if (sn.isBlank()) {
                                    call.respondJson(JSONObject().put("error", "Chybí SN tiskárny"), HttpStatusCode.BadRequest)
                                    return@post
                                }
                                val switchMode = o.optBoolean("switchMode", true)
                                val cfg = backend.config
                                val targetId = o.optString("profileId", cfg.activeProfileId).trim()
                                val existing = cfg.profiles.firstOrNull { it.id == targetId } ?: backend.activeProfile()
                                val updatedCfg = if (existing != null) {
                                    var updated = existing.copy(
                                        snapmakerSn = sn,
                                        snapmakerDeviceId = deviceId,
                                        snapmakerDeviceName = deviceName
                                    )
                                    if (switchMode) {
                                        updated = updated.withConnectionMode(PrinterConnectionMode.SNAPMAKER_CLOUD)
                                    }
                                    cfg.copy(
                                        profiles = cfg.profiles.map { if (it.id == existing.id) updated else it },
                                        activeProfileId = if (switchMode) existing.id else cfg.activeProfileId
                                    )
                                } else {
                                    val createdId = UUID.randomUUID().toString()
                                    val created = PrinterProfile(
                                        id = createdId,
                                        name = deviceName.ifBlank { "Snapmaker U1" },
                                        host = "",
                                        connectionMode = PrinterConnectionMode.SNAPMAKER_CLOUD,
                                        snapmakerSn = sn,
                                        snapmakerDeviceId = deviceId,
                                        snapmakerDeviceName = deviceName
                                    )
                                    cfg.copy(
                                        profiles = cfg.profiles + created,
                                        activeProfileId = createdId
                                    )
                                }
                                backend.updateConfig(updatedCfg)
                                call.respondJson(backend.buildBootstrapJson())
                            }
                            else -> {
                                call.respondJson(
                                    JSONObject().put("error", "Neznámá akce: $action"),
                                    HttpStatusCode.BadRequest
                                )
                            }
                        }
                    } catch (e: SnapmakerCloudException) {
                        val code = HttpStatusCode.fromValue(e.httpStatus.coerceIn(400, 599))
                        call.respondJson(
                            JSONObject()
                                .put("error", e.message ?: "Chyba Snapmaker Cloud")
                                .put("signedOut", e is SnapmakerSignedOutException)
                                .put("snapmakerCloud", backend.snapmakerCloud.statusJson()),
                            code
                        )
                    }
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
                        response?.close()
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
                        val fullUri = call.request.local.uri
                        val rawPath = fullUri.substringBefore("?")
                        val rawQuery = fullUri.substringAfter("?", "")
                        val queryPart = if (rawQuery.isNotBlank()) "?$rawQuery" else ""
                        val prefixBase = "/proxy/$kind/$profileId"
                        val afterPrefix = if (rawPath.startsWith(prefixBase)) rawPath.substring(prefixBase.length) else "/"
                        val upstreamPath = when {
                            afterPrefix.isBlank() -> "/"
                            afterPrefix.startsWith("/") -> afterPrefix
                            else -> "/$afterPrefix"
                        }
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
                                    val loc = resp.header("Location")
                                    if (resp.code in 300..399 && !loc.isNullOrBlank()) {
                                        val rewrittenLoc = when {
                                            loc.startsWith(targetOrigin, ignoreCase = true) ->
                                                prefixBase + loc.substring(targetOrigin.length).ifBlank { "/" }
                                            loc.startsWith("/") && !loc.startsWith(prefixBase) ->
                                                "$prefixBase$loc"
                                            else -> loc
                                        }
                                        call.response.header(HttpHeaders.Location, rewrittenLoc)
                                        call.respond(HttpStatusCode.fromValue(resp.code))
                                        return@use
                                    }
                                    val respCtype = resp.header("Content-Type") ?: "application/octet-stream"
                                    val lowerCtype = respCtype.lowercase()
                                    if (lowerCtype.contains("text/html")) {
                                        var html = resp.body.string()
                                        // Strip meta frame-blocking if present
                                        html = html.replace(
                                            Regex("""<meta[^>]+http-equiv=["']?X-Frame-Options["']?[^>]*>""", RegexOption.IGNORE_CASE),
                                            ""
                                        )
                                        // Rewrite root-relative links preserving quote style
                                        html = html.replace(
                                            Regex("""(href|src|action|poster)=(["'])/(?!/)""", RegexOption.IGNORE_CASE),
                                            "$1=$2$prefixBase/"
                                        )
                                        html = html.replace(
                                            Regex("""(from\s+|import\s*\(?\s*)(["'])/(?!/)"""),
                                            "$1$2$prefixBase/"
                                        )
                                        val baseHref = if (upstreamPath.endsWith("/")) "$prefixBase$upstreamPath" else "$prefixBase${upstreamPath.substringBeforeLast("/", "")}/"
                                        val baseInject = """<base href="$baseHref"><script>(function(){var p="$prefixBase";function rw(u){if(typeof u==="string"){if(u.startsWith("/")&&!u.startsWith("//")&&!u.startsWith(p))return p+u;try{var parsed=new URL(u,location.href);if(parsed.host===location.host&&parsed.pathname.startsWith("/")&&!parsed.pathname.startsWith(p)){parsed.pathname=p+parsed.pathname;return parsed.toString();}}catch(_){}}return u;}var oFetch=window.fetch;if(oFetch){window.fetch=function(u,i){if(typeof Request!=="undefined"&&u instanceof Request){var nu=rw(u.url);if(nu!==u.url)u=new Request(nu,u);}else{u=rw(u);}return oFetch.call(this,u,i);};}var oOpen=XMLHttpRequest.prototype.open;XMLHttpRequest.prototype.open=function(m,u){arguments[1]=rw(u);return oOpen.apply(this,arguments);};var oWS=window.WebSocket;if(oWS){window.WebSocket=function(u,pr){u=rw(String(u));return pr!==undefined?new oWS(u,pr):new oWS(u);};window.WebSocket.prototype=oWS.prototype;}var oES=window.EventSource;if(oES){window.EventSource=function(u,c){return new oES(rw(String(u)),c);};window.EventSource.prototype=oES.prototype;}if(window.history){var oPush=history.pushState;history.pushState=function(s,t,u){return oPush.call(this,s,t,u!=null?rw(String(u)):u);};var oRep=history.replaceState;history.replaceState=function(s,t,u){return oRep.call(this,s,t,u!=null?rw(String(u)):u);};}})();</script>"""
                                        html = if (html.contains("<head>", ignoreCase = true)) {
                                            html.replaceFirst(Regex("<head>", RegexOption.IGNORE_CASE), "<head>$baseInject")
                                        } else {
                                            "$baseInject$html"
                                        }
                                        call.respondText(html, ContentType.Text.Html, HttpStatusCode.fromValue(resp.code))
                                    } else if (lowerCtype.contains("text/css")) {
                                        var css = resp.body.string().replace(
                                            Regex("""url\(\s*(['"]?)/(?!/)"""),
                                            "url($1$prefixBase/"
                                        )
                                        css = css.replace(
                                            Regex("""(@import\s+)(["'])/(?!/)"""),
                                            "$1$2$prefixBase/"
                                        )
                                        call.respondText(css, ContentType.Text.CSS, HttpStatusCode.fromValue(resp.code))
                                    } else if (lowerCtype.contains("javascript") || lowerCtype.contains("ecmascript")) {
                                        var js = resp.body.string().replace(
                                            Regex("""(from\s+|import\s*\(?\s*)(["'])/(?!/)"""),
                                            "$1$2$prefixBase/"
                                        )
                                        if (upstreamPath.startsWith("/multiace", ignoreCase = true)) {
                                            js = js.replace(
                                                "location.pathname.startsWith(\"/multiace\")",
                                                "(location.pathname.startsWith(\"/multiace\")||location.pathname.indexOf(\"/multiace/\")>=0||location.pathname.endsWith(\"/multiace\"))"
                                            )
                                        }
                                        call.respondText(js, ContentType.parse(respCtype), HttpStatusCode.fromValue(resp.code))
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
            route("/proxy/{kind}/{profileId}") {
                get { proxyHandler(call) }
                post { proxyHandler(call) }
                put { proxyHandler(call) }
                delete { proxyHandler(call) }
                head { proxyHandler(call) }
            }
            route("/proxy/{kind}/{profileId}/{...}") {
                get { proxyHandler(call) }
                post { proxyHandler(call) }
                put { proxyHandler(call) }
                delete { proxyHandler(call) }
                head { proxyHandler(call) }
            }

            val proxyWsHandler: suspend DefaultWebSocketServerSession.() -> Unit = {
                val kind = call.parameters["kind"] ?: "fw"
                val profileId = call.parameters["profileId"].orEmpty()
                val profile = backend.config.profiles.firstOrNull { it.id == profileId } ?: backend.activeProfile()
                if (profile == null) {
                    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "No profile"))
                } else {
                    val (targetOrigin, authHeader) = backend.resolveProxyTargetOrigin(kind, profile)
                    if (targetOrigin.isBlank()) {
                        close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "No upstream"))
                    } else {
                        val fullUri = call.request.local.uri
                        val rawPath = fullUri.substringBefore("?")
                        val rawQuery = fullUri.substringAfter("?", "")
                        val queryPart = if (rawQuery.isNotBlank()) "?$rawQuery" else ""
                        val prefixBase = "/proxy/$kind/$profileId"
                        val afterPrefix = if (rawPath.startsWith(prefixBase)) rawPath.substring(prefixBase.length) else "/"
                        val upstreamPath = when {
                            afterPrefix.isBlank() -> "/"
                            afterPrefix.startsWith("/") -> afterPrefix
                            else -> "/$afterPrefix"
                        }
                        val wsOrigin = targetOrigin.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://")
                        val wsUrl = "$wsOrigin$upstreamPath$queryPart"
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
                                response?.close()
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
                }
            }
            webSocket("/proxy/{kind}/{profileId}") { proxyWsHandler() }
            webSocket("/proxy/{kind}/{profileId}/{...}") { proxyWsHandler() }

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
