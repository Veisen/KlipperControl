package cz.klipper.klippercontrol

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Refresh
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
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Image as SkiaImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

enum class DesktopCamMode { WEBRTC, HLS, RTSP, VIDEO, MJPEG, SNAPSHOT, REMOTE_SCREEN }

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
    snapshotIntervalMs: Long = 600L,
    cameraState: DesktopCameraState = remember { DesktopCameraState() },
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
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

    LaunchedEffect(activeProfile?.id) {
        cameraState.selectedIndex = null
        cameraState.selectedMode = null
        autoFallbackMode = null
        useFfmpegFallbackForMedia = false
    }
    LaunchedEffect(activeProfile?.useRemote) {
        cameraState.selectedMode = null
        autoFallbackMode = null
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

    val defaultMode = remember(currentCam, activeProfile?.useRemote) {
        when {
            currentCam?.isRemoteScreen == true -> DesktopCamMode.REMOTE_SCREEN
            activeProfile?.useRemote == true -> DesktopCamMode.SNAPSHOT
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

    val snapshotUrl = remember(currentCam, camBase) {
        if (currentCam == null) "" else currentCam.snapshotUrl.ifBlank {
            when {
                currentCam.streamUrl.contains("action=stream") ->
                    currentCam.streamUrl.replace("action=stream", "action=snapshot")
                currentCam.streamUrl.contains("/api/webrtc") ->
                    currentCam.streamUrl.replace("/api/webrtc", "/api/frame.jpeg")
                camBase.isNotBlank() -> "$camBase/webcam/?action=snapshot"
                else -> ""
            }
        }
    }

    val mjpegUrl = remember(currentCam, camBase) {
        if (currentCam == null) "" else when {
            currentCam.detectedProtocol == WebcamProtocol.MJPEG || currentCam.detectedProtocol == WebcamProtocol.ADAPTIVE_MJPEG ->
                currentCam.streamUrl.ifBlank { if (camBase.isNotBlank()) "$camBase/webcam/?action=stream" else "" }
            currentCam.streamUrl.contains("/webrtc") ->
                currentCam.streamUrl.substringBefore("/webrtc") + "/?action=stream"
            currentCam.streamUrl.contains("/api/webrtc") ->
                currentCam.streamUrl.replace("/api/webrtc", "/api/stream.mjpeg")
            camBase.isNotBlank() -> "$camBase/webcam/?action=stream"
            else -> ""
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
        cameraState.isRunning,
        currentCam,
        activeMode,
        useFfmpegFallbackForMedia,
        activeProfile?.id,
        activeProfile?.useRemote,
        activeProfile?.remoteToken,
        effectiveSnapIntervalMs
    ) {
        frame = null
        if (isSnapmakerCloud) {
            statusMsg = s.snapmakerNoCamHint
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
                    while (isActive) {
                        try {
                            val sep = if (snapshotUrl.contains("?")) "&" else "?"
                            val timedUrl = "$snapshotUrl${sep}_t=${System.currentTimeMillis()}"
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
                    while (isActive) {
                        try {
                            statusMsg = "MJPEG..."
                            val call = camClient.newCall(buildReq(mjpegUrl))
                            call.execute().use { res ->
                                if (!res.isSuccessful) {
                                    statusMsg = "MJPEG HTTP ${res.code}"
                                    errCount++
                                    if (errCount >= 2) triggerAutoFallback("http-${res.code}")
                                    delay(2.seconds)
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
                                                    statusMsg = "MJPEG OK"
                                                }
                                                inJpeg = false
                                            }
                                        }
                                        prevByte = b
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            statusMsg = e.message ?: "Stream error"
                            errCount++
                            if (errCount >= 2) triggerAutoFallback(e.message ?: "mjpeg-err")
                            delay(2.seconds)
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
                    if (isSnapmakerCloud) {
                        Text(
                            text = s.snapmakerNoCamHint,
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(16.dp)
                        )
                    } else if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = currentCam?.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .desktopCameraTransform(flipH, flipV, rot)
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

            if (!isSnapmakerCloud) {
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
                            text = "${currentCam?.name ?: "Kamera"} • ${statusMsg ?: ""}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (activeMode == DesktopCamMode.REMOTE_SCREEN) {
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
                        if (activeMode == DesktopCamMode.REMOTE_SCREEN) {
                            DesktopWebViewPanel(
                                url = remoteScreenUrl,
                                remoteToken = if (activeProfile?.useRemote == true) activeProfile.remoteToken else "",
                                reloadTrigger = webReloadTrigger,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if ((activeMode == DesktopCamMode.HLS || activeMode == DesktopCamMode.VIDEO) && !useFfmpegFallbackForMedia && currentCam?.streamUrl?.isNotBlank() == true) {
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
                                    contentDescription = currentCam?.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .desktopCameraTransform(flipH, flipV, rot)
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
