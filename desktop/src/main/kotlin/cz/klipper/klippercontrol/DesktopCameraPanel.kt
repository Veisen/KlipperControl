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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Image as SkiaImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

enum class DesktopCamMode { WEBRTC, MJPEG, SNAPSHOT, REMOTE_SCREEN }

class DesktopCameraState {
    var selectedIndex by mutableStateOf<Int?>(null)
    var isRunning by mutableStateOf(true)
    var selectedMode by mutableStateOf<DesktopCamMode?>(null)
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
        (rawUrl.startsWith("/") || lower.contains("/screen") || lower.contains("/gui") || cam?.service?.contains("web", true) == true || cam?.service?.contains("iframe", true) == true)

    if (profile?.useRemote == true && profile.remoteUrl.isNotBlank()) {
        val trimmedRemote = profile.remoteUrl.trim().trimEnd('/')
        val remoteBase = if (trimmedRemote.startsWith("http://", true) || trimmedRemote.startsWith("https://", true)) {
            trimmedRemote
        } else {
            "https://$trimmedRemote"
        }
        if (rawUrl.startsWith("/")) return "$remoteBase$rawUrl"
        if (isAlreadyWebPage) {
            val uri = runCatching { java.net.URI(rawUrl) }.getOrNull()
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
    if (fwScreenUrl.isNotBlank()) return fwScreenUrl
    return rawUrl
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
    val effectiveCams = remember(webcams, activeProfile?.fallbackCamUrl, activeProfile?.fallbackCamMode) {
        if (webcams.isNotEmpty()) {
            webcams
        } else if (!activeProfile?.fallbackCamUrl.isNullOrBlank()) {
            val url = activeProfile.fallbackCamUrl.trim()
            val svc = if (activeProfile.fallbackCamMode == WebRtcMode.WHEP) "webrtc-go2rtc" else "webrtc-camerastreamer"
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

    // Při změně profilu resetujeme ručně zvolený režim a výběr kamery
    LaunchedEffect(activeProfile?.id) {
        cameraState.selectedIndex = null
        cameraState.selectedMode = null
    }
    LaunchedEffect(activeProfile?.useRemote) {
        cameraState.selectedMode = null
    }

    // Jako výchozí preferujeme fyzickou kameru před Remote Screen (GUI)
    val defaultIndex = remember(effectiveCams) {
        val realCamIdx = effectiveCams.indexOfFirst { !it.isRemoteScreen }
        if (realCamIdx >= 0) realCamIdx else 0
    }
    val safeIndex = (cameraState.selectedIndex ?: defaultIndex)
        .coerceIn(0, (effectiveCams.size - 1).coerceAtLeast(0))
    val currentCam = effectiveCams.getOrNull(safeIndex)

    // Výchozí režim podle toho, zda jde o Remote Screen (GUI) nebo o reálnou kameru
    val defaultMode = remember(currentCam, activeProfile?.useRemote) {
        when {
            currentCam?.isRemoteScreen == true -> DesktopCamMode.REMOTE_SCREEN
            activeProfile?.useRemote == true -> DesktopCamMode.SNAPSHOT
            currentCam?.isWebRtc == true -> DesktopCamMode.WEBRTC
            else -> DesktopCamMode.MJPEG
        }
    }
    val activeMode = remember(cameraState.selectedMode, defaultMode, currentCam) {
        val chosen = cameraState.selectedMode ?: defaultMode
        when {
            chosen == DesktopCamMode.WEBRTC && currentCam?.isWebRtc != true -> DesktopCamMode.MJPEG
            chosen == DesktopCamMode.REMOTE_SCREEN && currentCam?.isRemoteScreen != true -> defaultMode
            else -> chosen
        }
    }

    val remoteScreenUrl = remember(currentCam, activeProfile?.id, activeProfile?.useRemote, activeProfile?.host, activeProfile?.remoteUrl) {
        if (currentCam?.isRemoteScreen == true) resolveRemoteScreenUrl(currentCam, activeProfile) else ""
    }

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

    LaunchedEffect(
        cameraState.isRunning,
        currentCam,
        activeMode,
        activeProfile?.id,
        activeProfile?.useRemote,
        activeProfile?.remoteToken,
        snapshotIntervalMs
    ) {
        frame = null
        if (!cameraState.isRunning || currentCam == null) {
            statusMsg = null
            return@LaunchedEffect
        }

        val token = if (activeProfile?.useRemote == true) activeProfile.remoteToken.trim() else ""
        fun buildReq(url: String): Request {
            val b = Request.Builder().url(url).get()
            if (url.startsWith("https://", true) && token.isNotBlank()) {
                val auth = if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) token else "Bearer $token"
                b.header("Authorization", auth)
            }
            return b.build()
        }

        val baseEndpoint = activeProfile?.effectiveEndpoint().orEmpty().trimEnd('/')
        val snapshotUrl = currentCam.snapshotUrl.ifBlank {
            when {
                currentCam.streamUrl.contains("action=stream") ->
                    currentCam.streamUrl.replace("action=stream", "action=snapshot")
                baseEndpoint.isNotBlank() ->
                    "$baseEndpoint/webcam/snapshot.jpg"
                else -> ""
            }
        }
        val mjpegUrl = when {
            !currentCam.isWebRtc -> currentCam.streamUrl
            currentCam.streamUrl.contains("/webrtc") ->
                currentCam.streamUrl.substringBefore("/webrtc") + "/?action=stream"
            baseEndpoint.isNotBlank() ->
                "$baseEndpoint/webcam/?action=stream"
            else -> currentCam.streamUrl
        }

        when (activeMode) {
            DesktopCamMode.WEBRTC -> {
                if (currentCam.streamUrl.isBlank()) {
                    statusMsg = s.snapshotError
                    return@LaunchedEffect
                }
                val client = DesktopWebRtcClient(
                    onFrame = { bmp -> frame = bmp },
                    onStatus = { msg -> statusMsg = msg }
                )
                client.start(currentCam.streamUrl, currentCam.webrtcMode, token)
                try {
                    awaitCancellation()
                } finally {
                    client.release()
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
                            val timedUrl = "$snapshotUrl${sep}t=${System.currentTimeMillis()}"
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
                        delay(snapshotIntervalMs.coerceIn(250L, 10000L).milliseconds)
                    }
                }
            }

            DesktopCamMode.MJPEG -> {
                if (mjpegUrl.isBlank()) {
                    statusMsg = s.snapshotError
                    return@LaunchedEffect
                }
                withContext(Dispatchers.IO) {
                    while (isActive) {
                        try {
                            statusMsg = "MJPEG..."
                            val call = camClient.newCall(buildReq(mjpegUrl))
                            call.execute().use { res ->
                                if (!res.isSuccessful) {
                                    statusMsg = "MJPEG HTTP ${res.code}"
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

    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Náhled kamery nebo interaktivní Remote Screen WebView (16:9)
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
                } else {
                    val bmp = frame
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = currentCam?.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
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

            // Ovládací lišta pod náhledem (stabilní rozvržení mimo plochu SwingPanelu)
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

            // Výběr kamery/GUI a režimu (Remote Screen / WebRTC / MJPEG / Snapshot)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (effectiveCams.size > 1) {
                    effectiveCams.forEachIndexed { idx, cam ->
                        val chipLabel = if (cam.isRemoteScreen) "${cam.name} (GUI)" else cam.name
                        FilterChip(
                            selected = idx == safeIndex,
                            onClick = {
                                cameraState.selectedIndex = idx
                                cameraState.selectedMode = null
                            },
                            label = { Text(chipLabel, maxLines = 1) }
                        )
                    }
                }

                if (currentCam?.isRemoteScreen == true) {
                    FilterChip(
                        selected = activeMode == DesktopCamMode.REMOTE_SCREEN,
                        onClick = {
                            cameraState.selectedMode = DesktopCamMode.REMOTE_SCREEN
                            cameraState.isRunning = true
                        },
                        label = { Text(s.remoteScreen, maxLines = 1) }
                    )
                }

                if (currentCam?.isWebRtc == true) {
                    FilterChip(
                        selected = activeMode == DesktopCamMode.WEBRTC,
                        onClick = {
                            cameraState.selectedMode = DesktopCamMode.WEBRTC
                            cameraState.isRunning = true
                        },
                        label = { Text("WebRTC", maxLines = 1) }
                    )
                }
                if (currentCam?.streamUrl?.isNotBlank() == true || activeProfile != null) {
                    FilterChip(
                        selected = activeMode == DesktopCamMode.MJPEG,
                        onClick = {
                            cameraState.selectedMode = DesktopCamMode.MJPEG
                            cameraState.isRunning = true
                        },
                        label = { Text("MJPEG", maxLines = 1) }
                    )
                    FilterChip(
                        selected = activeMode == DesktopCamMode.SNAPSHOT,
                        onClick = {
                            cameraState.selectedMode = DesktopCamMode.SNAPSHOT
                            cameraState.isRunning = true
                        },
                        label = { Text("Snapshot", maxLines = 1) }
                    )
                }
            }
        }
    }

    // Fullscreen dialog kamery / Remote Screen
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
                        } else {
                            val bmp = frame
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = currentCam?.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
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
