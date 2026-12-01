package cz.klipper.klippercontrol

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cz.klipper.klippercontrol.slicer.profiles.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

fun PrinterState.toOrcaHardwareSnapshot(printerName: String = "Klipper"): OrcaHardwareSnapshot {
    val heads = toolheads.map { th ->
        OrcaSyncedToolhead(
            index = th.index,
            objectName = th.objectName,
            label = th.label,
            temp = th.temp,
            target = th.target,
            pressureAdvance = th.pressureAdvance,
            filamentMaterial = th.filamentMaterial,
            filamentSubType = th.filamentSubType,
            filamentVendor = th.filamentVendor,
            filamentColorHex = th.filamentColorHex,
            filamentTemp = th.filamentTemp,
            filamentLoaded = th.filamentLoaded
        )
    }
    val ace = aceUnitStates.map { u ->
        OrcaSyncedAceUnit(
            index = u.index,
            label = u.label,
            connected = u.connected,
            slots = u.slots.map { slot ->
                OrcaSyncedAceSlot(
                    unitIndex = u.index,
                    slotIndex = slot.index,
                    status = slot.status,
                    material = slot.material,
                    subType = slot.subType,
                    colorHex = slot.colorHex,
                    brand = slot.brand,
                    temp = slot.temp
                )
            }
        )
    }
    val totalAceSlots = ace.sumOf { it.slots.size }
    val maxZ = max(250f, max(bedMaxX - bedMinX, bedMaxY - bedMinY))
    return OrcaHardwareSnapshot(
        printerName = printerName.ifBlank { "Klipper" },
        bedMinX = bedMinX,
        bedMinY = bedMinY,
        bedMaxX = bedMaxX,
        bedMaxY = bedMaxY,
        maxPrintHeight = maxZ,
        nozzleDiameter = 0.4f,
        toolheads = heads,
        aceUnits = ace,
        hasMultiAce = multiAce.detected || aceUnitStates.size > 1 || aceUnits.size > 1 || totalAceSlots > 1,
        currentAceSlot = multiAce.currentIndex,
        hasChangeToolMacro = multiAce.hasChangeToolMacro || macros.any { it.equals("ACE_CHANGE_TOOL", ignoreCase = true) },
        hasParkMacro = multiAce.hasParkMacro,
        hasFeedMacro = multiAce.hasFeedMacro,
        hasPrintStartMacro = macros.any { it.equals("PRINT_START", ignoreCase = true) },
        hasPrintEndMacro = macros.any { it.equals("PRINT_END", ignoreCase = true) }
    )
}

private val DesktopSlicerPalette = listOf(
    Color(0xFF1E88E5),
    Color(0xFFE53935),
    Color(0xFF43A047),
    Color(0xFFFB8C00),
    Color(0xFF8E24AA),
    Color(0xFF00ACC1),
    Color(0xFFFDD835),
    Color(0xFF212121),
    Color(0xFFF5F5F5)
)

@Composable
fun DesktopSlicerDialog(
    moonraker: MoonrakerClient,
    state: PrinterState,
    profileName: String,
    config: DesktopConfig,
    onUpdateConfig: (DesktopConfig) -> Unit,
    onPrintStarted: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val isCs = s.tabPrinter == "Tiskárna"
    val scope = rememberCoroutineScope()

    val repo = remember {
        OrcaGitHubProfileRepository(cacheDir = File(DesktopDataPaths.dataDir(), "orca_profiles"))
    }
    val workDir = remember { File(DesktopDataPaths.dataDir(), "desktop_slicer_jobs").apply { mkdirs() } }

    var cliPath by remember(config.orcaSlicerPath) { mutableStateOf(config.orcaSlicerPath) }
    var cliStatus by remember(cliPath) { mutableStateOf(OrcaCliSlicer.inspectStatus(cliPath)) }

    var snapshot by remember { mutableStateOf(state.toOrcaHardwareSnapshot(profileName)) }
    var slots by remember { mutableStateOf(OrcaPrinterSync.resolveSlots(snapshot)) }
    var multiExtruderActive by remember { mutableStateOf(slots.count { it.enabled } > 1) }
    var primarySlotIdx by remember { mutableIntStateOf(0) }
    var jobSettings by remember {
        mutableStateOf(
            OrcaJobSettings(useAceChangeToolMacro = snapshot.hasChangeToolMacro)
        )
    }

    var resolvedMachine by remember { mutableStateOf<ResolvedOrcaProfile?>(null) }
    var resolvedProcess by remember { mutableStateOf<ResolvedOrcaProfile?>(null) }
    val resolvedFilaments = remember { mutableStateMapOf<Int, ResolvedOrcaProfile>() }

    var modelFile by remember {
        mutableStateOf(SimpleStlParser.writeCalibrationCubeStl(workDir, 20f))
    }
    var modelMesh by remember(modelFile) {
        mutableStateOf(SimpleStlParser.parseFile(modelFile, maxPreviewTriangles = 10_000))
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var rotationZDeg by remember { mutableFloatStateOf(0f) }
    var centerOnBed by remember { mutableStateOf(true) }
    var outputName by remember(modelFile) { mutableStateOf(modelFile.nameWithoutExtension + ".gcode") }

    var isSlicing by remember { mutableStateOf(false) }
    var sliceError by remember { mutableStateOf<String?>(null) }
    var sliceResult by remember { mutableStateOf<OrcaCliSliceResult?>(null) }
    var uploadStatus by remember { mutableStateOf<String?>(null) }

    var profileBrowserType by remember { mutableStateOf<OrcaProfileType?>(null) }
    var profileTargetSlotIdx by remember { mutableIntStateOf(0) }
    var showGcodeHeaderDialog by remember { mutableStateOf(false) }
    var previewRequest by remember { mutableStateOf<Pair<File, Boolean>?>(null) }
    var confirmUploadAndPrint by remember { mutableStateOf(false) }

    val slotColors = remember(slots) {
        slots.map { Color((it.colorHex and 0xFFFFFFL) or 0xFF000000L) }
    }

    fun resyncFromPrinter() {
        val nextSnap = state.toOrcaHardwareSnapshot(profileName)
        snapshot = nextSnap
        val nextSlots = OrcaPrinterSync.resolveSlots(nextSnap)
        slots = nextSlots
        multiExtruderActive = nextSlots.count { it.enabled } > 1
        jobSettings = jobSettings.copy(useAceChangeToolMacro = nextSnap.hasChangeToolMacro)
        resolvedMachine = null
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(0.93f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isCs) "Orca Slicer (Multi-ACE & Profily)" else "Orca Slicer (Multi-ACE & Profiles)",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (cliStatus.available) {
                                "✅ OrcaSlicer CLI (${cliStatus.version ?: "OK"}): ${cliStatus.binaryPath}"
                            } else {
                                if (isCs) "⚠️ OrcaSlicer CLI nenalezen – nainstalujte OrcaSlicer nebo vyberte spustitelný soubor"
                                else "⚠️ OrcaSlicer CLI not found – install OrcaSlicer or browse to the binary"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (cliStatus.available) Color(0xFF34D399) else MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = {
                            val fd = FileDialog(null as Frame?, "OrcaSlicer CLI", FileDialog.LOAD)
                            fd.isVisible = true
                            if (fd.directory != null && fd.file != null) {
                                val chosen = File(fd.directory, fd.file).absolutePath
                                cliPath = chosen
                                onUpdateConfig(config.copy(orcaSlicerPath = chosen))
                                cliStatus = OrcaCliSlicer.inspectStatus(chosen)
                            }
                        }) {
                            Text(if (isCs) "Cesta CLI" else "CLI Binary")
                        }
                        FilledTonalButton(onClick = { resyncFromPrinter() }) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isCs) "Synchronizovat" else "Sync")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = s.close)
                        }
                    }
                }

                // 2-column body
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Left column: 3D Bed Model Preview + Hardware Sync
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (isCs) "3D Model & Podložka" else "3D Model & Build Plate",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )

                                DesktopBedModel3DCanvas(
                                    mesh = modelMesh,
                                    snapshot = snapshot,
                                    scale = scale,
                                    rotationZDeg = rotationZDeg,
                                    wipeTowerActive = multiExtruderActive && jobSettings.wipeTowerEnabled,
                                    wipeTowerWidth = jobSettings.wipeTowerWidth,
                                    modelColor = slotColors.getOrElse(primarySlotIdx) { Color(0xFF38BDF8) },
                                    isCs = isCs,
                                    fileName = modelFile.name
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(onClick = {
                                        val fd = FileDialog(null as Frame?, if (isCs) "Vybrat 3D model" else "Select 3D model", FileDialog.LOAD)
                                        fd.isVisible = true
                                        if (fd.directory != null && fd.file != null) {
                                            val f = File(fd.directory, fd.file)
                                            modelFile = f
                                            sliceResult = null
                                            sliceError = null
                                        }
                                    }) {
                                        Text(if (isCs) "Vybrat STL / 3MF / OBJ" else "Select STL / 3MF / OBJ")
                                    }
                                    OutlinedButton(onClick = {
                                        modelFile = SimpleStlParser.writeCalibrationCubeStl(workDir, 20f)
                                        sliceResult = null
                                        sliceError = null
                                    }) {
                                        Text(if (isCs) "Kostka 20 mm" else "Cube 20 mm")
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(0.5f, 1f, 1.5f, 2f).forEach { sc ->
                                        FilterChip(
                                            selected = kotlin.math.abs(scale - sc) < 0.01f,
                                            onClick = { scale = sc },
                                            label = { Text("${(sc * 100).toInt()}%") }
                                        )
                                    }
                                    OutlinedButton(onClick = { rotationZDeg = (rotationZDeg + 45f) % 360f }) {
                                        Text("+45° Z (${rotationZDeg.toInt()}°)")
                                    }
                                    FilterChip(
                                        selected = centerOnBed,
                                        onClick = { centerOnBed = !centerOnBed },
                                        label = { Text(if (isCs) "Vystředit" else "Center") }
                                    )
                                }

                                OutlinedTextField(
                                    value = outputName,
                                    onValueChange = { outputName = it },
                                    label = { Text(if (isCs) "Výstupní název (.gcode)" else "Output filename (.gcode)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Hardware Sync & Multi-ACE / Toolhead Slots
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Hardware & Multi-ACE / Toolheads", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    AssistChip(onClick = {}, label = { Text(snapshot.feedMode.name) })
                                }
                                Text(
                                    String.format(
                                        Locale.US,
                                        "%s: %.0f × %.0f × %.0f mm • Nozzle %.2f mm",
                                        if (isCs) "Podložka" else "Bed",
                                        snapshot.bedWidth,
                                        snapshot.bedDepth,
                                        snapshot.maxPrintHeight,
                                        snapshot.nozzleDiameter
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = multiExtruderActive,
                                        onClick = { multiExtruderActive = !multiExtruderActive },
                                        label = { Text("Multi-filament") }
                                    )
                                    FilterChip(
                                        selected = jobSettings.useAceChangeToolMacro,
                                        onClick = {
                                            jobSettings = jobSettings.copy(useAceChangeToolMacro = !jobSettings.useAceChangeToolMacro)
                                        },
                                        label = { Text("ACE_CHANGE_TOOL") }
                                    )
                                }

                                slots.forEachIndexed { idx, slot ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Checkbox(
                                                checked = slot.enabled,
                                                onCheckedChange = { en ->
                                                    slots = slots.mapIndexed { i, x -> if (i == idx) x.copy(enabled = en) else x }
                                                }
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(Color((slot.colorHex and 0xFFFFFFL) or 0xFF000000L))
                                                    .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                                    .clickable {
                                                        val curColor = Color((slot.colorHex and 0xFFFFFFL) or 0xFF000000L)
                                                        val curPos = DesktopSlicerPalette.indexOfFirst { it == curColor }
                                                        val nextColor = DesktopSlicerPalette[(curPos + 1) % DesktopSlicerPalette.size]
                                                        val argb = 0xFF000000L or
                                                            ((nextColor.red * 255).toLong() shl 16) or
                                                            ((nextColor.green * 255).toLong() shl 8) or
                                                            (nextColor.blue * 255).toLong()
                                                        slots = slots.mapIndexed { i, x -> if (i == idx) x.copy(colorHex = argb) else x }
                                                    }
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(slot.sourceLabel, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                                Text(
                                                    "${slot.material} • ${slot.nozzleTemp}°C / ${slot.bedTemp}°C • PA ${slot.pressureAdvance}" +
                                                        if (slot.profileName.isNotBlank()) " • ${slot.profileName}" else "",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            FilterChip(
                                                selected = primarySlotIdx == slot.slotIndex,
                                                onClick = { primarySlotIdx = slot.slotIndex },
                                                label = { Text("Primary") }
                                            )
                                            OutlinedButton(
                                                onClick = {
                                                    profileTargetSlotIdx = idx
                                                    profileBrowserType = OrcaProfileType.FILAMENT
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) { Text("GitHub") }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Right column: Profiles + Print Settings + Slice Action & Result
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (isCs) "OrcaSlicer GitHub Profily" else "OrcaSlicer GitHub Profiles",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(if (isCs) "Tiskárna (Machine)" else "Machine Profile", fontWeight = FontWeight.Medium)
                                        Text(
                                            resolvedMachine?.name ?: if (isCs) "Klipper Hardware Sync" else "Klipper Hardware Sync",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(onClick = { profileBrowserType = OrcaProfileType.MACHINE }) {
                                        Text(if (isCs) "Procházet" else "Browse")
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(if (isCs) "Proces (Process)" else "Process Profile", fontWeight = FontWeight.Medium)
                                        Text(
                                            resolvedProcess?.name ?: if (isCs) "Vlastní parametry níže" else "Custom settings below",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    FilledTonalButton(onClick = { profileBrowserType = OrcaProfileType.PROCESS }) {
                                        Text(if (isCs) "Procházet" else "Browse")
                                    }
                                }
                            }
                        }

                        // Print parameters
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (isCs) "Parametry tisku" else "Print Settings",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                var layerStr by remember(jobSettings.layerHeight) { mutableStateOf(jobSettings.layerHeight.toString()) }
                                var infillStr by remember(jobSettings.fillDensity) { mutableStateOf(((jobSettings.fillDensity * 100f).toInt()).toString()) }
                                var wallsStr by remember(jobSettings.perimeters) { mutableStateOf(jobSettings.perimeters.toString()) }
                                var speedStr by remember(jobSettings.printSpeed) { mutableStateOf(jobSettings.printSpeed.toInt().toString()) }
                                var retractStr by remember(jobSettings.retractLength) { mutableStateOf(jobSettings.retractLength.toString()) }
                                var brimStr by remember(jobSettings.brimWidth) { mutableStateOf(jobSettings.brimWidth.toString()) }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = layerStr,
                                        onValueChange = {
                                            layerStr = it
                                            it.replace(",", ".").toFloatOrNull()?.let { v ->
                                                jobSettings = jobSettings.copy(layerHeight = v.coerceIn(0.06f, 0.4f))
                                            }
                                        },
                                        label = { Text(if (isCs) "Vrstva (mm)" else "Layer (mm)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = infillStr,
                                        onValueChange = {
                                            infillStr = it.filter { c -> c.isDigit() }
                                            infillStr.toIntOrNull()?.let { v ->
                                                jobSettings = jobSettings.copy(fillDensity = (v.coerceIn(0, 100) / 100f))
                                            }
                                        },
                                        label = { Text(if (isCs) "Výplň (%)" else "Infill (%)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = wallsStr,
                                        onValueChange = {
                                            wallsStr = it.filter { c -> c.isDigit() }
                                            wallsStr.toIntOrNull()?.let { v ->
                                                jobSettings = jobSettings.copy(perimeters = v.coerceIn(1, 12))
                                            }
                                        },
                                        label = { Text(if (isCs) "Stěny" else "Walls") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = speedStr,
                                        onValueChange = {
                                            speedStr = it.filter { c -> c.isDigit() }
                                            speedStr.toFloatOrNull()?.let { v ->
                                                jobSettings = jobSettings.copy(printSpeed = v.coerceIn(20f, 500f))
                                            }
                                        },
                                        label = { Text(if (isCs) "Rychlost (mm/s)" else "Speed (mm/s)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = retractStr,
                                        onValueChange = {
                                            retractStr = it
                                            it.replace(",", ".").toFloatOrNull()?.let { v ->
                                                jobSettings = jobSettings.copy(retractLength = v.coerceIn(0f, 10f))
                                            }
                                        },
                                        label = { Text(if (isCs) "Retrakce (mm)" else "Retract (mm)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = brimStr,
                                        onValueChange = {
                                            brimStr = it
                                            it.replace(",", ".").toFloatOrNull()?.let { v ->
                                                jobSettings = jobSettings.copy(brimWidth = v.coerceIn(0f, 30f))
                                            }
                                        },
                                        label = { Text("Brim (mm)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = !jobSettings.supportEnabled,
                                        onClick = { jobSettings = jobSettings.copy(supportEnabled = false) },
                                        label = { Text(if (isCs) "Bez podpor" else "No supports") }
                                    )
                                    FilterChip(
                                        selected = jobSettings.supportEnabled && jobSettings.supportType == "normal",
                                        onClick = { jobSettings = jobSettings.copy(supportEnabled = true, supportType = "normal") },
                                        label = { Text(if (isCs) "Podpory Normal" else "Supports Normal") }
                                    )
                                    FilterChip(
                                        selected = jobSettings.supportEnabled && jobSettings.supportType == "tree",
                                        onClick = { jobSettings = jobSettings.copy(supportEnabled = true, supportType = "tree") },
                                        label = { Text(if (isCs) "Podpory Tree" else "Supports Tree") }
                                    )
                                    FilterChip(
                                        selected = jobSettings.wipeTowerEnabled,
                                        onClick = { jobSettings = jobSettings.copy(wipeTowerEnabled = !jobSettings.wipeTowerEnabled) },
                                        label = { Text(if (isCs) "Čisticí věž" else "Wipe Tower") }
                                    )
                                }
                            }
                        }

                        // Slice button
                        Button(
                            onClick = {
                                val bin = OrcaCliSlicer.detectOrcaSlicerBinary(cliPath)
                                if (bin == null) {
                                    sliceError = if (isCs) "OrcaSlicer CLI binárka nebyla nalezena." else "OrcaSlicer CLI binary not found."
                                    return@Button
                                }
                                isSlicing = true
                                sliceError = null
                                uploadStatus = null
                                val jobDir = File(workDir, "job_${System.currentTimeMillis()}").apply { mkdirs() }
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        OrcaCliSlicer.sliceModel(
                                            binary = bin,
                                            request = OrcaCliSliceRequest(
                                                modelFile = modelFile,
                                                outputDir = jobDir,
                                                snapshot = snapshot,
                                                slots = slots,
                                                settings = jobSettings.copy(primarySlotIndex = primarySlotIdx),
                                                multiExtruderActive = multiExtruderActive,
                                                scale = scale,
                                                rotationZDeg = rotationZDeg,
                                                centerOnBed = centerOnBed,
                                                resolvedMachine = resolvedMachine,
                                                resolvedProcess = resolvedProcess,
                                                resolvedFilaments = resolvedFilaments.toMap()
                                            )
                                        )
                                    }
                                    isSlicing = false
                                    if (res.success && res.gcodeFile != null) {
                                        sliceResult = res
                                    } else {
                                        sliceError = res.error ?: "OrcaSlicer CLI failed"
                                    }
                                }
                            },
                            enabled = cliStatus.available && !isSlicing,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (isSlicing) {
                                    if (isCs) "Slicuji v OrcaSlicer CLI..." else "Slicing with OrcaSlicer CLI..."
                                } else {
                                    if (isCs) "Slicovat (Orca CLI)" else "Slice (Orca CLI)"
                                }
                            )
                        }

                        if (isSlicing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        sliceError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }

                        // Slice result
                        sliceResult?.let { res ->
                            val gcodeFile = res.gcodeFile
                            if (gcodeFile != null && gcodeFile.exists()) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = Color(0x2234D399))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            if (isCs) "✅ Výsledek slicování" else "✅ Slice Result",
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF34D399)
                                        )
                                        Text(
                                            String.format(
                                                Locale.US,
                                                "%s: %d • %s • %.1f g (%.2f m) • %s",
                                                if (isCs) "Vrstev" else "Layers",
                                                res.totalLayers,
                                                res.estimatedTimeText.ifBlank { "—" },
                                                res.filamentGrams,
                                                res.filamentMm / 1000.0,
                                                formatSlicerBytes(res.gcodeSizeBytes)
                                            ),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            FilledTonalButton(onClick = { previewRequest = gcodeFile to true }) {
                                                Text(if (isCs) "3D Náhled" else "3D Preview")
                                            }
                                            OutlinedButton(onClick = { previewRequest = gcodeFile to false }) {
                                                Text(if (isCs) "2D Náhled" else "2D Preview")
                                            }
                                            OutlinedButton(onClick = { showGcodeHeaderDialog = true }) {
                                                Text(if (isCs) "Hlavička" else "Header")
                                            }
                                            OutlinedButton(onClick = {
                                                val fd = FileDialog(null as Frame?, s.save, FileDialog.SAVE)
                                                fd.file = outputName.ifBlank { gcodeFile.name }
                                                fd.isVisible = true
                                                if (fd.directory != null && fd.file != null) {
                                                    runCatching {
                                                        gcodeFile.copyTo(File(fd.directory, fd.file), overwrite = true)
                                                        uploadStatus = "${s.saved}: ${fd.file}"
                                                    }.onFailure { uploadStatus = "${s.errorPrefix}: ${it.message}" }
                                                }
                                            }) {
                                                Text(s.save)
                                            }
                                            Button(onClick = {
                                                val bytes = gcodeFile.readBytes()
                                                val targetName = outputName.trim().ifBlank { gcodeFile.name }
                                                uploadStatus = "${s.uploading} $targetName..."
                                                moonraker.uploadFileBytes("gcodes", targetName, bytes, startPrint = false) { ok, err ->
                                                    uploadStatus = if (ok) "${s.saved}: $targetName" else "${s.errorPrefix}: $err"
                                                }
                                            }) {
                                                Text(if (isCs) "Nahrát do tiskárny" else "Upload")
                                            }
                                            Button(
                                                onClick = { confirmUploadAndPrint = true },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                                            ) {
                                                Text(if (isCs) "Nahrát a Tisknout" else "Upload & Print")
                                            }
                                        }
                                        uploadStatus?.let {
                                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    previewRequest?.let { (file, init3D) ->
        DesktopGcodeToolpathPreviewDialog(
            filename = outputName.ifBlank { file.name },
            moonraker = moonraker,
            state = state,
            localGcodeFile = file,
            initial3D = init3D,
            customToolColors = slotColors,
            onDismiss = { previewRequest = null }
        )
    }

    if (showGcodeHeaderDialog) {
        val gFile = sliceResult?.gcodeFile
        val headText = remember(gFile) {
            if (gFile != null && gFile.exists()) {
                gFile.bufferedReader(Charsets.UTF_8).useLines { it.take(100).joinToString("\n") }
            } else ""
        }
        AlertDialog(
            onDismissRequest = { showGcodeHeaderDialog = false },
            title = { Text(outputName.ifBlank { "G-code" }) },
            text = {
                Box(
                    modifier = Modifier.widthIn(min = 500.dp, max = 760.dp).heightIn(max = 420.dp)
                        .background(Color(0xFF0A0F18), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        headText + "\n\n--- CLI Log ---\n" + (sliceResult?.logs.orEmpty()),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFCBD5E1)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showGcodeHeaderDialog = false }) { Text(s.close) }
            }
        )
    }

    if (confirmUploadAndPrint) {
        val gFile = sliceResult?.gcodeFile
        val targetName = outputName.trim().ifBlank { gFile?.name ?: "model.gcode" }
        AlertDialog(
            onDismissRequest = { confirmUploadAndPrint = false },
            title = { Text(s.startPrintTitle) },
            text = { Text(if (isCs) "Nahrát \"$targetName\" a ihned spustit tisk?" else "Upload \"$targetName\" and start printing immediately?") },
            confirmButton = {
                Button(onClick = {
                    confirmUploadAndPrint = false
                    if (gFile != null && gFile.exists()) {
                        val bytes = gFile.readBytes()
                        moonraker.uploadFileBytes("gcodes", targetName, bytes, startPrint = true) { ok, err ->
                            if (ok) {
                                onPrintStarted()
                                onDismiss()
                            } else {
                                uploadStatus = "${s.errorPrefix}: $err"
                            }
                        }
                    }
                }) { Text(s.printAction) }
            },
            dismissButton = {
                TextButton(onClick = { confirmUploadAndPrint = false }) { Text(s.cancel) }
            }
        )
    }

    profileBrowserType?.let { pType ->
        DesktopOrcaProfileBrowserDialog(
            repo = repo,
            type = pType,
            isCs = isCs,
            onDismiss = { profileBrowserType = null },
            onProfileResolved = { resolved ->
                when (pType) {
                    OrcaProfileType.MACHINE -> {
                        val (nextSnap, nextSet) = OrcaPrinterSync.applyMachineProfile(snapshot, jobSettings, resolved)
                        snapshot = nextSnap
                        jobSettings = nextSet
                        resolvedMachine = resolved
                    }
                    OrcaProfileType.PROCESS -> {
                        jobSettings = OrcaPrinterSync.applyProcessProfile(jobSettings, resolved)
                        resolvedProcess = resolved
                    }
                    OrcaProfileType.FILAMENT -> {
                        val idx = profileTargetSlotIdx.coerceIn(0, slots.lastIndex)
                        val updatedSlot = OrcaPrinterSync.applyFilamentProfile(slots[idx], resolved)
                        slots = slots.mapIndexed { i, x -> if (i == idx) updatedSlot else x }
                        resolvedFilaments[updatedSlot.slotIndex] = resolved
                    }
                }
                profileBrowserType = null
            }
        )
    }
}

private data class ProjectedTri(
    val x0: Float, val y0: Float,
    val x1: Float, val y1: Float,
    val x2: Float, val y2: Float,
    val depth: Float,
    val light: Float
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DesktopBedModel3DCanvas(
    mesh: StlTriangleMesh?,
    snapshot: OrcaHardwareSnapshot,
    scale: Float,
    rotationZDeg: Float,
    wipeTowerActive: Boolean,
    wipeTowerWidth: Float,
    modelColor: Color,
    isCs: Boolean,
    fileName: String
) {
    var yaw by remember { mutableFloatStateOf(-0.65f) }
    var pitch by remember { mutableFloatStateOf(0.65f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var wireframe by remember { mutableStateOf(false) }

    val rad = (rotationZDeg * PI / 180.0).toFloat()
    val cr = cos(rad)
    val sr = sin(rad)
    val bMinX = snapshot.bedMinX
    val bMinY = snapshot.bedMinY
    val bMaxX = snapshot.bedMaxX
    val bMaxY = snapshot.bedMaxY
    val bW = snapshot.bedWidth
    val bD = snapshot.bedDepth
    val bH = snapshot.maxPrintHeight
    val midX = (bMinX + bMaxX) * 0.5f
    val midY = (bMinY + bMaxY) * 0.5f

    var outOfBounds by remember { mutableStateOf(false) }
    var dimsLabel by remember { mutableStateOf("") }

    LaunchedEffect(mesh, scale, rotationZDeg, bMinX, bMaxX, bMinY, bMaxY, bH) {
        if (mesh == null) {
            outOfBounds = false
            dimsLabel = fileName
            return@LaunchedEffect
        }
        var mnX = Float.POSITIVE_INFINITY
        var mxX = Float.NEGATIVE_INFINITY
        var mnY = Float.POSITIVE_INFINITY
        var mxY = Float.NEGATIVE_INFINITY
        var mxZ = 0f
        val pos = mesh.positions
        var i = 0
        while (i + 2 < pos.size) {
            val lx = pos[i] * scale
            val ly = pos[i + 1] * scale
            val lz = pos[i + 2] * scale
            val wx = midX + (lx * cr - ly * sr)
            val wy = midY + (lx * sr + ly * cr)
            if (wx < mnX) mnX = wx; if (wx > mxX) mxX = wx
            if (wy < mnY) mnY = wy; if (wy > mxY) mxY = wy
            if (lz > mxZ) mxZ = lz
            i += 3
        }
        outOfBounds = mnX < bMinX || mxX > bMaxX || mnY < bMinY || mxY > bMaxY || mxZ > bH
        dimsLabel = String.format(
            Locale.US,
            "%.1f × %.1f × %.1f mm (%d tris)",
            mxX - mnX, mxY - mnY, mxZ, mesh.triangleCount
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0A0F18))
                .clipToBounds()
                .onPointerEvent(PointerEventType.Scroll) { ev ->
                    val dy = ev.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (dy != 0f) {
                        zoom = (zoom * if (dy < 0f) 1.15f else 0.87f).coerceIn(0.4f, 8f)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        yaw -= drag.x * 0.008f
                        pitch = (pitch + drag.y * 0.008f).coerceIn(-0.2f, 1.5f)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val span = max(max(bW, bD), bH * 0.65f)
                val effScale = (min(size.width, size.height) * 0.6f / span) * zoom
                val cy = cos(yaw)
                val sy_ = sin(yaw)
                val cp = cos(pitch)
                val sp = sin(pitch)
                val camDist = span * 3.0f

                fun proj(wx: Float, wy: Float, wz: Float): Triple<Float, Float, Float> {
                    val dx = wx - midX
                    val dy = wy - midY
                    val dz = wz - min(45f, bH * 0.15f)
                    val x1 = dx * cy - dy * sy_
                    val y1 = dx * sy_ + dy * cy
                    val y2 = y1 * cp - dz * sp
                    val z2 = y1 * sp + dz * cp
                    val persp = camDist / max(30f, camDist + y2)
                    return Triple(
                        size.width * 0.5f + x1 * effScale * persp,
                        size.height * 0.6f - z2 * effScale * persp,
                        y2
                    )
                }

                val c0 = proj(bMinX, bMinY, 0f)
                val c1 = proj(bMaxX, bMinY, 0f)
                val c2 = proj(bMaxX, bMaxY, 0f)
                val c3 = proj(bMinX, bMaxY, 0f)
                val bedPoly = Path().apply {
                    moveTo(c0.first, c0.second)
                    lineTo(c1.first, c1.second)
                    lineTo(c2.first, c2.second)
                    lineTo(c3.first, c3.second)
                    close()
                }
                drawPath(bedPoly, color = Color(0xD0141E30))
                drawPath(bedPoly, color = Color(0xFF334155), style = Stroke(1.5f))

                val stepMm = 50f
                var gx = ceil(bMinX / stepMm) * stepMm
                while (gx < bMaxX) {
                    val a = proj(gx, bMinY, 0f)
                    val b = proj(gx, bMaxY, 0f)
                    drawLine(Color(0x66475569), Offset(a.first, a.second), Offset(b.first, b.second), strokeWidth = 1f)
                    gx += stepMm
                }
                var gy = ceil(bMinY / stepMm) * stepMm
                while (gy < bMaxY) {
                    val a = proj(bMinX, gy, 0f)
                    val b = proj(bMaxX, gy, 0f)
                    drawLine(Color(0x66475569), Offset(a.first, a.second), Offset(b.first, b.second), strokeWidth = 1f)
                    gy += stepMm
                }

                if (wipeTowerActive) {
                    val wtw = wipeTowerWidth.coerceIn(25f, 80f)
                    val wx1 = bMaxX - 18f
                    val wx0 = wx1 - wtw
                    val wy1 = bMaxY - 18f
                    val wy0 = wy1 - 24f
                    val p0 = proj(wx0, wy0, 0f)
                    val p1 = proj(wx1, wy0, 0f)
                    val p2 = proj(wx1, wy1, 0f)
                    val p3 = proj(wx0, wy1, 0f)
                    val wtPoly = Path().apply {
                        moveTo(p0.first, p0.second)
                        lineTo(p1.first, p1.second)
                        lineTo(p2.first, p2.second)
                        lineTo(p3.first, p3.second)
                        close()
                    }
                    drawPath(wtPoly, color = Color(0x40FB923C))
                    drawPath(wtPoly, color = Color(0xFFFB923C), style = Stroke(1.5f))
                }

                if (mesh != null) {
                    val pos = mesh.positions
                    val norms = mesh.normals
                    val tris = ArrayList<ProjectedTri>(mesh.triangleCount)
                    for (t in 0 until mesh.triangleCount) {
                        val b = t * 9
                        val nb = t * 3
                        val nx = norms[nb] * cr - norms[nb + 1] * sr
                        val ny = norms[nb] * sr + norms[nb + 1] * cr
                        val nz = norms[nb + 2]

                        val v0 = proj(midX + (pos[b] * cr - pos[b + 1] * sr) * scale, midY + (pos[b] * sr + pos[b + 1] * cr) * scale, pos[b + 2] * scale)
                        val v1 = proj(midX + (pos[b + 3] * cr - pos[b + 4] * sr) * scale, midY + (pos[b + 3] * sr + pos[b + 4] * cr) * scale, pos[b + 5] * scale)
                        val v2 = proj(midX + (pos[b + 6] * cr - pos[b + 7] * sr) * scale, midY + (pos[b + 6] * sr + pos[b + 7] * cr) * scale, pos[b + 8] * scale)

                        val light = (0.45f + (nx * 0.25f - ny * 0.35f + nz * 0.7f) * 0.45f).coerceIn(0.28f, 1.0f)
                        tris.add(
                            ProjectedTri(
                                v0.first, v0.second,
                                v1.first, v1.second,
                                v2.first, v2.second,
                                (v0.third + v1.third + v2.third) / 3f,
                                light
                            )
                        )
                    }
                    tris.sortByDescending { it.depth }
                    val triPath = Path()
                    for (tri in tris) {
                        triPath.reset()
                        triPath.moveTo(tri.x0, tri.y0)
                        triPath.lineTo(tri.x1, tri.y1)
                        triPath.lineTo(tri.x2, tri.y2)
                        triPath.close()
                        if (wireframe) {
                            drawPath(triPath, color = modelColor, style = Stroke(1f))
                        } else {
                            val shaded = Color(
                                red = (modelColor.red * tri.light).coerceIn(0f, 1f),
                                green = (modelColor.green * tri.light).coerceIn(0f, 1f),
                                blue = (modelColor.blue * tri.light).coerceIn(0f, 1f)
                            )
                            drawPath(triPath, color = shaded)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilledTonalButton(
                    onClick = { yaw = -0.65f; pitch = 0.65f; zoom = 1f },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("Iso", style = MaterialTheme.typography.labelSmall) }
                FilledTonalButton(
                    onClick = { yaw = 0f; pitch = 1.54f },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("Top", style = MaterialTheme.typography.labelSmall) }
                FilledTonalButton(
                    onClick = { yaw = 0f; pitch = 0.06f },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) { Text("Front", style = MaterialTheme.typography.labelSmall) }
                FilterChip(
                    selected = wireframe,
                    onClick = { wireframe = !wireframe },
                    label = { Text(if (isCs) "Drátěný" else "Wire", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(dimsLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (outOfBounds) {
                Text(
                    if (isCs) "⚠️ Model přesahuje podložku!" else "⚠️ Exceeds bed bounds!",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun DesktopOrcaProfileBrowserDialog(
    repo: OrcaGitHubProfileRepository,
    type: OrcaProfileType,
    isCs: Boolean,
    onDismiss: () -> Unit,
    onProfileResolved: (ResolvedOrcaProfile) -> Unit
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var vendors by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedVendor by remember { mutableStateOf("") }
    var bundle by remember { mutableStateOf<OrcaVendorBundle?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf("") }
    var showBase by remember { mutableStateOf(false) }
    var resolvingName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        isLoading = true
        runCatching { repo.fetchVendors(false) }
            .onSuccess { list ->
                vendors = list
                selectedVendor = list.firstOrNull { it.equals("Snapmaker", true) }
                    ?: list.firstOrNull { it.equals("Generic", true) }
                    ?: list.firstOrNull().orEmpty()
                isLoading = false
            }
            .onFailure { err ->
                isLoading = false
                error = err.message
            }
    }

    LaunchedEffect(selectedVendor) {
        if (selectedVendor.isBlank()) return@LaunchedEffect
        isLoading = true
        error = null
        repo.fetchVendorBundle(selectedVendor, false)
            .onSuccess {
                bundle = it
                isLoading = false
            }
            .onFailure {
                error = it.message
                isLoading = false
            }
    }

    val filtered = remember(bundle, type, search, showBase) {
        val raw = when (type) {
            OrcaProfileType.MACHINE -> bundle?.machines.orEmpty()
            OrcaProfileType.PROCESS -> bundle?.processes.orEmpty()
            OrcaProfileType.FILAMENT -> bundle?.filaments.orEmpty()
        }
        raw.filter { item ->
            (showBase || !item.isLikelyBaseTemplate) &&
                (search.isBlank() || item.name.contains(search, ignoreCase = true))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("GitHub OrcaSlicer (${type.name})") },
        text = {
            Column(
                modifier = Modifier.widthIn(min = 520.dp, max = 720.dp).heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (vendors.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        vendors.forEach { v ->
                            FilterChip(
                                selected = v == selectedVendor,
                                onClick = { selectedVendor = v },
                                label = { Text(v) }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text(s.searchFile) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = showBase,
                        onClick = { showBase = !showBase },
                        label = { Text("@base") }
                    )
                }

                if (isLoading || resolvingName != null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(filtered.take(150), key = { it.name }) { entry ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable(enabled = resolvingName == null) {
                                resolvingName = entry.name
                                scope.launch {
                                    repo.resolveProfileByName(selectedVendor, entry.name, type)
                                        .onSuccess { resolved ->
                                            resolvingName = null
                                            onProfileResolved(resolved)
                                        }
                                        .onFailure { err ->
                                            resolvingName = null
                                            error = err.message
                                        }
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, fontWeight = FontWeight.Medium)
                                    Text(
                                        if (entry.isLikelyBaseTemplate) "${entry.vendor} • @base" else entry.vendor,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(if (isCs) "Použít" else "Apply", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        }
    )
}

private fun formatSlicerBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
