package cz.klipper.klippercontrol

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.layout.StackPane
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.scene.media.MediaView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jetbrains.skia.Image as SkiaImage
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

enum class DesktopCamMode { WEBRTC, HLS, RTSP, VIDEO, MJPEG, SNAPSHOT, REMOTE_SCREEN }

val DesktopMjpegFpsPresets: List<Int> = listOf(0, 1, 2, 5, 10, 15, 25, 30)

data class DesktopCamControlMenuOption(
    val value: Int,
    val label: String
)

data class DesktopV4l2ControlItem(
    val name: String,
    val type: String,
    val min: Int = 0,
    val max: Int = 0,
    val step: Int = 1,
    val defaultValue: Int = 0,
    val value: Int = 0,
    val readonly: Boolean = false,
    val inactive: Boolean = false,
    val menu: List<DesktopCamControlMenuOption> = emptyList()
)

data class DesktopV4l2ControlsSnapshot(
    val driverInfo: String = "",
    val controls: List<DesktopV4l2ControlItem> = emptyList()
)

fun withDesktopMjpegFps(url: String, fps: Int): String {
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

fun deriveDesktopMjpegUrls(cam: WebcamInfo?, camBase: String, mjpegFps: Int): Pair<String, String> {
    val rawStream = cam?.streamUrl?.trim().orEmpty()
    val rawSnap = cam?.snapshotUrl?.trim().orEmpty()
    val base = camBase.trim().trimEnd('/')

    val (primaryBase, altBase) = when {
        cam?.detectedProtocol == WebcamProtocol.MJPEG || cam?.detectedProtocol == WebcamProtocol.ADAPTIVE_MJPEG -> {
            val p = rawStream.ifBlank { if (base.isNotBlank()) "$base/webcam/stream.mjpg" else "" }
            val a = when {
                p.contains("/stream.mjpg", ignoreCase = true) -> p.replace("/stream.mjpg", "/?action=stream", ignoreCase = true)
                p.contains("/?action=stream", ignoreCase = true) -> p.replace("/?action=stream", "/stream.mjpg", ignoreCase = true)
                p.contains("?action=stream", ignoreCase = true) -> p.replace("?action=stream", "/stream.mjpg", ignoreCase = true)
                else -> ""
            }
            p to a
        }
        rawStream.contains("/webrtc", ignoreCase = true) && !rawStream.contains("/api/webrtc", ignoreCase = true) -> {
            val prefix = rawStream.substringBefore("/webrtc").trimEnd('/')
            if (rawSnap.contains("action=snapshot", ignoreCase = true)) {
                "$prefix/?action=stream" to "$prefix/stream.mjpg"
            } else {
                "$prefix/stream.mjpg" to "$prefix/?action=stream"
            }
        }
        rawStream.contains("/api/webrtc", ignoreCase = true) -> {
            rawStream.replace("/api/webrtc", "/api/stream.mjpeg", ignoreCase = true) to ""
        }
        base.isNotBlank() -> {
            "$base/webcam/stream.mjpg" to "$base/webcam/?action=stream"
        }
        else -> "" to ""
    }

    val pOut = withDesktopMjpegFps(primaryBase, mjpegFps)
    val aOut = withDesktopMjpegFps(altBase, mjpegFps).let { if (it == pOut) "" else it }
    return pOut to aOut
}

fun deriveDesktopSnapshotUrls(cam: WebcamInfo?, camBase: String): Pair<String, String> {
    val rawStream = cam?.streamUrl?.trim().orEmpty()
    val rawSnap = cam?.snapshotUrl?.trim().orEmpty()
    val base = camBase.trim().trimEnd('/')

    val primary = rawSnap.ifBlank {
        when {
            rawStream.contains("action=stream", ignoreCase = true) ->
                rawStream.replace("action=stream", "action=snapshot", ignoreCase = true)
            rawStream.contains("/stream.mjpg", ignoreCase = true) ->
                rawStream.substringBefore("?").replace("/stream.mjpg", "/snapshot.jpg", ignoreCase = true)
            rawStream.contains("/webrtc", ignoreCase = true) && !rawStream.contains("/api/webrtc", ignoreCase = true) ->
                rawStream.substringBefore("/webrtc").trimEnd('/') + "/snapshot.jpg"
            rawStream.contains("/api/webrtc", ignoreCase = true) ->
                rawStream.replace("/api/webrtc", "/api/frame.jpeg", ignoreCase = true)
            base.isNotBlank() -> "$base/webcam/snapshot.jpg"
            else -> ""
        }
    }
    if (primary.isBlank()) return "" to ""
    val alt = when {
        primary.contains("/?action=snapshot", ignoreCase = true) ->
            primary.replace("/?action=snapshot", "/snapshot.jpg", ignoreCase = true)
        primary.contains("?action=snapshot", ignoreCase = true) ->
            primary.replace("?action=snapshot", "/snapshot.jpg", ignoreCase = true)
        primary.contains("/snapshot.jpg", ignoreCase = true) ->
            primary.replace("/snapshot.jpg", "/?action=snapshot", ignoreCase = true)
        else -> ""
    }.let { if (it == primary) "" else it }
    return primary to alt
}

fun deriveDesktopV4l2ControlUrl(cam: WebcamInfo?, camBase: String): String {
    if (cam?.isRemoteScreen == true) return ""
    val candidates = listOf(cam?.streamUrl.orEmpty(), cam?.snapshotUrl.orEmpty())
    for (raw in candidates) {
        val u = raw.trim()
        if (!u.startsWith("http://", ignoreCase = true) && !u.startsWith("https://", ignoreCase = true)) continue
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
            if (path.endsWith(sfx, ignoreCase = true)) {
                path = path.dropLast(sfx.length)
                break
            }
        }
        val cleanPrefix = "$scheme://$auth${path.trimEnd('/')}"
        return if (path.isBlank()) "$cleanPrefix/webcam/control" else "$cleanPrefix/control"
    }
    val base = camBase.trim().trimEnd('/')
    return if (base.isNotBlank()) "$base/webcam/control" else ""
}

private val desktopCamControlClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()
}

private fun executeDesktopV4l2Rpc(
    controlUrl: String,
    remoteToken: String,
    method: String,
    params: JSONObject? = null
): Result<JSONObject> {
    if (controlUrl.isBlank()) return Result.failure(IllegalArgumentException("Missing camera URL"))
    val payload = JSONObject().apply {
        put("jsonrpc", "2.0")
        put("id", 1)
        put("method", method)
        if (params != null) put("params", params)
    }
    val reqBuilder = Request.Builder()
        .url(controlUrl)
        .post(payload.toString().toRequestBody("application/json".toMediaType()))
    if (controlUrl.startsWith("https://", ignoreCase = true)) {
        val auth = formatDesktopWebAuthHeader(remoteToken)
        if (auth.isNotBlank()) reqBuilder.header("Authorization", auth)
    }
    return try {
        desktopCamControlClient.newCall(reqBuilder.build()).execute().use { res ->
            val bodyStr = res.body.string()
            if (!res.isSuccessful) return Result.failure(IOException("HTTP ${res.code}"))
            val trimmed = bodyStr.trim()
            if (!trimmed.startsWith("{")) return Result.failure(IOException("Invalid response"))
            val json = JSONObject(trimmed)
            val errObj = json.optJSONObject("error")
            if (errObj != null) return Result.failure(IOException(errObj.optString("message", "JSON-RPC error")))
            Result.success(json.optJSONObject("result") ?: JSONObject())
        }
    } catch (t: Throwable) {
        Result.failure(t)
    }
}

private suspend fun fetchDesktopV4l2Controls(controlUrl: String, remoteToken: String): Result<DesktopV4l2ControlsSnapshot> =
    withContext(Dispatchers.IO) {
        val listRes = executeDesktopV4l2Rpc(controlUrl, remoteToken, "list")
        if (listRes.isFailure) return@withContext Result.failure(listRes.exceptionOrNull()!!)
        val arr = listRes.getOrThrow().optJSONArray("controls")
        val items = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name", "").trim()
                    if (name.isBlank()) continue
                    val type = o.optString("type", "int").trim().lowercase()
                    val intVal = when (val rawVal = o.opt("value")) {
                        is Boolean -> if (rawVal) 1 else 0
                        is Number -> rawVal.toInt()
                        null -> 0
                        else -> o.optInt("value", 0)
                    }
                    val intDef = when (val rawDef = o.opt("default")) {
                        is Boolean -> if (rawDef) 1 else 0
                        is Number -> rawDef.toInt()
                        null -> 0
                        else -> o.optInt("default", 0)
                    }
                    val menuArr = o.optJSONArray("menu")
                    val menuItems = buildList {
                        if (menuArr != null) {
                            for (m in 0 until menuArr.length()) {
                                val mo = menuArr.optJSONObject(m) ?: continue
                                add(
                                    DesktopCamControlMenuOption(
                                        value = mo.optInt("value", 0),
                                        label = mo.optString("label", mo.optInt("value", 0).toString())
                                    )
                                )
                            }
                        }
                    }
                    add(
                        DesktopV4l2ControlItem(
                            name = name,
                            type = type,
                            min = o.optInt("min", 0),
                            max = o.optInt("max", 0),
                            step = o.optInt("step", 1).coerceAtLeast(1),
                            defaultValue = intDef,
                            value = intVal,
                            readonly = o.optBoolean("readonly", false),
                            inactive = o.optBoolean("inactive", false),
                            menu = menuItems
                        )
                    )
                }
            }
        }
        val driverInfo = executeDesktopV4l2Rpc(controlUrl, remoteToken, "info")
            .getOrNull()
            ?.optString("info", "")
            ?.trim()
            .orEmpty()
        Result.success(DesktopV4l2ControlsSnapshot(driverInfo = driverInfo, controls = items))
    }

private suspend fun setDesktopV4l2Control(
    controlUrl: String,
    remoteToken: String,
    name: String,
    value: Any
): Result<Unit> = withContext(Dispatchers.IO) {
    executeDesktopV4l2Rpc(
        controlUrl = controlUrl,
        remoteToken = remoteToken,
        method = "set",
        params = JSONObject().put("name", name).put("value", value)
    ).map { }
}

private suspend fun resetDesktopV4l2Controls(controlUrl: String, remoteToken: String): Result<Unit> =
    withContext(Dispatchers.IO) {
        executeDesktopV4l2Rpc(controlUrl, remoteToken, "reset").map { }
    }

class DesktopCameraState {
    var selectedIndex by mutableStateOf<Int?>(null)
    var isRunning by mutableStateOf(true)
    var selectedMode by mutableStateOf<DesktopCamMode?>(null)
}

private fun Modifier.desktopCameraTransform(
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    rotation: Int
): Modifier = if (!flipHorizontal && !flipVertical && (rotation % 360 == 0)) {
    this
} else {
    this.graphicsLayer {
        scaleX = if (flipHorizontal) -1f else 1f
        scaleY = if (flipVertical) -1f else 1f
        rotationZ = rotation.toFloat()
    }
}

private fun isDesktopLanOrProfileHost(host: String?, profileHost: String?): Boolean {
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

internal fun resolveRemoteScreenUrl(cam: WebcamInfo?, profile: PrinterProfile?): String {
    val rawUrl = cam?.streamUrl?.trim().orEmpty()
    val lower = rawUrl.lowercase()
    val isAlreadyWebPage = (rawUrl.startsWith("http", true) || rawUrl.startsWith("/")) &&
        !lower.contains("webrtc") &&
        !lower.contains("action=stream") &&
        !lower.contains("action=snapshot") &&
        (rawUrl.startsWith("/") || lower.contains("/screen") || lower.contains("/gui") || lower.contains("/multiace") || cam?.service?.contains("web", true) == true || cam?.service?.contains("iframe", true) == true)

    if (profile?.useRemote == true && profile.remoteUrl.isNotBlank()) {
        val trimmedRemote = profile.remoteUrl.trim().trimEnd('/')
        val remoteBase = if (trimmedRemote.startsWith("http://", true) || trimmedRemote.startsWith("https://", true)) {
            trimmedRemote
        } else {
            "https://$trimmedRemote"
        }
        if (rawUrl.startsWith("/")) return "$remoteBase$rawUrl"
        if (isAlreadyWebPage) {
            val uri = runCatching { URI(rawUrl) }.getOrNull()
            if (uri != null && !isDesktopLanOrProfileHost(uri.host, profile.host)) {
                return rawUrl
            }
            val path = uri?.rawPath?.takeIf { it.isNotBlank() } ?: "/screen/"
            val query = uri?.rawQuery?.let { "?$it" }.orEmpty()
            return "$remoteBase$path$query"
        }
        return resolveExtendedFwUrl(profile, "screen")
    }

    if (isAlreadyWebPage && rawUrl.startsWith("http", true)) return rawUrl
    val fwScreenUrl = resolveExtendedFwUrl(profile, "screen")
    if (rawUrl.startsWith("/") && fwScreenUrl.isNotBlank()) {
        val origin = runCatching {
            val u = URI(fwScreenUrl)
            val authority = u.rawAuthority?.takeIf { it.isNotBlank() } ?: u.host.orEmpty()
            if (u.scheme != null && authority.isNotBlank()) "${u.scheme}://$authority" else ""
        }.getOrDefault("")
        if (origin.isNotBlank()) return "$origin$rawUrl"
    }
    if (fwScreenUrl.isNotBlank()) return fwScreenUrl
    return rawUrl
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

@Composable
private fun DesktopJavaFxMediaView(
    url: String,
    remoteToken: String,
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    rotation: Int,
    onStatus: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val authHeader = remember(remoteToken) { formatDesktopWebAuthHeader(remoteToken) }
    val targetOrigin = remember(url) {
        runCatching {
            val u = URI(url)
            "${u.scheme}://${u.rawAuthority}"
        }.getOrDefault("")
    }
    val proxy = remember(targetOrigin, authHeader) {
        if (targetOrigin.startsWith("http", true) && authHeader.isNotBlank()) {
            runCatching { DesktopWebAuthProxy(url, authHeader) }.getOrNull()
        } else {
            null
        }
    }
    DisposableEffect(proxy) {
        onDispose { proxy?.close() }
    }
    val effectiveUrl = remember(url, proxy) { proxy?.rewriteTargetUrl(url) ?: url }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(effectiveUrl) {
        onStatus("Media: připojuji...")
        onDispose {
            val mp = mediaPlayerRef
            mediaPlayerRef = null
            if (mp != null) {
                runCatching {
                    Platform.runLater {
                        runCatching { mp.stop() }
                        runCatching { mp.dispose() }
                    }
                }
            }
        }
    }

    SwingPanel(
        background = Color.Black,
        modifier = modifier.desktopCameraTransform(flipHorizontal, flipVertical, rotation),
        factory = {
            runCatching { Platform.setImplicitExit(false) }
            val jfxPanel = JFXPanel()
            Platform.runLater {
                try {
                    val media = Media(effectiveUrl)
                    val player = MediaPlayer(media).apply {
                        isMute = true
                        cycleCount = MediaPlayer.INDEFINITE
                        isAutoPlay = true
                    }
                    player.setOnPlaying { onStatus("Video OK") }
                    player.setOnReady { onStatus("Video OK") }
                    player.setOnError {
                        val msg = player.error?.message ?: "MediaPlayer error"
                        onError(msg)
                    }
                    media.setOnError {
                        val msg = media.error?.message ?: "Media error"
                        onError(msg)
                    }
                    mediaPlayerRef = player

                    val mv = MediaView(player).apply {
                        isPreserveRatio = true
                    }
                    val root = StackPane(mv).apply {
                        style = "-fx-background-color: black;"
                    }
                    mv.fitWidthProperty().bind(root.widthProperty())
                    mv.fitHeightProperty().bind(root.heightProperty())
                    jfxPanel.scene = Scene(root)
                } catch (e: Exception) {
                    onError(e.message ?: "JavaFX Media error")
                }
            }
            jfxPanel
        },
        update = { jfxPanel ->
            Platform.runLater {
                val cur = mediaPlayerRef
                val curSrc = cur?.media?.source
                if (effectiveUrl.isNotBlank() && curSrc != effectiveUrl) {
                    runCatching { cur?.stop() }
                    runCatching { cur?.dispose() }
                    try {
                        val media = Media(effectiveUrl)
                        val player = MediaPlayer(media).apply {
                            isMute = true
                            cycleCount = MediaPlayer.INDEFINITE
                            isAutoPlay = true
                        }
                        player.setOnPlaying { onStatus("Video OK") }
                        player.setOnError { onError(player.error?.message ?: "MediaPlayer error") }
                        media.setOnError { onError(media.error?.message ?: "Media error") }
                        mediaPlayerRef = player
                        val root = jfxPanel.scene?.root as? StackPane
                        val mv = root?.children?.firstOrNull() as? MediaView
                        mv?.mediaPlayer = player
                    } catch (e: Exception) {
                        onError(e.message ?: "JavaFX Media error")
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopCameraPanel(
    webcams: List<WebcamInfo>,
    activeProfile: PrinterProfile?,
    moonraker: MoonrakerClient,
    snapshotIntervalMs: Long = 600L,
    mjpegFps: Int = 0,
    cfCamMode: String = "mjpeg",
    onUpdateCamPrefs: (mjpegFps: Int, cfCamMode: String, snapshotIntervalMs: Long) -> Unit = { _, _, _ -> },
    cameraState: DesktopCameraState = remember { DesktopCameraState() },
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val printerState by moonraker.state.collectAsState()
    val isSnapmakerCloud = activeProfile?.isSnapmakerCloud == true
    val effectiveCams = remember(isSnapmakerCloud, webcams, activeProfile?.fallbackCamUrl, activeProfile?.fallbackCamMode) {
        if (isSnapmakerCloud) {
            emptyList()
        } else if (webcams.isNotEmpty()) {
            webcams
        } else if (!activeProfile?.fallbackCamUrl.isNullOrBlank()) {
            val url = activeProfile.fallbackCamUrl.trim()
            val svc = when (activeProfile.fallbackCamMode) {
                WebRtcMode.WHEP, WebRtcMode.GO2RTC_WS -> "webrtc-go2rtc"
                WebRtcMode.JANUS -> "webrtc-janus"
                WebRtcMode.UV4L -> "webrtc-uv4l"
                WebRtcMode.CAMERA_STREAMER -> "webrtc-camerastreamer"
            }
            listOf(
                WebcamInfo(
                    name = "Camera",
                    streamUrl = url,
                    service = svc,
                    snapshotUrl = ""
                )
            )
        } else {
            emptyList()
        }
    }

    var autoFallbackMode by remember(activeProfile?.id, cameraState.selectedIndex, activeProfile?.useRemote) {
        mutableStateOf<DesktopCamMode?>(null)
    }
    var useFfmpegFallbackForMedia by remember(activeProfile?.id, cameraState.selectedIndex, cameraState.selectedMode) {
        mutableStateOf(false)
    }
    var showCamSettings by remember { mutableStateOf(false) }

    LaunchedEffect(activeProfile?.id) {
        cameraState.selectedIndex = null
        cameraState.selectedMode = null
        autoFallbackMode = null
        useFfmpegFallbackForMedia = false
    }
    LaunchedEffect(activeProfile?.useRemote, cfCamMode) {
        if (activeProfile?.useRemote == true) {
            cameraState.selectedMode = null
            autoFallbackMode = null
        }
    }
    DisposableEffect(isSnapmakerCloud, activeProfile?.id) {
        onDispose {
            if (isSnapmakerCloud) {
                moonraker.stopSnapmakerCameraMonitor()
            }
        }
    }

    val defaultIndex = remember(effectiveCams) {
        val realCamIdx = effectiveCams.indexOfFirst { !it.isRemoteScreen }
        if (realCamIdx >= 0) realCamIdx else 0
    }
    val safeIndex = (cameraState.selectedIndex ?: defaultIndex)
        .coerceIn(0, (effectiveCams.size - 1).coerceAtLeast(0))
    val currentCam = effectiveCams.getOrNull(safeIndex)

    LaunchedEffect(currentCam?.streamUrl, currentCam?.snapshotUrl, currentCam?.service) {
        autoFallbackMode = null
        useFfmpegFallbackForMedia = false
    }

    val remoteScreenUrl = remember(currentCam, activeProfile?.id, activeProfile?.useRemote, activeProfile?.host, activeProfile?.remoteUrl) {
        if (currentCam?.isRemoteScreen == true) resolveRemoteScreenUrl(currentCam, activeProfile) else ""
    }

    val camBase = remember(activeProfile?.id, activeProfile?.useRemote, activeProfile?.host, activeProfile?.port, activeProfile?.remoteUrl) {
        if (activeProfile == null) "" else if (activeProfile.useRemote && activeProfile.remoteUrl.isNotBlank()) {
            activeProfile.effectiveEndpoint().trimEnd('/')
        } else {
            val cleanHost = activeProfile.host.removePrefix("http://").removePrefix("https://").trim().trimEnd('/').substringBefore(":")
            val portNum = activeProfile.port.trim().toIntOrNull()
            if (cleanHost.isBlank()) ""
            else if (portNum != null && portNum !in 7125..7135 && portNum != 80) "http://$cleanHost:$portNum"
            else "http://$cleanHost"
        }
    }

    val (snapshotUrl, altSnapshotUrl) = remember(currentCam, camBase) {
        deriveDesktopSnapshotUrls(currentCam, camBase)
    }

    val (mjpegUrl, altMjpegUrl) = remember(currentCam, camBase, mjpegFps) {
        deriveDesktopMjpegUrls(currentCam, camBase, mjpegFps)
    }

    val controlUrl = remember(currentCam, camBase) {
        deriveDesktopV4l2ControlUrl(currentCam, camBase)
    }

    val defaultMode = remember(currentCam, activeProfile?.useRemote, cfCamMode, mjpegUrl) {
        when {
            currentCam?.isRemoteScreen == true -> DesktopCamMode.REMOTE_SCREEN
            activeProfile?.useRemote == true -> {
                val wantsSnapshot = cfCamMode.equals("snapshot", ignoreCase = true)
                val proto = currentCam?.detectedProtocol
                if (!wantsSnapshot &&
                    mjpegUrl.isNotBlank() &&
                    proto != WebcamProtocol.HLS &&
                    proto != WebcamProtocol.RTSP &&
                    proto != WebcamProtocol.VIDEO_STREAM
                ) {
                    DesktopCamMode.MJPEG
                } else {
                    DesktopCamMode.SNAPSHOT
                }
            }
            currentCam?.detectedProtocol == WebcamProtocol.HLS -> DesktopCamMode.HLS
            currentCam?.detectedProtocol == WebcamProtocol.RTSP -> DesktopCamMode.RTSP
            currentCam?.detectedProtocol == WebcamProtocol.VIDEO_STREAM -> DesktopCamMode.VIDEO
            currentCam?.isWebRtc == true -> DesktopCamMode.WEBRTC
            currentCam?.detectedProtocol == WebcamProtocol.SNAPSHOT ||
                currentCam?.detectedProtocol == WebcamProtocol.ADAPTIVE_MJPEG -> DesktopCamMode.SNAPSHOT
            else -> DesktopCamMode.MJPEG
        }
    }
    val activeMode = remember(cameraState.selectedMode, autoFallbackMode, defaultMode, currentCam) {
        val chosen = cameraState.selectedMode ?: autoFallbackMode ?: defaultMode
        when {
            chosen == DesktopCamMode.WEBRTC && currentCam?.isWebRtc != true -> defaultMode
            chosen == DesktopCamMode.REMOTE_SCREEN && currentCam?.isRemoteScreen != true -> defaultMode
            chosen == DesktopCamMode.HLS && currentCam?.detectedProtocol != WebcamProtocol.HLS -> defaultMode
            chosen == DesktopCamMode.RTSP && currentCam?.detectedProtocol != WebcamProtocol.RTSP -> defaultMode
            chosen == DesktopCamMode.VIDEO && currentCam?.detectedProtocol != WebcamProtocol.VIDEO_STREAM -> defaultMode
            else -> chosen
        }
    }

    val effectiveSnapIntervalMs = remember(currentCam, snapshotIntervalMs, activeProfile?.useRemote) {
        if (activeProfile?.useRemote != true && currentCam?.detectedProtocol == WebcamProtocol.ADAPTIVE_MJPEG) {
            (1000L / currentCam.targetFps.coerceIn(1, 30)).coerceIn(150L, 1000L)
        } else {
            snapshotIntervalMs
        }
    }

    val flipH = currentCam?.flipHorizontal == true
    val flipV = currentCam?.flipVertical == true
    val rot = currentCam?.rotation ?: 0

    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var showFullscreen by remember { mutableStateOf(false) }
    var webReloadTrigger by remember { mutableIntStateOf(0) }

    val camClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    val triggerAutoFallback: (String) -> Unit = { _ ->
        if (cameraState.selectedMode == null) {
            when {
                activeMode != DesktopCamMode.MJPEG && activeMode != DesktopCamMode.SNAPSHOT &&
                    currentCam?.detectedProtocol != WebcamProtocol.RTSP &&
                    currentCam?.detectedProtocol != WebcamProtocol.HLS &&
                    mjpegUrl.isNotBlank() && mjpegUrl != currentCam?.streamUrl -> {
                    autoFallbackMode = DesktopCamMode.MJPEG
                }
                activeMode != DesktopCamMode.SNAPSHOT && snapshotUrl.isNotBlank() -> {
                    autoFallbackMode = DesktopCamMode.SNAPSHOT
                }
            }
        }
    }

    LaunchedEffect(
        isSnapmakerCloud,
        printerState.connected,
        cameraState.isRunning,
        currentCam,
        activeMode,
        mjpegUrl,
        altMjpegUrl,
        snapshotUrl,
        altSnapshotUrl,
        useFfmpegFallbackForMedia,
        activeProfile?.id,
        activeProfile?.useRemote,
        activeProfile?.remoteToken,
        effectiveSnapIntervalMs
    ) {
        frame = null
        if (isSnapmakerCloud) {
            if (!cameraState.isRunning) {
                statusMsg = s.cameraInactive
                return@LaunchedEffect
            }
            if (!printerState.connected) {
                statusMsg = printerState.statusText.ifBlank { s.offline }
                return@LaunchedEffect
            }
            while (isActive) {
                statusMsg = s.snapshotLoading
                moonraker.fetchSnapmakerCloudSnapshotBytes()
                    .onSuccess { bytes ->
                        val bmp = runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
                        if (bmp != null) {
                            frame = bmp
                            statusMsg = s.snapshotOk
                        } else {
                            statusMsg = s.invalidJpeg
                        }
                    }
                    .onFailure { err ->
                        statusMsg = "${s.snapshotError}: ${err.message ?: ""}"
                    }
                delay(snapshotIntervalMs.coerceIn(250L, 10000L).milliseconds)
            }
            return@LaunchedEffect
        }
        if (!cameraState.isRunning || currentCam == null) {
            statusMsg = null
            return@LaunchedEffect
        }

        val token = if (activeProfile?.useRemote == true) activeProfile.remoteToken.trim() else ""
        fun formatAuth(): String {
            if (token.isBlank()) return ""
            return if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) token else "Bearer $token"
        }
        fun buildReq(url: String): Request {
            val b = Request.Builder().url(url).get()
            val auth = formatAuth()
            if (url.startsWith("https://", true) && auth.isNotBlank()) {
                b.header("Authorization", auth)
            }
            return b.build()
        }

        when (activeMode) {
            DesktopCamMode.WEBRTC -> {
                if (currentCam.streamUrl.isBlank()) {
                    statusMsg = s.snapshotError
                    return@LaunchedEffect
                }
                val client = DesktopWebRtcClient(
                    onFrame = { bmp -> frame = bmp },
                    onStatus = { msg -> statusMsg = msg },
                    onFatalError = triggerAutoFallback
                )
                client.start(currentCam.streamUrl, currentCam.webrtcMode, token)
                try {
                    awaitCancellation()
                } finally {
                    client.release()
                }
            }

            DesktopCamMode.RTSP, DesktopCamMode.HLS, DesktopCamMode.VIDEO -> {
                val shouldRunFfmpeg = activeMode == DesktopCamMode.RTSP || useFfmpegFallbackForMedia
                if (!shouldRunFfmpeg) {
                    statusMsg = if (activeMode == DesktopCamMode.HLS) "HLS..." else "Video..."
                    return@LaunchedEffect
                }
                val ffmpegBin = cachedFfmpegPath
                if (ffmpegBin == null) {
                    statusMsg = "${activeMode.name}: vyžaduje ffmpeg v PATH"
                    triggerAutoFallback("no-ffmpeg")
                    return@LaunchedEffect
                }
                val streamUrl = currentCam.streamUrl
                if (streamUrl.isBlank()) {
                    statusMsg = s.snapshotError
                    return@LaunchedEffect
                }
                withContext(Dispatchers.IO) {
                    while (isActive) {
                        var proc: Process? = null
                        try {
                            statusMsg = "${activeMode.name} (ffmpeg)..."
                            val args = mutableListOf(ffmpegBin, "-nostdin", "-loglevel", "error")
                            if (activeMode == DesktopCamMode.RTSP) {
                                args.addAll(listOf("-rtsp_transport", "tcp"))
                            }
                            val auth = formatAuth()
                            if (streamUrl.startsWith("https://", true) && auth.isNotBlank()) {
                                args.addAll(listOf("-headers", "Authorization: $auth\r\n"))
                            }
                            args.addAll(listOf("-i", streamUrl, "-an", "-f", "image2pipe", "-vcodec", "mjpeg", "-q:v", "5", "-r", "15", "pipe:1"))
                            proc = ProcessBuilder(args).start()
                            val input = proc.inputStream
                            val buf = ByteArray(8192)
                            val jpegOut = ByteArrayOutputStream(65536)
                            var inJpeg = false
                            var prevByte = 0
                            var gotFrames = false
                            while (isActive) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                for (i in 0 until read) {
                                    val b = buf[i].toInt() and 0xFF
                                    if (!inJpeg) {
                                        if (prevByte == 0xFF && b == 0xD8) {
                                            jpegOut.reset()
                                            jpegOut.write(0xFF)
                                            jpegOut.write(0xD8)
                                            inJpeg = true
                                        }
                                    } else {
                                        jpegOut.write(b)
                                        if (prevByte == 0xFF && b == 0xD9) {
                                            val bytes = jpegOut.toByteArray()
                                            val bmp = runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
                                            if (bmp != null) {
                                                gotFrames = true
                                                frame = bmp
                                                statusMsg = "${activeMode.name} OK"
                                            }
                                            inJpeg = false
                                        }
                                    }
                                    prevByte = b
                                }
                            }
                            if (!gotFrames) {
                                statusMsg = "${activeMode.name} stream bez dat"
                                triggerAutoFallback("ffmpeg-empty")
                            }
                        } catch (e: Exception) {
                            statusMsg = "${activeMode.name}: ${e.message ?: "error"}"
                            triggerAutoFallback(e.message ?: "ffmpeg-error")
                        } finally {
                            runCatching { proc?.destroyForcibly() }
                        }
                        delay(2.seconds)
                    }
                }
            }

            DesktopCamMode.SNAPSHOT -> {
                if (snapshotUrl.isBlank()) {
                    statusMsg = s.snapshotError
                    return@LaunchedEffect
                }
                withContext(Dispatchers.IO) {
                    var useAltSnap = false
                    while (isActive) {
                        try {
                            val activeSnap = if (useAltSnap && altSnapshotUrl.isNotBlank()) altSnapshotUrl else snapshotUrl
                            val sep = if (activeSnap.contains("?")) "&" else "?"
                            val timedUrl = "$activeSnap${sep}_t=${System.currentTimeMillis()}"
                            camClient.newCall(buildReq(timedUrl)).execute().use { res ->
                                if (res.isSuccessful) {
                                    val bytes = res.body.bytes()
                                    val bmp = runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
                                    if (bmp != null) {
                                        frame = bmp
                                        statusMsg = s.snapshotOk
                                    } else {
                                        statusMsg = s.invalidJpeg
                                    }
                                } else if ((res.code == 404 || res.code == 502) && !useAltSnap && altSnapshotUrl.isNotBlank()) {
                                    useAltSnap = true
                                } else {
                                    statusMsg = "HTTP ${res.code}"
                                }
                            }
                        } catch (e: Exception) {
                            statusMsg = "${s.snapshotError}: ${e.message ?: ""}"
                        }
                        delay(effectiveSnapIntervalMs.coerceIn(150L, 10000L).milliseconds)
                    }
                }
            }

            DesktopCamMode.MJPEG -> {
                if (mjpegUrl.isBlank()) {
                    statusMsg = s.snapshotError
                    return@LaunchedEffect
                }
                withContext(Dispatchers.IO) {
                    var errCount = 0
                    var useAltMjpeg = false
                    while (isActive) {
                        val activeUrl = if (useAltMjpeg && altMjpegUrl.isNotBlank()) altMjpegUrl else mjpegUrl
                        try {
                            statusMsg = "MJPEG..."
                            val call = camClient.newCall(buildReq(activeUrl))
                            call.execute().use { res ->
                                if (!res.isSuccessful) {
                                    if ((res.code == 404 || res.code == 502) && !useAltMjpeg && altMjpegUrl.isNotBlank()) {
                                        useAltMjpeg = true
                                        return@use
                                    }
                                    statusMsg = "MJPEG HTTP ${res.code}"
                                    errCount++
                                    if (errCount >= 2) triggerAutoFallback("http-${res.code}")
                                    delay(3.seconds)
                                    return@use
                                }
                                val input = res.body.byteStream()
                                val buf = ByteArray(8192)
                                val jpegOut = ByteArrayOutputStream(65536)
                                var inJpeg = false
                                var prevByte = 0

                                while (isActive) {
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    for (i in 0 until read) {
                                        val b = buf[i].toInt() and 0xFF
                                        if (!inJpeg) {
                                            if (prevByte == 0xFF && b == 0xD8) {
                                                jpegOut.reset()
                                                jpegOut.write(0xFF)
                                                jpegOut.write(0xD8)
                                                inJpeg = true
                                            }
                                        } else {
                                            jpegOut.write(b)
                                            if (prevByte == 0xFF && b == 0xD9) {
                                                val bytes = jpegOut.toByteArray()
                                                val bmp = runCatching {
                                                    SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
                                                }.getOrNull()
                                                if (bmp != null) {
                                                    errCount = 0
                                                    frame = bmp
                                                    statusMsg = if (mjpegFps > 0) "MJPEG (${mjpegFps} fps) OK" else "MJPEG OK"
                                                }
                                                inJpeg = false
                                            }
                                        }
                                        prevByte = b
                                    }
                                }
                            }
                            if (isActive) {
                                delay(3.seconds)
                            }
                        } catch (e: Exception) {
                            if (!useAltMjpeg && altMjpegUrl.isNotBlank()) {
                                useAltMjpeg = true
                                continue
                            }
                            statusMsg = e.message ?: "Stream error"
                            errCount++
                            if (errCount >= 2) triggerAutoFallback(e.message ?: "mjpeg-err")
                            delay(3.seconds)
                        }
                    }
                }
            }

            DesktopCamMode.REMOTE_SCREEN -> {
                statusMsg = if (remoteScreenUrl.isNotBlank()) "${s.remoteScreen} ($remoteScreenUrl)" else s.offline
            }
        }
    }

    val availableModes = remember(currentCam, mjpegUrl, snapshotUrl) {
        buildList {
            if (currentCam?.isRemoteScreen == true) {
                add(DesktopCamMode.REMOTE_SCREEN)
            } else {
                if (currentCam?.isWebRtc == true) add(DesktopCamMode.WEBRTC)
                if (currentCam?.detectedProtocol == WebcamProtocol.HLS && currentCam.streamUrl.isNotBlank()) add(DesktopCamMode.HLS)
                if (currentCam?.detectedProtocol == WebcamProtocol.RTSP && currentCam.streamUrl.isNotBlank()) add(DesktopCamMode.RTSP)
                if (currentCam?.detectedProtocol == WebcamProtocol.VIDEO_STREAM && currentCam.streamUrl.isNotBlank()) add(DesktopCamMode.VIDEO)
                if (mjpegUrl.isNotBlank()) add(DesktopCamMode.MJPEG)
                if (snapshotUrl.isNotBlank()) add(DesktopCamMode.SNAPSHOT)
            }
        }
    }

    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (activeMode == DesktopCamMode.REMOTE_SCREEN) {
                    if (cameraState.isRunning && !showFullscreen && remoteScreenUrl.isNotBlank()) {
                        DesktopWebViewPanel(
                            url = remoteScreenUrl,
                            remoteToken = if (activeProfile?.useRemote == true) activeProfile.remoteToken else "",
                            reloadTrigger = webReloadTrigger,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = if (showFullscreen) s.remoteScreen else s.cameraInactive,
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else if ((activeMode == DesktopCamMode.HLS || activeMode == DesktopCamMode.VIDEO) && !useFfmpegFallbackForMedia) {
                    if (cameraState.isRunning && !showFullscreen && currentCam?.streamUrl?.isNotBlank() == true) {
                        DesktopJavaFxMediaView(
                            url = currentCam.streamUrl,
                            remoteToken = if (activeProfile?.useRemote == true) activeProfile.remoteToken else "",
                            flipHorizontal = flipH,
                            flipVertical = flipV,
                            rotation = rot,
                            onStatus = { statusMsg = it },
                            onError = { err ->
                                if (cachedFfmpegPath != null) {
                                    useFfmpegFallbackForMedia = true
                                } else {
                                    statusMsg = err
                                    triggerAutoFallback(err)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = if (showFullscreen) activeMode.name else s.cameraInactive,
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    val bmp = frame
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = if (isSnapmakerCloud) "Snapmaker Cloud" else currentCam?.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .let { m -> if (isSnapmakerCloud) m else m.desktopCameraTransform(flipH, flipV, rot) }
                        )
                    } else if (isSnapmakerCloud) {
                        Text(
                            text = if (!cameraState.isRunning) s.cameraInactive
                            else if (!printerState.connected) printerState.statusText.ifBlank { s.offline }
                            else statusMsg ?: s.snapshotLoading,
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        Text(
                            text = if (cameraState.isRunning) (statusMsg ?: s.snapshotLoading) else s.cameraInactive,
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (isSnapmakerCloud) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Snapmaker Cloud",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = statusMsg ?: if (cameraState.isRunning) s.snapshotLoading else s.cameraInactive,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (cameraState.isRunning) {
                            OutlinedButton(
                                onClick = {
                                    cameraState.isRunning = false
                                    moonraker.stopSnapmakerCameraMonitor()
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text(s.stop) }
                        } else {
                            Button(
                                onClick = { cameraState.isRunning = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text(s.connectCamera) }
                        }
                        FilledTonalIconButton(
                            onClick = { showCamSettings = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = s.camSettingsTitle, modifier = Modifier.size(18.dp))
                        }
                        FilledTonalIconButton(
                            onClick = { showFullscreen = true },
                            enabled = printerState.connected,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    val titleSuffix = if (currentCam?.isRemoteScreen == true) " (${s.remoteScreen})" else ""
                    Text(
                        text = "${currentCam?.name ?: "Kamera"}$titleSuffix",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusMsg ?: if (cameraState.isRunning) s.snapshotLoading else s.cameraInactive,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (activeMode == DesktopCamMode.REMOTE_SCREEN && cameraState.isRunning) {
                        IconButton(
                            onClick = { webReloadTrigger++ },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = s.refresh, modifier = Modifier.size(18.dp))
                        }
                    }

                    if (cameraState.isRunning) {
                        OutlinedButton(
                            onClick = { cameraState.isRunning = false },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) { Text(s.stop) }
                    } else {
                        Button(
                            onClick = { cameraState.isRunning = true },
                            enabled = currentCam != null,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) { Text(s.connectCamera) }
                    }

                    FilledTonalIconButton(
                        onClick = { showCamSettings = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = s.camSettingsTitle, modifier = Modifier.size(18.dp))
                    }

                    FilledTonalIconButton(
                        onClick = { showFullscreen = true },
                        enabled = currentCam != null,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen", modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (effectiveCams.size > 1 || availableModes.size > 1) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (effectiveCams.size > 1) {
                        effectiveCams.forEachIndexed { idx, cam ->
                            val isMultiAceWeb = cam.streamUrl.contains("/multiace", true) || cam.name.contains("multiace", true)
                            val chipLabel = if (cam.isRemoteScreen && !isMultiAceWeb) "${cam.name} (GUI)" else cam.name
                            FilterChip(
                                selected = idx == safeIndex,
                                onClick = {
                                    cameraState.selectedIndex = idx
                                    cameraState.selectedMode = null
                                    autoFallbackMode = null
                                },
                                label = { Text(chipLabel, maxLines = 1) }
                            )
                        }
                    }
                    availableModes.forEach { m ->
                        val mLabel = when (m) {
                            DesktopCamMode.REMOTE_SCREEN -> s.remoteScreen
                            DesktopCamMode.WEBRTC -> "WebRTC"
                            DesktopCamMode.HLS -> "HLS"
                            DesktopCamMode.RTSP -> "RTSP"
                            DesktopCamMode.VIDEO -> "Video"
                            DesktopCamMode.MJPEG -> "MJPEG"
                            DesktopCamMode.SNAPSHOT -> "Snapshot"
                        }
                        FilterChip(
                            selected = activeMode == m,
                            onClick = {
                                cameraState.selectedMode = m
                                autoFallbackMode = null
                                cameraState.isRunning = true
                            },
                            label = { Text(mLabel, maxLines = 1) }
                        )
                    }
                }
            }
            }
        }
    }

    if (showCamSettings) {
        DesktopCameraSettingsDialog(
            isSnapmakerCloud = isSnapmakerCloud,
            isRemoteScreen = currentCam?.isRemoteScreen == true,
            controlUrl = controlUrl,
            remoteToken = if (activeProfile?.useRemote == true) activeProfile.remoteToken else "",
            mjpegFps = mjpegFps,
            cfCamMode = cfCamMode,
            snapshotIntervalMs = snapshotIntervalMs,
            onUpdateCamPrefs = onUpdateCamPrefs,
            onDismiss = { showCamSettings = false }
        )
    }

    if (showFullscreen) {
        Dialog(onDismissRequest = { showFullscreen = false }) {
            Surface(
                modifier = Modifier.size(width = 1040.dp, height = 680.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color.Black
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF141414))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${if (isSnapmakerCloud) "Snapmaker Cloud" else currentCam?.name ?: "Kamera"} • ${statusMsg ?: ""}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!isSnapmakerCloud && activeMode == DesktopCamMode.REMOTE_SCREEN) {
                                IconButton(onClick = { webReloadTrigger++ }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Refresh, contentDescription = s.refresh, tint = Color.White)
                                }
                            }
                            FilledTonalIconButton(onClick = { showFullscreen = false }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Close, contentDescription = s.close)
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (!isSnapmakerCloud && activeMode == DesktopCamMode.REMOTE_SCREEN) {
                            DesktopWebViewPanel(
                                url = remoteScreenUrl,
                                remoteToken = if (activeProfile?.useRemote == true) activeProfile.remoteToken else "",
                                reloadTrigger = webReloadTrigger,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (!isSnapmakerCloud && (activeMode == DesktopCamMode.HLS || activeMode == DesktopCamMode.VIDEO) && !useFfmpegFallbackForMedia && currentCam?.streamUrl?.isNotBlank() == true) {
                            DesktopJavaFxMediaView(
                                url = currentCam.streamUrl,
                                remoteToken = if (activeProfile?.useRemote == true) activeProfile.remoteToken else "",
                                flipHorizontal = flipH,
                                flipVertical = flipV,
                                rotation = rot,
                                onStatus = { statusMsg = it },
                                onError = { err ->
                                    if (cachedFfmpegPath != null) {
                                        useFfmpegFallbackForMedia = true
                                    } else {
                                        statusMsg = err
                                        triggerAutoFallback(err)
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val bmp = frame
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = if (isSnapmakerCloud) "Snapmaker Cloud" else currentCam?.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .let { m -> if (isSnapmakerCloud) m else m.desktopCameraTransform(flipH, flipV, rot) }
                                )
                            } else {
                                Text(
                                    text = if (cameraState.isRunning) (statusMsg ?: s.snapshotLoading) else s.cameraInactive,
                                    color = Color.LightGray
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopCameraSettingsDialog(
    isSnapmakerCloud: Boolean,
    isRemoteScreen: Boolean,
    controlUrl: String,
    remoteToken: String,
    mjpegFps: Int,
    cfCamMode: String,
    snapshotIntervalMs: Long,
    onUpdateCamPrefs: (mjpegFps: Int, cfCamMode: String, snapshotIntervalMs: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val canQueryV4l2 = !isSnapmakerCloud && !isRemoteScreen && controlUrl.isNotBlank()

    var loading by remember(controlUrl) { mutableStateOf(canQueryV4l2) }
    var busyAction by remember { mutableStateOf(false) }
    var v4l2Error by remember(controlUrl) { mutableStateOf<String?>(null) }
    var driverInfo by remember(controlUrl) { mutableStateOf("") }
    var controls by remember(controlUrl) { mutableStateOf<List<DesktopV4l2ControlItem>>(emptyList()) }
    var sliderDrafts by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(canQueryV4l2, controlUrl, remoteToken, reloadNonce) {
        if (!canQueryV4l2) {
            loading = false
            controls = emptyList()
            driverInfo = ""
            v4l2Error = null
            return@LaunchedEffect
        }
        loading = true
        v4l2Error = null
        fetchDesktopV4l2Controls(controlUrl, remoteToken)
            .onSuccess { snap ->
                driverInfo = snap.driverInfo
                controls = snap.controls
                sliderDrafts = emptyMap()
            }
            .onFailure { err ->
                controls = emptyList()
                v4l2Error = err.message
            }
        loading = false
    }

    fun applyControlValue(item: DesktopV4l2ControlItem, rawValue: Any, displayInt: Int) {
        scope.launch {
            busyAction = true
            setDesktopV4l2Control(controlUrl, remoteToken, item.name, rawValue)
                .onSuccess {
                    controls = controls.map { if (it.name == item.name) it.copy(value = displayInt) else it }
                    v4l2Error = null
                }
                .onFailure { v4l2Error = it.message }
            busyAction = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.camSettingsTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .widthIn(min = 420.dp, max = 520.dp)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(s.camStreamSettingsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                if (isSnapmakerCloud) {
                    Text(
                        s.camSnapmakerModeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(s.mjpegFpsLabel, style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DesktopMjpegFpsPresets.forEach { fps ->
                            FilterChip(
                                selected = mjpegFps == fps,
                                onClick = { onUpdateCamPrefs(fps, cfCamMode, snapshotIntervalMs) },
                                label = { Text(if (fps == 0) s.mjpegFpsAuto else "$fps") }
                            )
                        }
                    }

                    Text(s.cfCamModeLabel, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = cfCamMode != "snapshot",
                            onClick = { onUpdateCamPrefs(mjpegFps, "mjpeg", snapshotIntervalMs) },
                            label = { Text(s.cfCamModeMjpeg, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = cfCamMode == "snapshot",
                            onClick = { onUpdateCamPrefs(mjpegFps, "snapshot", snapshotIntervalMs) },
                            label = { Text(s.cfCamModeSnapshot, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(s.snapshotIntervalLabel, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(500L to "0.5 s", 1000L to "1 s", 2000L to "2 s", 5000L to "5 s").forEach { (ms, lbl) ->
                        FilterChip(
                            selected = snapshotIntervalMs == ms,
                            onClick = { onUpdateCamPrefs(mjpegFps, cfCamMode, ms) },
                            label = { Text(lbl, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (!isSnapmakerCloud && !isRemoteScreen) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.camV4l2Title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (driverInfo.isNotBlank()) {
                                Text(
                                    "${s.camControlsDriver}: $driverInfo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(enabled = !loading && !busyAction, onClick = { reloadNonce++ }) {
                                Icon(Icons.Default.Refresh, contentDescription = s.refresh)
                            }
                            if (controls.isNotEmpty()) {
                                TextButton(
                                    enabled = !loading && !busyAction,
                                    onClick = {
                                        scope.launch {
                                            busyAction = true
                                            resetDesktopV4l2Controls(controlUrl, remoteToken)
                                                .onSuccess { reloadNonce++ }
                                                .onFailure { v4l2Error = it.message }
                                            busyAction = false
                                        }
                                    }
                                ) { Text(s.camControlsReset) }
                            }
                        }
                    }

                    if (loading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(s.camControlsLoading, style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (controls.isEmpty()) {
                        Text(
                            text = v4l2Error?.let { "${s.camControlsEmpty} ($it)" } ?: s.camControlsEmpty,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        v4l2Error?.let { err ->
                            Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        controls.forEach { ctrl ->
                            val enabled = !ctrl.readonly && !ctrl.inactive && !busyAction
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            ctrl.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (ctrl.value != ctrl.defaultValue) {
                                            Text(
                                                "${s.camControlsDefault}: ${ctrl.defaultValue}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    when (ctrl.type) {
                                        "bool" -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(if (ctrl.value != 0) "ON" else "OFF", style = MaterialTheme.typography.bodySmall)
                                                Switch(
                                                    checked = ctrl.value != 0,
                                                    enabled = enabled,
                                                    onCheckedChange = { checked ->
                                                        applyControlValue(ctrl, checked, if (checked) 1 else 0)
                                                    }
                                                )
                                            }
                                        }
                                        "menu" -> {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                ctrl.menu.forEach { opt ->
                                                    FilterChip(
                                                        selected = ctrl.value == opt.value,
                                                        enabled = enabled,
                                                        onClick = { applyControlValue(ctrl, opt.value, opt.value) },
                                                        label = { Text(opt.label) }
                                                    )
                                                }
                                            }
                                        }
                                        else -> {
                                            val draftVal = sliderDrafts[ctrl.name]
                                            val shownInt = draftVal?.roundToInt() ?: ctrl.value
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                FilledTonalIconButton(
                                                    enabled = enabled && ctrl.value > ctrl.min,
                                                    onClick = {
                                                        val next = (ctrl.value - ctrl.step).coerceIn(ctrl.min, ctrl.max)
                                                        applyControlValue(ctrl, next, next)
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Text("−", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                }
                                                if (ctrl.max > ctrl.min) {
                                                    Slider(
                                                        value = (draftVal ?: ctrl.value.toFloat()).coerceIn(ctrl.min.toFloat(), ctrl.max.toFloat()),
                                                        onValueChange = { v -> sliderDrafts = sliderDrafts + (ctrl.name to v) },
                                                        onValueChangeFinished = {
                                                            val raw = sliderDrafts[ctrl.name] ?: return@Slider
                                                            val snapped = (
                                                                ctrl.min + ((raw - ctrl.min) / ctrl.step).roundToInt() * ctrl.step
                                                                ).coerceIn(ctrl.min, ctrl.max)
                                                            sliderDrafts = sliderDrafts - ctrl.name
                                                            applyControlValue(ctrl, snapped, snapped)
                                                        },
                                                        valueRange = ctrl.min.toFloat()..ctrl.max.toFloat(),
                                                        enabled = enabled,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                } else {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                                FilledTonalIconButton(
                                                    enabled = enabled && ctrl.value < ctrl.max,
                                                    onClick = {
                                                        val next = (ctrl.value + ctrl.step).coerceIn(ctrl.min, ctrl.max)
                                                        applyControlValue(ctrl, next, next)
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Add, contentDescription = "+")
                                                }
                                                Text(
                                                    text = "$shownInt",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text(s.close) }
        }
    )
}
