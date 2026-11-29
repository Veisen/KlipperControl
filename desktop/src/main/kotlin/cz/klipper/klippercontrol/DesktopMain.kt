package cz.klipper.klippercontrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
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

fun main() = application {
    var config by remember { mutableStateOf(DesktopConfigStore.load()) }
    val moonraker = remember { MoonrakerClient() }
    val powerController = remember { PowerController() }
    val printerState by moonraker.state.collectAsState()
    val powerState by powerController.state.collectAsState()

    val traySupported = remember { runCatching { java.awt.SystemTray.isSupported() }.getOrDefault(false) }
    val trayState = rememberTrayState()
    var autoPowerOff by remember { mutableStateOf(false) }
    var isVisible by remember { mutableStateOf(true) }
    val windowState = rememberWindowState(width = 1280.dp, height = 820.dp)
    val activeProfile = config.profiles.firstOrNull { it.id == config.activeProfileId } ?: config.profiles.firstOrNull()

    // Reset Auto-OFF při přepnutí profilu
    LaunchedEffect(activeProfile?.id) {
        autoPowerOff = false
    }

    // Připojení k Moonrakeru a PowerControlleru
    LaunchedEffect(activeProfile?.id, activeProfile?.effectiveEndpoint(), activeProfile?.remoteToken, config.mqttConfig) {
        if (activeProfile != null) {
            moonraker.setRemoteToken(if (activeProfile.useRemote) activeProfile.remoteToken else "")
            val ep = activeProfile.effectiveEndpoint()
            if (ep.isNotBlank()) moonraker.connect(ep) else moonraker.disconnect()
            powerController.configure(activeProfile, config.mqttConfig)
        } else {
            moonraker.disconnect()
            powerController.stop()
        }
    }

    // Automatické přepínání LAN / Cloudflare pokud je zapnuté
    val currentConfig by rememberUpdatedState(config)
    val currentActive by rememberUpdatedState(activeProfile)
    LaunchedEffect(activeProfile?.id, config.autoSwitchLanCf) {
        if (config.autoSwitchLanCf && activeProfile != null && activeProfile.remoteUrl.isNotBlank() && activeProfile.host.isNotBlank()) {
            while (isActive) {
                val prof = currentActive ?: break
                val lanOk = withContext(Dispatchers.IO) {
                    isLanReachable(prof.host, prof.port)
                }
                val desiredRemote = !lanOk
                if (prof.useRemote != desiredRemote) {
                    val updated = prof.copy(useRemote = desiredRemote)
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
            val strings = resolveStrings(config.language)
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
    LaunchedEffect(autoPowerOff, printerState, powerState, config.language) {
        val now = System.currentTimeMillis()
        val strings = resolveStrings(config.language)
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

    if (traySupported) {
        Tray(
            state = trayState,
            icon = ColorPainter(if (printerState.connected) Color(0xFF34D399) else Color(0xFF9CA3AF)),
            tooltip = trayTooltip,
            onAction = { isVisible = true },
            menu = {
                Item("Otevřít KlipperControl", onClick = { isVisible = true })
                Separator()
                Item("Ukončit", onClick = {
                    moonraker.disconnect()
                    powerController.stop()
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
                    exitApplication()
                }
            },
            state = windowState,
            title = "KlipperControl — ${activeProfile?.name ?: "Desktop"}"
        ) {
            val strings = remember(config.language) { resolveStrings(config.language) }
            CompositionLocalProvider(LocalStrings provides strings) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    DesktopAppRoot(
                        config = config,
                        activeProfile = activeProfile,
                        state = printerState,
                        power = powerState,
                        autoPowerOff = autoPowerOff,
                        onToggleAutoPowerOff = { autoPowerOff = it },
                        moonraker = moonraker,
                        powerController = powerController,
                        onUpdateConfig = { newCfg ->
                            config = newCfg
                            DesktopConfigStore.save(newCfg)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopAppRoot(
    config: DesktopConfig,
    activeProfile: PrinterProfile?,
    state: PrinterState,
    power: PowerState,
    autoPowerOff: Boolean,
    onToggleAutoPowerOff: (Boolean) -> Unit,
    moonraker: MoonrakerClient,
    powerController: PowerController,
    onUpdateConfig: (DesktopConfig) -> Unit
) {
    val s = LocalStrings.current
    var selectedTab by remember { mutableStateOf(0) }
    val cameraState = remember { DesktopCameraState() }
    val guiCam = remember(state.webcams) { state.webcams.firstOrNull { it.isRemoteScreen } }

    LaunchedEffect(state.hasExtendedFw) {
        if (!state.hasExtendedFw && selectedTab == 7) {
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
        if (state.hasExtendedFw) {
            add(NavItem(7, Icons.Default.Info, s.tabFw))
        }
        add(NavItem(5, Icons.Default.History, s.printHistoryTitle))
        add(NavItem(6, Icons.Default.Settings, s.tabSettings))
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(modifier = Modifier.fillMaxHeight()) {
                Spacer(Modifier.height(8.dp))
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
                        activeProfile = activeProfile,
                        state = state,
                        power = power,
                        autoPowerOff = autoPowerOff,
                        onToggleAutoPowerOff = onToggleAutoPowerOff,
                        cameraState = cameraState,
                        moonraker = moonraker,
                        powerController = powerController,
                        onUpdateConfig = onUpdateConfig
                    )
                    1 -> key(activeProfile?.id) {
                        DesktopFilesTab(
                            moonraker = moonraker,
                            connected = state.connected,
                            profileId = activeProfile?.id.orEmpty(),
                            onPrintStarted = { selectedTab = 0 },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    2 -> DesktopControlTab(
                        state = state,
                        moonraker = moonraker,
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
                        activeProfile = activeProfile,
                        moonraker = moonraker,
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
    activeProfile: PrinterProfile?,
    state: PrinterState,
    power: PowerState,
    autoPowerOff: Boolean,
    onToggleAutoPowerOff: (Boolean) -> Unit,
    cameraState: DesktopCameraState,
    moonraker: MoonrakerClient,
    powerController: PowerController,
    onUpdateConfig: (DesktopConfig) -> Unit
) {
    val s = LocalStrings.current
    val filamentSlots by DesktopFilamentStore.slots.collectAsState()
    var tempTargetDialog by remember { mutableStateOf<Pair<String, Double>?>(null) }
    var showExcludeDialog by remember { mutableStateOf(false) }
    var showFleetDialog by remember { mutableStateOf(false) }
    var showKlipperErrorDialog by remember { mutableStateOf(false) }
    var showPidDialog by remember { mutableStateOf(false) }
    var showPowerOffConfirm by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }

    Row(modifier = Modifier.fillMaxSize()) {
        // Levý sloupec
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hlavička: dropdown tiskárny + LAN/CF + Flotila + Status + Power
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
                                            Text("${p.host}:${p.port}", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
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
                    if (activeProfile != null && activeProfile.remoteUrl.isNotBlank()) {
                        FilterChip(
                            selected = activeProfile.useRemote,
                            onClick = {
                                val updated = activeProfile.copy(useRemote = !activeProfile.useRemote)
                                val newProfiles = config.profiles.map { if (it.id == updated.id) updated else it }
                                onUpdateConfig(config.copy(profiles = newProfiles))
                            },
                            label = { Text(if (activeProfile.useRemote) "CF" else "LAN") }
                        )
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

            // Power karta (Shelly/MQTT) + Auto-OFF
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

            // Kamera (přirozená výška 16:9 + tlačítka)
            DesktopCameraPanel(
                webcams = state.webcams,
                activeProfile = activeProfile,
                snapshotIntervalMs = config.snapshotIntervalMs,
                cameraState = cameraState,
                modifier = Modifier.fillMaxWidth()
            )

            // Průběh tisku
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
                    OutlinedButton(
                        onClick = { showExcludeDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val countText = if (state.excludeObjects.isNotEmpty()) " (${state.excludeObjects.size})" else ""
                        Text("${s.excludeBtn}$countText")
                    }
                    Button(
                        onClick = { moonraker.emergencyStop() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("EMERGENCY STOP") }
                }
            }

            // Live tuning (PrintStats)
            DesktopPrintStatsAndTuningCard(state, moonraker)

            // Quick akce
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.quickActionsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    val isPrinting = state.printState == "printing"
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = !isPrinting, onClick = { moonraker.home() }, modifier = Modifier.weight(1f)) { Text("Home (G28)", maxLines = 1) }
                        OutlinedButton(enabled = !isPrinting, onClick = { moonraker.bedMeshCalibrate() }, modifier = Modifier.weight(1f)) { Text("Bed Mesh", maxLines = 1) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = !isPrinting, onClick = { moonraker.sendGcode("PROBE_EDDY_NG_TAP") }, modifier = Modifier.weight(1f)) { Text("EDDYng Tap", maxLines = 1) }
                        OutlinedButton(enabled = !isPrinting, onClick = { showPidDialog = true }, modifier = Modifier.weight(1f)) { Text(s.pidTuningTitle, maxLines = 1) }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.toolheads.size > 1) {
                            OutlinedButton(enabled = !isPrinting, onClick = { moonraker.detachToolhead() }, modifier = Modifier.weight(1f)) { Text(s.detachHead, maxLines = 1) }
                        }
                        OutlinedButton(enabled = !isPrinting, onClick = { moonraker.motorsOff() }, modifier = Modifier.weight(1f)) { Text(s.motorsOffAction, maxLines = 1) }
                        FilledTonalButton(enabled = !isPrinting, onClick = { moonraker.saveConfig() }, modifier = Modifier.weight(1f)) { Text("SAVE_CONFIG", maxLines = 1) }
                    }
                }
            }
        }

        // Pravý sloupec
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DesktopTemperatureChartCard(state)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(s.printHeadsHint, style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { moonraker.cooldownAll() }) { Text(s.cooldownAll) }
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

            DesktopSensorsAndFansSection(state, moonraker)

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
    }

    // --- Dialogy ---

    tempTargetDialog?.let { (heater, currentTarget) ->
        var input by remember { mutableStateOf(currentTarget.toInt().toString()) }
        AlertDialog(
            onDismissRequest = { tempTargetDialog = null },
            title = { Text("$heater — ${s.targetTemp}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it.filter { c -> c.isDigit() } },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 60, 210, 240).forEach { preset ->
                            AssistChip(onClick = { input = preset.toString() }, label = { Text("$preset°") })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val t = input.toIntOrNull() ?: 0
                    if (heater == "heater_bed") moonraker.setBedTemp(t) else moonraker.setToolheadTemp(heater, t)
                    tempTargetDialog = null
                }) { Text(s.set) }
            },
            dismissButton = { TextButton(onClick = { tempTargetDialog = null }) { Text(s.cancel) } }
        )
    }

    if (showExcludeDialog) {
        DesktopExcludeObjectDialog(state = state, moonraker = moonraker, onDismiss = { showExcludeDialog = false })
    }

    if (showFleetDialog) {
        DesktopFleetDialog(
            profiles = config.profiles,
            activeProfileId = config.activeProfileId,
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

    if (showPidDialog) {
        val heaterOptions = buildList {
            state.toolheads.forEach { add(it.objectName to "${it.label} (${it.objectName})") }
            add("heater_bed" to "${s.bedLabel} (heater_bed)")
        }
        var selectedHeater by remember { mutableStateOf(heaterOptions.first().first) }
        var targetInput by remember(selectedHeater) {
            mutableStateOf(if (selectedHeater == "heater_bed") "60" else "210")
        }

        AlertDialog(
            onDismissRequest = { showPidDialog = false },
            title = { Text(s.pidTuningTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        heaterOptions.forEach { (obj, label) ->
                            FilterChip(selected = selectedHeater == obj, onClick = { selectedHeater = obj }, label = { Text(label) })
                        }
                    }
                    OutlinedTextField(
                        value = targetInput,
                        onValueChange = { targetInput = it.filter { c -> c.isDigit() } },
                        label = { Text(s.targetTemp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(s.pidSaveHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val temp = targetInput.toIntOrNull() ?: 210
                    moonraker.pidCalibrate(selectedHeater, temp)
                    showPidDialog = false
                }) { Text(s.send) }
            },
            dismissButton = { TextButton(onClick = { showPidDialog = false }) { Text(s.cancel) } }
        )
    }
}
