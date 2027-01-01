package cz.klipper.klippercontrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import javax.imageio.ImageIO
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

fun desktopThemeColorScheme(themeId: String): ColorScheme = when (DesktopThemePreset.fromId(themeId)) {
    DesktopThemePreset.DARK -> darkColorScheme(
        primary = Color(0xFF38BDF8),
        onPrimary = Color(0xFF04131E),
        primaryContainer = Color(0xFF0C4A6E),
        onPrimaryContainer = Color(0xFFE0F2FE),
        secondary = Color(0xFF34D399),
        background = Color(0xFF0B0F17),
        surface = Color(0xFF121824),
        surfaceVariant = Color(0xFF1E2636),
        onBackground = Color(0xFFE5ECF6),
        onSurface = Color(0xFFE5ECF6)
    )
    DesktopThemePreset.MIDNIGHT -> darkColorScheme(
        primary = Color(0xFFA78BFA),
        onPrimary = Color(0xFF140B29),
        primaryContainer = Color(0xFF3B1F7A),
        onPrimaryContainer = Color(0xFFEDE9FE),
        secondary = Color(0xFF38BDF8),
        background = Color(0xFF0C0A18),
        surface = Color(0xFF151226),
        surfaceVariant = Color(0xFF221D3A),
        onBackground = Color(0xFFECE9FA),
        onSurface = Color(0xFFECE9FA)
    )
    DesktopThemePreset.SLATE -> darkColorScheme(
        primary = Color(0xFF2DD4BF),
        onPrimary = Color(0xFF04201C),
        primaryContainer = Color(0xFF115E59),
        onPrimaryContainer = Color(0xFFCCFBF1),
        secondary = Color(0xFF60A5FA),
        background = Color(0xFF0A1116),
        surface = Color(0xFF111C24),
        surfaceVariant = Color(0xFF1D2C38),
        onBackground = Color(0xFFE4EFF5),
        onSurface = Color(0xFFE4EFF5)
    )
    DesktopThemePreset.AMBER -> darkColorScheme(
        primary = Color(0xFFF59E0B),
        onPrimary = Color(0xFF1F1202),
        primaryContainer = Color(0xFF78350F),
        onPrimaryContainer = Color(0xFFFEF3C7),
        secondary = Color(0xFFFB923C),
        background = Color(0xFF110E0A),
        surface = Color(0xFF1B1610),
        surfaceVariant = Color(0xFF292118),
        onBackground = Color(0xFFF5EFE6),
        onSurface = Color(0xFFF5EFE6)
    )
    DesktopThemePreset.EMERALD -> darkColorScheme(
        primary = Color(0xFF34D399),
        onPrimary = Color(0xFF032116),
        primaryContainer = Color(0xFF065F46),
        onPrimaryContainer = Color(0xFFD1FAE5),
        secondary = Color(0xFF22D3EE),
        background = Color(0xFF08120F),
        surface = Color(0xFF0F1E19),
        surfaceVariant = Color(0xFF182E26),
        onBackground = Color(0xFFE4F4EE),
        onSurface = Color(0xFFE4F4EE)
    )
    DesktopThemePreset.DAYLIGHT -> lightColorScheme(
        primary = Color(0xFF2563EB),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDBEAFE),
        onPrimaryContainer = Color(0xFF1E3A8A),
        secondary = Color(0xFF059669),
        background = Color(0xFFF1F5F9),
        surface = Color(0xFFFFFFFF),
        surfaceVariant = Color(0xFFE2E8F0),
        onBackground = Color(0xFF0F172A),
        onSurface = Color(0xFF0F172A)
    )
}

private fun loadDesktopIconImage(): BufferedImage? = runCatching {
    Thread.currentThread().contextClassLoader
        .getResourceAsStream("icon.png")
        ?.use { ImageIO.read(it) }
}.getOrNull()

private fun createTrayIconImage(baseIcon: BufferedImage?, connected: Boolean): BufferedImage {
    val size = 64
    val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
    if (baseIcon != null) {
        g.drawImage(baseIcon, 0, 0, size, size, null)
    } else {
        g.color = java.awt.Color(0x0F, 0x13, 0x1A)
        g.fillRoundRect(2, 2, size - 4, size - 4, 14, 14)
    }
    val dotSize = 18
    val dotX = size - dotSize - 2
    val dotY = size - dotSize - 2
    g.color = java.awt.Color(0x0F, 0x13, 0x1A)
    g.fillOval(dotX - 3, dotY - 3, dotSize + 6, dotSize + 6)
    g.color = if (connected) java.awt.Color(0x34, 0xD3, 0x99) else java.awt.Color(0x9C, 0xA3, 0xAF)
    g.fillOval(dotX, dotY, dotSize, dotSize)
    g.dispose()
    return img
}

fun main() = application {
    val baseIconImage = remember { loadDesktopIconImage() }
    val appIconPainter = remember(baseIconImage) {
        baseIconImage?.let { BitmapPainter(it.toComposeImageBitmap()) }
    }
    var config by remember { mutableStateOf(DesktopConfigStore.load()) }
    var customLanguagePacks by remember { mutableStateOf(DesktopLanguageStore.listPacks()) }
    var plugins by remember { mutableStateOf(DesktopPluginStore.listPlugins()) }
    val moonraker = remember { MoonrakerClient() }
    val snapmakerAccount = remember { SnapmakerCloudAccount() }
    val powerController = remember { PowerController() }
    val dryerController = remember { DryerController() }
    val printerState by moonraker.state.collectAsState()
    val powerState by powerController.state.collectAsState()

    val traySupported = remember { runCatching { java.awt.SystemTray.isSupported() }.getOrDefault(false) }
    val trayState = rememberTrayState()
    var autoPowerOff by remember { mutableStateOf(false) }
    var manualCfOverrideProfiles by remember { mutableStateOf(emptySet<String>()) }
    var isVisible by remember { mutableStateOf(true) }
    val windowState = rememberWindowState(width = 1280.dp, height = 820.dp)
    val activeProfile = config.profiles.firstOrNull { it.id == config.activeProfileId } ?: config.profiles.firstOrNull()

    // Reset Auto-OFF při přepnutí profilu
    LaunchedEffect(activeProfile?.id) {
        autoPowerOff = false
    }

    // Připojení k Moonrakeru (LAN/CF nebo Snapmaker Cloud) a PowerControlleru
    LaunchedEffect(
        activeProfile?.id,
        activeProfile?.connectionMode,
        activeProfile?.snapmakerSn,
        activeProfile?.snapmakerDeviceId,
        activeProfile?.effectiveEndpoint(),
        activeProfile?.remoteToken,
        config.mqttConfig
    ) {
        if (activeProfile != null) {
            if (activeProfile.isSnapmakerCloud) {
                moonraker.connectSnapmakerCloud(
                    account = snapmakerAccount,
                    sn = activeProfile.snapmakerSn,
                    deviceId = activeProfile.snapmakerDeviceId
                )
            } else {
                moonraker.setRemoteToken(if (activeProfile.useRemote) activeProfile.remoteToken else "")
                val ep = activeProfile.effectiveEndpoint()
                if (ep.isNotBlank()) moonraker.connect(ep) else moonraker.disconnect()
            }
            powerController.configure(activeProfile, config.mqttConfig)
        } else {
            moonraker.disconnect()
            powerController.stop()
            dryerController.stop()
        }
    }

    val klipperHasDryer = printerState.genericHeaters.any { it.isDryer }
    LaunchedEffect(
        activeProfile?.id,
        activeProfile?.dryerHost,
        activeProfile?.dryerRemoteUrl,
        activeProfile?.connectionMode,
        activeProfile?.remoteToken,
        klipperHasDryer
    ) {
        dryerController.configure(activeProfile, klipperHasDryer)
    }

    // Automatické přepínání LAN / Cloudflare pokud je zapnuté (Snapmaker Cloud nikdy nepřepíše)
    val currentConfig by rememberUpdatedState(config)
    val currentActive by rememberUpdatedState(activeProfile)
    LaunchedEffect(activeProfile?.id, activeProfile?.connectionMode, config.autoSwitchLanCf) {
        if (
            config.autoSwitchLanCf &&
            activeProfile != null &&
            !activeProfile.isSnapmakerCloud &&
            !(activeProfile.connectionMode == PrinterConnectionMode.CF && activeProfile.id in manualCfOverrideProfiles) &&
            activeProfile.remoteUrl.isNotBlank() &&
            activeProfile.host.isNotBlank()
        ) {
            while (isActive) {
                val prof = currentActive ?: break
                if (prof.isSnapmakerCloud) break
                if (prof.connectionMode == PrinterConnectionMode.CF && prof.id in manualCfOverrideProfiles) break
                var lanOk = withContext(Dispatchers.IO) {
                    isLanReachable(prof.host, prof.port)
                }
                if (!lanOk) {
                    delay(1200L)
                    lanOk = withContext(Dispatchers.IO) {
                        isLanReachable(prof.host, prof.port)
                    }
                }
                val desiredMode = if (lanOk) PrinterConnectionMode.LAN else PrinterConnectionMode.CF
                if (prof.connectionMode != desiredMode || prof.useRemote != !lanOk) {
                    val updated = prof.withConnectionMode(desiredMode)
                    val latestCfg = currentConfig
                    val newCfg = latestCfg.copy(
                        profiles = latestCfg.profiles.map { if (it.id == updated.id) updated else it }
                    )
                    config = newCfg
                    DesktopConfigStore.save(newCfg)
                }
                delay(15.seconds)
            }
        }
    }

    // Sledování reálné spotřeby energie ze Shelly / MQTT při tisku
    LaunchedEffect(activeProfile?.id, printerState.printState, printerState.filename, powerState.totalKwh, powerState.online) {
        val pid = activeProfile?.id ?: return@LaunchedEffect
        DesktopEnergyTracker.onPrintStateUpdate(
            profileId = pid,
            printState = printerState.printState,
            filename = printerState.filename,
            powerState = powerState
        )
    }

    // Desktop notifikace při změně stavu tisku (dokončeno, pozastaveno, chyba)
    var lastPrintState by remember { mutableStateOf(printerState.printState) }
    LaunchedEffect(printerState.printState, printerState.printMessage) {
        if (printerState.printState != lastPrintState) {
            val strings = resolveStringsWithPacks(config.languageCode, customLanguagePacks).first
            val profileName = activeProfile?.name ?: "Klipper"
            val file = printerState.filename.ifBlank { strings.notifUnknownFile }
            val pct = "${(printerState.progress * 100).toInt()}% ${strings.notifProgressSuffix}"
            val reason = printerState.printMessage.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""

            if (traySupported) {
                when (printerState.printState) {
                    "complete" -> trayState.sendNotification(
                        Notification("$profileName: ${strings.notifPrintComplete}", "$file ($pct)", Notification.Type.Info)
                    )
                    "paused" -> trayState.sendNotification(
                        Notification("$profileName: ${strings.notifPrintPaused}", "$file ($pct)", Notification.Type.Warning)
                    )
                    "error" -> trayState.sendNotification(
                        Notification("$profileName: ${strings.notifPrintError}", "$file ($pct)$reason", Notification.Type.Error)
                    )
                }
            }
            lastPrintState = printerState.printState
        }
    }

    // Sledování limitu příkonu + chytřejší Auto-OFF po vychladnutí pod 50 °C
    var cooledSinceMs by remember { mutableLongStateOf(0L) }
    var lastPowerAlertMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(autoPowerOff, printerState, powerState, config.languageCode, customLanguagePacks) {
        val now = System.currentTimeMillis()
        val strings = resolveStringsWithPacks(config.languageCode, customLanguagePacks).first
        val profileName = activeProfile?.name ?: "Klipper"
        val energyCfg = DesktopEnergyTracker.loadSettings(config.language)

        if (energyCfg.maxWattsAlert > 0.0 && powerState.online && powerState.powerW > energyCfg.maxWattsAlert) {
            if (now - lastPowerAlertMs >= 5 * 60_000L) {
                lastPowerAlertMs = now
                if (traySupported) {
                    trayState.sendNotification(
                        Notification(
                            "$profileName: ${strings.powerLimitNotifTitle}",
                            String.format(Locale.US, "%.0f W (%s %.0f W)", powerState.powerW, strings.powerLimitNotifText, energyCfg.maxWattsAlert),
                            Notification.Type.Warning
                        )
                    )
                }
            }
        }

        val canAutoOffState = printerState.printState in listOf("complete", "cancelled", "standby")
        val allCooled = printerState.toolheads.all { it.temp < 50.0 && it.target <= 0.0 } &&
                printerState.bedTemp < 50.0 && printerState.bedTarget <= 0.0
        val isIdle = printerState.liveVelocity < 0.5 && printerState.liveExtruderVelocity < 0.1

        if (autoPowerOff && printerState.connected && canAutoOffState && allCooled && isIdle) {
            if (cooledSinceMs == 0L) {
                cooledSinceMs = now
            } else if (now - cooledSinceMs >= 3 * 60_000L && powerState.configured && powerState.online && powerState.isOn) {
                cooledSinceMs = 0L
                autoPowerOff = false
                powerController.setPower(false)
                if (traySupported) {
                    trayState.sendNotification(
                        Notification(
                            "$profileName: ${strings.autoPowerOffTitle}",
                            strings.autoPowerOffDesc,
                            Notification.Type.Info
                        )
                    )
                }
            }
        } else {
            cooledSinceMs = 0L
        }
    }

    val trayTooltip = buildString {
        append(activeProfile?.name ?: "KlipperControl")
        if (printerState.printState == "printing") {
            append(" • ${(printerState.progress * 100).toInt()}%")
        }
    }

    val (strings, extraStrings) = remember(config.languageCode, customLanguagePacks) {
        resolveStringsWithPacks(config.languageCode, customLanguagePacks)
    }

    if (traySupported) {
        val trayIconPainter = remember(baseIconImage, printerState.connected) {
            BitmapPainter(createTrayIconImage(baseIconImage, printerState.connected).toComposeImageBitmap())
        }
        Tray(
            state = trayState,
            icon = trayIconPainter,
            tooltip = trayTooltip,
            onAction = { isVisible = true },
            menu = {
                Item(strings.trayOpenApp, onClick = { isVisible = true })
                Separator()
                Item(strings.trayExitApp, onClick = {
                    moonraker.disconnect()
                    powerController.stop()
                    dryerController.stop()
                    exitApplication()
                })
            }
        )
    }

    if (isVisible) {
        Window(
            onCloseRequest = {
                if (traySupported) {
                    isVisible = false
                } else {
                    moonraker.disconnect()
                    powerController.stop()
                    dryerController.stop()
                    exitApplication()
                }
            },
            state = windowState,
            title = "KlipperControl — ${activeProfile?.name ?: "Desktop"}",
            icon = appIconPainter
        ) {
            CompositionLocalProvider(
                LocalStrings provides strings,
                LocalExtraStrings provides extraStrings
            ) {
                MaterialTheme(colorScheme = desktopThemeColorScheme(config.themeId)) {
                    DesktopAppRoot(
                        appIcon = appIconPainter,
                        config = config,
                        customLanguagePacks = customLanguagePacks,
                        onReloadLanguagePacks = { customLanguagePacks = DesktopLanguageStore.listPacks() },
                        plugins = plugins,
                        onReloadPlugins = { plugins = DesktopPluginStore.listPlugins() },
                        activeProfile = activeProfile,
                        state = printerState,
                        power = powerState,
                        autoPowerOff = autoPowerOff,
                        onToggleAutoPowerOff = { autoPowerOff = it },
                        moonraker = moonraker,
                        snapmakerAccount = snapmakerAccount,
                        powerController = powerController,
                        dryerController = dryerController,
                        onUpdateConfig = { newCfg ->
                            config = newCfg
                            DesktopConfigStore.save(newCfg)
                        },
                        onSelectConnectionMode = { nextMode ->
                            if (activeProfile != null && nextMode != activeProfile.connectionMode) {
                                manualCfOverrideProfiles = if (nextMode == PrinterConnectionMode.CF) {
                                    manualCfOverrideProfiles + activeProfile.id
                                } else {
                                    manualCfOverrideProfiles - activeProfile.id
                                }
                                val updated = activeProfile.withConnectionMode(nextMode)
                                val newCfg = config.copy(
                                    profiles = config.profiles.map { if (it.id == updated.id) updated else it }
                                )
                                config = newCfg
                                DesktopConfigStore.save(newCfg)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopAppRoot(
    appIcon: Painter?,
    config: DesktopConfig,
    customLanguagePacks: List<CustomLanguagePack>,
    onReloadLanguagePacks: () -> Unit,
    plugins: List<PrinterPlugin>,
    onReloadPlugins: () -> Unit,
    activeProfile: PrinterProfile?,
    state: PrinterState,
    power: PowerState,
    autoPowerOff: Boolean,
    onToggleAutoPowerOff: (Boolean) -> Unit,
    moonraker: MoonrakerClient,
    snapmakerAccount: SnapmakerCloudAccount,
    powerController: PowerController,
    dryerController: DryerController,
    onUpdateConfig: (DesktopConfig) -> Unit,
    onSelectConnectionMode: (PrinterConnectionMode) -> Unit
) {
    val s = LocalStrings.current
    var selectedTab by remember { mutableStateOf(if (config.profiles.isEmpty()) 6 else 0) }
    val cameraState = remember { DesktopCameraState() }
    val guiCam = remember(state.webcams) {
        state.webcams.firstOrNull {
            it.isRemoteScreen && (it.streamUrl.contains("/screen", true) || it.name.equals("gui", true))
        } ?: state.webcams.firstOrNull { it.isRemoteScreen }
    }
    val isSnapmakerCloud = activeProfile?.isSnapmakerCloud == true

    LaunchedEffect(state.hasExtendedFw, isSnapmakerCloud) {
        if ((!state.hasExtendedFw || isSnapmakerCloud) && selectedTab == 7) {
            selectedTab = 0
        }
    }

    data class NavItem(val idx: Int, val icon: ImageVector, val label: String)
    val navItems = buildList {
        add(NavItem(0, Icons.Default.Home, s.tabPrinter))
        add(NavItem(1, Icons.AutoMirrored.Filled.List, s.tabFiles))
        add(NavItem(2, Icons.Default.Build, s.tabControl))
        add(NavItem(3, Icons.Default.PlayArrow, s.tabConsole))
        add(NavItem(4, Icons.Default.Menu, s.tabHeads))
        if (state.hasExtendedFw && !isSnapmakerCloud) {
            add(NavItem(7, Icons.Default.Info, s.tabFw))
        }
        add(NavItem(5, Icons.Default.History, s.printHistoryTitle))
        add(NavItem(6, Icons.Default.Settings, s.tabSettings))
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(modifier = Modifier.fillMaxHeight()) {
                Spacer(Modifier.height(10.dp))
                if (appIcon != null) {
                    Image(
                        painter = appIcon,
                        contentDescription = "KlipperControl",
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                }
                navItems.forEach { item ->
                    NavigationRailItem(
                        selected = selectedTab == item.idx,
                        onClick = { selectedTab = item.idx },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label) }
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                when (selectedTab) {
                    0 -> DesktopPrinterTab(
                        config = config,
                        plugins = plugins,
                        activeProfile = activeProfile,
                        state = state,
                        power = power,
                        autoPowerOff = autoPowerOff,
                        onToggleAutoPowerOff = onToggleAutoPowerOff,
                        cameraState = cameraState,
                        moonraker = moonraker,
                        powerController = powerController,
                        dryerController = dryerController,
                        onUpdateConfig = onUpdateConfig,
                        onSelectConnectionMode = onSelectConnectionMode
                    )
                    1 -> key(activeProfile?.id) {
                        DesktopFilesTab(
                            moonraker = moonraker,
                            connected = state.connected,
                            profileId = activeProfile?.id.orEmpty(),
                            isSnapmakerCloud = isSnapmakerCloud,
                            onPrintStarted = { selectedTab = 0 },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    2 -> DesktopControlTab(
                        state = state,
                        moonraker = moonraker,
                        dryerController = dryerController,
                        modifier = Modifier.fillMaxSize()
                    )
                    3 -> DesktopMacrosConsoleTab(
                        state = state,
                        moonraker = moonraker,
                        modifier = Modifier.fillMaxSize()
                    )
                    4 -> DesktopFilamentTab(
                        state = state,
                        moonraker = moonraker,
                        modifier = Modifier.fillMaxSize()
                    )
                    5 -> DesktopHistoryTab(
                        moonraker = moonraker,
                        connected = state.connected,
                        modifier = Modifier.fillMaxSize().padding(16.dp)
                    )
                    6 -> DesktopSettingsTab(
                        config = config,
                        customLanguagePacks = customLanguagePacks,
                        onReloadLanguagePacks = onReloadLanguagePacks,
                        plugins = plugins,
                        onReloadPlugins = onReloadPlugins,
                        activeProfile = activeProfile,
                        moonraker = moonraker,
                        snapmakerAccount = snapmakerAccount,
                        connected = state.connected,
                        statusText = state.statusText,
                        onUpdateConfig = onUpdateConfig,
                        modifier = Modifier.fillMaxSize()
                    )
                    7 -> DesktopExtendedFwTab(
                        activeProfile = activeProfile,
                        guiCam = guiCam,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopPrinterTab(
    config: DesktopConfig,
    plugins: List<PrinterPlugin> = emptyList(),
    activeProfile: PrinterProfile?,
    state: PrinterState,
    power: PowerState,
    autoPowerOff: Boolean,
    onToggleAutoPowerOff: (Boolean) -> Unit,
    cameraState: DesktopCameraState,
    moonraker: MoonrakerClient,
    powerController: PowerController,
    dryerController: DryerController,
    onUpdateConfig: (DesktopConfig) -> Unit,
    onSelectConnectionMode: (PrinterConnectionMode) -> Unit
) {
    val s = LocalStrings.current
    val filamentSlots by DesktopFilamentStore.slots.collectAsState()
    var tempTargetDialog by remember { mutableStateOf<Pair<String, Double>?>(null) }
    var showExcludeDialog by remember { mutableStateOf(false) }
    var showGcodePreviewDialog by remember { mutableStateOf(false) }
    var showFleetDialog by remember { mutableStateOf(false) }
    var showKlipperErrorDialog by remember { mutableStateOf(false) }
    var showPowerOffConfirm by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }

    val cameraCard = remember(state.webcams, activeProfile, config.snapshotIntervalMs, config.mjpegFps, config.cfCamMode, cameraState) {
        movableContentOf {
            DesktopCameraPanel(
                webcams = state.webcams,
                activeProfile = activeProfile,
                moonraker = moonraker,
                snapshotIntervalMs = config.snapshotIntervalMs,
                mjpegFps = config.mjpegFps,
                cfCamMode = config.cfCamMode,
                onUpdateCamPrefs = { fps, cfMode, snapMs ->
                    onUpdateConfig(
                        config.copy(
                            mjpegFps = fps.coerceIn(0, 60),
                            cfCamMode = if (cfMode.equals("snapshot", true)) "snapshot" else "mjpeg",
                            snapshotIntervalMs = snapMs
                        )
                    )
                },
                cameraState = cameraState,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    val powerCard: @Composable () -> Unit = {
        if (power.configured) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (power.online) "${s.powerLabel}: ${String.format(Locale.US, "%.1f W", power.powerW)}" else power.statusText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (power.online) {
                                val details = buildString {
                                    if (power.voltageV > 0) append(String.format(Locale.US, "%.0f V • %.2f A • ", power.voltageV, power.currentA))
                                    append("${s.totalEnergyLabel} ${String.format(Locale.US, "%.2f kWh", power.totalKwh)}")
                                }
                                Text(details, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            }
                        }
                        Switch(
                            checked = power.isOn,
                            enabled = power.online,
                            onCheckedChange = { turnOn ->
                                if (!turnOn && state.printState == "printing") showPowerOffConfirm = true
                                else powerController.setPower(turnOn)
                            }
                        )
                    }

                    if (power.online && power.isOn) {
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.autoPowerOffTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(s.autoPowerOffDesc, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                            }
                            Switch(
                                checked = autoPowerOff,
                                onCheckedChange = onToggleAutoPowerOff
                            )
                        }
                    }
                }
            }
        }
    }

    val printStatusCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        if (state.filename.isNotBlank()) state.filename.substringAfterLast("/") else state.printState,
                        fontWeight = FontWeight.Bold
                    )
                    Text("${(state.progress * 100).toInt()}%")
                }
                LinearProgressIndicator(progress = { state.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                if (!state.currentObject.isNullOrBlank()) {
                    Text("${s.currentObject}: ${state.currentObject}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { moonraker.pausePrint() }, modifier = Modifier.weight(1f)) { Text(s.pause) }
                    Button(onClick = { moonraker.resumePrint() }, modifier = Modifier.weight(1f)) { Text(s.resume) }
                    OutlinedButton(onClick = { moonraker.cancelPrint() }, modifier = Modifier.weight(1f)) { Text(s.cancel) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showExcludeDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        val countText = if (state.excludeObjects.isNotEmpty()) " (${state.excludeObjects.size})" else ""
                        Text("${s.excludeBtn}$countText")
                    }
                    if (state.filename.isNotBlank() && activeProfile?.isSnapmakerCloud != true) {
                        OutlinedButton(
                            onClick = { showGcodePreviewDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(desktopGcodePreviewButtonLabel())
                        }
                    }
                }
                Button(
                    onClick = { moonraker.emergencyStop() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("EMERGENCY STOP") }
            }
        }
    }

    val quickActionsCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.quickActionsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                val isPrinting = state.printState == "printing"
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !isPrinting, onClick = { moonraker.home() }, modifier = Modifier.weight(1f)) { Text("Home (G28)", maxLines = 1) }
                    OutlinedButton(enabled = !isPrinting, onClick = { moonraker.motorsOff() }, modifier = Modifier.weight(1f)) { Text(s.motorsOffAction, maxLines = 1) }
                }
                if (state.toolheads.size > 1) {
                    OutlinedButton(enabled = !isPrinting, onClick = { moonraker.detachToolhead() }, modifier = Modifier.fillMaxWidth()) { Text(s.detachHead, maxLines = 1) }
                }
            }
        }
    }

    val headsAndBedCards: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(s.printHeadsHint, style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { moonraker.cooldownAll() }) { Text(s.cooldownAll) }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Triple("PLA", 210, 60),
                    Triple("PETG", 240, 80),
                    Triple("ABS", 260, 100),
                    Triple("TPU", 225, 50)
                ).forEach { (mat, noz, bed) ->
                    OutlinedButton(
                        enabled = state.connected,
                        onClick = { moonraker.preheat(noz, bed) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("$mat ${noz}/${bed}°", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            val isMultiTool = state.toolheads.size > 1
            state.toolheads.chunked(if (isMultiTool) 2 else 1).forEach { rowTools ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowTools.forEach { tool ->
                        val isActive = state.activeExtruder == tool.objectName
                        val localSlot = filamentSlots.getOrElse(tool.index) {
                            FilamentSlotInfo(colorHex = FilamentPalette[tool.index % FilamentPalette.size])
                        }
                        val slotInfo = resolveFilamentSlot(tool, localSlot)
                        Card(
                            modifier = Modifier.weight(1f).clickable {
                                tempTargetDialog = tool.objectName to tool.target
                            },
                            border = if (isActive && isMultiTool) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(slotInfo.colorHex))
                                        )
                                        Text(
                                            text = if (isActive && isMultiTool) "${tool.label} ★ ${slotInfo.material}" else "${tool.label} ${slotInfo.material}",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            color = if (isActive && isMultiTool) MaterialTheme.colorScheme.primary else Color.Unspecified
                                        )
                                    }
                                    if (isMultiTool) {
                                        OutlinedButton(
                                            onClick = { moonraker.selectToolhead(tool.index) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Text(s.select, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                Text(
                                    String.format(Locale.US, "%.1f °C / %.0f °C", tool.temp, tool.target),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                    }
                    if (isMultiTool && rowTools.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth().clickable { tempTargetDialog = "heater_bed" to state.bedTarget }
            ) {
                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(s.bedHint, style = MaterialTheme.typography.titleSmall)
                    Text(
                        String.format(Locale.US, "%.1f °C / %.0f °C", state.bedTemp, state.bedTarget),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            val pb = state.pandaBreath
            val primaryBreathHeater = state.genericHeaters.firstOrNull {
                it.isBreath || (pb.heaterObjectName.isNotBlank() && it.objectName == pb.heaterObjectName)
            }
            if (pb.detected) {
                val cTemp = pb.chamberTemp ?: primaryBreathHeater?.temp
                val cTarget = if (pb.targetTemp > 0.0 || primaryBreathHeater == null) pb.targetTemp else primaryBreathHeater.target
                val title = pb.backend.ifBlank { "Panda Breath" }
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { tempTargetDialog = "chamber:${pb.heaterName}" to cTarget },
                    border = if (pb.fault || !pb.connected) BorderStroke(1.dp, MaterialTheme.colorScheme.error) else null
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleSmall)
                            val sub = listOfNotNull(
                                pb.ptcTemp?.let { String.format(Locale.US, "PTC %.0f°", it) },
                                pb.fanPercent?.let { "Fan $it%" },
                                pb.humidity?.let { String.format(Locale.US, "RH %.0f%%", it) }
                            ).joinToString(" • ")
                            if (sub.isNotBlank()) {
                                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(
                            String.format(Locale.US, "%s / %.0f °C", cTemp?.let { String.format(Locale.US, "%.1f °C", it) } ?: "—", cTarget),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (pb.fault) MaterialTheme.colorScheme.error else Color.Unspecified
                        )
                    }
                }
            }
            val directDryerState by dryerController.directState.collectAsState()
            val unifiedDryer = remember(state, directDryerState) { buildUnifiedDryerState(state, directDryerState) }
            var showDryerDialog by remember { mutableStateOf(false) }
            if (unifiedDryer.configured && unifiedDryer.zones.isNotEmpty()) {
                DesktopDryerDashboardCard(
                    dryer = unifiedDryer,
                    onClick = { showDryerDialog = true }
                )
                if (showDryerDialog) {
                    DesktopSpacePiDryerDialog(
                        dryer = unifiedDryer,
                        printerState = state,
                        moonraker = moonraker,
                        dryerController = dryerController,
                        onDismiss = { showDryerDialog = false }
                    )
                }
            }
            state.genericHeaters
                .filter { gh -> !gh.isDryer && (!pb.detected || (gh.objectName != pb.heaterObjectName && !gh.isBreath)) }
                .forEach { gh ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { tempTargetDialog = "chamber:${gh.heaterName}" to gh.target }
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(gh.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                String.format(Locale.US, "%.1f °C / %.0f °C", gh.temp, gh.target),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
        }
    }

    val consoleCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth().height(260.dp)) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(s.consoleTitle, style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { moonraker.clearConsole() }) { Text(s.clearConsole) }
                }
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    items(state.consoleLog.takeLast(100)) { entry ->
                        Text(
                            entry.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                entry.isCommand -> Color(0xFF60A5FA)
                                entry.text.startsWith("!!") -> Color(0xFFEF4444)
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
                var gcodeInput by remember { mutableStateOf("") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = gcodeInput,
                        onValueChange = { gcodeInput = it },
                        label = { Text(s.gcodeCommand) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        if (gcodeInput.isNotBlank()) {
                            moonraker.sendGcode(gcodeInput.trim())
                            gcodeInput = ""
                        }
                    }) { Text(s.send) }
                }
            }
        }
    }

    @Composable
    fun renderDesktopCard(cardId: String) {
        when (cardId) {
            DashboardCardIds.CAMERA -> cameraCard()
            DashboardCardIds.PRINT_STATUS -> printStatusCard()
            DashboardCardIds.HEADS_BED -> headsAndBedCards()
            DashboardCardIds.POWER -> powerCard()
            DashboardCardIds.TEMP_CHART -> DesktopTemperatureChartCard(state)
            DashboardCardIds.TUNING -> DesktopPrintStatsAndTuningCard(state, moonraker)
            DashboardCardIds.SENSORS -> DesktopSensorsAndFansSection(state, moonraker)
            DashboardCardIds.QUICK_ACTIONS -> quickActionsCard()
            DashboardCardIds.CONSOLE -> consoleCard()
        }
    }

    val visibleCardIds = remember(config.dashboardCards, power.configured, state.sensors.size) {
        normalizeDashboardCards(config.dashboardCards)
            .filter { it.enabled }
            .map { it.id }
            .filter { id ->
                when (id) {
                    DashboardCardIds.POWER -> power.configured
                    DashboardCardIds.SENSORS -> state.sensors.isNotEmpty()
                    else -> true
                }
            }
    }
    val (leftCards, rightCards) = remember(visibleCardIds, state.toolheads.size, state.sensors.size) {
        splitDesktopDashboardCardsIntoColumns(visibleCardIds) { id ->
            estimateDesktopDashboardCardHeight(
                cardId = id,
                toolheadCount = state.toolheads.size,
                sensorCount = state.sensors.size
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Hlavička: dropdown tiskárny + LAN/CF + Flotila + Status + Klipper banner
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (state.connected) Color(0xFF34D399) else Color(0xFFEF4444))
                    )
                    Box {
                        FilledTonalButton(
                            onClick = { showProfileMenu = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                activeProfile?.name ?: s.offline,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = showProfileMenu, onDismissRequest = { showProfileMenu = false }) {
                            config.profiles.forEach { p ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                p.name,
                                                fontWeight = if (p.id == activeProfile?.id) FontWeight.Bold else FontWeight.Normal
                                            )
                                            Text(
                                                if (p.isSnapmakerCloud) {
                                                    "Snapmaker Cloud • ${p.snapmakerDeviceName.ifBlank { p.snapmakerSn }}"
                                                } else {
                                                    "${p.host}:${p.port}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.Gray
                                            )
                                        }
                                    },
                                    trailingIcon = {
                                        if (p.id == activeProfile?.id) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                        }
                                    },
                                    onClick = {
                                        showProfileMenu = false
                                        onUpdateConfig(config.copy(activeProfileId = p.id))
                                    }
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val modes = activeProfile?.availableModes().orEmpty()
                    if (activeProfile != null && modes.isNotEmpty() && (modes.size > 1 || activeProfile.isSnapmakerCloud)) {
                        var showModeMenu by remember { mutableStateOf(false) }
                        fun modeLabel(mode: PrinterConnectionMode): String = when (mode) {
                            PrinterConnectionMode.LAN -> "LAN"
                            PrinterConnectionMode.CF -> "CF"
                            PrinterConnectionMode.SNAPMAKER_CLOUD -> "SM Cloud"
                        }
                        Box {
                            FilterChip(
                                selected = activeProfile.connectionMode != PrinterConnectionMode.LAN,
                                onClick = { if (modes.size > 1) showModeMenu = true },
                                label = { Text(modeLabel(activeProfile.connectionMode), maxLines = 1) },
                                trailingIcon = if (modes.size > 1) {
                                    {
                                        Icon(
                                            Icons.Default.ArrowDropDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null
                            )
                            DropdownMenu(
                                expanded = showModeMenu,
                                onDismissRequest = { showModeMenu = false }
                            ) {
                                modes.forEach { mode ->
                                    val selected = mode == activeProfile.connectionMode
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = modeLabel(mode),
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        trailingIcon = if (selected) {
                                            { Icon(Icons.Default.Check, contentDescription = null) }
                                        } else null,
                                        onClick = {
                                            showModeMenu = false
                                            if (!selected) onSelectConnectionMode(mode)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    AssistChip(
                        onClick = { showFleetDialog = true },
                        label = { Text("${s.fleetButton} (${config.profiles.size})") }
                    )

                    AssistChip(
                        onClick = {},
                        label = { Text(if (state.connected) s.online else s.offline) }
                    )
                }
            }

            // Klipper chybový banner
            val kState = state.klippyState.lowercase()
            if (state.connected && kState.isNotBlank() && kState != "ready") {
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { showKlipperErrorDialog = true },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Klipper: ${state.klippyState.uppercase()}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            if (state.klippyMessage.isNotBlank()) {
                                Text(
                                    state.klippyMessage.lineSequence().firstOrNull().orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    maxLines = 2
                                )
                            }
                        }
                        TextButton(onClick = { moonraker.firmwareRestart() }) {
                            Text(s.fwRestart, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            DesktopThrottleWarningBanner(state)
            DesktopAnnouncementsBanner(state, moonraker)
        }

        val enabledPlugins = remember(plugins) { plugins.filter { it.enabled } }
        val leftPlugins = remember(enabledPlugins) { enabledPlugins.filterIndexed { idx, _ -> idx % 2 == 0 } }
        val rightPlugins = remember(enabledPlugins) { enabledPlugins.filterIndexed { idx, _ -> idx % 2 == 1 } }

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                leftCards.forEach { cardId ->
                    key(cardId) {
                        renderDesktopCard(cardId)
                    }
                }
                if (leftPlugins.isNotEmpty()) {
                    DesktopPluginDashboardCards(
                        plugins = leftPlugins,
                        connected = state.connected,
                        moonraker = moonraker
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rightCards.forEach { cardId ->
                    key(cardId) {
                        renderDesktopCard(cardId)
                    }
                }
                if (rightPlugins.isNotEmpty()) {
                    DesktopPluginDashboardCards(
                        plugins = rightPlugins,
                        connected = state.connected,
                        moonraker = moonraker
                    )
                }
            }
        }
    }

    // --- Dialogy ---

    tempTargetDialog?.let { (heater, currentTarget) ->
        val isChamber = heater.startsWith("chamber:")
        val displayTitle = if (isChamber) heater.removePrefix("chamber:").ifBlank { "Chamber" } else heater
        val presets = if (isChamber) listOf(0, 40, 50, 60, 70) else listOf(0, 60, 210, 240)
        var input by remember(heater) { mutableStateOf(currentTarget.toInt().toString()) }
        AlertDialog(
            onDismissRequest = { tempTargetDialog = null },
            title = { Text("$displayTitle — ${s.targetTemp}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it.filter { c -> c.isDigit() } },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEach { preset ->
                            AssistChip(onClick = { input = preset.toString() }, label = { Text("$preset°") })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val t = input.toIntOrNull() ?: 0
                    when {
                        isChamber -> moonraker.setChamberTarget(heater.removePrefix("chamber:"), t)
                        heater == "heater_bed" -> moonraker.setBedTemp(t)
                        else -> moonraker.setToolheadTemp(heater, t)
                    }
                    tempTargetDialog = null
                }) { Text(s.set) }
            },
            dismissButton = { TextButton(onClick = { tempTargetDialog = null }) { Text(s.cancel) } }
        )
    }

    if (showExcludeDialog) {
        DesktopExcludeObjectDialog(state = state, moonraker = moonraker, onDismiss = { showExcludeDialog = false })
    }

    if (showGcodePreviewDialog && state.filename.isNotBlank()) {
        DesktopGcodeToolpathPreviewDialog(
            filename = state.filename,
            moonraker = moonraker,
            state = state,
            onDismiss = { showGcodePreviewDialog = false }
        )
    }

    if (showFleetDialog) {
        DesktopFleetDialog(
            profiles = config.profiles,
            activeProfileId = config.activeProfileId,
            activeState = state,
            onSelectProfile = { p -> onUpdateConfig(config.copy(activeProfileId = p.id)) },
            onDismiss = { showFleetDialog = false }
        )
    }

    if (showKlipperErrorDialog) {
        AlertDialog(
            onDismissRequest = { showKlipperErrorDialog = false },
            title = { Text("Klipper: ${state.klippyState.uppercase()}") },
            text = {
                Text(
                    state.klippyMessage.ifBlank { state.printMessage.ifBlank { s.offline } },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { moonraker.restartKlipper(); showKlipperErrorDialog = false }) { Text(s.restartKlipper) }
                    Button(onClick = { moonraker.firmwareRestart(); showKlipperErrorDialog = false }) { Text(s.fwRestart) }
                }
            },
            dismissButton = { TextButton(onClick = { showKlipperErrorDialog = false }) { Text(s.close) } }
        )
    }

    if (showPowerOffConfirm) {
        AlertDialog(
            onDismissRequest = { showPowerOffConfirm = false },
            title = { Text(s.printingPowerWarningTitle) },
            text = { Text(s.printingPowerWarningText) },
            confirmButton = {
                Button(
                    onClick = { powerController.setPower(false); showPowerOffConfirm = false },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(s.turnOffAction) }
            },
            dismissButton = { TextButton(onClick = { showPowerOffConfirm = false }) { Text(s.cancel) } }
        )
    }
}
