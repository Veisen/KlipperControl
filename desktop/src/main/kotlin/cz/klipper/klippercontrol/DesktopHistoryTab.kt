package cz.klipper.klippercontrol

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DesktopHistoryTab(
    moonraker: MoonrakerClient,
    connected: Boolean,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    var jobs by remember { mutableStateOf<List<PrintHistoryItem>>(emptyList()) }
    var totals by remember { mutableStateOf<PrintHistoryTotals?>(null) }
    var loading by remember { mutableStateOf(false) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    fun reload() {
        if (!connected) return
        loading = true
        moonraker.fetchPrintHistory(100) { list, tot, err ->
            loading = false
            if (err != null) errMsg = "${s.errorPrefix}: $err"
            else {
                jobs = list
                totals = tot
                errMsg = null
            }
        }
    }

    LaunchedEffect(connected) {
        if (connected) reload() else {
            jobs = emptyList()
            totals = null
        }
    }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(s.printHistoryTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = { reload() }, enabled = connected) {
                Icon(Icons.Default.Refresh, contentDescription = s.refresh)
            }
        }

        totals?.let { t ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.historyPrintsLabel, style = MaterialTheme.typography.labelSmall)
                        Text("${t.totalJobs}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.printLabel, style = MaterialTheme.typography.labelSmall)
                        Text(formatDuration(t.totalPrintTimeSec), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.filamentLabel, style = MaterialTheme.typography.labelSmall)
                        Text(String.format(Locale.US, "%.1f m", t.totalFilamentMm / 1000.0), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        errMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(jobs, key = { it.jobId }) { job ->
                val statusColor = when (job.status.lowercase()) {
                    "completed" -> Color(0xFF34D399)
                    "cancelled", "error" -> Color(0xFFEF4444)
                    else -> Color(0xFFFBBF24)
                }
                val dateStr = remember(job.startTimeSec) {
                    if (job.startTimeSec > 0) SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(job.startTimeSec * 1000))
                    else "—"
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(job.filename.substringAfterLast("/"), fontWeight = FontWeight.SemiBold)
                            Text(
                                String.format(
                                    Locale.US,
                                    "%s • %s • %.1f m",
                                    dateStr,
                                    formatDuration(job.printDurationSec),
                                    job.filamentUsedMm / 1000.0
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(job.status, color = statusColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

private fun formatDuration(sec: Double): String {
    val total = sec.toLong().coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}