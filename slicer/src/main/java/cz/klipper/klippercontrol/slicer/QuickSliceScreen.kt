package cz.klipper.klippercontrol.slicer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.orcaport.mobile.AppState
import org.orcaport.mobile.engine.Native
import org.orcaport.mobile.engine.jobj
import org.orcaport.mobile.prepare.FilamentSwatch
import org.orcaport.mobile.prepare.GLView
import org.orcaport.mobile.settings.ConfigState
import org.orcaport.mobile.settings.PresetPicker
import org.orcaport.mobile.settings.SettingsEditor
import org.orcaport.mobile.settings.parseColor
import org.orcaport.mobile.settings.strings
import org.orcaport.mobile.ui.*
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun QuickSliceScreen(
    app: AppState,
    carMode: Boolean = false,
    onPickPrinterModel: (() -> Unit)? = null
) {
    if (!app.ready) {
        QuickStartupView(app)
        return
    }
    if (!carMode) {
        RegisterOrcaDocumentLaunchers(app)
    } else if (onPickPrinterModel != null) {
        LaunchedEffect(app, onPickPrinterModel) {
            app.openImporter = { onPickPrinterModel() }
        }
    }

    val snap = OrcaKlipperBridge.printerSnapshot
    val plate = app.project.optInt("current_plate")
    val sliceResult = app.sliceResults[plate]
    val sliceDone = sliceResult?.optString("state") == "done"

    var previewMode by remember { mutableStateOf(false) }
    var pendingPrintAfterSlice by remember { mutableStateOf(false) }
    var showWizardModal by remember { mutableStateOf(false) }
    var quickConfig by remember { mutableStateOf<ConfigState?>(null) }
    var configBusy by remember { mutableStateOf(false) }

    fun reloadPrintConfig() {
        app.scope.launch {
            runCatching {
                quickConfig = ConfigState(app.engine.obj("config.get", jobj("type" to "print")))
            }
        }
    }

    fun setPrintOption(key: String, value: Any, index: Int? = null) {
        app.scope.launch {
            configBusy = true
            try {
                val args = jobj("type" to "print", "key" to key, "value" to value)
                if (index != null) args.put("index", index)
                quickConfig = ConfigState(app.engine.obj("config.set", args))
                app.presets = app.engine.obj("presets.state")
                app.redraw()
            } catch (e: Exception) {
                app.toast = e.message
                reloadPrintConfig()
            } finally {
                configBusy = false
            }
        }
    }

    LaunchedEffect(app.ready, app.presets) {
        if (app.ready) {
            reloadPrintConfig()
            app.call("device.state") { if (it is JSONObject) app.device = it }
        }
    }

    LaunchedEffect(previewMode, app.ready) {
        if (app.ready) {
            app.call("slice.preview_shown", jobj("shown" to previewMode))
        }
    }

    LaunchedEffect(app.slicing, sliceResult) {
        val st = sliceResult?.optString("state")
        if (!app.slicing && st == "done") {
            previewMode = true
            if (pendingPrintAfterSlice) {
                pendingPrintAfterSlice = false
                OrcaEmbeddedHost.exportCurrentPlateAndSendToKlipper(app, startPrint = true)
            }
        } else if (!app.slicing && (st == "error" || st == "canceled" || st == "empty")) {
            pendingPrintAfterSlice = false
        }
    }

    val asks by app.engine.host.asks.collectAsState()
    val isWide = LocalConfiguration.current.screenWidthDp >= 760

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (carMode) {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickViewportCard(
                        app = app,
                        previewMode = previewMode,
                        onPreviewModeChange = { previewMode = it },
                        modifier = Modifier.fillMaxWidth(),
                        carMode = true,
                        onPickPrinterModel = onPickPrinterModel
                    )
                    QuickControlsContent(
                        app = app,
                        snap = snap,
                        quickConfig = quickConfig,
                        configBusy = configBusy,
                        onSetOption = ::setPrintOption,
                        onOpenWizard = { showWizardModal = true; app.wizard = "models" }
                    )
                    Spacer(Modifier.height(4.dp))
                }
                QuickActionBar(
                    app = app,
                    previewMode = previewMode,
                    sliceDone = sliceDone,
                    pendingPrintAfterSlice = pendingPrintAfterSlice,
                    onPreviewModeChange = { previewMode = it },
                    onSlice = {
                        pendingPrintAfterSlice = false
                        app.slice(plate)
                    },
                    onSliceAndPrint = {
                        if (sliceDone) {
                            OrcaEmbeddedHost.exportCurrentPlateAndSendToKlipper(app, startPrint = true)
                        } else {
                            pendingPrintAfterSlice = true
                            app.slice(plate)
                        }
                    }
                )
            }
        } else if (isWide) {
            Row(Modifier.fillMaxSize()) {
                QuickViewportCard(
                    app = app,
                    previewMode = previewMode,
                    onPreviewModeChange = { previewMode = it },
                    modifier = Modifier
                        .weight(1.15f)
                        .fillMaxHeight()
                        .padding(10.dp),
                    carMode = carMode,
                    onPickPrinterModel = onPickPrinterModel
                )
                Column(
                    Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(top = 10.dp, end = 10.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickControlsContent(
                            app = app,
                            snap = snap,
                            quickConfig = quickConfig,
                            configBusy = configBusy,
                            onSetOption = ::setPrintOption,
                            onOpenWizard = { showWizardModal = true; app.wizard = "models" }
                        )
                    }
                    QuickActionBar(
                        app = app,
                        previewMode = previewMode,
                        sliceDone = sliceDone,
                        pendingPrintAfterSlice = pendingPrintAfterSlice,
                        onPreviewModeChange = { previewMode = it },
                        onSlice = {
                            pendingPrintAfterSlice = false
                            app.slice(plate)
                        },
                        onSliceAndPrint = {
                            if (sliceDone) {
                                OrcaEmbeddedHost.exportCurrentPlateAndSendToKlipper(app, startPrint = true)
                            } else {
                                pendingPrintAfterSlice = true
                                app.slice(plate)
                            }
                        }
                    )
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                QuickViewportCard(
                    app = app,
                    previewMode = previewMode,
                    onPreviewModeChange = { previewMode = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(256.dp)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    carMode = carMode,
                    onPickPrinterModel = onPickPrinterModel
                )
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickControlsContent(
                        app = app,
                        snap = snap,
                        quickConfig = quickConfig,
                        configBusy = configBusy,
                        onSetOption = ::setPrintOption,
                        onOpenWizard = { showWizardModal = true; app.wizard = "models" }
                    )
                    Spacer(Modifier.height(4.dp))
                }
                QuickActionBar(
                    app = app,
                    previewMode = previewMode,
                    sliceDone = sliceDone,
                    pendingPrintAfterSlice = pendingPrintAfterSlice,
                    onPreviewModeChange = { previewMode = it },
                    onSlice = {
                        pendingPrintAfterSlice = false
                        app.slice(plate)
                    },
                    onSliceAndPrint = {
                        if (sliceDone) {
                            OrcaEmbeddedHost.exportCurrentPlateAndSendToKlipper(app, startPrint = true)
                        } else {
                            pendingPrintAfterSlice = true
                            app.slice(plate)
                        }
                    }
                )
            }
        }

        app.editing?.let { type -> SettingsEditor(app, type) { app.editing = null } }
        if (app.createPrinter) CreatePrinterDialog(app) { app.createPrinter = false }
        if (app.printerHost != null) PrinterHostDialog(app) { app.printerHost = null }
        if (showWizardModal && app.wizard != null) {
            SetupWizard(app, app.wizard!!) {
                showWizardModal = false
                app.wizard = null
            }
        } else if (app.wizard == "filaments" || app.wizard == "models") {
            SetupWizard(app, app.wizard!!) { app.wizard = null }
        }
        org.orcaport.mobile.prepare.MenuDialogs(app)
        AskHost(asks)

        app.toast?.let { msg ->
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(3500)
                app.toast = null
            }
            Snackbar(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
            ) {
                Text(msg)
            }
        }
    }
}

@Composable
private fun QuickStartupView(app: AppState) {
    val str = LocalSlicerStrings.current
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = str.quickStartupTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(16.dp))
        val err = app.startupError
        if (err != null) {
            Text(Tr.translateEngineText(err), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        } else {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text(Tr.translateEngineText(app.startup), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun QuickViewportCard(
    app: AppState,
    previewMode: Boolean,
    onPreviewModeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    carMode: Boolean = false,
    onPickPrinterModel: (() -> Unit)? = null
) {
    val str = LocalSlicerStrings.current
    val cs = MaterialTheme.colorScheme
    val plate = app.project.optInt("current_plate")
    if (!carMode) {
        LaunchedEffect(previewMode, plate) {
            Native.vpPreview(previewMode, plate)
            app.redraw()
        }
    }
    val previewNow by rememberUpdatedState(previewMode)
    val pv = app.preview
    val layers = pv.optJSONArray("layers") ?: JSONArray()
    val lr = pv.optJSONArray("layer_range")

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 2.dp
    ) {
        if (carMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(cs.surfaceVariant.copy(alpha = 0.7f))
                            .border(1.dp, cs.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                            .padding(3.dp)
                    ) {
                        val items = listOf(false to str.prepareTab, true to str.previewTab)
                        for ((isPrev, label) in items) {
                            val active = previewMode == isPrev
                            val enabled = !isPrev || app.canExport
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(if (active) cs.primary else Color.Transparent)
                                    .clickable(enabled = enabled) { onPreviewModeChange(isPrev) }
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        active -> cs.onPrimary
                                        enabled -> cs.onSurface
                                        else -> cs.onSurface.copy(alpha = 0.38f)
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(cs.surfaceVariant.copy(alpha = 0.7f))
                            .border(1.dp, cs.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        QuickIconBtn(Icons.Default.Add, str.addModel) {
                            onPickPrinterModel?.invoke()
                        }
                        if (!previewMode) {
                            QuickIconBtn(Icons.Default.GridView, str.arrange, enabled = app.hasObjects) {
                                app.projectCall("arrange")
                            }
                            QuickIconBtn(Icons.AutoMirrored.Filled.RotateRight, str.autoOrient, enabled = app.hasObjects) {
                                app.projectCall("orient")
                            }
                            QuickIconBtn(Icons.Default.DeleteOutline, str.clearPlate, enabled = app.hasObjects) {
                                app.projectCall("objects.delete_all")
                            }
                        }
                    }
                }

                app.progress?.let { prog ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(cs.surfaceVariant.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = cs.primary, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(Tr.translateEngineText(prog), style = MaterialTheme.typography.bodySmall, color = cs.onSurface)
                    }
                }

                if (app.hasObjects) {
                    val objs = app.project.optJSONArray("objects") ?: JSONArray()
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (i in 0 until objs.length()) {
                            val o = objs.optJSONObject(i) ?: continue
                            val name = o.optString("name").ifBlank { "Model #${i + 1}" }
                            val instCount = o.optJSONArray("instances")?.length() ?: 1
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = cs.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.ViewInAr, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (instCount > 1) "$name ×$instCount" else name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        if (previewMode && layers.length() > 1) {
                            Text(
                                text = str.layerProgressFmt.format(layers.length(), layers.length()),
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else if (!previewMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.surfaceVariant.copy(alpha = 0.45f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = str.dropModelHint,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = cs.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onPickPrinterModel?.invoke() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.primary,
                                contentColor = cs.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str.chooseModelBtn, maxLines = 1)
                        }
                    }
                }
            }
        } else {
        Box(Modifier.fillMaxSize().clipToBounds()) {
            AndroidView(
                factory = { ctx ->
                    GLView(ctx, object : GLView.Listener {
                        override fun mouse() = app.mouse
                        override fun onPick(hit: JSONObject, add: Boolean) {
                            if (previewNow) return
                            val items = JSONArray()
                            if (hit.optBoolean("hit")) {
                                items.put(jobj("obj" to hit.getInt("obj"), "inst" to -1, "vol" to -1))
                            }
                            app.projectCall("selection.set", jobj("items" to items, "add" to false))
                        }
                        override fun onDoubleTap(hit: JSONObject) {
                            Native.vpZoomTo(if (hit.optBoolean("hit") && !previewNow) "selection" else "plate")
                            app.redraw()
                        }
                        override fun onLongPress(hit: JSONObject, x: Float, y: Float) {}
                        override fun onMoved(result: String) {
                            if (result.trim().startsWith("[")) {
                                app.projectCall("selection.translate", jobj("delta" to JSONArray(result)))
                            }
                        }
                        override fun onFrame() {
                            runCatching { app.overlay = JSONObject(Native.vpOverlay()) }
                        }
                    }).also { gl ->
                        app.redraw = { gl.requestRender() }
                        gl.post {
                            Native.vpZoomTo("plate")
                            gl.requestRender()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned {
                        app.glOrigin = it.positionInWindow()
                        app.glSize = it.size
                    }
            )

            // Horní lišta uvnitř 3D okna: Přepínač Příprava / Náhled + rychlé akce
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(cs.surface.copy(alpha = 0.92f))
                        .border(1.dp, cs.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                        .padding(3.dp)
                ) {
                    val items = listOf(false to str.prepareTab, true to str.previewTab)
                    for ((isPrev, label) in items) {
                        val active = previewMode == isPrev
                        val enabled = !isPrev || app.canExport
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(15.dp))
                                .background(if (active) cs.primary else Color.Transparent)
                                .clickable(enabled = enabled) { onPreviewModeChange(isPrev) }
                                .padding(horizontal = 11.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    active -> cs.onPrimary
                                    enabled -> cs.onSurface
                                    else -> cs.onSurface.copy(alpha = 0.38f)
                                }
                            )
                        }
                    }
                }

                Row(
                    Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(cs.surface.copy(alpha = 0.92f))
                        .border(1.dp, cs.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuickIconBtn(Icons.Default.Add, str.addModel) {
                        app.openImporter()
                    }
                    if (!previewMode) {
                        QuickIconBtn(Icons.Default.GridView, str.arrange, enabled = app.hasObjects) {
                            app.projectCall("arrange")
                        }
                        QuickIconBtn(Icons.AutoMirrored.Filled.RotateRight, str.autoOrient, enabled = app.hasObjects) {
                            app.projectCall("orient")
                        }
                        QuickIconBtn(Icons.Default.DeleteOutline, str.clearPlate, enabled = app.hasObjects) {
                            app.projectCall("objects.delete_all")
                        }
                    }
                    QuickIconBtn(Icons.Default.CenterFocusStrong, str.centerView) {
                        Native.vpZoomTo(if (app.hasObjects && !previewMode) "selection" else "plate")
                        app.redraw()
                    }
                }
            }

            if (!app.hasObjects && !previewMode) {
                Surface(
                    Modifier.align(Alignment.Center),
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                    shadowElevation = 4.dp
                ) {
                    Column(
                        Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = str.dropModelHint,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { app.openImporter() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.primary,
                                contentColor = cs.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(str.chooseModelBtn)
                        }
                    }
                }
            }

            if (previewMode && pv.optBoolean("loaded") && layers.length() > 1 && lr != null) {
                val maxIdx = (layers.length() - 1).coerceAtLeast(1)
                val curTop = lr.optInt(1, maxIdx).coerceIn(0, maxIdx)
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(cs.surface.copy(alpha = 0.9f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = str.layerProgressFmt.format(curTop + 1, maxIdx + 1),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = curTop.toFloat(),
                        onValueChange = { v ->
                            val newTop = v.roundToInt().coerceIn(0, maxIdx)
                            Native.previewSet(jobj("layer_range" to JSONArray().put(0).put(newTop)).toString())
                            app.redraw()
                        },
                        valueRange = 0f..maxIdx.toFloat(),
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = cs.primary,
                            activeTrackColor = cs.primary
                        )
                    )
                }
            }

            app.progress?.let { prog ->
                Surface(
                    Modifier.align(Alignment.Center),
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
                    shadowElevation = 6.dp
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = cs.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(Tr.translateEngineText(prog), style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun QuickIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(32.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (enabled) cs.onSurface else cs.onSurface.copy(alpha = 0.35f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun QuickControlsContent(
    app: AppState,
    snap: KlipperPrinterSnapshot?,
    quickConfig: ConfigState?,
    configBusy: Boolean,
    onSetOption: (key: String, value: Any, index: Int?) -> Unit,
    onOpenWizard: () -> Unit
) {
    val str = LocalSlicerStrings.current
    val cs = MaterialTheme.colorScheme
    val st = app.presets
    val plate = app.project.optInt("current_plate")

    if (app.firstRun && app.wizard == "welcome") {
        QuickCard(str.firstSetupTitle) {
            Text(
                text = str.firstSetupDesc,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { app.createPrinter = true },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary)
                ) { Text(str.createFromKlipper) }
                OutlinedButton(onClick = onOpenWizard) { Text(str.openWizard) }
            }
        }
    }

    if (app.canExport) {
        val summaryPairs = extractSliceSummary(app, plate, str)
        if (summaryPairs.isNotEmpty()) {
            QuickCard(str.resultTitle) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((k, v) in summaryPairs.take(3)) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            color = cs.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Text(
                                    k,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    v,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    } else if (app.sliceResults[plate]?.optString("state") == "error") {
        QuickCard(str.errorTitle) {
            Text(
                text = Tr.translateEngineText(app.sliceResults[plate]?.optString("text").orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = cs.error
            )
        }
    }

    QuickPrinterCard(app, st, snap)
    QuickFilamentsCard(app, st, snap)
    QuickPrintSettingsCard(app, st, quickConfig, configBusy, onSetOption)
}

@Composable
private fun QuickPrinterCard(
    app: AppState,
    st: JSONObject,
    snap: KlipperPrinterSnapshot?
) {
    val str = LocalSlicerStrings.current
    val cs = MaterialTheme.colorScheme
    val printer = st.optJSONObject("printer") ?: JSONObject()
    var pickerOpen by remember { mutableStateOf(false) }
    var printerList by remember { mutableStateOf<List<JSONObject>>(emptyList()) }

    QuickCard(
        title = str.printerTitle,
        trailing = {
            if (snap != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    QuickChipButton(str.syncHostBtn) {
                        OrcaKlipperSync.syncAllAsync(app, snap, includeHost = true, includeFilaments = false)
                    }
                    QuickChipButton(str.bedBtn) {
                        app.scope.launch {
                            val (_, msg) = OrcaKlipperSync.applyKlipperBedSizeToPrinter(app, snap)
                            app.toast = msg
                        }
                    }
                }
            }
        }
    ) {
        DeskCombo(
            text = printer.optString("label").ifBlank { str.selectPrinter } + if (printer.optBoolean("dirty")) "*" else "",
            modifier = Modifier.fillMaxWidth()
        ) {
            app.presetList("printer") { arr ->
                printerList = List(arr.length()) { arr.getJSONObject(it) }
                pickerOpen = true
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val nozzleStr = "%.2f".format(Locale.US, printer.optDouble("nozzle_diameter", 0.4)).trimEnd('0').trimEnd('.')
            val infoText = buildString {
                append(str.nozzleFmt.format(nozzleStr))
                if (snap != null) {
                    append(" • Klipper: ${snap.bedWidthMm.roundToInt()}×${snap.bedDepthMm.roundToInt()}×${snap.bedMaxZ.roundToInt()} mm")
                }
            }
            Text(
                text = infoText,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = str.editBtn,
                modifier = Modifier.clickable { app.editing = "printer" }.padding(horizontal = 6.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = cs.primary
            )
        }
    }

    if (pickerOpen) {
        PresetPicker(
            list = printerList,
            selected = printer.optString("name"),
            onDismiss = { pickerOpen = false },
            actions = listOf(
                str.createPrinterFromKlipper to { app.createPrinter = true },
                tr("Select/Remove printers (system presets)") to { app.wizard = "models" }
            )
        ) { picked ->
            pickerOpen = false
            app.selectPreset("printer", picked)
        }
    }
}

@Composable
private fun QuickFilamentsCard(
    app: AppState,
    st: JSONObject,
    snap: KlipperPrinterSnapshot?
) {
    val str = LocalSlicerStrings.current
    val cs = MaterialTheme.colorScheme
    val area = st.optJSONObject("filament_area") ?: JSONObject()
    val fil = st.optJSONArray("filaments") ?: JSONArray()
    val physical = area.optJSONArray("physical")?.let { a -> List(a.length()) { a.getInt(it) } } ?: List(fil.length()) { it }
    val semm = area.optBoolean("semm", false)

    var slotForPreset by remember { mutableIntStateOf(-1) }
    var filamentList by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var slotForColor by remember { mutableIntStateOf(-1) }

    QuickCard(
        title = str.filamentsTitleFmt.format(physical.size),
        trailing = {
        val hasAce = snap != null && snap.aceSlots.isNotEmpty()
        val hasHeads = snap != null && snap.toolheads.isNotEmpty()
        val hasMultiHeads = snap != null && snap.toolheads.size > 1
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (snap != null && (hasAce || hasHeads)) {
                val primaryLabel = when {
                    hasAce && hasMultiHeads -> str.syncAceHeadsBtn
                    hasAce -> str.syncAceBtn
                    else -> str.syncHeadsBtn
                }
                QuickChipButton(primaryLabel, primary = true) {
                    OrcaKlipperSync.syncAllAsync(
                        app,
                        snap,
                        includeHost = false,
                        includeFilaments = true,
                        filamentSource = FilamentSyncSource.AUTO
                    )
                }
            }
            if (snap != null && hasAce && hasMultiHeads) {
                QuickChipButton(str.syncHeadsOnlyBtn, primary = false) {
                    OrcaKlipperSync.syncAllAsync(
                        app,
                        snap,
                        includeHost = false,
                        includeFilaments = true,
                        filamentSource = FilamentSyncSource.HEADS
                    )
                }
            }
            if (semm) {
                if (physical.size > 1) {
                    QuickChipButton("−") {
                        app.call("filaments.delete") { r ->
                            (r as? JSONObject)?.optJSONObject("presets")?.let { app.presets = it }
                        }
                    }
                }
                if (!area.optBoolean("at_limit")) {
                    QuickChipButton("+") {
                        app.call("filaments.add") { r ->
                            (r as? JSONObject)?.optJSONObject("presets")?.let { app.presets = it }
                        }
                    }
                }
            }
        }
    }
    ) {
        val externalHeads = remember(snap) {
            if (snap != null) OrcaKlipperSync.externalHeadsForSnapshot(snap) else emptyList()
        }
        if (snap != null && (snap.aceSlots.isNotEmpty() || externalHeads.isNotEmpty())) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (s in snap.aceSlots) {
                    val isEmpty = !OrcaKlipperSync.hasRealAceData(s) ||
                        (s.status.equals("empty", ignoreCase = true) && s.material.isBlank())
                    val dotCol = if (isEmpty) Color(0xFF7A8288) else (parseColor(s.colorHex ?: "") ?: Color(0xFF888888))
                    val isActive = !isEmpty && snap.activeAceGlobalSlot == s.globalIndex
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isActive) cs.primaryContainer.copy(alpha = 0.5f) else cs.surfaceVariant)
                            .border(
                                1.dp,
                                if (isActive) cs.primary else cs.outlineVariant.copy(alpha = 0.6f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(dotCol)
                                .border(0.5.dp, cs.outlineVariant, CircleShape)
                        )
                        Text(
                            text = if (isEmpty) str.slotEmptyFmt.format(s.slotIndex + 1)
                            else "#${s.slotIndex + 1} ${s.material.ifBlank { "PLA" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isEmpty) cs.onSurfaceVariant else cs.onSurface
                        )
                    }
                }
                for (th in externalHeads) {
                    val dotCol = parseColor(th.colorHex ?: "") ?: Color(0xFF009688)
                    val isActive = snap.activeExtruderIndex == th.index
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isActive) cs.primaryContainer.copy(alpha = 0.5f) else cs.surfaceVariant)
                            .border(
                                1.dp,
                                if (isActive) cs.primary else cs.outlineVariant.copy(alpha = 0.6f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(dotCol)
                                .border(0.5.dp, cs.outlineVariant, CircleShape)
                        )
                        Text(
                            text = "${th.label} ${th.material.ifBlank { "PLA" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurface
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (slot in physical) {
                val f = fil.optJSONObject(slot) ?: JSONObject()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilamentSwatch(f.optString("color"), "${slot + 1}", size = 30.dp) {
                        slotForColor = slot
                    }
                    Spacer(Modifier.width(8.dp))
                    DeskCombo(
                        text = f.optString("label").ifBlank { str.filamentSlotFmt.format(slot + 1) },
                        modifier = Modifier.weight(1f),
                        height = 34.dp,
                        textColor = if (f.optBoolean("compatible", true)) null else cs.error
                    ) {
                        app.presetList("filament") { arr ->
                            filamentList = List(arr.length()) { arr.getJSONObject(it) }
                            slotForPreset = slot
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = str.editBtn,
                        modifier = Modifier.clickable {
                            app.call("presets.select", jobj("type" to "filament", "name" to f.optString("name"))) {
                                app.editing = "filament"
                            }
                        }.padding(horizontal = 6.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary
                    )
                }
            }
        }
    }

    if (slotForPreset >= 0) {
        val curName = fil.optJSONObject(slotForPreset)?.optString("name").orEmpty()
        PresetPicker(
            list = filamentList,
            selected = curName,
            onDismiss = { slotForPreset = -1 },
            actions = listOf(tr("Add/Remove filament") to { app.wizard = "filaments" })
        ) { picked ->
            val targetSlot = slotForPreset
            slotForPreset = -1
            app.selectPreset("filament", picked, targetSlot)
        }
    }

    if (slotForColor >= 0) {
        val curColor = fil.optJSONObject(slotForColor)?.optString("color").orEmpty()
        ColorPickerDialog(parseColor(curColor), onDismiss = { slotForColor = -1 }) { hex ->
            val targetSlot = slotForColor
            slotForColor = -1
            app.call("presets.filament_color", jobj("slot" to targetSlot, "color" to hex)) {
                if (it is JSONObject) app.presets = it
            }
        }
    }
}

@Composable
private fun QuickPrintSettingsCard(
    app: AppState,
    st: JSONObject,
    cfg: ConfigState?,
    busy: Boolean,
    onSet: (key: String, value: Any, index: Int?) -> Unit
) {
    val str = LocalSlicerStrings.current
    val cs = MaterialTheme.colorScheme
    val process = st.optJSONObject("process") ?: JSONObject()
    var processPickerOpen by remember { mutableStateOf(false) }
    var processList by remember { mutableStateOf<List<JSONObject>>(emptyList()) }

    QuickCard(
        title = str.quickSettingsTitle,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (busy) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = cs.primary)
                Text(
                    text = str.allSettingsBtn,
                    modifier = Modifier.clickable { app.editing = "print" }.padding(4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
            }
        }
    ) {
        DeskCombo(
            text = process.optString("label").ifBlank { str.processProfileHint } + if (process.optBoolean("dirty")) "*" else "",
            modifier = Modifier.fillMaxWidth()
        ) {
            app.presetList("print") { arr ->
                processList = List(arr.length()) { arr.getJSONObject(it) }
                processPickerOpen = true
            }
        }

        if (cfg != null) {
            Spacer(Modifier.height(10.dp))

            val curLayer = cfg.value("layer_height", 0) ?: "0.2"
            QuickOptionLabel(str.layerHeight, "$curLayer mm")
            QuickChipsRow(
                options = listOf("0.12", "0.16", "0.20", "0.24", "0.28"),
                isSelected = { opt ->
                    val a = opt.toDoubleOrNull()
                    val b = curLayer.toDoubleOrNull()
                    a != null && b != null && kotlin.math.abs(a - b) < 0.005
                },
                label = { "$it mm" },
                onSelect = { onSet("layer_height", it, null) }
            )

            Spacer(Modifier.height(10.dp))

            val curInfillRaw = cfg.value("sparse_infill_density", 0) ?: "15%"
            val usesPercent = curInfillRaw.contains("%")
            val curInfillNum = curInfillRaw.replace("%", "").trim().toDoubleOrNull()?.roundToInt() ?: 15
            QuickOptionLabel(str.infillDensity, "$curInfillNum%")
            QuickChipsRow(
                options = listOf("10", "15", "20", "40", "100"),
                isSelected = { it.toInt() == curInfillNum },
                label = { "$it%" },
                onSelect = { opt ->
                    val formatted = if (usesPercent) "$opt%" else opt
                    onSet("sparse_infill_density", formatted, null)
                }
            )

            Spacer(Modifier.height(10.dp))

            val wallLoops = cfg.value("wall_loops", 0)?.toIntOrNull() ?: 2
            val supportOn = cfg.value("enable_support", 0).let { it == "1" || it == "true" }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(str.wallLoops, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickChipButton("−") {
                            if (wallLoops > 1) onSet("wall_loops", (wallLoops - 1).toString(), null)
                        }
                        Text("$wallLoops", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = cs.onSurface)
                        QuickChipButton("+") {
                            if (wallLoops < 12) onSet("wall_loops", (wallLoops + 1).toString(), null)
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(str.supports, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(
                            checked = supportOn,
                            onCheckedChange = { onSet("enable_support", if (it) "1" else "0", null) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = cs.onPrimary,
                                checkedTrackColor = cs.primary
                            )
                        )
                        Text(
                            text = if (supportOn) str.enabledLabel else str.disabledLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurface
                        )
                    }
                }
            }

            if (supportOn) {
                Spacer(Modifier.height(8.dp))
                val curSupportType = cfg.value("support_type", 0) ?: "normal(auto)"
                val supSchema = app.schema.optJSONObject("support_type")
                val supVals = supSchema?.optJSONArray("enum_values").strings().ifEmpty { listOf("normal(auto)", "tree(auto)") }
                val supLabels = supSchema?.optJSONArray("enum_labels").strings()
                val allowedSup = cfg.enums.optJSONArray("support_type")?.strings()?.toSet()
                val supOptions = supVals.indices
                    .filter { allowedSup == null || supVals[it] in allowedSup }
                    .map { supVals[it] to Tr.translateEngineText(supLabels.getOrElse(it) { supVals[it] }) }
                if (supOptions.isNotEmpty()) {
                    QuickOptionLabel(str.supportType, "")
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((rawVal, disp) in supOptions) {
                            val sel = rawVal == curSupportType
                            QuickChipButton(disp, primary = sel) { onSet("support_type", rawVal, null) }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            val curBrim = cfg.value("brim_type", 0) ?: "auto_brim"
            val brimSchema = app.schema.optJSONObject("brim_type")
            val brimVals = brimSchema?.optJSONArray("enum_values").strings()
                .ifEmpty { listOf("no_brim", "outer_only", "auto_brim") }
            val brimLabels = brimSchema?.optJSONArray("enum_labels").strings()
            val allowedBrim = cfg.enums.optJSONArray("brim_type")?.strings()?.toSet()
            val brimOptions = brimVals.indices
                .filter { allowedBrim == null || brimVals[it] in allowedBrim }
                .map { brimVals[it] to Tr.translateEngineText(brimLabels.getOrElse(it) { brimVals[it] }) }
                .take(4)
            if (brimOptions.isNotEmpty()) {
                QuickOptionLabel(str.brim, "")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((rawVal, disp) in brimOptions) {
                        val sel = rawVal == curBrim
                        QuickChipButton(disp, primary = sel) { onSet("brim_type", rawVal, null) }
                    }
                }
            }
        }
    }

    if (processPickerOpen) {
        PresetPicker(
            list = processList,
            selected = process.optString("name"),
            onDismiss = { processPickerOpen = false }
        ) { picked ->
            processPickerOpen = false
            app.selectPreset("print", picked)
        }
    }
}

@Composable
private fun QuickActionBar(
    app: AppState,
    previewMode: Boolean,
    sliceDone: Boolean,
    pendingPrintAfterSlice: Boolean,
    onPreviewModeChange: (Boolean) -> Unit,
    onSlice: () -> Unit,
    onSliceAndPrint: () -> Unit
) {
    val str = LocalSlicerStrings.current
    val cs = MaterialTheme.colorScheme
    val hasKlipper = OrcaKlipperBridge.sendGcodeToKlipper != null
    Surface(
        Modifier.fillMaxWidth(),
        color = cs.surface,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp
    ) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                if (app.slicing) {
                    val ev = app.sliceEvent
                    val pct = (ev?.optInt("percent", 0) ?: 0).coerceIn(0, 100)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                ev?.optString("text")?.takeIf { it.isNotBlank() }?.let { Tr.translateEngineText(it) } ?: str.slicingProgress,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { pct / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = cs.primary
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        TextButton(onClick = { app.call("slice.cancel") }) {
                            Text(str.cancelBtn, color = cs.error)
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (sliceDone && !previewMode) onPreviewModeChange(true)
                                else onSlice()
                            },
                            enabled = app.hasObjects,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.primary,
                                contentColor = cs.onPrimary
                            )
                        ) {
                            Text(
                                text = when {
                                    sliceDone && !previewMode -> str.previewBtn
                                    sliceDone -> str.resliceBtn
                                    else -> str.sliceBtn
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (hasKlipper) {
                            if (sliceDone) {
                                OutlinedButton(
                                    onClick = { OrcaEmbeddedHost.exportCurrentPlateAndSendToKlipper(app, startPrint = false) },
                                    modifier = Modifier.weight(0.9f)
                                ) {
                                    Text(str.uploadBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Button(
                                onClick = onSliceAndPrint,
                                enabled = app.hasObjects && !pendingPrintAfterSlice,
                                modifier = Modifier.weight(1.1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = cs.secondary,
                                    contentColor = cs.onSecondary
                                )
                            ) {
                                Text(
                                    text = if (sliceDone) str.printBtn else str.sliceAndPrintBtn,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else if (sliceDone) {
                            OutlinedButton(
                                onClick = { app.exportGcode() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(str.exportGcodeBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface
                )
                trailing?.invoke()
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun QuickOptionLabel(label: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        if (value.isNotBlank()) {
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = cs.primary)
        }
    }
}

@Composable
private fun <T> QuickChipsRow(
    options: List<T>,
    isSelected: (T) -> Boolean,
    label: (T) -> String,
    onSelect: (T) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (opt in options) {
            QuickChipButton(label(opt), primary = isSelected(opt)) { onSelect(opt) }
        }
    }
}

@Composable
private fun QuickChipButton(
    text: String,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (primary) cs.primary else cs.surfaceVariant)
            .border(1.dp, if (primary) cs.primary else cs.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (primary) FontWeight.Bold else FontWeight.Medium,
            color = if (primary) cs.onPrimary else cs.onSurface,
            maxLines = 1
        )
    }
}

private fun extractSliceSummary(
    app: AppState,
    plate: Int,
    str: SlicerStrings
): List<Pair<String, String>> {
    val pairs = mutableListOf<Pair<String, String>>()
    val sections = app.preview.optJSONObject("legend")?.optJSONArray("sections")
    if (sections != null) {
        for (i in 0 until sections.length()) {
            val sec = sections.optJSONObject(i) ?: continue
            val secPairs = sec.optJSONArray("pairs") ?: continue
            for (j in 0 until secPairs.length()) {
                val pr = secPairs.optJSONArray(j) ?: continue
                if (pr.length() >= 2) {
                    val k = pr.optString(0).trim().removeSuffix(":")
                    val v = pr.optString(1).trim()
                    if (k.isNotBlank() && v.isNotBlank()) pairs += Tr.translateEngineText(k) to v
                }
            }
        }
    }
    if (pairs.isEmpty()) {
        val sr = app.sliceResults[plate]
        val sec = sr?.optDouble("print_time_total_sec", 0.0) ?: 0.0
        if (sec > 0.0) {
            pairs += str.printTimeLabel to org.orcaport.mobile.prepare.fmtTime(sec)
        }
        val weight = sr?.optDouble("total_weight", 0.0) ?: 0.0
        if (weight > 0.0) {
            pairs += str.filamentLabel to String.format(Locale.US, "%.1f g", weight)
        }
    }
    return pairs
}
