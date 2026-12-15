package cz.klipper.klippercontrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

data class FleetPrinterSnapshot(
    val profile: PrinterProfile,
    val online: Boolean = false,
    val printState: String = "offline",
    val filename: String = "",
    val progress: Float = 0f,
    val extruderTemp: Double = 0.0,
    val extruderTarget: Double = 0.0,
    val bedTemp: Double = 0.0,
    val bedTarget: Double = 0.0
)

private val fleetHttpClient = OkHttpClient.Builder()
    .connectTimeout(2500, TimeUnit.MILLISECONDS)
    .readTimeout(2500, TimeUnit.MILLISECONDS)
    .build()

private suspend fun fetchFleetSnapshot(profile: PrinterProfile): FleetPrinterSnapshot =
    withContext(Dispatchers.IO) {
        // Vždy sestavit plnou http:// URL z host:port (effectiveEndpoint na desktopu nevrací http://)
        val ep = run {
            if (profile.useRemote && profile.remoteUrl.isNotBlank()) {
                val r = profile.remoteUrl.trim().trimEnd('/')
                if (r.startsWith("http")) r else "https://$r"
            } else {
                val h = profile.host.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
                if (h.isBlank()) return@withContext FleetPrinterSnapshot(profile = profile, online = false)
                val p = profile.port.trim().ifBlank { "7125" }
                "http://$h:$p"
            }
        }
        val url = "$ep/printer/objects/query?print_stats&display_status&virtual_sdcard&heater_bed&extruder"
        val req = Request.Builder().url(url).get().build()
        try {
            fleetHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext FleetPrinterSnapshot(profile = profile, online = false)
                val body = res.body?.string().orEmpty()
                val status = JSONObject(body)
                    .optJSONObject("result")
                    ?.optJSONObject("status")
                    ?: return@withContext FleetPrinterSnapshot(profile = profile, online = false)

                val ps = status.optJSONObject("print_stats")
                val ds = status.optJSONObject("display_status")
                val vsd = status.optJSONObject("virtual_sdcard")
                val bed = status.optJSONObject("heater_bed")
                val ext = status.optJSONObject("extruder")

                val dsProg = ds?.optDouble("progress", 0.0)?.toFloat() ?: 0f
                val vsdProg = vsd?.optDouble("progress", 0.0)?.toFloat() ?: 0f
                val progress = if (dsProg > 0f) dsProg else vsdProg

                FleetPrinterSnapshot(
                    profile = profile,
                    online = true,
                    printState = ps?.optString("state", "standby") ?: "standby",
                    filename = ps?.optString("filename", "") ?: "",
                    progress = progress.coerceIn(0f, 1f),
                    extruderTemp = ext?.optDouble("temperature", 0.0) ?: 0.0,
                    extruderTarget = ext?.optDouble("target", 0.0) ?: 0.0,
                    bedTemp = bed?.optDouble("temperature", 0.0) ?: 0.0,
                    bedTarget = bed?.optDouble("target", 0.0) ?: 0.0
                )
            }
        } catch (_: Exception) {
            FleetPrinterSnapshot(profile = profile, online = false)
        }
    }

@Composable
fun DesktopFleetDialog(
    profiles: List<PrinterProfile>,
    activeProfileId: String,
    activeState: PrinterState = PrinterState(),
    onSelectProfile: (PrinterProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    var snapshots by remember(profiles) {
        mutableStateOf(profiles.map { FleetPrinterSnapshot(profile = it) })
    }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var isRefreshing by remember { mutableStateOf(true) }

    LaunchedEffect(profiles, refreshTrigger, activeProfileId, activeState.connected, activeState.printState, activeState.progress, activeState.bedTemp) {
        while (true) {
            isRefreshing = true
            snapshots = coroutineScope {
                profiles.map { p ->
                    async {
                        if (p.isSnapmakerCloud) {
                            if (p.id == activeProfileId && activeState.connected) {
                                val ext0 = activeState.toolheads.firstOrNull()
                                FleetPrinterSnapshot(
                                    profile = p,
                                    online = true,
                                    printState = activeState.printState,
                                    filename = activeState.filename,
                                    progress = activeState.progress.coerceIn(0f, 1f),
                                    extruderTemp = ext0?.temp ?: 0.0,
                                    extruderTarget = ext0?.target ?: 0.0,
                                    bedTemp = activeState.bedTemp,
                                    bedTarget = activeState.bedTarget
                                )
                            } else {
                                FleetPrinterSnapshot(profile = p, online = false, printState = "offline")
                            }
                        } else {
                            fetchFleetSnapshot(p)
                        }
                    }
                }.awaitAll()
            }
            isRefreshing = false
            delay(4.seconds)
        }
    }

    Dialog(
        onDismissRequest = onDismiss
    ) {
        Surface(
            modifier = Modifier
                .size(width = 900.dp, height = 680.dp),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(s.fleetTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "${snapshots.count { it.online }} / ${snapshots.size} ${s.online.lowercase()}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        IconButton(onClick = { refreshTrigger++ }) {
                            Icon(Icons.Default.Refresh, contentDescription = s.refresh)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = s.close)
                        }
                    }
                }

                HorizontalDivider()

                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    snapshots.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { snap ->
                                val isActive = snap.profile.id == activeProfileId
                                DesktopFleetPrinterCard(
                                    snapshot = snap,
                                    isActive = isActive,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        onSelectProfile(snap.profile)
                                        onDismiss()
                                    }
                                )
                            }
                            if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopFleetPrinterCard(
    snapshot: FleetPrinterSnapshot,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val s = LocalStrings.current
    val statusColor = when {
        !snapshot.online -> Color.Gray
        snapshot.printState == "printing" -> Color(0xFF4CAF50)
        snapshot.printState == "paused" -> Color(0xFFFFC107)
        snapshot.printState == "error" -> Color(0xFFEF5350)
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = modifier.clickable(onClick = onClick),
        border = if (isActive) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(snapshot.profile.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(
                        if (snapshot.profile.isSnapmakerCloud) {
                            "Snapmaker Cloud • ${snapshot.profile.snapmakerDeviceName.ifBlank { snapshot.profile.snapmakerSn }}"
                        } else {
                            snapshot.profile.effectiveEndpoint().ifBlank { "${snapshot.profile.host}:${snapshot.profile.port}" }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AssistChip(
                    onClick = onClick,
                    label = {
                        Text(
                            if (snapshot.online) snapshot.printState else s.offline,
                            color = statusColor,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
            }

            if (snapshot.online) {
                if (snapshot.filename.isNotBlank() && (snapshot.printState == "printing" || snapshot.printState == "paused")) {
                    Text(
                        "${snapshot.filename.substringAfterLast("/")} (${(snapshot.progress * 100).toInt()}%)",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1
                    )
                    LinearProgressIndicator(progress = { snapshot.progress }, modifier = Modifier.fillMaxWidth())
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        String.format(Locale.US, "T0: %.1f / %.0f °C", snapshot.extruderTemp, snapshot.extruderTarget),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        String.format(Locale.US, "Bed: %.1f / %.0f °C", snapshot.bedTemp, snapshot.bedTarget),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}
