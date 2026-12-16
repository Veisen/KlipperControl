package cz.klipper.klippercontrol

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import cz.klipper.klippercontrol.slicer.FilamentSyncSource
import cz.klipper.klippercontrol.slicer.KlipperAceSlotSnapshot
import cz.klipper.klippercontrol.slicer.KlipperPrinterSnapshot
import cz.klipper.klippercontrol.slicer.KlipperToolheadSnapshot
import cz.klipper.klippercontrol.slicer.LocalSlicerOverlayDelegate
import cz.klipper.klippercontrol.slicer.LocalSlicerStrings
import cz.klipper.klippercontrol.slicer.OrcaEmbeddedHost
import cz.klipper.klippercontrol.slicer.OrcaKlipperBridge
import cz.klipper.klippercontrol.slicer.OrcaKlipperSync
import cz.klipper.klippercontrol.slicer.QuickSliceScreen
import cz.klipper.klippercontrol.slicer.SlicerAlertDialog
import cz.klipper.klippercontrol.slicer.SlicerOverlayDelegate
import cz.klipper.klippercontrol.slicer.SlicerStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.orcaport.mobile.engine.jobj
import org.orcaport.mobile.ui.MainScreen
import org.orcaport.mobile.ui.OrcaTheme
import org.orcaport.mobile.ui.Tr

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val PREF_SLICER_MODE = "slicer_ui_mode"
private const val MODE_QUICK = "quick"
private const val MODE_FULL = "full"

private fun Long?.toHexColorOrNull(): String? =
    this?.let { String.format("#%06X", it and 0xFFFFFFL) }

private fun AppStrings.toSlicerStrings(): SlicerStrings = SlicerStrings(
    modeQuick = slicerModeQuick,
    modeFull = slicerModeFull,
    headsCountFmt = slicerHeadsCountFmt,
    syncBtn = slicerSyncBtn,
    syncAceBtn = slicerSyncAceBtn,
    syncHeadsBtn = slicerSyncHeadsBtn,
    syncAceHeadsBtn = slicerSyncAceHeadsBtn,
    syncHeadsOnlyBtn = slicerSyncHeadsOnlyBtn,
    syncDesc = slicerSyncDesc,
    gcodeReadError = slicerGcodeReadError,
    quickStartupTitle = slicerQuickStartupTitle,
    fullStartupTitle = slicerFullStartupTitle,
    prepareTab = slicerPrepareTab,
    previewTab = slicerPreviewTab,
    addModel = slicerAddModel,
    arrange = slicerArrange,
    autoOrient = slicerAutoOrient,
    clearPlate = slicerClearPlate,
    centerView = slicerCenterView,
    dropModelHint = slicerDropModelHint,
    chooseModelBtn = slicerChooseModelBtn,
    layerProgressFmt = slicerLayerProgressFmt,
    firstSetupTitle = slicerFirstSetupTitle,
    firstSetupDesc = slicerFirstSetupDesc,
    createFromKlipper = slicerCreateFromKlipper,
    openWizard = slicerOpenWizard,
    resultTitle = slicerResultTitle,
    errorTitle = slicerErrorTitle,
    printerTitle = slicerPrinterTitle,
    syncHostBtn = slicerSyncHostBtn,
    bedBtn = slicerBedBtn,
    selectPrinter = slicerSelectPrinter,
    nozzleFmt = slicerNozzleFmt,
    editBtn = slicerEditBtn,
    createPrinterFromKlipper = slicerCreatePrinterFromKlipper,
    filamentsTitleFmt = slicerFilamentsTitleFmt,
    slotEmptyFmt = slicerSlotEmptyFmt,
    filamentSlotFmt = slicerFilamentSlotFmt,
    quickSettingsTitle = slicerQuickSettingsTitle,
    allSettingsBtn = slicerAllSettingsBtn,
    processProfileHint = slicerProcessProfileHint,
    layerHeight = slicerLayerHeight,
    infillDensity = slicerInfillDensity,
    wallLoops = slicerWallLoops,
    supports = slicerSupports,
    enabledLabel = slicerEnabledLabel,
    disabledLabel = slicerDisabledLabel,
    supportType = slicerSupportType,
    brim = slicerBrim,
    slicingProgress = slicerSlicingProgress,
    cancelBtn = slicerCancelBtn,
    previewBtn = slicerPreviewBtn,
    resliceBtn = slicerResliceBtn,
    sliceBtn = slicerSliceBtn,
    uploadBtn = slicerUploadBtn,
    printBtn = slicerPrintBtn,
    sliceAndPrintBtn = slicerSliceAndPrintBtn,
    exportGcodeBtn = slicerExportGcodeBtn,
    printTimeLabel = slicerPrintTimeLabel,
    filamentLabel = slicerFilamentLabel,
    printOnTargetFmt = slicerPrintOnTargetFmt,
    uploadToTargetFmt = slicerUploadToTargetFmt,
    uploadGcodeToKlipper = slicerUploadGcodeToKlipper,
    printOnKlipper = slicerPrintOnKlipper,
    deviceNoHost = slicerDeviceNoHost,
    syncToOrcaBtn = slicerSyncToOrcaBtn,
    syncPrinterFmt = slicerSyncPrinterFmt,
    openWebUiBtn = slicerOpenWebUiBtn,
    fillFromKlipperControl = slicerFillFromKlipperControl,
    customFromKlipper = slicerCustomFromKlipper,
    klipperBedNozzleFmt = slicerKlipperBedNozzleFmt,
    engineInitializing = slicerEngineInitializing,
    unpackingResources = slicerUnpackingResources,
    loadingProfiles = slicerLoadingProfiles,
    loadingModel = slicerLoadingModel,
    printerNotConnected = slicerPrinterNotConnected,
    exportingGcode = slicerExportingGcode,
    exportEmptyError = slicerExportEmptyError,
    uploadingAndPrinting = slicerUploadingAndPrinting,
    uploadingToKlipper = slicerUploadingToKlipper,
    sentAndStartedFmt = slicerSentAndStartedFmt,
    uploadedFmt = slicerUploadedFmt,
    uploadErrorFmt = slicerUploadErrorFmt,
    exportError = slicerExportError,
    syncErrorFmt = slicerSyncErrorFmt,
    unknownError = slicerUnknownError,
    syncedWithFmt = slicerSyncedWithFmt,
    noHostConfigured = slicerNoHostConfigured,
    hostCannotSave = slicerHostCannotSave,
    hostSavedFmt = slicerHostSavedFmt,
    hostSyncFailedFmt = slicerHostSyncFailedFmt,
    noAceOrFilaments = slicerNoAceOrFilaments,
    aceActiveSyncedFmt = slicerAceActiveSyncedFmt,
    aceSlotsSyncedFmt = slicerAceSlotsSyncedFmt,
    extrudersSyncedFmt = slicerExtrudersSyncedFmt,
    invalidBedSize = slicerInvalidBedSize,
    bedSizeAppliedFmt = slicerBedSizeAppliedFmt,
    bedSizeFailedFmt = slicerBedSizeFailedFmt
)

private fun buildSnapshot(
    profile: PrinterProfile?,
    state: PrinterState
): KlipperPrinterSnapshot {
    val moonrakerUrl = profile?.effectiveEndpoint().orEmpty()
    val webUiUrl = when {
        profile == null -> ""
        profile.useRemote && profile.remoteUrl.isNotBlank() -> profile.effectiveEndpoint()
        profile.host.isNotBlank() -> {
            val clean = profile.host
                .removePrefix("http://")
                .removePrefix("https://")
                .trim()
                .trimEnd('/')
            if (clean.isBlank()) "" else "http://$clean"
        }
        else -> moonrakerUrl
    }

    var globalIdx = 0
    val aceSnapshots = buildList {
        for (unit in state.aceUnitStates) {
            for (slot in unit.slots) {
                add(
                    KlipperAceSlotSnapshot(
                        globalIndex = globalIdx++,
                        unitIndex = unit.index,
                        slotIndex = slot.index,
                        unitLabel = unit.label,
                        status = slot.status,
                        material = slot.material,
                        subType = slot.subType,
                        brand = slot.brand,
                        colorHex = slot.colorHex.toHexColorOrNull(),
                        temp = slot.temp
                    )
                )
            }
        }
    }

    val toolheadSnapshots = state.toolheads.map { th ->
        KlipperToolheadSnapshot(
            index = th.index,
            label = th.label,
            material = th.filamentMaterial.orEmpty(),
            subType = th.filamentSubType.orEmpty(),
            vendor = th.filamentVendor.orEmpty(),
            colorHex = th.filamentColorHex.toHexColorOrNull(),
            temp = th.filamentTemp,
            loaded = th.filamentLoaded == true,
            aceIndex = th.aceIndex,
            aceSlot = th.aceSlot,
            feeder = th.feeder || (state.multiAce.headFeederMap[th.index] == true),
            manual = th.manual || (th.index in state.multiAce.headManualList),
            channelState = th.channelState
        )
    }

    val activeExtruderIdx = state.toolheads.indexOfFirst { it.objectName == state.activeExtruder }.coerceAtLeast(0)

    return KlipperPrinterSnapshot(
        profileId = profile?.id.orEmpty(),
        name = profile?.name?.ifBlank { "Klipper" } ?: "Klipper",
        host = profile?.host.orEmpty(),
        port = profile?.port ?: "7125",
        moonrakerUrl = moonrakerUrl,
        webUiUrl = webUiUrl,
        apiKey = profile?.remoteToken.orEmpty(),
        useRemote = profile?.useRemote == true,
        connected = state.connected,
        bedMinX = state.bedMinX,
        bedMinY = state.bedMinY,
        bedMaxX = state.bedMaxX,
        bedMaxY = state.bedMaxY,
        bedMaxZ = state.bedMaxZ,
        nozzleDiameter = state.nozzleDiameter,
        activeExtruderIndex = activeExtruderIdx,
        activeAceGlobalSlot = state.multiAce.currentIndex,
        multiAceMode = state.multiAce.mode,
        hasFeederMap = state.multiAce.headFeederMap.isNotEmpty(),
        toolheads = toolheadSnapshots,
        aceSlots = aceSnapshots
    )
}

private data class PendingAndroidPreflight(
    val profile: PrinterProfile,
    val prepared: PreflightPrepared.PickerRequired,
    val startPrint: Boolean,
    val onDone: (ok: Boolean, err: String?) -> Unit
)

@Composable
fun SlicerTab(
    moonraker: MoonrakerClient,
    printerState: PrinterState,
    activeProfile: PrinterProfile?,
    multiacePreflight: Boolean = false,
    multiaceSelect: String = "auto",
    multiaceTolerance: String = "exact",
    onPickPrinterModel: (() -> Unit)? = null,
    onPrintStarted: () -> Unit
) {
    val context = LocalContext.current
    val isCarSurface = LocalIsCarSurface.current
    val activity = remember(context) { context.findActivity() }
    if (!isCarSurface && activity == null) return
    val orcaState = remember { OrcaEmbeddedHost.getOrCreateState(context) }
    val hostScheme = MaterialTheme.colorScheme
    val dark = remember(hostScheme) { hostScheme.background.luminance() < 0.5f }
    val appStrings = LocalStrings.current
    val configuration = LocalConfiguration.current
    val slicerStrings = remember(appStrings) { appStrings.toSlicerStrings() }
    SideEffect { OrcaKlipperBridge.strings = slicerStrings }

    val prefs = remember(context) { context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE) }
    val savedLang = remember(appStrings, configuration) {
        prefs.getString("lang", AppLanguage.AUTO.code) ?: AppLanguage.AUTO.code
    }

    LaunchedEffect(savedLang, configuration) {
        Tr.setLanguage(savedLang)
    }
    var slicerMode by remember {
        mutableStateOf(prefs.getString(PREF_SLICER_MODE, MODE_QUICK) ?: MODE_QUICK)
    }
    val effectiveMode = if (isCarSurface) MODE_QUICK else slicerMode
    val carOverlayHost = LocalCarOverlayHost.current
    val slicerOverlayDelegate = remember(carOverlayHost) {
        carOverlayHost?.let { host ->
            object : SlicerOverlayDelegate {
                override fun upsert(id: Any, onDismiss: () -> Unit, content: @Composable () -> Unit) {
                    host.upsert(id, onDismiss, content)
                }

                override fun remove(id: Any) {
                    host.remove(id)
                }
            }
        }
    }

    val snapshot = remember(
        activeProfile,
        printerState.connected,
        printerState.bedMinX,
        printerState.bedMinY,
        printerState.bedMaxX,
        printerState.bedMaxY,
        printerState.bedMaxZ,
        printerState.nozzleDiameter,
        printerState.activeExtruder,
        printerState.toolheads,
        printerState.aceUnitStates,
        printerState.multiAce.currentIndex,
        printerState.multiAce.mode,
        printerState.multiAce.headFeederMap,
        printerState.multiAce.headManualList
    ) {
        buildSnapshot(activeProfile, printerState)
    }

    var pendingPicker by remember { mutableStateOf<PendingAndroidPreflight?>(null) }

    DisposableEffect(Unit) {
        OrcaKlipperBridge.embeddedMode = true
        onDispose {
            OrcaKlipperBridge.embeddedMode = false
        }
    }

    LaunchedEffect(
        snapshot,
        moonraker,
        onPrintStarted,
        activeProfile,
        multiacePreflight,
        multiaceSelect,
        multiaceTolerance
    ) {
        OrcaKlipperBridge.activePrinterName = snapshot.name
        OrcaKlipperBridge.isConnected = snapshot.connected
        OrcaKlipperBridge.printerSnapshot = snapshot
        OrcaKlipperBridge.onPrintStarted = onPrintStarted
        OrcaKlipperBridge.sendGcodeToKlipper = { file, startPrint, onDone ->
            orcaState.scope.launch(Dispatchers.IO) {
                try {
                    val bytes = file.readBytes()
                    val prof = activeProfile
                    if (prof != null && !prof.isSnapmakerCloud && MultiAcePreflight.enabled(multiacePreflight, snapshot.multiAceMode)) {
                        withContext(Dispatchers.Main) {
                            orcaState.progress = appStrings.preflightChecking
                        }
                        val prepared = MultiAcePreflight.prepare(
                            profile = prof,
                            originalFilename = file.name,
                            gcodeBytes = bytes,
                            selectMode = multiaceSelect,
                            tolerance = multiaceTolerance
                        )
                        when (prepared) {
                            is PreflightPrepared.PickerRequired -> {
                                withContext(Dispatchers.Main) {
                                    orcaState.progress = null
                                    pendingPicker = PendingAndroidPreflight(prof, prepared, startPrint, onDone)
                                }
                            }
                            is PreflightPrepared.Ready -> {
                                runAndroidPreflightExecuteAndUpload(
                                    profile = prof,
                                    prepared = prepared,
                                    assignment = prepared.assignment,
                                    planName = prepared.planName,
                                    startPrint = startPrint,
                                    moonraker = moonraker,
                                    orcaState = orcaState,
                                    appStrings = appStrings,
                                    onDone = onDone
                                )
                            }
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            moonraker.uploadFileBytes("gcodes", file.name, bytes, startPrint, onDone)
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        onDone(false, e.message ?: OrcaKlipperBridge.strings.gcodeReadError)
                    }
                }
            }
        }
    }

    LaunchedEffect(printerState.connected) {
        if (printerState.connected) {
            moonraker.refreshAceState()
        }
    }

    LaunchedEffect(orcaState.ready, snapshot.hostSyncKey) {
        if (!orcaState.ready) return@LaunchedEffect
        if (snapshot.moonrakerUrl.isNotBlank() && OrcaKlipperBridge.lastSyncedHostKey != snapshot.hostSyncKey) {
            OrcaKlipperSync.syncAllAsync(
                state = orcaState,
                snapshot = snapshot,
                includeHost = true,
                includeFilaments = false,
                showToast = false
            )
        }
    }

    val filamentSig = remember(snapshot) { OrcaKlipperSync.buildFilamentSignature(snapshot) }
    LaunchedEffect(orcaState.ready, snapshot.connected, filamentSig) {
        if (!orcaState.ready || !snapshot.connected || orcaState.slicing) return@LaunchedEffect
        val hasAceData = snapshot.aceSlots.any { OrcaKlipperSync.hasRealAceData(it) }
        val hasExternalHeadsData = hasAceData && OrcaKlipperSync.externalHeadsForSnapshot(snapshot).isNotEmpty()
        val hasMaterialData = hasAceData ||
            snapshot.toolheads.any { it.material.isNotBlank() || it.loaded }
        val sameProfileSynced = OrcaKlipperBridge.lastAutoFilamentKey.startsWith("${snapshot.profileId}|")
        val needsSync = OrcaKlipperBridge.lastAutoFilamentKey.isEmpty() ||
            !sameProfileSynced ||
            (hasAceData && !OrcaKlipperBridge.lastAutoSyncedHadAce) ||
            (hasExternalHeadsData && !OrcaKlipperBridge.lastAutoSyncedHadExternalHeads)
        if (hasMaterialData && needsSync) {
            OrcaKlipperSync.syncAllAsync(
                state = orcaState,
                snapshot = snapshot,
                includeHost = false,
                includeFilaments = true,
                showToast = false
            )
        }
    }

    LaunchedEffect(orcaState.ready) {
        if (orcaState.ready) {
            if (orcaState.pendingOpen.isNotEmpty()) {
                val uris = orcaState.pendingOpen.toList()
                orcaState.pendingOpen.clear()
                orcaState.importUris(context, uris)
            }
            OrcaEmbeddedHost.flushPendingLocalFiles(context)
        }
    }

    LaunchedEffect(dark, orcaState.ready) {
        if (orcaState.ready) {
            orcaState.call("app.appearance", jobj("dark" to dark)) {
                orcaState.redraw()
            }
        }
    }

    CompositionLocalProvider(
        LocalSlicerStrings provides slicerStrings,
        LocalSlicerOverlayDelegate provides slicerOverlayDelegate
    ) {
        OrcaTheme(hostColorScheme = hostScheme) {
            Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                SlicerIntegrationHeader(
                    mode = effectiveMode,
                    showModeSwitch = !isCarSurface,
                    snapshot = snapshot,
                    orcaReady = orcaState.ready,
                    syncBusy = OrcaKlipperBridge.syncBusy,
                    strings = slicerStrings,
                    onModeChange = { next ->
                        slicerMode = next
                        prefs.edit { putString(PREF_SLICER_MODE, next) }
                    },
                    onSyncClick = {
                        moonraker.refreshAceState()
                        OrcaKlipperSync.syncAllAsync(
                            state = orcaState,
                            snapshot = snapshot,
                            includeHost = true,
                            includeFilaments = true,
                            showToast = true,
                            filamentSource = FilamentSyncSource.AUTO
                        )
                    },
                    onSyncHeadsClick = {
                        OrcaKlipperSync.syncAllAsync(
                            state = orcaState,
                            snapshot = snapshot,
                            includeHost = true,
                            includeFilaments = true,
                            showToast = true,
                            filamentSource = FilamentSyncSource.HEADS
                        )
                    }
                )

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (effectiveMode == MODE_QUICK || activity == null) {
                        QuickSliceScreen(
                            app = orcaState,
                            carMode = isCarSurface,
                            onPickPrinterModel = onPickPrinterModel
                        )
                    } else {
                        MainScreen(app = orcaState, activity = activity)
                    }
                }

                pendingPicker?.let { session ->
                    MultiAcePreflightDialog(
                        picker = session.prepared.picker,
                        startPrint = session.startPrint,
                        strings = appStrings,
                        onCancel = {
                            pendingPicker = null
                            session.onDone(false, appStrings.cancel)
                        },
                        onConfirm = { rawMap, chosenPlan ->
                            pendingPicker = null
                            orcaState.scope.launch(Dispatchers.IO) {
                                try {
                                    val (assignment, plan) = MultiAcePreflight.validateUserAssignment(
                                        prepared = session.prepared,
                                        rawAssignment = rawMap,
                                        chosenPlan = chosenPlan
                                    )
                                    runAndroidPreflightExecuteAndUpload(
                                        profile = session.profile,
                                        prepared = session.prepared,
                                        assignment = assignment,
                                        planName = plan,
                                        startPrint = session.startPrint,
                                        moonraker = moonraker,
                                        orcaState = orcaState,
                                        appStrings = appStrings,
                                        onDone = session.onDone
                                    )
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) {
                                        session.onDone(false, e.message ?: appStrings.slicerUnknownError)
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

private suspend fun runAndroidPreflightExecuteAndUpload(
    profile: PrinterProfile,
    prepared: PreflightPrepared,
    assignment: Map<String, Any>,
    planName: String,
    startPrint: Boolean,
    moonraker: MoonrakerClient,
    orcaState: org.orcaport.mobile.AppState,
    appStrings: AppStrings,
    onDone: (ok: Boolean, err: String?) -> Unit
) {
    val busyNow = moonraker.state.value.printState
    if (startPrint && (busyNow == "printing" || busyNow == "paused")) {
        withContext(Dispatchers.Main) {
            onDone(false, "Printer is busy ($busyNow)")
        }
        return
    }
    withContext(Dispatchers.Main) {
        orcaState.progress = appStrings.preflightProcessing
    }
    val exec = MultiAcePreflight.executePrint(prepared, assignment, planName)
    withContext(Dispatchers.Main) {
        orcaState.progress = if (startPrint) appStrings.slicerUploadingAndPrinting else appStrings.slicerUploadingToKlipper
        moonraker.uploadFileBytes(
            root = "gcodes",
            path = exec.preparedFilename,
            bytes = exec.rewrittenBytes,
            startPrint = false
        ) { ok, err ->
            if (!ok) {
                onDone(false, err)
            } else if (!startPrint) {
                onDone(true, null)
            } else {
                orcaState.scope.launch(Dispatchers.IO) {
                    try {
                        MultiAcePreflight.revalidate(profile, exec.origin, exec.liveCanonicalKey)
                        withContext(Dispatchers.Main) {
                            val busyAfter = moonraker.state.value.printState
                            if (busyAfter == "printing" || busyAfter == "paused") {
                                onDone(false, "Printer became busy ($busyAfter)")
                            } else {
                                moonraker.sendGcode(exec.resetMapScript)
                                moonraker.startPrint(exec.preparedFilename)
                                onDone(true, null)
                            }
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            onDone(false, e.message ?: appStrings.slicerUnknownError)
                        }
                    }
                }
            }
        }
    }
}

private fun parsePickerColor(hex: String?): Color? {
    val clean = hex?.trim()?.removePrefix("#").orEmpty()
    if (clean.length != 6) return null
    return runCatching { Color(0xFF000000L or clean.toLong(16)) }.getOrNull()
}

private fun formatTargetLabel(mode: String, t: PreflightTargetRow): String {
    val loc = if (mode == "multi") {
        "ACE ${(t.ace ?: 0) + 1} S${(t.slot ?: 0) + 1}"
    } else if (t.kind == "pin") {
        "Feeder T${t.head + 1}"
    } else {
        "MMU ${(t.ace ?: 0) + 1} S${(t.slot ?: 0) + 1} (T${t.head + 1})"
    }
    val loaded = if (t.loaded) " ★" else ""
    val mat = t.material.ifBlank { "?" }
    val col = if (t.color.isNotBlank()) " ${t.color}" else ""
    val nm = if (t.name.isNotBlank()) " · ${t.name}" else ""
    return "$loc$loaded — $mat$col$nm"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiAcePreflightDialog(
    picker: PreflightPickerModel,
    startPrint: Boolean,
    strings: AppStrings,
    onCancel: () -> Unit,
    onConfirm: (assignment: Map<String, String>, plan: String) -> Unit
) {
    var activePlan by remember(picker) { mutableStateOf(picker.defaultPlan) }
    val picked = remember(picker) {
        mutableStateMapOf<String, String>().apply {
            picker.defaults.forEach { (k, v) -> put(k, v) }
        }
    }
    val targetById = remember(picker) { picker.targets.associateBy { it.id } }
    val allPicked = picker.filaments.all { !picked[it.t.toString()].isNullOrBlank() }
    val maxDialogHeight = if (LocalIsCarSurface.current) 240.dp else 420.dp

    SlicerAlertDialog(
        onDismissRequest = onCancel,
        title = {
            Column {
                Text(strings.multiacePreflightTitle, fontWeight = FontWeight.Bold)
                if (picker.filename.isNotBlank()) {
                    Text(
                        picker.filename,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = maxDialogHeight),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (picker.plans.size > 1) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        picker.plans.forEach { pl ->
                            val planLabel = when (pl.id) {
                                "loadout" -> strings.preflightPlanLoadout
                                "optimize" -> strings.preflightPlanOptimize
                                "layer" -> strings.preflightPlanLayer
                                "color" -> strings.preflightPlanColor
                                else -> pl.label
                            }
                            FilterChip(
                                selected = activePlan == pl.id,
                                onClick = {
                                    activePlan = pl.id
                                    pl.mapping.forEach { (k, v) -> picked[k] = v }
                                },
                                label = { Text(planLabel, maxLines = 1) }
                            )
                        }
                    }
                }

                if (picker.reason.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = picker.reason,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(picker.filaments, key = { it.t }) { f ->
                        val curId = picked[f.t.toString()].orEmpty()
                        val target = targetById[curId]
                        var expanded by remember(f.t) { mutableStateOf(false) }

                        val warnings = buildList {
                            if (target != null) {
                                if (f.material.isNotBlank() && target.material.isNotBlank() &&
                                    !f.material.equals(target.material, ignoreCase = true)
                                ) {
                                    add("${f.material} ≠ ${target.material}")
                                }
                                if (f.nozzle != null && target.nozzle != null &&
                                    kotlin.math.abs(f.nozzle - target.nozzle) > 1e-4
                                ) {
                                    add("${f.nozzle} mm ≠ ${target.nozzle} mm")
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val filColor = parsePickerColor(f.hex) ?: Color.Gray
                                    val textOnFil = if (filColor.luminance() > 0.55f) Color.Black else Color.White
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(filColor)
                                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "${f.t + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = textOnFil
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = listOf(f.material.ifBlank { "?" }, f.name.ifBlank { f.hex }).filter { it.isNotBlank() }.joinToString(" "),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = "T${f.t + 1}" + (f.nozzle?.let { " · $it mm" } ?: "")
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { expanded = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        val tColor = parsePickerColor(target?.color)
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(tColor ?: Color.Transparent)
                                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = target?.let { formatTargetLabel(picker.mode, it) } ?: "-- ${strings.preflightSlot} --",
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                    }
                                    DropdownMenu(
                                        expanded = expanded,
                                        onDismissRequest = { expanded = false }
                                    ) {
                                        picker.targets.forEach { opt ->
                                            val optColor = parsePickerColor(opt.color)
                                            DropdownMenuItem(
                                                text = {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(12.dp)
                                                                .clip(CircleShape)
                                                                .background(optColor ?: Color.Gray)
                                                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                                        )
                                                        Text(
                                                            formatTargetLabel(picker.mode, opt),
                                                            style = MaterialTheme.typography.bodySmall
                                                        )
                                                    }
                                                },
                                                onClick = {
                                                    picked[f.t.toString()] = opt.id
                                                    expanded = false
                                                }
                                            )
                                        }
                                    }
                                }

                                if (warnings.isNotEmpty()) {
                                    Text(
                                        text = "⚠ ${warnings.joinToString(" · ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = allPicked,
                onClick = { onConfirm(picked.toMap(), activePlan) }
            ) {
                Text(if (startPrint) strings.preflightApplyAndPrint else strings.slicerUploadBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
private fun SlicerIntegrationHeader(
    mode: String,
    showModeSwitch: Boolean = true,
    snapshot: KlipperPrinterSnapshot,
    orcaReady: Boolean,
    syncBusy: Boolean,
    strings: SlicerStrings,
    onModeChange: (String) -> Unit,
    onSyncClick: () -> Unit,
    onSyncHeadsClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = cs.surface,
        tonalElevation = 2.dp
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showModeSwitch) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(cs.surfaceVariant)
                            .border(1.dp, cs.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                            .padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val modes = listOf(MODE_QUICK to strings.modeQuick, MODE_FULL to strings.modeFull)
                        for ((key, label) in modes) {
                            val selected = mode == key
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (selected) cs.primary else Color.Transparent)
                                    .clickable { onModeChange(key) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (snapshot.connected) cs.secondary else cs.onSurfaceVariant.copy(alpha = 0.45f))
                    )
                    val badge = buildString {
                        append(snapshot.name)
                        if (snapshot.aceSlots.isNotEmpty() && snapshot.toolheads.size > 1) {
                            append(" • ACE ${snapshot.aceSlots.size}× / ${strings.headsCountFmt.format(snapshot.toolheads.size)}")
                        } else if (snapshot.aceSlots.isNotEmpty()) {
                            append(" • ACE ${snapshot.aceSlots.size}×")
                        } else if (snapshot.toolheads.size > 1) {
                            append(" • ")
                            append(strings.headsCountFmt.format(snapshot.toolheads.size))
                        }
                    }
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (snapshot.aceSlots.isNotEmpty() && snapshot.toolheads.size > 1) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(cs.surfaceVariant)
                            .border(1.dp, cs.outlineVariant, RoundedCornerShape(14.dp))
                            .clickable(enabled = orcaReady && !syncBusy, onClick = onSyncHeadsClick)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.syncHeadsOnlyBtn,
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurface,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.primaryContainer.copy(alpha = 0.55f))
                        .border(1.dp, cs.primary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .clickable(enabled = orcaReady && !syncBusy, onClick = onSyncClick)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (syncBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = cs.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = strings.syncDesc,
                            tint = cs.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = when {
                            snapshot.aceSlots.isNotEmpty() && snapshot.toolheads.size > 1 -> strings.syncAceHeadsBtn
                            snapshot.aceSlots.isNotEmpty() -> strings.syncAceBtn
                            else -> strings.syncBtn
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
fun SlicerDialog(
    moonraker: MoonrakerClient,
    printerState: PrinterState = PrinterState(),
    activeProfile: PrinterProfile? = null,
    onDismiss: () -> Unit,
    onPrintStarted: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler { onDismiss() }
        SlicerTab(
            moonraker = moonraker,
            printerState = printerState,
            activeProfile = activeProfile,
            onPrintStarted = onPrintStarted
        )
    }
}
