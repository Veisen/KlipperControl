package cz.klipper.klippercontrol

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.u1.slicer.data.SliceResult
import com.u1.slicer.viewer.NativePreviewMesh
import cz.klipper.klippercontrol.slicer.KlipperSlicerEngine
import cz.klipper.klippercontrol.slicer.PreparedMeshGeometry
import cz.klipper.klippercontrol.slicer.SlicerFeedMode
import cz.klipper.klippercontrol.slicer.SlicerFilamentSlot
import cz.klipper.klippercontrol.slicer.SlicerHardwareSnapshot
import cz.klipper.klippercontrol.slicer.SlicerJobSettings
import cz.klipper.klippercontrol.slicer.SlicerLoadedModel
import cz.klipper.klippercontrol.slicer.SlicerPreviewMeshMath
import cz.klipper.klippercontrol.slicer.SlicerPrinterSync
import cz.klipper.klippercontrol.slicer.SlicerTestGeometry
import cz.klipper.klippercontrol.slicer.SyncedAceSlot
import cz.klipper.klippercontrol.slicer.SyncedAceUnit
import cz.klipper.klippercontrol.slicer.SyncedToolhead
import cz.klipper.klippercontrol.slicer.profiles.OrcaGitHubProfileRepository
import cz.klipper.klippercontrol.slicer.profiles.OrcaProfileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.min

fun PrinterState.toSlicerHardwareSnapshot(): SlicerHardwareSnapshot {
    val syncedHeads = toolheads.map { th ->
        SyncedToolhead(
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

    val syncedAce = aceUnitStates.map { unit ->
        SyncedAceUnit(
            index = unit.index,
            label = unit.label,
            connected = unit.connected,
            slots = unit.slots.map { slot ->
                SyncedAceSlot(
                    unitIndex = unit.index,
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

    val totalAceSlots = syncedAce.sumOf { it.slots.size }
    return SlicerHardwareSnapshot(
        printerName = "Klipper",
        bedMinX = bedMinX,
        bedMinY = bedMinY,
        bedMaxX = bedMaxX,
        bedMaxY = bedMaxY,
        maxPrintHeight = maxOf(250f, bedMaxX - bedMinX, bedMaxY - bedMinY),
        nozzleDiameter = 0.4f,
        toolheads = syncedHeads,
        aceUnits = syncedAce,
        hasMultiAce = multiAce.detected || aceUnitStates.size > 1 || aceUnits.size > 1 || totalAceSlots > 1,
        currentAceSlot = multiAce.currentIndex,
        hasChangeToolMacro = multiAce.hasChangeToolMacro || macros.any { it.equals("ACE_CHANGE_TOOL", ignoreCase = true) },
        hasParkMacro = multiAce.hasParkMacro,
        hasFeedMacro = multiAce.hasFeedMacro,
        hasPrintStartMacro = macros.any { it.equals("PRINT_START", ignoreCase = true) },
        hasPrintEndMacro = macros.any { it.equals("PRINT_END", ignoreCase = true) }
    )
}

private data class SlicerUiStrings(
    val title: String,
    val syncCardTitle: String,
    val syncBtn: String,
    val syncedNotice: String,
    val bedLabel: String,
    val bedLimitNotice: String,
    val multiFilamentToggle: String,
    val aceMacroToggle: String,
    val primaryLabel: String,
    val setPrimary: String,
    val loadedLabel: String,
    val emptyLabel: String,
    val nozzleTempLabel: String,
    val bedTempLabel: String,
    val paLabel: String,
    val modelCardTitle: String,
    val pickModelBtn: String,
    val testCubeBtn: String,
    val centerBtn: String,
    val autoOrientBtn: String,
    val scaleLabel: String,
    val rotateZBtn: String,
    val objectSlotsTitle: String,
    val trianglesLabel: String,
    val manifoldOk: String,
    val manifoldWarn: String,
    val printCardTitle: String,
    val layerHeightLabel: String,
    val infillLabel: String,
    val wallsLabel: String,
    val speedLabel: String,
    val supportsLabel: String,
    val supportNone: String,
    val supportNormal: String,
    val supportTree: String,
    val brimLabel: String,
    val wipeTowerLabel: String,
    val sliceCardTitle: String,
    val sliceBtn: String,
    val cancelSliceBtn: String,
    val outputNameLabel: String,
    val preview3dTitle: String,
    val preview3dGcodeBtn: String,
    val preview2dBtn: String,
    val previewTextBtn: String,
    val uploadBtn: String,
    val uploadAndPrintBtn: String,
    val layersWord: String,
    val timeWord: String,
    val filamentWord: String,
    val modeSingle: String,
    val modeMultiHead: String,
    val modeMultiAce: String,
    val modeHybrid: String,
    val engineUnavailableTitle: String,
    val gcodePreviewTitle: String,
    val profilesCardTitle: String,
    val browseProfilesBtn: String,
    val processProfileLabel: String,
    val machineProfileLabel: String,
    val filamentProfileBtn: String,
    val appliedProfilePrefix: String
)

@Composable
private fun rememberSlicerUiStrings(): SlicerUiStrings {
    val isCzech = LocalStrings.current.tabPrinter == "Tiskárna"
    return remember(isCzech) {
        if (isCzech) {
            SlicerUiStrings(
                title = "Orca Slicer (v telefonu)",
                syncCardTitle = "Synchronizace s tiskárnou (Hlavy & Multi-ACE)",
                syncBtn = "Synchronizovat",
                syncedNotice = "Profil synchronizován z aktuálního stavu tiskárny",
                bedLabel = "Podložka",
                bedLimitNotice = "Pozn.: Nativní ARM64 jádro z u1-slicer má v této vlně interní limit podložky 270×270 mm.",
                multiFilamentToggle = "Multi-filament / Multi-hlava",
                aceMacroToggle = "Použít makro ACE_CHANGE_TOOL",
                primaryLabel = "Primární",
                setPrimary = "Zvolit jako hlavní",
                loadedLabel = "Načteno",
                emptyLabel = "Prázdný",
                nozzleTempLabel = "Tryska °C",
                bedTempLabel = "Podl. °C",
                paLabel = "PA",
                modelCardTitle = "3D Model (STL / 3MF / OBJ / STEP)",
                pickModelBtn = "Vybrat soubor",
                testCubeBtn = "Testovací kostka 20 mm",
                centerBtn = "Vycentrovat",
                autoOrientBtn = "Auto-orientace",
                scaleLabel = "Měřítko",
                rotateZBtn = "Otočit Z +45°",
                objectSlotsTitle = "Přiřazení hlav / slotů k objektům",
                trianglesLabel = "trojúhelníků",
                manifoldOk = "Uzavřený mesh OK",
                manifoldWarn = "Neuzavřený mesh",
                printCardTitle = "Nastavení tisku",
                layerHeightLabel = "Výška vrstvy",
                infillLabel = "Výplň",
                wallsLabel = "Stěny",
                speedLabel = "Rychlost",
                supportsLabel = "Podpory",
                supportNone = "Žádné",
                supportNormal = "Normální",
                supportTree = "Stromové",
                brimLabel = "Brim 5 mm",
                wipeTowerLabel = "Čisticí věž",
                sliceCardTitle = "Slicování & Odeslání do tiskárny",
                sliceBtn = "Slicovat v telefonu",
                cancelSliceBtn = "Zrušit",
                outputNameLabel = "Název G-codu v tiskárně",
                preview3dTitle = "3D Náhled na podložce",
                preview3dGcodeBtn = "3D Náhled",
                preview2dBtn = "2D Náhled",
                previewTextBtn = "Hlavička G-codu",
                uploadBtn = "Nahrát do tiskárny",
                uploadAndPrintBtn = "Nahrát a Tisknout",
                layersWord = "vrstev",
                timeWord = "Odhad času",
                filamentWord = "Filament",
                modeSingle = "Jedna hlava",
                modeMultiHead = "Více hlav",
                modeMultiAce = "Multi-ACE",
                modeHybrid = "Hybridní (ACE + Hlavy)",
                engineUnavailableTitle = "Nativní Orca engine není načten",
                gcodePreviewTitle = "Ukázka vygenerovaného G-codu",
                profilesCardTitle = "Profily (Orca GitHub)",
                browseProfilesBtn = "Procházet GitHub",
                processProfileLabel = "Proces",
                machineProfileLabel = "Tiskárna",
                filamentProfileBtn = "Filamenty",
                appliedProfilePrefix = "Použit profil"
            )
        } else {
            SlicerUiStrings(
                title = "Orca Slicer (On-Device)",
                syncCardTitle = "Printer Sync (Toolheads & Multi-ACE)",
                syncBtn = "Sync from Printer",
                syncedNotice = "Synced from live printer state",
                bedLabel = "Bed",
                bedLimitNotice = "Note: The prebuilt ARM64 core caps native bed bounds at 270×270 mm in Wave 1.",
                multiFilamentToggle = "Multi-filament / Multi-toolhead",
                aceMacroToggle = "Use ACE_CHANGE_TOOL macro",
                primaryLabel = "Primary",
                setPrimary = "Set primary",
                loadedLabel = "Loaded",
                emptyLabel = "Empty",
                nozzleTempLabel = "Nozzle °C",
                bedTempLabel = "Bed °C",
                paLabel = "PA",
                modelCardTitle = "3D Model (STL / 3MF / OBJ / STEP)",
                pickModelBtn = "Choose File",
                testCubeBtn = "20 mm Test Cube",
                centerBtn = "Center",
                autoOrientBtn = "Auto-Orient",
                scaleLabel = "Scale",
                rotateZBtn = "Rotate Z +45°",
                objectSlotsTitle = "Per-object Toolhead / ACE Slot",
                trianglesLabel = "triangles",
                manifoldOk = "Manifold OK",
                manifoldWarn = "Non-manifold",
                printCardTitle = "Print Settings",
                layerHeightLabel = "Layer height",
                infillLabel = "Infill",
                wallsLabel = "Walls",
                speedLabel = "Speed",
                supportsLabel = "Supports",
                supportNone = "None",
                supportNormal = "Normal",
                supportTree = "Tree",
                brimLabel = "5 mm Brim",
                wipeTowerLabel = "Wipe Tower",
                sliceCardTitle = "Slice & Send to Klipper",
                sliceBtn = "Slice on Phone",
                cancelSliceBtn = "Cancel",
                outputNameLabel = "Target G-code filename",
                preview3dTitle = "3D Build Plate Preview",
                preview3dGcodeBtn = "3D Preview",
                preview2dBtn = "2D Preview",
                previewTextBtn = "G-code Snippet",
                uploadBtn = "Upload to Printer",
                uploadAndPrintBtn = "Upload & Print",
                layersWord = "layers",
                timeWord = "Est. time",
                filamentWord = "Filament",
                modeSingle = "Single Extruder",
                modeMultiHead = "Multi-Toolhead",
                modeMultiAce = "Multi-ACE",
                modeHybrid = "Hybrid (ACE + Heads)",
                engineUnavailableTitle = "Native Orca engine unavailable",
                gcodePreviewTitle = "Generated G-code Snippet",
                profilesCardTitle = "Profiles (Orca GitHub)",
                browseProfilesBtn = "Browse GitHub",
                processProfileLabel = "Process",
                machineProfileLabel = "Machine",
                filamentProfileBtn = "Filaments",
                appliedProfilePrefix = "Applied profile"
            )
        }
    }
}

@Composable
fun SlicerDialog(
    moonraker: MoonrakerClient,
    initialModelFile: File? = null,
    onDismiss: () -> Unit,
    onPrintStarted: () -> Unit
) {
    val s = LocalStrings.current
    val ui = rememberSlicerUiStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val printerState by moonraker.state.collectAsState()
    val workDir = remember { File(context.filesDir, "slicer_work") }
    val profileRepo = remember {
        OrcaGitHubProfileRepository(cacheDir = File(context.filesDir, "orca_profiles"))
    }

    var snapshot by remember { mutableStateOf(printerState.toSlicerHardwareSnapshot()) }
    var slots by remember { mutableStateOf(SlicerPrinterSync.resolveSlots(snapshot)) }
    var multiExtruderActive by remember {
        mutableStateOf(slots.size > 1 && slots.count { it.loaded } > 1)
    }
    var jobSettings by remember {
        mutableStateOf(
            SlicerJobSettings(
                useAceChangeToolMacro = snapshot.feedMode == SlicerFeedMode.MULTI_ACE && snapshot.hasChangeToolMacro
            )
        )
    }

    var loadedModel by remember { mutableStateOf<SlicerLoadedModel?>(null) }
    var rawPreviewMesh by remember { mutableStateOf<NativePreviewMesh?>(null) }
    var previewMeshGeometry by remember { mutableStateOf<PreparedMeshGeometry?>(null) }
    var isLoadingMesh by remember { mutableStateOf(false) }
    var showFullscreen3DBed by remember { mutableStateOf(false) }

    var modelDisplayName by remember { mutableStateOf("") }
    var outputFileName by remember { mutableStateOf("model.gcode") }
    var currentScale by remember { mutableFloatStateOf(1f) }
    var currentRotZ by remember { mutableFloatStateOf(0f) }

    var isBusyModel by remember { mutableStateOf(false) }
    var isSlicing by remember { mutableStateOf(false) }
    var isUploading by remember { mutableStateOf(false) }
    var progressPct by remember { mutableIntStateOf(0) }
    var progressStage by remember { mutableStateOf("") }
    var sliceResult by remember { mutableStateOf<SliceResult?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    var gcodePreviewDialogState by remember { mutableStateOf<Pair<File, Boolean>?>(null) }
    var gcodeSnippetText by remember { mutableStateOf<String?>(null) }
    var profileBrowserCategory by remember { mutableStateOf<OrcaProfileType?>(null) }

    suspend fun rebuildMeshColors(mesh: NativePreviewMesh?) {
        if (mesh == null) {
            previewMeshGeometry = null
            return
        }
        val colors = slots.map { SlicerPreviewMeshMath.argbLongToRgbFloat(it.colorHex) }
        val geom = withContext(Dispatchers.Default) {
            SlicerPreviewMeshMath.buildColoredVertexBuffer(mesh, colors)
        }
        previewMeshGeometry = geom
    }

    suspend fun refreshPreviewMesh() {
        isLoadingMesh = true
        val mesh = KlipperSlicerEngine.getPreviewMesh()
        rawPreviewMesh = mesh
        rebuildMeshColors(mesh)
        isLoadingMesh = false
    }

    LaunchedEffect(slots, rawPreviewMesh) {
        if (rawPreviewMesh != null) {
            rebuildMeshColors(rawPreviewMesh)
        }
    }

    fun syncFromPrinter(showToast: Boolean) {
        val fresh = printerState.toSlicerHardwareSnapshot()
        val resolved = SlicerPrinterSync.resolveSlots(fresh)
        snapshot = fresh
        slots = resolved
        val defaultPrimary = (fresh.currentAceSlot ?: 0).coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
        multiExtruderActive = resolved.size > 1 && (resolved.count { it.loaded } > 1 || fresh.toolheads.size > 1)
        jobSettings = jobSettings.copy(
            primarySlotIndex = defaultPrimary,
            useAceChangeToolMacro = fresh.feedMode == SlicerFeedMode.MULTI_ACE && fresh.hasChangeToolMacro
        )
        if (showToast) {
            statusText = ui.syncedNotice
        }
    }

    fun loadFileIntoEngine(file: File, label: String) {
        scope.launch {
            isBusyModel = true
            errorText = null
            sliceResult = null
            rawPreviewMesh = null
            previewMeshGeometry = null
            val res = KlipperSlicerEngine.loadModel(file, workDir)
            isBusyModel = false
            res.onSuccess { model ->
                loadedModel = model
                modelDisplayName = label
                currentScale = 1f
                currentRotZ = 0f
                val base = label.substringBeforeLast(".").ifBlank { "model" }
                outputFileName = "${base}.gcode"
                KlipperSlicerEngine.centerOnBed(
                    modelInfo = model.modelInfo,
                    bedMinX = snapshot.bedMinX,
                    bedMinY = snapshot.bedMinY,
                    bedWidth = snapshot.bedWidth,
                    bedDepth = snapshot.bedDepth
                )
                refreshPreviewMesh()
            }.onFailure { err ->
                errorText = err.message ?: s.errorPrefix
            }
        }
    }

    LaunchedEffect(initialModelFile) {
        if (initialModelFile != null && initialModelFile.exists()) {
            loadFileIntoEngine(initialModelFile, initialModelFile.name)
        }
    }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val pickedName = getFileNameFromUri(context, uri) ?: "model.stl"
        scope.launch {
            isBusyModel = true
            errorText = null
            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    workDir.mkdirs()
                    val ext = pickedName.substringAfterLast(".", "stl").lowercase(Locale.US)
                    val dst = File(workDir, "picked_source.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dst.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Nelze otevřít soubor $pickedName")
                    dst
                }
            }
            isBusyModel = false
            copied.onSuccess { file ->
                loadFileIntoEngine(file, pickedName)
            }.onFailure { err ->
                errorText = err.message ?: s.errorPrefix
            }
        }
    }

    fun startSlice() {
        if (loadedModel == null || isSlicing) return
        scope.launch {
            isSlicing = true
            errorText = null
            statusText = null
            sliceResult = null
            progressPct = 0
            progressStage = "Inicializace..."
            val cfg = SlicerPrinterSync.buildSliceConfig(
                snapshot = snapshot,
                slots = slots,
                settings = jobSettings,
                multiExtruderActive = multiExtruderActive
            )
            val res = KlipperSlicerEngine.slice(
                config = cfg,
                feedMode = snapshot.feedMode,
                slots = slots,
                useAceChangeToolMacro = jobSettings.useAceChangeToolMacro
            ) { pct, stage ->
                scope.launch {
                    progressPct = pct.coerceIn(0, 100)
                    progressStage = stage
                }
            }
            isSlicing = false
            res.onSuccess { sr ->
                sliceResult = sr
                if (!sr.success && !sr.cancelled) {
                    errorText = sr.errorMessage.ifBlank { s.errorPrefix }
                } else if (sr.cancelled) {
                    statusText = s.cancel
                }
            }.onFailure { err ->
                errorText = err.message ?: s.errorPrefix
            }
        }
    }

    fun uploadSliced(startPrint: Boolean) {
        val gcodePath = sliceResult?.gcodePath?.takeIf { it.isNotBlank() } ?: return
        val gFile = File(gcodePath)
        if (!gFile.exists()) {
            errorText = "G-code nenalezen: $gcodePath"
            return
        }
        val cleanName = outputFileName.trim().ifBlank { "sliced.gcode" }.let {
            if (it.endsWith(".gcode", ignoreCase = true) || it.endsWith(".gco", ignoreCase = true)) it else "$it.gcode"
        }
        scope.launch {
            isUploading = true
            errorText = null
            val bytes = withContext(Dispatchers.IO) { runCatching { gFile.readBytes() } }
            bytes.onFailure { err ->
                isUploading = false
                errorText = err.message ?: s.errorPrefix
            }.onSuccess { data ->
                moonraker.uploadFileBytes(
                    root = "gcodes",
                    path = cleanName,
                    bytes = data,
                    startPrint = startPrint
                ) { ok, err ->
                    isUploading = false
                    if (ok) {
                        Toast.makeText(context, "${s.saved}: $cleanName", Toast.LENGTH_SHORT).show()
                        if (startPrint) onPrintStarted()
                        else statusText = "${s.saved}: $cleanName"
                    } else {
                        errorText = err ?: s.errorPrefix
                    }
                }
            }
        }
    }

    AppDialog(
        onDismissRequest = { if (!isSlicing && !isUploading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ui.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = KlipperSlicerEngine.getCoreVersion(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { if (!isSlicing && !isUploading) onDismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = s.close)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!KlipperSlicerEngine.isAvailable) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ui.engineUnavailableTitle, fontWeight = FontWeight.Bold)
                                    Text(
                                        KlipperSlicerEngine.loadError ?: "arm64-v8a required",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    errorText?.let { err ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Text(
                                text = err,
                                modifier = Modifier.padding(10.dp),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    statusText?.let { msg ->
                        Text(
                            text = msg,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // 0. Orca GitHub Profiles Card
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ui.profilesCardTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = { profileBrowserCategory = OrcaProfileType.PROCESS }
                                ) {
                                    Icon(Icons.Default.Search, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(ui.browseProfilesBtn, maxLines = 1)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AssistChip(
                                    onClick = { profileBrowserCategory = OrcaProfileType.PROCESS },
                                    label = {
                                        Text(
                                            "${ui.processProfileLabel}: ${jobSettings.processProfileName.ifBlank { "Výchozí" }}",
                                            maxLines = 1
                                        )
                                    }
                                )
                                AssistChip(
                                    onClick = { profileBrowserCategory = OrcaProfileType.FILAMENT },
                                    label = { Text(ui.filamentProfileBtn, maxLines = 1) }
                                )
                                AssistChip(
                                    onClick = { profileBrowserCategory = OrcaProfileType.MACHINE },
                                    label = {
                                        Text(
                                            "${ui.machineProfileLabel}: ${jobSettings.machineProfileName.ifBlank { snapshot.printerName }}",
                                            maxLines = 1
                                        )
                                    }
                                )
                            }

                            val appliedSlotProfiles = slots.filter { it.profileName.isNotBlank() }
                            if (appliedSlotProfiles.isNotEmpty()) {
                                Text(
                                    text = appliedSlotProfiles.joinToString(" • ") { "${it.toolCommand}: ${it.profileName}" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // 1. Printer Sync Card (Toolheads & Multi-ACE)
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ui.syncCardTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                AssistChip(
                                    onClick = { syncFromPrinter(showToast = true) },
                                    label = { Text(ui.syncBtn) },
                                    leadingIcon = { Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp)) }
                                )
                            }

                            val modeText = when (snapshot.feedMode) {
                                SlicerFeedMode.SINGLE_EXTRUDER -> ui.modeSingle
                                SlicerFeedMode.MULTI_TOOLHEAD -> ui.modeMultiHead
                                SlicerFeedMode.MULTI_ACE -> ui.modeMultiAce
                                SlicerFeedMode.HYBRID_MULTI_ACE_AND_TOOLHEADS -> ui.modeHybrid
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AssistChip(onClick = {}, label = { Text(modeText) })
                                AssistChip(
                                    onClick = {},
                                    label = {
                                        Text("${ui.bedLabel}: ${snapshot.bedWidth.toInt()}×${snapshot.bedDepth.toInt()} mm")
                                    }
                                )
                                AssistChip(
                                    onClick = {},
                                    label = { Text("${slots.size} slot") }
                                )
                            }

                            if (snapshot.bedWidth > 270f || snapshot.bedDepth > 270f) {
                                Text(
                                    text = ui.bedLimitNotice,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }

                            if (slots.size > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(ui.multiFilamentToggle, style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = multiExtruderActive,
                                        onCheckedChange = { multiExtruderActive = it }
                                    )
                                }
                            }

                            if (snapshot.feedMode == SlicerFeedMode.MULTI_ACE) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(ui.aceMacroToggle, style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = jobSettings.useAceChangeToolMacro,
                                        onCheckedChange = { jobSettings = jobSettings.copy(useAceChangeToolMacro = it) }
                                    )
                                }
                            }

                            slots.forEachIndexed { idx, slot ->
                                val isPrimary = jobSettings.primarySlotIndex == slot.slotIndex
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = if (isPrimary) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(slot.colorHex or 0xFF000000L))
                                                        .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                                )
                                                Text(
                                                    text = "${slot.sourceLabel} (${slot.toolCommand})",
                                                    fontWeight = FontWeight.SemiBold,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (slot.loaded) ui.loadedLabel else ui.emptyLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (slot.loaded) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                FilterChip(
                                                    selected = isPrimary,
                                                    onClick = {
                                                        jobSettings = jobSettings.copy(primarySlotIndex = slot.slotIndex)
                                                    },
                                                    label = { Text(if (isPrimary) ui.primaryLabel else ui.setPrimary, fontSize = 11.sp) }
                                                )
                                            }
                                        }

                                        // Quick material chips
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf("PLA", "PETG", "ABS", "ASA", "TPU", "PA").forEach { mat ->
                                                FilterChip(
                                                    selected = slot.material.equals(mat, ignoreCase = true),
                                                    onClick = {
                                                        val updated = slots.toMutableList()
                                                        updated[idx] = slot.copy(
                                                            material = mat,
                                                            nozzleTemp = SlicerPrinterSync.defaultNozzleTempForMaterial(mat),
                                                            bedTemp = SlicerPrinterSync.defaultBedTempForMaterial(mat),
                                                            flowRatio = SlicerPrinterSync.defaultFlowForMaterial(mat),
                                                            maxVolumetricSpeed = SlicerPrinterSync.defaultVolumetricSpeedForMaterial(mat)
                                                        )
                                                        slots = updated
                                                    },
                                                    label = { Text(mat, fontSize = 11.sp) }
                                                )
                                            }
                                        }

                                        // Nozzle / Bed / PA overrides
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            var nozzleStr by remember(slot.slotIndex, slot.nozzleTemp) {
                                                mutableStateOf(slot.nozzleTemp.toString())
                                            }
                                            var bedStr by remember(slot.slotIndex, slot.bedTemp) {
                                                mutableStateOf(slot.bedTemp.toString())
                                            }
                                            var paStr by remember(slot.slotIndex, slot.pressureAdvance) {
                                                mutableStateOf(String.format(Locale.US, "%.3f", slot.pressureAdvance))
                                            }
                                            OutlinedTextField(
                                                value = nozzleStr,
                                                onValueChange = { raw ->
                                                    val digits = raw.filter { it.isDigit() }
                                                    nozzleStr = digits
                                                    digits.toIntOrNull()?.let { v ->
                                                        val updated = slots.toMutableList()
                                                        updated[idx] = updated[idx].copy(nozzleTemp = v.coerceIn(150, 350))
                                                        slots = updated
                                                    }
                                                },
                                                label = { Text(ui.nozzleTempLabel, fontSize = 11.sp) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = bedStr,
                                                onValueChange = { raw ->
                                                    val digits = raw.filter { it.isDigit() }
                                                    bedStr = digits
                                                    digits.toIntOrNull()?.let { v ->
                                                        val updated = slots.toMutableList()
                                                        updated[idx] = updated[idx].copy(bedTemp = v.coerceIn(0, 140))
                                                        slots = updated
                                                    }
                                                },
                                                label = { Text(ui.bedTempLabel, fontSize = 11.sp) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = paStr,
                                                onValueChange = { raw ->
                                                    paStr = raw
                                                    raw.replace(',', '.').toFloatOrNull()?.let { v ->
                                                        val updated = slots.toMutableList()
                                                        updated[idx] = updated[idx].copy(pressureAdvance = v.coerceIn(0f, 1.5f))
                                                        slots = updated
                                                    }
                                                },
                                                label = { Text(ui.paLabel, fontSize = 11.sp) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Model Card
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = ui.modelCardTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { modelPicker.launch(arrayOf("*/*")) },
                                    enabled = !isBusyModel && !isSlicing && KlipperSlicerEngine.isAvailable,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(ui.pickModelBtn, maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        scope.launch {
                                            val cubeFile = withContext(Dispatchers.IO) {
                                                SlicerTestGeometry.writeCalibrationCubeStl(workDir, 20f)
                                            }
                                            loadFileIntoEngine(cubeFile, "calibration_cube_20mm.stl")
                                        }
                                    },
                                    enabled = !isBusyModel && !isSlicing && KlipperSlicerEngine.isAvailable,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Build, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(ui.testCubeBtn, maxLines = 1)
                                }
                            }

                            if (isBusyModel) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }

                            val wipeW = jobSettings.wipeTowerWidth.coerceIn(25f, min(80f, snapshot.bedWidth * 0.35f))
                            val wipeX = (snapshot.bedMinX + snapshot.bedWidth - wipeW - 15f).coerceAtLeast(snapshot.bedMinX + 10f)
                            val wipeY = (snapshot.bedMinY + snapshot.bedDepth - 45f).coerceAtLeast(snapshot.bedMinY + 15f)

                            Slicer3DBedModelView(
                                meshGeometry = previewMeshGeometry,
                                bedMinX = snapshot.bedMinX,
                                bedMinY = snapshot.bedMinY,
                                bedWidth = snapshot.bedWidth,
                                bedDepth = snapshot.bedDepth,
                                wipeTowerEnabled = multiExtruderActive && jobSettings.wipeTowerEnabled,
                                wipeTowerX = wipeX,
                                wipeTowerY = wipeY,
                                wipeTowerWidth = wipeW,
                                isLoadingMesh = isLoadingMesh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(250.dp),
                                onExpandFullscreen = { showFullscreen3DBed = true }
                            )

                            loadedModel?.let { model ->
                                HorizontalDivider()
                                Text(
                                    text = modelDisplayName,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "${model.modelInfo.dimensionString} • ${model.modelInfo.triangleCount} ${ui.trianglesLabel} • ${if (model.modelInfo.isManifold) ui.manifoldOk else ui.manifoldWarn}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (model.modelInfo.isManifold) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                )

                                // Transform controls
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AssistChip(
                                        onClick = {
                                            scope.launch {
                                                KlipperSlicerEngine.centerOnBed(
                                                    model.modelInfo,
                                                    snapshot.bedMinX,
                                                    snapshot.bedMinY,
                                                    snapshot.bedWidth,
                                                    snapshot.bedDepth
                                                )
                                                refreshPreviewMesh()
                                                statusText = ui.centerBtn
                                            }
                                        },
                                        label = { Text(ui.centerBtn) }
                                    )
                                    AssistChip(
                                        onClick = {
                                            scope.launch {
                                                KlipperSlicerEngine.autoOrientAll()
                                                KlipperSlicerEngine.getModelInfo()?.let { updatedInfo ->
                                                    loadedModel = model.copy(modelInfo = updatedInfo)
                                                }
                                                refreshPreviewMesh()
                                            }
                                        },
                                        label = { Text(ui.autoOrientBtn) }
                                    )
                                    AssistChip(
                                        onClick = {
                                            scope.launch {
                                                currentRotZ = (currentRotZ + 45f) % 360f
                                                KlipperSlicerEngine.setModelRotation(0f, 0f, currentRotZ)
                                                KlipperSlicerEngine.getModelInfo()?.let { updatedInfo ->
                                                    loadedModel = model.copy(modelInfo = updatedInfo)
                                                }
                                                refreshPreviewMesh()
                                            }
                                        },
                                        label = { Text(ui.rotateZBtn) }
                                    )
                                }

                                // Scale presets
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${ui.scaleLabel}:", style = MaterialTheme.typography.labelSmall)
                                    listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { scale ->
                                        FilterChip(
                                            selected = kotlin.math.abs(currentScale - scale) < 0.01f,
                                            onClick = {
                                                scope.launch {
                                                    if (KlipperSlicerEngine.setModelScale(scale, scale, scale)) {
                                                        currentScale = scale
                                                        KlipperSlicerEngine.getModelInfo()?.let { updatedInfo ->
                                                            loadedModel = model.copy(modelInfo = updatedInfo)
                                                            KlipperSlicerEngine.centerOnBed(
                                                                updatedInfo,
                                                                snapshot.bedMinX,
                                                                snapshot.bedMinY,
                                                                snapshot.bedWidth,
                                                                snapshot.bedDepth
                                                            )
                                                        }
                                                        refreshPreviewMesh()
                                                    }
                                                }
                                            },
                                            label = { Text("${(scale * 100).toInt()}%") }
                                        )
                                    }
                                }

                                // Per-object slot assignment
                                if (slots.size > 1 && model.objects.isNotEmpty()) {
                                    Text(
                                        text = ui.objectSlotsTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    model.objects.forEach { obj ->
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "${obj.name} (${obj.volumeCount} vol.)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                slots.forEach { slot ->
                                                    val oneBased = slot.slotIndex + 1
                                                    FilterChip(
                                                        selected = obj.assignedSlot == oneBased,
                                                        onClick = {
                                                            scope.launch {
                                                                if (KlipperSlicerEngine.setObjectSlot(obj.objectIndex, oneBased)) {
                                                                    val updatedObjs = model.objects.map {
                                                                        if (it.objectIndex == obj.objectIndex) it.copy(assignedSlot = oneBased) else it
                                                                    }
                                                                    loadedModel = model.copy(objects = updatedObjs)
                                                                    multiExtruderActive = true
                                                                    refreshPreviewMesh()
                                                                }
                                                            }
                                                        },
                                                        leadingIcon = {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(10.dp)
                                                                    .clip(CircleShape)
                                                                    .background(Color(slot.colorHex or 0xFF000000L))
                                                            )
                                                        },
                                                        label = { Text("${slot.toolCommand} (${slot.material})", fontSize = 11.sp) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. Print Settings Card
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = ui.printCardTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )

                            // Layer height
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${ui.layerHeightLabel}:", style = MaterialTheme.typography.labelSmall)
                                listOf(0.12f, 0.16f, 0.20f, 0.28f).forEach { lh ->
                                    FilterChip(
                                        selected = kotlin.math.abs(jobSettings.layerHeight - lh) < 0.005f,
                                        onClick = { jobSettings = jobSettings.copy(layerHeight = lh) },
                                        label = { Text(String.format(Locale.US, "%.2f mm", lh)) }
                                    )
                                }
                            }

                            // Infill
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${ui.infillLabel}:", style = MaterialTheme.typography.labelSmall)
                                listOf(0.10f, 0.15f, 0.25f, 0.50f, 1.0f).forEach { inf ->
                                    FilterChip(
                                        selected = kotlin.math.abs(jobSettings.fillDensity - inf) < 0.01f,
                                        onClick = { jobSettings = jobSettings.copy(fillDensity = inf) },
                                        label = { Text("${(inf * 100).toInt()}%") }
                                    )
                                }
                            }

                            // Walls & Speed
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${ui.wallsLabel}:", style = MaterialTheme.typography.labelSmall)
                                listOf(2, 3, 4).forEach { p ->
                                    FilterChip(
                                        selected = jobSettings.perimeters == p,
                                        onClick = { jobSettings = jobSettings.copy(perimeters = p) },
                                        label = { Text("$p") }
                                    )
                                }
                                VerticalDivider(modifier = Modifier.height(20.dp))
                                Text("${ui.speedLabel}:", style = MaterialTheme.typography.labelSmall)
                                listOf(120f, 180f, 250f, 300f).forEach { spd ->
                                    FilterChip(
                                        selected = kotlin.math.abs(jobSettings.printSpeed - spd) < 1f,
                                        onClick = { jobSettings = jobSettings.copy(printSpeed = spd) },
                                        label = { Text("${spd.toInt()}") }
                                    )
                                }
                            }

                            // Supports & Brim / Wipe Tower
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${ui.supportsLabel}:", style = MaterialTheme.typography.labelSmall)
                                FilterChip(
                                    selected = !jobSettings.supportEnabled,
                                    onClick = { jobSettings = jobSettings.copy(supportEnabled = false) },
                                    label = { Text(ui.supportNone) }
                                )
                                FilterChip(
                                    selected = jobSettings.supportEnabled && jobSettings.supportType == "normal",
                                    onClick = { jobSettings = jobSettings.copy(supportEnabled = true, supportType = "normal") },
                                    label = { Text(ui.supportNormal) }
                                )
                                FilterChip(
                                    selected = jobSettings.supportEnabled && jobSettings.supportType == "tree",
                                    onClick = { jobSettings = jobSettings.copy(supportEnabled = true, supportType = "tree") },
                                    label = { Text(ui.supportTree) }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = jobSettings.brimWidth > 0f,
                                    onClick = {
                                        jobSettings = jobSettings.copy(brimWidth = if (jobSettings.brimWidth > 0f) 0f else 5f)
                                    },
                                    label = { Text(ui.brimLabel) }
                                )
                                if (multiExtruderActive) {
                                    FilterChip(
                                        selected = jobSettings.wipeTowerEnabled,
                                        onClick = {
                                            jobSettings = jobSettings.copy(wipeTowerEnabled = !jobSettings.wipeTowerEnabled)
                                        },
                                        label = { Text(ui.wipeTowerLabel) }
                                    )
                                }
                            }
                        }
                    }

                    // 4. Slice & Moonraker Upload Card
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = ui.sliceCardTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isSlicing) {
                                    Button(
                                        onClick = { startSlice() },
                                        enabled = loadedModel != null && KlipperSlicerEngine.isAvailable && !isUploading,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(ui.sliceBtn)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { KlipperSlicerEngine.cancelSlice() },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(ui.cancelSliceBtn)
                                    }
                                }
                            }

                            if (isSlicing) {
                                LinearProgressIndicator(
                                    progress = { progressPct / 100f },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "$progressPct% • $progressStage",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            sliceResult?.takeIf { it.success }?.let { res ->
                                HorizontalDivider()
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = "${res.totalLayers} ${ui.layersWord} • ${ui.timeWord}: ${res.estimatedTimeFormatted}",
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                        Text(
                                            text = "${ui.filamentWord}: ${res.estimatedFilamentFormatted}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = outputFileName,
                                    onValueChange = { outputFileName = it },
                                    label = { Text(ui.outputNameLabel) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            val f = File(res.gcodePath)
                                            if (f.exists()) gcodePreviewDialogState = f to true
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(ui.preview3dGcodeBtn, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val f = File(res.gcodePath)
                                            if (f.exists()) gcodePreviewDialogState = f to false
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(ui.preview2dBtn, maxLines = 1)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            val f = File(res.gcodePath)
                                            val txt = if (f.exists()) f.bufferedReader().useLines { it.take(90).joinToString("\n") }
                                            else KlipperSlicerEngine.getGcodePreview(80)
                                            withContext(Dispatchers.Main) {
                                                gcodeSnippetText = txt
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Info, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(ui.previewTextBtn, maxLines = 1)
                                }

                                if (isUploading) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = { uploadSliced(startPrint = false) },
                                        enabled = !isUploading,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(ui.uploadBtn, maxLines = 1)
                                    }
                                    Button(
                                        onClick = { uploadSliced(startPrint = true) },
                                        enabled = !isUploading,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(ui.uploadAndPrintBtn, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFullscreen3DBed) {
        val wipeW = jobSettings.wipeTowerWidth.coerceIn(25f, min(80f, snapshot.bedWidth * 0.35f))
        val wipeX = (snapshot.bedMinX + snapshot.bedWidth - wipeW - 15f).coerceAtLeast(snapshot.bedMinX + 10f)
        val wipeY = (snapshot.bedMinY + snapshot.bedDepth - 45f).coerceAtLeast(snapshot.bedMinY + 15f)
        AppDialog(
            onDismissRequest = { showFullscreen3DBed = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ui.preview3dTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (modelDisplayName.isNotBlank()) {
                                Text(
                                    text = modelDisplayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = { showFullscreen3DBed = false }) {
                            Icon(Icons.Default.Close, contentDescription = s.close)
                        }
                    }
                    Slicer3DBedModelView(
                        meshGeometry = previewMeshGeometry,
                        bedMinX = snapshot.bedMinX,
                        bedMinY = snapshot.bedMinY,
                        bedWidth = snapshot.bedWidth,
                        bedDepth = snapshot.bedDepth,
                        wipeTowerEnabled = multiExtruderActive && jobSettings.wipeTowerEnabled,
                        wipeTowerX = wipeX,
                        wipeTowerY = wipeY,
                        wipeTowerWidth = wipeW,
                        isLoadingMesh = isLoadingMesh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(8.dp),
                        onExpandFullscreen = null
                    )
                }
            }
        }
    }

    gcodePreviewDialogState?.let { (localFile, init3D) ->
        GcodeToolpathPreviewDialog(
            filename = outputFileName,
            moonraker = moonraker,
            state = printerState,
            onDismiss = { gcodePreviewDialogState = null },
            localGcodeFile = localFile,
            initial3D = init3D,
            customToolColors = slots.map { Color(it.colorHex or 0xFF000000L) }
        )
    }

    gcodeSnippetText?.let { txt ->
        AppAlertDialog(
            onDismissRequest = { gcodeSnippetText = null },
            title = { Text(ui.gcodePreviewTitle) },
            text = {
                Text(
                    text = txt,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { gcodeSnippetText = null }) {
                    Text(s.close)
                }
            }
        )
    }

    profileBrowserCategory?.let { category ->
        OrcaProfileBrowserDialog(
            repository = profileRepo,
            slots = slots,
            initialCategory = category,
            onApplyProcess = { resolved ->
                jobSettings = SlicerPrinterSync.applyProcessProfile(jobSettings, resolved)
                statusText = "${ui.appliedProfilePrefix}: ${resolved.name}"
            },
            onApplyFilament = { slotIdx, resolved ->
                slots = slots.map { slot ->
                    if (slot.slotIndex == slotIdx) SlicerPrinterSync.applyFilamentProfile(slot, resolved) else slot
                }
                statusText = "${ui.appliedProfilePrefix}: ${resolved.name}"
            },
            onApplyMachine = { resolved, applyBed, applyGcode ->
                val (nextSnapshot, nextSettings) = SlicerPrinterSync.applyMachineProfile(
                    snapshot = snapshot,
                    settings = jobSettings,
                    resolved = resolved,
                    applyBedDimensions = applyBed,
                    applyGcodeTemplates = applyGcode
                )
                snapshot = nextSnapshot
                jobSettings = nextSettings
                statusText = "${ui.appliedProfilePrefix}: ${resolved.name}"
            },
            onDismiss = { profileBrowserCategory = null }
        )
    }
}
