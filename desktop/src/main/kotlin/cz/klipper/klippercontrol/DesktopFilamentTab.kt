package cz.klipper.klippercontrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopFilamentTab(
    state: PrinterState,
    moonraker: MoonrakerClient,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val f = rememberDesktopPrinterToolsStrings()
    val slots by DesktopFilamentStore.slots.collectAsState()
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.headsAndFilaments, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = { moonraker.refreshAceState() }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh ACE", modifier = Modifier.size(18.dp))
                }
            }
        }

        DesktopSpoolmanCard(state, moonraker)
        DesktopMultiAceCard(state, moonraker)

        state.toolheads.withIndex().toList().chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { (idx, tool) ->
                    val localInfo = slots.getOrElse(idx) { FilamentSlotInfo(colorHex = FilamentPalette[idx % FilamentPalette.size]) }
                    val info = resolveFilamentSlot(tool, localInfo)
                    val isActive = state.activeExtruder == tool.objectName
                    val subLabel = listOfNotNull(
                        tool.filamentSubType?.takeIf { it.isNotBlank() },
                        if (tool.filamentOfficial) "RFID" else null
                    ).joinToString(" • ")

                    val sourceBadge = when {
                        tool.aceIndex != null && tool.aceSlot != null && !tool.feeder && !tool.manual ->
                            f.aceSourceLabel
                                .replace("{unit}", (tool.aceIndex + 1).toString())
                                .replace("{slot}", (tool.aceSlot + 1).toString())
                        tool.feeder -> f.feederSourceLabel
                        tool.manual -> f.manualSourceLabel
                        else -> ""
                    }
                    val channelBadge = when (tool.channelState.trim().lowercase(Locale.US)) {
                        "load_finish" -> f.channelStateLoadFinish
                        "preload_finish" -> f.channelStatePreloadFinish
                        "wait_insert" -> f.channelStateWaitInsert
                        "unload_doing" -> f.channelStateUnloadDoing
                        else -> tool.channelState.trim()
                    }
                    val isUnloadDoing = tool.channelState.trim().equals("unload_doing", ignoreCase = true)

                    Surface(
                        tonalElevation = if (isActive) 4.dp else 1.dp,
                        border = BorderStroke(
                            if (isActive) 1.5.dp else 1.dp,
                            if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { editingIndex = idx }
                                        .padding(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color(info.colorHex))
                                    )
                                    Column {
                                        val titleStr = buildString {
                                            append(tool.label)
                                            if (isActive) append(" ★")
                                            append("  •  ")
                                            append(info.material)
                                            if (subLabel.isNotBlank()) append(" ($subLabel)")
                                        }
                                        Text(
                                            text = titleStr,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${tool.objectName}  •  ${String.format(Locale.US, "%.1f", tool.temp)}°C / ${tool.target.toInt()}°C (preset ${info.temp}°C)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.Gray
                                        )
                                    }
                                }

                                IconButton(onClick = { editingIndex = idx }) {
                                    Icon(Icons.Default.Edit, contentDescription = null)
                                }
                            }

                            if (sourceBadge.isNotBlank() || channelBadge.isNotBlank() || tool.channelError.isNotBlank()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (sourceBadge.isNotBlank()) {
                                        Surface(
                                            color = if (tool.aceIndex != null && !tool.feeder) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                sourceBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (channelBadge.isNotBlank()) {
                                        Surface(
                                            color = if (isUnloadDoing) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                channelBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (tool.channelError.isNotBlank()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                tool.channelError,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (isUnloadDoing) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            f.unloadDoingHint,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (state.toolheads.size > 1) {
                                    if (isActive) {
                                        Button(
                                            onClick = { moonraker.detachToolhead() },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 6.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                                        ) { Text(s.detachHead, maxLines = 1) }
                                    } else {
                                        OutlinedButton(
                                            onClick = { moonraker.selectToolhead(tool.index) },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 6.dp)
                                        ) { Text("${s.takeHead} ${tool.label}", maxLines = 1) }
                                    }
                                }

                                Button(
                                    onClick = { moonraker.loadFilament(tool.index, info.temp) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) { Text(s.loadFilament, maxLines = 1) }

                                OutlinedButton(
                                    onClick = { moonraker.unloadFilament(tool.index, info.temp) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) { Text(s.unloadFilament, maxLines = 1) }
                            }
                        }
                    }
                }
                if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }

    editingIndex?.let { idx ->
        val editTool = state.toolheads.getOrNull(idx)
        val localCur = slots.getOrElse(idx) { FilamentSlotInfo(colorHex = FilamentPalette[idx % FilamentPalette.size]) }
        val current = resolveFilamentSlot(editTool, localCur)
        val aceDriven = editTool != null && editTool.aceIndex != null && editTool.aceSlot != null && !editTool.feeder && !editTool.manual && state.multiAce.detected
        val httpOverrideBlocked = aceDriven && moonraker.isSnapmakerCloudConnected
        val canEditPrinter = !httpOverrideBlocked && (aceDriven || editTool?.filamentEditable != false)
        var selectedMat by remember(idx, current.material) { mutableStateOf(current.material) }
        var selectedVendor by remember(idx, editTool?.filamentVendor) { mutableStateOf(editTool?.filamentVendor.orEmpty()) }
        var selectedSubType by remember(idx, editTool?.filamentSubType) { mutableStateOf(editTool?.filamentSubType.orEmpty()) }
        var selectedColor by remember(idx, current.colorHex) { mutableLongStateOf(current.colorHex) }
        var hexText by remember(idx, current.colorHex) {
            mutableStateOf(String.format(Locale.US, "#%06X", current.colorHex and 0xFFFFFFL))
        }
        var selectedTemp by remember(idx, current.temp) { mutableIntStateOf(current.temp) }

        val paletteWithCurrent = remember(selectedColor) {
            if (FilamentPalette.any { (it and 0xFFFFFFL) == (selectedColor and 0xFFFFFFL) }) {
                FilamentPalette
            } else {
                listOf(selectedColor) + FilamentPalette
            }
        }
        val presetsWithCurrent = remember(selectedMat, state.multiAce.availableMaterials) {
            buildList {
                val seen = HashSet<String>()
                MaterialPresets.forEach { (m, t) ->
                    seen.add(m.uppercase(Locale.US))
                    add(m to t)
                }
                (state.multiAce.availableMaterials + listOf(selectedMat)).forEach { raw ->
                    val clean = raw.trim()
                    if (clean.isNotEmpty() && seen.add(clean.uppercase(Locale.US))) {
                        val mUp = clean.uppercase(Locale.US)
                        val t = when {
                            mUp.contains("PC") || mUp.contains("PA") || mUp.contains("NYLON") -> 275
                            mUp.contains("ABS") || mUp.contains("ASA") -> 255
                            mUp.contains("HIPS") -> 245
                            mUp.contains("PETG") || mUp.contains("PP") -> 240
                            mUp.contains("TPU") || mUp.contains("TPE") -> 220
                            mUp.contains("PLA+") -> 215
                            else -> 210
                        }
                        add(clean to t)
                    }
                }
            }
        }

        AlertDialog(
            onDismissRequest = { editingIndex = null },
            title = {
                val aceTag = if (aceDriven) " (ACE #${editTool.aceIndex + 1} #${editTool.aceSlot + 1})" else ""
                val rfidTag = if (editTool?.filamentOfficial == true) " (RFID)" else ""
                Text("T$idx – ${s.material}$aceTag$rfidTag")
            },
            text = {
                Column(
                    modifier = Modifier.widthIn(min = 360.dp, max = 500.dp).heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (httpOverrideBlocked) {
                        Text(
                            s.snapmakerOverrideUnavailableHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Text(s.material, style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        presetsWithCurrent.forEach { (mat, presetTemp) ->
                            FilterChip(
                                selected = selectedMat.equals(mat, ignoreCase = true),
                                enabled = canEditPrinter,
                                onClick = { selectedMat = mat; selectedTemp = presetTemp },
                                label = { Text(mat, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = selectedMat,
                        onValueChange = { selectedMat = it },
                        enabled = canEditPrinter,
                        label = { Text(f.aceCustomMaterialLabel, style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = selectedVendor,
                            onValueChange = { selectedVendor = it },
                            enabled = canEditPrinter,
                            label = { Text(f.aceBrandLabel, style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = selectedSubType,
                            onValueChange = { selectedSubType = it },
                            enabled = canEditPrinter,
                            label = { Text(f.aceSubTypeLabel, style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(s.color, style = MaterialTheme.typography.labelMedium)
                    paletteWithCurrent.chunked(5).forEach { row ->
                        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                            row.forEach { hex ->
                                val isSel = (selectedColor and 0xFFFFFFL) == (hex and 0xFFFFFFL)
                                val r = (hex shr 16) and 0xFF
                                val g = (hex shr 8) and 0xFF
                                val b = hex and 0xFF
                                val isLight = (r * 299 + g * 587 + b * 114) / 1000 > 160
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .clickable(enabled = canEditPrinter) {
                                            selectedColor = hex
                                            hexText = String.format(Locale.US, "#%06X", hex and 0xFFFFFFL)
                                        }
                                ) {
                                    if (isSel) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = if (isLight) Color.Black else Color.White,
                                            modifier = Modifier.align(Alignment.Center)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(selectedColor))
                        )
                        OutlinedTextField(
                            value = hexText,
                            onValueChange = { raw ->
                                hexText = raw.take(7)
                                val clean = raw.trim().removePrefix("#")
                                if (clean.length == 6) {
                                    clean.toLongOrNull(16)?.let { selectedColor = 0xFF000000L or it }
                                }
                            },
                            enabled = canEditPrinter,
                            label = { Text(f.aceHexColorLabel, style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text("${s.loadTempLabel}: $selectedTemp °C", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = selectedTemp.toFloat(),
                        onValueChange = { selectedTemp = it.toInt() },
                        valueRange = 180f..300f
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val cleanMat = selectedMat.trim().ifBlank { "PLA" }
                    val parsedColor = hexText.trim().removePrefix("#")
                        .takeIf { it.length == 6 }
                        ?.toLongOrNull(16)
                        ?.let { 0xFF000000L or it }
                        ?: selectedColor
                    DesktopFilamentStore.updateSlot(idx, FilamentSlotInfo(cleanMat, parsedColor, selectedTemp))
                    if (canEditPrinter) {
                        moonraker.setFilamentConfig(
                            index = idx,
                            material = cleanMat,
                            colorHex = parsedColor,
                            subType = selectedSubType.trim(),
                            vendor = selectedVendor.trim()
                        )
                    }
                    editingIndex = null
                }) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { editingIndex = null }) { Text(s.cancel) }
            }
        )
    }
}
