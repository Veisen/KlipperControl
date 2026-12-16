package cz.klipper.klippercontrol.web

import cz.klipper.klippercontrol.slicer.OrcaPoCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.orcaport.mobile.engine.Engine
import org.orcaport.mobile.engine.Native
import org.orcaport.mobile.engine.jobj
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * In-process OrcaSlicer backend service for KlipperControl Web.
 * Wraps liborcacore.so (JNI) + Mesa EGL/GLESv3 offscreen viewport + OrcaPoCatalog i18n
 * and integrates directly with KlipperWebBackend (Moonraker, ACE, WebSocket eventBus).
 */
class WebOrcaService(private val backend: KlipperWebBackend) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val startMutex = Mutex()
    private val wsEmitLock = Any()

    val engine: Engine = Engine(onAsksChanged = { emitSlicerState() })

    @Volatile private var collectorStarted = false
    @Volatile private var starting = false
    @Volatile private var startupStep = ""
    @Volatile private var startupError: String? = null
    @Volatile private var version = ""
    @Volatile private var firstRun = false

    @Volatile private var presets: JSONObject = JSONObject()
    @Volatile private var project: JSONObject = JSONObject()
    @Volatile private var preview: JSONObject = JSONObject()
    @Volatile private var viewOptions: JSONObject = JSONObject()
    @Volatile private var device: JSONObject = JSONObject()
    @Volatile private var slicing = false
    @Volatile private var sliceEvent: JSONObject? = null
    @Volatile private var progressText: String? = null
    @Volatile private var progressPercent: Int = -1
    @Volatile private var previewShown = false
    @Volatile private var pendingPrintAfterSlice = false
    @Volatile private var syncBusy = false
    @Volatile private var lastSyncMessage = ""
    @Volatile private var modeVersion = 0
    @Volatile private var activeGizmo = ""
    @Volatile private var gizmoRevision = 0L
    @Volatile private var cutEditing = false
    @Volatile private var assembleView = false
    @Volatile private var assemblePartMode = false
    @Volatile private var assembleAvailable = false
    @Volatile private var overlayCache: JSONObject = JSONObject()
    @Volatile private var cloud: JSONObject = JSONObject()
    @Volatile private var cloudConflict: JSONObject? = null
    @Volatile private var cloudLoginPort: Int = 0
    @Volatile private var cloudLoginCmd: JSONObject? = null

    private data class PendingCloudMfa(
        val factorId: String,
        val accessToken: String,
        val refreshToken: String,
        val user: JSONObject,
        val state: String,
        val backendUrl: String,
        val apiKey: String
    )
    @Volatile private var pendingCloudMfa: PendingCloudMfa? = null

    private val sliceResults = ConcurrentHashMap<Int, JSONObject>()
    private val sliceWarnings = mutableListOf<String>()
    private val viewportVersion = AtomicLong(1L)

    private data class PendingPreflightSession(
        val sessionId: String,
        val profileId: String,
        val startPrint: Boolean,
        val prepared: PreflightPrepared.PickerRequired,
        val createdAtMs: Long = System.currentTimeMillis()
    )

    private val pendingPreflightSessions = ConcurrentHashMap<String, PendingPreflightSession>()

    @Volatile private var rawSchemaCache: JSONObject? = null
    @Volatile private var translatedSchemaCache: Pair<String, JSONObject>? = null
    @Volatile private var rawLayoutCache: JSONObject? = null
    @Volatile private var translatedLayoutCache: Pair<String, JSONObject>? = null
    @Volatile private var clientHintLang: String? = null
    @Volatile private var userPickedOrcaLang = false

    private fun effectiveLanguagePref(overrideLang: String? = null): String {
        val cfg = backend.config.languageCode.trim()
        if (cfg.isNotEmpty() && !cfg.equals("auto", ignoreCase = true)) {
            return cfg
        }
        val ov = overrideLang?.trim().orEmpty()
        if (ov.isNotEmpty() && !ov.equals("auto", ignoreCase = true)) {
            return ov
        }
        val saved = engine.readSavedOrcaLanguage()
        if (saved != null && (userPickedOrcaLang || OrcaPoCatalog.resolveCatalogKey(saved) != "en")) {
            return saved
        }
        clientHintLang?.takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }?.let { return it }
        return saved ?: cfg.ifBlank { "auto" }
    }

    fun updateClientHintLanguage(langHint: String?) {
        val raw = langHint?.trim().orEmpty()
        if (raw.isEmpty() || raw.equals("auto", ignoreCase = true)) return
        val resolved = OrcaPoCatalog.resolveCatalogKey(raw)
        if (resolved == clientHintLang && OrcaPoCatalog.activeCatalogKey == resolved) return
        clientHintLang = resolved
        val cfg = backend.config.languageCode.trim()
        if (cfg.isEmpty() || cfg.equals("auto", ignoreCase = true)) {
            val savedKey = engine.readSavedOrcaLanguage()?.let { OrcaPoCatalog.resolveCatalogKey(it) }
            val allowHint = !userPickedOrcaLang && (savedKey == null || savedKey == "en")
            if (allowHint && OrcaPoCatalog.activeCatalogKey != resolved) {
                OrcaPoCatalog.setLanguage(resolved, engine.resourcesDir.takeIf { it.exists() })
                translatedSchemaCache = null
                translatedLayoutCache = null
                modeVersion++
                if (engine.ready) emitSlicerState()
            }
        }
    }

    fun startCollectorAndWarmup() {
        if (!collectorStarted) {
            collectorStarted = true
            scope.launch {
                engine.host.events.collect { ev ->
                    handleEngineEvent(ev.kind, ev.data)
                }
            }
        }
        OrcaPoCatalog.setLanguage(effectiveLanguagePref())
        if (Native.isAvailable && !engine.ready && !starting) {
            scope.launch {
                runCatching { ensureStarted() }
            }
        }
    }

    fun setLanguage(langPref: String) {
        val eff = if (langPref.equals("auto", ignoreCase = true)) effectiveLanguagePref() else langPref
        OrcaPoCatalog.setLanguage(eff, engine.resourcesDir.takeIf { it.exists() }, forceReload = true)
        translatedSchemaCache = null
        translatedLayoutCache = null
        modeVersion++
        emitSlicerState()
    }

    suspend fun ensureStarted(langHint: String? = null): Boolean = startMutex.withLock {
        if (!Native.isAvailable) {
            startupError = Native.loadError ?: "liborcacore.so unavailable"
            return@withLock false
        }
        langHint?.let { updateClientHintLanguage(it) }
        if (engine.ready) return@withLock true

        startCollectorAndWarmup()
        starting = true
        startupError = null
        startupStep = "Starting OrcaSlicer engine..."
        emitSlicerState()
        try {
            val langPref = effectiveLanguagePref(langHint)
            val r = engine.start(langPref) { msg ->
                startupStep = msg
                emitSlicerState()
            }
            version = r.optString("version", "")
            firstRun = r.optBoolean("first_run", false)
            r.optString("error").takeIf { it.isNotBlank() }?.let { err ->
                startupError = err
            }
            rawSchemaCache = engine.obj("config.schema")
            runCatching { engine.call("core.call_after") }
            if (firstRun) {
                val guided = runCatching {
                    engine.obj("guide.open", jobj("page" to "models_only"))
                    val modelsMap = JSONObject().put("Generic Klipper Printer", jobj("model" to "Generic Klipper Printer"))
                    val selMsg = JSONObject()
                        .put("command", "save_userguide_models")
                        .put("data", modelsMap)
                    engine.obj("guide.message", jobj("message" to selMsg.toString()))
                    val finMsg = JSONObject()
                        .put("command", "user_guide_finish")
                        .put("data", jobj("action" to "finish"))
                    val res = engine.obj("guide.message", jobj("message" to finMsg.toString()))
                    !res.isNull("close")
                }.getOrDefault(false)
                if (!guided) {
                    runCatching { engine.call("guide.cancelled") }
                }
                runCatching { engine.call("config.set_mode", jobj("mode" to "expert")) }
                firstRun = false
            } else {
                runCatching { engine.call("presets.migrate_legacy", jobj("by_user" to false)) }
            }
            presets = engine.obj("presets.state")
            project = engine.obj("project.state")
            viewOptions = engine.obj("view.options")
            runCatching { device = engine.obj("device.state") }
            runCatching { cloud = engine.obj("cloud.state") }
            refreshAssembleAvailable()
            startupStep = ""
            viewportVersion.incrementAndGet()
            emitSlicerState()
            true
        } catch (t: Throwable) {
            startupError = t.message ?: t.javaClass.simpleName
            startupStep = ""
            emitSlicerState()
            false
        } finally {
            starting = false
        }
    }

    private suspend fun refreshAssembleAvailable() {
        assembleAvailable = runCatching { engine.call("assemble.available") == true }.getOrDefault(false)
    }

    private fun handleEngineEvent(kind: String, data: JSONObject) {
        when (kind) {
            "presets" -> {
                presets = data
                viewportVersion.incrementAndGet()
                emitSlicerState()
            }
            "project" -> {
                project = data
                scope.launch {
                    refreshAssembleAvailable()
                    emitSlicerState()
                }
                viewportVersion.incrementAndGet()
                emitSlicerState()
            }
            "gizmo_changed" -> {
                gizmoRevision++
                viewportVersion.incrementAndGet()
                emitSlicerState()
            }
            "assemble" -> {
                assemblePartMode = data.optBoolean("part_mode")
                viewportVersion.incrementAndGet()
                emitSlicerState()
            }
            "calib_prepare" -> {
                previewShown = false
                viewportVersion.incrementAndGet()
                emitSlicerState()
            }
            "redraw" -> {
                viewportVersion.incrementAndGet()
                emitSlicerState()
            }
            "toast" -> {
                val msg = OrcaPoCatalog.translateEngineText(data.optString("text", ""))
                if (msg.isNotBlank()) {
                    emitNotification("info", "OrcaSlicer", msg)
                }
            }
            "info_dialog" -> {
                val title = OrcaPoCatalog.translateEngineText(data.optString("title", "OrcaSlicer"))
                val text = OrcaPoCatalog.translateEngineText(data.optString("text", ""))
                if (text.isNotBlank()) {
                    emitNotification("info", title.ifBlank { "OrcaSlicer" }, text)
                }
            }
            "progress" -> {
                val pct = data.optInt("percent", -1)
                val txt = data.optString("text", "")
                if (txt.isBlank() || pct >= 100) {
                    progressText = null
                    progressPercent = -1
                } else {
                    progressText = OrcaPoCatalog.translateEngineText(txt)
                    progressPercent = pct
                }
                emitSlicerState()
            }
            "slice_started" -> {
                synchronized(sliceWarnings) { sliceWarnings.clear() }
                val plate = data.optInt("plate")
                sliceResults.remove(plate)
                if (plate == project.optInt("current_plate", 0)) {
                    preview = JSONObject()
                }
                slicing = true
                sliceEvent = data
                emitSlicerState()
            }
            "slice" -> {
                sliceEvent = data
                val plate = data.optInt("plate")
                when (data.optString("state")) {
                    "done", "error", "empty", "canceled" -> sliceResults[plate] = data
                    "warning" -> {
                        val txt = data.optString("text", "").trim()
                        if (txt.isNotEmpty()) {
                            synchronized(sliceWarnings) {
                                if (txt !in sliceWarnings) sliceWarnings.add(txt)
                            }
                        }
                    }
                }
                val arr = data.optJSONArray("warnings")
                if (arr != null) {
                    synchronized(sliceWarnings) {
                        for (i in 0 until arr.length()) {
                            val w = arr.optString(i).trim()
                            if (w.isNotEmpty() && w !in sliceWarnings) sliceWarnings.add(w)
                        }
                    }
                }
                emitSlicerState()
            }
            "slice_finished" -> {
                val curPlate = project.optInt("current_plate", 0)
                val resState = sliceResults[curPlate]?.optString("state")
                if (resState == "done") {
                    val printAfter = pendingPrintAfterSlice
                    pendingPrintAfterSlice = false
                    scope.launch {
                        try {
                            runCatching { engine.call("slice.preview_shown", jobj("shown" to true)) }
                            runCatching {
                                engine.withGl {
                                    Native.vpPreview(true, curPlate)
                                    Native.glDraw()
                                    val raw = Native.vpOverlay()
                                    if (raw.isNotBlank()) overlayCache = JSONObject(raw)
                                }
                            }
                            previewShown = true
                        } finally {
                            slicing = false
                            viewportVersion.incrementAndGet()
                            emitSlicerState()
                        }
                        if (printAfter) {
                            runCatching { uploadToKlipper(curPlate, startPrint = true) }
                                .onSuccess { res ->
                                    if (res.optString("status") == "picker_required") {
                                        backend.eventBus.tryEmit(
                                            JSONObject().apply {
                                                put("type", "slicer_preflight")
                                                put("sessionId", res.optString("sessionId"))
                                                put("startPrint", res.optBoolean("startPrint", true))
                                                put("picker", res.optJSONObject("picker"))
                                            }
                                        )
                                    }
                                }
                                .onFailure { err ->
                                    emitNotification(
                                        "error",
                                        backend.activeProfile()?.name ?: "Orca Slicer",
                                        err.message ?: "Preflight / Upload failed"
                                    )
                                }
                        }
                    }
                } else {
                    slicing = false
                    pendingPrintAfterSlice = false
                    viewportVersion.incrementAndGet()
                    emitSlicerState()
                }
            }
            "preview" -> {
                preview = data
                viewportVersion.incrementAndGet()
                emitSlicerState()
            }
            "call_after" -> {
                scope.launch { runCatching { engine.call("core.call_after") } }
            }
            "mode_changed" -> {
                modeVersion++
                emitSlicerState()
            }
            "printer_url" -> {
                scope.launch {
                    runCatching { device = engine.obj("device.state") }
                    emitSlicerState()
                }
            }
            "cloud" -> {
                cloud = data
                emitSlicerState()
            }
            "cloud_conflict" -> {
                cloudConflict = data
                emitSlicerState()
            }
            "cloud_login" -> {
                if (data.optBoolean("closed")) {
                    scope.launch {
                        runCatching { cloud = engine.obj("cloud.state") }
                        runCatching { presets = engine.obj("presets.state") }
                        viewportVersion.incrementAndGet()
                        emitSlicerState()
                    }
                }
            }
        }
    }

    private fun emitNotification(level: String, title: String, message: String) {
        backend.eventBus.tryEmit(
            JSONObject().apply {
                put("type", "notification")
                put("level", level)
                put("title", title)
                put("message", message)
            }
        )
    }

    private fun emitSlicerState() {
        synchronized(wsEmitLock) {
            backend.eventBus.tryEmit(
                JSONObject().apply {
                    put("type", "slicer")
                    put("state", buildStateJson())
                }
            )
        }
    }

    private fun emitSlicerStateDelayed(delayMs: Long = 120L) {
        scope.launch {
            delay(delayMs)
            emitSlicerState()
        }
    }

    fun buildStateJson(): JSONObject {
        val plate = project.optInt("current_plate", 0)
        val rawSliceRes = sliceResults[plate]
        val translatedSliceRes = rawSliceRes?.let { sr ->
            JSONObject(sr.toString()).apply {
                val txt = optString("text", "")
                if (txt.isNotBlank()) put("text", OrcaPoCatalog.translateEngineText(txt))
            }
        }
        val translatedSliceEv = sliceEvent?.let { ev ->
            JSONObject(ev.toString()).apply {
                val txt = optString("text", "")
                if (txt.isNotBlank()) put("text", OrcaPoCatalog.translateEngineText(txt))
            }
        }
        val translatedPreview = translatePreviewJson(preview)
        val objCount = project.optJSONArray("objects")?.length() ?: 0
        val canExport = rawSliceRes?.optString("state") == "done"

        return JSONObject().apply {
            put("available", Native.isAvailable)
            put("loadError", Native.loadError ?: JSONObject.NULL)
            put("arch", Native.currentLinuxArch())
            put("ready", engine.ready)
            put("starting", starting)
            put("startupStep", OrcaPoCatalog.translateEngineText(startupStep))
            put("startupError", startupError?.let { OrcaPoCatalog.translateEngineText(it) } ?: JSONObject.NULL)
            put("version", version)
            put("firstRun", firstRun)
            put("languageKey", OrcaPoCatalog.activeCatalogKey)
            put("presets", presets)
            put("project", project)
            put("hasObjects", objCount > 0)
            put("currentPlate", plate)
            put("canExport", canExport)
            put("previewShown", previewShown)
            put("preview", translatedPreview)
            put("viewOptions", viewOptions)
            put("device", device)
            put("slicing", slicing)
            put("pendingPrintAfterSlice", pendingPrintAfterSlice)
            put("sliceEvent", translatedSliceEv ?: JSONObject.NULL)
            put("sliceResult", translatedSliceRes ?: JSONObject.NULL)
            put("sliceWarnings", JSONArray(synchronized(sliceWarnings) { sliceWarnings.map { OrcaPoCatalog.translateEngineText(it) } }))
            put("progressText", progressText ?: JSONObject.NULL)
            put("progressPercent", progressPercent)
            put("syncBusy", syncBusy)
            put("lastSyncMessage", lastSyncMessage)
            put("modeVersion", modeVersion)
            put("viewportVersion", viewportVersion.get())
            put("activeGizmo", activeGizmo)
            put("gizmoRevision", gizmoRevision)
            put("cutEditing", cutEditing)
            put("assembleView", assembleView)
            put("assemblePartMode", assemblePartMode)
            put("assembleAvailable", assembleAvailable)
            put("overlay", overlayCache)
            put("cloud", cloud)
            put("cloudConflict", cloudConflict ?: JSONObject.NULL)
            put("asks", JSONArray().apply {
                engine.host.asks.value.forEach { put(it.toJsonObject()) }
            })
        }
    }

    private fun translatePreviewJson(raw: JSONObject): JSONObject {
        if (raw.length() == 0) return raw
        val copy = JSONObject(raw.toString())
        val legend = copy.optJSONObject("legend")
        val legendViewTypes = legend?.optJSONArray("view_types")
        if (legendViewTypes != null) {
            for (i in 0 until legendViewTypes.length()) {
                val vt = legendViewTypes.optJSONObject(i) ?: continue
                val nm = vt.optString("name", "")
                if (nm.isNotBlank()) vt.put("name", OrcaPoCatalog.translateEngineText(nm))
                val lbl = vt.optString("label", "")
                if (lbl.isNotBlank()) vt.put("label", OrcaPoCatalog.translateEngineText(lbl))
            }
        }
        val sections = legend?.optJSONArray("sections")
        if (sections != null) {
            for (i in 0 until sections.length()) {
                val sec = sections.optJSONObject(i) ?: continue
                val title = sec.optString("title", "")
                if (title.isNotBlank()) sec.put("title", OrcaPoCatalog.translateEngineText(title))
                val btn = sec.optString("button", "")
                if (btn.isNotBlank()) sec.put("button", OrcaPoCatalog.translateEngineText(btn))
                val headers = sec.optJSONArray("headers")
                if (headers != null) {
                    for (j in 0 until headers.length()) {
                        val h = headers.optString(j)
                        if (h.isNotBlank()) headers.put(j, OrcaPoCatalog.translateEngineText(h))
                    }
                }
                val rows = sec.optJSONArray("rows")
                if (rows != null) {
                    for (j in 0 until rows.length()) {
                        val row = rows.optJSONObject(j) ?: continue
                        val cols = row.optJSONArray("cols")
                        if (cols != null && cols.length() >= 1) {
                            val c0 = cols.optString(0)
                            if (c0.isNotBlank()) cols.put(0, OrcaPoCatalog.translateEngineText(c0))
                        }
                    }
                }
                val pairs = sec.optJSONArray("pairs")
                if (pairs != null) {
                    for (j in 0 until pairs.length()) {
                        val pr = pairs.optJSONArray(j) ?: continue
                        if (pr.length() >= 1) {
                            val k = pr.optString(0)
                            if (k.isNotBlank()) pr.put(0, OrcaPoCatalog.translateEngineText(k))
                        }
                    }
                }
            }
        }
        val items = legend?.optJSONArray("items")
        if (items != null) {
            for (i in 0 until items.length()) {
                val it = items.optJSONObject(i) ?: continue
                val lbl = it.optString("label", "")
                if (lbl.isNotBlank()) it.put("label", OrcaPoCatalog.translateEngineText(lbl))
            }
        }
        val viewTypes = copy.optJSONArray("view_types")
        if (viewTypes != null) {
            for (i in 0 until viewTypes.length()) {
                val vt = viewTypes.optJSONObject(i) ?: continue
                val lbl = vt.optString("label", "")
                if (lbl.isNotBlank()) vt.put("label", OrcaPoCatalog.translateEngineText(lbl))
                val nm = vt.optString("name", "")
                if (nm.isNotBlank()) vt.put("name", OrcaPoCatalog.translateEngineText(nm))
            }
        }
        return copy
    }

    private suspend fun requireReady() {
        if (!engine.ready) {
            val ok = ensureStarted()
            if (!ok) {
                throw IllegalStateException(startupError ?: Native.loadError ?: "OrcaSlicer engine is not available")
            }
        }
    }

    suspend fun getSchema(): JSONObject {
        requireReady()
        val langKey = OrcaPoCatalog.activeCatalogKey
        translatedSchemaCache?.let { (cachedKey, obj) ->
            if (cachedKey == langKey) return obj
        }
        val raw = rawSchemaCache ?: engine.obj("config.schema").also { rawSchemaCache = it }
        val tr = OrcaPoCatalog.translateSchema(raw)
        translatedSchemaCache = langKey to tr
        return tr
    }

    suspend fun getLayout(): JSONObject {
        requireReady()
        val langKey = OrcaPoCatalog.activeCatalogKey
        translatedLayoutCache?.let { (cachedKey, obj) ->
            if (cachedKey == langKey) return obj
        }
        val raw = rawLayoutCache ?: run {
            val assetsDir = Native.findAssetsDir()
                ?: throw IllegalStateException("Orca assets directory (settings_layout.json) not found")
            val layoutFile = File(assetsDir, "settings_layout.json")
            if (!layoutFile.isFile) throw IllegalStateException("Missing ${layoutFile.absolutePath}")
            val base = JSONObject(layoutFile.readText(Charsets.UTF_8))
            val lists = engine.obj("layout.lists")
            base.put("lists", lists)
            rawLayoutCache = base
            base
        }
        val tr = OrcaPoCatalog.translateLayout(raw)
        translatedLayoutCache = langKey to tr
        return tr
    }

    private fun translateConfigLabels(cfg: JSONObject): JSONObject {
        val labels = cfg.optJSONObject("labels")
        if (labels != null) {
            val ks = labels.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                val v = labels.optString(k, "")
                if (v.isNotEmpty()) labels.put(k, OrcaPoCatalog.translateEngineText(v))
            }
        }
        return cfg
    }

    suspend fun getConfig(type: String, obj: Int? = null, vol: Int? = null, range: JSONArray? = null): JSONObject {
        requireReady()
        val cfg = if (obj != null && obj >= 0) {
            val args = jobj("obj" to obj, "vol" to (vol ?: -1))
            if (range != null && range.length() == 2) args.put("range", range)
            engine.obj("objconfig.get", args)
        } else {
            engine.obj("config.get", jobj("type" to type))
        }
        return translateConfigLabels(cfg)
    }

    private suspend fun engineObjOrEmpty(cmd: String, args: JSONObject = JSONObject()): JSONObject =
        (engine.call(cmd, args) as? JSONObject) ?: JSONObject()

    private suspend fun invalidateSliceState(plate: Int? = null, allPlates: Boolean = false) {
        val targetPlate = plate ?: project.optInt("current_plate", 0)
        if (allPlates) {
            sliceResults.clear()
        } else {
            sliceResults.remove(targetPlate)
        }
        synchronized(sliceWarnings) { sliceWarnings.clear() }
        pendingPrintAfterSlice = false
        val wasPreview = previewShown
        previewShown = false
        preview = JSONObject()
        sliceEvent = null
        if (wasPreview) {
            runCatching { engine.call("slice.preview_shown", jobj("shown" to false)) }
            runCatching {
                engine.withGl {
                    Native.vpPreview(false, targetPlate)
                }
            }
        }
    }

    suspend fun setConfig(
        type: String,
        key: String,
        value: Any,
        index: Int? = null,
        obj: Int? = null,
        vol: Int? = null,
        range: JSONArray? = null
    ): JSONObject {
        requireReady()
        val args = jobj("key" to key, "value" to value)
        if (index != null && index >= 0) args.put("index", index)
        val cfg = if (obj != null && obj >= 0) {
            args.put("obj", obj).put("vol", vol ?: -1)
            if (range != null && range.length() == 2) args.put("range", range)
            engine.obj("objconfig.set", args).also {
                project = engineObjOrEmpty("project.state")
            }
        } else {
            args.put("type", type)
            engine.obj("config.set", args).also {
                presets = engineObjOrEmpty("presets.state")
                project = engineObjOrEmpty("project.state")
            }
        }
        invalidateSliceState(allPlates = (obj == null))
        gizmoRevision++
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return JSONObject().put("config", translateConfigLabels(cfg)).put("state", buildStateJson())
    }

    suspend fun resetConfig(
        type: String,
        key: String,
        to: String = "preset",
        obj: Int? = null,
        vol: Int? = null,
        range: JSONArray? = null
    ): JSONObject {
        requireReady()
        val args = jobj("key" to key, "to" to to)
        val cfg = if (obj != null && obj >= 0) {
            args.put("obj", obj).put("vol", vol ?: -1)
            if (range != null && range.length() == 2) args.put("range", range)
            engine.obj("objconfig.reset", args).also {
                project = engineObjOrEmpty("project.state")
            }
        } else {
            args.put("type", type)
            engine.obj("config.reset", args).also {
                presets = engineObjOrEmpty("presets.state")
                project = engineObjOrEmpty("project.state")
            }
        }
        invalidateSliceState(allPlates = (obj == null))
        gizmoRevision++
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return JSONObject().put("config", translateConfigLabels(cfg)).put("state", buildStateJson())
    }

    suspend fun listPresets(type: String, all: Boolean = false): JSONArray {
        requireReady()
        val arr = engine.arr("presets.list", jobj("type" to type, "all" to all))
        if (type == "filament" && arr.length() == 0 && !all) {
            return engine.arr("presets.list", jobj("type" to type, "all" to true))
        }
        return arr
    }

    suspend fun selectPreset(type: String, name: String, slot: Int? = null): JSONObject {
        requireReady()
        val args = jobj("type" to type, "name" to name)
        if (slot != null) args.put("slot", slot)
        presets = engineObjOrEmpty("presets.select", args)
        project = engineObjOrEmpty("project.state")
        if (type == "printer") firstRun = false
        invalidateSliceState(allPlates = true)
        viewportVersion.incrementAndGet()
        emitSlicerStateDelayed()
        return buildStateJson()
    }

    suspend fun savePreset(type: String, name: String, toProject: Boolean = false): JSONObject {
        requireReady()
        presets = engine.obj("presets.save", jobj("type" to type, "name" to name, "to_project" to toProject))
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun deletePreset(type: String, name: String = ""): JSONObject {
        requireReady()
        val args = jobj("type" to type)
        if (name.isNotBlank()) args.put("name", name)
        presets = engine.obj("presets.delete", args)
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun discardPreset(type: String): JSONObject {
        requireReady()
        presets = engineObjOrEmpty("presets.discard", jobj("type" to type))
        project = engineObjOrEmpty("project.state")
        invalidateSliceState(allPlates = true)
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun setFilamentColor(slot: Int, colorHex: String): JSONObject {
        requireReady()
        presets = engineObjOrEmpty("presets.filament_color", jobj("slot" to slot, "color" to colorHex))
        invalidateSliceState(allPlates = true)
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun manageFilaments(action: String): JSONObject {
        requireReady()
        val cmd = if (action == "delete") "filaments.delete" else "filaments.add"
        val res = engineObjOrEmpty(cmd)
        res.optJSONObject("presets")?.let { presets = it }
        res.optJSONObject("project")?.let { project = it }
        invalidateSliceState(allPlates = true)
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return buildStateJson()
    }

    private fun firstSelectedObjIndex(): Int =
        project.optJSONArray("selection")?.optJSONObject(0)?.optInt("obj", -1) ?: -1

    private fun translatePlateDialogStrings(d: JSONObject): JSONObject {
        val copy = JSONObject(d.toString())
        copy.optJSONObject("strings")?.let { str ->
            val ks = str.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                val v = str.optString(k, "")
                if (v.isNotEmpty()) str.put(k, OrcaPoCatalog.translateEngineText(v))
            }
        }
        listOf("bed_labels", "print_seq_labels", "spiral_labels").forEach { key ->
            copy.optJSONArray(key)?.let { arr ->
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "")
                    if (s.isNotEmpty()) arr.put(i, OrcaPoCatalog.translateEngineText(s))
                }
            }
        }
        val mixedText = copy.optString("mixed_text", "")
        if (mixedText.isNotEmpty()) copy.put("mixed_text", OrcaPoCatalog.translateEngineText(mixedText))
        return copy
    }

    suspend fun projectAction(action: String, payload: JSONObject = JSONObject()): JSONObject {
        requireReady()
        val plate = payload.optInt("plate", project.optInt("current_plate", 0))
        val invalidates = action in setOf(
            "new", "undo", "redo", "cut", "paste", "arrange", "orient", "clear",
            "plate_delete", "plate_set", "plate_imex_mode", "plate_dialog_apply",
            "imex_ghost_set", "split_objects", "split_parts", "delete_selected",
            "translate_selected", "add_instance", "remove_instance"
        )
        val res: Any? = when (action) {
            "new" -> {
                activeGizmo = ""
                cutEditing = false
                assembleView = false
                invalidateSliceState(allPlates = true)
                engine.call("project.new")
            }
            "undo" -> engine.call("project.undo")
            "redo" -> engine.call("project.redo")
            "cut" -> engine.call("clipboard.cut")
            "copy" -> engine.call("clipboard.copy")
            "paste" -> engine.call("clipboard.paste")
            "arrange" -> engine.call("arrange", jobj("plate" to plate))
            "orient" -> engine.call("orient", jobj("plate" to plate))
            "clear" -> {
                activeGizmo = ""
                cutEditing = false
                invalidateSliceState(plate = plate)
                engine.call("objects.delete_all")
            }
            "plate_select" -> {
                val r = engine.call("plate.select", jobj("plate" to plate))
                val canShow = sliceResults[plate]?.optString("state") == "done"
                if (!canShow) previewShown = false
                engine.withGl { Native.vpPreview(previewShown && canShow, plate) }
                r
            }
            "plate_add" -> engine.call("plate.add")
            "plate_delete" -> engine.call("plate.delete", jobj("plate" to plate))
            "plate_duplicate" -> engine.call("plate.duplicate")
            "plate_set" -> {
                val args = JSONObject(payload.toString()).apply { remove("action") }
                if (!args.has("plate")) args.put("plate", plate)
                engine.call("plate.set", args)
            }
            "plate_move_front" -> engine.call("plate.move_front", jobj("plate" to plate))
            "plate_imex_mode" -> {
                val args = jobj("plate" to plate)
                if (payload.optBoolean("menu")) {
                    args.put("menu", true)
                    val menuRes = engineObjOrEmpty("plate.imex_mode", args)
                    return OrcaPoCatalog.translateMenu(menuRes)
                }
                if (payload.has("mode")) args.put("mode", payload.optString("mode"))
                engine.call("plate.imex_mode", args)
            }
            "plate_dialog" -> {
                val dlg = engineObjOrEmpty("plate.dialog", jobj("plate" to plate))
                return translatePlateDialogStrings(dlg)
            }
            "plate_dialog_apply" -> {
                val args = JSONObject(payload.toString()).apply { remove("action") }
                if (!args.has("plate")) args.put("plate", plate)
                val applied = engineObjOrEmpty("plate.dialog_apply", args)
                if (applied.optBoolean("invalid")) {
                    val notice = applied.optString("notice", "")
                    if (notice.isNotEmpty()) applied.put("notice", OrcaPoCatalog.translateEngineText(notice))
                    return applied
                }
                applied
            }
            "imex_ghost_set" -> {
                val slot = if (payload.has("slot")) payload.optInt("slot") else payload.optInt("lane", 0)
                engine.call("imex.ghost_set", jobj("head" to payload.optInt("head"), "slot" to slot))
            }
            "split_objects" -> {
                val objIdx = payload.optInt("obj", firstSelectedObjIndex())
                if (objIdx < 0) throw IllegalArgumentException("No object selected")
                engine.call("object.split", jobj("obj" to objIdx))
            }
            "split_parts" -> {
                val objIdx = payload.optInt("obj", firstSelectedObjIndex())
                if (objIdx < 0) throw IllegalArgumentException("No object selected")
                engine.call("object.split", jobj("obj" to objIdx, "to_parts" to true))
            }
            "assemble_available" -> {
                refreshAssembleAvailable()
                return JSONObject().put("available", assembleAvailable).put("state", buildStateJson())
            }
            "assemble_set" -> {
                val on = when {
                    payload.has("view") -> payload.optBoolean("view")
                    payload.has("enabled") -> payload.optBoolean("enabled")
                    else -> !assembleView
                }
                val partMode = if (payload.has("part_mode")) payload.optBoolean("part_mode") else null
                val args = jobj("view" to on)
                if (partMode != null) args.put("part_mode", partMode)
                engine.call("assemble.set", args)
                assembleView = on
                if (partMode != null) assemblePartMode = partMode
                activeGizmo = ""
                cutEditing = false
                runCatching { engine.call("gizmo.set", jobj("name" to "")) }
                null
            }
            "select_all" -> engine.call("selection.all")
            "deselect" -> engine.call("selection.set", jobj("items" to JSONArray(), "add" to false))
            "select_object" -> {
                val objIdx = payload.optInt("obj", -1)
                val items = JSONArray()
                if (objIdx >= 0) {
                    items.put(
                        jobj(
                            "obj" to objIdx,
                            "inst" to payload.optInt("inst", -1),
                            "vol" to payload.optInt("vol", -1)
                        )
                    )
                }
                engine.call("selection.set", jobj("items" to items, "add" to payload.optBoolean("add", false)))
            }
            "delete_selected" -> engine.call("selection.delete")
            "translate_selected" -> {
                val delta = payload.optJSONArray("delta") ?: JSONArray().put(payload.optDouble("dx", 0.0))
                    .put(payload.optDouble("dy", 0.0))
                    .put(payload.optDouble("dz", 0.0))
                engine.call("selection.translate", jobj("delta" to delta))
            }
            "add_instance" -> engine.call("objects.instances", jobj("delta" to 1))
            "remove_instance" -> engine.call("objects.instances", jobj("delta" to -1))
            "view_set" -> {
                val key = payload.optString("key")
                val on = payload.optBoolean("on")
                val vo = engineObjOrEmpty("view.set", jobj("key" to key, "on" to on))
                viewOptions = vo
                null
            }
            else -> throw IllegalArgumentException("Unknown project action: $action")
        }
        if (res is JSONObject && res.has("objects")) {
            project = res
        } else {
            project = engineObjOrEmpty("project.state")
        }
        if ((project.optJSONArray("selection")?.length() ?: 0) == 0 && activeGizmo.isNotEmpty() && activeGizmo != "Measure") {
            activeGizmo = ""
            cutEditing = false
        }
        if (invalidates && action !in setOf("new", "clear")) {
            invalidateSliceState(plate = plate, allPlates = (action in setOf("undo", "redo", "plate_delete")))
        }
        if (action in setOf("undo", "redo", "arrange", "orient", "translate_selected", "split_objects", "split_parts", "paste", "add_instance", "remove_instance")) {
            gizmoRevision++
        }
        refreshAssembleAvailable()
        presets = engineObjOrEmpty("presets.state")
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun addCubePrimitive(shape: String = "Cube"): JSONObject {
        requireReady()
        val normalized = when (shape.trim().lowercase(Locale.ROOT)) {
            "cylinder" -> "Cylinder"
            "sphere" -> "Sphere"
            "cone" -> "Cone"
            "disc" -> "Disc"
            "torus" -> "Torus"
            else -> "Cube"
        }
        val r = engine.call("object.add_shape", jobj("shape" to normalized))
        if (r is JSONObject && r.has("objects")) {
            project = r
        } else {
            project = engineObjOrEmpty("project.state")
        }
        invalidateSliceState(plate = project.optInt("current_plate", 0))
        engine.withGl {
            Native.vpPreview(false, project.optInt("current_plate", 0))
            Native.vpZoomTo("plate")
        }
        gizmoRevision++
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun importUploadedFile(fileName: String, bytes: ByteArray, newProject: Boolean = false): JSONObject {
        requireReady()
        val cleanName = fileName.replace('\\', '/').substringAfterLast('/').replace(Regex("""[<>:"/|?*]"""), "_")
            .ifBlank { "model.stl" }
        val dir = File(engine.cacheDir, "import").apply { mkdirs() }
        val file = File(dir, cleanName)
        withContext(Dispatchers.IO) {
            file.writeBytes(bytes)
        }

        if (cleanName.endsWith(".zip", true)) {
            val zipList = engine.obj("zip.list", jobj("path" to file.absolutePath))
            return JSONObject().apply {
                put("zip", true)
                put("path", file.absolutePath)
                put("fileName", cleanName)
                put("entries", zipList.optJSONArray("entries") ?: JSONArray())
            }
        }

        if (cleanName.endsWith(".svg", true)) {
            val res = engineObjOrEmpty("gizmo.set", jobj("name" to "SVG", "path" to file.absolutePath, "type" to "part"))
            if (res.has("error")) throw IllegalStateException(res.getString("error"))
            project = if (res.has("objects")) res else engineObjOrEmpty("project.state")
            engine.call("gizmo.set", jobj("name" to ""))
            invalidateSliceState(plate = project.optInt("current_plate", 0))
            engine.withGl {
                Native.vpPreview(false, project.optInt("current_plate", 0))
                Native.vpZoomTo("plate")
            }
            gizmoRevision++
            viewportVersion.incrementAndGet()
            emitSlicerState()
            return JSONObject().put("state", buildStateJson())
        }

        val res = engineObjOrEmpty(
            "project.load",
            jobj(
                "paths" to JSONArray().put(file.absolutePath),
                "names" to JSONArray().put(cleanName),
                "new_project" to newProject
            )
        )
        if (res.optBoolean("canceled")) {
            return JSONObject().put("canceled", true).put("state", buildStateJson())
        }
        project = res
        presets = engineObjOrEmpty("presets.state")
        if (res.optBoolean("show_preview")) {
            previewShown = true
            sliceResults.clear()
        } else {
            invalidateSliceState(plate = project.optInt("current_plate", 0), allPlates = newProject)
        }
        engine.withGl {
            val plate = project.optInt("current_plate", 0)
            Native.vpPreview(previewShown, plate)
            Native.vpZoomTo("plate")
        }
        gizmoRevision++
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return JSONObject().put("state", buildStateJson())
    }

    suspend fun importZipEntries(path: String, entries: JSONArray): JSONObject {
        requireReady()
        val res = engineObjOrEmpty("zip.extract", jobj("path" to path, "entries" to entries))
        project = if (res.has("objects")) res else engineObjOrEmpty("project.state")
        presets = engineObjOrEmpty("presets.state")
        invalidateSliceState(plate = project.optInt("current_plate", 0))
        engine.withGl {
            Native.vpPreview(false, project.optInt("current_plate", 0))
            Native.vpZoomTo("plate")
        }
        gizmoRevision++
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun sliceStart(plate: Int = project.optInt("current_plate", 0), printAfter: Boolean = false): JSONObject {
        requireReady()
        synchronized(sliceWarnings) { sliceWarnings.clear() }
        sliceResults.remove(plate)
        pendingPrintAfterSlice = printAfter
        slicing = true
        emitSlicerState()
        return try {
            val r = engine.call("slice.start", jobj("plate" to plate))
            if (r != true) {
                slicing = false
                if (r is JSONObject && r.optBoolean("canceled")) {
                    pendingPrintAfterSlice = false
                }
            }
            emitSlicerState()
            buildStateJson()
        } catch (t: Throwable) {
            slicing = false
            pendingPrintAfterSlice = false
            emitSlicerState()
            throw t
        }
    }

    suspend fun sliceCancel(): JSONObject {
        requireReady()
        pendingPrintAfterSlice = false
        engine.call("slice.cancel")
        slicing = false
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun exportGcodeFile(plate: Int = project.optInt("current_plate", 0)): Pair<String, ByteArray> {
        requireReady()
        val rawName = runCatching { engine.call("slice.gcode_name", jobj("plate" to plate)) as? String }
            .getOrNull().orEmpty().ifBlank { "plate_${plate + 1}.gcode" }
        val safeName = rawName.replace('\\', '/').substringAfterLast('/').replace(Regex("""[<>:"/|?*]"""), "_")
        val outFile = File(engine.exportsDir.apply { mkdirs() }, safeName)
        if (outFile.exists()) outFile.delete()
        engine.call("slice.export_gcode", jobj("plate" to plate, "path" to outFile.absolutePath, "name" to safeName))
        if (!outFile.isFile || outFile.length() == 0L) {
            throw IllegalStateException("G-code export produced empty file")
        }
        val bytes = withContext(Dispatchers.IO) { outFile.readBytes() }
        return safeName to bytes
    }

    suspend fun exportProject3mf(): Pair<String, ByteArray> {
        requireReady()
        val base = project.optString("project", "Untitled").ifBlank { "Untitled" }.removeSuffix(".3mf")
        val safeName = "${base.replace(Regex("""[<>:"/\\|?*]"""), "_")}.3mf"
        val outFile = File(engine.exportsDir.apply { mkdirs() }, safeName)
        if (outFile.exists()) outFile.delete()
        engine.call("project.save", jobj("path" to outFile.absolutePath, "name" to safeName))
        if (!outFile.isFile || outFile.length() == 0L) {
            throw IllegalStateException("3MF export produced empty file")
        }
        val bytes = withContext(Dispatchers.IO) { outFile.readBytes() }
        return safeName to bytes
    }

    suspend fun exportStlFile(drc: Boolean = false, selectionOnly: Boolean = false): Pair<String, ByteArray> {
        requireReady()
        val ext = if (drc) "drc" else "stl"
        val base = project.optString("project", "Untitled").ifBlank { "Untitled" }.removeSuffix(".3mf")
        val safeName = "${base.replace(Regex("""[<>:"/\\|?*]"""), "_")}.$ext"
        val outFile = File(engine.exportsDir.apply { mkdirs() }, safeName)
        if (outFile.exists()) outFile.delete()
        val args = jobj("path" to outFile.absolutePath, "selection_only" to selectionOnly)
        if (drc) args.put("format", "drc")
        engine.call("export.stl", args)
        if (!outFile.isFile || outFile.length() == 0L) {
            throw IllegalStateException("${ext.uppercase(Locale.ROOT)} export produced empty file")
        }
        val bytes = withContext(Dispatchers.IO) { outFile.readBytes() }
        return safeName to bytes
    }

    suspend fun exportGeneric3mf(): Pair<String, ByteArray> {
        requireReady()
        val base = project.optString("project", "Untitled").ifBlank { "Untitled" }.removeSuffix(".3mf")
        val safeName = "${base.replace(Regex("""[<>:"/\\|?*]"""), "_")}_generic.3mf"
        val outFile = File(engine.exportsDir.apply { mkdirs() }, safeName)
        if (outFile.exists()) outFile.delete()
        engine.call("export.generic_3mf", jobj("path" to outFile.absolutePath, "name" to safeName))
        if (!outFile.isFile || outFile.length() == 0L) {
            throw IllegalStateException("Generic 3MF export produced empty file")
        }
        val bytes = withContext(Dispatchers.IO) { outFile.readBytes() }
        return safeName to bytes
    }

    suspend fun exportSliced3mf(allPlates: Boolean = false, plate: Int = project.optInt("current_plate", 0)): Pair<String, ByteArray> {
        requireReady()
        val base = project.optString("project", "Untitled").ifBlank { "Untitled" }.removeSuffix(".3mf")
        val safeName = "${base.replace(Regex("""[<>:"/\\|?*]"""), "_")}.gcode.3mf"
        val outFile = File(engine.exportsDir.apply { mkdirs() }, safeName)
        if (outFile.exists()) outFile.delete()
        val args = if (allPlates) jobj("all" to true) else jobj("plate" to plate)
        args.put("path", outFile.absolutePath).put("name", safeName)
        engine.call("project.export_sliced", args)
        if (!outFile.isFile || outFile.length() == 0L) {
            throw IllegalStateException("Sliced 3MF export produced empty file")
        }
        val bytes = withContext(Dispatchers.IO) { outFile.readBytes() }
        return safeName to bytes
    }

    private fun pruneExpiredPreflightSessions() {
        val cutoff = System.currentTimeMillis() - 15L * 60_000L
        pendingPreflightSessions.entries.removeIf { it.value.createdAtMs < cutoff }
    }

    suspend fun uploadToKlipper(plate: Int = project.optInt("current_plate", 0), startPrint: Boolean): JSONObject {
        val profile = backend.activeProfile()
            ?: throw IllegalStateException("No active Klipper printer profile")
        if (profile.isSnapmakerCloud) {
            if (profile.snapmakerSn.isBlank()) {
                throw IllegalStateException("Snapmaker Cloud SN is not configured for profile ${profile.name}")
            }
            if (!backend.snapmakerCloud.isSignedIn) {
                throw IllegalStateException("Snapmaker Cloud account is not signed in")
            }
        } else if (profile.effectiveEndpoint().isBlank()) {
            throw IllegalStateException("Printer endpoint is not configured")
        }
        val (fileName, bytes) = exportGcodeFile(plate)
        val cfg = backend.config
        val printerState = backend.moonraker.state.value
        if (WebMultiAcePreflight.enabled(cfg.multiacePreflight, printerState.multiAce.mode)) {
            if (profile.isSnapmakerCloud) {
                throw IllegalStateException("multiACE preflight vyžaduje LAN nebo Cloudflare připojení.")
            }
            pruneExpiredPreflightSessions()
            val prepared = withContext(Dispatchers.IO) {
                WebMultiAcePreflight.prepare(
                    profile = profile,
                    originalFilename = fileName,
                    gcodeBytes = bytes,
                    selectMode = cfg.multiaceSelect,
                    tolerance = cfg.multiaceTolerance
                )
            }
            return when (prepared) {
                is PreflightPrepared.PickerRequired -> {
                    val sessionId = UUID.randomUUID().toString()
                    pendingPreflightSessions[sessionId] = PendingPreflightSession(
                        sessionId = sessionId,
                        profileId = profile.id,
                        startPrint = startPrint,
                        prepared = prepared
                    )
                    JSONObject().apply {
                        put("ok", true)
                        put("status", "picker_required")
                        put("sessionId", sessionId)
                        put("startPrint", startPrint)
                        put("picker", prepared.picker.toJson())
                    }
                }
                is PreflightPrepared.Ready -> {
                    completePreflightAndUpload(
                        profile = profile,
                        prepared = prepared,
                        assignment = prepared.assignment,
                        planName = prepared.planName,
                        startPrint = startPrint
                    )
                }
            }
        }

        val (ok, err) = backend.moonraker.uploadFileBytes("gcodes", fileName, bytes, startPrint)
        if (!ok) {
            throw IllegalStateException(err ?: "Upload to Klipper failed")
        }
        emitNotification(
            "success",
            profile.name,
            if (startPrint) "Uploaded & started: $fileName" else "Uploaded: $fileName"
        )
        return JSONObject().apply {
            put("ok", true)
            put("filename", fileName)
            put("started", startPrint)
            put("bytes", bytes.size)
        }
    }

    suspend fun confirmPreflight(
        sessionId: String,
        rawAssignment: Map<String, String>,
        planName: String?
    ): JSONObject {
        pruneExpiredPreflightSessions()
        val session = pendingPreflightSessions.remove(sessionId)
            ?: throw IllegalStateException("Preflight session expired or not found")
        val profile = backend.activeProfile()
            ?: throw IllegalStateException("No active Klipper printer profile")
        if (profile.id != session.profileId) {
            throw IllegalStateException("Active printer profile changed")
        }
        val (assignment, chosenPlan) = WebMultiAcePreflight.validateUserAssignment(
            prepared = session.prepared,
            rawAssignment = rawAssignment,
            chosenPlan = planName
        )
        return completePreflightAndUpload(
            profile = profile,
            prepared = session.prepared,
            assignment = assignment,
            planName = chosenPlan,
            startPrint = session.startPrint
        )
    }

    fun cancelPreflight(sessionId: String): JSONObject {
        pendingPreflightSessions.remove(sessionId)
        return JSONObject().put("ok", true)
    }

    private suspend fun completePreflightAndUpload(
        profile: PrinterProfile,
        prepared: PreflightPrepared,
        assignment: Map<String, Any>,
        planName: String,
        startPrint: Boolean
    ): JSONObject {
        val currentState = backend.moonraker.state.value.printState
        if (startPrint && (currentState == "printing" || currentState == "paused")) {
            throw IllegalStateException("Printer is busy ($currentState); nothing was started")
        }
        val exec = withContext(Dispatchers.IO) {
            WebMultiAcePreflight.executePrint(prepared, assignment, planName)
        }
        val (ok, err) = backend.moonraker.uploadFileBytes(
            root = "gcodes",
            path = exec.preparedFilename,
            bytes = exec.rewrittenBytes,
            startPrint = false
        )
        if (!ok) {
            throw IllegalStateException(err ?: "Upload to Klipper failed")
        }
        if (startPrint) {
            withContext(Dispatchers.IO) {
                WebMultiAcePreflight.revalidate(profile, exec.origin, exec.liveCanonicalKey)
            }
            val busyAfter = backend.moonraker.state.value.printState
            if (busyAfter == "printing" || busyAfter == "paused") {
                throw IllegalStateException("Printer became busy ($busyAfter); file uploaded but nothing was started")
            }
            backend.moonraker.sendGcode(exec.resetMapScript)
            backend.moonraker.startPrint(exec.preparedFilename)
        }
        emitNotification(
            "success",
            profile.name,
            if (startPrint) "multiACE & started: ${exec.preparedFilename}" else "multiACE uploaded: ${exec.preparedFilename}"
        )
        return JSONObject().apply {
            put("ok", true)
            put("status", "uploaded")
            put("preflight", true)
            put("filename", exec.preparedFilename)
            put("started", startPrint)
            put("bytes", exec.rewrittenBytes.size)
        }
    }

    // ---- Klipper / Moonraker / Multi-ACE Synchronization ----

    suspend fun syncWithKlipper(mode: String): JSONObject {
        requireReady()
        val profile = backend.activeProfile()
            ?: throw IllegalStateException("No active Klipper printer profile")
        syncBusy = true
        emitSlicerState()
        try {
            val wantFilaments = mode in listOf("all", "filaments", "ace", "heads")
            if (wantFilaments) {
                runCatching { backend.moonraker.refreshAceStateNow(2500L) }
            }
            val st = backend.moonraker.state.value
            val msgs = mutableListOf<String>()
            if (mode == "host" || mode == "all") {
                msgs += syncHostInternal(profile)
            }
            if (mode == "bed" || mode == "all") {
                msgs += applyBedSizeInternal(st)
            }
            if (wantFilaments) {
                val filSource = when (mode) {
                    "ace" -> "ace"
                    "heads" -> "heads"
                    else -> "auto"
                }
                msgs += syncFilamentsInternal(st, filSource)
            }
            lastSyncMessage = msgs.filter { it.isNotBlank() }.joinToString(" • ")
            presets = engineObjOrEmpty("presets.state")
            project = engineObjOrEmpty("project.state")
            if (wantFilaments || mode == "bed" || mode == "all") {
                invalidateSliceState(allPlates = true)
            }
            syncBusy = false
            viewportVersion.incrementAndGet()
            emitSlicerState()
            return JSONObject().apply {
                put("ok", true)
                put("message", lastSyncMessage)
                put("state", buildStateJson())
            }
        } finally {
            if (syncBusy) {
                syncBusy = false
                emitSlicerState()
            }
        }
    }

    private suspend fun syncHostInternal(profile: PrinterProfile): String {
        if (profile.isSnapmakerCloud) {
            val label = profile.snapmakerDeviceName.ifBlank { profile.snapmakerSn }.ifBlank { profile.name }
            return "Host: Snapmaker Cloud ($label)"
        }
        val url = profile.effectiveEndpoint().trim()
        if (url.isBlank()) return "No Klipper URL"
        var dialogOpen = false
        return try {
            var d = engine.obj("printhost.dialog")
            dialogOpen = true

            val fields0 = d.optJSONArray("fields") ?: JSONArray()
            val hostTypeField = (0 until fields0.length())
                .map { fields0.getJSONObject(it) }
                .firstOrNull { it.optString("key") == "host_type" }
            if (hostTypeField != null) {
                val opts = hostTypeField.optJSONArray("options") ?: JSONArray()
                val optStrs = List(opts.length()) { opts.optString(it) }
                val idx = optStrs.indexOfFirst { it.contains("moonraker", true) }
                    .takeIf { it >= 0 }
                    ?: optStrs.indexOfFirst { it.contains("klipper", true) }.takeIf { it >= 0 }
                    ?: optStrs.indexOfFirst { it.contains("octoprint", true) }
                if (idx != null && idx >= 0 && hostTypeField.optInt("value", -1) != idx) {
                    d = engine.obj("printhost.set", jobj("key" to "host_type", "value" to idx))
                }
            }

            val safeName = profile.name.trim().replace(Regex("""[<>:"/\\|?*]"""), "_").ifBlank { "Klipper" }
            if (d.optString("name").trim() != safeName) {
                d = engine.obj("printhost.set", jobj("key" to "name", "value" to safeName))
            }

            suspend fun setField(key: String, value: String) {
                val arr = d.optJSONArray("fields") ?: return
                val f = (0 until arr.length()).map { arr.getJSONObject(it) }
                    .firstOrNull { it.optString("key") == key } ?: return
                if (!f.optBoolean("shown", true) || !f.optBoolean("enabled", true)) return
                if (f.optString("value") == value) return
                d = engine.obj("printhost.set", jobj("key" to key, "value" to value))
            }

            setField("print_host", url)
            setField("printhost_port", "")
            setField("print_host_webui", url)
            if (profile.useRemote && profile.remoteToken.isNotBlank()) {
                setField("printhost_apikey", profile.remoteToken.trim())
            }

            val buttons = d.optJSONObject("buttons") ?: JSONObject()
            val okEnabled = buttons.optJSONObject("ok")?.optBoolean("enabled", true) ?: true
            val validMsg = d.optString("valid").trim()
            if (!okEnabled) {
                runCatching { engine.call("printhost.close") }
                dialogOpen = false
                return validMsg.ifBlank { "Host validation failed" }
            }
            presets = engine.obj("printhost.ok")
            dialogOpen = false
            runCatching { device = engine.obj("device.state") }
            "Host: ${profile.name}"
        } catch (e: Exception) {
            if (dialogOpen) runCatching { engine.call("printhost.close") }
            "Host sync error: ${e.message}"
        }
    }

    private suspend fun applyBedSizeInternal(st: PrinterState): String {
        val minX = st.bedMinX.roundToInt()
        val minY = st.bedMinY.roundToInt()
        val maxX = st.bedMaxX.roundToInt()
        val maxY = st.bedMaxY.roundToInt()
        val maxZ = st.bedMaxZ.roundToInt().coerceIn(50, 2000)
        if (maxX - minX < 50 || maxY - minY < 50) {
            return "Invalid bed dimensions (${maxX - minX}x${maxY - minY})"
        }
        val area = JSONArray()
            .put("${minX}x${minY}")
            .put("${maxX}x${minY}")
            .put("${maxX}x${maxY}")
            .put("${minX}x${maxY}")
        engine.obj("config.set", jobj("type" to "printer", "key" to "printable_area", "value" to area))
        engine.obj("config.set", jobj("type" to "printer", "key" to "printable_height", "value" to maxZ.toString()))
        val nozzleStr = String.format(Locale.US, "%.2f", st.nozzleDiameter).trimEnd('0').trimEnd('.')
        runCatching {
            engine.obj("config.set", jobj("type" to "printer", "key" to "nozzle_diameter", "index" to 0, "value" to nozzleStr))
        }
        return "Bed: ${maxX - minX}×${maxY - minY}×$maxZ mm (${nozzleStr}mm)"
    }

    private suspend fun syncFilamentsInternal(st: PrinterState, source: String = "auto"): String {
        val aceSlots = mutableListOf<Triple<Int, AceSlotInfo, Boolean>>()
        var globalIdx = 0
        val activeGlobal = st.multiAce.headManual ?: st.multiAce.currentIndex
        for (unit in st.aceUnitStates) {
            for (slot in unit.slots) {
                aceSlots += Triple(globalIdx, slot, activeGlobal == globalIdx)
                globalIdx++
            }
        }
        if (source == "ace" && aceSlots.isEmpty()) return "No ACE slots found"
        val (useAce, rawTargets) = buildTargetFilaments(st, source)
        if (rawTargets.isEmpty()) return "No filaments found"

        var ps = engine.obj("presets.state")
        var area = ps.optJSONObject("filament_area") ?: JSONObject()
        var semm = area.optBoolean("semm", false)
        var count = (ps.optJSONArray("filaments")?.length() ?: 1).coerceAtLeast(1)

        if (rawTargets.size > count && !semm) {
            runCatching {
                val cfg = engine.obj("config.get", jobj("type" to "printer"))
                if (cfg.optJSONObject("values")?.has("single_extruder_multi_material") == true) {
                    engine.obj("config.set", jobj("type" to "printer", "key" to "single_extruder_multi_material", "value" to "1"))
                    ps = engine.obj("presets.state")
                    area = ps.optJSONObject("filament_area") ?: JSONObject()
                    semm = area.optBoolean("semm", false)
                    count = (ps.optJSONArray("filaments")?.length() ?: 1).coerceAtLeast(1)
                }
            }
        }

        val targets = if (semm || count > 1) {
            val wanted = rawTargets.size.coerceIn(1, 16)
            var guard = 0
            while (count < wanted && semm && !area.optBoolean("at_limit", false) && guard++ < 16) {
                val r = engine.obj("filaments.add")
                r.optJSONObject("presets")?.let { ps = it }
                area = ps.optJSONObject("filament_area") ?: JSONObject()
                val next = ps.optJSONArray("filaments")?.length() ?: count
                if (next <= count) break
                count = next
            }
            while (count > wanted && semm && count > 1 && guard++ < 32) {
                val r = engine.obj("filaments.delete")
                r.optJSONObject("presets")?.let { ps = it }
                area = ps.optJSONObject("filament_area") ?: JSONObject()
                val next = ps.optJSONArray("filaments")?.length() ?: count
                if (next >= count) break
                count = next
            }
            rawTargets.take(count)
        } else {
            val activeAceIdx = if (useAce) {
                aceSlots.firstOrNull { it.third && hasRealAceData(it.second) }?.first
                    ?: aceSlots.firstOrNull { hasRealAceData(it.second) }?.first
            } else null
            val activeHeadIdx = st.toolheads.indexOfFirst { it.objectName == st.activeExtruder }.takeIf { it >= 0 }
            val picked = when {
                activeAceIdx != null && activeAceIdx in rawTargets.indices -> rawTargets[activeAceIdx]
                !useAce && activeHeadIdx != null && activeHeadIdx in rawTargets.indices -> rawTargets[activeHeadIdx]
                else -> rawTargets.first()
            }
            listOf(picked)
        }

        val compatArr = listPresets("filament", all = false)
        val allArr = listPresets("filament", all = true)
        val mergedByName = LinkedHashMap<String, JSONObject>()
        for (i in 0 until allArr.length()) {
            val it = allArr.optJSONObject(i) ?: continue
            val n = it.optString("name")
            if (n.isNotBlank()) mergedByName[n] = it
        }
        for (i in 0 until compatArr.length()) {
            val it = compatArr.optJSONObject(i) ?: continue
            val n = it.optString("name")
            if (n.isNotBlank()) mergedByName[n] = it
        }
        val items = mergedByName.values.toList()
        var applied = 0
        for ((slotIdx, target) in targets.withIndex()) {
            val best = findBestFilamentPreset(items, target.material, target.subType, target.brand)
            if (best != null) {
                runCatching { ps = engine.obj("presets.select", jobj("type" to "filament", "name" to best, "slot" to slotIdx)) }
            }
            if (!target.colorHex.isNullOrBlank()) {
                runCatching { ps = engine.obj("presets.filament_color", jobj("slot" to slotIdx, "color" to target.colorHex)) }
            }
            applied++
        }
        presets = ps
        return if (useAce) {
            val extraCount = (applied - aceSlots.size).coerceAtLeast(0)
            if (extraCount > 0) "ACE: ${applied - extraCount} + Heads: $extraCount" else "ACE: $applied"
        } else {
            "Heads: $applied"
        }
    }

    private fun normalizeMaterial(raw: String): String {
        val u = raw.trim().uppercase(Locale.ROOT)
        return when {
            u.isBlank() -> "PLA"
            u.contains("PETG") -> "PETG"
            u.contains("PLA") -> "PLA"
            u.contains("ASA") -> "ASA"
            u.contains("ABS") -> "ABS"
            u.contains("TPU") || u.contains("TPE") || u.contains("FLEX") -> "TPU"
            u.contains("NYLON") || u == "PA" || u.startsWith("PA6") || u.startsWith("PA12") || u.contains("PA-") -> "PA"
            u.contains("PC") -> "PC"
            u.contains("PVA") -> "PVA"
            u.contains("HIPS") -> "HIPS"
            u.contains("PP") -> "PP"
            else -> u
        }
    }

    private fun findBestFilamentPreset(items: List<JSONObject>, rawMaterial: String, subType: String, brand: String): String? {
        if (items.isEmpty()) return null
        val base = normalizeMaterial(rawMaterial)
        val rawUpper = rawMaterial.trim().uppercase(Locale.ROOT)
        val subUpper = subType.trim().uppercase(Locale.ROOT)
        val brandUpper = brand.trim().uppercase(Locale.ROOT)
        val wordMatRegex = Regex("""\b${Regex.escape(base)}\b""")
        var bestName: String? = null
        var bestScore = Int.MIN_VALUE
        for (item in items) {
            val name = item.optString("name")
            if (name.isBlank()) continue
            val upper = "$name ${item.optString("label", name)}".uppercase(Locale.ROOT)
            val presetType = item.optString("filament_type").trim()
            val presetVendor = item.optString("filament_vendor").trim()
            var score = 0
            if (item.optBoolean("compatible", true)) score += 500
            if (item.optBoolean("user")) score += 40
            if (item.optBoolean("project")) score += 50
            if (presetType.isNotBlank()) {
                val normType = normalizeMaterial(presetType)
                if (normType == base) {
                    score += 1500
                    if (rawUpper.isNotBlank() && presetType.equals(rawUpper, ignoreCase = true)) score += 100
                } else {
                    score -= 1200
                }
            }
            if (wordMatRegex.containsMatchIn(upper)) score += 400
            if (rawUpper.isNotBlank() && rawUpper != base && Regex("""\b${Regex.escape(rawUpper)}\b""").containsMatchIn(upper)) score += 120
            if (subUpper.isNotBlank() && upper.contains(subUpper)) score += 90
            if (brandUpper.isNotBlank() && (presetVendor.equals(brandUpper, ignoreCase = true) || upper.contains(brandUpper))) score += 200
            else if (presetVendor.equals("Generic", ignoreCase = true) || upper.contains("GENERIC")) score += 130
            if (name.contains(" template @", ignoreCase = true)) score -= 120
            if (subUpper.isBlank()) {
                if (Regex("""\b(CF|GF)\b""").containsMatchIn(upper) || upper.contains("-CF") || upper.contains("-GF")) score -= 45
                if (upper.contains("SILK") || upper.contains("MARBLE") || upper.contains("GLOW")) score -= 20
            }
            if (score > bestScore) {
                bestScore = score
                bestName = name
            }
        }
        return bestName
    }

    suspend fun createKlipperPrinter(payload: JSONObject = JSONObject()): JSONObject {
        requireReady()
        val prof = backend.activeProfile()
        val st = backend.moonraker.state.value
        val model = payload.optString("model", "").ifBlank { prof?.name ?: "Klipper Printer" }
        val vendor = payload.optString("vendor", "").ifBlank { "Klipper" }
        val w = payload.optInt("bedX", (st.bedMaxX - st.bedMinX).roundToInt().coerceIn(50, 2000))
        val d = payload.optInt("bedY", (st.bedMaxY - st.bedMinY).roundToInt().coerceIn(50, 2000))
        val h = payload.optInt("height", st.bedMaxZ.roundToInt().coerceIn(50, 2000)).coerceIn(50, 2000)
        val originX = payload.optInt("originX", (-st.bedMinX).roundToInt())
        val originY = payload.optInt("originY", (-st.bedMinY).roundToInt())
        val defaultNozzle = String.format(Locale.US, "%.2f", st.nozzleDiameter).trimEnd('0').trimEnd('.').ifBlank { "0.4" }
        val nozzleStr = payload.optString("nozzle", defaultNozzle).ifBlank { defaultNozzle }

        var open = false
        engine.host.autoConfirm = true
        try {
            val initData = engine.obj("create_printer.open")
            open = true
            val nozzlesArr = initData.optJSONArray("nozzles") ?: JSONArray()
            val nozzles = List(nozzlesArr.length()) { nozzlesArr.optString(it) }
            val targetNozzleVal = nozzleStr.toDoubleOrNull() ?: 0.4
            val matchingNozzle = nozzles.firstOrNull {
                it.toDoubleOrNull()?.let { v -> abs(v - targetNozzleVal) < 0.02 } == true
            }
            var p1 = engine.obj(
                "create_printer.page1",
                jobj(
                    "type" to "printer",
                    "vendor" to "",
                    "model" to "",
                    "custom_printer" to true,
                    "custom_vendor" to vendor,
                    "custom_model" to model,
                    "printer" to "",
                    "nozzle" to (matchingNozzle ?: ""),
                    "custom_nozzle" to (matchingNozzle == null),
                    "nozzle_value" to nozzleStr,
                    "bed_x" to w.toString(),
                    "bed_y" to d.toString(),
                    "origin_x" to originX.toString(),
                    "origin_y" to originY.toString(),
                    "height" to h.toString(),
                    "bed_model" to "",
                    "bed_texture" to ""
                )
            )
            if (!p1.optBoolean("closed")) {
                if ((p1.optJSONArray("filaments")?.length() ?: 0) == 0 || (p1.optJSONArray("processes")?.length() ?: 0) == 0) {
                    val pv = p1.optJSONArray("preset_vendors")?.let { arr ->
                        (0 until arr.length()).map { arr.optString(it) }.firstOrNull { it.contains("Custom", true) }
                            ?: arr.optString(0)
                    }.orEmpty()
                    if (pv.isNotBlank()) {
                        p1 = engine.obj("create_printer.page2", jobj("vendor" to pv))
                        val pm = p1.optJSONArray("preset_models")?.let { arr ->
                            (0 until arr.length()).map { arr.optString(it) }
                                .firstOrNull { it.contains("Klipper", true) }
                                ?: arr.optString(0)
                        }.orEmpty()
                        if (pm.isNotBlank()) {
                            p1 = engine.obj("create_printer.page2", jobj("model" to pm))
                        }
                    }
                }
                val filArr = p1.optJSONArray("filaments") ?: JSONArray()
                val procArr = p1.optJSONArray("processes") ?: JSONArray()
                val filNames = JSONArray().apply {
                    for (i in 0 until filArr.length()) filArr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { put(it) }
                }
                val procNames = JSONArray().apply {
                    for (i in 0 until procArr.length()) procArr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { put(it) }
                }
                engine.obj("create_printer.create", jobj("filaments" to filNames, "processes" to procNames))
            }
            open = false
            firstRun = false
            presets = engineObjOrEmpty("presets.state")
            project = engineObjOrEmpty("project.state")
            invalidateSliceState(allPlates = true)
            if (prof != null) {
                runCatching { syncHostInternal(prof) }
            }
            viewportVersion.incrementAndGet()
            emitSlicerState()
            return buildStateJson()
        } catch (t: Throwable) {
            if (open) runCatching { engine.call("create_printer.close") }
            throw t
        } finally {
            engine.host.autoConfirm = false
        }
    }

    // ---- Headless 3D Viewport ----

    class ViewportActionOutcome(
        val json: JSONObject,
        val jpegBytes: ByteArray? = null,
        val viewportVersion: Long = 0L,
        val overlay: JSONObject? = null
    )

    fun currentViewportVersion(): Long = viewportVersion.get()

    suspend fun renderViewportFrame(width: Int, height: Int, quality: Int, interactive: Boolean = false): ByteArray? {
        requireReady()
        val maxDraws = if (interactive) 1 else 2
        return engine.renderJpegFrame(width, height, quality, maxDraws = maxDraws, afterDraw = {
            if (!interactive) {
                runCatching {
                    val raw = Native.vpOverlay()
                    if (raw.isNotBlank()) overlayCache = JSONObject(raw)
                }
            }
        })
    }

    private suspend fun refreshViewportOverlay(w: Int, h: Int) {
        runCatching {
            val raw = engine.withGl(w, h) { Native.vpOverlay() }
            if (raw.isNotBlank()) overlayCache = JSONObject(raw)
        }
    }

    suspend fun viewportAction(payload: JSONObject): JSONObject = viewportActionEx(payload).json

    suspend fun viewportActionEx(payload: JSONObject): ViewportActionOutcome {
        requireReady()
        val action = payload.optString("action", "")
        val w = payload.optInt("w", 960).coerceIn(160, 1920)
        val h = payload.optInt("h", 600).coerceIn(120, 1280)
        val returnFrame = payload.optBoolean("returnFrame", false)
        val interactive = payload.optBoolean("interactive", false)
        val skipState = payload.optBoolean("skipState", false)
        val quality = payload.optInt("q", if (interactive) 68 else 82).coerceIn(35, 95)
        val maxDraws = if (interactive) 1 else 2
        var picked: JSONObject? = null
        var dragMoved: String? = null
        var needProjectRefresh = false
        var extraPayload: JSONObject? = null

        fun updateOverlayInline() {
            if (!interactive) {
                runCatching {
                    val raw = Native.vpOverlay()
                    if (raw.isNotBlank()) overlayCache = JSONObject(raw)
                }
            }
        }

        if (returnFrame) {
            when (action) {
                "orbit" -> {
                    val dx = payload.optDouble("dx", 0.0)
                    val dy = payload.optDouble("dy", 0.0)
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { Native.vpOrbit(dx, dy) }, afterDraw = ::updateOverlayInline)
                    val ver = viewportVersion.incrementAndGet()
                    val json = JSONObject().put("ok", true).put("viewportVersion", ver).apply { if (!interactive) put("overlay", overlayCache) }
                    return ViewportActionOutcome(json, jpg, ver, if (!interactive) overlayCache else null)
                }
                "pan" -> {
                    val dx = payload.optDouble("dx", 0.0)
                    val dy = payload.optDouble("dy", 0.0)
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { Native.vpPan(dx, dy) }, afterDraw = ::updateOverlayInline)
                    val ver = viewportVersion.incrementAndGet()
                    val json = JSONObject().put("ok", true).put("viewportVersion", ver).apply { if (!interactive) put("overlay", overlayCache) }
                    return ViewportActionOutcome(json, jpg, ver, if (!interactive) overlayCache else null)
                }
                "zoom" -> {
                    val factor = payload.optDouble("factor", 1.0)
                    val x = payload.optDouble("x", -1.0)
                    val y = payload.optDouble("y", -1.0)
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { Native.vpZoom(factor, x, y) }, afterDraw = ::updateOverlayInline)
                    val ver = viewportVersion.incrementAndGet()
                    val json = JSONObject().put("ok", true).put("viewportVersion", ver).apply { if (!interactive) put("overlay", overlayCache) }
                    return ViewportActionOutcome(json, jpg, ver, if (!interactive) overlayCache else null)
                }
                "view" -> {
                    val name = payload.optString("name", "iso")
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { Native.vpView(name) }, afterDraw = ::updateOverlayInline)
                    val ver = viewportVersion.incrementAndGet()
                    val json = JSONObject().put("ok", true).put("viewportVersion", ver).put("overlay", overlayCache)
                    return ViewportActionOutcome(json, jpg, ver, overlayCache)
                }
                "zoom_to" -> {
                    val what = payload.optString("what", "plate")
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { Native.vpZoomTo(what) }, afterDraw = ::updateOverlayInline)
                    val ver = viewportVersion.incrementAndGet()
                    val json = JSONObject().put("ok", true).put("viewportVersion", ver).put("overlay", overlayCache)
                    return ViewportActionOutcome(json, jpg, ver, overlayCache)
                }
                "single_sided" -> {
                    val on = payload.optBoolean("on", false)
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { Native.vpSingleSided(on) }, afterDraw = ::updateOverlayInline)
                    val ver = viewportVersion.incrementAndGet()
                    val json = JSONObject().put("ok", true).put("viewportVersion", ver).put("overlay", overlayCache)
                    return ViewportActionOutcome(json, jpg, ver, overlayCache)
                }
                "drag_move" -> {
                    val x = payload.optDouble("x", 0.0)
                    val y = payload.optDouble("y", 0.0)
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { Native.vpDragMove(x, y) })
                    val ver = viewportVersion.incrementAndGet()
                    val json = JSONObject().put("ok", true).put("viewportVersion", ver)
                    return ViewportActionOutcome(json, jpg, ver, null)
                }
                "vlh_move" -> {
                    val x = payload.optDouble("x", 0.0)
                    val y = payload.optDouble("y", 0.0)
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { Native.vpLayersMove(x, y) })
                    val ver = viewportVersion.incrementAndGet()
                    val json = JSONObject().put("ok", true).put("viewportVersion", ver)
                    return ViewportActionOutcome(json, jpg, ver, null)
                }
                "paint_tap" -> {
                    val x = payload.optDouble("x", 0.0)
                    val y = payload.optDouble("y", 0.0)
                    var painted = false
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { painted = Native.vpPaintTap(x, y) })
                    if (painted) invalidateSliceState(plate = project.optInt("current_plate", 0))
                    val ver = viewportVersion.incrementAndGet()
                    val json = JSONObject().put("ok", true).put("painted", painted).put("viewportVersion", ver)
                    return ViewportActionOutcome(json, jpg, ver, null)
                }
                "preview_toggle" -> {
                    val shown = payload.optBoolean("shown", !previewShown)
                    val plate = payload.optInt("plate", project.optInt("current_plate", 0))
                    previewShown = shown
                    if (shown) {
                        activeGizmo = ""
                        cutEditing = false
                    }
                    engine.call("slice.preview_shown", jobj("shown" to shown))
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { Native.vpPreview(shown, plate) }, afterDraw = ::updateOverlayInline)
                    val ver = viewportVersion.incrementAndGet()
                    if (!skipState) emitSlicerState()
                    val json = JSONObject().put("ok", true).put("viewportVersion", ver).put("overlay", overlayCache)
                    return ViewportActionOutcome(json, jpg, ver, overlayCache)
                }
                "preview_set" -> {
                    val argsStr = (payload.optJSONObject("args") ?: JSONObject()).toString()
                    val jpg = engine.renderJpegFrame(w, h, quality, maxDraws, beforeDraw = { Native.previewSet(argsStr) })
                    val ver = viewportVersion.incrementAndGet()
                    if (!skipState) emitSlicerState()
                    val json = JSONObject().put("ok", true).put("viewportVersion", ver)
                    return ViewportActionOutcome(json, jpg, ver, null)
                }
            }
        }

        when (action) {
            "orbit" -> engine.withGl(w, h) {
                Native.vpOrbit(payload.optDouble("dx", 0.0), payload.optDouble("dy", 0.0))
            }
            "pan" -> engine.withGl(w, h) {
                Native.vpPan(payload.optDouble("dx", 0.0), payload.optDouble("dy", 0.0))
            }
            "zoom" -> engine.withGl(w, h) {
                Native.vpZoom(
                    payload.optDouble("factor", 1.0),
                    payload.optDouble("x", -1.0),
                    payload.optDouble("y", -1.0)
                )
            }
            "view" -> engine.withGl(w, h) {
                Native.vpView(payload.optString("name", "iso"))
            }
            "zoom_to" -> engine.withGl(w, h) {
                Native.vpZoomTo(payload.optString("what", "plate"))
            }
            "shift" -> engine.withGl(w, h) {
                Native.vpShift(payload.optBoolean("down", false))
            }
            "single_sided" -> engine.withGl(w, h) {
                Native.vpSingleSided(payload.optBoolean("on", false))
            }
            "paint_tap" -> {
                val x = payload.optDouble("x", 0.0)
                val y = payload.optDouble("y", 0.0)
                val painted = engine.withGl(w, h) { Native.vpPaintTap(x, y) }
                if (painted) {
                    invalidateSliceState(plate = project.optInt("current_plate", 0))
                    viewportVersion.incrementAndGet()
                }
                return ViewportActionOutcome(
                    JSONObject()
                        .put("ok", true)
                        .put("painted", painted)
                        .put("viewportVersion", viewportVersion.get())
                )
            }
            "vlh_press" -> {
                val x = payload.optDouble("x", 0.0)
                val y = payload.optDouble("y", 0.0)
                val started = engine.withGl(w, h) { Native.vpLayersPress(x, y) }
                viewportVersion.incrementAndGet()
                return ViewportActionOutcome(
                    JSONObject()
                        .put("ok", true)
                        .put("started", started)
                        .put("viewportVersion", viewportVersion.get())
                )
            }
            "vlh_move" -> {
                val x = payload.optDouble("x", 0.0)
                val y = payload.optDouble("y", 0.0)
                engine.withGl(w, h) { Native.vpLayersMove(x, y) }
                viewportVersion.incrementAndGet()
                return ViewportActionOutcome(
                    JSONObject()
                        .put("ok", true)
                        .put("viewportVersion", viewportVersion.get())
                )
            }
            "vlh_release" -> {
                engine.withGl(w, h) { Native.vpLayersRelease() }
                gizmoRevision++
                invalidateSliceState(plate = project.optInt("current_plate", 0))
                needProjectRefresh = true
            }
            "double_tap" -> {
                val x = payload.optDouble("x", 0.0)
                val y = payload.optDouble("y", 0.0)
                val rawHit = engine.withGl(w, h) { Native.vpPick(x, y) }
                val hit = runCatching { JSONObject(rawHit) }.getOrElse { JSONObject() }
                engine.withGl(w, h) {
                    Native.vpZoomTo(if (hit.optBoolean("hit")) "selection" else "plate")
                }
            }
            "pick" -> {
                val x = payload.optDouble("x", 0.0)
                val y = payload.optDouble("y", 0.0)
                val add = payload.optBoolean("add", false)
                if (!previewShown) {
                    when {
                        activeGizmo in setOf("Support painting", "Seam painting", "Color painting", "Fuzzy skin painting", "Texture displacement") -> {
                            val painted = engine.withGl(w, h) { Native.vpPaintTap(x, y) }
                            if (painted) {
                                gizmoRevision++
                                invalidateSliceState(plate = project.optInt("current_plate", 0))
                                viewportVersion.incrementAndGet()
                                emitSlicerState()
                                return ViewportActionOutcome(
                                    JSONObject()
                                        .put("ok", true)
                                        .put("painted", true)
                                        .put("handled", true)
                                        .put("viewportVersion", viewportVersion.get())
                                        .put("state", buildStateJson())
                                )
                            }
                        }
                        activeGizmo == "Measure" || activeGizmo == "Assemble" -> {
                            val r = engineObjOrEmpty("measure.tap", jobj("x" to x, "y" to y))
                            gizmoRevision++
                            viewportVersion.incrementAndGet()
                            emitSlicerState()
                            return ViewportActionOutcome(
                                JSONObject().put("ok", true).put("handled", true).put("gizmoData", r).put("viewportVersion", viewportVersion.get()).put("state", buildStateJson())
                            )
                        }
                        activeGizmo == "Brim ears" -> {
                            val r = engineObjOrEmpty("brim_ears.tap", jobj("x" to x, "y" to y))
                            gizmoRevision++
                            invalidateSliceState(plate = project.optInt("current_plate", 0))
                            viewportVersion.incrementAndGet()
                            emitSlicerState()
                            return ViewportActionOutcome(
                                JSONObject().put("ok", true).put("handled", true).put("gizmoData", r).put("viewportVersion", viewportVersion.get()).put("state", buildStateJson())
                            )
                        }
                        activeGizmo == "Mesh boolean" -> {
                            val r = engineObjOrEmpty("boolean.tap", jobj("x" to x, "y" to y))
                            gizmoRevision++
                            viewportVersion.incrementAndGet()
                            emitSlicerState()
                            return ViewportActionOutcome(
                                JSONObject().put("ok", true).put("handled", true).put("gizmoData", r).put("viewportVersion", viewportVersion.get()).put("state", buildStateJson())
                            )
                        }
                        activeGizmo == "Cut" && cutEditing -> {
                            val r = engineObjOrEmpty("gizmo.cut_connector_tap", jobj("x" to x, "y" to y))
                            gizmoRevision++
                            viewportVersion.incrementAndGet()
                            emitSlicerState()
                            return ViewportActionOutcome(
                                JSONObject().put("ok", true).put("handled", true).put("gizmoData", r).put("viewportVersion", viewportVersion.get()).put("state", buildStateJson())
                            )
                        }
                    }
                }
                val rawHit = engine.withGl(w, h) { Native.vpPick(x, y) }
                val hit = runCatching { JSONObject(rawHit) }.getOrElse { JSONObject() }
                picked = hit
                if (!previewShown) {
                    val flatten = hit.optJSONObject("flatten")
                    val plateIcon = hit.optString("plate_icon", "")
                    val hitPlate = hit.optInt("plate", -1)
                    when {
                        flatten != null -> {
                            val r = engineObjOrEmpty(
                                "object.lay_on_face",
                                jobj(
                                    "obj" to flatten.getInt("obj"),
                                    "inst" to flatten.getInt("inst"),
                                    "normal" to flatten.getJSONArray("normal")
                                )
                            )
                            project = if (r.has("objects")) r else engineObjOrEmpty("project.state")
                            gizmoRevision++
                            invalidateSliceState(plate = project.optInt("current_plate", 0))
                            needProjectRefresh = true
                        }
                        hit.has("imex_ghost") -> {
                            val ghost = engineObjOrEmpty("imex.ghost", jobj("head" to hit.getInt("imex_ghost")))
                            extraPayload = JSONObject().put("imex_ghost", ghost.put("x", x).put("y", y))
                        }
                        plateIcon.isNotEmpty() && hitPlate >= 0 -> {
                            if (hitPlate != project.optInt("current_plate")) {
                                val psr = engineObjOrEmpty("plate.select", jobj("plate" to hitPlate))
                                if (psr.has("objects")) project = psr
                            }
                            when (plateIcon) {
                                "close" -> {
                                    project = engineObjOrEmpty("plate.delete", jobj("plate" to hitPlate)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                                    invalidateSliceState(allPlates = true)
                                    gizmoRevision++
                                }
                                "orient" -> {
                                    project = engineObjOrEmpty("orient", jobj("plate" to hitPlate)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                                    invalidateSliceState(plate = hitPlate)
                                    gizmoRevision++
                                }
                                "arrange" -> {
                                    project = engineObjOrEmpty("arrange", jobj("plate" to hitPlate)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                                    invalidateSliceState(plate = hitPlate)
                                    gizmoRevision++
                                }
                                "lock" -> {
                                    val locked = project.optJSONArray("plates")?.optJSONObject(hitPlate)?.optBoolean("locked") ?: false
                                    project = engineObjOrEmpty("plate.set", jobj("plate" to hitPlate, "locked" to !locked)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                                }
                                "move_front" -> {
                                    project = engineObjOrEmpty("plate.move_front", jobj("plate" to hitPlate)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                                    invalidateSliceState(plate = hitPlate)
                                    gizmoRevision++
                                }
                                "imex_mode" -> {
                                    project = engineObjOrEmpty("plate.imex_mode", jobj("plate" to hitPlate)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                                    invalidateSliceState(plate = hitPlate)
                                }
                                "settings" -> extraPayload = JSONObject().put("openPlateSettings", hitPlate)
                            }
                            needProjectRefresh = true
                        }
                        else -> {
                            val items = JSONArray()
                            if (hit.optBoolean("hit") && assembleView && assemblePartMode) {
                                items.put(jobj("obj" to hit.getInt("obj"), "inst" to hit.optInt("inst", 0), "vol" to hit.getInt("vol")))
                                project = engineObjOrEmpty("selection.set", jobj("items" to items, "add" to add)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                            } else if (hit.optBoolean("hit")) {
                                items.put(jobj("obj" to hit.getInt("obj"), "inst" to -1, "vol" to -1))
                                project = engineObjOrEmpty("selection.set", jobj("items" to items, "add" to add)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                            } else if (hitPlate >= 0 && hitPlate != project.optInt("current_plate")) {
                                engineObjOrEmpty("plate.select", jobj("plate" to hitPlate))
                                project = engineObjOrEmpty("selection.set", jobj("items" to items, "add" to false)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                            } else {
                                project = engineObjOrEmpty("selection.set", jobj("items" to items, "add" to false)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                            }
                            if ((project.optJSONArray("selection")?.length() ?: 0) == 0 && activeGizmo.isNotEmpty() && activeGizmo != "Measure") {
                                activeGizmo = ""
                                cutEditing = false
                            }
                            needProjectRefresh = true
                        }
                    }
                }
            }
            "right_click" -> {
                val x = payload.optDouble("x", 0.0)
                val y = payload.optDouble("y", 0.0)
                if (previewShown) {
                    return ViewportActionOutcome(JSONObject().put("ok", true).put("items", JSONArray()))
                }
                val rawHit = engine.withGl(w, h) { Native.vpPick(x, y) }
                val hit = runCatching { JSONObject(rawHit) }.getOrElse { JSONObject() }
                if (hit.optString("plate_icon") == "imex_mode") {
                    val p = hit.optInt("plate")
                    val im = OrcaPoCatalog.translateMenu(engineObjOrEmpty("plate.imex_mode", jobj("plate" to p, "menu" to true)))
                    return ViewportActionOutcome(JSONObject().put("ok", true).put("ui", "imex_mode").put("plate", p).put("imexMenu", im))
                }
                if (activeGizmo == "Brim ears") {
                    val r = engineObjOrEmpty("brim_ears.tap", jobj("x" to x, "y" to y, "remove" to true))
                    gizmoRevision++
                    invalidateSliceState(plate = project.optInt("current_plate", 0))
                    viewportVersion.incrementAndGet()
                    refreshViewportOverlay(w, h)
                    emitSlicerState()
                    return ViewportActionOutcome(JSONObject().put("ok", true).put("handled", true).put("gizmoData", r).put("viewportVersion", viewportVersion.get()).put("state", buildStateJson()))
                }
                if (activeGizmo == "Cut" && !cutEditing) {
                    val r = engineObjOrEmpty("gizmo.cut_part_toggle", jobj("x" to x, "y" to y))
                    gizmoRevision++
                    invalidateSliceState(plate = project.optInt("current_plate", 0))
                    viewportVersion.incrementAndGet()
                    refreshViewportOverlay(w, h)
                    emitSlicerState()
                    return ViewportActionOutcome(JSONObject().put("ok", true).put("handled", true).put("gizmoData", r).put("viewportVersion", viewportVersion.get()).put("state", buildStateJson()))
                }
                if (activeGizmo == "Cut" && cutEditing) {
                    val r = engineObjOrEmpty("gizmo.cut_connector_tap", jobj("x" to x, "y" to y, "delete" to true))
                    gizmoRevision++
                    viewportVersion.incrementAndGet()
                    refreshViewportOverlay(w, h)
                    emitSlicerState()
                    return ViewportActionOutcome(JSONObject().put("ok", true).put("handled", true).put("gizmoData", r).put("viewportVersion", viewportVersion.get()).put("state", buildStateJson()))
                }
                if (hit.optBoolean("hit")) {
                    val sel = project.optJSONArray("selection")
                    val already = sel != null && (0 until sel.length()).any { sel.getJSONObject(it).optInt("obj") == hit.getInt("obj") }
                    if (!already) {
                        val items = JSONArray().put(jobj("obj" to hit.getInt("obj"), "inst" to -1, "vol" to -1))
                        project = engineObjOrEmpty("selection.set", jobj("items" to items, "add" to payload.optBoolean("add", false))).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                    }
                } else {
                    project = engineObjOrEmpty("selection.set", jobj("items" to JSONArray(), "add" to false)).let { if (it.has("objects")) it else engineObjOrEmpty("project.state") }
                    if (activeGizmo.isNotEmpty() && activeGizmo != "Measure") {
                        activeGizmo = ""
                        cutEditing = false
                    }
                }
                val menuJson = objectMenuGet()
                viewportVersion.incrementAndGet()
                emitSlicerState()
                return ViewportActionOutcome(
                    JSONObject()
                        .put("ok", true)
                        .put("hit", hit)
                        .put("menu", menuJson)
                        .put("viewportVersion", viewportVersion.get())
                        .put("state", buildStateJson())
                )
            }
            "drag_start" -> {
                val started = engine.withGl(w, h) {
                    Native.vpDragStart(payload.optDouble("x", 0.0), payload.optDouble("y", 0.0))
                }
                return ViewportActionOutcome(JSONObject().put("started", started))
            }
            "drag_move" -> engine.withGl(w, h) {
                Native.vpDragMove(payload.optDouble("x", 0.0), payload.optDouble("y", 0.0))
            }
            "drag_end" -> {
                dragMoved = engine.withGl(w, h) { Native.vpDragEnd() }
                val trimmed = dragMoved.trim()
                if (trimmed.startsWith("[")) {
                    val delta = runCatching { JSONArray(trimmed) }.getOrNull()
                    if (delta != null && (abs(delta.optDouble(0)) + abs(delta.optDouble(1)) > 1e-6)) {
                        val r = engineObjOrEmpty("selection.translate", jobj("delta" to delta))
                        project = if (r.has("objects")) r else engineObjOrEmpty("project.state")
                        needProjectRefresh = true
                    }
                } else if (trimmed.startsWith("{")) {
                    val g = runCatching { JSONObject(trimmed) }.getOrNull()
                    if (g != null) {
                        when {
                            g.has("connector") -> {
                                engineObjOrEmpty("gizmo.cut_connector_move", jobj("index" to g.getInt("connector"), "pos" to g.getJSONArray("pos")))
                                gizmoRevision++
                                needProjectRefresh = true
                            }
                            g.optString("gizmo") in listOf("cut", "brim_ears", "layers", "text", "svg") -> {
                                gizmoRevision++
                                needProjectRefresh = true
                            }
                            g.has("wipe_tower") -> {
                                val r = engineObjOrEmpty("wipe_tower.move", jobj("plate" to g.getInt("wipe_tower"), "delta" to g.getJSONArray("delta")))
                                project = if (r.has("objects")) r else engineObjOrEmpty("project.state")
                                needProjectRefresh = true
                            }
                            g.has("matrix") -> {
                                val r = engineObjOrEmpty("selection.transform_world", jobj("matrix" to g.getJSONArray("matrix"), "name" to g.optString("name")))
                                project = if (r.has("objects")) r else engineObjOrEmpty("project.state")
                                needProjectRefresh = true
                            }
                        }
                    }
                }
                if (needProjectRefresh) {
                    gizmoRevision++
                    invalidateSliceState(plate = project.optInt("current_plate", 0))
                }
            }
            "preview_toggle" -> {
                val shown = payload.optBoolean("shown", !previewShown)
                val plate = payload.optInt("plate", project.optInt("current_plate", 0))
                previewShown = shown
                if (shown) {
                    activeGizmo = ""
                    cutEditing = false
                }
                engine.call("slice.preview_shown", jobj("shown" to shown))
                engine.withGl(w, h) {
                    Native.vpPreview(shown, plate)
                }
                needProjectRefresh = true
            }
            "preview_set" -> {
                val argsObj = payload.optJSONObject("args") ?: JSONObject()
                engine.withGl(w, h) {
                    Native.previewSet(argsObj.toString())
                }
                needProjectRefresh = true
            }
            else -> throw IllegalArgumentException("Unknown viewport action: $action")
        }

        if (needProjectRefresh && action != "preview_set" && action != "preview_toggle") {
            refreshAssembleAvailable()
        }
        if (!interactive && action != "preview_set") {
            refreshViewportOverlay(w, h)
        }
        viewportVersion.incrementAndGet()
        if (needProjectRefresh && !skipState) emitSlicerState()
        val outJson = JSONObject().apply {
            put("ok", true)
            put("viewportVersion", viewportVersion.get())
            put("overlay", overlayCache)
            if (picked != null) put("hit", picked)
            if (dragMoved != null) put("moved", dragMoved)
            extraPayload?.let { ex ->
                val ks = ex.keys()
                while (ks.hasNext()) {
                    val k = ks.next()
                    put(k, ex.get(k))
                }
            }
            if (needProjectRefresh && !skipState) put("state", buildStateJson())
        }
        return ViewportActionOutcome(outJson)
    }

    fun replyAsk(id: String, answer: JSONObject): Boolean {
        val ok = engine.host.replyAsk(id, answer)
        if (ok) emitSlicerState()
        return ok
    }

    // ---- Full Orca Parity Endpoints (Mode, Preferences, Custom Widgets, Objects/Layers/Gizmos, Host, Calibrations) ----

    suspend fun setSettingsMode(mode: String): JSONObject {
        requireReady()
        val norm = when (mode.trim().lowercase(Locale.ROOT)) {
            "0", "simple" -> "simple"
            "1", "advanced" -> "advanced"
            "2", "expert" -> "expert"
            "3", "develop" -> "develop"
            else -> throw IllegalArgumentException("Invalid mode: $mode")
        }
        engine.call("config.set_mode", jobj("mode" to norm))
        modeVersion++
        presets = engine.obj("presets.state")
        project = engine.obj("project.state")
        emitSlicerStateDelayed()
        return JSONObject().put("ok", true).put("mode", norm).put("state", buildStateJson())
    }

    suspend fun getPreferences(): JSONObject {
        requireReady()
        return OrcaPoCatalog.translatePreferences(engine.obj("prefs.get"))
    }

    suspend fun setPreference(payload: JSONObject): JSONObject {
        requireReady()
        val isLang = payload.optString("kind") == "language"
        val res = if (isLang) {
            engine.host.autoConfirm = true
            try {
                engine.obj("prefs.set", payload)
            } finally {
                engine.host.autoConfirm = false
            }
        } else {
            engine.obj("prefs.set", payload)
        }
        if (isLang) {
            val langVal = payload.optString("value", "").trim()
            if (langVal.isNotEmpty()) {
                userPickedOrcaLang = true
                OrcaPoCatalog.setLanguage(langVal, engine.resourcesDir.takeIf { it.exists() }, forceReload = true)
                translatedSchemaCache = null
                translatedLayoutCache = null
            }
        }
        modeVersion++
        presets = engine.obj("presets.state")
        project = engine.obj("project.state")
        viewOptions = engine.obj("view.options")
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return JSONObject()
            .put("prefs", OrcaPoCatalog.translatePreferences(res))
            .put("state", buildStateJson())
    }

    suspend fun getAppConfig(key: String): JSONObject {
        requireReady()
        val res = engine.call("app.get", jobj("key" to key))
        return JSONObject().put("key", key).put("value", res?.toString() ?: "")
    }

    suspend fun setAppConfig(key: String, value: String): JSONObject {
        requireReady()
        engine.call("app.set", jobj("key" to key, "value" to value))
        emitSlicerState()
        return JSONObject().put("ok", true).put("key", key).put("value", value)
    }

    suspend fun getBedShapeStrings(): JSONObject {
        requireReady()
        return OrcaPoCatalog.translateBedShapeStrings(engine.obj("bedshape.strings"))
    }

    suspend fun getImexState(): JSONObject {
        requireReady()
        return OrcaPoCatalog.translateImexState(engine.obj("imex.state"))
    }

    suspend fun editImex(payload: JSONObject): JSONObject {
        requireReady()
        val r = engineObjOrEmpty("imex.edit", payload)
        presets = engineObjOrEmpty("presets.state")
        project = engineObjOrEmpty("project.state")
        if (payload.optString("what") in setOf("tile", "gcode", "add", "remove", "reset", "name_commit")) {
            invalidateSliceState(allPlates = true)
        }
        viewportVersion.incrementAndGet()
        emitSlicerState()
        val out = OrcaPoCatalog.translateImexState(r)
        out.optJSONObject("config")?.let { translateConfigLabels(it) }
        out.put("state", buildStateJson())
        return out
    }

    suspend fun setBedType(value: Int): JSONObject {
        requireReady()
        presets = engineObjOrEmpty("presets.bed_type", jobj("value" to value))
        invalidateSliceState(allPlates = true)
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun getPurgeMode(): JSONObject {
        requireReady()
        return OrcaPoCatalog.translatePurgeMode(engineObjOrEmpty("purge_mode.get"))
    }

    suspend fun setPurgeMode(mode: Int): JSONObject {
        requireReady()
        presets = engineObjOrEmpty("purge_mode.set", jobj("mode" to mode))
        invalidateSliceState(allPlates = true)
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun mixedFilamentAction(action: String, payload: JSONObject): JSONObject {
        requireReady()
        val res = when (action) {
            "add" -> engineObjOrEmpty("mixed.add")
            "delete" -> engineObjOrEmpty("mixed.delete", jobj("index" to payload.optInt("index", 0)))
            "delete_last" -> engineObjOrEmpty("mixed.delete_last")
            "remove_all" -> engineObjOrEmpty("mixed.remove_all")
            "merge" -> engineObjOrEmpty("filaments.merge", jobj("from" to payload.optInt("from", 0), "to" to payload.optInt("to", 0)))
            "decompose" -> engineObjOrEmpty("filaments.decompose", jobj("index" to payload.optInt("index", 0)))
            "delete_slot" -> engineObjOrEmpty("filaments.delete", jobj("index" to payload.optInt("index", 0)))
            else -> throw IllegalArgumentException("Unknown mixed filament action: $action")
        }
        res.optJSONObject("presets")?.let { presets = it } ?: run { presets = engineObjOrEmpty("presets.state") }
        res.optJSONObject("project")?.let { project = it } ?: run { project = engineObjOrEmpty("project.state") }
        invalidateSliceState(allPlates = true)
        viewportVersion.incrementAndGet()
        emitSlicerState()
        return buildStateJson()
    }

    suspend fun printerHostAction(action: String, payload: JSONObject): JSONObject {
        requireReady()
        return when (action) {
            "open" -> OrcaPoCatalog.translatePrinterHost(engine.obj("printhost.dialog"))
            "set" -> {
                val args = jobj("key" to payload.optString("key"), "value" to (payload.opt("value") ?: ""))
                OrcaPoCatalog.translatePrinterHost(engine.obj("printhost.set", args))
            }
            "test" -> {
                val res = engine.call("printhost.test")
                JSONObject().put("ok", true).put("result", res ?: JSONObject.NULL)
            }
            "ok" -> {
                presets = engine.obj("printhost.ok")
                runCatching { device = engine.obj("device.state") }
                emitSlicerState()
                JSONObject().put("closed", true).put("state", buildStateJson())
            }
            "close" -> {
                presets = engine.obj("printhost.close")
                runCatching { device = engine.obj("device.state") }
                emitSlicerState()
                JSONObject().put("closed", true).put("state", buildStateJson())
            }
            else -> throw IllegalArgumentException("Unknown printhost action: $action")
        }
    }

    suspend fun objectLayersAction(action: String, payload: JSONObject): JSONObject {
        requireReady()
        val cmd = when (action) {
            "state" -> "layers.state"
            "edit" -> "layers.edit"
            "delete" -> "layers.delete"
            "add_after" -> "layers.add_after"
            else -> throw IllegalArgumentException("Unknown layers action: $action")
        }
        val args = JSONObject(payload.toString()).apply { remove("action") }
        val res = engineObjOrEmpty(cmd, args)
        if (res.has("objects")) {
            project = res
        } else if (action != "state") {
            project = engineObjOrEmpty("project.state")
        }
        if (action != "state") {
            gizmoRevision++
            invalidateSliceState(plate = project.optInt("current_plate", 0))
            viewportVersion.incrementAndGet()
            emitSlicerState()
        }
        val out = OrcaPoCatalog.translateLayersState(res)
        val notice = out.optString("notice", "")
        if (notice.isNotEmpty()) out.put("notice", OrcaPoCatalog.translateEngineText(notice))
        out.put("state", buildStateJson())
        return out
    }

    suspend fun objectMenuGet(): JSONObject {
        requireReady()
        return OrcaPoCatalog.translateMenu(engineObjOrEmpty("menu.get"))
    }

    suspend fun objectMenuRun(id: String, extra: JSONObject): JSONObject {
        requireReady()
        val args = JSONObject(extra.toString()).put("id", id)
        val r = engineObjOrEmpty("menu.run", args)
        if (r.has("objects")) {
            project = r
        } else {
            project = engineObjOrEmpty("project.state")
        }
        presets = engineObjOrEmpty("presets.state")
        if (r.optString("ui").isEmpty() && !r.optBoolean("canceled")) {
            gizmoRevision++
            invalidateSliceState(plate = project.optInt("current_plate", 0))
        }
        viewportVersion.incrementAndGet()
        emitSlicerState()
        val out = JSONObject(r.toString())
        val notice = out.optString("notice", "")
        if (notice.isNotEmpty()) out.put("notice", OrcaPoCatalog.translateEngineText(notice))
        listOf("title", "label", "text", "arrange_label").forEach { k ->
            val v = out.optString(k, "")
            if (v.isNotEmpty()) out.put(k, OrcaPoCatalog.translateEngineText(v))
        }
        out.put("state", buildStateJson())
        return out
    }

    suspend fun gizmoAction(action: String, payload: JSONObject): JSONObject {
        requireReady()
        val args = JSONObject(payload.toString()).apply { remove("action") }
        val res = when (action) {
            "set" -> {
                val name = args.optString("name", "")
                activeGizmo = name
                if (name != "Cut") cutEditing = false
                val r = engineObjOrEmpty("gizmo.set", args)
                if (r.has("svg_active") && !r.optBoolean("svg_active")) {
                    activeGizmo = ""
                }
                gizmoRevision++
                r
            }
            "info" -> engineObjOrEmpty("gizmo.info", args)
            "input" -> engineObjOrEmpty("gizmo.input", args).also {
                gizmoRevision++
                invalidateSliceState(plate = project.optInt("current_plate", 0))
            }
            "rename" -> engineObjOrEmpty("object.rename", args).also {
                gizmoRevision++
            }
            "align_state" -> engineObjOrEmpty("align.state", args)
            "align_run" -> engineObjOrEmpty("align.run", args).also {
                gizmoRevision++
                invalidateSliceState(plate = project.optInt("current_plate", 0))
            }
            "cut_info" -> engineObjOrEmpty("gizmo.cut_info", args).also { cutEditing = it.optBoolean("editing") }
            "cut_set" -> engineObjOrEmpty("gizmo.cut_set", args).also { cutEditing = it.optBoolean("editing"); gizmoRevision++ }
            "cut_groove" -> engineObjOrEmpty("gizmo.cut_groove", args).also { gizmoRevision++ }
            "cut_connectors_edit" -> engineObjOrEmpty("gizmo.cut_connectors_edit", args).also { r ->
                cutEditing = r.optBoolean("editing")
                gizmoRevision++
                if (args.optBoolean("edit")) {
                    engine.withGl {
                        Native.vpView("top")
                        Native.vpZoomTo("selection")
                    }
                }
            }
            "cut_connector_params" -> engineObjOrEmpty("gizmo.cut_connector_params", args).also { gizmoRevision++ }
            "cut_connectors_clear" -> engineObjOrEmpty("gizmo.cut_connectors_clear", args).also { gizmoRevision++ }
            "cut_perform" -> engineObjOrEmpty("gizmo.cut_perform", args).also { r ->
                if (r.has("objects")) {
                    activeGizmo = ""
                    cutEditing = false
                    runCatching { engine.call("gizmo.set", jobj("name" to "")) }
                }
                gizmoRevision++
                invalidateSliceState(plate = project.optInt("current_plate", 0))
            }
            "paint_state" -> engineObjOrEmpty("paint.state", args)
            "paint_set" -> engineObjOrEmpty("paint.set", args).also { gizmoRevision++ }
            "paint_gap_fill" -> engineObjOrEmpty("paint.gap_fill", args).also {
                gizmoRevision++
                invalidateSliceState(plate = project.optInt("current_plate", 0))
            }
            "paint_erase_all" -> engineObjOrEmpty("paint.erase_all", args).also {
                gizmoRevision++
                invalidateSliceState(plate = project.optInt("current_plate", 0))
            }
            "brim_state" -> engineObjOrEmpty("brim_ears.state", args)
            "brim_set" -> engineObjOrEmpty("brim_ears.set", args).also { gizmoRevision++ }
            "brim_action" -> engineObjOrEmpty("brim_ears.action", args).also {
                gizmoRevision++
                invalidateSliceState(plate = project.optInt("current_plate", 0))
            }
            "boolean_state" -> engineObjOrEmpty("boolean.state", args)
            "boolean_set" -> engineObjOrEmpty("boolean.set", args).also { gizmoRevision++ }
            "boolean_apply" -> engineObjOrEmpty("boolean.apply", args).also {
                gizmoRevision++
                invalidateSliceState(plate = project.optInt("current_plate", 0))
            }
            "text_state" -> engineObjOrEmpty("text.state", args)
            "text_set" -> engineObjOrEmpty("text.set", args).also {
                gizmoRevision++
                invalidateSliceState(plate = project.optInt("current_plate", 0))
            }
            "text_style" -> engineObjOrEmpty("text.style", args).also { gizmoRevision++ }
            "text_fonts" -> JSONObject().put("fonts", engine.arr("text.fonts", args))
            "measure_state" -> engineObjOrEmpty("measure.state", args)
            "measure_command" -> engineObjOrEmpty("measure.command", args).also {
                gizmoRevision++
                if (args.optString("what") == "scale") {
                    invalidateSliceState(plate = project.optInt("current_plate", 0))
                }
            }
            "simplify_state" -> engineObjOrEmpty("simplify.state", args)
            "simplify_set" -> engineObjOrEmpty("simplify.set", args)
            "simplify_apply" -> engineObjOrEmpty("simplify.apply", args).also { r ->
                if (r.has("objects")) {
                    activeGizmo = ""
                    runCatching { engine.call("gizmo.set", jobj("name" to "")) }
                }
                gizmoRevision++
                invalidateSliceState(plate = project.optInt("current_plate", 0))
            }
            "vlh_state" -> engineObjOrEmpty("vlh.state", args)
            "vlh_command" -> engineObjOrEmpty("vlh.command", args).also {
                gizmoRevision++
                if (args.optString("what") in setOf("adaptive", "smooth", "reset")) {
                    invalidateSliceState(plate = project.optInt("current_plate", 0))
                }
            }
            else -> throw IllegalArgumentException("Unknown gizmo action: $action")
        }
        val readOnly = action in setOf("info", "align_state", "cut_info", "paint_state", "brim_state", "boolean_state", "text_state", "text_fonts", "measure_state", "simplify_state", "vlh_state")
        if (!readOnly) {
            project = if (res.has("objects")) res else engineObjOrEmpty("project.state")
            refreshAssembleAvailable()
            viewportVersion.incrementAndGet()
            emitSlicerState()
        }
        val out = JSONObject(res.toString())
        val errTxt = out.optString("error", "")
        if (errTxt.isNotEmpty()) out.put("error", OrcaPoCatalog.translateEngineText(errTxt))
        val warnTxt = out.optString("warning", "")
        if (warnTxt.isNotEmpty()) out.put("warning", OrcaPoCatalog.translateEngineText(warnTxt))
        val noticeTxt = out.optString("notice", "")
        if (noticeTxt.isNotEmpty()) out.put("notice", OrcaPoCatalog.translateEngineText(noticeTxt))
        out.put("state", buildStateJson())
        return out
    }

    suspend fun sectionAction(action: String, payload: JSONObject = JSONObject()): JSONObject {
        requireReady()
        val res = when (action) {
            "state" -> engineObjOrEmpty("section.state")
            "set" -> engineObjOrEmpty("section.set", jobj("ratio" to payload.optDouble("ratio", 0.0)))
            "toggle" -> engineObjOrEmpty("section.toggle")
            "align" -> engineObjOrEmpty("section.align")
            else -> throw IllegalArgumentException("Unknown section action: $action")
        }
        if (action != "state") {
            viewportVersion.incrementAndGet()
            emitSlicerState()
        }
        return JSONObject(res.toString()).put("state", buildStateJson())
    }

    suspend fun calibrationAction(action: String, payload: JSONObject): JSONObject {
        requireReady()
        val args = JSONObject(payload.toString()).apply { remove("action") }
        return when (action) {
            "dialog" -> OrcaPoCatalog.translateCalibration(engine.obj("calib.dialog", args))
            "update" -> engine.obj("calib.update", args)
            "run" -> {
                val r = engineObjOrEmpty("calib.run", args)
                project = if (r.has("objects")) r else engineObjOrEmpty("project.state")
                presets = engineObjOrEmpty("presets.state")
                invalidateSliceState(allPlates = true)
                viewportVersion.incrementAndGet()
                emitSlicerState()
                JSONObject(r.toString()).put("state", buildStateJson())
            }
            else -> throw IllegalArgumentException("Unknown calibration action: $action")
        }
    }

    suspend fun pluginPick(key: String): JSONObject {
        requireReady()
        val r = engine.call("plugins.pick", jobj("key" to key))
        return JSONObject().put("value", r?.toString() ?: "")
    }

    private fun extractPostMessageJson(scripts: JSONArray?): JSONObject? {
        if (scripts == null) return null
        for (i in 0 until scripts.length()) {
            val s = scripts.optString(i, "")
            val start = s.indexOf('{')
            val end = s.lastIndexOf('}')
            if (start >= 0 && end > start) {
                val parsed = runCatching { JSONObject(s.substring(start, end + 1)) }.getOrNull()
                if (parsed != null) return parsed
            }
        }
        return null
    }

    private fun extractPortFromUrl(url: String): Int {
        val u = url.trim()
        if (u.isEmpty()) return 0
        return runCatching {
            val parsed = URI(u)
            if (parsed.port > 0) parsed.port else 0
        }.getOrElse {
            Regex(":(\\d{2,5})(/|$)").find(u)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        }
    }

    private suspend fun startCloudLoginSession(): JSONObject {
        pendingCloudMfa = null
        runCatching { engine.call("webdialog.close", jobj("name" to "login")) }
        val openRes = engine.obj("webdialog.open", jobj("name" to "login"))
        val cmdMsg = JSONObject().put("command", "get_login_cmd").toString()
        val cmdRes = runCatching {
            engine.obj("webdialog.message", jobj("name" to "login", "message" to cmdMsg))
        }.getOrNull()
        val locMsg = JSONObject()
            .put("command", "get_localhost_url")
            .put("sequence_id", "1")
            .toString()
        val locRes = runCatching {
            engine.obj("webdialog.message", jobj("name" to "login", "message" to locMsg))
        }.getOrNull()

        val loginCmd = extractPostMessageJson(cmdRes?.optJSONArray("scripts"))
        val locJson = extractPostMessageJson(locRes?.optJSONArray("scripts"))
        val baseUrl = locJson?.optJSONObject("response")?.optString("base_url", "").orEmpty()
        val pkcePort = loginCmd?.optJSONObject("pkce")?.optInt("loopback_port", 0) ?: 0
        val port = extractPortFromUrl(baseUrl).takeIf { it > 0 } ?: pkcePort
        if (port > 0) cloudLoginPort = port
        if (loginCmd != null) cloudLoginCmd = loginCmd

        return JSONObject()
            .put("open", openRes)
            .put("loginCmd", sanitizeLoginCmd(loginCmd) ?: JSONObject.NULL)
            .put("localhost", locJson ?: JSONObject.NULL)
            .put("loopbackPort", port)
            .put("oauthUrls", buildOauthUrls(loginCmd))
    }

    private suspend fun completeCloudUserLoginMessage(
        accessToken: String,
        refreshToken: String,
        user: JSONObject,
        state: String
    ): JSONObject {
        val meta = user.optJSONObject("user_metadata") ?: JSONObject()
        val email = user.optString("email", "")
        val username = meta.optString("username", "")
            .ifBlank { meta.optString("preferred_username", "") }
            .ifBlank { email }
        val fullName = meta.optString("full_name", "")
            .ifBlank { meta.optString("name", "") }
            .ifBlank { email }
        val nickname = meta.optString("display_name", "")
        val avatar = meta.optString("avatar_url", "")
        val data = JSONObject()
            .put("token", accessToken)
            .put("refresh_token", refreshToken)
            .put("user_id", user.optString("id", ""))
            .put("username", username)
            .put("name", fullName)
            .put("nickname", nickname)
            .put("avatar", avatar)
            .put("state", state)
        val loginMsg = JSONObject()
            .put("command", "user_login")
            .put("data", data)
            .toString()

        val wasAuto = engine.host.autoConfirm
        engine.host.autoConfirm = true
        try {
            val dlgRes = engine.obj("webdialog.message", jobj("name" to "login", "message" to loginMsg))
            for (i in 0 until 24) {
                runCatching { engine.call("core.call_after") }
                cloud = engine.obj("cloud.state")
                if (cloud.optBoolean("logged_in", false)) break
                delay(250)
            }
            if (cloud.optBoolean("logged_in", false)) {
                delay(350)
                runCatching { engine.call("core.call_after") }
                cloud = engine.obj("cloud.state")
                cloudLoginCmd = null
                pendingCloudMfa = null
            }
            presets = engineObjOrEmpty("presets.state")
            project = engineObjOrEmpty("project.state")
            viewportVersion.incrementAndGet()
            emitSlicerState()
            return JSONObject()
                .put("ok", cloud.optBoolean("logged_in", false))
                .put("dialog", dlgRes)
                .put("cloud", cloud)
                .put("state", buildStateJson())
        } finally {
            engine.host.autoConfirm = wasAuto
        }
    }

    private fun extractSupabaseError(body: String, fallback: String): String {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return fallback
        return obj.optString("msg", "")
            .ifBlank { obj.optString("error_description", "") }
            .ifBlank { obj.optString("message", "") }
            .ifBlank { obj.optString("error", "") }
            .ifBlank { fallback }
    }

    suspend fun cloudAction(action: String, payload: JSONObject = JSONObject()): JSONObject {
        requireReady()
        return when (action) {
            "state" -> {
                cloud = engine.obj("cloud.state")
                JSONObject()
                    .put("cloud", cloud)
                    .put("cloudConflict", cloudConflict ?: JSONObject.NULL)
                    .put("state", buildStateJson())
            }
            "login_start" -> {
                val res = startCloudLoginSession()
                res.put("cloud", cloud)
                res.put("state", buildStateJson())
            }
            "login_password" -> {
                val email = payload.optString("email", "").trim()
                val password = payload.optString("password", "")
                if (email.isBlank() || password.isBlank()) {
                    throw IllegalArgumentException("Zadejte e-mail i heslo")
                }
                if (cloudLoginCmd == null) {
                    startCloudLoginSession()
                }
                val cmd = cloudLoginCmd ?: throw IllegalStateException("Nepodařilo se získat konfiguraci přihlášení")
                val backendUrl = cmd.optString("backend_url", "").trimEnd('/')
                val apiKey = cmd.optString("apikey", "").trim()
                val state = cmd.optJSONObject("pkce")?.optString("state", "").orEmpty()
                if (backendUrl.isBlank() || apiKey.isBlank()) {
                    throw IllegalStateException("Neplatná konfigurace Orca Cloud autentizace")
                }

                val authJson = withContext(Dispatchers.IO) {
                    val client = OkHttpClient.Builder()
                        .connectTimeout(15, TimeUnit.SECONDS)
                        .readTimeout(20, TimeUnit.SECONDS)
                        .build()
                    val bodyStr = JSONObject()
                        .put("email", email)
                        .put("password", password)
                        .toString()
                    val req = Request.Builder()
                        .url("$backendUrl/auth/v1/token?grant_type=password")
                        .header("Content-Type", "application/json")
                        .header("apikey", apiKey)
                        .post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            throw IllegalStateException(extractSupabaseError(raw, "Přihlášení selhalo (HTTP ${resp.code})"))
                        }
                        JSONObject(raw)
                    }
                }

                val accessToken = authJson.optString("access_token", "")
                val refreshToken = authJson.optString("refresh_token", "")
                val user = authJson.optJSONObject("user") ?: JSONObject()
                if (accessToken.isBlank() || refreshToken.isBlank()) {
                    throw IllegalStateException("Server nevrátil přístupový token")
                }

                val aal = decodeJwtPayload(accessToken)?.optString("aal", "").orEmpty()
                val factors = user.optJSONArray("factors")
                var verifiedTotpId: String? = null
                if (factors != null) {
                    for (i in 0 until factors.length()) {
                        val f = factors.optJSONObject(i) ?: continue
                        if (f.optString("factor_type") == "totp" && f.optString("status") == "verified") {
                            verifiedTotpId = f.optString("id", "").takeIf { it.isNotBlank() }
                            break
                        }
                    }
                }
                if (verifiedTotpId != null && aal != "aal2") {
                    pendingCloudMfa = PendingCloudMfa(
                        factorId = verifiedTotpId,
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        user = user,
                        state = state,
                        backendUrl = backendUrl,
                        apiKey = apiKey
                    )
                    return JSONObject()
                        .put("ok", false)
                        .put("mfaRequired", true)
                        .put("factorId", verifiedTotpId)
                        .put("state", buildStateJson())
                }

                completeCloudUserLoginMessage(accessToken, refreshToken, user, state)
            }
            "login_mfa" -> {
                val code = payload.optString("code", "").trim()
                if (code.isBlank()) throw IllegalArgumentException("Zadejte 2FA kód")
                val mfa = pendingCloudMfa ?: throw IllegalStateException("Žádná aktivní 2FA výzva — přihlaste se znovu")

                val verifiedJson = withContext(Dispatchers.IO) {
                    val client = OkHttpClient.Builder()
                        .connectTimeout(15, TimeUnit.SECONDS)
                        .readTimeout(20, TimeUnit.SECONDS)
                        .build()
                    val chalReq = Request.Builder()
                        .url("${mfa.backendUrl}/auth/v1/factors/${mfa.factorId}/challenge")
                        .header("Content-Type", "application/json")
                        .header("apikey", mfa.apiKey)
                        .header("Authorization", "Bearer ${mfa.accessToken}")
                        .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                    val challengeId = client.newCall(chalReq).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            throw IllegalStateException(extractSupabaseError(raw, "Nepodařilo se zahájit 2FA výzvu (HTTP ${resp.code})"))
                        }
                        JSONObject(raw).optString("id", "")
                    }
                    if (challengeId.isBlank()) throw IllegalStateException("Chybí ID 2FA výzvy")

                    val verBody = JSONObject()
                        .put("challenge_id", challengeId)
                        .put("code", code)
                        .toString()
                    val verReq = Request.Builder()
                        .url("${mfa.backendUrl}/auth/v1/factors/${mfa.factorId}/verify")
                        .header("Content-Type", "application/json")
                        .header("apikey", mfa.apiKey)
                        .header("Authorization", "Bearer ${mfa.accessToken}")
                        .post(verBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                    client.newCall(verReq).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            throw IllegalStateException(extractSupabaseError(raw, "Neplatný 2FA kód (HTTP ${resp.code})"))
                        }
                        JSONObject(raw)
                    }
                }

                val accessToken = verifiedJson.optString("access_token", "")
                val refreshToken = verifiedJson.optString("refresh_token", "")
                val user = verifiedJson.optJSONObject("user") ?: mfa.user
                if (accessToken.isBlank() || refreshToken.isBlank()) {
                    throw IllegalStateException("2FA ověření nevrátilo token")
                }
                pendingCloudMfa = null
                completeCloudUserLoginMessage(accessToken, refreshToken, user, mfa.state)
            }
            "login_message" -> {
                val msg = payload.optJSONObject("message")?.toString()
                    ?: payload.optString("message", "").ifBlank { "{}" }
                val wasAuto = engine.host.autoConfirm
                engine.host.autoConfirm = true
                try {
                    val res = engine.obj("webdialog.message", jobj("name" to "login", "message" to msg))
                    for (i in 0 until 20) {
                        runCatching { engine.call("core.call_after") }
                        cloud = engine.obj("cloud.state")
                        if (cloud.optBoolean("logged_in", false)) break
                        delay(250)
                    }
                    presets = engineObjOrEmpty("presets.state")
                    project = engineObjOrEmpty("project.state")
                    emitSlicerState()
                    JSONObject()
                        .put("dialog", res)
                        .put("cloud", cloud)
                        .put("state", buildStateJson())
                } finally {
                    engine.host.autoConfirm = wasAuto
                }
            }
            "login_callback" -> {
                val rawInput = payload.optString("callbackUrl", "")
                    .ifBlank { payload.optString("url", "") }
                    .trim()
                if (rawInput.isBlank()) throw IllegalArgumentException("Chybí callback URL")

                val uri = runCatching { URI(rawInput) }.getOrNull()
                val rawQuery = when {
                    uri != null && uri.rawQuery != null -> uri.rawQuery
                    rawInput.contains('?') -> rawInput.substringAfter('?').substringBefore('#')
                    else -> rawInput.trimStart('/')
                }
                val params = parseQueryParams(rawQuery)
                val oauthErr = params["error_description"]?.takeIf { it.isNotBlank() }
                    ?: params["error"]?.takeIf { it.isNotBlank() }
                if (oauthErr != null) {
                    throw IllegalStateException("OAuth chyba: $oauthErr")
                }

                val portFromInput = extractPortFromUrl(rawInput)
                val targetPort = portFromInput.takeIf { it > 0 } ?: cloudLoginPort
                if (targetPort <= 0) {
                    throw IllegalStateException("Nepodařilo se určit loopback port pro dokončení přihlášení")
                }

                val code = params["code"].orEmpty()
                val orcaState = params["orca_state"]?.takeIf { it.isNotBlank() }
                    ?: params["state"]?.takeIf { it.isNotBlank() }
                    ?: cloudLoginCmd?.optJSONObject("pkce")?.optString("state", "").orEmpty()

                val pathAndQuery = if (code.isNotBlank()) {
                    val sb = StringBuilder("/callback?code=").append(URLEncoder.encode(code, "UTF-8"))
                    if (orcaState.isNotBlank()) {
                        sb.append("&orca_state=").append(URLEncoder.encode(orcaState, "UTF-8"))
                    }
                    sb.toString()
                } else {
                    when {
                        uri != null && uri.scheme != null -> {
                            val p = uri.rawPath?.takeIf { it.isNotBlank() } ?: "/callback"
                            val q = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" } ?: ""
                            p + q
                        }
                        rawInput.startsWith("?") -> "/callback$rawInput"
                        rawInput.startsWith("/") -> rawInput
                        else -> "/callback?$rawInput"
                    }
                }
                val localUrl = "http://127.0.0.1:$targetPort$pathAndQuery"

                val wasAuto = engine.host.autoConfirm
                engine.host.autoConfirm = true
                try {
                    val httpResp = withContext(Dispatchers.IO) {
                        val client = OkHttpClient.Builder()
                            .connectTimeout(10, TimeUnit.SECONDS)
                            .readTimeout(20, TimeUnit.SECONDS)
                            .followRedirects(false)
                            .build()
                        val req = Request.Builder().url(localUrl).get().build()
                        client.newCall(req).execute().use { resp ->
                            resp.code to (resp.body?.string().orEmpty())
                        }
                    }
                    for (i in 0 until 24) {
                        runCatching { engine.call("core.call_after") }
                        cloud = engine.obj("cloud.state")
                        if (cloud.optBoolean("logged_in", false)) break
                        delay(250)
                    }
                    if (cloud.optBoolean("logged_in", false)) {
                        delay(350)
                        runCatching { engine.call("core.call_after") }
                        cloud = engine.obj("cloud.state")
                        cloudLoginCmd = null
                        pendingCloudMfa = null
                    }
                    presets = engineObjOrEmpty("presets.state")
                    project = engineObjOrEmpty("project.state")
                    viewportVersion.incrementAndGet()
                    emitSlicerState()
                    JSONObject()
                        .put("ok", cloud.optBoolean("logged_in", false))
                        .put("httpStatus", httpResp.first)
                        .put("httpBodyPreview", httpResp.second.take(300))
                        .put("cloud", cloud)
                        .put("state", buildStateJson())
                } finally {
                    engine.host.autoConfirm = wasAuto
                }
            }
            "login_cancel" -> {
                runCatching { engine.call("webdialog.close", jobj("name" to "login")) }
                cloudLoginPort = 0
                cloudLoginCmd = null
                pendingCloudMfa = null
                JSONObject().put("closed", true).put("state", buildStateJson())
            }
            "sync" -> {
                val wasAuto = engine.host.autoConfirm
                engine.host.autoConfirm = true
                try {
                    cloud = engine.obj("cloud.sync")
                    for (i in 0 until 8) {
                        delay(250)
                        runCatching { engine.call("core.call_after") }
                    }
                    cloud = engine.obj("cloud.state")
                    presets = engineObjOrEmpty("presets.state")
                    project = engineObjOrEmpty("project.state")
                    viewportVersion.incrementAndGet()
                    emitSlicerState()
                    JSONObject().put("cloud", cloud).put("state", buildStateJson())
                } finally {
                    engine.host.autoConfirm = wasAuto
                }
            }
            "set_auto_sync" -> {
                val enabled = payload.optBoolean("enabled", true)
                engine.call("app.set", jobj("key" to "sync_user_preset", "value" to if (enabled) "true" else "false"))
                if (enabled && cloud.optBoolean("logged_in", false)) {
                    val wasAuto = engine.host.autoConfirm
                    engine.host.autoConfirm = true
                    try {
                        engine.obj("cloud.sync")
                        delay(300)
                        runCatching { engine.call("core.call_after") }
                    } finally {
                        engine.host.autoConfirm = wasAuto
                    }
                }
                cloud = engine.obj("cloud.state")
                presets = engineObjOrEmpty("presets.state")
                emitSlicerState()
                JSONObject().put("cloud", cloud).put("state", buildStateJson())
            }
            "conflict" -> {
                val id = payload.optInt("id", -1)
                val mode = when {
                    payload.has("mode") -> payload.optInt("mode", 0)
                    payload.has("choice") -> payload.optInt("choice", 0)
                    else -> 0
                }
                val done = engine.call("cloud.conflict", jobj("id" to id, "action" to mode)) == true
                cloudConflict = null
                delay(250)
                runCatching { engine.call("core.call_after") }
                presets = engineObjOrEmpty("presets.state")
                project = engineObjOrEmpty("project.state")
                viewportVersion.incrementAndGet()
                emitSlicerState()
                JSONObject().put("done", done).put("state", buildStateJson())
            }
            "logout" -> {
                cloud = engine.obj("cloud.logout")
                cloudConflict = null
                cloudLoginCmd = null
                pendingCloudMfa = null
                presets = engineObjOrEmpty("presets.state")
                project = engineObjOrEmpty("project.state")
                viewportVersion.incrementAndGet()
                emitSlicerState()
                JSONObject().put("cloud", cloud).put("state", buildStateJson())
            }
            else -> throw IllegalArgumentException("Unknown cloud action: $action")
        }
    }

    // ---- Setup Wizard (Vendor/Model Profile Installer & Downloader) & 2-Step Create Printer ----

    private fun parseGuideScriptMessages(res: JSONObject): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        val scripts = res.optJSONArray("scripts") ?: return out
        for (i in 0 until scripts.length()) {
            val s = scripts.optString(i, "")
            val start = s.indexOf('{')
            val end = s.lastIndexOf('}')
            if (start >= 0 && end > start) {
                runCatching { JSONObject(s.substring(start, end + 1)) }.getOrNull()?.let { out.add(it) }
            }
        }
        return out
    }

    private suspend fun requestWizardProfile(): JSONObject {
        val req = JSONObject()
            .put("sequence_id", System.currentTimeMillis() / 1000L)
            .put("command", "request_userguide_profile")
        val res = engine.obj("guide.message", jobj("message" to req.toString()))
        val msgs = parseGuideScriptMessages(res)
        return msgs.firstOrNull { it.optString("command") == "response_userguide_profile" }
            ?.optJSONObject("response") ?: JSONObject()
    }

    suspend fun wizardAction(action: String, payload: JSONObject = JSONObject()): JSONObject {
        requireReady()
        return when (action) {
            "open_models" -> {
                engine.obj("guide.open", jobj("page" to "models_only"))
                val prof = requestWizardProfile()
                JSONObject().put("profile", prof)
            }
            "check_new_printers" -> {
                val req = JSONObject()
                    .put("sequence_id", System.currentTimeMillis() / 1000L)
                    .put("command", "check_new_printers")
                val res = engine.obj("guide.message", jobj("message" to req.toString()))
                val msgs = parseGuideScriptMessages(res)
                val notice = msgs.firstOrNull { it.optString("command") == "check_new_printers_result" } ?: JSONObject()
                val prof = requestWizardProfile()
                JSONObject()
                    .put("notice", notice)
                    .put("profile", prof)
            }
            "save_models" -> {
                val arr = payload.optJSONArray("models") ?: JSONArray()
                val modelMap = JSONObject()
                for (i in 0 until arr.length()) {
                    val item = arr.opt(i)
                    val mName = when (item) {
                        is JSONObject -> item.optString("model")
                        is String -> item
                        else -> ""
                    }.trim()
                    if (mName.isNotEmpty()) {
                        modelMap.put(mName, JSONObject().put("model", mName))
                    }
                }
                if (modelMap.length() == 0) {
                    throw IllegalArgumentException("At least one printer model must be selected")
                }
                val saveMsg = JSONObject()
                    .put("sequence_id", System.currentTimeMillis() / 1000L)
                    .put("command", "save_userguide_models")
                    .put("data", modelMap)
                engine.obj("guide.message", jobj("message" to saveMsg.toString()))

                if (payload.optBoolean("finishImmediately", true)) {
                    val finMsg = JSONObject()
                        .put("sequence_id", System.currentTimeMillis() / 1000L + 1)
                        .put("command", "user_guide_finish")
                        .put("data", JSONObject().put("action", "finish"))
                    engine.obj("guide.message", jobj("message" to finMsg.toString()))
                    firstRun = false
                    presets = engine.obj("presets.state")
                    project = engine.obj("project.state")
                    modeVersion++
                    viewportVersion.incrementAndGet()
                    emitSlicerState()
                    JSONObject().put("closed", true).put("state", buildStateJson())
                } else {
                    val prof = requestWizardProfile()
                    JSONObject().put("closed", false).put("profile", prof)
                }
            }
            "save_filaments" -> {
                val fils = payload.optJSONArray("filaments") ?: JSONArray()
                val saveMsg = JSONObject()
                    .put("sequence_id", System.currentTimeMillis() / 1000L)
                    .put("command", "save_userguide_filaments")
                    .put("data", JSONObject().put("filament", fils))
                engine.obj("guide.message", jobj("message" to saveMsg.toString()))
                val finMsg = JSONObject()
                    .put("sequence_id", System.currentTimeMillis() / 1000L + 1)
                    .put("command", "user_guide_finish")
                    .put("data", JSONObject().put("action", "finish"))
                engine.obj("guide.message", jobj("message" to finMsg.toString()))
                firstRun = false
                presets = engine.obj("presets.state")
                project = engine.obj("project.state")
                modeVersion++
                viewportVersion.incrementAndGet()
                emitSlicerState()
                JSONObject().put("closed", true).put("state", buildStateJson())
            }
            "cancel" -> {
                runCatching { presets = engine.obj("guide.cancelled") }
                emitSlicerState()
                JSONObject().put("closed", true).put("state", buildStateJson())
            }
            else -> throw IllegalArgumentException("Unknown wizard action: $action")
        }
    }

    suspend fun createPrinterAction(action: String, payload: JSONObject = JSONObject()): JSONObject {
        requireReady()
        val args = JSONObject(payload.toString()).apply { remove("action") }
        return when (action) {
            "open" -> {
                val res = engine.obj("create_printer.open")
                val prof = backend.activeProfile()
                val st = backend.moonraker.state.value
                val defaultNozzle = String.format(Locale.US, "%.2f", st.nozzleDiameter).trimEnd('0').trimEnd('.').ifBlank { "0.4" }
                res.put("klipperDefaults", JSONObject().apply {
                    put("name", prof?.name?.ifBlank { "Klipper Printer" } ?: "Klipper Printer")
                    put("bedX", (st.bedMaxX - st.bedMinX).roundToInt().coerceIn(50, 2000))
                    put("bedY", (st.bedMaxY - st.bedMinY).roundToInt().coerceIn(50, 2000))
                    put("originX", (-st.bedMinX).roundToInt())
                    put("originY", (-st.bedMinY).roundToInt())
                    put("height", st.bedMaxZ.roundToInt().coerceIn(50, 2000))
                    put("nozzle", defaultNozzle)
                })
                res
            }
            "page1" -> {
                val res = engine.obj("create_printer.page1", args)
                if (res.optBoolean("closed")) {
                    firstRun = false
                    presets = engine.obj("presets.state")
                    project = engine.obj("project.state")
                    modeVersion++
                    viewportVersion.incrementAndGet()
                    emitSlicerState()
                    res.put("state", buildStateJson())
                }
                res
            }
            "page2" -> engine.obj("create_printer.page2", args)
            "create" -> {
                engine.host.autoConfirm = true
                try {
                    val res = engine.obj("create_printer.create", args)
                    if (res.optBoolean("ok")) {
                        firstRun = false
                        presets = engine.obj("presets.state")
                        project = engine.obj("project.state")
                        backend.activeProfile()?.let { prof ->
                            if (prof.effectiveEndpoint().isNotBlank()) {
                                runCatching { syncHostInternal(prof) }
                            }
                        }
                        presets = engine.obj("presets.state")
                        project = engine.obj("project.state")
                        modeVersion++
                        viewportVersion.incrementAndGet()
                        emitSlicerState()
                        res.put("state", buildStateJson())
                    }
                    res
                } finally {
                    engine.host.autoConfirm = false
                }
            }
            "close" -> {
                runCatching { engine.call("create_printer.close") }
                JSONObject().put("closed", true)
            }
            else -> throw IllegalArgumentException("Unknown create-printer action: $action")
        }
    }

    companion object {
        internal data class SyncSlot(
            val material: String,
            val subType: String,
            val brand: String,
            val colorHex: String?
        )

        private fun colorLongToHex(color: Long?): String? {
            if (color == null) return null
            return String.format(Locale.US, "#%06X", color and 0xFFFFFFL)
        }

        private fun hasRealAceData(slot: AceSlotInfo): Boolean {
            if (slot.material.isNotBlank() || slot.subType.isNotBlank() || slot.brand.isNotBlank() || slot.sku.isNotBlank()) return true
            val rgb = slot.colorHex?.let { it and 0xFFFFFFL }
            if (rgb != null && rgb != 0L) return true
            return slot.status.equals("loaded", ignoreCase = true)
        }

        internal fun buildTargetFilaments(st: PrinterState, source: String = "auto"): Pair<Boolean, List<SyncSlot>> {
            val aceSlots = mutableListOf<AceSlotInfo>()
            for (unit in st.aceUnitStates) {
                for (slot in unit.slots) {
                    aceSlots += slot
                }
            }
            val hasAceData = aceSlots.any { hasRealAceData(it) }
            val useAce = when (source) {
                "ace" -> aceSlots.isNotEmpty()
                "heads" -> false
                else -> hasAceData
            }
            val rawTargets = mutableListOf<SyncSlot>()
            if (useAce) {
                for (slot in aceSlots) {
                    val isEmpty = !hasRealAceData(slot) || (slot.status.equals("empty", true) && slot.material.isBlank())
                    rawTargets += SyncSlot(
                        material = if (isEmpty) "PLA" else slot.material.ifBlank { "PLA" },
                        subType = slot.subType,
                        brand = slot.brand,
                        colorHex = if (isEmpty) "#7A8288" else (colorLongToHex(slot.colorHex) ?: "#009688")
                    )
                }
                if (source == "auto") {
                    val hasFeederMeta = st.multiAce.headFeederMap.isNotEmpty() || st.toolheads.any { it.feeder }
                    val externalHeads = st.toolheads
                        .sortedBy { it.index }
                        .filter { th ->
                            val isLoadedOrMat = th.filamentLoaded == true || !th.filamentMaterial.isNullOrBlank()
                            if (!isLoadedOrMat || th.aceIndex != null) return@filter false
                            val isManual = th.manual || (th.index in st.multiAce.headManualList)
                            if (isManual) return@filter true
                            if (hasFeederMeta) {
                                st.multiAce.headFeederMap[th.index] ?: th.feeder
                            } else {
                                th.aceSlot == null && !st.multiAce.mode.equals("multi", ignoreCase = true)
                            }
                        }
                    for (th in externalHeads) {
                        rawTargets += SyncSlot(
                            material = th.filamentMaterial?.ifBlank { null } ?: "PLA",
                            subType = th.filamentSubType.orEmpty(),
                            brand = th.filamentVendor.orEmpty(),
                            colorHex = colorLongToHex(th.filamentColorHex) ?: "#009688"
                        )
                    }
                }
            } else {
                val savedSlots = WebFilamentStore.slots.value
                val sortedHeads = st.toolheads.sortedBy { it.index }
                val heads = if (sortedHeads.size > 1) {
                    sortedHeads
                } else {
                    sortedHeads.filter { !it.filamentMaterial.isNullOrBlank() || it.filamentColorHex != null || it.filamentLoaded == true }
                        .ifEmpty { sortedHeads.take(1) }
                }
                for (th in heads) {
                    val fallback = savedSlots.getOrNull(th.index)
                    rawTargets += SyncSlot(
                        material = th.filamentMaterial?.ifBlank { null } ?: fallback?.material ?: "PLA",
                        subType = th.filamentSubType.orEmpty(),
                        brand = th.filamentVendor.orEmpty(),
                        colorHex = colorLongToHex(th.filamentColorHex) ?: colorLongToHex(fallback?.colorHex)
                    )
                }
            }
            return useAce to rawTargets
        }

        internal fun buildOauthUrls(loginCmd: JSONObject?): JSONObject {
            val out = JSONObject()
            val backendUrl = loginCmd?.optString("backend_url", "")?.trimEnd('/').orEmpty()
            val pkce = loginCmd?.optJSONObject("pkce") ?: return out
            val challenge = pkce.optString("code_challenge", "")
            val method = pkce.optString("code_challenge_method", "S256").ifBlank { "S256" }
            val redirectUri = pkce.optString("redirect_uri", "")
            val state = pkce.optString("state", "")
            if (backendUrl.isBlank() || challenge.isBlank() || redirectUri.isBlank()) return out

            val redirectWithState = if (state.isNotBlank()) {
                val sep = if (redirectUri.contains('?')) "&" else "?"
                "$redirectUri${sep}orca_state=${URLEncoder.encode(state, "UTF-8")}"
            } else {
                redirectUri
            }
            val encRedirect = URLEncoder.encode(redirectWithState, "UTF-8")
            val encChallenge = URLEncoder.encode(challenge, "UTF-8")
            val encMethod = URLEncoder.encode(method, "UTF-8")
            for (provider in listOf("google", "github", "apple", "facebook")) {
                val url = "$backendUrl/auth/v1/authorize?provider=$provider&code_challenge=$encChallenge&code_challenge_method=$encMethod&redirect_to=$encRedirect"
                out.put(provider, url)
            }
            return out
        }

        internal fun parseQueryParams(rawQuery: String?): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            val q = rawQuery?.trim()?.trimStart('?') ?: return out
            if (q.isEmpty()) return out
            for (part in q.split('&')) {
                if (part.isEmpty()) continue
                val idx = part.indexOf('=')
                val k = if (idx >= 0) part.substring(0, idx) else part
                val v = if (idx >= 0) part.substring(idx + 1) else ""
                val dk = runCatching { URLDecoder.decode(k, "UTF-8") }.getOrDefault(k)
                val dv = runCatching { URLDecoder.decode(v, "UTF-8") }.getOrDefault(v)
                if (dk.isNotEmpty()) out[dk] = dv
            }
            return out
        }

        internal fun decodeJwtPayload(jwt: String): JSONObject? {
            val parts = jwt.split('.')
            if (parts.size < 2) return null
            return runCatching {
                val decoded = Base64.getUrlDecoder().decode(parts[1])
                JSONObject(String(decoded, StandardCharsets.UTF_8))
            }.getOrNull()
        }

        internal fun sanitizeLoginCmd(cmd: JSONObject?): JSONObject? {
            if (cmd == null) return null
            val copy = JSONObject(cmd.toString())
            copy.optJSONObject("pkce")?.remove("code_verifier")
            return copy
        }
    }
}

