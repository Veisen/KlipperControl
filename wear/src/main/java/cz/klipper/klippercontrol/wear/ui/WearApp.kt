package cz.klipper.klippercontrol.wear.ui

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.AmbientMode
import androidx.wear.compose.foundation.LocalAmbientModeManager
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.CircularProgressIndicatorDefaults
import androidx.wear.compose.material3.ConfirmationDialogDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListHeaderDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.PagerScaffoldDefaults
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SuccessConfirmationDialog
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.confirmationDialogCurvedText
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.compose.ui.tooling.preview.WearPreviewDevices
import androidx.wear.compose.ui.tooling.preview.WearPreviewFontScales
import cz.klipper.klippercontrol.wear.data.WearJsonParser
import cz.klipper.klippercontrol.wear.data.WearPrinterProfile
import cz.klipper.klippercontrol.wear.data.WearPrinterSnapshot
import cz.klipper.klippercontrol.wear.data.WearRepository
import cz.klipper.klippercontrol.wear.data.WearToolhead
import cz.klipper.klippercontrol.wear.data.WearTransportMode
import java.util.Locale

@Composable
fun KlipperWearApp() {
    val context = LocalContext.current
    val snapshot by WearRepository.snapshot.collectAsState()
    val profiles by WearRepository.profiles.collectAsState()
    val activeProfileId by WearRepository.activeProfileId.collectAsState()

    MaterialTheme {
        KlipperWearContent(
            snapshot = snapshot,
            profiles = profiles,
            activeProfileId = activeProfileId,
            onCommand = { action, extras -> WearRepository.sendCommand(context, action, extras) },
            onSelectProfile = { id -> WearRepository.selectProfile(context, id) },
            onSync = { WearRepository.requestSyncFromPhone(context) }
        )
    }
}

@Composable
fun KlipperWearContent(
    snapshot: WearPrinterSnapshot,
    profiles: List<WearPrinterProfile>,
    activeProfileId: String,
    onCommand: (String, Map<String, Any>) -> Unit,
    onSelectProfile: (String) -> Unit,
    onSync: () -> Unit,
) {
    val ambientMode = LocalAmbientModeManager.current?.currentAmbientMode
    val isAmbient = ambientMode is AmbientMode.Ambient

    var showSyncConfirm by remember { mutableStateOf(false) }

    AppScaffold(
        timeText = {
            TimeText()
        }
    ) {
        if (isAmbient) {
            AmbientOverviewScreen(snapshot = snapshot)
        } else {
            val pagerState = rememberPagerState(pageCount = { 3 })
            HorizontalPagerScaffold(pagerState = pagerState) {
                HorizontalPager(
                    state = pagerState,
                    flingBehavior = androidx.wear.compose.foundation.pager.PagerDefaults.snapFlingBehavior(
                        state = pagerState,
                        maxFlingPages = 1,
                        snapPositionalThreshold = PagerScaffoldDefaults.HighSnapPositionalThreshold,
                        snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    ),
                    rotaryScrollableBehavior = null,
                ) { page ->
                    AnimatedPage(pageIndex = page, pagerState = pagerState) {
                        when (page) {
                            0 -> OverviewPage(
                                snapshot = snapshot,
                                onPauseResume = {
                                    when (snapshot.printState) {
                                        "printing" -> onCommand("pause", emptyMap())
                                        "paused" -> onCommand("resume", emptyMap())
                                        else -> onSync()
                                    }
                                }
                            )
                            1 -> ControlsPage(
                                snapshot = snapshot,
                                onCommand = onCommand
                            )
                            else -> PrintersPage(
                                profiles = profiles,
                                activeProfileId = activeProfileId,
                                onSelectProfile = onSelectProfile,
                                onSync = {
                                    onSync()
                                    showSyncConfirm = true
                                }
                            )
                        }
                    }
                }
            }
        }

        val syncStyle = ConfirmationDialogDefaults.curvedTextStyle
        SuccessConfirmationDialog(
            visible = showSyncConfirm,
            onDismissRequest = { showSyncConfirm = false },
            curvedText = { confirmationDialogCurvedText("Synchronizováno", syncStyle) }
        )
    }
}

@Composable
private fun AmbientOverviewScreen(snapshot: WearPrinterSnapshot) {
    val pct = snapshot.progressPercent()
    val tool = snapshot.activeTool()
    ScreenScaffold { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = snapshot.profileName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (snapshot.connected) "$pct%" else "OFF",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = snapshot.shortFilename(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (tool != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = String.format(
                        Locale.US,
                        "T %.0f°  •  B %.0f°",
                        tool.temp,
                        snapshot.bedTemp
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OverviewPage(
    snapshot: WearPrinterSnapshot,
    onPauseResume: () -> Unit,
) {
    val pct = snapshot.progressPercent()
    val progress = snapshot.progress.coerceIn(0f, 1f)
    val tool = snapshot.activeTool()
    val remSec = snapshot.remainingSeconds()

    val indicatorColor = when {
        !snapshot.connected -> MaterialTheme.colorScheme.outline
        snapshot.printState == "printing" -> MaterialTheme.colorScheme.primary
        snapshot.printState == "paused" -> MaterialTheme.colorScheme.tertiary
        snapshot.printState == "error" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }

    ScreenScaffold { contentPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            CircularProgressIndicator(
                progress = { if (snapshot.connected) progress else 0f },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(CircularProgressIndicatorDefaults.FullScreenPadding),
                startAngle = 120f,
                endAngle = 60f,
                colors = ProgressIndicatorDefaults.colors(
                    indicatorColor = indicatorColor
                )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "${snapshot.profileName} • ${snapshot.transportLabel()}",
                    modifier = Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (snapshot.connected) "$pct%" else "OFF",
                    style = MaterialTheme.typography.displaySmall,
                    color = indicatorColor,
                    maxLines = 1
                )

                Text(
                    text = if (snapshot.printState == "printing" || snapshot.printState == "paused") {
                        snapshot.shortFilename()
                    } else {
                        snapshot.stateLabel()
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (remSec != null) {
                    Text(
                        text = buildString {
                            append("~${WearJsonParser.formatDurationShort(remSec)}")
                            if (snapshot.totalLayers > 0) {
                                append(" • ${snapshot.currentLayer}/${snapshot.totalLayers}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                if (snapshot.connected && tool != null) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "T %.0f/%.0f° B %.0f/%.0f°",
                            tool.temp,
                            tool.target,
                            snapshot.bedTemp,
                            snapshot.bedTarget
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (!snapshot.connected) {
                    Text(
                        text = snapshot.statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                FilledTonalIconButton(
                    onClick = onPauseResume,
                    modifier = Modifier.size(36.dp)
                ) {
                    val icon = when (snapshot.printState) {
                        "printing" -> Icons.Default.Pause
                        "paused" -> Icons.Default.PlayArrow
                        else -> Icons.Default.Refresh
                    }
                    Icon(imageVector = icon, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun ControlsPage(
    snapshot: WearPrinterSnapshot,
    onCommand: (String, Map<String, Any>) -> Unit,
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    var confirmCancel by remember { mutableStateOf(false) }
    var confirmEstop by remember { mutableStateOf(false) }

    ScreenScaffold(scrollState = columnState) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Text(snapshot.profileName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Teploty (${snapshot.transportLabel()})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (snapshot.tools.isEmpty()) {
                            Text("Tryska: —", style = MaterialTheme.typography.bodySmall)
                        } else {
                            snapshot.tools.forEach { t ->
                                Text(
                                    text = String.format(Locale.US, "%s: %.1f° / %.0f°C", t.label, t.temp, t.target),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Text(
                            text = String.format(Locale.US, "Podložka: %.1f° / %.0f°C", snapshot.bedTemp, snapshot.bedTarget),
                            style = MaterialTheme.typography.bodySmall
                        )
                        snapshot.sensors.take(3).forEach { s ->
                            Text(
                                text = String.format(Locale.US, "%s: %.1f°C", s.label, s.temp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (snapshot.printState == "printing" || snapshot.printState == "paused") {
                item {
                    val isPrinting = snapshot.printState == "printing"
                    Button(
                        onClick = {
                            onCommand(if (isPrinting) "pause" else "resume", emptyMap())
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = {
                            Icon(
                                imageVector = if (isPrinting) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null
                            )
                        }
                    ) {
                        Text(if (isPrinting) "Pozastavit tisk" else "Pokračovat v tisku", maxLines = 1)
                    }
                }

                item {
                    Button(
                        onClick = { confirmCancel = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Default.Close, contentDescription = null) }
                    ) {
                        Text("Zrušit tisk", maxLines = 1)
                    }
                }
            }

            item {
                Button(
                    onClick = { onCommand("home", emptyMap()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Default.Home, contentDescription = null) }
                ) {
                    Text("Domů (G28)", maxLines = 1)
                }
            }

            item {
                Button(
                    onClick = { onCommand("cooldown", emptyMap()) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Default.Thermostat, contentDescription = null) }
                ) {
                    Text("Vypnout ohřevy", maxLines = 1)
                }
            }

            items(snapshot.lights) { light ->
                val isOn = light.brightness > 0.05f
                SwitchButton(
                    checked = isOn,
                    onCheckedChange = {
                        onCommand("toggle_light", mapOf("objectName" to light.objectName))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Default.Lightbulb, contentDescription = null) },
                    label = { Text(light.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    secondaryLabel = { Text(if (isOn) "Zapnuto" else "Vypnuto") }
                )
            }

            if (snapshot.powerConfigured) {
                item {
                    SwitchButton(
                        checked = snapshot.powerOn,
                        onCheckedChange = { checked ->
                            onCommand("set_power", mapOf("on" to checked))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Default.PowerSettingsNew, contentDescription = null) },
                        label = { Text("Zásuvka", maxLines = 1) },
                        secondaryLabel = {
                            Text(
                                if (snapshot.powerOnline) {
                                    String.format(Locale.US, "%s • %.0f W", if (snapshot.powerOn) "ON" else "OFF", snapshot.powerW)
                                } else {
                                    "Offline"
                                }
                            )
                        }
                    )
                }

                item {
                    SwitchButton(
                        checked = snapshot.autoPowerOff,
                        onCheckedChange = { onCommand("toggle_auto_off", emptyMap()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        label = { Text("Auto-OFF", maxLines = 1) },
                        secondaryLabel = { Text("Po vychladnutí < 50°") }
                    )
                }
            }

            if (snapshot.macros.isNotEmpty()) {
                item {
                    ListHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text("Makra")
                    }
                }

                items(snapshot.macros.take(8)) { macro ->
                    Button(
                        onClick = { onCommand("run_macro", mapOf("macro" to macro)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        icon = { Icon(Icons.Default.Build, contentDescription = null) }
                    ) {
                        Text(macro, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            item {
                Button(
                    onClick = { confirmEstop = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec),
                    icon = { Icon(Icons.Default.Warning, contentDescription = null) }
                ) {
                    Text("M112 Stop", maxLines = 1)
                }
            }
        }
    }

    AlertDialog(
        visible = confirmCancel,
        onDismissRequest = { confirmCancel = false },
        title = { Text("Zrušit tisk?") },
        text = { Text("Soubor ${snapshot.shortFilename()} bude zastaven.") },
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(
                onClick = {
                    onCommand("cancel", emptyMap())
                    confirmCancel = false
                }
            )
        },
        dismissButton = {
            AlertDialogDefaults.DismissButton(onClick = { confirmCancel = false })
        }
    )

    AlertDialog(
        visible = confirmEstop,
        onDismissRequest = { confirmEstop = false },
        title = { Text("Nouzové zastavení?") },
        text = { Text("Okamžitě odpojí motory a ohřevy (M112).") },
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(
                onClick = {
                    onCommand("emergency_stop", emptyMap())
                    confirmEstop = false
                }
            )
        },
        dismissButton = {
            AlertDialogDefaults.DismissButton(onClick = { confirmEstop = false })
        }
    )
}

@Composable
private fun PrintersPage(
    profiles: List<WearPrinterProfile>,
    activeProfileId: String,
    onSelectProfile: (String) -> Unit,
    onSync: () -> Unit,
) {
    val columnState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    ScreenScaffold(
        scrollState = columnState,
        edgeButton = {
            EdgeButton(
                onClick = onSync,
                modifier = Modifier.scrollable(
                    columnState,
                    orientation = Orientation.Vertical,
                    reverseDirection = true,
                    overscrollEffect = rememberOverscrollEffect(),
                )
            ) {
                Text("Sync z mobilu")
            }
        }
    ) { contentPadding ->
        TransformingLazyColumn(
            state = columnState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                ListHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .transformedHeight(this, transformationSpec)
                        .minimumVerticalContentPadding(ListHeaderDefaults.minimumTopListContentPadding),
                    transformation = SurfaceTransformation(transformationSpec)
                ) {
                    Text("Tiskárny")
                }
            }

            if (profiles.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(CardDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = "Žádné profily. Otevři KlipperControl v mobilu a stiskni Sync z mobilu.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            } else {
                items(profiles, key = { it.id }) { profile ->
                    val selected = profile.id == activeProfileId
                    RadioButton(
                        selected = selected,
                        onSelect = { onSelectProfile(profile.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec)
                            .minimumVerticalContentPadding(ButtonDefaults.minimumVerticalListContentPadding),
                        transformation = SurfaceTransformation(transformationSpec),
                        label = {
                            Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        secondaryLabel = {
                            Text(
                                when {
                                    profile.isSnapmakerCloud -> "SM Cloud ${profile.snapmakerSn}".trim()
                                    profile.useRemote && profile.remoteUrl.isNotBlank() -> "Cloudflare"
                                    else -> "LAN ${profile.host}"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    }
}

@WearPreviewDevices
@WearPreviewFontScales
@Composable
private fun KlipperWearPreview() {
    val sampleSnap = WearPrinterSnapshot(
        profileId = "1",
        profileName = "Snapmaker U1",
        connected = true,
        printState = "printing",
        filename = "benchy_v2.gcode",
        progress = 0.64f,
        printDurationSec = 1800.0,
        estimatedTimeSec = 2800.0,
        currentLayer = 42,
        totalLayers = 120,
        bedTemp = 60.0,
        bedTarget = 60.0,
        tools = listOf(WearToolhead("extruder", "T0", 215.0, 215.0, true)),
        transportMode = WearTransportMode.DIRECT_LAN
    )
    MaterialTheme {
        KlipperWearContent(
            snapshot = sampleSnap,
            profiles = listOf(WearPrinterProfile("1", "Snapmaker U1", "192.168.1.50")),
            activeProfileId = "1",
            onCommand = { _, _ -> },
            onSelectProfile = {},
            onSync = {}
        )
    }
}
