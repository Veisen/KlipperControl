package cz.klipper.klippercontrol

import android.content.Context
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
import androidx.compose.material.icons.filled.Delete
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
import androidx.core.content.edit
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
import cz.klipper.klippercontrol.slicer.profiles.OrcaPresetStore
import cz.klipper.klippercontrol.slicer.profiles.OrcaPrinterSync
import cz.klipper.klippercontrol.slicer.profiles.OrcaProfileType
import cz.klipper.klippercontrol.slicer.profiles.OrcaSlicerPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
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

enum class AndroidSlicerCategory {
    QUALITY,
    STRENGTH,
    SPEED,
    SUPPORT,
    MULTI,
    GCODE
}

data class RemoteSliceSummary(
    val jobId: String,
    val outputName: String,
    val totalLayers: Int,
    val estimatedTimeText: String,
    val filamentGrams: Double,
    val filamentMm: Double,
    val gcodeSizeBytes: Long,
    val gcodeFile: File
)

@Stable
class AndroidSlicerWorkspaceState(
    context: Context,
    printerKey: String,
    initialState: PrinterState
) {
    val prefs = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
    val workDir = File(context.filesDir, "slicer_work").apply { mkdirs() }
    val profileRepo = OrcaGitHubProfileRepository(cacheDir = File(context.filesDir, "orca_profiles"))
    val presetStore = OrcaPresetStore(File(context.filesDir, "slicer_presets.json"))
    val normalizedPrinterKey = printerKey.ifBlank { "default" }

    private val initialStore = presetStore.load()

    var snapshot by mutableStateOf(initialState.toSlicerHardwareSnapshot())
    var slots by mutableStateOf(SlicerPrinterSync.resolveSlots(snapshot))
    var multiExtruderActive by mutableStateOf(slots.size > 1 && slots.count { it.loaded } > 1)
    var jobSettings by mutableStateOf(
        initialStore.lastByPrinter[normalizedPrinterKey]?.let {
            SlicerPrinterSync.fromOrcaJobSettings(it)
        } ?: SlicerJobSettings(
            primarySlotIndex = (snapshot.currentAceSlot ?: 0).coerceIn(0, (slots.size - 1).coerceAtLeast(0)),
            useAceChangeToolMacro = snapshot.feedMode == SlicerFeedMode.MULTI_ACE && snapshot.hasChangeToolMacro
        )
    )

    var presets by mutableStateOf(initialStore.presets)
    var selectedPresetId by mutableStateOf("")
    var presetNameDraft by mutableStateOf("")
    var activeCategory by mutableStateOf(AndroidSlicerCategory.QUALITY)
    var viewportMode by mutableIntStateOf(0) // 0 = 3D Bed Model, 1 = Embedded 2D/3D Toolpath

    var loadedModel by mutableStateOf<SlicerLoadedModel?>(null)
    var sourceModelFile by mutableStateOf<File?>(null)
    var rawPreviewMesh by mutableStateOf<NativePreviewMesh?>(null)
    var previewMeshGeometry by mutableStateOf<PreparedMeshGeometry?>(null)
    var isLoadingMesh by mutableStateOf(false)
    var modelDisplayName by mutableStateOf("")
    var outputFileName by mutableStateOf("model.gcode")
    var currentScale by mutableFloatStateOf(1f)
    var currentRotZ by mutableFloatStateOf(0f)

    var isBusyModel by mutableStateOf(false)
    var isSlicing by mutableStateOf(false)
    var isUploading by mutableStateOf(false)
    var progressPct by mutableIntStateOf(0)
    var progressStage by mutableStateOf("")
    var sliceResult by mutableStateOf<SliceResult?>(null)
    var remoteSliceSummary by mutableStateOf<RemoteSliceSummary?>(null)

    var useRemoteServer by mutableStateOf(false)
    var remoteServerUrl by mutableStateOf(prefs.getString("remote_slicer_url", "").orEmpty())
    var remoteMirrorX by mutableStateOf(false)
    var remoteCopies by mutableIntStateOf(1)

    var statusText by mutableStateOf<String?>(null)
    var errorText by mutableStateOf<String?>(null)

    fun saveLastSettings() {
        presetStore.saveLastForPrinter(normalizedPrinterKey, SlicerPrinterSync.toOrcaJobSettings(jobSettings))
    }

    fun activeGcodeFile(): File? {
        val remote = remoteSliceSummary?.gcodeFile
        if (useRemoteServer && remote != null && remote.exists()) return remote
        val local = sliceResult?.takeIf { it.success }?.gcodePath?.takeIf { it.isNotBlank() }?.let(::File)
        if (local != null && local.exists()) return local
        return remote?.takeIf { it.exists() }
    }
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
    val duplicateBtn: String,
    val splitBtn: String,
    val scaleLabel: String,
    val rotateZBtn: String,
    val objectSlotsTitle: String,
    val trianglesLabel: String,
    val manifoldOk: String,
    val manifoldWarn: String,
    val printCardTitle: String,
    val presetsTitle: String,
    val presetNameHint: String,
    val savePresetBtn: String,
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
    val remoteSliceBtn: String,
    val remoteModeLabel: String,
    val remoteUrlHint: String,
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
    val appliedProfilePrefix: String,
    val viewport3dBed: String,
    val viewportToolpath: String
)

@Composable
private fun rememberSlicerUiStrings(): SlicerUiStrings {
    val isCzech = LocalStrings.current.tabPrinter == "Tiskárna"
    return remember(isCzech) {
        if (isCzech) {
            SlicerUiStrings(
                title = "Orca Slicer",
                syncCardTitle = "Synchronizace s tiskárnou (Hlavy & Multi-ACE)",
                syncBtn = "Synchronizovat",
                syncedNotice = "Profil synchronizován z aktuálního stavu tiskárny",
                bedLabel = "Podložka",
                bedLimitNotice = "Pozn.: Nativní ARM64 jádro má limit podložky 270×270 mm (pro větší použijte Orca Web Server).",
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
                testCubeBtn = "Kostka 20 mm",
                centerBtn = "Vycentrovat",
                autoOrientBtn = "Auto-orientace",
                duplicateBtn = "Duplikovat",
                splitBtn = "Rozdělit",
                scaleLabel = "Měřítko",
                rotateZBtn = "Otočit Z +45°",
                objectSlotsTitle = "Přiřazení hlav / slotů k objektům",
                trianglesLabel = "trojúhelníků",
                manifoldOk = "Uzavřený mesh OK",
                manifoldWarn = "Neuzavřený mesh",
                printCardTitle = "Parametry tisku (Orca PC)",
                presetsTitle = "Uložené presety",
                presetNameHint = "Název presetu",
                savePresetBtn = "Uložit",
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
                sliceBtn = "Slicovat v telefonu (ARM64)",
                remoteSliceBtn = "Slicovat přes Orca Web Server",
                remoteModeLabel = "Použít vzdálený Orca CLI Web Server",
                remoteUrlHint = "URL KlipperControl Web (např. http://192.168.1.50:8080)",
                cancelSliceBtn = "Zrušit",
                outputNameLabel = "Název G-codu v tiskárně",
                preview3dTitle = "3D Náhled na podložce",
                preview3dGcodeBtn = "3D Okno",
                preview2dBtn = "2D Okno",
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
                profilesCardTitle = "Presety & Orca GitHub Profily",
                browseProfilesBtn = "Procházet GitHub",
                processProfileLabel = "Proces",
                machineProfileLabel = "Tiskárna",
                filamentProfileBtn = "Filamenty",
                appliedProfilePrefix = "Použit profil",
                viewport3dBed = "3D Podložka",
                viewportToolpath = "Náhled dráhy (2D/3D)"
            )
        } else {
            SlicerUiStrings(
                title = "Orca Slicer",
                syncCardTitle = "Printer Sync (Toolheads & Multi-ACE)",
                syncBtn = "Sync from Printer",
                syncedNotice = "Synced from live printer state",
                bedLabel = "Bed",
                bedLimitNotice = "Note: The built-in ARM64 core caps native bed bounds at 270×270 mm (use Orca Web Server for larger).",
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
                testCubeBtn = "20 mm Cube",
                centerBtn = "Center",
                autoOrientBtn = "Auto-Orient",
                duplicateBtn = "Duplicate",
                splitBtn = "Split",
                scaleLabel = "Scale",
                rotateZBtn = "Rotate Z +45°",
                objectSlotsTitle = "Per-object Toolhead / ACE Slot",
                trianglesLabel = "triangles",
                manifoldOk = "Manifold OK",
                manifoldWarn = "Non-manifold",
                printCardTitle = "Print Parameters (Orca PC)",
                presetsTitle = "Saved Presets",
                presetNameHint = "Preset name",
                savePresetBtn = "Save",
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
                sliceBtn = "Slice on Phone (ARM64)",
                remoteSliceBtn = "Slice via Orca Web Server",
                remoteModeLabel = "Use Remote Orca CLI Web Server",
                remoteUrlHint = "KlipperControl Web URL (e.g. http://192.168.1.50:8080)",
                cancelSliceBtn = "Cancel",
                outputNameLabel = "Target G-code filename",
                preview3dTitle = "3D Build Plate Preview",
                preview3dGcodeBtn = "3D Window",
                preview2dBtn = "2D Window",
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
                profilesCardTitle = "Presets & Orca GitHub Profiles",
                browseProfilesBtn = "Browse GitHub",
                processProfileLabel = "Process",
                machineProfileLabel = "Machine",
                filamentProfileBtn = "Filaments",
                appliedProfilePrefix = "Applied profile",
                viewport3dBed = "3D Build Plate",
                viewportToolpath = "Toolpath Preview (2D/3D)"
            )
        }
    }
}

@Composable
fun SlicerTab(
    workspace: AndroidSlicerWorkspaceState,
    moonraker: MoonrakerClient,
    printerState: PrinterState,
    isWide: Boolean,
    onPrintStarted: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        SlicerWorkspaceContent(
            workspace = workspace,
            moonraker = moonraker,
            printerState = printerState,
            isWide = isWide,
            initialModelFile = null,
            onDismissModal = null,
            onPrintStarted = onPrintStarted
        )
    }
}

@Composable
fun SlicerDialog(
    moonraker: MoonrakerClient,
    initialModelFile: File? = null,
    onDismiss: () -> Unit,
    onPrintStarted: () -> Unit
) {
    val context = LocalContext.current
    val printerState by moonraker.state.collectAsState()
    val workspace = remember { AndroidSlicerWorkspaceState(context, "modal", printerState) }

    AppDialog(
        onDismissRequest = { if (!workspace.isSlicing && !workspace.isUploading) onDismiss() },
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
            SlicerWorkspaceContent(
                workspace = workspace,
                moonraker = moonraker,
                printerState = printerState,
                isWide = false,
                initialModelFile = initialModelFile,
                onDismissModal = { if (!workspace.isSlicing && !workspace.isUploading) onDismiss() },
                onPrintStarted = onPrintStarted
            )
        }
    }
}

@Composable
private fun SlicerWorkspaceContent(
    workspace: AndroidSlicerWorkspaceState,
    moonraker: MoonrakerClient,
    printerState: PrinterState,
    isWide: Boolean,
    initialModelFile: File?,
    onDismissModal: (() -> Unit)?,
    onPrintStarted: () -> Unit
) {
    val s = LocalStrings.current
    val ui = rememberSlicerUiStrings()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showFullscreen3DBed by remember { mutableStateOf(false) }
    var gcodePreviewDialogState by remember { mutableStateOf<Pair<File, Boolean>?>(null) }
    var gcodeSnippetText by remember { mutableStateOf<String?>(null) }
    var profileBrowserCategory by remember { mutableStateOf<OrcaProfileType?>(null) }

    val remoteHttp = remember {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    suspend fun rebuildMeshColors(mesh: NativePreviewMesh?) {
        if (mesh == null) {
            workspace.previewMeshGeometry = null
            return
        }
        val colors = workspace.slots.map { SlicerPreviewMeshMath.argbLongToRgbFloat(it.colorHex) }
        val geom = withContext(Dispatchers.Default) {
            SlicerPreviewMeshMath.buildColoredVertexBuffer(mesh, colors)
        }
        workspace.previewMeshGeometry = geom
    }

    suspend fun refreshPreviewMesh() {
        workspace.isLoadingMesh = true
        val mesh = KlipperSlicerEngine.getPreviewMesh()
        workspace.rawPreviewMesh = mesh
        rebuildMeshColors(mesh)
        workspace.isLoadingMesh = false
    }

    LaunchedEffect(workspace.slots, workspace.rawPreviewMesh) {
        if (workspace.rawPreviewMesh != null) {
            rebuildMeshColors(workspace.rawPreviewMesh)
        }
    }

    fun syncFromPrinter(showToast: Boolean) {
        val fresh = printerState.toSlicerHardwareSnapshot()
        val resolved = SlicerPrinterSync.resolveSlots(fresh)
        workspace.snapshot = fresh
        workspace.slots = resolved
        val defaultPrimary = (fresh.currentAceSlot ?: 0).coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
        workspace.multiExtruderActive = resolved.size > 1 && (resolved.count { it.loaded } > 1 || fresh.toolheads.size > 1)
        workspace.jobSettings = workspace.jobSettings.copy(
            primarySlotIndex = defaultPrimary,
            useAceChangeToolMacro = fresh.feedMode == SlicerFeedMode.MULTI_ACE && fresh.hasChangeToolMacro
        )
        if (showToast) {
            workspace.statusText = ui.syncedNotice
        }
    }

    fun loadFileIntoEngine(file: File, label: String) {
        scope.launch {
            workspace.isBusyModel = true
            workspace.errorText = null
            workspace.sliceResult = null
            workspace.remoteSliceSummary = null
            workspace.viewportMode = 0
            workspace.sourceModelFile = file
            workspace.modelDisplayName = label
            val base = label.substringBeforeLast(".").ifBlank { "model" }
            workspace.outputFileName = "${base}.gcode"

            if (!KlipperSlicerEngine.isAvailable) {
                workspace.isBusyModel = false
                return@launch
            }

            workspace.rawPreviewMesh = null
            workspace.previewMeshGeometry = null
            val res = KlipperSlicerEngine.loadModel(file, workspace.workDir)
            workspace.isBusyModel = false
            res.onSuccess { model ->
                workspace.loadedModel = model
                workspace.currentScale = 1f
                workspace.currentRotZ = 0f
                KlipperSlicerEngine.centerOnBed(
                    modelInfo = model.modelInfo,
                    bedMinX = workspace.snapshot.bedMinX,
                    bedMinY = workspace.snapshot.bedMinY,
                    bedWidth = workspace.snapshot.bedWidth,
                    bedDepth = workspace.snapshot.bedDepth
                )
                refreshPreviewMesh()
            }.onFailure { err ->
                workspace.errorText = err.message ?: s.errorPrefix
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
            workspace.isBusyModel = true
            workspace.errorText = null
            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    workspace.workDir.mkdirs()
                    val ext = pickedName.substringAfterLast(".", "stl").lowercase(Locale.US)
                    val dst = File(workspace.workDir, "picked_source.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dst.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Nelze otevřít soubor $pickedName")
                    dst
                }
            }
            workspace.isBusyModel = false
            copied.onSuccess { file ->
                loadFileIntoEngine(file, pickedName)
            }.onFailure { err ->
                workspace.errorText = err.message ?: s.errorPrefix
            }
        }
    }

    fun startLocalSlice() {
        if (workspace.loadedModel == null || workspace.isSlicing) return
        workspace.saveLastSettings()
        scope.launch {
            workspace.isSlicing = true
            workspace.errorText = null
            workspace.statusText = null
            workspace.sliceResult = null
            workspace.progressPct = 0
            workspace.progressStage = "Inicializace..."
            val cfg = SlicerPrinterSync.buildSliceConfig(
                snapshot = workspace.snapshot,
                slots = workspace.slots,
                settings = workspace.jobSettings,
                multiExtruderActive = workspace.multiExtruderActive
            )
            val res = KlipperSlicerEngine.slice(
                config = cfg,
                feedMode = workspace.snapshot.feedMode,
                slots = workspace.slots,
                useAceChangeToolMacro = workspace.jobSettings.useAceChangeToolMacro
            ) { pct, stage ->
                scope.launch {
                    workspace.progressPct = pct.coerceIn(0, 100)
                    workspace.progressStage = stage
                }
            }
            workspace.isSlicing = false
            res.onSuccess { sr ->
                workspace.sliceResult = sr
                if (sr.success) {
                    workspace.viewportMode = 1
                } else if (!sr.cancelled) {
                    workspace.errorText = sr.errorMessage.ifBlank { s.errorPrefix }
                } else {
                    workspace.statusText = s.cancel
                }
            }.onFailure { err ->
                workspace.errorText = err.message ?: s.errorPrefix
            }
        }
    }

    fun startRemoteSlice() {
        val baseUrl = workspace.remoteServerUrl.trim().trimEnd('/')
        if (baseUrl.isBlank()) {
            workspace.errorText = "Zadejte URL KlipperControl Web serveru"
            return
        }
        workspace.prefs.edit { putString("remote_slicer_url", baseUrl) }
        workspace.saveLastSettings()
        scope.launch {
            workspace.isSlicing = true
            workspace.errorText = null
            workspace.statusText = null
            workspace.remoteSliceSummary = null
            workspace.progressPct = 20
            workspace.progressStage = "Odesílání na Orca Web Server..."

            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val modelFile = workspace.sourceModelFile
                    val useCube = modelFile == null || !modelFile.exists()
                    val paramsJson = JSONObject().apply {
                        put("settings", OrcaPrinterSync.jobSettingsToJson(SlicerPrinterSync.toOrcaJobSettings(workspace.jobSettings)))
                        put("multiExtruderActive", workspace.multiExtruderActive)
                        put("scale", workspace.currentScale.toDouble())
                        put("rotationZDeg", workspace.currentRotZ.toDouble())
                        put("mirrorX", workspace.remoteMirrorX)
                        put("copies", workspace.remoteCopies.coerceIn(1, 25))
                        put("centerOnBed", true)
                        put("outputName", workspace.outputFileName)
                        val slotsArr = JSONArray()
                        workspace.slots.forEach { slot ->
                            slotsArr.put(JSONObject().apply {
                                put("slotIndex", slot.slotIndex)
                                put("material", slot.material)
                                put("colorHex", slot.colorHex)
                                put("nozzleTemp", slot.nozzleTemp)
                                put("bedTemp", slot.bedTemp)
                                put("flowRatio", slot.flowRatio.toDouble())
                                put("pressureAdvance", slot.pressureAdvance.toDouble())
                                put("maxVolumetricSpeed", slot.maxVolumetricSpeed.toDouble())
                                put("enabled", slot.enabled)
                            })
                        }
                        put("slots", slotsArr)
                    }

                    val bodyBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
                        .addFormDataPart("params", paramsJson.toString())
                        .addFormDataPart("useCalibrationCube", useCube.toString())
                    if (!useCube) {
                        bodyBuilder.addFormDataPart(
                            "file",
                            workspace.modelDisplayName.ifBlank { modelFile.name },
                            modelFile.asRequestBody("application/octet-stream".toMediaType())
                        )
                    }

                    val sliceReq = Request.Builder()
                        .url("$baseUrl/api/slicer/slice")
                        .post(bodyBuilder.build())
                        .build()

                    val sliceJsonText = remoteHttp.newCall(sliceReq).execute().use { resp ->
                        val body = resp.body.string()
                        if (!resp.isSuccessful) {
                            val errMsg = runCatching { JSONObject(body).optString("error") }.getOrNull().orEmpty()
                            error(errMsg.ifBlank { "HTTP ${resp.code}" })
                        }
                        body
                    }

                    val obj = JSONObject(sliceJsonText)
                    val jobId = obj.getString("jobId")
                    val outName = obj.optString("outputName", workspace.outputFileName)

                    val dlReq = Request.Builder()
                        .url("$baseUrl/api/slicer/download?jobId=$jobId")
                        .get()
                        .build()
                    val gcodeBytes = remoteHttp.newCall(dlReq).execute().use { resp ->
                        if (!resp.isSuccessful) error("Download HTTP ${resp.code}")
                        resp.body.bytes()
                    }
                    workspace.workDir.mkdirs()
                    val gcodeFile = File(workspace.workDir, "remote_sliced.gcode").apply { writeBytes(gcodeBytes) }

                    RemoteSliceSummary(
                        jobId = jobId,
                        outputName = outName,
                        totalLayers = obj.optInt("totalLayers", 0),
                        estimatedTimeText = obj.optString("estimatedTimeText", ""),
                        filamentGrams = obj.optDouble("filamentGrams", 0.0),
                        filamentMm = obj.optDouble("filamentMm", 0.0),
                        gcodeSizeBytes = obj.optLong("gcodeSizeBytes", gcodeBytes.size.toLong()),
                        gcodeFile = gcodeFile
                    )
                }
            }

            workspace.isSlicing = false
            result.onSuccess { summary ->
                workspace.remoteSliceSummary = summary
                workspace.outputFileName = summary.outputName
                workspace.viewportMode = 1
                workspace.progressPct = 100
                workspace.statusText = "${summary.totalLayers} ${ui.layersWord} • ${summary.estimatedTimeText}"
            }.onFailure { err ->
                workspace.errorText = err.message ?: s.errorPrefix
            }
        }
    }

    fun uploadSliced(startPrint: Boolean) {
        val gFile = workspace.activeGcodeFile() ?: run {
            workspace.errorText = "G-code nenalezen"
            return
        }
        val cleanName = workspace.outputFileName.trim().ifBlank { "sliced.gcode" }.let {
            if (it.endsWith(".gcode", ignoreCase = true) || it.endsWith(".gco", ignoreCase = true)) it else "$it.gcode"
        }
        scope.launch {
            workspace.isUploading = true
            workspace.errorText = null
            val bytes = withContext(Dispatchers.IO) { runCatching { gFile.readBytes() } }
            bytes.onFailure { err ->
                workspace.isUploading = false
                workspace.errorText = err.message ?: s.errorPrefix
            }.onSuccess { data ->
                moonraker.uploadFileBytes(
                    root = "gcodes",
                    path = cleanName,
                    bytes = data,
                    startPrint = startPrint
                ) { ok, err ->
                    workspace.isUploading = false
                    if (ok) {
                        Toast.makeText(context, "${s.saved}: $cleanName", Toast.LENGTH_SHORT).show()
                        if (startPrint) onPrintStarted()
                        else workspace.statusText = "${s.saved}: $cleanName"
                    } else {
                        workspace.errorText = err ?: s.errorPrefix
                    }
                }
            }
        }
    }

    val wipeW = workspace.jobSettings.wipeTowerWidth.coerceIn(25f, min(80f, workspace.snapshot.bedWidth * 0.35f))
    val wipeX = (workspace.snapshot.bedMinX + workspace.snapshot.bedWidth - wipeW - 15f).coerceAtLeast(workspace.snapshot.bedMinX + 10f)
    val wipeY = (workspace.snapshot.bedMinY + workspace.snapshot.bedDepth - 45f).coerceAtLeast(workspace.snapshot.bedMinY + 15f)
    val slotColors = remember(workspace.slots) {
        workspace.slots.map { Color(it.colorHex or 0xFF000000L) }
    }

    val viewportCard: @Composable () -> Unit = {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val activeGcode = workspace.activeGcodeFile()
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = workspace.viewportMode == 0,
                        onClick = { workspace.viewportMode = 0 },
                        label = { Text(ui.viewport3dBed) }
                    )
                    FilterChip(
                        selected = workspace.viewportMode == 1,
                        enabled = activeGcode != null,
                        onClick = { workspace.viewportMode = 1 },
                        label = { Text(ui.viewportToolpath) }
                    )
                }

                if (workspace.viewportMode == 1 && activeGcode != null) {
                    GcodeToolpathViewport(
                        filename = workspace.outputFileName.ifBlank { activeGcode.name },
                        moonraker = moonraker,
                        state = printerState,
                        localGcodeFile = activeGcode,
                        initial3D = true,
                        customToolColors = slotColors,
                        canvasHeight = if (isWide) 340.dp else 270.dp,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Slicer3DBedModelView(
                        meshGeometry = workspace.previewMeshGeometry,
                        bedMinX = workspace.snapshot.bedMinX,
                        bedMinY = workspace.snapshot.bedMinY,
                        bedWidth = workspace.snapshot.bedWidth,
                        bedDepth = workspace.snapshot.bedDepth,
                        wipeTowerEnabled = workspace.multiExtruderActive && workspace.jobSettings.wipeTowerEnabled,
                        wipeTowerX = wipeX,
                        wipeTowerY = wipeY,
                        wipeTowerWidth = wipeW,
                        isLoadingMesh = workspace.isLoadingMesh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isWide) 340.dp else 250.dp),
                        onExpandFullscreen = { showFullscreen3DBed = true }
                    )
                }
            }
        }
    }

    val presetsAndProfilesCard: @Composable () -> Unit = {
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

                if (workspace.presets.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        workspace.presets.forEach { preset ->
                            FilterChip(
                                selected = workspace.selectedPresetId == preset.id,
                                onClick = {
                                    workspace.selectedPresetId = preset.id
                                    workspace.presetNameDraft = preset.name
                                    workspace.jobSettings = SlicerPrinterSync.fromOrcaJobSettings(preset.settings)
                                    workspace.multiExtruderActive = preset.multiExtruderActive
                                    workspace.statusText = "${ui.appliedProfilePrefix}: ${preset.name}"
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
                        label = { Text(ui.presetNameHint) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val name = workspace.presetNameDraft.trim().ifBlank { "Preset" }
                            val existing = workspace.presets.firstOrNull { it.name.equals(name, ignoreCase = true) }
                            val id = existing?.id ?: "preset_${System.currentTimeMillis()}"
                            val snap = workspace.presetStore.upsertPreset(
                                OrcaSlicerPreset(
                                    id = id,
                                    name = name,
                                    printerKey = workspace.normalizedPrinterKey,
                                    settings = SlicerPrinterSync.toOrcaJobSettings(workspace.jobSettings),
                                    primarySlotIndex = workspace.jobSettings.primarySlotIndex,
                                    multiExtruderActive = workspace.multiExtruderActive
                                )
                            )
                            workspace.presets = snap.presets
                            workspace.selectedPresetId = id
                            workspace.presetNameDraft = name
                            workspace.statusText = "${s.saved}: $name"
                        }
                    ) { Text(ui.savePresetBtn) }
                    if (workspace.selectedPresetId.isNotBlank()) {
                        OutlinedIconButton(
                            onClick = {
                                val snap = workspace.presetStore.deletePreset(workspace.selectedPresetId)
                                workspace.presets = snap.presets
                                workspace.selectedPresetId = ""
                                workspace.presetNameDraft = ""
                            }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = s.deleteAction)
                        }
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
                                "${ui.processProfileLabel}: ${workspace.jobSettings.processProfileName.ifBlank { "Výchozí" }}",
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
                                "${ui.machineProfileLabel}: ${workspace.jobSettings.machineProfileName.ifBlank { workspace.snapshot.printerName }}",
                                maxLines = 1
                            )
                        }
                    )
                }

                val appliedSlotProfiles = workspace.slots.filter { it.profileName.isNotBlank() }
                if (appliedSlotProfiles.isNotEmpty()) {
                    Text(
                        text = appliedSlotProfiles.joinToString(" • ") { "${it.toolCommand}: ${it.profileName}" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    val hardwareSyncCard: @Composable () -> Unit = {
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

                val modeText = when (workspace.snapshot.feedMode) {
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
                            Text("${ui.bedLabel}: ${workspace.snapshot.bedWidth.toInt()}×${workspace.snapshot.bedDepth.toInt()} mm")
                        }
                    )
                    AssistChip(onClick = {}, label = { Text("${workspace.slots.size} slot") })
                }

                if (workspace.snapshot.bedWidth > 270f || workspace.snapshot.bedDepth > 270f) {
                    Text(
                        text = ui.bedLimitNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                if (workspace.slots.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(ui.multiFilamentToggle, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = workspace.multiExtruderActive,
                            onCheckedChange = { workspace.multiExtruderActive = it }
                        )
                    }
                }

                if (workspace.snapshot.feedMode == SlicerFeedMode.MULTI_ACE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(ui.aceMacroToggle, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = workspace.jobSettings.useAceChangeToolMacro,
                            onCheckedChange = { workspace.jobSettings = workspace.jobSettings.copy(useAceChangeToolMacro = it) }
                        )
                    }
                }

                workspace.slots.forEachIndexed { idx, slot ->
                    val isPrimary = workspace.jobSettings.primarySlotIndex == slot.slotIndex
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
                                            workspace.jobSettings = workspace.jobSettings.copy(primarySlotIndex = slot.slotIndex)
                                        },
                                        label = { Text(if (isPrimary) ui.primaryLabel else ui.setPrimary, fontSize = 11.sp) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("PLA", "PETG", "ABS", "ASA", "TPU", "PA").forEach { mat ->
                                    FilterChip(
                                        selected = slot.material.equals(mat, ignoreCase = true),
                                        onClick = {
                                            val updated = workspace.slots.toMutableList()
                                            updated[idx] = slot.copy(
                                                material = mat,
                                                nozzleTemp = SlicerPrinterSync.defaultNozzleTempForMaterial(mat),
                                                bedTemp = SlicerPrinterSync.defaultBedTempForMaterial(mat),
                                                flowRatio = SlicerPrinterSync.defaultFlowForMaterial(mat),
                                                maxVolumetricSpeed = SlicerPrinterSync.defaultVolumetricSpeedForMaterial(mat)
                                            )
                                            workspace.slots = updated
                                        },
                                        label = { Text(mat, fontSize = 11.sp) }
                                    )
                                }
                            }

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
                                            val updated = workspace.slots.toMutableList()
                                            updated[idx] = updated[idx].copy(nozzleTemp = v.coerceIn(150, 350))
                                            workspace.slots = updated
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
                                            val updated = workspace.slots.toMutableList()
                                            updated[idx] = updated[idx].copy(bedTemp = v.coerceIn(0, 140))
                                            workspace.slots = updated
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
                                            val updated = workspace.slots.toMutableList()
                                            updated[idx] = updated[idx].copy(pressureAdvance = v.coerceIn(0f, 1.5f))
                                            workspace.slots = updated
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
    }

    val modelCard: @Composable () -> Unit = {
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
                        enabled = !workspace.isBusyModel && !workspace.isSlicing && (KlipperSlicerEngine.isAvailable || workspace.useRemoteServer),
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
                                    SlicerTestGeometry.writeCalibrationCubeStl(workspace.workDir, 20f)
                                }
                                loadFileIntoEngine(cubeFile, "calibration_cube_20mm.stl")
                            }
                        },
                        enabled = !workspace.isBusyModel && !workspace.isSlicing && (KlipperSlicerEngine.isAvailable || workspace.useRemoteServer),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Build, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(ui.testCubeBtn, maxLines = 1)
                    }
                }

                if (workspace.isBusyModel) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (!isWide) {
                    viewportCard()
                }

                workspace.loadedModel?.let { model ->
                    HorizontalDivider()
                    Text(
                        text = workspace.modelDisplayName,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "${model.modelInfo.dimensionString} • ${model.modelInfo.triangleCount} ${ui.trianglesLabel} • ${if (model.modelInfo.isManifold) ui.manifoldOk else ui.manifoldWarn}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (model.modelInfo.isManifold) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                    )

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
                                        workspace.snapshot.bedMinX,
                                        workspace.snapshot.bedMinY,
                                        workspace.snapshot.bedWidth,
                                        workspace.snapshot.bedDepth
                                    )
                                    refreshPreviewMesh()
                                    workspace.statusText = ui.centerBtn
                                }
                            },
                            label = { Text(ui.centerBtn) }
                        )
                        AssistChip(
                            onClick = {
                                scope.launch {
                                    KlipperSlicerEngine.autoOrientAll()
                                    KlipperSlicerEngine.getModelInfo()?.let { updatedInfo ->
                                        workspace.loadedModel = model.copy(modelInfo = updatedInfo)
                                    }
                                    refreshPreviewMesh()
                                }
                            },
                            label = { Text(ui.autoOrientBtn) }
                        )
                        AssistChip(
                            onClick = {
                                scope.launch {
                                    workspace.currentRotZ = (workspace.currentRotZ + 45f) % 360f
                                    KlipperSlicerEngine.setModelRotation(0f, 0f, workspace.currentRotZ)
                                    KlipperSlicerEngine.getModelInfo()?.let { updatedInfo ->
                                        workspace.loadedModel = model.copy(modelInfo = updatedInfo)
                                    }
                                    refreshPreviewMesh()
                                }
                            },
                            label = { Text(ui.rotateZBtn) }
                        )
                        AssistChip(
                            onClick = {
                                scope.launch {
                                    KlipperSlicerEngine.duplicateObject(model, 0).onSuccess { next ->
                                        workspace.loadedModel = next
                                        KlipperSlicerEngine.centerOnBed(
                                            next.modelInfo,
                                            workspace.snapshot.bedMinX,
                                            workspace.snapshot.bedMinY,
                                            workspace.snapshot.bedWidth,
                                            workspace.snapshot.bedDepth
                                        )
                                        refreshPreviewMesh()
                                    }.onFailure { workspace.errorText = it.message }
                                }
                            },
                            label = { Text(ui.duplicateBtn) }
                        )
                        AssistChip(
                            onClick = {
                                scope.launch {
                                    KlipperSlicerEngine.splitObject(model, 0).onSuccess { next ->
                                        workspace.loadedModel = next
                                        refreshPreviewMesh()
                                    }.onFailure { workspace.errorText = it.message }
                                }
                            },
                            label = { Text(ui.splitBtn) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${ui.scaleLabel}:", style = MaterialTheme.typography.labelSmall)
                        listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { scale ->
                            FilterChip(
                                selected = kotlin.math.abs(workspace.currentScale - scale) < 0.01f,
                                onClick = {
                                    scope.launch {
                                        if (KlipperSlicerEngine.setModelScale(scale, scale, scale)) {
                                            workspace.currentScale = scale
                                            KlipperSlicerEngine.getModelInfo()?.let { updatedInfo ->
                                                workspace.loadedModel = model.copy(modelInfo = updatedInfo)
                                                KlipperSlicerEngine.centerOnBed(
                                                    updatedInfo,
                                                    workspace.snapshot.bedMinX,
                                                    workspace.snapshot.bedMinY,
                                                    workspace.snapshot.bedWidth,
                                                    workspace.snapshot.bedDepth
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

                    if (workspace.slots.size > 1 && model.objects.isNotEmpty()) {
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
                                    workspace.slots.forEach { slot ->
                                        val oneBased = slot.slotIndex + 1
                                        FilterChip(
                                            selected = obj.assignedSlot == oneBased,
                                            onClick = {
                                                scope.launch {
                                                    if (KlipperSlicerEngine.setObjectSlot(obj.objectIndex, oneBased)) {
                                                        val updatedObjs = model.objects.map {
                                                            if (it.objectIndex == obj.objectIndex) it.copy(assignedSlot = oneBased) else it
                                                        }
                                                        workspace.loadedModel = model.copy(objects = updatedObjs)
                                                        workspace.multiExtruderActive = true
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
    }

    val printSettingsCard: @Composable () -> Unit = {
        val isCs = s.tabPrinter == "Tiskárna"
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = ui.printCardTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val cats = listOf(
                        AndroidSlicerCategory.QUALITY to (if (isCs) "Kvalita" else "Quality"),
                        AndroidSlicerCategory.STRENGTH to (if (isCs) "Síla" else "Strength"),
                        AndroidSlicerCategory.SPEED to (if (isCs) "Rychlost" else "Speed"),
                        AndroidSlicerCategory.SUPPORT to (if (isCs) "Podpory" else "Support"),
                        AndroidSlicerCategory.MULTI to (if (isCs) "ACE / Multi" else "Multimaterial"),
                        AndroidSlicerCategory.GCODE to "G-code"
                    )
                    cats.forEach { (cat, label) ->
                        FilterChip(
                            selected = workspace.activeCategory == cat,
                            onClick = { workspace.activeCategory = cat },
                            label = { Text(label) }
                        )
                    }
                }

                AndroidSlicerCategoryEditor(
                    category = workspace.activeCategory,
                    settings = workspace.jobSettings,
                    multiExtruderActive = workspace.multiExtruderActive,
                    isCs = isCs,
                    onChange = { workspace.jobSettings = it }
                )
            }
        }
    }

    val sliceAndUploadCard: @Composable () -> Unit = {
        val isCs = s.tabPrinter == "Tiskárna"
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(ui.remoteModeLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(
                        checked = workspace.useRemoteServer,
                        onCheckedChange = { workspace.useRemoteServer = it }
                    )
                }

                if (workspace.useRemoteServer) {
                    OutlinedTextField(
                        value = workspace.remoteServerUrl,
                        onValueChange = { workspace.remoteServerUrl = it },
                        label = { Text(ui.remoteUrlHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    var copiesStr by remember(workspace.remoteCopies) { mutableStateOf(workspace.remoteCopies.toString()) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = workspace.remoteMirrorX,
                            onClick = { workspace.remoteMirrorX = !workspace.remoteMirrorX },
                            label = { Text(if (isCs) "Zrcadlit X" else "Mirror X") }
                        )
                        OutlinedTextField(
                            value = copiesStr,
                            onValueChange = {
                                copiesStr = it.filter { ch -> ch.isDigit() }
                                copiesStr.toIntOrNull()?.let { v -> workspace.remoteCopies = v.coerceIn(1, 25) }
                            },
                            label = { Text(if (isCs) "Kopie" else "Copies") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.width(96.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!workspace.isSlicing) {
                        if (workspace.useRemoteServer) {
                            Button(
                                onClick = { startRemoteSlice() },
                                enabled = workspace.remoteServerUrl.isNotBlank() && !workspace.isUploading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(ui.remoteSliceBtn)
                            }
                        } else {
                            Button(
                                onClick = { startLocalSlice() },
                                enabled = workspace.loadedModel != null && KlipperSlicerEngine.isAvailable && !workspace.isUploading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(ui.sliceBtn)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                if (!workspace.useRemoteServer) KlipperSlicerEngine.cancelSlice()
                                workspace.isSlicing = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Close, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(ui.cancelSliceBtn)
                        }
                    }
                }

                if (workspace.isSlicing) {
                    LinearProgressIndicator(
                        progress = { workspace.progressPct / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "${workspace.progressPct}% • ${workspace.progressStage}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                val activeGcode = workspace.activeGcodeFile()
                val localRes = workspace.sliceResult?.takeIf { it.success }
                val remoteRes = workspace.remoteSliceSummary
                if (activeGcode != null && (localRes != null || remoteRes != null)) {
                    HorizontalDivider()
                    val summaryLine1 = if (workspace.useRemoteServer && remoteRes != null) {
                        "${remoteRes.totalLayers} ${ui.layersWord} • ${ui.timeWord}: ${remoteRes.estimatedTimeText.ifBlank { "—" }}"
                    } else if (localRes != null) {
                        "${localRes.totalLayers} ${ui.layersWord} • ${ui.timeWord}: ${localRes.estimatedTimeFormatted}"
                    } else if (remoteRes != null) {
                        "${remoteRes.totalLayers} ${ui.layersWord} • ${ui.timeWord}: ${remoteRes.estimatedTimeText.ifBlank { "—" }}"
                    } else ""

                    val summaryLine2 = if (workspace.useRemoteServer && remoteRes != null) {
                        String.format(Locale.US, "%s: %.1f g (%.2f m)", ui.filamentWord, remoteRes.filamentGrams, remoteRes.filamentMm / 1000.0)
                    } else if (localRes != null) {
                        "${ui.filamentWord}: ${localRes.estimatedFilamentFormatted}"
                    } else if (remoteRes != null) {
                        String.format(Locale.US, "%s: %.1f g (%.2f m)", ui.filamentWord, remoteRes.filamentGrams, remoteRes.filamentMm / 1000.0)
                    } else ""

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
                                    text = summaryLine1,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Text(text = summaryLine2, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    OutlinedTextField(
                        value = workspace.outputFileName,
                        onValueChange = { workspace.outputFileName = it },
                        label = { Text(ui.outputNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { gcodePreviewDialogState = activeGcode to true },
                            modifier = Modifier.weight(1f)
                        ) { Text(ui.preview3dGcodeBtn, maxLines = 1) }
                        OutlinedButton(
                            onClick = { gcodePreviewDialogState = activeGcode to false },
                            modifier = Modifier.weight(1f)
                        ) { Text(ui.preview2dBtn, maxLines = 1) }
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                val txt = activeGcode.bufferedReader().useLines { it.take(90).joinToString("\n") }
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

                    if (workspace.isUploading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { uploadSliced(startPrint = false) },
                            enabled = !workspace.isUploading,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(ui.uploadBtn, maxLines = 1)
                        }
                        Button(
                            onClick = { uploadSliced(startPrint = true) },
                            enabled = !workspace.isUploading,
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
                    text = if (KlipperSlicerEngine.isAvailable) KlipperSlicerEngine.getCoreVersion()
                    else ui.engineUnavailableTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (KlipperSlicerEngine.isAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onDismissModal != null) {
                IconButton(onClick = onDismissModal) {
                    Icon(Icons.Default.Close, contentDescription = s.close)
                }
            }
        }

        val banners: @Composable () -> Unit = {
            if (!KlipperSlicerEngine.isAvailable && !workspace.useRemoteServer) {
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
                                KlipperSlicerEngine.loadError ?: "arm64-v8a required (or enable Remote Orca Web Server)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            workspace.errorText?.let { err ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Text(
                        text = err,
                        modifier = Modifier.padding(10.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            workspace.statusText?.let { msg ->
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (isWide) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    banners()
                    presetsAndProfilesCard()
                    hardwareSyncCard()
                    printSettingsCard()
                }
                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    viewportCard()
                    modelCard()
                    sliceAndUploadCard()
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                banners()
                presetsAndProfilesCard()
                hardwareSyncCard()
                modelCard()
                printSettingsCard()
                sliceAndUploadCard()
            }
        }
    }

    if (showFullscreen3DBed) {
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
                            if (workspace.modelDisplayName.isNotBlank()) {
                                Text(
                                    text = workspace.modelDisplayName,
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
                        meshGeometry = workspace.previewMeshGeometry,
                        bedMinX = workspace.snapshot.bedMinX,
                        bedMinY = workspace.snapshot.bedMinY,
                        bedWidth = workspace.snapshot.bedWidth,
                        bedDepth = workspace.snapshot.bedDepth,
                        wipeTowerEnabled = workspace.multiExtruderActive && workspace.jobSettings.wipeTowerEnabled,
                        wipeTowerX = wipeX,
                        wipeTowerY = wipeY,
                        wipeTowerWidth = wipeW,
                        isLoadingMesh = workspace.isLoadingMesh,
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
            filename = workspace.outputFileName,
            moonraker = moonraker,
            state = printerState,
            onDismiss = { gcodePreviewDialogState = null },
            localGcodeFile = localFile,
            initial3D = init3D,
            customToolColors = slotColors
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
            repository = workspace.profileRepo,
            slots = workspace.slots,
            initialCategory = category,
            onApplyProcess = { resolved ->
                workspace.jobSettings = SlicerPrinterSync.applyProcessProfile(workspace.jobSettings, resolved)
                workspace.statusText = "${ui.appliedProfilePrefix}: ${resolved.name}"
            },
            onApplyFilament = { slotIdx, resolved ->
                workspace.slots = workspace.slots.map { slot ->
                    if (slot.slotIndex == slotIdx) SlicerPrinterSync.applyFilamentProfile(slot, resolved) else slot
                }
                workspace.statusText = "${ui.appliedProfilePrefix}: ${resolved.name}"
            },
            onApplyMachine = { resolved, applyBed, applyGcode ->
                val (nextSnapshot, nextSettings) = SlicerPrinterSync.applyMachineProfile(
                    snapshot = workspace.snapshot,
                    settings = workspace.jobSettings,
                    resolved = resolved,
                    applyBedDimensions = applyBed,
                    applyGcodeTemplates = applyGcode
                )
                workspace.snapshot = nextSnapshot
                workspace.jobSettings = nextSettings
                workspace.statusText = "${ui.appliedProfilePrefix}: ${resolved.name}"
            },
            onDismiss = { profileBrowserCategory = null }
        )
    }
}

@Composable
private fun AndroidSlicerCategoryEditor(
    category: AndroidSlicerCategory,
    settings: SlicerJobSettings,
    multiExtruderActive: Boolean,
    isCs: Boolean,
    onChange: (SlicerJobSettings) -> Unit
) {
    when (category) {
        AndroidSlicerCategory.QUALITY -> {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (isCs) "Vrstva:" else "Layer:", style = MaterialTheme.typography.labelSmall)
                listOf(0.12f, 0.16f, 0.20f, 0.28f).forEach { lh ->
                    FilterChip(
                        selected = kotlin.math.abs(settings.layerHeight - lh) < 0.005f,
                        onClick = { onChange(settings.copy(layerHeight = lh)) },
                        label = { Text(String.format(Locale.US, "%.2f", lh)) }
                    )
                }
            }
            var firstLayerStr by remember(settings.firstLayerHeight) { mutableStateOf(settings.firstLayerHeight.toString()) }
            var lineWStr by remember(settings.lineWidth) { mutableStateOf(settings.lineWidth.toString()) }
            var outerWStr by remember(settings.outerWallLineWidth) { mutableStateOf(settings.outerWallLineWidth.toString()) }
            var elephantStr by remember(settings.elephantFootComp) { mutableStateOf(settings.elephantFootComp.toString()) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = firstLayerStr,
                    onValueChange = {
                        firstLayerStr = it
                        it.replace(',', '.').toFloatOrNull()?.let { v ->
                            onChange(settings.copy(firstLayerHeight = v.coerceIn(0.1f, 0.45f)))
                        }
                    },
                    label = { Text(if (isCs) "1. vrstva" else "1st layer", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = lineWStr,
                    onValueChange = {
                        lineWStr = it
                        it.replace(',', '.').toFloatOrNull()?.let { v ->
                            onChange(settings.copy(lineWidth = v.coerceIn(0.2f, 1.2f)))
                        }
                    },
                    label = { Text(if (isCs) "Čára mm" else "Line mm", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = outerWStr,
                    onValueChange = {
                        outerWStr = it
                        it.replace(',', '.').toFloatOrNull()?.let { v ->
                            onChange(settings.copy(outerWallLineWidth = v.coerceIn(0.2f, 1.2f)))
                        }
                    },
                    label = { Text(if (isCs) "Vnější" else "Outer", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = elephantStr,
                    onValueChange = {
                        elephantStr = it
                        it.replace(',', '.').toFloatOrNull()?.let { v ->
                            onChange(settings.copy(elephantFootComp = v.coerceIn(0f, 1f)))
                        }
                    },
                    label = { Text(if (isCs) "Sloní n." else "Elephant", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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

        AndroidSlicerCategory.STRENGTH -> {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (isCs) "Výplň:" else "Infill:", style = MaterialTheme.typography.labelSmall)
                listOf(0.10f, 0.15f, 0.25f, 0.50f, 1.0f).forEach { inf ->
                    FilterChip(
                        selected = kotlin.math.abs(settings.fillDensity - inf) < 0.01f,
                        onClick = { onChange(settings.copy(fillDensity = inf)) },
                        label = { Text("${(inf * 100).toInt()}%") }
                    )
                }
            }
            var wallsStr by remember(settings.perimeters) { mutableStateOf(settings.perimeters.toString()) }
            var topStr by remember(settings.topSolidLayers) { mutableStateOf(settings.topSolidLayers.toString()) }
            var botStr by remember(settings.bottomSolidLayers) { mutableStateOf(settings.bottomSolidLayers.toString()) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = wallsStr,
                    onValueChange = {
                        wallsStr = it.filter { c -> c.isDigit() }
                        wallsStr.toIntOrNull()?.let { v -> onChange(settings.copy(perimeters = v.coerceIn(1, 12))) }
                    },
                    label = { Text(if (isCs) "Stěny" else "Walls", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = topStr,
                    onValueChange = {
                        topStr = it.filter { c -> c.isDigit() }
                        topStr.toIntOrNull()?.let { v -> onChange(settings.copy(topSolidLayers = v.coerceIn(0, 20))) }
                    },
                    label = { Text(if (isCs) "Horní" else "Top", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = botStr,
                    onValueChange = {
                        botStr = it.filter { c -> c.isDigit() }
                        botStr.toIntOrNull()?.let { v -> onChange(settings.copy(bottomSolidLayers = v.coerceIn(0, 20))) }
                    },
                    label = { Text(if (isCs) "Spodní" else "Bottom", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = settings.wallSequence == "inner wall/outer wall",
                    onClick = { onChange(settings.copy(wallSequence = "inner wall/outer wall")) },
                    label = { Text(if (isCs) "Vnitřní → Vnější" else "Inner → Outer") }
                )
                FilterChip(
                    selected = settings.wallSequence == "outer wall/inner wall",
                    onClick = { onChange(settings.copy(wallSequence = "outer wall/inner wall")) },
                    label = { Text(if (isCs) "Vnější → Vnitřní" else "Outer → Inner") }
                )
            }
        }

        AndroidSlicerCategory.SPEED -> {
            var printSpStr by remember(settings.printSpeed) { mutableStateOf(settings.printSpeed.toInt().toString()) }
            var outerRatioStr by remember(settings.outerWallSpeedRatio) { mutableStateOf((settings.outerWallSpeedRatio * 100f).toInt().toString()) }
            var travelStr by remember(settings.travelSpeed) { mutableStateOf(settings.travelSpeed.toInt().toString()) }
            var firstSpStr by remember(settings.firstLayerSpeed) { mutableStateOf(settings.firstLayerSpeed.toInt().toString()) }
            var retractStr by remember(settings.retractLength) { mutableStateOf(settings.retractLength.toString()) }
            var retractSpStr by remember(settings.retractSpeed) { mutableStateOf(settings.retractSpeed.toInt().toString()) }
            var zHopStr by remember(settings.zHop) { mutableStateOf(settings.zHop.toString()) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = printSpStr,
                    onValueChange = {
                        printSpStr = it.filter { c -> c.isDigit() }
                        printSpStr.toFloatOrNull()?.let { v -> onChange(settings.copy(printSpeed = v.coerceIn(20f, 500f))) }
                    },
                    label = { Text(if (isCs) "Tisk" else "Print", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = outerRatioStr,
                    onValueChange = {
                        outerRatioStr = it.filter { c -> c.isDigit() }
                        outerRatioStr.toFloatOrNull()?.let { v -> onChange(settings.copy(outerWallSpeedRatio = v.coerceIn(20f, 150f) / 100f)) }
                    },
                    label = { Text(if (isCs) "Vnější %" else "Outer %", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = travelStr,
                    onValueChange = {
                        travelStr = it.filter { c -> c.isDigit() }
                        travelStr.toFloatOrNull()?.let { v -> onChange(settings.copy(travelSpeed = v.coerceIn(50f, 800f))) }
                    },
                    label = { Text(if (isCs) "Přejezd" else "Travel", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = firstSpStr,
                    onValueChange = {
                        firstSpStr = it.filter { c -> c.isDigit() }
                        firstSpStr.toFloatOrNull()?.let { v -> onChange(settings.copy(firstLayerSpeed = v.coerceIn(10f, 150f))) }
                    },
                    label = { Text(if (isCs) "1. vr." else "1st l.", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = retractStr,
                    onValueChange = {
                        retractStr = it
                        it.replace(',', '.').toFloatOrNull()?.let { v -> onChange(settings.copy(retractLength = v.coerceIn(0f, 10f))) }
                    },
                    label = { Text(if (isCs) "Retrakce mm" else "Retract mm", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = retractSpStr,
                    onValueChange = {
                        retractSpStr = it.filter { c -> c.isDigit() }
                        retractSpStr.toFloatOrNull()?.let { v -> onChange(settings.copy(retractSpeed = v.coerceIn(10f, 120f))) }
                    },
                    label = { Text(if (isCs) "Retr. mm/s" else "Retract spd", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = zHopStr,
                    onValueChange = {
                        zHopStr = it
                        it.replace(',', '.').toFloatOrNull()?.let { v -> onChange(settings.copy(zHop = v.coerceIn(0f, 3f))) }
                    },
                    label = { Text("Z-Hop mm", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        AndroidSlicerCategory.SUPPORT -> {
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
                    label = { Text(if (isCs) "Normální" else "Normal") }
                )
                FilterChip(
                    selected = settings.supportEnabled && settings.supportType == "tree",
                    onClick = { onChange(settings.copy(supportEnabled = true, supportType = "tree")) },
                    label = { Text(if (isCs) "Stromové" else "Tree") }
                )
                FilterChip(
                    selected = settings.supportOnBuildPlateOnly,
                    onClick = { onChange(settings.copy(supportOnBuildPlateOnly = !settings.supportOnBuildPlateOnly)) },
                    label = { Text(if (isCs) "Jen z podložky" else "Build plate only") }
                )
            }
            var angleStr by remember(settings.supportAngle) { mutableStateOf(settings.supportAngle.toInt().toString()) }
            var intStr by remember(settings.supportInterfaceTopLayers) { mutableStateOf(settings.supportInterfaceTopLayers.toString()) }
            var brimStr by remember(settings.brimWidth) { mutableStateOf(settings.brimWidth.toString()) }
            var skirtStr by remember(settings.skirtLoops) { mutableStateOf(settings.skirtLoops.toString()) }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = angleStr,
                    onValueChange = {
                        angleStr = it.filter { c -> c.isDigit() }
                        angleStr.toFloatOrNull()?.let { v -> onChange(settings.copy(supportAngle = v.coerceIn(10f, 80f))) }
                    },
                    label = { Text(if (isCs) "Úhel °" else "Angle °", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = intStr,
                    onValueChange = {
                        intStr = it.filter { c -> c.isDigit() }
                        intStr.toIntOrNull()?.let { v -> onChange(settings.copy(supportInterfaceTopLayers = v.coerceIn(0, 8))) }
                    },
                    label = { Text("Interface", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = brimStr,
                    onValueChange = {
                        brimStr = it
                        it.replace(',', '.').toFloatOrNull()?.let { v -> onChange(settings.copy(brimWidth = v.coerceIn(0f, 30f))) }
                    },
                    label = { Text("Brim mm", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = skirtStr,
                    onValueChange = {
                        skirtStr = it.filter { c -> c.isDigit() }
                        skirtStr.toIntOrNull()?.let { v -> onChange(settings.copy(skirtLoops = v.coerceIn(0, 10))) }
                    },
                    label = { Text("Skirt", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("auto" to "Brim: Auto", "outer_only" to "Outer", "inner_only" to "Inner", "no_brim" to "None").forEach { (bt, lbl) ->
                    FilterChip(
                        selected = settings.brimType == bt,
                        onClick = { onChange(settings.copy(brimType = bt)) },
                        label = { Text(lbl) }
                    )
                }
            }
        }

        AndroidSlicerCategory.MULTI -> {
            FilterChip(
                selected = settings.wipeTowerEnabled,
                onClick = { onChange(settings.copy(wipeTowerEnabled = !settings.wipeTowerEnabled)) },
                label = {
                    Text(
                        if (isCs) "Čisticí věž (${if (multiExtruderActive) "aktivní" else "vypnuto pro 1 filament"})"
                        else "Wipe Tower (${if (multiExtruderActive) "active" else "single filament"})"
                    )
                }
            )
            var wipeWStr by remember(settings.wipeTowerWidth) { mutableStateOf(settings.wipeTowerWidth.toInt().toString()) }
            var flushStr by remember(settings.flushMultiplier) { mutableStateOf(settings.flushMultiplier.toString()) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = wipeWStr,
                    onValueChange = {
                        wipeWStr = it.filter { c -> c.isDigit() }
                        wipeWStr.toFloatOrNull()?.let { v -> onChange(settings.copy(wipeTowerWidth = v.coerceIn(25f, 80f))) }
                    },
                    label = { Text(if (isCs) "Šířka věže mm" else "Tower width mm", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = flushStr,
                    onValueChange = {
                        flushStr = it
                        it.replace(',', '.').toFloatOrNull()?.let { v -> onChange(settings.copy(flushMultiplier = v.coerceIn(0.2f, 3f))) }
                    },
                    label = { Text("Flush multiplier", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        AndroidSlicerCategory.GCODE -> {
            FilterChip(
                selected = settings.labelObjects,
                onClick = { onChange(settings.copy(labelObjects = !settings.labelObjects)) },
                label = { Text("Exclude Object (label_objects)") }
            )
            OutlinedTextField(
                value = settings.startGcodeTemplate,
                onValueChange = { onChange(settings.copy(startGcodeTemplate = it)) },
                label = { Text("Start G-code (volitelný přepis)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = settings.endGcodeTemplate,
                onValueChange = { onChange(settings.copy(endGcodeTemplate = it)) },
                label = { Text("End G-code (volitelný přepis)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = settings.changeFilamentGcode,
                onValueChange = { onChange(settings.copy(changeFilamentGcode = it)) },
                label = { Text("Change Filament G-code (volitelný)") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
