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
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.unit.Dp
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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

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

enum class DesktopSlicerCategory {
    QUALITY,
    STRENGTH,
    SPEED,
    SUPPORT,
    MULTI,
    GCODE
}

@Stable
class DesktopSlicerWorkspaceState(
    printerKey: String,
    initialState: PrinterState,
    profileName: String
) {
    val workDir: File = File(DesktopDataPaths.dataDir(), "desktop_slicer_jobs").apply { mkdirs() }
    val presetStore = OrcaPresetStore(File(DesktopDataPaths.dataDir(), "slicer_presets.json"))
    val repo = OrcaGitHubProfileRepository(cacheDir = File(DesktopDataPaths.dataDir(), "orca_profiles"))

    private val initialStore = presetStore.load()
    private val key = printerKey.ifBlank { profileName.ifBlank { "default" } }

    var snapshot by mutableStateOf(initialState.toOrcaHardwareSnapshot(profileName))
    var slots by mutableStateOf(OrcaPrinterSync.resolveSlots(snapshot))
    var multiExtruderActive by mutableStateOf(slots.count { it.enabled } > 1)
    var primarySlotIdx by mutableIntStateOf(initialStore.lastByPrinter[key]?.primarySlotIndex ?: 0)
    var jobSettings by mutableStateOf(
        initialStore.lastByPrinter[key] ?: OrcaJobSettings(useAceChangeToolMacro = snapshot.hasChangeToolMacro)
    )

    var presets by mutableStateOf(initialStore.presets)
    var selectedPresetId by mutableStateOf("")
    var presetNameDraft by mutableStateOf("")
    var activeCategory by mutableStateOf(DesktopSlicerCategory.QUALITY)
    var viewportMode by mutableIntStateOf(0) // 0 = 3D Bed Model, 1 = 2D/3D G-code Toolpath

    var resolvedMachine by mutableStateOf<ResolvedOrcaProfile?>(null)
    var resolvedProcess by mutableStateOf<ResolvedOrcaProfile?>(null)
    val resolvedFilaments = mutableStateMapOf<Int, ResolvedOrcaProfile>()

    var modelFile by mutableStateOf(SimpleStlParser.writeCalibrationCubeStl(workDir, 20f))
    var modelMesh by mutableStateOf(SimpleStlParser.parseAnyModelFile(modelFile, maxPreviewTriangles = 12_000))
    var scale by mutableFloatStateOf(1f)
    var rotationZDeg by mutableFloatStateOf(0f)
    var mirrorX by mutableStateOf(false)
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)
    var copies by mutableIntStateOf(1)
    var centerOnBed by mutableStateOf(true)
    var outputName by mutableStateOf(modelFile.nameWithoutExtension + ".gcode")

    var isSlicing by mutableStateOf(false)
    var sliceError by mutableStateOf<String?>(null)
    var sliceResult by mutableStateOf<OrcaCliSliceResult?>(null)
    var uploadStatus by mutableStateOf<String?>(null)

    fun selectModel(file: File) {
        modelFile = file
        modelMesh = SimpleStlParser.parseAnyModelFile(file, maxPreviewTriangles = 12_000)
        outputName = file.nameWithoutExtension + ".gcode"
        sliceResult = null
        sliceError = null
        viewportMode = 0
    }

    fun resyncFromPrinter(state: PrinterState, name: String) {
        val nextSnap = state.toOrcaHardwareSnapshot(name)
        snapshot = nextSnap
        val nextSlots = OrcaPrinterSync.resolveSlots(nextSnap)
        slots = nextSlots
        multiExtruderActive = nextSlots.count { it.enabled } > 1
        jobSettings = jobSettings.copy(useAceChangeToolMacro = nextSnap.hasChangeToolMacro)
        resolvedMachine = null
    }
}

@Composable
fun DesktopSlicerTab(
    workspace: DesktopSlicerWorkspaceState,
    moonraker: MoonrakerClient,
    state: PrinterState,
    profileName: String,
    profileKey: String,
    config: DesktopConfig,
    onUpdateConfig: (DesktopConfig) -> Unit,
    onPrintStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier.fillMaxSize()) {
        DesktopSlicerWorkspaceContent(
            workspace = workspace,
            moonraker = moonraker,
            state = state,
            profileName = profileName,
            profileKey = profileKey,
            config = config,
            onUpdateConfig = onUpdateConfig,
            onPrintStarted = onPrintStarted,
            onDismissModal = null,
            modifier = Modifier.fillMaxSize().padding(14.dp)
        )
    }
}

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
    val ws = remember(profileName) { DesktopSlicerWorkspaceState(profileName, state, profileName) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(0.94f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            DesktopSlicerWorkspaceContent(
                workspace = ws,
                moonraker = moonraker,
                state = state,
                profileName = profileName,
                profileKey = profileName,
                config = config,
                onUpdateConfig = onUpdateConfig,
                onPrintStarted = {
                    onPrintStarted()
                    onDismiss()
                },
                onDismissModal = onDismiss,
                modifier = Modifier.fillMaxSize().padding(16.dp)
            )
        }
    }
}

@Composable
private fun DesktopSlicerWorkspaceContent(
    workspace: DesktopSlicerWorkspaceState,
    moonraker: MoonrakerClient,
    state: PrinterState,
    profileName: String,
    profileKey: String,
    config: DesktopConfig,
    onUpdateConfig: (DesktopConfig) -> Unit,
    onPrintStarted: () -> Unit,
    onDismissModal: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val isCs = s.tabPrinter == "Tiskárna"
    val scope = rememberCoroutineScope()

    var cliPath by remember(config.orcaSlicerPath) { mutableStateOf(config.orcaSlicerPath) }
    var cliStatus by remember(cliPath) { mutableStateOf(OrcaCliSlicer.inspectStatus(cliPath)) }

    var profileBrowserType by remember { mutableStateOf<OrcaProfileType?>(null) }
    var profileTargetSlotIdx by remember { mutableIntStateOf(0) }
    var showGcodeHeaderDialog by remember { mutableStateOf(false) }
    var previewRequest by remember { mutableStateOf<Pair<File, Boolean>?>(null) }
    var confirmUploadAndPrint by remember { mutableStateOf(false) }

    val slotColors = remember(workspace.slots) {
        workspace.slots.map { Color((it.colorHex and 0xFFFFFFL) or 0xFF000000L) }
    }
    val key = profileKey.ifBlank { profileName.ifBlank { "default" } }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Header bar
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
                FilledTonalButton(onClick = { workspace.resyncFromPrinter(state, profileName) }) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isCs) "Synchronizovat" else "Sync")
                }
                if (onDismissModal != null) {
                    IconButton(onClick = onDismissModal) {
                        Icon(Icons.Default.Close, contentDescription = s.close)
                    }
                }
            }
        }

        // 2-pane PC workspace
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Left column: Presets, Model + Transforms, Hardware Sync, PC Category Settings
            Column(
                modifier = Modifier.weight(0.95f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Presets & GitHub Profiles
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (isCs) "Presety & GitHub Profily" else "Presets & GitHub Profiles",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${workspace.presets.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (workspace.presets.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                workspace.presets.forEach { preset ->
                                    FilterChip(
                                        selected = workspace.selectedPresetId == preset.id,
                                        onClick = {
                                            workspace.selectedPresetId = preset.id
                                            workspace.presetNameDraft = preset.name
                                            workspace.jobSettings = preset.settings
                                            workspace.primarySlotIdx = preset.primarySlotIndex
                                            workspace.multiExtruderActive = preset.multiExtruderActive
                                            workspace.uploadStatus = "${s.saved}: ${preset.name}"
                                        },
                                        label = { Text(preset.name, maxLines = 1) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = workspace.presetNameDraft,
                                onValueChange = { workspace.presetNameDraft = it },
                                label = { Text(if (isCs) "Název presetu" else "Preset name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = {
                                val name = workspace.presetNameDraft.trim().ifBlank { "Preset" }
                                val existing = workspace.presets.firstOrNull { it.name.equals(name, ignoreCase = true) }
                                val id = existing?.id ?: "preset_${System.currentTimeMillis()}"
                                val snap = workspace.presetStore.upsertPreset(
                                    OrcaSlicerPreset(
                                        id = id,
                                        name = name,
                                        printerKey = key,
                                        settings = workspace.jobSettings.copy(primarySlotIndex = workspace.primarySlotIdx),
                                        primarySlotIndex = workspace.primarySlotIdx,
                                        multiExtruderActive = workspace.multiExtruderActive
                                    )
                                )
                                workspace.presets = snap.presets
                                workspace.selectedPresetId = id
                                workspace.presetNameDraft = name
                            }) { Text(if (isCs) "Uložit" else "Save") }
                            if (workspace.selectedPresetId.isNotBlank()) {
                                OutlinedIconButton(onClick = {
                                    val snap = workspace.presetStore.deletePreset(workspace.selectedPresetId)
                                    workspace.presets = snap.presets
                                    workspace.selectedPresetId = ""
                                    workspace.presetNameDraft = ""
                                }) { Icon(Icons.Default.Delete, contentDescription = s.deleteAction) }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(if (isCs) "Tiskárna (Machine)" else "Machine Profile", fontWeight = FontWeight.Medium)
                                Text(
                                    workspace.resolvedMachine?.name
                                        ?: workspace.jobSettings.machineProfileName.ifBlank { "Klipper Hardware Sync" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(onClick = { profileBrowserType = OrcaProfileType.MACHINE }) {
                                Text("GitHub")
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
                                    workspace.resolvedProcess?.name
                                        ?: workspace.jobSettings.processProfileName.ifBlank { if (isCs) "Vlastní parametry" else "Custom parameters" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(onClick = { profileBrowserType = OrcaProfileType.PROCESS }) {
                                Text("GitHub")
                            }
                        }
                    }
                }

                // Model & Plate Transforms
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (isCs) "3D Model & Transformace" else "3D Model & Transforms",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                workspace.modelFile.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val fd = FileDialog(null as Frame?, if (isCs) "Vybrat 3D model" else "Select 3D model", FileDialog.LOAD)
                                fd.isVisible = true
                                if (fd.directory != null && fd.file != null) {
                                    workspace.selectModel(File(fd.directory, fd.file))
                                }
                            }) {
                                Text(if (isCs) "Vybrat STL / 3MF / OBJ" else "Select STL / 3MF / OBJ")
                            }
                            OutlinedButton(onClick = {
                                workspace.selectModel(SimpleStlParser.writeCalibrationCubeStl(workspace.workDir, 20f))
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
                                    selected = abs(workspace.scale - sc) < 0.01f,
                                    onClick = { workspace.scale = sc },
                                    label = { Text("${(sc * 100).toInt()}%") }
                                )
                            }
                            OutlinedButton(onClick = { workspace.rotationZDeg = (workspace.rotationZDeg + 45f) % 360f }) {
                                Text("+45° Z (${workspace.rotationZDeg.toInt()}°)")
                            }
                            FilterChip(
                                selected = workspace.mirrorX,
                                onClick = { workspace.mirrorX = !workspace.mirrorX },
                                label = { Text(if (isCs) "Zrcadlit X" else "Mirror X") }
                            )
                            FilterChip(
                                selected = workspace.centerOnBed,
                                onClick = { workspace.centerOnBed = !workspace.centerOnBed },
                                label = { Text(if (isCs) "Vystředit" else "Center") }
                            )
                        }

                        var scaleStr by remember(workspace.scale) { mutableStateOf(workspace.scale.toString()) }
                        var rotStr by remember(workspace.rotationZDeg) { mutableStateOf(workspace.rotationZDeg.toInt().toString()) }
                        var copiesStr by remember(workspace.copies) { mutableStateOf(workspace.copies.toString()) }
                        var offXStr by remember(workspace.offsetX) { mutableStateOf(workspace.offsetX.toString()) }
                        var offYStr by remember(workspace.offsetY) { mutableStateOf(workspace.offsetY.toString()) }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = scaleStr,
                                onValueChange = {
                                    scaleStr = it
                                    it.replace(",", ".").toFloatOrNull()?.let { v -> workspace.scale = v.coerceIn(0.05f, 5f) }
                                },
                                label = { Text(if (isCs) "Měřítko" else "Scale") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = rotStr,
                                onValueChange = {
                                    rotStr = it
                                    it.replace(",", ".").toFloatOrNull()?.let { v -> workspace.rotationZDeg = v }
                                },
                                label = { Text("Z (°)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = copiesStr,
                                onValueChange = {
                                    copiesStr = it.filter { c -> c.isDigit() }
                                    copiesStr.toIntOrNull()?.let { v -> workspace.copies = v.coerceIn(1, 25) }
                                },
                                label = { Text(if (isCs) "Kopie" else "Copies") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = offXStr,
                                onValueChange = {
                                    offXStr = it
                                    it.replace(",", ".").toFloatOrNull()?.let { v -> workspace.offsetX = v }
                                },
                                label = { Text("X (mm)") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                            OutlinedTextField(
                                value = offYStr,
                                onValueChange = {
                                    offYStr = it
                                    it.replace(",", ".").toFloatOrNull()?.let { v -> workspace.offsetY = v }
                                },
                                label = { Text("Y (mm)") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                            OutlinedTextField(
                                value = workspace.outputName,
                                onValueChange = { workspace.outputName = it },
                                label = { Text("G-code") },
                                singleLine = true,
                                modifier = Modifier.weight(1.4f)
                            )
                        }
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
                            AssistChip(onClick = {}, label = { Text(workspace.snapshot.feedMode.name) })
                        }
                        Text(
                            String.format(
                                Locale.US,
                                "%s: %.0f × %.0f × %.0f mm • Nozzle %.2f mm",
                                if (isCs) "Podložka" else "Bed",
                                workspace.snapshot.bedWidth,
                                workspace.snapshot.bedDepth,
                                workspace.snapshot.maxPrintHeight,
                                workspace.snapshot.nozzleDiameter
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = workspace.multiExtruderActive,
                                onClick = { workspace.multiExtruderActive = !workspace.multiExtruderActive },
                                label = { Text("Multi-filament") }
                            )
                            FilterChip(
                                selected = workspace.jobSettings.useAceChangeToolMacro,
                                onClick = {
                                    workspace.jobSettings = workspace.jobSettings.copy(
                                        useAceChangeToolMacro = !workspace.jobSettings.useAceChangeToolMacro
                                    )
                                },
                                label = { Text("ACE_CHANGE_TOOL") }
                            )
                        }

                        workspace.slots.forEachIndexed { idx, slot ->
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
                                            workspace.slots = workspace.slots.mapIndexed { i, x -> if (i == idx) x.copy(enabled = en) else x }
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
                                                workspace.slots = workspace.slots.mapIndexed { i, x -> if (i == idx) x.copy(colorHex = argb) else x }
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
                                        selected = workspace.primarySlotIdx == slot.slotIndex,
                                        onClick = { workspace.primarySlotIdx = slot.slotIndex },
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

                // PC-style Parameter Category Tabs
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val categories = listOf(
                                DesktopSlicerCategory.QUALITY to (if (isCs) "Kvalita" else "Quality"),
                                DesktopSlicerCategory.STRENGTH to (if (isCs) "Síla" else "Strength"),
                                DesktopSlicerCategory.SPEED to (if (isCs) "Rychlost" else "Speed"),
                                DesktopSlicerCategory.SUPPORT to (if (isCs) "Podpory" else "Support"),
                                DesktopSlicerCategory.MULTI to (if (isCs) "Multimateriál" else "Multimaterial"),
                                DesktopSlicerCategory.GCODE to "G-code"
                            )
                            categories.forEach { (cat, label) ->
                                FilterChip(
                                    selected = workspace.activeCategory == cat,
                                    onClick = { workspace.activeCategory = cat },
                                    label = { Text(label) }
                                )
                            }
                        }

                        DesktopSlicerCategoryEditor(
                            category = workspace.activeCategory,
                            settings = workspace.jobSettings,
                            activeSlotsCount = workspace.slots.count { it.enabled },
                            isCs = isCs,
                            onChange = { workspace.jobSettings = it }
                        )
                    }
                }
            }

            // Right column: Large Interactive Viewport (3D Model <-> Embedded 2D/3D G-code) + Slice & Results
            Column(
                modifier = Modifier.weight(1.05f).fillMaxHeight().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = workspace.viewportMode == 0,
                                    onClick = { workspace.viewportMode = 0 },
                                    label = { Text(if (isCs) "3D Podložka" else "3D Build Plate") }
                                )
                                FilterChip(
                                    selected = workspace.viewportMode == 1,
                                    enabled = workspace.sliceResult?.gcodeFile?.exists() == true,
                                    onClick = { workspace.viewportMode = 1 },
                                    label = { Text(if (isCs) "Náhled dráhy (2D/3D)" else "Toolpath Preview (2D/3D)") }
                                )
                            }
                        }

                        val gFile = workspace.sliceResult?.gcodeFile
                        if (workspace.viewportMode == 1 && gFile != null && gFile.exists()) {
                            DesktopGcodeToolpathViewport(
                                filename = workspace.outputName.ifBlank { gFile.name },
                                moonraker = moonraker,
                                state = state,
                                localGcodeFile = gFile,
                                initial3D = true,
                                customToolColors = slotColors,
                                canvasHeight = 430.dp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            DesktopBedModel3DCanvas(
                                mesh = workspace.modelMesh,
                                snapshot = workspace.snapshot,
                                scale = workspace.scale,
                                rotationZDeg = workspace.rotationZDeg,
                                mirrorX = workspace.mirrorX,
                                offsetX = workspace.offsetX,
                                offsetY = workspace.offsetY,
                                copies = workspace.copies,
                                wipeTowerActive = workspace.multiExtruderActive && workspace.jobSettings.wipeTowerEnabled,
                                wipeTowerWidth = workspace.jobSettings.wipeTowerWidth,
                                modelColor = slotColors.getOrElse(workspace.primarySlotIdx) { Color(0xFF38BDF8) },
                                isCs = isCs,
                                fileName = workspace.modelFile.name,
                                canvasHeight = 430.dp
                            )
                        }

                        Button(
                            onClick = {
                                val bin = OrcaCliSlicer.detectOrcaSlicerBinary(cliPath)
                                if (bin == null) {
                                    workspace.sliceError = if (isCs) "OrcaSlicer CLI binárka nebyla nalezena." else "OrcaSlicer CLI binary not found."
                                    return@Button
                                }
                                val finalSettings = workspace.jobSettings.copy(primarySlotIndex = workspace.primarySlotIdx)
                                workspace.presetStore.saveLastForPrinter(key, finalSettings)
                                workspace.isSlicing = true
                                workspace.sliceError = null
                                workspace.uploadStatus = null
                                val jobDir = File(workspace.workDir, "job_${System.currentTimeMillis()}").apply { mkdirs() }
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        OrcaCliSlicer.sliceModel(
                                            binary = bin,
                                            request = OrcaCliSliceRequest(
                                                modelFile = workspace.modelFile,
                                                outputDir = jobDir,
                                                snapshot = workspace.snapshot,
                                                slots = workspace.slots,
                                                settings = finalSettings,
                                                multiExtruderActive = workspace.multiExtruderActive,
                                                scale = workspace.scale,
                                                rotationZDeg = workspace.rotationZDeg,
                                                mirrorX = workspace.mirrorX,
                                                offsetX = workspace.offsetX,
                                                offsetY = workspace.offsetY,
                                                copies = workspace.copies,
                                                centerOnBed = workspace.centerOnBed,
                                                resolvedMachine = workspace.resolvedMachine,
                                                resolvedProcess = workspace.resolvedProcess,
                                                resolvedFilaments = workspace.resolvedFilaments.toMap()
                                            )
                                        )
                                    }
                                    workspace.isSlicing = false
                                    if (res.success && res.gcodeFile != null) {
                                        workspace.sliceResult = res
                                        workspace.viewportMode = 1
                                    } else {
                                        workspace.sliceError = res.error ?: "OrcaSlicer CLI failed"
                                    }
                                }
                            },
                            enabled = cliStatus.available && !workspace.isSlicing,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (workspace.isSlicing) {
                                    if (isCs) "Slicuji v OrcaSlicer CLI..." else "Slicing with OrcaSlicer CLI..."
                                } else {
                                    if (isCs) "Slicovat (Orca CLI)" else "Slice (Orca CLI)"
                                }
                            )
                        }

                        if (workspace.isSlicing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        workspace.sliceError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                // Slice Result Card
                workspace.sliceResult?.let { res ->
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
                                        Text(if (isCs) "3D Okno" else "3D Window")
                                    }
                                    OutlinedButton(onClick = { previewRequest = gcodeFile to false }) {
                                        Text(if (isCs) "2D Okno" else "2D Window")
                                    }
                                    OutlinedButton(onClick = { showGcodeHeaderDialog = true }) {
                                        Text(if (isCs) "Hlavička" else "Header")
                                    }
                                    OutlinedButton(onClick = {
                                        val fd = FileDialog(null as Frame?, s.save, FileDialog.SAVE)
                                        fd.file = workspace.outputName.ifBlank { gcodeFile.name }
                                        fd.isVisible = true
                                        if (fd.directory != null && fd.file != null) {
                                            runCatching {
                                                gcodeFile.copyTo(File(fd.directory, fd.file), overwrite = true)
                                                workspace.uploadStatus = "${s.saved}: ${fd.file}"
                                            }.onFailure { workspace.uploadStatus = "${s.errorPrefix}: ${it.message}" }
                                        }
                                    }) {
                                        Text(s.save)
                                    }
                                    Button(onClick = {
                                        val bytes = gcodeFile.readBytes()
                                        val targetName = workspace.outputName.trim().ifBlank { gcodeFile.name }
                                        workspace.uploadStatus = "${s.uploading} $targetName..."
                                        moonraker.uploadFileBytes("gcodes", targetName, bytes, startPrint = false) { ok, err ->
                                            workspace.uploadStatus = if (ok) "${s.saved}: $targetName" else "${s.errorPrefix}: $err"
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
                                workspace.uploadStatus?.let {
                                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
            filename = workspace.outputName.ifBlank { file.name },
            moonraker = moonraker,
            state = state,
            localGcodeFile = file,
            initial3D = init3D,
            customToolColors = slotColors,
            onDismiss = { previewRequest = null }
        )
    }

    if (showGcodeHeaderDialog) {
        val gFile = workspace.sliceResult?.gcodeFile
        val headText = remember(gFile) {
            if (gFile != null && gFile.exists()) {
                gFile.bufferedReader(Charsets.UTF_8).useLines { it.take(100).joinToString("\n") }
            } else ""
        }
        AlertDialog(
            onDismissRequest = { showGcodeHeaderDialog = false },
            title = { Text(workspace.outputName.ifBlank { "G-code" }) },
            text = {
                Box(
                    modifier = Modifier.widthIn(min = 500.dp, max = 760.dp).heightIn(max = 420.dp)
                        .background(Color(0xFF0A0F18), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        headText + "\n\n--- CLI Log ---\n" + (workspace.sliceResult?.logs.orEmpty()),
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
        val gFile = workspace.sliceResult?.gcodeFile
        val targetName = workspace.outputName.trim().ifBlank { gFile?.name ?: "model.gcode" }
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
                            } else {
                                workspace.uploadStatus = "${s.errorPrefix}: $err"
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
            repo = workspace.repo,
            type = pType,
            isCs = isCs,
            onDismiss = { profileBrowserType = null },
            onProfileResolved = { resolved ->
                when (pType) {
                    OrcaProfileType.MACHINE -> {
                        val (nextSnap, nextSet) = OrcaPrinterSync.applyMachineProfile(workspace.snapshot, workspace.jobSettings, resolved)
                        workspace.snapshot = nextSnap
                        workspace.jobSettings = nextSet
                        workspace.resolvedMachine = resolved
                    }
                    OrcaProfileType.PROCESS -> {
                        workspace.jobSettings = OrcaPrinterSync.applyProcessProfile(workspace.jobSettings, resolved)
                        workspace.resolvedProcess = resolved
                    }
                    OrcaProfileType.FILAMENT -> {
                        val idx = profileTargetSlotIdx.coerceIn(0, workspace.slots.lastIndex)
                        val updatedSlot = OrcaPrinterSync.applyFilamentProfile(workspace.slots[idx], resolved)
                        workspace.slots = workspace.slots.mapIndexed { i, x -> if (i == idx) updatedSlot else x }
                        workspace.resolvedFilaments[updatedSlot.slotIndex] = resolved
                    }
                }
                profileBrowserType = null
            }
        )
    }
}

@Composable
private fun DesktopSlicerCategoryEditor(
    category: DesktopSlicerCategory,
    settings: OrcaJobSettings,
    activeSlotsCount: Int,
    isCs: Boolean,
    onChange: (OrcaJobSettings) -> Unit
) {
    when (category) {
        DesktopSlicerCategory.QUALITY -> {
            var layerStr by remember(settings.layerHeight) { mutableStateOf(settings.layerHeight.toString()) }
            var firstStr by remember(settings.firstLayerHeight) { mutableStateOf(settings.firstLayerHeight.toString()) }
            var lineWStr by remember(settings.lineWidth) { mutableStateOf(settings.lineWidth.toString()) }
            var outerWStr by remember(settings.outerWallLineWidth) { mutableStateOf(settings.outerWallLineWidth.toString()) }
            var elephantStr by remember(settings.elephantFootComp) { mutableStateOf(settings.elephantFootComp.toString()) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = layerStr,
                    onValueChange = {
                        layerStr = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> onChange(settings.copy(layerHeight = v.coerceIn(0.06f, 0.4f))) }
                    },
                    label = { Text(if (isCs) "Vrstva (mm)" else "Layer (mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = firstStr,
                    onValueChange = {
                        firstStr = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> onChange(settings.copy(firstLayerHeight = v.coerceIn(0.1f, 0.45f))) }
                    },
                    label = { Text(if (isCs) "1. vrstva (mm)" else "First layer (mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = lineWStr,
                    onValueChange = {
                        lineWStr = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> onChange(settings.copy(lineWidth = v.coerceIn(0.2f, 1.2f))) }
                    },
                    label = { Text(if (isCs) "Šířka čáry (mm)" else "Line width (mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = outerWStr,
                    onValueChange = {
                        outerWStr = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> onChange(settings.copy(outerWallLineWidth = v.coerceIn(0.2f, 1.2f))) }
                    },
                    label = { Text(if (isCs) "Vnější stěna (mm)" else "Outer wall (mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = elephantStr,
                    onValueChange = {
                        elephantStr = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> onChange(settings.copy(elephantFootComp = v.coerceIn(0f, 1f))) }
                    },
                    label = { Text(if (isCs) "Sloní noha (mm)" else "Elephant foot") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("classic" to "Classic", "arachne" to "Arachne").forEach { (wg, lbl) ->
                    FilterChip(
                        selected = settings.wallGenerator == wg,
                        onClick = { onChange(settings.copy(wallGenerator = wg)) },
                        label = { Text(lbl) }
                    )
                }
                VerticalDivider(modifier = Modifier.height(26.dp))
                listOf("aligned", "nearest", "back", "random").forEach { sm ->
                    FilterChip(
                        selected = settings.seamPosition == sm,
                        onClick = { onChange(settings.copy(seamPosition = sm)) },
                        label = { Text("Seam: $sm") }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "no ironing" to (if (isCs) "Bez žehlení" else "No ironing"),
                    "top" to (if (isCs) "Žehlit horní" else "Iron top"),
                    "topmost" to (if (isCs) "Žehlit nejvyšší" else "Iron topmost"),
                    "all" to (if (isCs) "Žehlit vše" else "Iron all")
                ).forEach { (ir, lbl) ->
                    FilterChip(
                        selected = settings.ironingType == ir,
                        onClick = { onChange(settings.copy(ironingType = ir)) },
                        label = { Text(lbl) }
                    )
                }
            }
        }
        DesktopSlicerCategory.STRENGTH -> {
            var wallsStr by remember(settings.perimeters) { mutableStateOf(settings.perimeters.toString()) }
            var topStr by remember(settings.topSolidLayers) { mutableStateOf(settings.topSolidLayers.toString()) }
            var botStr by remember(settings.bottomSolidLayers) { mutableStateOf(settings.bottomSolidLayers.toString()) }
            var infillStr by remember(settings.fillDensity) { mutableStateOf((settings.fillDensity * 100f).toInt().toString()) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = wallsStr,
                    onValueChange = {
                        wallsStr = it.filter { c -> c.isDigit() }
                        wallsStr.toIntOrNull()?.let { v -> onChange(settings.copy(perimeters = v.coerceIn(1, 12))) }
                    },
                    label = { Text(if (isCs) "Stěny" else "Walls") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = topStr,
                    onValueChange = {
                        topStr = it.filter { c -> c.isDigit() }
                        topStr.toIntOrNull()?.let { v -> onChange(settings.copy(topSolidLayers = v.coerceIn(0, 20))) }
                    },
                    label = { Text(if (isCs) "Horní vrstvy" else "Top layers") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = botStr,
                    onValueChange = {
                        botStr = it.filter { c -> c.isDigit() }
                        botStr.toIntOrNull()?.let { v -> onChange(settings.copy(bottomSolidLayers = v.coerceIn(0, 20))) }
                    },
                    label = { Text(if (isCs) "Spodní vrstvy" else "Bottom layers") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = infillStr,
                    onValueChange = {
                        infillStr = it.filter { c -> c.isDigit() }
                        infillStr.toIntOrNull()?.let { v -> onChange(settings.copy(fillDensity = (v.coerceIn(0, 100) / 100f))) }
                    },
                    label = { Text(if (isCs) "Výplň (%)" else "Infill (%)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("gyroid", "grid", "rectilinear", "cubic", "triangles", "honeycomb").forEach { pat ->
                    FilterChip(
                        selected = settings.fillPattern == pat,
                        onClick = { onChange(settings.copy(fillPattern = pat)) },
                        label = { Text(pat) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = settings.wallSequence == "inner wall/outer wall",
                    onClick = { onChange(settings.copy(wallSequence = "inner wall/outer wall")) },
                    label = { Text(if (isCs) "Stěny: Vnitřní → Vnější" else "Inner → Outer") }
                )
                FilterChip(
                    selected = settings.wallSequence == "outer wall/inner wall",
                    onClick = { onChange(settings.copy(wallSequence = "outer wall/inner wall")) },
                    label = { Text(if (isCs) "Stěny: Vnější → Vnitřní" else "Outer → Inner") }
                )
            }
        }
        DesktopSlicerCategory.SPEED -> {
            var speedStr by remember(settings.printSpeed) { mutableStateOf(settings.printSpeed.toInt().toString()) }
            var outerRatioStr by remember(settings.outerWallSpeedRatio) { mutableStateOf((settings.outerWallSpeedRatio * 100f).toInt().toString()) }
            var travelStr by remember(settings.travelSpeed) { mutableStateOf(settings.travelSpeed.toInt().toString()) }
            var firstSpStr by remember(settings.firstLayerSpeed) { mutableStateOf(settings.firstLayerSpeed.toInt().toString()) }
            var retractStr by remember(settings.retractLength) { mutableStateOf(settings.retractLength.toString()) }
            var retractSpStr by remember(settings.retractSpeed) { mutableStateOf(settings.retractSpeed.toInt().toString()) }
            var zHopStr by remember(settings.zHop) { mutableStateOf(settings.zHop.toString()) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = speedStr,
                    onValueChange = {
                        speedStr = it.filter { c -> c.isDigit() }
                        speedStr.toFloatOrNull()?.let { v -> onChange(settings.copy(printSpeed = v.coerceIn(20f, 500f))) }
                    },
                    label = { Text(if (isCs) "Tisk (mm/s)" else "Print (mm/s)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = outerRatioStr,
                    onValueChange = {
                        outerRatioStr = it.filter { c -> c.isDigit() }
                        outerRatioStr.toFloatOrNull()?.let { v -> onChange(settings.copy(outerWallSpeedRatio = (v.coerceIn(20f, 150f) / 100f))) }
                    },
                    label = { Text(if (isCs) "Vnější stěna (%)" else "Outer wall (%)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = travelStr,
                    onValueChange = {
                        travelStr = it.filter { c -> c.isDigit() }
                        travelStr.toFloatOrNull()?.let { v -> onChange(settings.copy(travelSpeed = v.coerceIn(50f, 800f))) }
                    },
                    label = { Text(if (isCs) "Přejezd (mm/s)" else "Travel (mm/s)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = firstSpStr,
                    onValueChange = {
                        firstSpStr = it.filter { c -> c.isDigit() }
                        firstSpStr.toFloatOrNull()?.let { v -> onChange(settings.copy(firstLayerSpeed = v.coerceIn(10f, 150f))) }
                    },
                    label = { Text(if (isCs) "1. vrstva" else "1st layer") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = retractStr,
                    onValueChange = {
                        retractStr = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> onChange(settings.copy(retractLength = v.coerceIn(0f, 10f))) }
                    },
                    label = { Text(if (isCs) "Retrakce (mm)" else "Retract (mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = retractSpStr,
                    onValueChange = {
                        retractSpStr = it.filter { c -> c.isDigit() }
                        retractSpStr.toFloatOrNull()?.let { v -> onChange(settings.copy(retractSpeed = v.coerceIn(10f, 120f))) }
                    },
                    label = { Text(if (isCs) "Rychl. retr. (mm/s)" else "Retract spd") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = zHopStr,
                    onValueChange = {
                        zHopStr = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> onChange(settings.copy(zHop = v.coerceIn(0f, 3f))) }
                    },
                    label = { Text("Z-Hop (mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        DesktopSlicerCategory.SUPPORT -> {
            var supAngleStr by remember(settings.supportAngle) { mutableStateOf(settings.supportAngle.toInt().toString()) }
            var supIntStr by remember(settings.supportInterfaceTopLayers) { mutableStateOf(settings.supportInterfaceTopLayers.toString()) }
            var brimStr by remember(settings.brimWidth) { mutableStateOf(settings.brimWidth.toString()) }
            var skirtStr by remember(settings.skirtLoops) { mutableStateOf(settings.skirtLoops.toString()) }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = !settings.supportEnabled,
                    onClick = { onChange(settings.copy(supportEnabled = false)) },
                    label = { Text(if (isCs) "Bez podpor" else "No supports") }
                )
                FilterChip(
                    selected = settings.supportEnabled && settings.supportType == "normal",
                    onClick = { onChange(settings.copy(supportEnabled = true, supportType = "normal")) },
                    label = { Text("Normal") }
                )
                FilterChip(
                    selected = settings.supportEnabled && settings.supportType == "tree",
                    onClick = { onChange(settings.copy(supportEnabled = true, supportType = "tree")) },
                    label = { Text("Tree") }
                )
                FilterChip(
                    selected = settings.supportOnBuildPlateOnly,
                    onClick = { onChange(settings.copy(supportOnBuildPlateOnly = !settings.supportOnBuildPlateOnly)) },
                    label = { Text(if (isCs) "Jen z podložky" else "Build plate only") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = supAngleStr,
                    onValueChange = {
                        supAngleStr = it.filter { c -> c.isDigit() }
                        supAngleStr.toFloatOrNull()?.let { v -> onChange(settings.copy(supportAngle = v.coerceIn(10f, 80f))) }
                    },
                    label = { Text(if (isCs) "Úhel (°)" else "Angle (°)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = supIntStr,
                    onValueChange = {
                        supIntStr = it.filter { c -> c.isDigit() }
                        supIntStr.toIntOrNull()?.let { v -> onChange(settings.copy(supportInterfaceTopLayers = v.coerceIn(0, 8))) }
                    },
                    label = { Text("Interface") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = brimStr,
                    onValueChange = {
                        brimStr = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> onChange(settings.copy(brimWidth = v.coerceIn(0f, 30f))) }
                    },
                    label = { Text("Brim (mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = skirtStr,
                    onValueChange = {
                        skirtStr = it.filter { c -> c.isDigit() }
                        skirtStr.toIntOrNull()?.let { v -> onChange(settings.copy(skirtLoops = v.coerceIn(0, 10))) }
                    },
                    label = { Text("Skirt") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("auto" to "Brim: Auto", "outer_only" to "Outer", "inner_only" to "Inner", "no_brim" to "None").forEach { (bt, lbl) ->
                    FilterChip(
                        selected = settings.brimType == bt,
                        onClick = { onChange(settings.copy(brimType = bt)) },
                        label = { Text(lbl) }
                    )
                }
            }
        }
        DesktopSlicerCategory.MULTI -> {
            var wipeWStr by remember(settings.wipeTowerWidth) { mutableStateOf(settings.wipeTowerWidth.toInt().toString()) }
            var flushStr by remember(settings.flushMultiplier) { mutableStateOf(settings.flushMultiplier.toString()) }

            FilterChip(
                selected = settings.wipeTowerEnabled,
                onClick = { onChange(settings.copy(wipeTowerEnabled = !settings.wipeTowerEnabled)) },
                label = {
                    Text(
                        if (isCs) "Čisticí věž ($activeSlotsCount aktivních slotů)"
                        else "Prime Tower ($activeSlotsCount active slots)"
                    )
                }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = wipeWStr,
                    onValueChange = {
                        wipeWStr = it.filter { c -> c.isDigit() }
                        wipeWStr.toFloatOrNull()?.let { v -> onChange(settings.copy(wipeTowerWidth = v.coerceIn(25f, 80f))) }
                    },
                    label = { Text(if (isCs) "Šířka věže (mm)" else "Tower width (mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = flushStr,
                    onValueChange = {
                        flushStr = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> onChange(settings.copy(flushMultiplier = v.coerceIn(0.2f, 3f))) }
                    },
                    label = { Text("Flush multiplier") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        DesktopSlicerCategory.GCODE -> {
            FilterChip(
                selected = settings.labelObjects,
                onClick = { onChange(settings.copy(labelObjects = !settings.labelObjects)) },
                label = { Text("Exclude Object (label_objects)") }
            )
            OutlinedTextField(
                value = settings.startGcodeTemplate,
                onValueChange = { onChange(settings.copy(startGcodeTemplate = it)) },
                label = { Text("Start G-code (optional override)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = settings.endGcodeTemplate,
                onValueChange = { onChange(settings.copy(endGcodeTemplate = it)) },
                label = { Text("End G-code (optional override)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = settings.changeFilamentGcode,
                onValueChange = { onChange(settings.copy(changeFilamentGcode = it)) },
                label = { Text("Change Filament G-code (optional)") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        }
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
    mirrorX: Boolean = false,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    copies: Int = 1,
    wipeTowerActive: Boolean,
    wipeTowerWidth: Float,
    modelColor: Color,
    isCs: Boolean,
    fileName: String,
    canvasHeight: Dp = 270.dp
) {
    var yaw by remember { mutableFloatStateOf(-0.65f) }
    var pitch by remember { mutableFloatStateOf(0.65f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var wireframe by remember { mutableStateOf(false) }

    val rad = (rotationZDeg * PI / 180.0).toFloat()
    val cr = cos(rad)
    val sr = sin(rad)
    val mir = if (mirrorX) -1f else 1f
    val safeCopies = copies.coerceIn(1, 25)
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

    val layout = remember(mesh, scale, rotationZDeg, mirrorX, offsetX, offsetY, safeCopies, midX, midY) {
        if (mesh == null) {
            null
        } else {
            var sMinX = Float.POSITIVE_INFINITY
            var sMaxX = Float.NEGATIVE_INFINITY
            var sMinY = Float.POSITIVE_INFINITY
            var sMaxY = Float.NEGATIVE_INFINITY
            var sMaxZ = 0f
            val pos = mesh.positions
            val rotPos = FloatArray(pos.size)
            var i = 0
            while (i + 2 < pos.size) {
                val lx = pos[i] * scale * mir
                val ly = pos[i + 1] * scale
                val lz = pos[i + 2] * scale
                val rx = lx * cr - ly * sr
                val ry = lx * sr + ly * cr
                rotPos[i] = rx
                rotPos[i + 1] = ry
                rotPos[i + 2] = lz
                if (rx < sMinX) sMinX = rx; if (rx > sMaxX) sMaxX = rx
                if (ry < sMinY) sMinY = ry; if (ry > sMaxY) sMaxY = ry
                if (lz > sMaxZ) sMaxZ = lz
                i += 3
            }
            val itemW = (sMaxX - sMinX).coerceAtLeast(2f)
            val itemD = (sMaxY - sMinY).coerceAtLeast(2f)
            val spacing = 8f
            val cols = ceil(sqrt(safeCopies.toDouble())).toInt().coerceAtLeast(1)
            val rows = ((safeCopies + cols - 1) / cols).coerceAtLeast(1)
            val gridW = cols * itemW + (cols - 1) * spacing
            val gridD = rows * itemD + (rows - 1) * spacing
            val centers = (0 until safeCopies).map { c ->
                val col = c % cols
                val row = c / cols
                val cx = (midX + offsetX) - gridW * 0.5f + col * (itemW + spacing) + itemW * 0.5f
                val cy = (midY + offsetY) - gridD * 0.5f + row * (itemD + spacing) + itemD * 0.5f
                cx to cy
            }
            Triple(rotPos, centers, floatArrayOf(sMinX, sMaxX, sMinY, sMaxY, sMaxZ, itemW, itemD))
        }
    }

    LaunchedEffect(layout, bMinX, bMaxX, bMinY, bMaxY, bH, fileName, mesh) {
        if (mesh == null || layout == null) {
            outOfBounds = false
            dimsLabel = fileName
            return@LaunchedEffect
        }
        val (_, centers, metrics) = layout
        val sMinX = metrics[0]; val sMaxX = metrics[1]
        val sMinY = metrics[2]; val sMaxY = metrics[3]
        val sMaxZ = metrics[4]; val itemW = metrics[5]; val itemD = metrics[6]
        val mnX = centers.minOf { it.first + sMinX }
        val mxX = centers.maxOf { it.first + sMaxX }
        val mnY = centers.minOf { it.second + sMinY }
        val mxY = centers.maxOf { it.second + sMaxY }
        outOfBounds = mnX < bMinX || mxX > bMaxX || mnY < bMinY || mxY > bMaxY || sMaxZ > bH
        dimsLabel = String.format(
            Locale.US,
            "%.1f × %.1f × %.1f mm • %d× (%d tris)",
            itemW, itemD, sMaxZ, safeCopies, mesh.triangleCount
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(canvasHeight)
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

                if (mesh != null && layout != null) {
                    val (rotPos, centers, _) = layout
                    val norms = mesh.normals
                    val triSkip = if (safeCopies > 4 && mesh.triangleCount > 2500) {
                        max(1, (mesh.triangleCount * safeCopies) / 10_000)
                    } else 1
                    val tris = ArrayList<ProjectedTri>((mesh.triangleCount / triSkip) * safeCopies + 16)
                    for ((cxM, cyM) in centers) {
                        var t = 0
                        while (t < mesh.triangleCount) {
                            val b = t * 9
                            val nb = t * 3
                            val nx = (norms[nb] * mir) * cr - norms[nb + 1] * sr
                            val ny = (norms[nb] * mir) * sr + norms[nb + 1] * cr
                            val nz = norms[nb + 2]

                            val v0 = proj(cxM + rotPos[b], cyM + rotPos[b + 1], rotPos[b + 2])
                            val v1 = proj(cxM + rotPos[b + 3], cyM + rotPos[b + 4], rotPos[b + 5])
                            val v2 = proj(cxM + rotPos[b + 6], cyM + rotPos[b + 7], rotPos[b + 8])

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
                            t += triSkip
                        }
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
