package cz.klipper.klippercontrol

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.skia.Image as SkiaImage
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale

private enum class FileSortMode {
    DATE_DESC,
    NAME_ASC,
    NAME_DESC,
    SIZE_DESC,
    SIZE_ASC;

    fun label(s: AppStrings): String = when (this) {
        DATE_DESC -> s.sortDateDesc
        NAME_ASC -> "A–Z"
        NAME_DESC -> "Z–A"
        SIZE_DESC -> s.sortSizeDesc
        SIZE_ASC -> s.sortSizeAsc
    }
}

private enum class FileTypeFilter {
    ALL,
    GCODE,
    CONFIG,
    VIDEO,
    LOG,
    DOWNLOADED;

    fun label(s: AppStrings): String = when (this) {
        ALL -> s.filterAll
        GCODE -> "G-code"
        CONFIG -> "Config"
        VIDEO -> "Video"
        LOG -> "Log"
        DOWNLOADED -> s.filterDownloaded
    }
}

@Composable
fun DesktopFilesTab(
    moonraker: MoonrakerClient,
    connected: Boolean,
    profileId: String = "",
    profileName: String = "",
    config: DesktopConfig = DesktopConfig(),
    onUpdateConfig: (DesktopConfig) -> Unit = {},
    onPrintStarted: () -> Unit,
    onOpenSlicerTab: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val f = rememberDesktopPrinterToolsStrings()
    val printerState by moonraker.state.collectAsState()

    var currentRoot by remember { mutableStateOf("gcodes") }
    var currentDir by remember { mutableStateOf("") }
    var hideConfigBackups by remember { mutableStateOf(true) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var files by remember { mutableStateOf<List<RemoteFileItem>>(emptyList()) }
    var historyJobs by remember { mutableStateOf<List<PrintHistoryItem>>(emptyList()) }
    var historyTotals by remember { mutableStateOf<PrintHistoryTotals?>(null) }
    var energySettings by remember { mutableStateOf(DesktopEnergyTracker.loadSettings()) }
    var measuredRecords by remember { mutableStateOf(DesktopEnergyTracker.loadRecords()) }
    var showEnergyDialog by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(FileSortMode.NAME_ASC) }
    var typeFilter by remember { mutableStateOf(FileTypeFilter.ALL) }
    var downloadedKeys by remember { mutableStateOf(DesktopEnergyTracker.loadDownloadedKeys()) }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    var confirmPrintFile by remember { mutableStateOf<RemoteFileItem?>(null) }
    var confirmDeleteFile by remember { mutableStateOf<RemoteFileItem?>(null) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var moveTargetFiles by remember { mutableStateOf<List<RemoteFileItem>>(emptyList()) }
    var editingFile by remember { mutableStateOf<Pair<String, String>?>(null) }
    var viewingImage by remember { mutableStateOf<Pair<String, ImageBitmap>?>(null) }
    var previewGcodePath by remember { mutableStateOf<String?>(null) }
    var showSlicerDialog by remember { mutableStateOf(false) }

    fun markAsDownloaded(root: String, path: String) {
        val updated = downloadedKeys + "$root:$path"
        downloadedKeys = updated
        DesktopEnergyTracker.saveDownloadedKeys(updated)
    }

    fun isDownloaded(root: String, path: String): Boolean = "$root:$path" in downloadedKeys

    fun refresh() {
        if (!connected) return
        isLoading = true
        statusMessage = null
        if (currentRoot == "history") {
            measuredRecords = DesktopEnergyTracker.loadRecords()
            energySettings = DesktopEnergyTracker.loadSettings()
            moonraker.fetchPrintHistory(100) { jobs, totals, err ->
                isLoading = false
                if (err != null) statusMessage = "${s.errorPrefix}: $err"
                else {
                    historyJobs = jobs
                    historyTotals = totals
                }
            }
        } else {
            moonraker.listFiles(currentRoot) { list, err ->
                isLoading = false
                if (err != null) statusMessage = "${s.errorPrefix}: $err"
                else files = list
            }
        }
    }

    fun pickAndUpload(startPrint: Boolean) {
        val fd = FileDialog(null as Frame?, if (currentRoot == "gcodes") s.uploadGcode else s.uploadConfig, FileDialog.LOAD)
        fd.isVisible = true
        if (fd.directory == null || fd.file == null) return
        val localFile = File(fd.directory, fd.file)
        val bytes = runCatching { localFile.readBytes() }.getOrNull()
        if (bytes == null) {
            statusMessage = "${s.errorPrefix}: ${localFile.name}"
            return
        }
        val targetPath = if (currentDir.isBlank()) localFile.name else "$currentDir/${localFile.name}"
        isLoading = true
        statusMessage = "${s.uploading} ${localFile.name}..."
        moonraker.uploadFileBytes(
            root = currentRoot,
            path = targetPath,
            bytes = bytes,
            startPrint = startPrint && currentRoot == "gcodes"
        ) { ok, err ->
            isLoading = false
            if (ok) {
                if (startPrint && currentRoot == "gcodes") onPrintStarted()
                statusMessage = "${s.saved}: $targetPath"
                refresh()
            } else {
                statusMessage = "${s.errorPrefix}: $err"
            }
        }
    }

    LaunchedEffect(currentRoot, connected) {
        currentDir = ""
        searchQuery = ""
        selectionMode = false
        selectedPaths = emptySet()
        typeFilter = FileTypeFilter.ALL
        if (connected) refresh() else {
            files = emptyList()
            historyJobs = emptyList()
            historyTotals = null
        }
    }

    val backupRegex = remember { Regex("""^(.*/)?printer-\d{8}_\d{6}\.cfg$""") }
    val (foldersInDir, filesInDir) = remember(files, currentDir, searchQuery, sortMode, typeFilter, downloadedKeys, currentRoot, hideConfigBackups) {
        val visibleSource = if (currentRoot == "config" && hideConfigBackups) {
            files.filterNot { backupRegex.matches(it.path) }
        } else {
            files
        }
        val baseFolders: List<String>
        val baseFiles: List<RemoteFileItem>

        if (searchQuery.isNotBlank() || typeFilter != FileTypeFilter.ALL) {
            baseFolders = emptyList()
            baseFiles = visibleSource.filter { item ->
                val matchesSearch = searchQuery.isBlank() || item.path.contains(searchQuery, ignoreCase = true)
                val ext = item.path.substringAfterLast(".", "").lowercase()
                val matchesType = when (typeFilter) {
                    FileTypeFilter.ALL -> true
                    FileTypeFilter.GCODE -> ext in listOf("gcode", "gco", "g", "bgcode")
                    FileTypeFilter.CONFIG -> ext in listOf("cfg", "conf", "json", "yaml", "yml", "ini", "txt")
                    FileTypeFilter.VIDEO -> ext in listOf("mp4", "webm", "mkv", "avi")
                    FileTypeFilter.LOG -> ext in listOf("log") || item.path.contains(".log.", ignoreCase = true)
                    FileTypeFilter.DOWNLOADED -> isDownloaded(currentRoot, item.path)
                }
                matchesSearch && matchesType
            }
        } else {
            val prefix = if (currentDir.isBlank()) "" else "$currentDir/"
            val folderSet = sortedSetOf<String>()
            val directFiles = mutableListOf<RemoteFileItem>()

            visibleSource.forEach { item ->
                if (item.path.startsWith(prefix)) {
                    val rest = item.path.removePrefix(prefix)
                    if (rest.contains("/")) folderSet.add(rest.substringBefore("/"))
                    else if (rest.isNotBlank()) directFiles.add(item)
                }
            }
            baseFolders = folderSet.toList()
            baseFiles = directFiles
        }

        val sortedFiles = when (sortMode) {
            FileSortMode.NAME_ASC -> baseFiles.sortedBy { it.path.substringAfterLast("/").lowercase() }
            FileSortMode.NAME_DESC -> baseFiles.sortedByDescending { it.path.substringAfterLast("/").lowercase() }
            FileSortMode.SIZE_DESC -> baseFiles.sortedByDescending { it.size }
            FileSortMode.SIZE_ASC -> baseFiles.sortedBy { it.size }
            FileSortMode.DATE_DESC -> baseFiles.sortedByDescending { it.modified }
        }
        baseFolders to sortedFiles
    }

    val filteredHistory = remember(historyJobs, searchQuery) {
        if (searchQuery.isBlank()) historyJobs
        else historyJobs.filter { it.filename.contains(searchQuery, ignoreCase = true) }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Kořenové složky
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(selected = currentRoot == "gcodes", onClick = { currentRoot = "gcodes" }, label = { Text("G-code") })
            FilterChip(selected = currentRoot == "config", onClick = { currentRoot = "config" }, label = { Text("Config") })
            FilterChip(selected = currentRoot == "timelapse", onClick = { currentRoot = "timelapse" }, label = { Text(s.tabTimelapse) })
            FilterChip(selected = currentRoot == "logs", onClick = { currentRoot = "logs" }, label = { Text("Logs") })
            FilterChip(selected = currentRoot == "history", onClick = { currentRoot = "history" }, label = { Text(s.tabHistory) })
            AssistChip(
                onClick = { refresh() },
                label = { Text(s.refresh) },
                leadingIcon = { Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp)) }
            )
            if (currentRoot == "config") {
                FilterChip(
                    selected = hideConfigBackups,
                    onClick = { hideConfigBackups = !hideConfigBackups },
                    label = { Text(f.hideBackups) }
                )
            }
            if (currentRoot == "gcodes" || currentRoot == "config") {
                AssistChip(
                    onClick = {
                        newFolderName = ""
                        showNewFolderDialog = true
                    },
                    enabled = connected,
                    label = { Text(f.newFolder) },
                    leadingIcon = { Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp)) }
                )
            }
        }

        if (currentRoot == "gcodes") {
            DesktopJobQueueCard(printerState, moonraker)
        }

        // Nahrávání + přepínač hromadného výběru
        if (currentRoot != "history") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentRoot == "gcodes" || currentRoot == "config") {
                    Button(onClick = { pickAndUpload(false) }, enabled = connected) {
                        Text(if (currentRoot == "gcodes") s.uploadGcode else s.uploadConfig, maxLines = 1)
                    }
                }
                if (currentRoot == "gcodes") {
                    FilledTonalButton(onClick = { pickAndUpload(true) }, enabled = connected) {
                        Text(s.uploadAndPrint, maxLines = 1)
                    }
                    FilledTonalButton(onClick = {
                        if (onOpenSlicerTab != null) onOpenSlicerTab() else showSlicerDialog = true
                    }) {
                        Text("Orca Slicer", maxLines = 1)
                    }
                }
                FilterChip(
                    selected = selectionMode,
                    onClick = {
                        selectionMode = !selectionMode
                        if (!selectionMode) selectedPaths = emptySet()
                    },
                    label = { Text(if (selectionMode) "${s.select} (${selectedPaths.size})" else s.select) }
                )
            }
        }

        // Lišta pro hromadné operace
        if (selectionMode && selectedPaths.isNotEmpty() && currentRoot != "history") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        selectedPaths = if (selectedPaths.size == filesInDir.size) emptySet()
                        else filesInDir.map { it.path }.toSet()
                    }) {
                        Text(if (selectedPaths.size == filesInDir.size) s.deselectAll else s.selectAll)
                    }
                    FilledTonalButton(onClick = {
                        val targets = files.filter { it.path in selectedPaths }
                        if (targets.isEmpty()) return@FilledTonalButton
                        isLoading = true
                        var remaining = targets.size
                        var savedCount = 0
                        targets.forEach { file ->
                            moonraker.downloadFileBytes(currentRoot, file.path) { bytes, _ ->
                                if (bytes != null && saveBytesToDesktopDownloads(file.path.substringAfterLast("/"), bytes)) {
                                    markAsDownloaded(currentRoot, file.path)
                                    savedCount++
                                }
                                remaining--
                                if (remaining <= 0) {
                                    isLoading = false
                                    selectionMode = false
                                    selectedPaths = emptySet()
                                    statusMessage = "${s.saved}: $savedCount/${targets.size} (Downloads/KlipperControl)"
                                }
                            }
                        }
                    }) { Text("${s.save} (${selectedPaths.size})") }
                    OutlinedButton(onClick = {
                        moveTargetFiles = files.filter { it.path in selectedPaths }
                    }) { Text(s.moveAction) }
                    Button(
                        onClick = { confirmBulkDelete = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("${s.deleteAction} (${selectedPaths.size})") }
                }
            }
        }

        // Filtry typu a řazení
        if (currentRoot != "history") {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FileTypeFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = typeFilter == filter,
                        onClick = { typeFilter = filter },
                        label = { Text(filter.label(s)) }
                    )
                }
                VerticalDivider(modifier = Modifier.height(24.dp))
                FileSortMode.entries.forEach { mode ->
                    FilterChip(
                        selected = sortMode == mode,
                        onClick = { sortMode = mode },
                        label = { Text(mode.label(s)) }
                    )
                }
            }
        }

        // Souhrn historie a elektřiny
        if (currentRoot == "history") {
            val tot = historyTotals
            val autoWatts = remember(profileId, measuredRecords) {
                DesktopEnergyTracker.calculateAutoAvgWatts(profileId, measuredRecords)
            }
            val effectiveWatts = autoWatts ?: energySettings.estimatedAvgWatts
            val totalEstKwh = if (tot != null) (tot.totalPrintTimeSec / 3600.0) * (effectiveWatts / 1000.0) else 0.0
            val totalCost = totalEstKwh * energySettings.pricePerKwh
            val sourceTag = if (autoWatts != null) "Shelly / MQTT" else s.energyEstimateLabel
            val monthKwh = DesktopEnergyTracker.calculateCurrentMonthKwh(profileId, historyJobs, measuredRecords, energySettings)

            Text(
                text = String.format(Locale.US, "%s: %.2f kWh (%.0f %s)", s.thisMonthLabel, monthKwh, monthKwh * energySettings.pricePerKwh, energySettings.currency),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (tot != null) "${s.historyPrintsLabel}: ${tot.totalJobs} • ${formatDuration(tot.totalPrintTimeSec)}" else s.printHistoryTitle,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (tot != null) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Filament: %.1f m • %.1f kWh (%.0f %s) • %s (%.0f W)",
                                    tot.totalFilamentMm / 1000.0,
                                    totalEstKwh,
                                    totalCost,
                                    energySettings.currency,
                                    sourceTag,
                                    effectiveWatts
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(onClick = { showEnergyDialog = true }) {
                        Text(String.format(Locale.US, "%.1f %s/kWh", energySettings.pricePerKwh, energySettings.currency))
                    }
                }
            }
        }

        // Hledání
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = {
                val count = if (currentRoot == "history") filteredHistory.size else foldersInDir.size + filesInDir.size
                Text("${s.searchFile} ($count)")
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        // Navigace zpět z podsložky
        if (currentRoot != "history" && currentDir.isNotBlank() && searchQuery.isBlank() && typeFilter == FileTypeFilter.ALL) {
            Card(
                modifier = Modifier.fillMaxWidth().clickable {
                    currentDir = if (currentDir.contains("/")) currentDir.substringBeforeLast("/") else ""
                },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s.back, modifier = Modifier.size(18.dp))
                    Text("/$currentDir", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        if (isLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        statusMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }

        if (currentRoot == "history") {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filteredHistory, key = { it.jobId }) { job ->
                    val (kwh, isShelly) = DesktopEnergyTracker.resolveEnergyKwh(profileId, job, measuredRecords, energySettings)
                    val cost = kwh * energySettings.pricePerKwh
                    val energyLabel = if (isShelly) "Shelly" else s.energyEstimateLabel
                    val statusColor = when (job.status.lowercase()) {
                        "completed" -> Color(0xFF34D399)
                        "cancelled", "klippy_shutdown", "error" -> Color(0xFFEF4444)
                        else -> Color(0xFFF59E0B)
                    }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(job.filename.substringAfterLast("/"), fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                                Text(job.status, color = statusColor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "${formatTimestamp(job.startTimeSec)} • ${formatDuration(job.printDurationSec)} • ${String.format(Locale.US, "%.1f m", job.filamentUsedMm / 1000.0)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Gray
                            )
                            Text(
                                String.format(Locale.US, "%s: %.3f kWh → %.2f %s", energyLabel, kwh, cost, energySettings.currency),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isShelly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(foldersInDir, key = { "dir_$it" }) { folderName ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            currentDir = if (currentDir.isBlank()) folderName else "$currentDir/$folderName"
                        },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                Text("📁", fontSize = 18.sp)
                                Text(folderName, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.Gray)
                        }
                    }
                }

                items(filesInDir, key = { it.path }) { file ->
                    val displayName = if (searchQuery.isNotBlank() || typeFilter != FileTypeFilter.ALL) file.path else file.path.substringAfterLast("/")
                    val isVideo = file.path.endsWith(".mp4", true) || file.path.endsWith(".webm", true)
                    val isImage = file.path.endsWith(".jpg", true) || file.path.endsWith(".jpeg", true) ||
                            file.path.endsWith(".png", true) || file.path.endsWith(".webp", true)

                    val videoThumbPath = remember(file.path, files) {
                        if (!isVideo) null
                        else {
                            val base = file.path.substringBeforeLast(".")
                            files.firstOrNull {
                                it.path.equals("$base.jpg", true) || it.path.equals("$base.jpeg", true) || it.path.equals("$base.png", true)
                            }?.path
                        }
                    }

                    fun openImage() {
                        isLoading = true
                        moonraker.downloadFileBytes(currentRoot, file.path) { bytes, err ->
                            isLoading = false
                            if (bytes != null) {
                                val bmp = runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
                                if (bmp != null) viewingImage = displayName to bmp
                                else statusMessage = "${s.errorPrefix}: ${s.invalidJpeg}"
                            } else statusMessage = "${s.errorPrefix}: $err"
                        }
                    }

                    val isTextEditable = currentRoot == "config" || currentRoot == "logs" ||
                            (currentRoot == "gcodes" && file.size <= 512 * 1024)
                    val downloaded = isDownloaded(currentRoot, file.path)
                    val isSelected = file.path in selectedPaths

                    Card(
                        modifier = Modifier.fillMaxWidth().clickable(enabled = selectionMode) {
                            selectedPaths = if (isSelected) selectedPaths - file.path else selectedPaths + file.path
                        },
                        colors = if (isSelected) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                        else CardDefaults.cardColors()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectionMode) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedPaths = if (checked) selectedPaths + file.path else selectedPaths - file.path
                                    }
                                )
                            }
                            when {
                                isImage -> RemoteImageThumbnail(currentRoot, file.path, moonraker, false, if (!selectionMode) ({ openImage() }) else null)
                                isVideo -> RemoteImageThumbnail(currentRoot, videoThumbPath, moonraker, true)
                                currentRoot == "gcodes" -> GcodeThumbnail(file.path, moonraker)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(displayName, fontWeight = FontWeight.Bold, maxLines = 2)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(formatFileSize(file.size), style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                                    if (downloaded) {
                                        Text("• ${s.filterDownloaded}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (!selectionMode) {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (currentRoot == "gcodes") {
                                        IconButton(onClick = { previewGcodePath = file.path }) {
                                            Text(desktopGcodePreviewButtonLabel(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(onClick = { confirmPrintFile = file }) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = s.printAction, tint = Color(0xFF34D399))
                                        }
                                    }
                                    if (currentRoot == "timelapse" && isVideo) {
                                        IconButton(onClick = {
                                            isLoading = true
                                            statusMessage = s.downloadingTimelapse
                                            moonraker.downloadFileBytes("timelapse", file.path) { bytes, err ->
                                                isLoading = false
                                                if (bytes != null) {
                                                    statusMessage = null
                                                    val outFile = File(System.getProperty("java.io.tmpdir"), file.path.substringAfterLast("/"))
                                                    outFile.writeBytes(bytes)
                                                    runCatching { Desktop.getDesktop().open(outFile) }
                                                        .onFailure { statusMessage = "${s.errorPrefix}: ${it.message}" }
                                                } else statusMessage = "${s.errorPrefix}: $err"
                                            }
                                        }) { Icon(Icons.Default.PlayArrow, contentDescription = s.playAction) }
                                    }
                                    if (isImage) {
                                        IconButton(onClick = { openImage() }) {
                                            Icon(Icons.Default.Search, contentDescription = displayName)
                                        }
                                    }
                                    IconButton(onClick = {
                                        isLoading = true
                                        statusMessage = s.downloadingForSave
                                        moonraker.downloadFileBytes(currentRoot, file.path) { bytes, err ->
                                            isLoading = false
                                            if (bytes != null) {
                                                statusMessage = null
                                                val fd = FileDialog(null as Frame?, s.save, FileDialog.SAVE)
                                                fd.file = file.path.substringAfterLast("/")
                                                fd.isVisible = true
                                                if (fd.directory != null && fd.file != null) {
                                                    runCatching {
                                                        File(fd.directory, fd.file).writeBytes(bytes)
                                                        markAsDownloaded(currentRoot, file.path)
                                                        statusMessage = "${s.saved}: ${fd.file}"
                                                    }.onFailure { statusMessage = "${s.errorPrefix}: ${it.message}" }
                                                }
                                            } else statusMessage = "${s.errorPrefix}: $err"
                                        }
                                    }) { Icon(Icons.Default.Download, contentDescription = s.save) }
                                    if (isTextEditable) {
                                        IconButton(onClick = {
                                            isLoading = true
                                            moonraker.downloadFileText(currentRoot, file.path) { text, err ->
                                                isLoading = false
                                                if (text != null) editingFile = file.path to text
                                                else statusMessage = "${s.errorPrefix}: $err"
                                            }
                                        }) { Icon(Icons.Default.Edit, contentDescription = null) }
                                    }
                                    IconButton(onClick = { moveTargetFiles = listOf(file) }) {
                                        Icon(Icons.Default.DriveFileMove, contentDescription = s.moveAction)
                                    }
                                    IconButton(onClick = { confirmDeleteFile = file }) {
                                        Icon(Icons.Default.Delete, contentDescription = s.deleteAction, tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog ceny elektřiny
    if (showEnergyDialog) {
        var priceInput by remember { mutableStateOf(energySettings.pricePerKwh.toString()) }
        var wattsInput by remember { mutableStateOf(energySettings.estimatedAvgWatts.toInt().toString()) }
        var maxWattsInput by remember { mutableStateOf(energySettings.maxWattsAlert.toInt().toString()) }
        var currencyInput by remember { mutableStateOf(energySettings.currency) }

        AlertDialog(
            onDismissRequest = { showEnergyDialog = false },
            title = { Text(s.energyPriceTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = priceInput, onValueChange = { priceInput = it }, label = { Text(s.pricePerKwhLabel) }, singleLine = true)
                    OutlinedTextField(value = wattsInput, onValueChange = { wattsInput = it.filter { c -> c.isDigit() } }, label = { Text(s.avgWattsEstimateLabel) }, singleLine = true)
                    OutlinedTextField(value = maxWattsInput, onValueChange = { maxWattsInput = it.filter { c -> c.isDigit() } }, label = { Text(s.powerLimitWattsLabel) }, singleLine = true)
                    OutlinedTextField(value = currencyInput, onValueChange = { currencyInput = it }, label = { Text(s.currencyLabel) }, singleLine = true)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Kč", "€", "$", "zł", "£", "¥", "CHF").forEach { cur ->
                            FilterChip(selected = currencyInput == cur, onClick = { currencyInput = cur }, label = { Text(cur) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newSettings = EnergySettings(
                        pricePerKwh = priceInput.replace(",", ".").toDoubleOrNull() ?: 6.0,
                        estimatedAvgWatts = wattsInput.toDoubleOrNull() ?: 150.0,
                        currency = currencyInput.trim().ifBlank { "Kč" },
                        maxWattsAlert = maxWattsInput.toDoubleOrNull() ?: 0.0
                    )
                    DesktopEnergyTracker.saveSettings(newSettings)
                    energySettings = newSettings
                    showEnergyDialog = false
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showEnergyDialog = false }) { Text(s.cancel) } }
        )
    }

    // Hromadné smazání
    if (confirmBulkDelete) {
        val count = selectedPaths.size
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text("${s.deleteFileTitle} ($count)") },
            text = { Text("${s.deleteFileConfirm}\n\n${s.filesCountLabel}: $count") },
            confirmButton = {
                Button(
                    onClick = {
                        val targets = selectedPaths.toList()
                        confirmBulkDelete = false
                        isLoading = true
                        var remaining = targets.size
                        var deleted = 0
                        targets.forEach { path ->
                            moonraker.deleteFile(currentRoot, path) { ok, _ ->
                                if (ok) deleted++
                                remaining--
                                if (remaining <= 0) {
                                    isLoading = false
                                    selectionMode = false
                                    selectedPaths = emptySet()
                                    statusMessage = "${s.deletedCountPrefix}: $deleted/${targets.size}"
                                    refresh()
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(s.deleteAction) }
            },
            dismissButton = { TextButton(onClick = { confirmBulkDelete = false }) { Text(s.cancel) } }
        )
    }

    // Přesun / přejmenování
    if (moveTargetFiles.isNotEmpty()) {
        val isSingle = moveTargetFiles.size == 1
        val initialTarget = if (isSingle) moveTargetFiles.first().path else currentDir
        var destInput by remember(moveTargetFiles) { mutableStateOf(initialTarget) }

        AlertDialog(
            onDismissRequest = { moveTargetFiles = emptyList() },
            title = { Text(if (isSingle) s.moveRenameTitle else "${s.moveMultipleTitle} (${moveTargetFiles.size})") },
            text = {
                OutlinedTextField(
                    value = destInput,
                    onValueChange = { destInput = it },
                    label = { Text(if (isSingle) s.newPathLabel else s.targetFolderLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val targets = moveTargetFiles
                    val destClean = destInput.trim().trim('/')
                    moveTargetFiles = emptyList()
                    isLoading = true
                    var remaining = targets.size
                    var moved = 0
                    targets.forEach { file ->
                        val srcFull = "$currentRoot/${file.path}"
                        val dstRel = if (isSingle) destClean else {
                            val name = file.path.substringAfterLast("/")
                            if (destClean.isBlank()) name else "$destClean/$name"
                        }
                        moonraker.moveFile(srcFull, "$currentRoot/$dstRel") { ok, err ->
                            if (ok) moved++ else statusMessage = "${s.errorPrefix}: $err"
                            remaining--
                            if (remaining <= 0) {
                                isLoading = false
                                selectionMode = false
                                selectedPaths = emptySet()
                                statusMessage = "${s.movedCountPrefix}: $moved/${targets.size}"
                                refresh()
                            }
                        }
                    }
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { moveTargetFiles = emptyList() }) { Text(s.cancel) } }
        )
    }

    previewGcodePath?.let { gPath ->
        DesktopGcodeToolpathPreviewDialog(
            filename = gPath,
            moonraker = moonraker,
            state = printerState,
            onDismiss = { previewGcodePath = null }
        )
    }

    if (showSlicerDialog) {
        DesktopSlicerDialog(
            moonraker = moonraker,
            state = printerState,
            profileName = profileName,
            config = config,
            onUpdateConfig = onUpdateConfig,
            onPrintStarted = onPrintStarted,
            onDismiss = {
                showSlicerDialog = false
                if (connected) refresh()
            }
        )
    }

    // Prohlížeč obrázků
    viewingImage?.let { (title, bmp) ->
        Dialog(onDismissRequest = { viewingImage = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(modifier = Modifier.fillMaxSize(0.9f).background(Color.Black).clickable { viewingImage = null }) {
                Image(bitmap = bmp, contentDescription = title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                Row(
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
                    IconButton(onClick = { viewingImage = null }) {
                        Icon(Icons.Default.Close, contentDescription = s.close, tint = Color.White)
                    }
                }
            }
        }
    }

    // Potvrzení tisku s detailními metadaty a frontou
    confirmPrintFile?.let { file ->
        var meta by remember(file.path) { mutableStateOf<GcodeFileMetadata?>(null) }
        var metaLoading by remember(file.path) { mutableStateOf(true) }
        LaunchedEffect(file.path) {
            metaLoading = true
            moonraker.fetchDetailedMetadata(file.path) { m ->
                meta = m
                metaLoading = false
            }
        }

        AlertDialog(
            onDismissRequest = { confirmPrintFile = null },
            title = { Text(s.startPrintTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(file.path, fontWeight = FontWeight.SemiBold)
                    if (metaLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        meta?.let { m ->
                            if (m.estimatedTimeSec > 0) {
                                Text("${f.metadataTime}: ${formatDuration(m.estimatedTimeSec)}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (m.layerHeight > 0) {
                                Text(
                                    String.format(Locale.US, "%s: %.2f mm (1st: %.2f mm)", f.metadataLayer, m.layerHeight, m.firstLayerHeight),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (m.filamentWeightTotalG > 0 || m.filamentTotalMm > 0) {
                                Text(
                                    String.format(Locale.US, "%s: %.1f g (%.1f m)", f.metadataFilament, m.filamentWeightTotalG, m.filamentTotalMm / 1000.0),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (m.nozzleTemp > 0 || m.bedTemp > 0) {
                                Text(
                                    String.format(Locale.US, "%s: %.0f °C / %.0f °C", f.metadataTemps, m.nozzleTemp, m.bedTemp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (m.filamentTypes.isNotEmpty()) {
                                Text(m.filamentTypes.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (m.slicer.isNotBlank()) {
                                Text(m.slicer, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        moonraker.enqueueJobs(listOf(file.path)) { ok, err ->
                            statusMessage = if (ok) "${f.addToQueue}: ${file.path}" else "${s.errorPrefix}: $err"
                        }
                        confirmPrintFile = null
                    }) { Text(f.addToQueue) }
                    Button(onClick = {
                        moonraker.startPrint(file.path)
                        confirmPrintFile = null
                        onPrintStarted()
                    }) { Text(s.printAction) }
                }
            },
            dismissButton = { TextButton(onClick = { confirmPrintFile = null }) { Text(s.cancel) } }
        )
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text(f.newFolder) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text(f.folderNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val sub = newFolderName.trim().trim('/')
                    if (sub.isNotBlank()) {
                        val full = if (currentDir.isBlank()) sub else "$currentDir/$sub"
                        moonraker.createDirectory(currentRoot, full) { ok, err ->
                            if (ok) refresh() else statusMessage = "${s.errorPrefix}: $err"
                        }
                    }
                    showNewFolderDialog = false
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showNewFolderDialog = false }) { Text(s.cancel) } }
        )
    }

    // Potvrzení smazání
    confirmDeleteFile?.let { file ->
        AlertDialog(
            onDismissRequest = { confirmDeleteFile = null },
            title = { Text(s.deleteFileTitle) },
            text = { Text("${s.deleteFileConfirm}\n\n'${file.path}'") },
            confirmButton = {
                Button(
                    onClick = {
                        moonraker.deleteFile(currentRoot, file.path) { ok, err ->
                            if (ok) refresh() else statusMessage = "${s.errorPrefix}: $err"
                        }
                        confirmDeleteFile = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(s.deleteAction) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteFile = null }) { Text(s.back) } }
        )
    }

    // Textový editor (config, logs, malé gcode)
    editingFile?.let { (path, initialText) ->
        var textContent by remember(path) { mutableStateOf(initialText) }
        var editorSearch by remember(path) { mutableStateOf("") }
        var saving by remember { mutableStateOf(false) }

        val matchCount = remember(textContent, editorSearch) {
            val q = editorSearch.trim()
            if (q.isEmpty()) 0
            else Regex.escape(q).toRegex(RegexOption.IGNORE_CASE).findAll(textContent).count()
        }

        Dialog(onDismissRequest = { if (!saving) editingFile = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize(0.92f), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(path, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                        IconButton(onClick = { if (!saving) editingFile = null }) {
                            Icon(Icons.Default.Close, contentDescription = s.close)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !saving,
                            onClick = {
                                saving = true
                                moonraker.uploadFileBytes(currentRoot, path, textContent.toByteArray()) { ok, err ->
                                    saving = false
                                    if (ok) {
                                        editingFile = null
                                        statusMessage = "${s.saved}: $path"
                                        refresh()
                                    } else statusMessage = "${s.errorPrefix}: $err"
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(s.save) }

                        if (currentRoot == "config") {
                            FilledTonalButton(
                                enabled = !saving,
                                onClick = {
                                    saving = true
                                    moonraker.uploadFileBytes(currentRoot, path, textContent.toByteArray()) { ok, err ->
                                        saving = false
                                        if (ok) {
                                            editingFile = null
                                            moonraker.firmwareRestart()
                                            statusMessage = "${s.saved} (${s.fwRestart})"
                                        } else statusMessage = "${s.errorPrefix}: $err"
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text(s.saveAndRestart) }
                        }
                    }
                    OutlinedTextField(
                        value = editorSearch,
                        onValueChange = { editorSearch = it },
                        label = { Text(f.searchInFile) },
                        trailingIcon = {
                            if (editorSearch.isNotBlank()) {
                                Text("$matchCount", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 8.dp))
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = textContent,
                        onValueChange = { textContent = it },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                    )
                }
            }
        }
    }
}

private fun saveBytesToDesktopDownloads(fileName: String, bytes: ByteArray): Boolean = runCatching {
    val dir = File(File(System.getProperty("user.home"), "Downloads"), "KlipperControl")
    if (!dir.exists()) dir.mkdirs()
    File(dir, fileName).writeBytes(bytes)
    true
}.getOrDefault(false)

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.2f MB", bytes / (1024f * 1024f))
    bytes >= 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024f)
    else -> "$bytes B"
}

private fun formatDuration(sec: Double): String {
    val total = sec.toLong().coerceAtLeast(0L)
    val h = total / 3600
    val m = (total % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

private fun formatTimestamp(epochSec: Long): String {
    if (epochSec <= 0L) return ""
    return SimpleDateFormat("dd.MM. HH:mm", Locale.getDefault()).format(Date(epochSec * 1000L))
}

@Composable
private fun GcodeThumbnail(path: String, moonraker: MoonrakerClient) {
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) { moonraker.fetchGcodeThumbnail(path) { bmp -> bitmap = bmp } }

    Box(
        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1E1E1E)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bitmap = bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Default.Build, contentDescription = null, tint = Color.DarkGray, modifier = Modifier.size(20.dp))
        }
    }
}

private val remoteThumbCache = Collections.synchronizedMap(
    object : LinkedHashMap<String, ImageBitmap>(40, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 40
    }
)

@Composable
private fun RemoteImageThumbnail(
    root: String,
    path: String?,
    moonraker: MoonrakerClient,
    isVideo: Boolean,
    onClick: (() -> Unit)? = null
) {
    val cacheKey = if (path != null) "$root:$path" else null
    var bitmap by remember(cacheKey) { mutableStateOf(cacheKey?.let { remoteThumbCache[it] }) }

    LaunchedEffect(cacheKey) {
        if (cacheKey != null && path != null && bitmap == null) {
            moonraker.downloadFileBytes(root, path) { bytes, _ ->
                if (bytes != null) {
                    val bmp = runCatching { SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
                    if (bmp != null) {
                        remoteThumbCache[cacheKey] = bmp
                        bitmap = bmp
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1E1E1E))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(bitmap = bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (isVideo) {
                Box(
                    modifier = Modifier.size(20.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        } else {
            Icon(if (isVideo) Icons.Default.PlayArrow else Icons.Default.Info, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(20.dp))
        }
    }
}