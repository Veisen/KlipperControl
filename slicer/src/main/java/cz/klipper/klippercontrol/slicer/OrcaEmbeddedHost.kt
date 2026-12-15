package cz.klipper.klippercontrol.slicer

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.orcaport.mobile.AppState
import org.orcaport.mobile.MainTab
import org.orcaport.mobile.engine.Native
import org.orcaport.mobile.engine.jobj
import org.orcaport.mobile.ui.onKeyBeforeFocus
import org.orcaport.mobile.ui.onShortcutKey
import java.io.File

data class KlipperToolheadSnapshot(
    val index: Int,
    val label: String,
    val material: String,
    val subType: String,
    val vendor: String,
    val colorHex: String?,
    val temp: Int?,
    val loaded: Boolean,
    val aceIndex: Int? = null,
    val aceSlot: Int? = null,
    val feeder: Boolean = false,
    val manual: Boolean = false,
    val channelState: String = ""
)

data class KlipperAceSlotSnapshot(
    val globalIndex: Int,
    val unitIndex: Int,
    val slotIndex: Int,
    val unitLabel: String,
    val status: String,
    val material: String,
    val subType: String,
    val brand: String,
    val colorHex: String?,
    val temp: Int?
)

data class KlipperPrinterSnapshot(
    val profileId: String = "",
    val name: String = "Klipper",
    val host: String = "",
    val port: String = "7125",
    val moonrakerUrl: String = "",
    val webUiUrl: String = "",
    val apiKey: String = "",
    val useRemote: Boolean = false,
    val connected: Boolean = false,
    val bedMinX: Float = 0f,
    val bedMinY: Float = 0f,
    val bedMaxX: Float = 270f,
    val bedMaxY: Float = 270f,
    val bedMaxZ: Float = 250f,
    val nozzleDiameter: Double = 0.4,
    val activeExtruderIndex: Int = 0,
    val activeAceGlobalSlot: Int? = null,
    val multiAceMode: String = "",
    val hasFeederMap: Boolean = false,
    val toolheads: List<KlipperToolheadSnapshot> = emptyList(),
    val aceSlots: List<KlipperAceSlotSnapshot> = emptyList()
) {
    val bedWidthMm: Float get() = (bedMaxX - bedMinX).takeIf { it > 10f } ?: 250f
    val bedDepthMm: Float get() = (bedMaxY - bedMinY).takeIf { it > 10f } ?: 250f
    val hostSyncKey: String get() = "$profileId|$moonrakerUrl|$webUiUrl|$apiKey"
}

object OrcaKlipperBridge {
    var activePrinterName by mutableStateOf("Klipper")
    var isConnected by mutableStateOf(false)
    var embeddedMode by mutableStateOf(false)
    var printerSnapshot by mutableStateOf<KlipperPrinterSnapshot?>(null)
    var syncBusy by mutableStateOf(false)
    var lastSyncSummary by mutableStateOf<String?>(null)
    var lastSyncedHostKey by mutableStateOf("")
    var lastAutoFilamentKey by mutableStateOf("")
    var lastAutoSyncedHadAce by mutableStateOf(false)
    var lastAutoSyncedHadExternalHeads by mutableStateOf(false)
    var strings by mutableStateOf(SlicerStrings())
    var sendGcodeToKlipper: ((file: File, startPrint: Boolean, onDone: (ok: Boolean, err: String?) -> Unit) -> Unit)? by mutableStateOf(null)
    var onPrintStarted: (() -> Unit)? = null
}

@Composable
fun RegisterOrcaDocumentLaunchers(app: AppState) {
    val ctx = LocalContext.current
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) app.importUris(ctx, uris)
    }
    var pendingSave by remember { mutableStateOf<((Uri) -> Unit)?>(null) }
    val creator = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val then = pendingSave
        pendingSave = null
        if (uri != null && then != null) then(uri) else app.saveCanceled?.invoke()
    }
    var pendingOpen by remember { mutableStateOf<((Uri) -> Unit)?>(null) }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val then = pendingOpen
        pendingOpen = null
        if (uri != null && then != null) then(uri)
    }
    var pendingFolder by remember { mutableStateOf<((Uri) -> Unit)?>(null) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val then = pendingFolder
        pendingFolder = null
        if (uri != null && then != null) then(uri)
    }
    var pendingMany by remember { mutableStateOf<((List<Uri>) -> Unit)?>(null) }
    val many = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val then = pendingMany
        pendingMany = null
        if (uris.isNotEmpty() && then != null) then(uris)
    }

    LaunchedEffect(app) {
        app.openDocuments = { then -> pendingMany = then; many.launch(arrayOf("*/*")) }
        app.openFolder = { then -> pendingFolder = then; folder.launch(null) }
        app.openImporter = { importer.launch(arrayOf("*/*")) }
        app.openDocument = { mimes, then -> pendingOpen = then; opener.launch(mimes) }
        app.saveDocument = { name, then -> pendingSave = then; creator.launch(name) }
    }
}

object OrcaEmbeddedHost {
    @Volatile
    private var appState: AppState? = null

    fun getOrCreateState(context: Context): AppState {
        appState?.let { return it }
        return synchronized(this) {
            appState ?: AppState(context.applicationContext).also { state ->
                appState = state
                startIfNeeded(context.applicationContext, state)
            }
        }
    }

    fun activeStateOrNull(): AppState? = appState

    fun startIfNeeded(context: Context, state: AppState) {
        if (!state.ready && state.startupError == null && !state.starting) {
            state.starting = true
            state.start(context.applicationContext)
        }
    }

    fun openUri(context: Context, uri: Uri) {
        val state = getOrCreateState(context)
        if (state.ready) {
            state.importUris(context, listOf(uri))
        } else {
            state.pendingOpen += uri
        }
    }

    fun handleKeyEvent(event: android.view.KeyEvent, isAcceptingText: Boolean, callSuper: () -> Boolean): Boolean {
        val app = appState ?: return callSuper()
        if (!app.ready || !OrcaKlipperBridge.embeddedMode) return callSuper()
        if (event.keyCode == android.view.KeyEvent.KEYCODE_SHIFT_LEFT || event.keyCode == android.view.KeyEvent.KEYCODE_SHIFT_RIGHT) {
            Native.vpShift(event.action == android.view.KeyEvent.ACTION_DOWN)
        }
        if (event.keyCode == android.view.KeyEvent.KEYCODE_CTRL_LEFT || event.keyCode == android.view.KeyEvent.KEYCODE_CTRL_RIGHT) {
            app.ctrlHeld = event.action == android.view.KeyEvent.ACTION_DOWN
        }
        if (!isAcceptingText) {
            return app.onShortcutKey(event) || callSuper()
        }
        if (app.onKeyBeforeFocus(event)) return true
        return callSuper() || app.onShortcutKey(event)
    }

    fun importLocalFile(context: Context, file: File) {
        val state = getOrCreateState(context)
        val str = OrcaKlipperBridge.strings
        if (!file.exists()) return
        state.scope.launch {
            if (!state.ready) {
                state.toast = str.engineInitializing
                return@launch
            }
            try {
                state.progress = str.loadingModel
                val paths = JSONArray().put(file.absolutePath)
                val names = JSONArray().put(file.name)
                val r = state.engine.obj("project.load", jobj("paths" to paths, "names" to names, "new_project" to false))
                if (!r.optBoolean("canceled")) {
                    state.project = r
                    state.tab = if (r.optBoolean("show_preview")) MainTab.Preview else MainTab.Prepare
                    state.presets = state.engine.obj("presets.state")
                }
            } catch (e: Exception) {
                state.toast = e.message
            } finally {
                state.progress = null
                state.redraw()
            }
        }
    }

    fun exportCurrentPlateAndSendToKlipper(state: AppState, startPrint: Boolean) {
        val str = OrcaKlipperBridge.strings
        val sender = OrcaKlipperBridge.sendGcodeToKlipper ?: run {
            state.toast = str.printerNotConnected
            return
        }
        val ctx = state.appContext ?: return
        state.scope.launch {
            state.progress = str.exportingGcode
            try {
                val plate = state.project.optInt("current_plate")
                val rawName = runCatching {
                    state.engine.call("slice.gcode_name", jobj("plate" to plate)) as? String
                }.getOrNull().orEmpty().ifBlank { "plate_${plate + 1}.gcode" }
                val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val exportDir = File(ctx.cacheDir, "klipper_export").apply { mkdirs() }
                val outFile = File(exportDir, safeName)
                if (outFile.exists()) outFile.delete()
                state.engine.call(
                    "slice.export_gcode",
                    jobj("plate" to plate, "path" to outFile.absolutePath, "name" to safeName)
                )
                if (!outFile.exists() || outFile.length() == 0L) {
                    state.progress = null
                    state.toast = str.exportEmptyError
                    return@launch
                }
                state.progress = if (startPrint) str.uploadingAndPrinting else str.uploadingToKlipper
                withContext(Dispatchers.Main) {
                    sender(outFile, startPrint) { ok, err ->
                        state.progress = null
                        if (ok) {
                            state.toast = if (startPrint) {
                                str.sentAndStartedFmt.replace("%s", safeName)
                            } else {
                                str.uploadedFmt.replace("%s", safeName)
                            }
                            if (startPrint) {
                                OrcaKlipperBridge.onPrintStarted?.invoke()
                            }
                        } else {
                            state.toast = str.uploadErrorFmt.replace("%s", err ?: str.unknownError)
                        }
                    }
                }
            } catch (e: Exception) {
                state.progress = null
                state.toast = e.message ?: str.exportError
            }
        }
    }
}
