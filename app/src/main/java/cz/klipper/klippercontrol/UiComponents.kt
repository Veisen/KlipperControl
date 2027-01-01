package cz.klipper.klippercontrol

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import android.view.ViewGroup
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.webrtc.SurfaceViewRenderer
import java.util.Locale
import kotlin.math.hypot
import androidx.core.content.edit
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight

val ToolColors = listOf(
    Color(0xFFFF5252), // T0 červená
    Color(0xFF40C4FF), // T1 modrá
    Color(0xFF69F0AE), // T2 zelená
    Color(0xFFFFD740)  // T3 žlutá
)
val BedColor = Color(0xFFE040FB) // Podložka fialová

val SensorColors = listOf(
    Color(0xFFFFAB40), // Oranžová
    Color(0xFF18FFFF), // Tyrkysová
    Color(0xFFEEFF41), // Limetková
    Color(0xFFFF80AB), // Růžová
    Color(0xFFB388FF), // Světle fialová
    Color(0xFF64FFDA)  // Mátová
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemperatureChartCard(state: PrinterState) {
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
                    LegendDot(t.label, ToolColors.getOrElse(idx) { Color.White })
                }
                LegendDot("Bed", BedColor)
                state.sensors.forEachIndexed { idx, sensor ->
                    LegendDot(sensor.label, SensorColors[idx % SensorColors.size])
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

                    // Další teplotní senzory (o něco tenčí linka, ať nepřekryjí hlavy/podložku)
                    val sensorCount = state.sensors.size
                    for (sIdx in 0 until sensorCount) {
                        val color = SensorColors[sIdx % SensorColors.size]
                        drawCurve(color, strokeWidth = 2.8f) { it.sensors.getOrElse(sIdx) { 0f } }
                    }

                    // Podložka a tiskové hlavy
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
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun VisualControlTab(
    state: PrinterState,
    moonraker: MoonrakerClient,
    isWide: Boolean = false
) {
    val s = LocalStrings.current
    val isCs = s.tabPrinter == "Tiskárna"
    var stepMm by remember { mutableFloatStateOf(10f) }
    var extrudeMm by remember { mutableFloatStateOf(10f) }

    val motionAndExtruder: @Composable () -> Unit = {
        // Karta pohybu (Live X/Y/Z + Home + Motors Off + D-Pad + Z sloupec)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.axisMovement, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    AssistChip(
                        onClick = { moonraker.home() },
                        label = { Text("${s.homed}: ${state.homedAxes.ifBlank { s.none }.uppercase()}") }
                    )
                }

                // Live X / Y / Z pozice
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("X" to state.toolheadX, "Y" to state.toolheadY, "Z" to state.toolheadZ).forEach { (axis, v) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(axis, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            Text(
                                if (v != null) String.format(Locale.US, "%.2f", v) else "—",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Home All, Home X, Home Y, Home Z, Motors Off (M84)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { moonraker.home() },
                        modifier = Modifier.weight(1.2f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) { Text("Home", maxLines = 1) }
                    FilledTonalButton(
                        onClick = { moonraker.home("X") },
                        modifier = Modifier.weight(0.75f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("X", maxLines = 1) }
                    FilledTonalButton(
                        onClick = { moonraker.home("Y") },
                        modifier = Modifier.weight(0.75f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("Y", maxLines = 1) }
                    FilledTonalButton(
                        onClick = { moonraker.home("Z") },
                        modifier = Modifier.weight(0.75f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("Z", maxLines = 1) }
                    OutlinedButton(
                        onClick = { moonraker.sendGcode("M84") },
                        modifier = Modifier.weight(1.25f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) { Text("M84", maxLines = 1) }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.1f, 1f, 10f, 50f).forEach { step ->
                        FilterChip(
                            selected = stepMm == step,
                            onClick = { stepMm = step },
                            label = { Text(if (step < 1f) "$step mm" else "${step.toInt()} mm") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // X/Y kříž
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { moonraker.jog("Y", stepMm) },
                            modifier = Modifier.size(58.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Y+") }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = { moonraker.jog("X", -stepMm) },
                                modifier = Modifier.size(58.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "X-") }

                            Button(
                                onClick = { moonraker.home("X Y") },
                                modifier = Modifier.size(58.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) { Icon(Icons.Default.Home, contentDescription = "Home XY") }

                            FilledTonalButton(
                                onClick = { moonraker.jog("X", stepMm) },
                                modifier = Modifier.size(58.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "X+") }
                        }

                        FilledTonalButton(
                            onClick = { moonraker.jog("Y", -stepMm) },
                            modifier = Modifier.size(58.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Y-") }
                    }

                    // Z sloupec
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { moonraker.jog("Z", stepMm, 1200) },
                            modifier = Modifier.size(width = 76.dp, height = 58.dp)
                        ) { Text("Z+") }

                        Button(
                            onClick = { moonraker.home("Z") },
                            modifier = Modifier.size(width = 76.dp, height = 58.dp)
                        ) { Text("Z ⌂") }

                        FilledTonalButton(
                            onClick = { moonraker.jog("Z", -stepMm, 1200) },
                            modifier = Modifier.size(width = 76.dp, height = 58.dp)
                        ) { Text("Z-") }
                    }
                }
            }
        }

        // Karta Extruderu + Toolheads + Rychlý předehřev
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Extruder (${state.activeExtruder})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                if (state.toolheads.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        state.toolheads.forEach { th ->
                            val isActive = state.activeExtruder == th.objectName
                            FilterChip(
                                selected = isActive,
                                onClick = { moonraker.selectToolhead(th.index) },
                                label = { Text("T${th.index} (${th.temp.toInt()}°)") }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { moonraker.detachToolhead() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) { Text(if (isCs) "Zaparkovat" else "Park") }
                    }
                }

                // Rychlý předehřev & Cooldown
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { moonraker.preheat(210, 60) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("PLA", maxLines = 1) }
                    FilledTonalButton(
                        onClick = { moonraker.preheat(240, 75) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("PETG", maxLines = 1) }
                    FilledTonalButton(
                        onClick = { moonraker.preheat(255, 100) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("ABS", maxLines = 1) }
                    OutlinedButton(
                        onClick = { moonraker.cooldownAll() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text(if (isCs) "Chladit" else "Cool", maxLines = 1) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(5f, 10f, 25f, 50f).forEach { amt ->
                        FilterChip(
                            selected = extrudeMm == amt,
                            onClick = { extrudeMm = amt },
                            label = { Text("${amt.toInt()} mm") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { moonraker.extrude(-extrudeMm) }, modifier = Modifier.weight(1f)) {
                        Text("Retract ${extrudeMm.toInt()} mm")
                    }
                    Button(onClick = { moonraker.extrude(extrudeMm) }, modifier = Modifier.weight(1f)) {
                        Text("Extrude ${extrudeMm.toInt()} mm")
                    }
                }
            }
        }
    }

    if (isWide) {
        if (LocalIsCarSurface.current) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        motionAndExtruder()
                        CalibrationAndShaperCard(state, moonraker)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BedMeshCard(state, moonraker)
                        PrintStatsAndTuningCard(state, moonraker)
                        PandaBreathAndChamberCard(state, moonraker)
                        DryerToolsCard(state, moonraker)
                        MoonrakerPowerDevicesCard(state, moonraker)
                        LightsAndFansSection(state, moonraker)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    motionAndExtruder()
                    CalibrationAndShaperCard(state, moonraker)
                }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BedMeshCard(state, moonraker)
                    PrintStatsAndTuningCard(state, moonraker)
                    PandaBreathAndChamberCard(state, moonraker)
                    DryerToolsCard(state, moonraker)
                    MoonrakerPowerDevicesCard(state, moonraker)
                    LightsAndFansSection(state, moonraker)
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            motionAndExtruder()
            PrintStatsAndTuningCard(state, moonraker)
            BedMeshCard(state, moonraker)
            CalibrationAndShaperCard(state, moonraker)
            PandaBreathAndChamberCard(state, moonraker)
            DryerToolsCard(state, moonraker)
            MoonrakerPowerDevicesCard(state, moonraker)
            LightsAndFansSection(state, moonraker)
        }
    }
}

@Composable
fun LightsAndFansSection(state: PrinterState, moonraker: MoonrakerClient) {
    val s = LocalStrings.current
    // Ovládání světel (LED / output_pin)
    if (state.lights.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.lightsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                state.lights.forEach { light ->
                    var sliderVal by remember(light.objectName, light.brightness) {
                        mutableFloatStateOf(light.brightness)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(light.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("${(sliderVal * 100).toInt()} %", style = MaterialTheme.typography.labelLarge)
                                Switch(
                                    checked = sliderVal > 0.01f,
                                    onCheckedChange = { on ->
                                        val target = if (on) 1f else 0f
                                        sliderVal = target
                                        moonraker.setLightBrightness(light, target)
                                    }
                                )
                            }
                        }
                        Slider(
                            value = sliderVal,
                            onValueChange = { sliderVal = it },
                            onValueChangeFinished = { moonraker.setLightBrightness(light, sliderVal) },
                            valueRange = 0f..1f
                        )
                    }
                }
            }
        }
    }

    // Ovládání ventilátorů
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

data class FilamentSlotInfo(
    val material: String = "PLA",
    val colorHex: Long = 0xFF2196F3,
    val temp: Int = 210
)

internal val MaterialPresets = listOf(
    "PLA" to 210,
    "PETG" to 240,
    "ABS" to 255,
    "ASA" to 255,
    "TPU" to 220,
    "PC" to 275,
    "PA-CF" to 275
)

internal fun defaultTempForMaterial(mat: String): Int {
    val m = mat.uppercase(Locale.US)
    return when {
        m.contains("PC") || m.contains("PA") || m.contains("NYLON") -> 275
        m.contains("ABS") || m.contains("ASA") -> 255
        m.contains("HIPS") -> 245
        m.contains("PETG") || m.contains("PP") -> 240
        m.contains("TPU") || m.contains("TPE") -> 220
        m.contains("PLA+") -> 215
        else -> 210
    }
}

val FilamentPalette = listOf(
    0xFF212121L, // Černá
    0xFFF5F5F5L, // Bílá
    0xFF9E9E9EL, // Šedá
    0xFFE53935L, // Červená
    0xFFFB8C00L, // Oranžová
    0xFFFDD835L, // Žlutá
    0xFF43A047L, // Zelená
    0xFF1E88E5L, // Modrá
    0xFF8E24AAL, // Fialová
    0xFF6D4C41L  // Hnědá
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilamentHeadsTab(
    state: PrinterState,
    moonraker: MoonrakerClient,
    isWide: Boolean = false,
    isSnapmakerCloud: Boolean = false
) {
    val s = LocalStrings.current
    val f = rememberPrinterToolsStrings()
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("u1_filaments", Context.MODE_PRIVATE) }

    var slots by remember {
        mutableStateOf(
            List(4) { i ->
                FilamentSlotInfo(
                    material = prefs.getString("mat_$i", "PLA") ?: "PLA",
                    colorHex = prefs.getLong("col_$i", FilamentPalette[i % FilamentPalette.size]),
                    temp = prefs.getInt("tmp_$i", 210)
                )
            }
        )
    }

    var editingIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(state.connected, state.multiAce.detected, state.aceUnits.size) {
        if (state.connected && (state.multiAce.detected || state.aceUnits.isNotEmpty())) {
            moonraker.refreshAceState()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Horní panel
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.headsAndFilaments, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }

        SpoolmanCard(state, moonraker)
        MultiAceCard(state, moonraker, isWide, isSnapmakerCloud)

        // Karty pro hlavy (na šířku v mřížce 2x2, na výšku pod sebou)
        state.toolheads.withIndex().toList().chunked(if (isWide) 2 else 1).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { (idx, tool) ->
                    val localInfo = slots.getOrElse(idx) { FilamentSlotInfo(colorHex = FilamentPalette[idx % FilamentPalette.size]) }
                    val info = resolveFilamentSlot(tool, localInfo)
                    val isActive = state.activeExtruder == tool.objectName
                    val subLabel = listOfNotNull(
                        tool.filamentVendor?.takeIf { it.isNotBlank() },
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
                if (isWide && rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }

    // Dialog pro úpravu materiálu, barvy a teploty
    editingIndex?.let { idx ->
        val editTool = state.toolheads.getOrNull(idx)
        val localCur = slots.getOrElse(idx) { FilamentSlotInfo(colorHex = FilamentPalette[idx % FilamentPalette.size]) }
        val current = resolveFilamentSlot(editTool, localCur)
        val aceDriven = editTool != null && editTool.aceIndex != null && editTool.aceSlot != null && !editTool.feeder && !editTool.manual && state.multiAce.detected
        val canEditPrinter = aceDriven || editTool?.filamentEditable != false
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
                        add(clean to defaultTempForMaterial(clean))
                    }
                }
            }
        }

        AppAlertDialog(
            onDismissRequest = { editingIndex = null },
            title = {
                val aceTag = if (aceDriven) " (ACE #${editTool.aceIndex + 1} #${editTool.aceSlot + 1})" else ""
                val rfidTag = if (editTool?.filamentOfficial == true) " (RFID)" else ""
                Text("T$idx – ${s.material}$aceTag$rfidTag")
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(s.material, style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        presetsWithCurrent.forEach { (mat, presetTemp) ->
                            FilterChip(
                                selected = selectedMat.equals(mat, ignoreCase = true),
                                enabled = canEditPrinter,
                                onClick = {
                                    selectedMat = mat
                                    selectedTemp = presetTemp
                                },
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
                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier.fillMaxWidth()
                        ) {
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
                    val updated = FilamentSlotInfo(cleanMat, parsedColor, selectedTemp)
                    slots = slots.toMutableList().also {
                        while (it.size <= idx) it.add(FilamentSlotInfo())
                        it[idx] = updated
                    }
                    prefs.edit {
                        putString("mat_$idx", cleanMat)
                        putLong("col_$idx", parsedColor)
                        putInt("tmp_$idx", selectedTemp)
                    }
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

@Composable
private fun ExcludeBedMap(
    state: PrinterState,
    selectedObjectName: String?,
    bedW: Float,
    bedH: Float,
    frontLabel: String,
    onSelectObject: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF141414))
            .onSizeChanged { canvasSize = it }
            .pointerInput(state.excludeObjects, canvasSize, bedW, bedH) {
                detectTapGestures { tapOffset ->
                    if (canvasSize.width == 0 || canvasSize.height == 0) return@detectTapGestures
                    val tapX = state.bedMinX + (tapOffset.x / canvasSize.width) * bedW
                    val tapY = state.bedMinY + (1f - (tapOffset.y / canvasSize.height)) * bedH

                    val hitPoly = state.excludeObjects.firstOrNull { obj ->
                        obj.polygon.size >= 3 && isPointInPolygon(tapX, tapY, obj.polygon)
                    }
                    val hit = hitPoly ?: state.excludeObjects
                        .filter { it.centerX != null && it.centerY != null }
                        .minByOrNull { hypot(it.centerX!! - tapX, it.centerY!! - tapY) }
                        ?.takeIf { hypot(it.centerX!! - tapX, it.centerY!! - tapY) <= 25f }

                    if (hit != null) {
                        onSelectObject(hit.name)
                    }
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
                    drawPath(
                        path,
                        color = baseColor,
                        style = Stroke(width = if (isSelected) 5f else 2.5f)
                    )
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
            "$frontLabel (${bedW.toInt()}×${bedH.toInt()} mm)",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExcludeObjectDialog(
    state: PrinterState,
    moonraker: MoonrakerClient,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val isCarSurface = LocalIsCarSurface.current
    val config = LocalConfiguration.current
    val density = LocalDensity.current

    var selectedObjectName by remember { mutableStateOf<String?>(null) }
    var confirmObjectName by remember { mutableStateOf<String?>(null) }

    val bedW = (state.bedMaxX - state.bedMinX).coerceAtLeast(10f)
    val bedH = (state.bedMaxY - state.bedMinY).coerceAtLeast(10f)
    val mapRatio = (bedW / bedH).coerceIn(0.7f, 1.4f)

    val legendRow: @Composable () -> Unit = {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LegendDot(s.statusActive, Color(0xFF40C4FF))
            LegendDot(s.statusPrinting, Color(0xFF69F0AE))
            LegendDot(s.statusSelected, Color(0xFFFFD740))
            LegendDot(s.statusExcluded, Color(0xFFFF5252))
        }
    }

    val objectListContent: @Composable () -> Unit = {
        val selectedObj = state.excludeObjects.firstOrNull { it.name == selectedObjectName }
        if (selectedObj != null) {
            val isExcluded = selectedObj.name in state.excludedObjectNames
            Card(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, Color(0xFFFFD740))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(selectedObj.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (isExcluded) s.statusExcluded else s.statusSelected,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    }
                    if (!isExcluded) {
                        Button(
                            onClick = { confirmObjectName = selectedObj.name },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text(s.excludeAction) }
                    }
                }
            }
        } else {
            Text(s.tapPartHint, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
        }

        state.excludeObjects.forEach { obj ->
            val isExcluded = obj.name in state.excludedObjectNames
            val isSelected = obj.name == selectedObjectName
            val isCurrent = obj.name == state.currentObject

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedObjectName = obj.name },
                border = if (isSelected) BorderStroke(1.dp, Color(0xFFFFD740)) else null,
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        isExcluded -> Color(0xFF2B1B1B)
                        isCurrent -> Color(0xFF1B2B22)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = obj.name,
                            fontWeight = FontWeight.Bold,
                            color = if (isExcluded) Color.Gray else Color.Unspecified,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            isExcluded -> s.statusExcluded
                            isCurrent -> s.statusPrinting
                            else -> s.statusActive
                        }
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    }

                    if (isExcluded) {
                        Text(s.statusExcluded, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF5252))
                    } else {
                        OutlinedButton(
                            onClick = { confirmObjectName = obj.name },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text(s.excludeAction) }
                    }
                }
            }
        }
    }

    if (isCarSurface || config.screenWidthDp >= 500) {
        val maxDialogH = if (isCarSurface) {
            (config.screenHeightDp * 0.90f).coerceAtLeast(240f).dp
        } else {
            540.dp
        }
        var contentWidthDp by remember { mutableStateOf(520.dp) }

        AppDialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 780.dp)
                    .heightIn(max = maxDialogH)
                    .padding(if (isCarSurface) 8.dp else 14.dp),
                shape = AlertDialogDefaults.shape,
                color = AlertDialogDefaults.containerColor,
                tonalElevation = AlertDialogDefaults.TonalElevation
            ) {
                Column(
                    modifier = Modifier
                        .padding(if (isCarSurface) 12.dp else 18.dp)
                        .onSizeChanged { sz ->
                            contentWidthDp = with(density) { sz.width.toDp() }
                        },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.excludeTitle,
                            style = if (isCarSurface) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(onClick = onDismiss) { Text(s.close) }
                    }

                    if (state.excludeObjects.isEmpty()) {
                        Text(s.excludeNoObjects, style = MaterialTheme.typography.bodyMedium)
                    } else if (contentWidthDp >= 420.dp) {
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(0.95f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                legendRow()
                                var mapAreaSize by remember { mutableStateOf(IntSize.Zero) }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 120.dp, max = if (isCarSurface) 220.dp else 360.dp)
                                        .onSizeChanged { mapAreaSize = it },
                                    contentAlignment = Alignment.Center
                                ) {
                                    val mapMod = if (mapAreaSize.width > 0 && mapAreaSize.height > 0) {
                                        val availW = with(density) { mapAreaSize.width.toDp().value }
                                        val availH = with(density) { mapAreaSize.height.toDp().value }
                                        val targetW = minOf(availW, availH * mapRatio)
                                        val targetH = targetW / mapRatio
                                        Modifier.size(width = targetW.dp, height = targetH.dp)
                                    } else {
                                        Modifier.height(if (isCarSurface) 170.dp else 260.dp).aspectRatio(mapRatio)
                                    }
                                    ExcludeBedMap(
                                        state = state,
                                        selectedObjectName = selectedObjectName,
                                        bedW = bedW,
                                        bedH = bedH,
                                        frontLabel = s.frontLabel,
                                        onSelectObject = { selectedObjectName = it },
                                        modifier = mapMod
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1.05f)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                objectListContent()
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            legendRow()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(165.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                ExcludeBedMap(
                                    state = state,
                                    selectedObjectName = selectedObjectName,
                                    bedW = bedW,
                                    bedH = bedH,
                                    frontLabel = s.frontLabel,
                                    onSelectObject = { selectedObjectName = it },
                                    modifier = Modifier.fillMaxHeight().aspectRatio(mapRatio)
                                )
                            }
                            objectListContent()
                        }
                    }
                }
            }
        }
    } else {
        AppAlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(s.excludeTitle) },
            text = {
                if (state.excludeObjects.isEmpty()) {
                    Text(s.excludeNoObjects, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        legendRow()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(230.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ExcludeBedMap(
                                state = state,
                                selectedObjectName = selectedObjectName,
                                bedW = bedW,
                                bedH = bedH,
                                frontLabel = s.frontLabel,
                                onSelectObject = { selectedObjectName = it },
                                modifier = Modifier.fillMaxHeight().aspectRatio(mapRatio)
                            )
                        }
                        objectListContent()
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text(s.close) }
            }
        )
    }

    confirmObjectName?.let { nameToExclude ->
        AppAlertDialog(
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

private fun isPointInPolygon(x: Float, y: Float, poly: List<Pair<Float, Float>>): Boolean {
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

fun Modifier.cameraTransform(
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    rotation: Int
): Modifier = if (!flipHorizontal && !flipVertical && (rotation % 360 == 0)) {
    this
} else {
    this.graphicsLayer {
        scaleX = if (flipHorizontal) -1f else 1f
        scaleY = if (flipVertical) -1f else 1f
        rotationZ = rotation.toFloat()
    }
}

private val mjpegOkHttpClient: okhttp3.OkHttpClient by lazy {
    okhttp3.OkHttpClient.Builder()
        .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .build()
}

private fun decodeMjpegBitmap(bytes: ByteArray, maxWidth: Int = 1280): android.graphics.Bitmap? {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    if (bounds.outWidth > maxWidth) {
        while ((bounds.outWidth / sample) > maxWidth) {
            sample *= 2
        }
    }
    val opts = android.graphics.BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
    }
    return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

@Composable
fun MjpegStreamView(
    url: String,
    alternateUrl: String = "",
    remoteToken: String = "",
    flipHorizontal: Boolean = false,
    flipVertical: Boolean = false,
    rotation: Int = 0,
    modifier: Modifier = Modifier,
    onStatus: (String) -> Unit = {},
    onFatalError: ((String) -> Unit)? = null
) {
    val s = LocalStrings.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var bitmap by remember(url, alternateUrl) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var statusText by remember(url, alternateUrl) { mutableStateOf("MJPEG...") }

    LaunchedEffect(url, alternateUrl, remoteToken, lifecycleOwner) {
        val cleanToken = remoteToken.trim()
        val authValue = if (cleanToken.isNotBlank()) {
            if (cleanToken.startsWith("Bearer ", true) || cleanToken.startsWith("Basic ", true)) {
                cleanToken
            } else {
                "Bearer $cleanToken"
            }
        } else {
            ""
        }

        var activeUrl = url
        var triedAlternate = false
        var consecutiveErrors = 0
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                var switchedToAlternate = false
                try {
                    statusText = "MJPEG..."
                    onStatus("MJPEG...")
                    val reqBuilder = okhttp3.Request.Builder().url(activeUrl).get()
                    if (activeUrl.startsWith("https://", true) && authValue.isNotBlank()) {
                        reqBuilder.header("Authorization", authValue)
                    }
                    withContext(Dispatchers.IO) {
                        mjpegOkHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                            if (!res.isSuccessful) {
                                if ((res.code == 404 || res.code == 502) &&
                                    !triedAlternate &&
                                    alternateUrl.isNotBlank() &&
                                    alternateUrl != activeUrl
                                ) {
                                    triedAlternate = true
                                    activeUrl = alternateUrl
                                    switchedToAlternate = true
                                    return@use
                                }
                                val msg = "MJPEG HTTP ${res.code}"
                                withContext(Dispatchers.Main) {
                                    statusText = msg
                                    onStatus(msg)
                                }
                                consecutiveErrors++
                                if (consecutiveErrors >= 2) {
                                    withContext(Dispatchers.Main) { onFatalError?.invoke(msg) }
                                }
                                return@use
                            }
                            val input = res.body?.byteStream() ?: throw Exception(s.emptyResponse)
                            val buf = ByteArray(8192)
                            val jpegOut = java.io.ByteArrayOutputStream(65536)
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
                                            val bmp = runCatching { decodeMjpegBitmap(bytes) }.getOrNull()
                                            if (bmp != null) {
                                                consecutiveErrors = 0
                                                withContext(Dispatchers.Main) {
                                                    bitmap = bmp
                                                    statusText = "MJPEG OK"
                                                    onStatus("MJPEG OK")
                                                }
                                            }
                                            inJpeg = false
                                        }
                                    }
                                    prevByte = b
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (!triedAlternate && alternateUrl.isNotBlank() && alternateUrl != activeUrl) {
                        triedAlternate = true
                        activeUrl = alternateUrl
                        switchedToAlternate = true
                    } else {
                        val msg = "MJPEG: ${e.message ?: "error"}"
                        statusText = msg
                        onStatus(msg)
                        consecutiveErrors++
                        if (consecutiveErrors >= 2) {
                            onFatalError?.invoke(msg)
                        }
                    }
                }
                if (!switchedToAlternate) {
                    delay(3000L)
                }
            }
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        val cur = bitmap
        if (cur != null) {
            androidx.compose.foundation.Image(
                bitmap = cur.asImageBitmap(),
                contentDescription = "MJPEG",
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .cameraTransform(flipHorizontal, flipVertical, rotation)
            )
        } else {
            Text(
                text = statusText,
                color = Color.LightGray,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun Media3StreamView(
    url: String,
    protocol: WebcamProtocol,
    remoteToken: String = "",
    flipHorizontal: Boolean = false,
    flipVertical: Boolean = false,
    rotation: Int = 0,
    modifier: Modifier = Modifier,
    onStatus: (String) -> Unit = {},
    onFatalError: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val label = when (protocol) {
        WebcamProtocol.HLS -> "HLS"
        WebcamProtocol.RTSP -> "RTSP"
        else -> "Video"
    }
    var statusText by remember(url, protocol) { mutableStateOf("$label: připojuji...") }
    var hasVideoFrame by remember(url, protocol) { mutableStateOf(false) }

    val exoPlayer = remember(url, protocol, remoteToken) {
        val cleanToken = remoteToken.trim()
        val okClient = okhttp3.OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                if (req.url.isHttps && cleanToken.isNotBlank() && req.header("Authorization") == null) {
                    val value = if (cleanToken.startsWith("Bearer ", true) || cleanToken.startsWith("Basic ", true)) {
                        cleanToken
                    } else {
                        "Bearer $cleanToken"
                    }
                    chain.proceed(req.newBuilder().header("Authorization", value).build())
                } else {
                    chain.proceed(req)
                }
            }
            .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .build()

        val dsFactory = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(okClient)
        val msFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dsFactory)

        androidx.media3.exoplayer.ExoPlayer.Builder(context)
            .setMediaSourceFactory(msFactory)
            .build()
            .apply {
                volume = 0f
                repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL
                playWhenReady = true
            }
    }

    DisposableEffect(exoPlayer, url, protocol) {
        onStatus("$label: připojuji...")
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    androidx.media3.common.Player.STATE_BUFFERING -> {
                        val m = "$label: buffering..."
                        statusText = m
                        onStatus(m)
                    }
                    androidx.media3.common.Player.STATE_READY -> {
                        val m = "$label OK"
                        statusText = m
                        onStatus(m)
                    }
                    androidx.media3.common.Player.STATE_ENDED -> {
                        exoPlayer.seekToDefaultPosition()
                        exoPlayer.prepare()
                    }
                    else -> Unit
                }
            }

            override fun onRenderedFirstFrame() {
                hasVideoFrame = true
                statusText = "$label OK"
                onStatus("$label OK")
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val m = "$label chyba: ${error.errorCodeName}"
                statusText = m
                onStatus(m)
                onFatalError?.invoke(m)
            }
        }
        exoPlayer.addListener(listener)

        runCatching {
            if (protocol == WebcamProtocol.RTSP) {
                val rtspFactory = androidx.media3.exoplayer.rtsp.RtspMediaSource.Factory()
                    .setForceUseRtpTcp(true)
                exoPlayer.setMediaSource(
                    rtspFactory.createMediaSource(androidx.media3.common.MediaItem.fromUri(url))
                )
            } else {
                exoPlayer.setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
            }
            exoPlayer.prepare()
        }.onFailure { err ->
            val m = "$label chyba: ${err.message}"
            statusText = m
            onStatus(m)
            onFatalError?.invoke(m)
        }

        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> exoPlayer.playWhenReady = false
                Lifecycle.Event.ON_START -> exoPlayer.playWhenReady = true
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                val aspectLayout = androidx.media3.ui.AspectRatioFrameLayout(ctx).apply {
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
                val textureView = android.view.TextureView(ctx)
                aspectLayout.addView(
                    textureView,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                exoPlayer.setVideoTextureView(textureView)
                exoPlayer.addListener(object : androidx.media3.common.Player.Listener {
                    override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                        if (videoSize.width > 0 && videoSize.height > 0) {
                            val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                            aspectLayout.setAspectRatio(ratio)
                        }
                    }
                })
                aspectLayout
            },
            modifier = Modifier
                .fillMaxSize()
                .cameraTransform(flipHorizontal, flipVertical, rotation)
        )
        if (!hasVideoFrame) {
            Text(
                text = statusText,
                color = Color.LightGray,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
fun FullscreenCameraDialog(
    cameraUrl: String,
    alternateUrl: String = "",
    webrtcMode: WebRtcMode,
    camMode: AndroidCamMode = AndroidCamMode.WEBRTC,
    remoteToken: String = "",
    flipHorizontal: Boolean = false,
    flipVertical: Boolean = false,
    rotation: Int = 0,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(camMode.name) }
    var clientRef by remember { mutableStateOf<WebRtcClient?>(null) }

    DisposableEffect(Unit) {
        val activity = context as? Activity
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        onDispose {
            clientRef?.release()
            activity?.requestedOrientation = originalOrientation
        }
    }

    AppDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
        SideEffect {
            dialogWindowProvider?.window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .systemBarsPadding()
        ) {
            when (camMode) {
                AndroidCamMode.WEBRTC -> {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).also { renderer ->
                                renderer.setMirror(flipHorizontal)
                                val client = WebRtcClient(ctx, renderer, { st -> status = st })
                                clientRef = client
                                if (cameraUrl.isNotBlank()) {
                                    client.start(cameraUrl, webrtcMode, remoteToken)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                AndroidCamMode.HLS -> {
                    Media3StreamView(
                        url = cameraUrl,
                        protocol = WebcamProtocol.HLS,
                        remoteToken = remoteToken,
                        flipHorizontal = flipHorizontal,
                        flipVertical = flipVertical,
                        rotation = rotation,
                        modifier = Modifier.fillMaxSize(),
                        onStatus = { status = it }
                    )
                }
                AndroidCamMode.RTSP -> {
                    Media3StreamView(
                        url = cameraUrl,
                        protocol = WebcamProtocol.RTSP,
                        remoteToken = remoteToken,
                        flipHorizontal = flipHorizontal,
                        flipVertical = flipVertical,
                        rotation = rotation,
                        modifier = Modifier.fillMaxSize(),
                        onStatus = { status = it }
                    )
                }
                AndroidCamMode.VIDEO -> {
                    Media3StreamView(
                        url = cameraUrl,
                        protocol = WebcamProtocol.VIDEO_STREAM,
                        remoteToken = remoteToken,
                        flipHorizontal = flipHorizontal,
                        flipVertical = flipVertical,
                        rotation = rotation,
                        modifier = Modifier.fillMaxSize(),
                        onStatus = { status = it }
                    )
                }
                else -> {
                    MjpegStreamView(
                        url = cameraUrl,
                        alternateUrl = alternateUrl,
                        remoteToken = remoteToken,
                        flipHorizontal = flipHorizontal,
                        flipVertical = flipVertical,
                        rotation = rotation,
                        modifier = Modifier.fillMaxSize(),
                        onStatus = { status = it }
                    )
                }
            }

            Text(
                text = status,
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            )

            FilledTonalIconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = null)
            }
        }
    }
}

fun loadFilamentSlots(context: Context): List<FilamentSlotInfo> {
    val prefs = context.getSharedPreferences("u1_filaments", Context.MODE_PRIVATE)
    return List(4) { i ->
        FilamentSlotInfo(
            material = prefs.getString("mat_$i", "PLA") ?: "PLA",
            colorHex = prefs.getLong("col_$i", FilamentPalette[i % FilamentPalette.size]),
            temp = prefs.getInt("tmp_$i", 210)
        )
    }
}

@Composable
fun SensorsAndFansSection(state: PrinterState, moonraker: MoonrakerClient) {
    // Další teploty (komora, motory, MCU, host...)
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
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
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
}

val LocalIsCarSurface = staticCompositionLocalOf { false }

class CarOverlayEntry(
    val id: Any,
    val onDismiss: MutableState<() -> Unit>,
    val content: MutableState<@Composable () -> Unit>
)

class CarOverlayHost {
    val entries = mutableStateListOf<CarOverlayEntry>()

    val hasEntries: Boolean
        get() = entries.isNotEmpty()

    fun upsert(id: Any, onDismiss: () -> Unit, content: @Composable () -> Unit) {
        val existing = entries.firstOrNull { it.id == id }
        if (existing != null) {
            existing.onDismiss.value = onDismiss
            existing.content.value = content
        } else {
            entries.add(
                CarOverlayEntry(
                    id = id,
                    onDismiss = mutableStateOf(onDismiss),
                    content = mutableStateOf(content)
                )
            )
        }
    }

    fun remove(id: Any) {
        entries.removeAll { it.id == id }
    }

    fun dismissTop(): Boolean {
        val top = entries.lastOrNull() ?: return false
        top.onDismiss.value.invoke()
        return true
    }
}

val LocalCarOverlayHost = staticCompositionLocalOf<CarOverlayHost?> { null }

@Composable
fun CarOverlayContainer(host: CarOverlayHost) {
    host.entries.forEach { entry ->
        key(entry.id) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { entry.onDismiss.value.invoke() },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {},
                    contentAlignment = Alignment.Center
                ) {
                    entry.content.value.invoke()
                }
            }
        }
    }
}

@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null
) {
    val overlayHost = LocalCarOverlayHost.current
    if (overlayHost == null) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            title = title,
            text = text
        )
        return
    }

    val overlayId = remember { Any() }
    val dialogContent: @Composable () -> Unit = {
        Surface(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 560.dp)
                .padding(16.dp),
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                title?.let {
                    ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                        it()
                    }
                }
                text?.let {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                            it()
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }

    SideEffect {
        overlayHost.upsert(overlayId, onDismissRequest, dialogContent)
    }
    DisposableEffect(overlayHost, overlayId) {
        onDispose { overlayHost.remove(overlayId) }
    }
}

@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit
) {
    val overlayHost = LocalCarOverlayHost.current
    if (overlayHost == null) {
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = properties,
            content = content
        )
        return
    }

    val overlayId = remember { Any() }
    SideEffect {
        overlayHost.upsert(overlayId, onDismissRequest, content)
    }
    DisposableEffect(overlayHost, overlayId) {
        onDispose { overlayHost.remove(overlayId) }
    }
}