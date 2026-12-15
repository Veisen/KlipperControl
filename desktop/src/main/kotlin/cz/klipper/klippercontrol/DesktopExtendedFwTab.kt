package cz.klipper.klippercontrol

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import javafx.application.Platform
import javafx.embed.swing.JFXPanel
import javafx.scene.Scene
import javafx.scene.web.WebView
import java.awt.Desktop
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean

private object JavaFxInit {
    private val initialized = AtomicBoolean(false)
    fun ensureStarted() {
        if (initialized.compareAndSet(false, true)) {
            Platform.setImplicitExit(false)
        }
    }
}

fun resolveExtendedFwUrl(activeProfile: PrinterProfile?, page: String): String {
    if (activeProfile == null) return ""
    return if (activeProfile.useRemote && activeProfile.remoteUrl.isNotBlank()) {
        val trimmed = activeProfile.remoteUrl.trim().trimEnd('/')
        val base = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        "$base/$page/"
    } else {
        val rawHost = activeProfile.host
            .removePrefix("http://")
            .removePrefix("https://")
            .trim()
            .trimEnd('/')
        val cleanHost = rawHost.substringBefore(":")
        val hostPort = rawHost.substringAfter(":", "").ifBlank { activeProfile.port.trim() }
        if (cleanHost.isBlank()) ""
        else if (hostPort.isNotBlank() && hostPort != "7125" && hostPort != "7126") {
            "http://$cleanHost:$hostPort/$page/"
        } else {
            "http://$cleanHost/$page/"
        }
    }
}

private fun extractDesktopWebOrigin(url: String): String {
    return runCatching {
        val u = URI(url)
        val scheme = u.scheme ?: return@runCatching ""
        val host = u.host?.takeIf { it.isNotBlank() } ?: return@runCatching ""
        val authority = u.rawAuthority?.takeIf { it.isNotBlank() } ?: host
        "$scheme://$authority"
    }.getOrDefault("")
}

@Composable
fun DesktopWebViewPanel(
    url: String,
    remoteToken: String = "",
    reloadTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val authHeader = remember(remoteToken) { formatDesktopWebAuthHeader(remoteToken) }
    val targetOrigin = remember(url) { extractDesktopWebOrigin(url) }
    val proxy = remember(targetOrigin, authHeader) {
        if (targetOrigin.startsWith("http", true) && authHeader.isNotBlank()) {
            runCatching { DesktopWebAuthProxy(url, authHeader) }.getOrNull()
        } else {
            null
        }
    }

    DisposableEffect(proxy) {
        onDispose {
            proxy?.close()
        }
    }

    val effectiveUrl = remember(url, proxy) {
        proxy?.rewriteTargetUrl(url) ?: url
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedUrl by remember { mutableStateOf("") }
    var initError by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(effectiveUrl, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (effectiveUrl.isNotBlank() && lastLoadedUrl != effectiveUrl) {
            lastLoadedUrl = effectiveUrl
            loadError = null
            isLoading = true
            runCatching {
                Platform.runLater {
                    wv.engine.load(effectiveUrl)
                }
            }.onFailure { err ->
                loadError = err.message ?: "WebView load error"
                isLoading = false
            }
        }
    }

    LaunchedEffect(reloadTrigger) {
        if (reloadTrigger > 0) {
            val wv = webViewRef ?: return@LaunchedEffect
            loadError = null
            isLoading = true
            runCatching {
                Platform.runLater {
                    wv.engine.reload()
                }
            }.onFailure { err ->
                loadError = err.message ?: "WebView reload error"
                isLoading = false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val wv = webViewRef
            webViewRef = null
            if (wv != null) {
                runCatching {
                    Platform.runLater {
                        runCatching { wv.engine.load(null) }
                    }
                }
            }
        }
    }

    val activeErr = initError ?: loadError
    if (initError != null || effectiveUrl.isBlank()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(initError ?: s.offline, color = MaterialTheme.colorScheme.error)
                if (url.isNotBlank()) {
                    Button(onClick = {
                        runCatching {
                            if (Desktop.isDesktopSupported()) {
                                Desktop.getDesktop().browse(URI(url))
                            }
                        }
                    }) {
                        Text("Browser")
                    }
                }
            }
        }
    } else {
        Box(modifier = modifier) {
            SwingPanel(
                background = Color.Black,
                modifier = Modifier.fillMaxSize(),
                factory = {
                    runCatching {
                        JavaFxInit.ensureStarted()
                        JFXPanel().apply {
                            background = java.awt.Color.BLACK
                            val initialUrl = effectiveUrl
                            Platform.runLater {
                                try {
                                    val wv = WebView().apply {
                                        engine.isJavaScriptEnabled = true
                                    }
                                    val worker = wv.engine.loadWorker
                                    worker.progressProperty().addListener { _, _, newVal ->
                                        val p = (newVal?.toFloat() ?: 0f).coerceIn(0f, 1f)
                                        javax.swing.SwingUtilities.invokeLater { loadProgress = p }
                                    }
                                    worker.stateProperty().addListener { _, _, state ->
                                        javax.swing.SwingUtilities.invokeLater {
                                            when (state) {
                                                javafx.concurrent.Worker.State.RUNNING,
                                                javafx.concurrent.Worker.State.SCHEDULED -> {
                                                    isLoading = true
                                                    loadError = null
                                                }
                                                javafx.concurrent.Worker.State.SUCCEEDED -> {
                                                    isLoading = false
                                                    loadError = null
                                                }
                                                javafx.concurrent.Worker.State.FAILED -> {
                                                    isLoading = false
                                                    val exMsg = worker.exception?.message
                                                    loadError = exMsg?.takeIf { it.isNotBlank() }
                                                        ?: "Stránku $initialUrl se nepodařilo načíst"
                                                }
                                                javafx.concurrent.Worker.State.CANCELLED -> {
                                                    isLoading = false
                                                }
                                                else -> Unit
                                            }
                                        }
                                    }
                                    worker.exceptionProperty().addListener { _, _, ex ->
                                        if (ex != null) {
                                            javax.swing.SwingUtilities.invokeLater {
                                                loadError = ex.message ?: "Chyba WebView"
                                                isLoading = false
                                            }
                                        }
                                    }
                                    scene = Scene(wv)
                                    if (initialUrl.isNotBlank()) {
                                        wv.engine.load(initialUrl)
                                    }
                                    javax.swing.SwingUtilities.invokeLater {
                                        lastLoadedUrl = initialUrl
                                        webViewRef = wv
                                    }
                                } catch (t: Throwable) {
                                    javax.swing.SwingUtilities.invokeLater {
                                        initError = t.message ?: "JavaFX WebView selhal"
                                        isLoading = false
                                    }
                                }
                            }
                        }
                    }.getOrElse { err ->
                        initError = err.message ?: "WebView nelze inicializovat"
                        javax.swing.JPanel().apply {
                            background = java.awt.Color.BLACK
                        }
                    }
                }
            )
            if (isLoading) {
                LinearProgressIndicator(
                    progress = { if (loadProgress > 0.01f) loadProgress else 0.3f },
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
                )
            }
            if (activeErr != null) {
                Surface(
                    modifier = Modifier.align(Alignment.Center).padding(16.dp),
                    shape = RoundedCornerShape(12.dp),
                    tonalElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(activeErr, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = {
                                loadError = null
                                isLoading = true
                                val wv = webViewRef
                                if (wv != null) {
                                    runCatching { Platform.runLater { wv.engine.load(effectiveUrl) } }
                                }
                            }) { Text(s.refresh) }
                            if (url.isNotBlank()) {
                                Button(onClick = {
                                    runCatching {
                                        if (Desktop.isDesktopSupported()) {
                                            Desktop.getDesktop().browse(URI(url))
                                        }
                                    }
                                }) { Text("Browser") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopExtendedFwTab(
    activeProfile: PrinterProfile?,
    guiCam: WebcamInfo? = null,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    var page by remember { mutableStateOf("firmware-config") }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    var showFullscreenScreen by remember { mutableStateOf(false) }

    val targetUrl = remember(
        activeProfile?.id,
        activeProfile?.useRemote,
        activeProfile?.host,
        activeProfile?.remoteUrl,
        page,
        guiCam
    ) {
        if (page == "screen" && guiCam != null) {
            resolveRemoteScreenUrl(guiCam, activeProfile)
        } else {
            resolveExtendedFwUrl(activeProfile, page)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = page == "firmware-config",
                onClick = { page = "firmware-config" },
                label = { Text(s.fwSettings) }
            )
            FilterChip(
                selected = page == "screen",
                onClick = { page = "screen" },
                label = { Text(s.remoteScreen) }
            )
            Spacer(modifier = Modifier.weight(1f))
            if (targetUrl.isNotBlank()) {
                Text(
                    targetUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 360.dp)
                )
            }
            AssistChip(
                onClick = { reloadTrigger++ },
                label = { Text(s.refresh) },
                leadingIcon = {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            )
            if (page == "screen") {
                FilledTonalIconButton(
                    enabled = targetUrl.isNotBlank(),
                    onClick = { showFullscreenScreen = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen", modifier = Modifier.size(18.dp))
                }
            }
            OutlinedButton(
                enabled = targetUrl.isNotBlank(),
                onClick = {
                    runCatching {
                        if (Desktop.isDesktopSupported()) {
                            Desktop.getDesktop().browse(URI(targetUrl))
                        }
                    }
                }
            ) {
                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Browser")
            }
        }

        if (page == "screen") {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Card(
                    modifier = Modifier
                        .widthIn(max = 880.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!showFullscreenScreen && targetUrl.isNotBlank()) {
                                val token = if (activeProfile?.useRemote == true) activeProfile.remoteToken else ""
                                key(activeProfile?.id, page) {
                                    DesktopWebViewPanel(
                                        url = targetUrl,
                                        remoteToken = token,
                                        reloadTrigger = reloadTrigger,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                Text(
                                    text = if (showFullscreenScreen) s.remoteScreen else s.offline,
                                    color = Color.LightGray,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${guiCam?.name ?: "GUI"} (${s.remoteScreen})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { reloadTrigger++ },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = s.refresh, modifier = Modifier.size(18.dp))
                                }
                                FilledTonalIconButton(
                                    enabled = targetUrl.isNotBlank(),
                                    onClick = { showFullscreenScreen = true },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val token = if (activeProfile?.useRemote == true) activeProfile.remoteToken else ""
            key(activeProfile?.id, page) {
                DesktopWebViewPanel(
                    url = targetUrl,
                    remoteToken = token,
                    reloadTrigger = reloadTrigger,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }

    if (showFullscreenScreen && targetUrl.isNotBlank()) {
        val token = if (activeProfile?.useRemote == true) activeProfile.remoteToken else ""
        Dialog(onDismissRequest = { showFullscreenScreen = false }) {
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
                            text = "${guiCam?.name ?: "GUI"} (${s.remoteScreen})",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { reloadTrigger++ },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = s.refresh, tint = Color.White)
                            }
                            FilledTonalIconButton(
                                onClick = { showFullscreenScreen = false },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = s.close)
                            }
                        }
                    }
                    DesktopWebViewPanel(
                        url = targetUrl,
                        remoteToken = token,
                        reloadTrigger = reloadTrigger,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            }
        }
    }
}
