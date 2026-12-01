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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun DesktopFilamentTab(
    state: PrinterState,
    moonraker: MoonrakerClient,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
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

                    Card(
                        modifier = Modifier.weight(1f),
                        border = if (isActive) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        val canEditPrinter = editTool?.filamentEditable != false
        var selectedMat by remember(idx, current.material) { mutableStateOf(current.material) }
        var selectedColor by remember(idx, current.colorHex) { mutableLongStateOf(current.colorHex) }
        var selectedTemp by remember(idx, current.temp) { mutableIntStateOf(current.temp) }

        val paletteWithCurrent = remember(current.colorHex) {
            if (FilamentPalette.any { (it and 0xFFFFFFL) == (current.colorHex and 0xFFFFFFL) }) {
                FilamentPalette
            } else {
                listOf(current.colorHex) + FilamentPalette
            }
        }
        val presetsWithCurrent = remember(current.material) {
            if (MaterialPresets.any { it.first.equals(current.material, ignoreCase = true) }) {
                MaterialPresets
            } else {
                MaterialPresets + (current.material to current.temp)
            }
        }

        AlertDialog(
            onDismissRequest = { editingIndex = null },
            title = { Text("T$idx – ${s.material}" + if (editTool?.filamentOfficial == true) " (RFID)" else "") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(s.material, style = MaterialTheme.typography.labelMedium)
                    presetsWithCurrent.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { (mat, presetTemp) ->
                                FilterChip(
                                    selected = selectedMat.equals(mat, ignoreCase = true),
                                    enabled = canEditPrinter,
                                    onClick = { selectedMat = mat; selectedTemp = presetTemp },
                                    label = { Text(mat, maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (row.size < 3) {
                                repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }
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
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .clickable(enabled = canEditPrinter) { selectedColor = hex }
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
                    DesktopFilamentStore.updateSlot(idx, FilamentSlotInfo(selectedMat, selectedColor, selectedTemp))
                    if (canEditPrinter) {
                        moonraker.setFilamentConfig(idx, selectedMat, selectedColor)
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
