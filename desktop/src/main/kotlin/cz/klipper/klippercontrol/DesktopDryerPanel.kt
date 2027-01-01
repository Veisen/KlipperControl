package cz.klipper.klippercontrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale

private fun formatDesktopDryerRemain(sec: Int): String {
    if (sec <= 0) return ""
    val h = sec / 3600
    val m = (sec % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private fun desktopDryerPhaseColor(zone: SpacePiZoneState, online: Boolean, errorColor: Color): Color {
    return when {
        !online || !zone.online || zone.hasFault -> errorColor
        zone.standby -> Color(0xFF64748B)
        zone.isRunning -> Color(0xFFF59E0B)
        zone.auto -> Color(0xFF3B82F6)
        else -> Color(0xFF10B981)
    }
}

private fun desktopDryerPhaseLabel(zone: SpacePiZoneState, online: Boolean): String {
    return when {
        !online || !zone.online -> "OFFLINE"
        zone.hasFault -> zone.faultStr.ifBlank { "FAULT" }
        zone.standby -> "STANDBY"
        zone.phase.isNotBlank() -> zone.phase.uppercase(Locale.US)
        zone.isRunning -> "DRYING"
        else -> "IDLE"
    }
}

@Composable
fun DesktopDryerDashboardCard(
    dryer: SpacePiDryerState,
    onClick: () -> Unit
) {
    if (!dryer.configured || dryer.zones.isEmpty()) return
    val errColor = MaterialTheme.colorScheme.error
    val sourceLabel = when (dryer.source) {
        DryerSource.KLIPPER -> "Klipper"
        DryerSource.DIRECT_HTTP -> "HTTP"
        DryerSource.NONE -> ""
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        border = if (dryer.anyFault) BorderStroke(1.dp, errColor) else null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                    Text("Dryer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (sourceLabel.isNotBlank()) {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (dryer.fwVer.isNotBlank()) {
                        Text(dryer.fwVer, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    if (dryer.updateAvail && dryer.latestVer.isNotBlank()) {
                        Surface(color = Color(0xFF3B82F6).copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "↑ ${dryer.latestVer}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF60A5FA),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                val topBadgeText = when {
                    !dryer.online -> "OFFLINE"
                    dryer.standby -> "STANDBY"
                    dryer.anyActive -> "ACTIVE"
                    else -> "IDLE"
                }
                val topBadgeColor = when {
                    !dryer.online || dryer.zones.any { it.hasFault } -> errColor
                    dryer.standby -> Color(0xFF64748B)
                    dryer.anyActive -> Color(0xFFF59E0B)
                    else -> Color(0xFF10B981)
                }
                Surface(color = topBadgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = topBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = topBadgeColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dryer.zones.forEach { z ->
                    val statusColor = desktopDryerPhaseColor(z, dryer.online, errColor)
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        tonalElevation = 2.dp,
                        border = if (z.hasFault || !z.online) BorderStroke(1.dp, errColor.copy(alpha = 0.7f)) else null
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (z.name.length <= 2) "Zone ${z.name}" else z.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Text(
                                    desktopDryerPhaseLabel(z, dryer.online),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(String.format(Locale.US, "%.1f°C", z.tempC), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                                z.rhPct?.let { rh ->
                                    Text(
                                        String.format(Locale.US, "RH %.1f%%", rh),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                            val subBits = buildList {
                                if (z.targetC >= 1.0) add(String.format(Locale.US, "→ %.0f°C", z.targetC))
                                val rem = formatDesktopDryerRemain(z.remainingSec)
                                if (rem.isNotBlank()) add(rem)
                                if (z.ptc) add("PTC")
                                if (z.fan) add("Fan")
                                if (z.rhFinish) add(String.format(Locale.US, "RH ≤%.0f%%", z.rhTarget))
                                if (z.auto) add(String.format(Locale.US, "Auto ≥%.0f%%", z.autoRh))
                            }.joinToString(" • ")
                            if (subBits.isNotBlank()) {
                                Text(
                                    subBits,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
fun DesktopSpacePiDryerDialog(
    dryer: SpacePiDryerState,
    printerState: PrinterState,
    moonraker: MoonrakerClient,
    dryerController: DryerController,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val f = rememberDesktopPrinterToolsStrings()
    val errColor = MaterialTheme.colorScheme.error
    val hasStandbyMacro = dryer.source == DryerSource.DIRECT_HTTP ||
        printerState.macroInfos.any {
            it.name.equals("DRYER_STANDBY", true) || it.name.equals("DRYER_WAKE", true)
        }
    val hasAutoMacro = dryer.source == DryerSource.DIRECT_HTTP ||
        printerState.macroInfos.any { it.name.equals("DRYER_AUTO", true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(f.aceDryerTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val meta = buildList {
                        add(if (dryer.source == DryerSource.KLIPPER) "Klipper / Moonraker" else "HTTP • ${dryer.endpointLabel}")
                        if (dryer.fwVer.isNotBlank()) add(dryer.fwVer)
                        dryer.wifiRssi?.let { add("${it} dBm") }
                    }.joinToString(" • ")
                    Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = null)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.widthIn(min = 420.dp, max = 560.dp).heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (hasStandbyMacro || dryer.anyActive) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasStandbyMacro) {
                            FilterChip(
                                selected = dryer.standby,
                                onClick = { dryerController.setStandby(moonraker, printerState, !dryer.standby) },
                                label = { Text(if (dryer.standby) "Wake" else "Standby", maxLines = 1) }
                            )
                        }
                        if (dryer.anyActive) {
                            OutlinedButton(
                                onClick = { dryerController.stopZone(moonraker, printerState, null) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = errColor),
                                border = BorderStroke(1.dp, errColor.copy(alpha = 0.6f))
                            ) {
                                Text("STOP ALL", maxLines = 1)
                            }
                        }
                    }
                }

                dryer.zones.forEach { z ->
                    key(z.id, z.heaterName) {
                        DesktopDryerZoneControlCard(
                            zone = z,
                            dryer = dryer,
                            printerState = printerState,
                            moonraker = moonraker,
                            dryerController = dryerController,
                            hasAutoMacro = hasAutoMacro
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopDryerZoneControlCard(
    zone: SpacePiZoneState,
    dryer: SpacePiDryerState,
    printerState: PrinterState,
    moonraker: MoonrakerClient,
    dryerController: DryerController,
    hasAutoMacro: Boolean
) {
    val f = rememberDesktopPrinterToolsStrings()
    val errColor = MaterialTheme.colorScheme.error
    val statusColor = desktopDryerPhaseColor(zone, dryer.online, errColor)

    var tempText by remember(zone.id) { mutableStateOf((if (zone.targetC >= 1.0) zone.targetC.toInt() else 55).toString()) }
    var minsText by remember(zone.id) { mutableStateOf((if (zone.minutes > 0) zone.minutes else 240).toString()) }
    var fanEnabled by remember(zone.id) { mutableStateOf(true) }
    var rhFinish by remember(zone.id) { mutableStateOf(zone.rhFinish) }
    var rhTargetText by remember(zone.id) { mutableStateOf(zone.rhTarget.toInt().toString()) }
    var continuous by remember(zone.id) { mutableStateOf(zone.continuous) }
    var showAuto by remember(zone.id) { mutableStateOf(zone.auto) }
    var autoRhText by remember(zone.id) { mutableStateOf(zone.autoRh.toInt().toString()) }
    var autoTempText by remember(zone.id) { mutableStateOf(zone.autoTargetC.toInt().toString()) }
    var autoMinsText by remember(zone.id) { mutableStateOf("180") }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        tonalElevation = 2.dp,
        border = if (zone.hasFault || !zone.online) BorderStroke(1.dp, errColor) else null
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (zone.name.length <= 2) "Dryer ${zone.name}" else zone.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Surface(color = statusColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                desktopDryerPhaseLabel(zone, dryer.online),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    val meta = buildList {
                        zone.ntcC?.let { add(String.format(Locale.US, "NTC %.1f°C", it)) }
                        if (zone.fan) add("Fan ON")
                        if (zone.ptc) add("PTC ON")
                        if (zone.source.isNotBlank()) add(zone.source.uppercase(Locale.US))
                        val rem = formatDesktopDryerRemain(zone.remainingSec)
                        if (rem.isNotBlank()) add("${f.aceDryerRemaining} $rem")
                    }.joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(String.format(Locale.US, "%.1f °C", zone.tempC), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    zone.rhPct?.let { rh ->
                        Text(String.format(Locale.US, "RH %.1f%%", rh), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (zone.hasFault) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Fault: ${zone.faultStr.ifBlank { zone.fault.toString() }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                dryer.presets.forEach { p ->
                    AssistChip(
                        onClick = {
                            tempText = p.targetC.toInt().toString()
                            minsText = p.minutes.toString()
                            rhFinish = p.rhFinish
                            rhTargetText = p.rhTarget.toInt().toString()
                        },
                        label = { Text("${p.label} ${p.targetC.toInt()}°", style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = tempText,
                    onValueChange = { tempText = it.filter { c -> c.isDigit() } },
                    label = { Text("°C (30–${dryer.maxTempC})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = minsText,
                    onValueChange = { minsText = it.filter { c -> c.isDigit() } },
                    label = { Text(f.aceDryerDuration) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(120 to "2h", 240 to "4h", 360 to "6h", 480 to "8h").forEach { (m, lbl) ->
                    FilterChip(selected = minsText.toIntOrNull() == m, onClick = { minsText = m.toString() }, label = { Text(lbl) })
                }
                FilterChip(selected = fanEnabled, onClick = { fanEnabled = !fanEnabled }, label = { Text("Fan") })
                FilterChip(selected = rhFinish, onClick = { rhFinish = !rhFinish }, label = { Text("RH Finish") })
                FilterChip(selected = continuous, onClick = { continuous = !continuous }, label = { Text("Continuous") })
            }

            if (rhFinish) {
                OutlinedTextField(
                    value = rhTargetText,
                    onValueChange = { rhTargetText = it.filter { c -> c.isDigit() } },
                    label = { Text("RH target (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val t = (tempText.toDoubleOrNull() ?: 55.0).coerceIn(30.0, dryer.maxTempC.toDouble())
                        val m = (minsText.toIntOrNull() ?: 240).coerceIn(1, 1440)
                        val rhT = (rhTargetText.toDoubleOrNull() ?: 20.0).coerceIn(5.0, 60.0)
                        dryerController.startZone(
                            moonraker = moonraker,
                            printerState = printerState,
                            zone = zone,
                            targetC = t,
                            minutes = m,
                            fan = fanEnabled,
                            rhFinish = rhFinish,
                            rhTarget = rhT,
                            source = "manual",
                            continuous = continuous
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) { Text(f.aceDryerStart, maxLines = 1) }
                OutlinedButton(
                    onClick = { dryerController.stopZone(moonraker, printerState, zone) },
                    modifier = Modifier.weight(1f)
                ) { Text(f.aceDryerStop, maxLines = 1) }
            }

            if (hasAutoMacro) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { showAuto = !showAuto }.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (zone.auto) String.format(Locale.US, "Auto-Dry: ON (RH ≥%.0f%%, %.0f°C)", zone.autoRh, zone.autoTargetC) else "Auto-Dry",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (zone.auto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(if (showAuto) "▾" else "▸", style = MaterialTheme.typography.labelMedium)
                }
                if (showAuto) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = autoRhText, onValueChange = { autoRhText = it.filter { c -> c.isDigit() } }, label = { Text("RH ≥%") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = autoTempText, onValueChange = { autoTempText = it.filter { c -> c.isDigit() } }, label = { Text("°C") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = autoMinsText, onValueChange = { autoMinsText = it.filter { c -> c.isDigit() } }, label = { Text("min") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = {
                                dryerController.setAuto(
                                    moonraker, printerState, zone,
                                    enable = true,
                                    rh = autoRhText.toDoubleOrNull() ?: 25.0,
                                    targetC = autoTempText.toDoubleOrNull() ?: 60.0,
                                    minutes = autoMinsText.toIntOrNull() ?: 180
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Auto ON", maxLines = 1) }
                        OutlinedButton(
                            onClick = {
                                dryerController.setAuto(
                                    moonraker, printerState, zone,
                                    enable = false,
                                    rh = autoRhText.toDoubleOrNull() ?: 25.0,
                                    targetC = autoTempText.toDoubleOrNull() ?: 60.0,
                                    minutes = autoMinsText.toIntOrNull() ?: 180
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Auto OFF", maxLines = 1) }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopDryerToolsCard(
    state: PrinterState,
    moonraker: MoonrakerClient,
    dryerController: DryerController
) {
    val directState by dryerController.directState.collectAsState()
    val dryer = remember(state, directState) { buildUnifiedDryerState(state, directState) }
    if (!dryer.configured || dryer.zones.isEmpty()) return
    var showDialog by remember { mutableStateOf(false) }

    DesktopDryerDashboardCard(
        dryer = dryer,
        onClick = { showDialog = true }
    )
    if (showDialog) {
        DesktopSpacePiDryerDialog(
            dryer = dryer,
            printerState = state,
            moonraker = moonraker,
            dryerController = dryerController,
            onDismiss = { showDialog = false }
        )
    }
}
