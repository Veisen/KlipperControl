package cz.klipper.klippercontrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import java.util.Locale

internal fun dashboardCardLabel(id: String, s: AppStrings): String = when (id) {
    DashboardCardIds.CAMERA -> s.cardCamera
    DashboardCardIds.PRINT_STATUS -> s.cardPrintStatus
    DashboardCardIds.HEADS_BED -> s.cardHeadsBed
    DashboardCardIds.POWER -> s.cardPower
    DashboardCardIds.TEMP_CHART -> s.cardTempChart
    DashboardCardIds.TUNING -> s.cardTuning
    DashboardCardIds.SENSORS -> s.cardSensors
    DashboardCardIds.QUICK_ACTIONS -> s.cardQuickActions
    DashboardCardIds.CONSOLE -> s.cardConsole
    else -> id
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopSettingsTab(
    config: DesktopConfig,
    customLanguagePacks: List<CustomLanguagePack>,
    onReloadLanguagePacks: () -> Unit,
    plugins: List<PrinterPlugin>,
    onReloadPlugins: () -> Unit,
    activeProfile: PrinterProfile?,
    moonraker: MoonrakerClient,
    snapmakerAccount: SnapmakerCloudAccount,
    connected: Boolean,
    statusText: String,
    onUpdateConfig: (DesktopConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val f = rememberDesktopPrinterToolsStrings()
    val scope = rememberCoroutineScope()
    var editingProfile by remember { mutableStateOf<PrinterProfile?>(null) }
    var energySettings by remember(config.languageCode) { mutableStateOf(DesktopEnergyTracker.loadSettings(config.language)) }
    var showEnergyDialog by remember { mutableStateOf(false) }
    var showSystemUpdatesDialog by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var snapmakerSessionVersion by remember { mutableIntStateOf(0) }
    val snapmakerSession = remember(snapmakerSessionVersion) { snapmakerAccount.currentSession() }

    val printersCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.connectionSettings, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FilledTonalButton(onClick = {
                        editingProfile = PrinterProfile(
                            id = "p_${System.currentTimeMillis()}",
                            name = "",
                            host = "",
                            port = "7125"
                        )
                    }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(s.addPrinter)
                    }
                }

                Text("${s.status}: $statusText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    config.profiles.forEach { p ->
                        val isActive = p.id == activeProfile?.id
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                onUpdateConfig(config.copy(activeProfileId = p.id))
                            },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                else
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            ),
                            border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = p.name,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else Color.Unspecified
                                        )
                                        if (isActive && connected) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                        Text(
                                            text = if (p.isSnapmakerCloud) {
                                                "Snapmaker Cloud • ${p.snapmakerDeviceName.ifBlank { p.snapmakerSn }}"
                                            } else {
                                                p.effectiveEndpoint().ifBlank { "${p.host}:${p.port}" }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                }
                                Row {
                                    IconButton(onClick = { editingProfile = p }) {
                                        Icon(Icons.Default.Edit, contentDescription = null)
                                    }
                                    IconButton(onClick = {
                                        val newProfiles = config.profiles.filterNot { it.id == p.id }
                                        val newActive = if (p.id == config.activeProfileId) {
                                            newProfiles.firstOrNull()?.id.orEmpty()
                                        } else {
                                            config.activeProfileId
                                        }
                                        onUpdateConfig(config.copy(profiles = newProfiles, activeProfileId = newActive))
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val mqttCard: @Composable () -> Unit = {
        var mHost by remember(config.mqttConfig) { mutableStateOf(config.mqttConfig.host) }
        var mPort by remember(config.mqttConfig) { mutableStateOf(config.mqttConfig.port) }
        var mUser by remember(config.mqttConfig) { mutableStateOf(config.mqttConfig.user) }
        var mPass by remember(config.mqttConfig) { mutableStateOf(config.mqttConfig.pass) }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.mqttBrokerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = mHost, onValueChange = { mHost = it }, label = { Text(s.mqttBrokerIp) }, singleLine = true, modifier = Modifier.weight(2f))
                    OutlinedTextField(value = mPort, onValueChange = { mPort = it }, label = { Text(s.mqttPort) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(value = mUser, onValueChange = { mUser = it }, label = { Text(s.mqttUser) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = mPass, onValueChange = { mPass = it }, label = { Text(s.mqttPass) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Button(
                    onClick = { onUpdateConfig(config.copy(mqttConfig = MqttConfig(mHost, mPort, mUser, mPass))) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(s.saveMqtt) }
            }
        }
    }

    val printerSystemCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.printerSystem, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { moonraker.restartKlipper() }, modifier = Modifier.weight(1f)) { Text(s.restartKlipper) }
                    OutlinedButton(onClick = { moonraker.firmwareRestart() }, modifier = Modifier.weight(1f)) { Text(s.fwRestart) }
                }
                FilledTonalButton(
                    onClick = { showSystemUpdatesDialog = true },
                    enabled = connected,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(f.systemAndUpdatesBtn)
                }
                Button(
                    onClick = { moonraker.rebootHost() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(s.rebootPrinter) }
            }
        }
    }

    val appCard: @Composable () -> Unit = {
        val autoWatts = remember(activeProfile?.id, energySettings) {
            DesktopEnergyTracker.calculateAutoAvgWatts(activeProfile?.id.orEmpty())
        }
        val shownWatts = autoWatts ?: energySettings.estimatedAvgWatts
        val wattsSuffix = if (autoWatts != null) " W (Shelly / MQTT)" else " W"
        val isCsLang = s.tabPrinter == "Tiskárna"

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.appSectionTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                // Vzhled / Téma aplikace
                Text(if (isCsLang) "Vzhled aplikace (Téma)" else "Appearance (Theme)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                DesktopThemePreset.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { preset ->
                            val selected = DesktopThemePreset.fromId(config.themeId) == preset
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateConfig(config.copy(themeId = preset.id)) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color((preset.swatchHex and 0xFFFFFFL) or 0xFF000000L))
                                    )
                                },
                                label = { Text(if (isCsLang) preset.labelCs else preset.labelEn, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }

                HorizontalDivider()

                // Automatické přepínání LAN / Cloudflare
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.autoSwitchLanCfTitle, fontWeight = FontWeight.Bold)
                        Text(
                            s.autoSwitchLanCfDesc,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            s.autoLanCfSnapmakerNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.autoSwitchLanCf,
                        onCheckedChange = { enabled ->
                            onUpdateConfig(config.copy(autoSwitchLanCf = enabled))
                        }
                    )
                }

                HorizontalDivider()

                // Interval obnovy snapshotu
                Text(s.snapshotIntervalLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(500L to "0.5 s", 1000L to "1 s", 2000L to "2 s", 5000L to "5 s").forEach { (ms, label) ->
                        FilterChip(
                            selected = config.snapshotIntervalMs == ms,
                            onClick = { onUpdateConfig(config.copy(snapshotIntervalMs = ms)) },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(s.mjpegFpsLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DesktopMjpegFpsPresets.forEach { fps ->
                        FilterChip(
                            selected = config.mjpegFps == fps,
                            onClick = { onUpdateConfig(config.copy(mjpegFps = fps)) },
                            label = { Text(if (fps == 0) s.mjpegFpsAuto else "$fps") }
                        )
                    }
                }

                Text(s.cfCamModeLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = config.cfCamMode != "snapshot",
                        onClick = { onUpdateConfig(config.copy(cfCamMode = "mjpeg")) },
                        label = { Text(s.cfCamModeMjpeg, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = config.cfCamMode == "snapshot",
                        onClick = { onUpdateConfig(config.copy(cfCamMode = "snapshot")) },
                        label = { Text(s.cfCamModeSnapshot, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider()

                // Energie
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.energyPriceTitle, fontWeight = FontWeight.Bold)
                        Text(
                            String.format(Locale.US, "%.2f %s/kWh • %.0f%s", energySettings.pricePerKwh, energySettings.currency, shownWatts, wattsSuffix),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { showEnergyDialog = true }) { Text(s.set) }
                }

                HorizontalDivider()

                // Jazyk
                Text(s.languageLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                AppLanguage.entries.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { lang ->
                            val hasOverride = customLanguagePacks.any { it.code.equals(lang.code, ignoreCase = true) }
                            val label = if (hasOverride) "${lang.label} (+JSON)" else lang.label
                            FilterChip(
                                selected = config.languageCode.equals(lang.code, ignoreCase = true),
                                onClick = { onUpdateConfig(config.copy(languageCode = lang.code)) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
                val builtInCodes = remember { AppLanguage.entries.map { it.code.lowercase() }.toSet() }
                val extraPacks = customLanguagePacks.filter { it.code.lowercase() !in builtInCodes }
                if (extraPacks.isNotEmpty()) {
                    extraPacks.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { pack ->
                                FilterChip(
                                    selected = config.languageCode.equals(pack.code, ignoreCase = true),
                                    onClick = { onUpdateConfig(config.copy(languageCode = pack.code)) },
                                    label = { Text("${pack.name} (${pack.code}.json)", maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(2 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val fd = FileDialog(null as Frame?, s.exportLangTemplateDialogTitle, FileDialog.SAVE)
                            fd.file = "klippercontrol-lang-en.json"
                            fd.isVisible = true
                            if (fd.directory != null && fd.file != null) {
                                try {
                                    val template = LanguagePackHelper.buildTemplateJson(
                                        baseCode = "en",
                                        customPacks = customLanguagePacks,
                                        extraDefaults = desktopPrinterToolsDefaultStringsMap(isCzech = false)
                                    )
                                    File(fd.directory, fd.file).writeText(template, Charsets.UTF_8)
                                    statusBanner = s.backupExportSuccess
                                } catch (e: Exception) {
                                    statusBanner = "${s.errorPrefix}: ${e.message}"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(s.jsonTemplateBtn) }

                    OutlinedButton(
                        onClick = {
                            val fd = FileDialog(null as Frame?, s.importLangJsonDialogTitle, FileDialog.LOAD)
                            fd.file = "*.json"
                            fd.isVisible = true
                            if (fd.directory != null && fd.file != null) {
                                val file = File(fd.directory, fd.file)
                                DesktopLanguageStore.savePack(file.readText(Charsets.UTF_8), file.nameWithoutExtension)
                                    .onSuccess { pack ->
                                        onReloadLanguagePacks()
                                        onUpdateConfig(config.copy(languageCode = pack.code))
                                        statusBanner = "${pack.name} (${pack.fileName})"
                                    }
                                    .onFailure { err ->
                                        statusBanner = "${s.errorPrefix}: ${err.message}"
                                    }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(s.loadLangJsonBtn) }
                }
                if (customLanguagePacks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        customLanguagePacks.forEach { pack ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${pack.name} (${pack.fileName}) • ${pack.strings.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = {
                                    DesktopLanguageStore.deletePack(pack.code)
                                    onReloadLanguagePacks()
                                    if (config.languageCode.equals(pack.code, ignoreCase = true)) {
                                        onUpdateConfig(config.copy(languageCode = AppLanguage.AUTO.code))
                                    }
                                }) {
                                    Text(s.deleteAction, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Záloha
                Text(s.backupSectionTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val fd = FileDialog(null as Frame?, s.exportBackupDialogTitle, FileDialog.SAVE)
                            fd.file = "klipper_control_backup.json"
                            fd.isVisible = true
                            if (fd.directory != null && fd.file != null) {
                                try {
                                    val json = DesktopConfigStore.exportBackupJson(config)
                                    File(fd.directory, fd.file).writeText(json)
                                    statusBanner = s.backupExportSuccess
                                } catch (e: Exception) {
                                    statusBanner = "${s.errorPrefix}: ${e.message}"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(s.exportJson) }

                    Button(
                        onClick = {
                            val fd = FileDialog(null as Frame?, s.importBackupDialogTitle, FileDialog.LOAD)
                            fd.file = "*.json"
                            fd.isVisible = true
                            if (fd.directory != null && fd.file != null) {
                                val text = File(fd.directory, fd.file).readText()
                                DesktopConfigStore.importBackupJson(text)
                                    .onSuccess { imported ->
                                        snapmakerAccount.reloadFromDisk()
                                        snapmakerSessionVersion++
                                        onReloadLanguagePacks()
                                        onReloadPlugins()
                                        onUpdateConfig(imported)
                                        energySettings = DesktopEnergyTracker.loadSettings(imported.language)
                                        statusBanner = "${s.backupImportSuccess} (${imported.profiles.size})"
                                    }
                                    .onFailure { err ->
                                        statusBanner = "${s.errorPrefix}: ${err.message}"
                                    }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(s.importJson) }
                }

                statusBanner?.let { msg ->
                    Text(msg, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    val snapmakerCloudCard: @Composable () -> Unit = {
        var region by remember(snapmakerSession?.region) {
            mutableStateOf(snapmakerSession?.region ?: "global")
        }
        var authMode by remember { mutableStateOf("password") }
        var smEmail by remember(snapmakerSession?.email) { mutableStateOf(snapmakerSession?.email.orEmpty()) }
        var smPassword by remember { mutableStateOf("") }
        var smCode by remember { mutableStateOf("") }
        var smWebToken by remember { mutableStateOf("") }
        var smDevices by remember { mutableStateOf<List<SnapmakerDevice>>(emptyList()) }
        var smBusy by remember { mutableStateOf(false) }
        var smMsg by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(snapmakerSession?.accessToken) {
            if (snapmakerSession != null) {
                runCatching {
                    withContext(Dispatchers.IO) { snapmakerAccount.devices() }
                }.onSuccess { smDevices = it }
            } else {
                smDevices = emptyList()
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.snapmakerCloudTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    AssistChip(
                        onClick = {},
                        label = {
                            Text(
                                if (snapmakerSession != null) "${s.snapmakerSignedIn}: ${snapmakerSession.email}"
                                else s.snapmakerSignedOut,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (snapmakerSession != null) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    )
                }

                Text(
                    s.snapmakerCloudDesc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(s.snapmakerRegionLabel, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = region == "global",
                        onClick = { region = "global" },
                        label = { Text(s.snapmakerRegionGlobal, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = region == "cn",
                        onClick = { region = "cn" },
                        label = { Text(s.snapmakerRegionCn, maxLines = 1) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (snapmakerSession == null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = authMode == "password",
                            onClick = { authMode = "password" },
                            label = { Text(s.snapmakerAuthPassword) }
                        )
                        FilterChip(
                            selected = authMode == "code",
                            onClick = { authMode = "code" },
                            label = { Text(s.snapmakerAuthCode) }
                        )
                        FilterChip(
                            selected = authMode == "token",
                            onClick = { authMode = "token" },
                            label = { Text(s.snapmakerAuthToken) }
                        )
                    }

                    when (authMode) {
                        "password" -> {
                            OutlinedTextField(
                                value = smEmail,
                                onValueChange = { smEmail = it },
                                label = { Text(s.snapmakerEmailLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = smPassword,
                                onValueChange = { smPassword = it },
                                label = { Text(s.snapmakerPasswordLabel) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        "code" -> {
                            Text(s.snapmakerCodeHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(
                                value = smEmail,
                                onValueChange = { smEmail = it },
                                label = { Text(s.snapmakerEmailLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = smCode,
                                    onValueChange = { smCode = it },
                                    label = { Text(s.snapmakerCodeLabel) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    enabled = !smBusy,
                                    onClick = {
                                        smBusy = true
                                        smMsg = null
                                        scope.launch {
                                            val res = withContext(Dispatchers.IO) {
                                                runCatching { snapmakerAccount.sendVerificationCode(smEmail, region) }
                                            }
                                            smBusy = false
                                            smMsg = res.fold(
                                                onSuccess = { s.snapmakerCodeSent },
                                                onFailure = { "${s.errorPrefix}: ${it.message}" }
                                            )
                                        }
                                    }
                                ) { Text(s.snapmakerSendCode) }
                            }
                        }
                        else -> {
                            Text(s.snapmakerTokenHint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(
                                onClick = {
                                    val url = SnapmakerCloudAccount.REGIONS[region]?.webLoginUrl
                                        ?: "https://id.snapmaker.com?from=orca"
                                    runCatching {
                                        if (Desktop.isDesktopSupported()) {
                                            Desktop.getDesktop().browse(URI(url))
                                        }
                                    }.onFailure { smMsg = url }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(s.snapmakerOpenWebLogin) }
                            OutlinedTextField(
                                value = smWebToken,
                                onValueChange = { smWebToken = it },
                                label = { Text(s.snapmakerWebTokenLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Button(
                        enabled = !smBusy,
                        onClick = {
                            smBusy = true
                            smMsg = null
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    runCatching {
                                        when (authMode) {
                                            "password" -> snapmakerAccount.signInPassword(smEmail, smPassword, region)
                                            "code" -> snapmakerAccount.signInCode(smEmail, smCode, region)
                                            else -> snapmakerAccount.signInWebToken(smWebToken, region)
                                        }
                                        snapmakerAccount.devices()
                                    }
                                }
                                smBusy = false
                                res.onSuccess { devs ->
                                    smPassword = ""
                                    smCode = ""
                                    smWebToken = ""
                                    smDevices = devs
                                    snapmakerSessionVersion++
                                    smMsg = "${s.snapmakerSignedIn}: ${snapmakerAccount.currentSession()?.email.orEmpty()}"
                                }.onFailure { err ->
                                    smMsg = "${s.errorPrefix}: ${err.message}"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(s.snapmakerLoginBtn) }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            enabled = !smBusy,
                            onClick = {
                                smBusy = true
                                smMsg = null
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) { runCatching { snapmakerAccount.devices() } }
                                    smBusy = false
                                    res.onSuccess { devs ->
                                        smDevices = devs
                                        if (devs.isEmpty()) smMsg = s.snapmakerNoDevices
                                    }.onFailure { err ->
                                        smMsg = "${s.errorPrefix}: ${err.message}"
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(s.snapmakerRefreshDevices) }

                        OutlinedButton(
                            enabled = !smBusy,
                            onClick = {
                                snapmakerAccount.signOut()
                                smDevices = emptyList()
                                snapmakerSessionVersion++
                                smMsg = s.snapmakerSignedOut
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(s.snapmakerLogoutBtn) }
                    }

                    Text(s.snapmakerDevicesTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (smDevices.isEmpty()) {
                        Text(s.snapmakerNoDevices, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            smDevices.forEach { dev ->
                                val isBound = activeProfile?.snapmakerSn.equals(dev.sn, ignoreCase = true)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    ),
                                    border = if (isBound && activeProfile?.isSnapmakerCloud == true) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${dev.name} ${if (dev.online) "• ${s.online}" else "• ${s.offline}"}",
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                "${dev.sn}${if (dev.model.isNotBlank()) " • ${dev.model}" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                val target = activeProfile
                                                if (target != null) {
                                                    val updated = target.copy(
                                                        snapmakerSn = dev.sn,
                                                        snapmakerDeviceId = dev.id,
                                                        snapmakerDeviceName = dev.name
                                                    ).withConnectionMode(PrinterConnectionMode.SNAPMAKER_CLOUD)
                                                    onUpdateConfig(
                                                        config.copy(
                                                            profiles = config.profiles.map { if (it.id == updated.id) updated else it },
                                                            activeProfileId = updated.id
                                                        )
                                                    )
                                                } else {
                                                    val created = PrinterProfile(
                                                        id = "p_${System.currentTimeMillis()}",
                                                        name = dev.name.ifBlank { "Snapmaker U1" },
                                                        host = "",
                                                        port = "7125",
                                                        connectionMode = PrinterConnectionMode.SNAPMAKER_CLOUD,
                                                        snapmakerSn = dev.sn,
                                                        snapmakerDeviceId = dev.id,
                                                        snapmakerDeviceName = dev.name
                                                    )
                                                    onUpdateConfig(
                                                        config.copy(
                                                            profiles = config.profiles + created,
                                                            activeProfileId = created.id
                                                        )
                                                    )
                                                }
                                                smMsg = "${s.snapmakerBoundToast}: ${dev.name}"
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text(s.snapmakerBindBtn, style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                            }
                        }
                    }
                }

                if (smBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                smMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
            }
        }
    }

    val dashboardLayoutCard: @Composable () -> Unit = {
        val cards = remember(config.dashboardCards) { normalizeDashboardCards(config.dashboardCards) }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.dashboardLayoutTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { onUpdateConfig(config.copy(dashboardCards = defaultDashboardCards())) }) {
                        Text(s.resetDefault)
                    }
                }
                Text(
                    s.dashboardLayoutDesc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cards.forEachIndexed { idx, card ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        val mutable = cards.toMutableList()
                                        val tmp = mutable[idx - 1]
                                        mutable[idx - 1] = mutable[idx]
                                        mutable[idx] = tmp
                                        onUpdateConfig(config.copy(dashboardCards = mutable))
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = null)
                                }
                                IconButton(
                                    enabled = idx < cards.lastIndex,
                                    onClick = {
                                        val mutable = cards.toMutableList()
                                        val tmp = mutable[idx + 1]
                                        mutable[idx + 1] = mutable[idx]
                                        mutable[idx] = tmp
                                        onUpdateConfig(config.copy(dashboardCards = mutable))
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                                }
                                Text(
                                    text = dashboardCardLabel(card.id, s),
                                    modifier = Modifier.weight(1f),
                                    fontWeight = if (card.enabled) FontWeight.Medium else FontWeight.Normal,
                                    color = if (card.enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Switch(
                                    checked = card.enabled,
                                    onCheckedChange = { enabled ->
                                        val updated = cards.map { if (it.id == card.id) it.copy(enabled = enabled) else it }
                                        onUpdateConfig(config.copy(dashboardCards = updated))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val pluginsCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.pluginsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    s.pluginsDesc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val fd = FileDialog(null as Frame?, s.samplePluginBtn, FileDialog.SAVE)
                            fd.file = "klippercontrol-sample-plugin.json"
                            fd.isVisible = true
                            if (fd.directory != null && fd.file != null) {
                                try {
                                    File(fd.directory, fd.file).writeText(PluginJsonHelper.samplePluginJson(), Charsets.UTF_8)
                                    statusBanner = s.backupExportSuccess
                                } catch (e: Exception) {
                                    statusBanner = "${s.errorPrefix}: ${e.message}"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(s.samplePluginBtn, maxLines = 1) }

                    Button(
                        onClick = {
                            val fd = FileDialog(null as Frame?, s.installPluginBtn, FileDialog.LOAD)
                            fd.file = "*.json"
                            fd.isVisible = true
                            if (fd.directory != null && fd.file != null) {
                                val file = File(fd.directory, fd.file)
                                DesktopPluginStore.savePlugin(file.readText(Charsets.UTF_8), file.nameWithoutExtension)
                                    .onSuccess { plugin ->
                                        onReloadPlugins()
                                        statusBanner = "${s.pluginSaved}: ${plugin.name}"
                                    }
                                    .onFailure { err ->
                                        statusBanner = "${s.pluginLoadError}: ${err.message}"
                                    }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(s.installPluginBtn, maxLines = 1) }
                }

                if (plugins.isEmpty()) {
                    Text(
                        s.noPluginsInstalled,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        plugins.forEach { plugin ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${plugin.name} v${plugin.version}", fontWeight = FontWeight.Bold)
                                        Text(
                                            plugin.description.ifBlank { "${plugin.id}.json" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = plugin.enabled,
                                        onCheckedChange = { enabled ->
                                            DesktopPluginStore.setPluginEnabled(plugin.id, enabled)
                                            onReloadPlugins()
                                        }
                                    )
                                    TextButton(onClick = {
                                        DesktopPluginStore.deletePlugin(plugin.id)
                                        onReloadPlugins()
                                        statusBanner = s.pluginDeleted
                                    }) {
                                        Text(s.deleteAction, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    Row(
        modifier = modifier.fillMaxSize().padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            printersCard()
            snapmakerCloudCard()
            mqttCard()
            dashboardLayoutCard()
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            printerSystemCard()
            appCard()
            pluginsCard()
        }
    }

    // Dialog pro úpravu profilu
    editingProfile?.let { prof ->
        var editName by remember(prof.id) { mutableStateOf(prof.name) }
        var editHost by remember(prof.id) { mutableStateOf(prof.host) }
        var editPort by remember(prof.id) { mutableStateOf(prof.port) }
        var editCam by remember(prof.id) { mutableStateOf(prof.fallbackCamUrl) }
        var editMode by remember(prof.id) { mutableStateOf(prof.fallbackCamMode) }
        var editPowerMode by remember(prof.id) { mutableStateOf(prof.powerMode) }
        var editShelly by remember(prof.id) { mutableStateOf(prof.shellyHost) }
        var editMqttPrefix by remember(prof.id) { mutableStateOf(prof.mqttPrefix) }
        var editRemoteUrl by remember(prof.id) { mutableStateOf(prof.remoteUrl) }
        var editConnMode by remember(prof.id) { mutableStateOf(prof.connectionMode) }
        var editRemoteToken by remember(prof.id) { mutableStateOf(prof.remoteToken) }
        var editShellyRemoteUrl by remember(prof.id) { mutableStateOf(prof.shellyRemoteUrl) }
        var editSnapmakerSn by remember(prof.id) { mutableStateOf(prof.snapmakerSn) }
        var editSnapmakerDeviceId by remember(prof.id) { mutableStateOf(prof.snapmakerDeviceId) }
        var editSnapmakerDeviceName by remember(prof.id) { mutableStateOf(prof.snapmakerDeviceName) }
        var editDryerHost by remember(prof.id) { mutableStateOf(prof.dryerHost) }
        var editDryerRemoteUrl by remember(prof.id) { mutableStateOf(prof.dryerRemoteUrl) }
        var dialogError by remember(prof.id) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { editingProfile = null },
            title = { Text(prof.name.ifBlank { s.newPrinter }) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text(s.printerName) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text(s.connectionModeLabel, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = editConnMode == PrinterConnectionMode.LAN,
                            onClick = { editConnMode = PrinterConnectionMode.LAN },
                            label = { Text(s.connectionModeLan) }
                        )
                        FilterChip(
                            selected = editConnMode == PrinterConnectionMode.CF,
                            onClick = { editConnMode = PrinterConnectionMode.CF },
                            label = { Text(s.connectionModeCf) }
                        )
                        FilterChip(
                            selected = editConnMode == PrinterConnectionMode.SNAPMAKER_CLOUD,
                            onClick = { editConnMode = PrinterConnectionMode.SNAPMAKER_CLOUD },
                            label = { Text(s.connectionModeSnapmaker) }
                        )
                    }
                    OutlinedTextField(value = editHost, onValueChange = { editHost = it }, label = { Text(s.printerIp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editPort, onValueChange = { editPort = it }, label = { Text(s.moonrakerPort) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editRemoteUrl, onValueChange = { editRemoteUrl = it }, label = { Text(s.remoteUrlHint) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editRemoteToken, onValueChange = { editRemoteToken = it }, label = { Text(s.remoteTokenHint) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editSnapmakerSn, onValueChange = { editSnapmakerSn = it }, label = { Text(s.snapmakerSnLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editSnapmakerDeviceId, onValueChange = { editSnapmakerDeviceId = it }, label = { Text(s.snapmakerDeviceIdLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editSnapmakerDeviceName, onValueChange = { editSnapmakerDeviceName = it }, label = { Text(s.snapmakerDeviceNameLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editCam, onValueChange = { editCam = it }, label = { Text("${s.webrtcUrl} (${s.optionalSuffix})") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(selected = editMode == WebRtcMode.CAMERA_STREAMER, onClick = { editMode = WebRtcMode.CAMERA_STREAMER }, label = { Text("Crowsnest") })
                        FilterChip(selected = editMode == WebRtcMode.WHEP, onClick = { editMode = WebRtcMode.WHEP }, label = { Text("WHEP / go2rtc") })
                        FilterChip(selected = editMode == WebRtcMode.GO2RTC_WS, onClick = { editMode = WebRtcMode.GO2RTC_WS }, label = { Text("go2rtc WS") })
                        FilterChip(selected = editMode == WebRtcMode.JANUS, onClick = { editMode = WebRtcMode.JANUS }, label = { Text("Janus") })
                        FilterChip(selected = editMode == WebRtcMode.UV4L, onClick = { editMode = WebRtcMode.UV4L }, label = { Text("UV4L") })
                    }
                    HorizontalDivider()
                    Text(s.powerSectionTitle, style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = editPowerMode == PowerMode.NONE, onClick = { editPowerMode = PowerMode.NONE }, label = { Text(s.powerNone) })
                        FilterChip(selected = editPowerMode == PowerMode.SHELLY_HTTP, onClick = { editPowerMode = PowerMode.SHELLY_HTTP }, label = { Text(s.powerShelly) })
                        FilterChip(selected = editPowerMode == PowerMode.MQTT, onClick = { editPowerMode = PowerMode.MQTT }, label = { Text(s.powerMqtt) })
                    }
                    if (editPowerMode == PowerMode.SHELLY_HTTP) {
                        OutlinedTextField(value = editShelly, onValueChange = { editShelly = it }, label = { Text(s.shellyIpHint) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = editShellyRemoteUrl, onValueChange = { editShellyRemoteUrl = it }, label = { Text(s.shellyRemoteUrlHint) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    } else if (editPowerMode == PowerMode.MQTT) {
                        OutlinedTextField(value = editMqttPrefix, onValueChange = { editMqttPrefix = it }, label = { Text(s.mqttPrefixHint) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    HorizontalDivider()
                    Text("Space Pi X4L Dryer (HTTP)", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Použije se jen pokud sušička není nakonfigurovaná v Klipperu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(value = editDryerHost, onValueChange = { editDryerHost = it }, label = { Text("Dryer IP / URL (např. 192.168.1.26)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editDryerRemoteUrl, onValueChange = { editDryerRemoteUrl = it }, label = { Text("Dryer Remote URL (volitelné)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    dialogError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanHost = editHost.trim()
                    val cleanRemote = editRemoteUrl.trim()
                    val cleanSn = editSnapmakerSn.trim()
                    if (editConnMode == PrinterConnectionMode.SNAPMAKER_CLOUD && cleanSn.isBlank()) {
                        dialogError = s.profileSnapmakerSnRequired
                        return@Button
                    }
                    if (cleanHost.isBlank() && cleanRemote.isBlank() && cleanSn.isBlank()) {
                        dialogError = s.profileEndpointRequiredExtended
                        return@Button
                    }
                    val resolvedMode = when {
                        editConnMode == PrinterConnectionMode.CF && cleanRemote.isBlank() -> PrinterConnectionMode.LAN
                        editConnMode == PrinterConnectionMode.SNAPMAKER_CLOUD && cleanSn.isBlank() -> PrinterConnectionMode.LAN
                        else -> editConnMode
                    }
                    val updated = PrinterProfile(
                        id = prof.id,
                        name = editName.trim().ifBlank { cleanHost.ifBlank { editSnapmakerDeviceName.trim().ifBlank { cleanSn.ifBlank { "Klipper" } } } },
                        host = cleanHost,
                        port = editPort.trim().ifBlank { "7125" },
                        fallbackCamUrl = editCam.trim(),
                        fallbackCamMode = editMode,
                        powerMode = editPowerMode,
                        shellyHost = editShelly.trim(),
                        mqttPrefix = editMqttPrefix.trim(),
                        remoteUrl = cleanRemote,
                        useRemote = resolvedMode == PrinterConnectionMode.CF,
                        connectionMode = resolvedMode,
                        remoteToken = editRemoteToken.trim(),
                        shellyRemoteUrl = editShellyRemoteUrl.trim(),
                        snapmakerSn = cleanSn,
                        snapmakerDeviceId = editSnapmakerDeviceId.trim(),
                        snapmakerDeviceName = editSnapmakerDeviceName.trim(),
                        dryerHost = editDryerHost.trim(),
                        dryerRemoteUrl = editDryerRemoteUrl.trim()
                    )
                    val exists = config.profiles.any { it.id == updated.id }
                    val newProfiles = if (exists) config.profiles.map { if (it.id == updated.id) updated else it } else config.profiles + updated
                    onUpdateConfig(config.copy(profiles = newProfiles, activeProfileId = updated.id))
                    editingProfile = null
                }) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { editingProfile = null }) { Text(s.cancel) }
            }
        )
    }

    // Energy dialog
    if (showEnergyDialog) {
        val autoWatts = remember(activeProfile?.id) {
            DesktopEnergyTracker.calculateAutoAvgWatts(activeProfile?.id.orEmpty())
        }
        var priceInput by remember { mutableStateOf(energySettings.pricePerKwh.toString()) }
        var wattsInput by remember { mutableStateOf(energySettings.estimatedAvgWatts.toInt().toString()) }
        var maxWattsInput by remember { mutableStateOf(energySettings.maxWattsAlert.toInt().toString()) }
        var currencyInput by remember { mutableStateOf(energySettings.currency) }

        AlertDialog(
            onDismissRequest = { showEnergyDialog = false },
            title = { Text(s.energyPriceTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = priceInput, onValueChange = { priceInput = it }, label = { Text(s.pricePerKwhLabel) }, singleLine = true)
                    if (autoWatts != null) {
                        Text(
                            text = String.format(Locale.US, "${s.shellyMqttCalcLabel}: %.0f W", autoWatts),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        OutlinedTextField(value = wattsInput, onValueChange = { wattsInput = it.filter { c -> c.isDigit() } }, label = { Text(s.avgWattsEstimateLabel) }, singleLine = true)
                    }
                    OutlinedTextField(value = maxWattsInput, onValueChange = { maxWattsInput = it.filter { c -> c.isDigit() } }, label = { Text(s.powerLimitWattsLabel) }, singleLine = true)
                    OutlinedTextField(value = currencyInput, onValueChange = { currencyInput = it }, label = { Text(s.currencyLabel) }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Kč", "€", "$", "zł", "£", "¥", "CHF").forEach { cur ->
                            FilterChip(selected = currencyInput == cur, onClick = { currencyInput = cur }, label = { Text(cur) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newSettings = EnergySettings(
                        pricePerKwh = priceInput.replace(",", ".").toDoubleOrNull() ?: 6.0,
                        estimatedAvgWatts = wattsInput.toDoubleOrNull() ?: 150.0,
                        currency = currencyInput.trim().ifBlank { "Kč" },
                        maxWattsAlert = maxWattsInput.toDoubleOrNull() ?: 0.0
                    )
                    DesktopEnergyTracker.saveSettings(newSettings)
                    energySettings = newSettings
                    showEnergyDialog = false
                }) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { showEnergyDialog = false }) { Text(s.cancel) }
            }
        )
    }

    if (showSystemUpdatesDialog) {
        DesktopSystemHealthAndUpdatesDialog(
            moonraker = moonraker,
            isSnapmakerCloud = activeProfile?.isSnapmakerCloud == true,
            onDismiss = { showSystemUpdatesDialog = false }
        )
    }
}
