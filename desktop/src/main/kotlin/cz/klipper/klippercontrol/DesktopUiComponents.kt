package cz.klipper.klippercontrol

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.hypot

val ToolColors = listOf(
    Color(0xFFFF5252), // T0 červená
    Color(0xFF40C4FF), // T1 modrá
    Color(0xFF69F0AE), // T2 zelená
    Color(0xFFFFD740)  // T3 žlutá
)
val BedColor = Color(0xFFE040FB)

val SensorColors = listOf(
    Color(0xFFFFAB40),
    Color(0xFF18FFFF),
    Color(0xFFEEFF41),
    Color(0xFFFF80AB),
    Color(0xFFB388FF),
    Color(0xFF64FFDA)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopTemperatureChartCard(state: PrinterState) {
    val s = LocalStrings.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.tempChart, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                state.toolheads.forEachIndexed { idx, t ->
                    DesktopLegendDot(t.label, ToolColors.getOrElse(idx) { Color.White })
                }
                DesktopLegendDot("Bed", BedColor)
                state.sensors.forEachIndexed { idx, sensor ->
                    DesktopLegendDot(sensor.label, SensorColors[idx % SensorColors.size])
                }
            }

            val history = state.tempHistory
            val maxTemp = remember(history) {
                val peak = history.maxOfOrNull { sample ->
                    maxOf(
                        sample.bed,
                        sample.tools.maxOrNull() ?: 0f,
                        sample.sensors.maxOrNull() ?: 0f
                    )
                } ?: 100f
                ((peak / 50f).toInt() + 1) * 50f
            }.coerceAtLeast(100f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF121212))
                    .padding(8.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    for (i in 0..4) {
                        val y = h * (i / 4f)
                        drawLine(
                            color = Color.White.copy(alpha = 0.12f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f
                        )
                    }

                    if (history.size < 2) return@Canvas
                    val stepX = w / (history.size - 1).coerceAtLeast(1)

                    fun drawCurve(color: Color, strokeWidth: Float = 4f, selector: (TempSample) -> Float) {
                        val path = Path()
                        history.forEachIndexed { idx, sample ->
                            val x = idx * stepX
                            val y = h - (selector(sample).coerceIn(0f, maxTemp) / maxTemp) * h
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, color = color, style = Stroke(width = strokeWidth))
                    }

                    val sensorCount = state.sensors.size
                    for (sIdx in 0 until sensorCount) {
                        val color = SensorColors[sIdx % SensorColors.size]
                        drawCurve(color, strokeWidth = 2.8f) { it.sensors.getOrElse(sIdx) { 0f } }
                    }

                    drawCurve(BedColor) { it.bed }
                    val toolCount = state.toolheads.size
                    for (tIdx in 0 until toolCount) {
                        val color = ToolColors.getOrElse(tIdx) { Color.White }
                        drawCurve(color) { it.tools.getOrElse(tIdx) { 0f } }
                    }
                }

                Text(
                    "${maxTemp.toInt()}°C",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray,
                    modifier = Modifier.align(Alignment.TopStart)
                )
                Text(
                    "0°C",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray,
                    modifier = Modifier.align(Alignment.BottomStart)
                )
            }
        }
    }
}

@Composable
fun DesktopLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun DesktopSensorsAndFansSection(state: PrinterState, moonraker: MoonrakerClient) {
    val s = LocalStrings.current
    if (state.sensors.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.otherTempsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                state.sensors.withIndex().toList().chunked(2).forEach { rowSensors ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowSensors.forEach { (idx, sensor) ->
                            val dotColor = SensorColors[idx % SensorColors.size]
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1A1A1A))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                                    Text(
                                        sensor.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.LightGray,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    if (sensor.humidity != null) {
                                        String.format(Locale.US, "%.1f °C • %.0f%%", sensor.temp, sensor.humidity)
                                    } else {
                                        String.format(Locale.US, "%.1f °C", sensor.temp)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (rowSensors.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }

    // Ventilátory
    if (state.fans.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.fansTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                state.fans.forEach { fan ->
                    var sliderVal by remember(fan.objectName, fan.speed) { mutableFloatStateOf(fan.speed) }
                    val rpmText = fan.rpm?.takeIf { it > 0 }?.let { " (${it.toInt()} RPM)" }.orEmpty()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                Text(fan.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                if (!fan.controllable) {
                                    Text(
                                        "AUTO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Text(
                                "${(sliderVal * 100).toInt()} %$rpmText",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        if (fan.controllable) {
                            Slider(
                                value = sliderVal,
                                onValueChange = { sliderVal = it },
                                onValueChangeFinished = { moonraker.setFanSpeed(fan, sliderVal) },
                                valueRange = 0f..1f
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { fan.speed.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopExcludeObjectDialog(
    state: PrinterState,
    moonraker: MoonrakerClient,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    var selectedObjectName by remember { mutableStateOf<String?>(null) }
    var confirmObjectName by remember { mutableStateOf<String?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val bedW = (state.bedMaxX - state.bedMinX).coerceAtLeast(10f)
    val bedH = (state.bedMaxY - state.bedMinY).coerceAtLeast(10f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.excludeTitle) },
        text = {
            if (state.excludeObjects.isEmpty()) {
                Text(s.excludeNoObjects, style = MaterialTheme.typography.bodyMedium)
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DesktopLegendDot(s.statusActive, Color(0xFF40C4FF))
                        DesktopLegendDot(s.statusPrinting, Color(0xFF69F0AE))
                        DesktopLegendDot(s.statusSelected, Color(0xFFFFD740))
                        DesktopLegendDot(s.statusExcluded, Color(0xFFFF5252))
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio((bedW / bedH).coerceIn(0.7f, 1.4f))
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF141414))
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(state.excludeObjects, canvasSize, bedW, bedH) {
                                detectTapGestures { tapOffset ->
                                    if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                                    val tapX = state.bedMinX + (tapOffset.x / canvasSize.width) * bedW
                                    val tapY = state.bedMinY + (1f - (tapOffset.y / canvasSize.height)) * bedH

                                    val hitPoly = state.excludeObjects.firstOrNull { obj ->
                                        obj.polygon.size >= 3 && desktopIsPointInPolygon(tapX, tapY, obj.polygon)
                                    }
                                    val hit = hitPoly ?: state.excludeObjects
                                        .filter { it.centerX != null && it.centerY != null }
                                        .minByOrNull { hypot(it.centerX!! - tapX, it.centerY!! - tapY) }
                                        ?.takeIf { hypot(it.centerX!! - tapX, it.centerY!! - tapY) <= 25f }

                                    if (hit != null) selectedObjectName = hit.name
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height

                            fun toScreen(x: Float, y: Float): Offset {
                                val sx = ((x - state.bedMinX) / bedW) * w
                                val sy = h - ((y - state.bedMinY) / bedH) * h
                                return Offset(sx, sy)
                            }

                            for (i in 1..3) {
                                val gx = w * (i / 4f)
                                val gy = h * (i / 4f)
                                drawLine(Color.White.copy(alpha = 0.1f), Offset(gx, 0f), Offset(gx, h), 1f)
                                drawLine(Color.White.copy(alpha = 0.1f), Offset(0f, gy), Offset(w, gy), 1f)
                            }

                            state.excludeObjects.forEach { obj ->
                                val isExcluded = obj.name in state.excludedObjectNames
                                val isSelected = obj.name == selectedObjectName
                                val isCurrent = obj.name == state.currentObject

                                val baseColor = when {
                                    isExcluded -> Color(0xFFFF5252)
                                    isSelected -> Color(0xFFFFD740)
                                    isCurrent -> Color(0xFF69F0AE)
                                    else -> Color(0xFF40C4FF)
                                }

                                if (obj.polygon.size >= 3) {
                                    val path = Path()
                                    obj.polygon.forEachIndexed { idx, (px, py) ->
                                        val pt = toScreen(px, py)
                                        if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                                    }
                                    path.close()
                                    drawPath(path, color = baseColor.copy(alpha = if (isExcluded) 0.18f else 0.35f))
                                    drawPath(path, color = baseColor, style = Stroke(width = if (isSelected) 5f else 2.5f))
                                } else if (obj.centerX != null && obj.centerY != null) {
                                    val c = toScreen(obj.centerX, obj.centerY)
                                    drawCircle(baseColor.copy(alpha = 0.35f), radius = 16f, center = c)
                                    drawCircle(baseColor, radius = 16f, center = c, style = Stroke(width = 3f))
                                }

                                if (isExcluded && obj.centerX != null && obj.centerY != null) {
                                    val c = toScreen(obj.centerX, obj.centerY)
                                    drawLine(Color(0xFFFF5252), Offset(c.x - 10f, c.y - 10f), Offset(c.x + 10f, c.y + 10f), 3f)
                                    drawLine(Color(0xFFFF5252), Offset(c.x + 10f, c.y - 10f), Offset(c.x - 10f, c.y + 10f), 3f)
                                }
                            }

                            if (state.toolheadX != null && state.toolheadY != null) {
                                val headPos = toScreen(state.toolheadX, state.toolheadY)
                                drawCircle(Color.White, radius = 7f, center = headPos)
                                drawCircle(Color.Black, radius = 7f, center = headPos, style = Stroke(width = 2f))
                            }
                        }

                        Text(
                            "${s.frontLabel} (${bedW.toInt()}×${bedH.toInt()} mm)",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
                        )
                    }

                    val selectedObj = state.excludeObjects.firstOrNull { it.name == selectedObjectName }
                    if (selectedObj != null) {
                        val isExcluded = selectedObj.name in state.excludedObjectNames
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFD740))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(selectedObj.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (isExcluded) s.statusExcluded else s.statusSelected,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.Gray
                                    )
                                }
                                if (!isExcluded) {
                                    Button(
                                        onClick = { confirmObjectName = selectedObj.name },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                    ) { Text(s.excludeAction) }
                                }
                            }
                        }
                    } else {
                        Text(s.tapPartHint, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        }
    )

    confirmObjectName?.let { nameToExclude ->
        AlertDialog(
            onDismissRequest = { confirmObjectName = null },
            title = { Text(s.confirmExcludeTitle) },
            text = { Text("${s.confirmExcludeMsg}\n\n'$nameToExclude'") },
            confirmButton = {
                Button(
                    onClick = {
                        moonraker.excludeObject(nameToExclude)
                        confirmObjectName = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(s.excludeAction) }
            },
            dismissButton = {
                TextButton(onClick = { confirmObjectName = null }) { Text(s.back) }
            }
        )
    }
}

private fun desktopIsPointInPolygon(x: Float, y: Float, poly: List<Pair<Float, Float>>): Boolean {
    var inside = false
    var j = poly.lastIndex
    for (i in poly.indices) {
        val (xi, yi) = poly[i]
        val (xj, yj) = poly[j]
        val intersect = ((yi > y) != (yj > y)) &&
                (x < (xj - xi) * (y - yi) / ((yj - yi).takeIf { it != 0f } ?: 0.0001f) + xi)
        if (intersect) inside = !inside
        j = i
    }
    return inside
}

// Sdílené konstanty pro vlákna/filament
val FilamentPalette = listOf(
    0xFF212121L, 0xFFF5F5F5L, 0xFF9E9E9EL, 0xFFE53935L, 0xFFFB8C00L,
    0xFFFDD835L, 0xFF43A047L, 0xFF1E88E5L, 0xFF8E24AAL, 0xFF6D4C41L
)

data class FilamentSlotInfo(
    val material: String = "PLA",
    val colorHex: Long = 0xFF2196F3,
    val temp: Int = 210
)

val MaterialPresets = listOf(
    "PLA" to 210, "PETG" to 240, "ABS" to 255,
    "ASA" to 255, "TPU" to 220, "PC" to 275, "PA-CF" to 275
)

fun resolveFilamentSlot(tool: ToolheadState?, localSlot: FilamentSlotInfo): FilamentSlotInfo {
    if (tool == null) return localSlot
    val mat = tool.filamentMaterial?.takeIf { it.isNotBlank() } ?: localSlot.material
    val color = tool.filamentColorHex ?: localSlot.colorHex
    val temp = when {
        tool.filamentOfficial && tool.filamentTemp != null -> tool.filamentTemp
        !tool.filamentMaterial.isNullOrBlank() && !tool.filamentMaterial.equals(localSlot.material, ignoreCase = true) -> {
            tool.filamentTemp ?: (MaterialPresets.firstOrNull { it.first.equals(mat, ignoreCase = true) }?.second ?: 210)
        }
        localSlot.temp > 0 -> localSlot.temp
        else -> tool.filamentTemp ?: 210
    }
    return FilamentSlotInfo(material = mat, colorHex = color, temp = temp)
}
