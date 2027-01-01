package cz.klipper.klippercontrol

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
fun DesktopControlTab(
    state: PrinterState,
    moonraker: MoonrakerClient,
    dryerController: DryerController,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val isCs = s.tabPrinter == "Tiskárna"
    var stepMm by remember { mutableFloatStateOf(10f) }
    var extrudeMm by remember { mutableFloatStateOf(10f) }

    val motionAndExtruder: @Composable () -> Unit = {
        // Pohyb D-Pad + Live X/Y/Z + Home X/Y/Z/All + Motors Off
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

                // Live X / Y / Z readout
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
                                if (v != null) String.format(Locale.US, "%.2f mm", v) else "—",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Home All, Home X, Home Y, Home Z, Motors Off
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { moonraker.home() },
                        modifier = Modifier.weight(1.2f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) { Text("Home All", maxLines = 1) }
                    FilledTonalButton(
                        onClick = { moonraker.home("X") },
                        modifier = Modifier.weight(0.8f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("X", maxLines = 1) }
                    FilledTonalButton(
                        onClick = { moonraker.home("Y") },
                        modifier = Modifier.weight(0.8f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("Y", maxLines = 1) }
                    FilledTonalButton(
                        onClick = { moonraker.home("Z") },
                        modifier = Modifier.weight(0.8f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("Z", maxLines = 1) }
                    OutlinedButton(
                        onClick = { moonraker.sendGcode("M84") },
                        modifier = Modifier.weight(1.2f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) { Text("Motors Off", maxLines = 1) }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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

        // Nástrojové hlavy + Extruder + Předehřev
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

                // Quick Preheat & Cooldown
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(
                        onClick = { moonraker.preheat(210, 60) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("PLA 210/60", maxLines = 1) }
                    FilledTonalButton(
                        onClick = { moonraker.preheat(240, 75) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("PETG 240/75", maxLines = 1) }
                    FilledTonalButton(
                        onClick = { moonraker.preheat(255, 100) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text("ABS 255/100", maxLines = 1) }
                    OutlinedButton(
                        onClick = { moonraker.cooldownAll() },
                        modifier = Modifier.weight(0.9f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF38BDF8)),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) { Text(if (isCs) "Vypnout" else "Cooldown", maxLines = 1) }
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

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            motionAndExtruder()
            DesktopPrintStatsAndTuningCard(state, moonraker)
            DesktopBedMeshCard(state, moonraker)
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DesktopCalibrationAndShaperCard(state, moonraker)
            DesktopPandaBreathAndChamberCard(state, moonraker)
            DesktopDryerToolsCard(state, moonraker, dryerController)
            DesktopMoonrakerPowerDevicesCard(state, moonraker)
            DesktopLightsAndFansSection(state, moonraker)
        }
    }
}

@Composable
fun DesktopLightsAndFansSection(state: PrinterState, moonraker: MoonrakerClient) {
    val s = LocalStrings.current

    if (state.lights.isNotEmpty()) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.lightsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                state.lights.forEach { light ->
                    var sliderVal by remember(light.objectName, light.brightness) { mutableFloatStateOf(light.brightness) }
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
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
