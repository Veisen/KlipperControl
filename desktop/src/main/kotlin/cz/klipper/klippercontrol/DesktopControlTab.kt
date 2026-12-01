package cz.klipper.klippercontrol

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun DesktopControlTab(
    state: PrinterState,
    moonraker: MoonrakerClient,
    modifier: Modifier = Modifier
) {
    var stepMm by remember { mutableFloatStateOf(10f) }
    var extrudeMm by remember { mutableFloatStateOf(10f) }

    val motionAndExtruder: @Composable () -> Unit = {
        // Pohyb D-Pad
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val s = LocalStrings.current
                    Text(s.axisMovement, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    AssistChip(
                        onClick = { moonraker.home() },
                        label = {
                            val s2 = LocalStrings.current
                            Text("${s2.homed}: ${state.homedAxes.ifBlank { s2.none }.uppercase()}")
                        }
                    )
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

        // Extruder
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Extruder (${state.activeExtruder})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
            DesktopBedMeshCard(state, moonraker)
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DesktopCalibrationAndShaperCard(state, moonraker)
            DesktopPandaBreathAndChamberCard(state, moonraker)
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
