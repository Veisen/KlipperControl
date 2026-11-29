package cz.klipper.klippercontrol

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.PI
import kotlin.math.roundToInt

private const val FILAMENT_CROSS_SECTION_175 = PI * (1.75 / 2.0) * (1.75 / 2.0) // ~2.405 mm²

@Composable
fun PrintStatsAndTuningCard(state: PrinterState, moonraker: MoonrakerClient) {
    val s = LocalStrings.current
    var showLimits by remember { mutableStateOf(false) }

    val remainingSec: Double = when {
        state.printState != "printing" && state.printState != "paused" -> 0.0
        state.estimatedTimeSec > 0 && state.printDurationSec > 0 ->
            (state.estimatedTimeSec - state.printDurationSec).coerceAtLeast(0.0)
        state.progress > 0.02f && state.printDurationSec > 0 ->
            ((state.printDurationSec / state.progress) - state.printDurationSec).coerceAtLeast(0.0)
        else -> 0.0
    }

    val etaText = if (remainingSec > 0) {
        val finishMs = System.currentTimeMillis() + (remainingSec * 1000).toLong()
        val finishClock = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(finishMs))
        val h = (remainingSec / 3600).toInt()
        val m = ((remainingSec % 3600) / 60).toInt()
        val remStr = if (h > 0) "${h}h ${m}m" else "${m}m"
        "$remStr (${s.etaFinishAt} $finishClock)"
    } else "—"

    val volumetricFlow = (state.liveExtruderVelocity * FILAMENT_CROSS_SECTION_175).coerceAtLeast(0.0)
    val filamentMeters = state.filamentUsedMm / 1000.0

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Vrstvy, Filament a ETA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(s.layerLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (state.totalLayers > 0) "${state.currentLayer} / ${state.totalLayers}" else "—",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(s.filamentLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (filamentMeters > 0.005) String.format(Locale.US, "%.2f m", filamentMeters) else "—",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(s.etaLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(etaText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }

            // Živá telemetrie pohybu (rychlost, objemový průtok, výška Z)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryTile(
                    label = s.speedLabel,
                    value = String.format(Locale.US, "%.0f mm/s", state.liveVelocity),
                    subValue = if (state.requestedSpeed > 0.5) {
                        String.format(Locale.US, "req %.0f", state.requestedSpeed)
                    } else null,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    label = s.flowLabel,
                    value = String.format(Locale.US, "%.1f mm³/s", volumetricFlow),
                    subValue = if (state.liveExtruderVelocity > 0.05) {
                        String.format(Locale.US, "%.1f mm/s", state.liveExtruderVelocity)
                    } else null,
                    modifier = Modifier.weight(1f)
                )
                TelemetryTile(
                    label = "Z",
                    value = state.toolheadZ?.let { String.format(Locale.US, "%.2f mm", it) } ?: "—",
                    subValue = null,
                    modifier = Modifier.weight(0.85f)
                )
            }

            HorizontalDivider()

            // Babystepping (Z-offset)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.zOffsetLabel, style = MaterialTheme.typography.labelLarge)
                Text(
                    String.format(Locale.US, "%+.3f mm", state.zOffset),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(-0.05, -0.01, 0.01, 0.05).forEach { step ->
                    OutlinedButton(
                        onClick = { moonraker.adjustZOffset(step) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text(String.format(Locale.US, "%+.2f", step), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Rychlost (M220) a Flow (M221)
            FactorRow(
                title = s.speedLabel,
                value = state.speedFactor,
                onAdjust = { moonraker.setSpeedFactor(state.speedFactor + it) },
                onReset = { moonraker.setSpeedFactor(100) }
            )
            FactorRow(
                title = s.flowLabel,
                value = state.extrudeFactor,
                onAdjust = { moonraker.setExtrudeFactor(state.extrudeFactor + it) },
                onReset = { moonraker.setExtrudeFactor(100) }
            )

            HorizontalDivider()

            // Rozbalovací sekce: Limity pohybu, Pressure Advance a Firmware Retraction
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showLimits = !showLimits }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        s.motionLimitsTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "V: %.0f • A: %.0f • SCV: %.1f • PA: %.3f",
                            state.maxVelocity, state.maxAccel, state.squareCornerVelocity, state.pressureAdvance
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Icon(
                    imageVector = if (showLimits) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null
                )
            }

            if (showLimits) {
                val maxVelUpper = maxOf(500f, state.maxVelocity.toFloat() * 1.5f)
                TuningSliderRow(
                    label = s.maxVelocityLabel,
                    value = state.maxVelocity.toFloat().coerceAtLeast(10f),
                    range = 10f..maxVelUpper,
                    formatValue = { "${it.roundToInt()} mm/s" },
                    onCommit = { moonraker.setVelocityLimit(velocity = it.roundToInt().toDouble()) }
                )

                val maxAccelUpper = maxOf(15000f, state.maxAccel.toFloat() * 1.5f)
                TuningSliderRow(
                    label = s.maxAccelLabel,
                    value = state.maxAccel.toFloat().coerceAtLeast(500f),
                    range = 500f..maxAccelUpper,
                    formatValue = { "${(it / 100f).roundToInt() * 100} mm/s²" },
                    onCommit = {
                        val snapped = ((it / 100f).roundToInt() * 100).toDouble()
                        moonraker.setVelocityLimit(accel = snapped)
                    }
                )

                if (state.minCruiseRatio != null) {
                    TuningSliderRow(
                        label = s.minCruiseRatioLabel,
                        value = state.minCruiseRatio.toFloat().coerceIn(0f, 0.95f),
                        range = 0f..0.95f,
                        formatValue = { String.format(Locale.US, "%.2f", it) },
                        onCommit = { moonraker.setVelocityLimit(minCruiseRatio = it.toDouble()) }
                    )
                } else if (state.maxAccelToDecel != null && state.maxAccelToDecel > 0.0) {
                    val atdUpper = maxOf(10000f, state.maxAccel.toFloat())
                    TuningSliderRow(
                        label = s.accelToDecelLabel,
                        value = state.maxAccelToDecel.toFloat().coerceIn(250f, atdUpper),
                        range = 250f..atdUpper,
                        formatValue = { "${(it / 100f).roundToInt() * 100} mm/s²" },
                        onCommit = {
                            val snapped = ((it / 100f).roundToInt() * 100).toDouble()
                            moonraker.setVelocityLimit(accelToDecel = snapped)
                        }
                    )
                }

                val scvUpper = maxOf(20f, state.squareCornerVelocity.toFloat() * 2f)
                TuningSliderRow(
                    label = s.scvLabel,
                    value = state.squareCornerVelocity.toFloat().coerceIn(0.5f, scvUpper),
                    range = 0.5f..scvUpper,
                    formatValue = { String.format(Locale.US, "%.1f mm/s", it) },
                    onCommit = { moonraker.setVelocityLimit(scv = it.toDouble()) }
                )

                HorizontalDivider()

                val paUpper = maxOf(0.15f, state.pressureAdvance.toFloat() * 2f)
                TuningSliderRow(
                    label = "${s.pressureAdvanceLabel} (${state.activeExtruder})",
                    value = state.pressureAdvance.toFloat().coerceIn(0f, paUpper),
                    range = 0f..paUpper,
                    formatValue = { String.format(Locale.US, "%.4f s", it) },
                    onCommit = { moonraker.setPressureAdvance(advance = it.toDouble(), extruder = state.activeExtruder) }
                )

                TuningSliderRow(
                    label = s.paSmoothTimeLabel,
                    value = state.smoothTime.toFloat().coerceIn(0.01f, 0.2f),
                    range = 0.01f..0.2f,
                    formatValue = { String.format(Locale.US, "%.3f s", it) },
                    onCommit = {
                        moonraker.setPressureAdvance(
                            advance = state.pressureAdvance,
                            smoothTime = it.toDouble(),
                            extruder = state.activeExtruder
                        )
                    }
                )

                if (state.hasFirmwareRetraction) {
                    HorizontalDivider()
                    Text(
                        s.fwRetractionTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TuningSliderRow(
                        label = s.retractLengthLabel,
                        value = state.retractLength.toFloat().coerceIn(0f, 10f),
                        range = 0f..10f,
                        formatValue = { String.format(Locale.US, "%.2f mm", it) },
                        onCommit = { moonraker.setFirmwareRetraction(retractLength = it.toDouble()) }
                    )
                    TuningSliderRow(
                        label = s.retractSpeedLabel,
                        value = state.retractSpeed.toFloat().coerceIn(5f, 120f),
                        range = 5f..120f,
                        formatValue = { "${it.roundToInt()} mm/s" },
                        onCommit = { moonraker.setFirmwareRetraction(retractSpeed = it.roundToInt().toDouble()) }
                    )
                    TuningSliderRow(
                        label = s.unretractExtraLabel,
                        value = state.unretractExtraLength.toFloat().coerceIn(0f, 2f),
                        range = 0f..2f,
                        formatValue = { String.format(Locale.US, "%.2f mm", it) },
                        onCommit = { moonraker.setFirmwareRetraction(unretractExtra = it.toDouble()) }
                    )
                    TuningSliderRow(
                        label = s.unretractSpeedLabel,
                        value = state.unretractSpeed.toFloat().coerceIn(5f, 120f),
                        range = 5f..120f,
                        formatValue = { "${it.roundToInt()} mm/s" },
                        onCommit = { moonraker.setFirmwareRetraction(unretractSpeed = it.roundToInt().toDouble()) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    subValue: String?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.LightGray,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        if (!subValue.isNullOrBlank()) {
            Text(
                text = subValue,
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TuningSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    formatValue: (Float) -> String,
    onCommit: (Float) -> Unit
) {
    var sliderVal by remember(value) { mutableFloatStateOf(value.coerceIn(range.start, range.endInclusive)) }
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(
                formatValue(sliderVal),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = sliderVal,
            onValueChange = { sliderVal = it },
            onValueChangeFinished = { onCommit(sliderVal) },
            valueRange = range
        )
    }
}

@Composable
private fun FactorRow(
    title: String,
    value: Int,
    onAdjust: (Int) -> Unit,
    onReset: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            "$title: $value%",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        OutlinedButton(
            onClick = { onAdjust(-10) },
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.width(44.dp).height(32.dp)
        ) { Text("-10") }
        OutlinedButton(
            onClick = { onAdjust(-5) },
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.width(40.dp).height(32.dp)
        ) { Text("-5") }
        TextButton(
            onClick = onReset,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.width(44.dp).height(32.dp)
        ) { Text("100") }
        OutlinedButton(
            onClick = { onAdjust(5) },
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.width(40.dp).height(32.dp)
        ) { Text("+5") }
        OutlinedButton(
            onClick = { onAdjust(10) },
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.width(44.dp).height(32.dp)
        ) { Text("+10") }
    }
}