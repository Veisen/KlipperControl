package cz.klipper.klippercontrol.web

import cz.klipper.klippercontrol.slicer.profiles.OrcaCliSliceRequest
import cz.klipper.klippercontrol.slicer.profiles.OrcaCliSlicer
import cz.klipper.klippercontrol.slicer.profiles.OrcaFilamentSlot
import cz.klipper.klippercontrol.slicer.profiles.OrcaGitHubProfileRepository
import cz.klipper.klippercontrol.slicer.profiles.OrcaHardwareSnapshot
import cz.klipper.klippercontrol.slicer.profiles.OrcaJobSettings
import cz.klipper.klippercontrol.slicer.profiles.OrcaPresetStore
import cz.klipper.klippercontrol.slicer.profiles.OrcaPrinterSync
import cz.klipper.klippercontrol.slicer.profiles.OrcaProfileType
import cz.klipper.klippercontrol.slicer.profiles.OrcaSlicerPreset
import cz.klipper.klippercontrol.slicer.profiles.OrcaSyncedAceSlot
import cz.klipper.klippercontrol.slicer.profiles.OrcaSyncedAceUnit
import cz.klipper.klippercontrol.slicer.profiles.OrcaSyncedToolhead
import cz.klipper.klippercontrol.slicer.profiles.ResolvedOrcaProfile
import cz.klipper.klippercontrol.slicer.profiles.SimpleStlParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max

data class WebSliceJob(
    val jobId: String,
    val outputName: String,
    val gcodeFile: File,
    val createdAtMs: Long = System.currentTimeMillis()
)

class WebSlicerService(httpClient: OkHttpClient) {

    private val workRoot: File = File(WebDataPaths.dataDir(), "slicer_jobs").apply { mkdirs() }
    val profileRepo = OrcaGitHubProfileRepository(
        cacheDir = File(WebDataPaths.dataDir(), "orca_profiles"),
        client = httpClient
    )

    private val resolvedCache = ConcurrentHashMap<String, ResolvedOrcaProfile>()
    private val jobs = ConcurrentHashMap<String, WebSliceJob>()
    private val presetStore = OrcaPresetStore(File(WebDataPaths.dataDir(), "slicer_presets.json"))

    fun buildHardwareSnapshot(profileName: String, state: PrinterState): OrcaHardwareSnapshot {
        val heads = state.toolheads.map { th ->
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
        val ace = state.aceUnitStates.map { u ->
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
        val maxZ = max(250f, max(state.bedMaxX - state.bedMinX, state.bedMaxY - state.bedMinY))
        return OrcaHardwareSnapshot(
            printerName = profileName.ifBlank { "Klipper" },
            bedMinX = state.bedMinX,
            bedMinY = state.bedMinY,
            bedMaxX = state.bedMaxX,
            bedMaxY = state.bedMaxY,
            maxPrintHeight = maxZ,
            nozzleDiameter = 0.4f,
            toolheads = heads,
            aceUnits = ace,
            hasMultiAce = state.multiAce.detected || state.aceUnitStates.size > 1 || state.aceUnits.size > 1 || totalAceSlots > 1,
            currentAceSlot = state.multiAce.currentIndex,
            hasChangeToolMacro = state.multiAce.hasChangeToolMacro || state.macros.any { it.equals("ACE_CHANGE_TOOL", ignoreCase = true) },
            hasParkMacro = state.multiAce.hasParkMacro,
            hasFeedMacro = state.multiAce.hasFeedMacro,
            hasPrintStartMacro = state.macros.any { it.equals("PRINT_START", ignoreCase = true) },
            hasPrintEndMacro = state.macros.any { it.equals("PRINT_END", ignoreCase = true) }
        )
    }

    fun buildStatusJson(customPath: String, profileName: String, state: PrinterState, printerKey: String = profileName): JSONObject {
        val status = OrcaCliSlicer.inspectStatus(customPath)
        val snapshot = buildHardwareSnapshot(profileName, state)
        val slots = OrcaPrinterSync.resolveSlots(snapshot)
        val storeSnap = presetStore.load()
        val key = printerKey.ifBlank { "default" }
        val lastSettings = storeSnap.lastByPrinter[key] ?: OrcaJobSettings(useAceChangeToolMacro = snapshot.hasChangeToolMacro)
        return JSONObject().apply {
            put("binaryAvailable", status.available)
            put("binaryPath", status.binaryPath ?: "")
            put("version", status.version ?: "")
            put("configuredPath", customPath)
            put("snapshot", snapshotToJson(snapshot))
            put("slots", slotsToJson(slots))
            put("lastSettings", OrcaPrinterSync.jobSettingsToJson(lastSettings))
            put("presets", presetsArrayToJson(storeSnap.presets))
        }
    }

    fun getPresetsJson(printerKey: String): JSONObject {
        val snap = presetStore.load()
        val key = printerKey.ifBlank { "default" }
        return JSONObject().apply {
            put("presets", presetsArrayToJson(snap.presets))
            put("lastSettings", OrcaPrinterSync.jobSettingsToJson(snap.lastByPrinter[key] ?: OrcaJobSettings()))
        }
    }

    fun savePresetJson(printerKey: String, body: JSONObject): JSONObject {
        val key = printerKey.ifBlank { "default" }
        val sObj = body.optJSONObject("settings") ?: JSONObject()
        val settings = OrcaPrinterSync.jobSettingsFromJson(sObj)
        val action = body.optString("action", "preset")
        val snap = if (action == "last") {
            presetStore.saveLastForPrinter(key, settings)
        } else {
            val id = body.optString("id", "").ifBlank { "preset_${System.currentTimeMillis()}" }
            val name = body.optString("name", "").trim().ifBlank { "Preset" }
            presetStore.upsertPreset(
                OrcaSlicerPreset(
                    id = id,
                    name = name,
                    printerKey = key,
                    settings = settings,
                    primarySlotIndex = body.optInt("primarySlotIndex", settings.primarySlotIndex),
                    multiExtruderActive = body.optBoolean("multiExtruderActive", false),
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
        return JSONObject().apply {
            put("ok", true)
            put("presets", presetsArrayToJson(snap.presets))
            put("lastSettings", OrcaPrinterSync.jobSettingsToJson(snap.lastByPrinter[key] ?: settings))
        }
    }

    fun deletePresetJson(printerKey: String, id: String): JSONObject {
        val snap = presetStore.deletePreset(id)
        val key = printerKey.ifBlank { "default" }
        return JSONObject().apply {
            put("ok", true)
            put("presets", presetsArrayToJson(snap.presets))
            put("lastSettings", OrcaPrinterSync.jobSettingsToJson(snap.lastByPrinter[key] ?: OrcaJobSettings()))
        }
    }

    suspend fun parseModelForPreviewJson(fileName: String, bytes: ByteArray): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val mesh = SimpleStlParser.parseAnyModelBytes(fileName, bytes, maxPreviewTriangles = 12_000)
                ?: error("Unsupported or empty 3D model ($fileName)")
            JSONObject().apply {
                put("fileName", fileName)
                put("triangleCount", mesh.triangleCount)
                put("totalTrianglesInFile", mesh.totalTrianglesInFile)
                put("minX", mesh.minX.toDouble())
                put("maxX", mesh.maxX.toDouble())
                put("minY", mesh.minY.toDouble())
                put("maxY", mesh.maxY.toDouble())
                put("minZ", mesh.minZ.toDouble())
                put("maxZ", mesh.maxZ.toDouble())
                val posArr = JSONArray()
                for (v in mesh.positions) posArr.put(v.toDouble())
                val normArr = JSONArray()
                for (n in mesh.normals) normArr.put(n.toDouble())
                put("positions", posArr)
                put("normals", normArr)
            }
        }
    }

    suspend fun fetchVendorsJson(forceRefresh: Boolean): JSONObject {
        val vendors = profileRepo.fetchVendors(forceRefresh)
        return JSONObject().put("vendors", JSONArray(vendors))
    }

    suspend fun fetchBundleJson(vendor: String, forceRefresh: Boolean): Result<JSONObject> {
        return profileRepo.fetchVendorBundle(vendor, forceRefresh).map { bundle ->
            JSONObject().apply {
                put("vendor", bundle.vendor)
                put("version", bundle.version)
                put("description", bundle.description)
                put("machines", entriesToJson(bundle.machines))
                put("processes", entriesToJson(bundle.processes))
                put("filaments", entriesToJson(bundle.filaments))
            }
        }
    }

    suspend fun resolveProfileJson(
        vendor: String,
        name: String,
        typeStr: String,
        forceRefresh: Boolean
    ): Result<JSONObject> {
        val type = runCatching { OrcaProfileType.valueOf(typeStr.uppercase(Locale.US)) }
            .getOrDefault(OrcaProfileType.PROCESS)
        return profileRepo.resolveProfileByName(vendor, name, type, forceRefresh).map { resolved ->
            val key = "${type.name}|$vendor|${resolved.name}"
            resolvedCache[key] = resolved
            JSONObject().apply {
                put("name", resolved.name)
                put("vendor", resolved.vendor)
                put("type", resolved.type.name)
                put("inheritanceChain", JSONArray(resolved.inheritanceChain))
                when (resolved.type) {
                    OrcaProfileType.MACHINE -> {
                        val m = resolved.toMachineSummary()
                        put("summary", JSONObject().apply {
                            put("bedMinX", m.bedMinX)
                            put("bedMinY", m.bedMinY)
                            put("bedWidth", m.bedWidth)
                            put("bedDepth", m.bedDepth)
                            put("maxPrintHeight", m.maxPrintHeight)
                            put("nozzleDiameter", m.nozzleDiameter)
                            if (m.retractLength != null) put("retractLength", m.retractLength)
                            if (m.retractSpeed != null) put("retractSpeed", m.retractSpeed)
                        })
                    }
                    OrcaProfileType.PROCESS -> {
                        val p = resolved.toProcessSummary()
                        put("summary", JSONObject().apply {
                            if (p.layerHeight != null) put("layerHeight", p.layerHeight)
                            if (p.initialLayerHeight != null) put("firstLayerHeight", p.initialLayerHeight)
                            if (p.wallLoops != null) put("perimeters", p.wallLoops)
                            if (p.topShellLayers != null) put("topSolidLayers", p.topShellLayers)
                            if (p.bottomShellLayers != null) put("bottomSolidLayers", p.bottomShellLayers)
                            if (p.sparseInfillDensity != null) put("fillDensity", p.sparseInfillDensity)
                            if (p.sparseInfillPattern != null) put("fillPattern", p.sparseInfillPattern)
                            if (p.printSpeed != null) put("printSpeed", p.printSpeed)
                            if (p.travelSpeed != null) put("travelSpeed", p.travelSpeed)
                            if (p.initialLayerSpeed != null) put("firstLayerSpeed", p.initialLayerSpeed)
                            if (p.enableSupport != null) put("supportEnabled", p.enableSupport)
                            if (p.supportType != null) put("supportType", p.supportType)
                            if (p.supportThresholdAngle != null) put("supportAngle", p.supportThresholdAngle)
                            if (p.brimWidth != null) put("brimWidth", p.brimWidth)
                            if (p.skirtLoops != null) put("skirtLoops", p.skirtLoops)
                            if (p.enablePrimeTower != null) put("wipeTowerEnabled", p.enablePrimeTower)
                            if (p.primeTowerWidth != null) put("wipeTowerWidth", p.primeTowerWidth)
                        })
                    }
                    OrcaProfileType.FILAMENT -> {
                        val f = resolved.toFilamentSummary()
                        put("summary", JSONObject().apply {
                            put("material", f.filamentType)
                            if (f.nozzleTemp != null) put("nozzleTemp", f.nozzleTemp)
                            if (f.bedTemp != null) put("bedTemp", f.bedTemp)
                            if (f.flowRatio != null) put("flowRatio", f.flowRatio)
                            if (f.maxVolumetricSpeed != null) put("maxVolumetricSpeed", f.maxVolumetricSpeed)
                            if (f.enablePressureAdvance == true && f.pressureAdvance != null) {
                                put("pressureAdvance", f.pressureAdvance)
                            }
                            if (f.fanMinSpeed != null) put("fanMinSpeed", f.fanMinSpeed)
                            if (f.fanMaxSpeed != null) put("fanMaxSpeed", f.fanMaxSpeed)
                            if (f.overhangFanSpeed != null) put("overhangFanSpeed", f.overhangFanSpeed)
                            if (f.additionalCoolingFanSpeed != null) put("additionalCoolingFanSpeed", f.additionalCoolingFanSpeed)
                            if (f.slowDownLayerTime != null) put("slowDownLayerTime", f.slowDownLayerTime)
                            if (f.slowDownMinSpeed != null) put("slowDownMinSpeed", f.slowDownMinSpeed)
                            if (f.closeFanFirstLayers != null) put("closeFanFirstLayers", f.closeFanFirstLayers)
                            if (f.fullFanSpeedLayers != null) put("fullFanSpeedLayers", f.fullFanSpeedLayers)
                            if (f.cost != null) put("cost", f.cost)
                        })
                    }
                }
            }
        }
    }

    suspend fun slice(
        customBinaryPath: String,
        profileName: String,
        state: PrinterState,
        fileName: String,
        fileBytes: ByteArray?,
        useCalibrationCube: Boolean,
        paramsJson: JSONObject
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val binary = OrcaCliSlicer.detectOrcaSlicerBinary(customBinaryPath)
                ?: error("OrcaSlicer CLI binary not found. Install OrcaSlicer or set its path.")

            pruneOldJobs()
            val jobId = UUID.randomUUID().toString().take(12)
            val jobDir = File(workRoot, jobId).apply { mkdirs() }

            val modelFile = if (useCalibrationCube || fileBytes == null) {
                SimpleStlParser.writeCalibrationCubeStl(jobDir, 20f)
            } else {
                val safeName = fileName.substringAfterLast('/').substringAfterLast('\\')
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .ifBlank { "model.stl" }
                File(jobDir, safeName).apply { writeBytes(fileBytes) }
            }

            var snapshot = buildHardwareSnapshot(profileName, state)
            paramsJson.optJSONObject("snapshotOverrides")?.let { ov ->
                val minX = ov.optDouble("bedMinX", snapshot.bedMinX.toDouble()).toFloat()
                val minY = ov.optDouble("bedMinY", snapshot.bedMinY.toDouble()).toFloat()
                val w = ov.optDouble("bedWidth", snapshot.bedWidth.toDouble()).toFloat().coerceAtLeast(50f)
                val d = ov.optDouble("bedDepth", snapshot.bedDepth.toDouble()).toFloat().coerceAtLeast(50f)
                val h = ov.optDouble("maxPrintHeight", snapshot.maxPrintHeight.toDouble()).toFloat().coerceAtLeast(50f)
                val nozzle = ov.optDouble("nozzleDiameter", snapshot.nozzleDiameter.toDouble()).toFloat().coerceIn(0.15f, 1.2f)
                snapshot = snapshot.copy(
                    bedMinX = minX,
                    bedMinY = minY,
                    bedMaxX = minX + w,
                    bedMaxY = minY + d,
                    maxPrintHeight = h,
                    nozzleDiameter = nozzle
                )
            }

            val baseSlots = OrcaPrinterSync.resolveSlots(snapshot)
            val parsedSlots = parseSlotsArray(paramsJson.optJSONArray("slots"), baseSlots)
            val sObj = paramsJson.optJSONObject("settings") ?: JSONObject()
            val jobSettings = OrcaPrinterSync.jobSettingsFromJson(
                sObj,
                OrcaJobSettings(useAceChangeToolMacro = snapshot.hasChangeToolMacro)
            )
            presetStore.saveLastForPrinter(profileName.ifBlank { "default" }, jobSettings)

            val resolvedMachine = lookupResolved(paramsJson.optJSONObject("machineProfile"), OrcaProfileType.MACHINE)
            val resolvedProcess = lookupResolved(paramsJson.optJSONObject("processProfile"), OrcaProfileType.PROCESS)
            val resolvedFilaments = linkedMapOf<Int, ResolvedOrcaProfile>()
            paramsJson.optJSONArray("filamentProfiles")?.let { fArr ->
                for (i in 0 until fArr.length()) {
                    val item = fArr.optJSONObject(i) ?: continue
                    val idx = item.optInt("slotIndex", i)
                    lookupResolved(item, OrcaProfileType.FILAMENT)?.let { resolvedFilaments[idx] = it }
                }
            }

            val multiExtruderActive = paramsJson.optBoolean("multiExtruderActive", false)
            val scale = paramsJson.optDouble("scale", 1.0).toFloat()
            val rotationZ = paramsJson.optDouble("rotationZDeg", 0.0).toFloat()
            val mirrorX = paramsJson.optBoolean("mirrorX", false)
            val offsetX = paramsJson.optDouble("offsetX", 0.0).toFloat()
            val offsetY = paramsJson.optDouble("offsetY", 0.0).toFloat()
            val copies = paramsJson.optInt("copies", 1).coerceIn(1, 25)
            val centerOnBed = paramsJson.optBoolean("centerOnBed", true)
            val requestedOutName = paramsJson.optString("outputName", "").trim()
                .ifBlank { modelFile.nameWithoutExtension + ".gcode" }
                .let { if (it.endsWith(".gcode", true)) it else "$it.gcode" }

            val sliceRes = OrcaCliSlicer.sliceModel(
                binary = binary,
                request = OrcaCliSliceRequest(
                    modelFile = modelFile,
                    outputDir = File(jobDir, "slice"),
                    snapshot = snapshot,
                    slots = parsedSlots,
                    settings = jobSettings,
                    multiExtruderActive = multiExtruderActive,
                    scale = scale,
                    rotationZDeg = rotationZ,
                    mirrorX = mirrorX,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    copies = copies,
                    centerOnBed = centerOnBed,
                    resolvedMachine = resolvedMachine,
                    resolvedProcess = resolvedProcess,
                    resolvedFilaments = resolvedFilaments
                )
            )
            val gcodeFile = sliceRes.gcodeFile
            if (!sliceRes.success || gcodeFile == null || !gcodeFile.exists()) {
                error(sliceRes.error ?: "OrcaSlicer CLI failed")
            }

            jobs[jobId] = WebSliceJob(
                jobId = jobId,
                outputName = requestedOutName,
                gcodeFile = gcodeFile
            )

            val gcodeHead = gcodeFile.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.take(80).joinToString("\n")
            }

            JSONObject().apply {
                put("jobId", jobId)
                put("outputName", requestedOutName)
                put("totalLayers", sliceRes.totalLayers)
                put("estimatedTimeText", sliceRes.estimatedTimeText)
                put("filamentGrams", sliceRes.filamentGrams)
                put("filamentMm", sliceRes.filamentMm)
                put("gcodeSizeBytes", sliceRes.gcodeSizeBytes)
                put("gcodeHead", gcodeHead)
                put("logs", sliceRes.logs.lines().takeLast(30).joinToString("\n"))
            }
        }
    }

    fun getJob(jobId: String): WebSliceJob? = jobs[jobId]

    private suspend fun lookupResolved(ref: JSONObject?, type: OrcaProfileType): ResolvedOrcaProfile? {
        if (ref == null) return null
        val vendor = ref.optString("vendor", "").trim()
        val name = ref.optString("name", "").trim()
        if (vendor.isBlank() || name.isBlank()) return null
        val key = "${type.name}|$vendor|$name"
        resolvedCache[key]?.let { return it }
        return profileRepo.resolveProfileByName(vendor, name, type).getOrNull()?.also {
            resolvedCache[key] = it
        }
    }

    private fun parseSlotsArray(arr: JSONArray?, fallback: List<OrcaFilamentSlot>): List<OrcaFilamentSlot> {
        if (arr == null || arr.length() == 0) return fallback
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val def = fallback.getOrNull(i) ?: fallback.firstOrNull()
                val colorHex = when {
                    o.has("colorHex") -> o.optLong("colorHex")
                    o.has("colorCss") -> {
                        val clean = o.optString("colorCss", "#1E88E5").removePrefix("#")
                        (clean.toLongOrNull(16) ?: 0x1E88E5L) or 0xFF000000L
                    }
                    else -> def?.colorHex ?: 0xFF1E88E5L
                }
                add(
                    OrcaFilamentSlot(
                        slotIndex = o.optInt("slotIndex", i),
                        sourceLabel = o.optString("sourceLabel", def?.sourceLabel ?: "T$i"),
                        toolCommand = o.optString("toolCommand", def?.toolCommand ?: "T$i"),
                        material = o.optString("material", def?.material ?: "PLA").uppercase(Locale.US),
                        subType = o.optString("subType", def?.subType ?: ""),
                        colorHex = colorHex,
                        nozzleTemp = o.optInt("nozzleTemp", def?.nozzleTemp ?: 215),
                        bedTemp = o.optInt("bedTemp", def?.bedTemp ?: 60),
                        flowRatio = o.optDouble("flowRatio", def?.flowRatio?.toDouble() ?: 0.98).toFloat(),
                        pressureAdvance = o.optDouble("pressureAdvance", def?.pressureAdvance?.toDouble() ?: 0.04).toFloat(),
                        maxVolumetricSpeed = o.optDouble("maxVolumetricSpeed", def?.maxVolumetricSpeed?.toDouble() ?: 21.0).toFloat(),
                        loaded = o.optBoolean("loaded", def?.loaded ?: true),
                        enabled = o.optBoolean("enabled", def?.enabled ?: true),
                        fanMinSpeed = o.optInt("fanMinSpeed", def?.fanMinSpeed ?: 35),
                        fanMaxSpeed = o.optInt("fanMaxSpeed", def?.fanMaxSpeed ?: 100),
                        overhangFanSpeed = o.optInt("overhangFanSpeed", def?.overhangFanSpeed ?: 100),
                        additionalCoolingFanSpeed = o.optInt("additionalCoolingFanSpeed", def?.additionalCoolingFanSpeed ?: 70),
                        slowDownLayerTime = o.optDouble("slowDownLayerTime", def?.slowDownLayerTime?.toDouble() ?: 6.0).toFloat(),
                        slowDownMinSpeed = o.optDouble("slowDownMinSpeed", def?.slowDownMinSpeed?.toDouble() ?: 15.0).toFloat(),
                        closeFanFirstLayers = o.optInt("closeFanFirstLayers", def?.closeFanFirstLayers ?: 1),
                        fullFanSpeedLayers = o.optInt("fullFanSpeedLayers", def?.fullFanSpeedLayers ?: 3),
                        cost = o.optDouble("cost", def?.cost?.toDouble() ?: 25.0).toFloat(),
                        profileName = o.optString("profileName", def?.profileName ?: "")
                    )
                )
            }
        }
    }

    private fun pruneOldJobs() {
        val now = System.currentTimeMillis()
        val expired = jobs.values.filter { now - it.createdAtMs > 2 * 60 * 60_000L }
        expired.forEach { job ->
            jobs.remove(job.jobId)
            runCatching { job.gcodeFile.parentFile?.parentFile?.deleteRecursively() }
        }
        while (jobs.size > 12) {
            val oldest = jobs.values.minByOrNull { it.createdAtMs } ?: break
            jobs.remove(oldest.jobId)
            runCatching { oldest.gcodeFile.parentFile?.parentFile?.deleteRecursively() }
        }
    }

    private fun snapshotToJson(s: OrcaHardwareSnapshot): JSONObject = JSONObject().apply {
        put("printerName", s.printerName)
        put("bedMinX", s.bedMinX)
        put("bedMinY", s.bedMinY)
        put("bedMaxX", s.bedMaxX)
        put("bedMaxY", s.bedMaxY)
        put("bedWidth", s.bedWidth)
        put("bedDepth", s.bedDepth)
        put("maxPrintHeight", s.maxPrintHeight)
        put("nozzleDiameter", s.nozzleDiameter)
        put("feedMode", s.feedMode.name)
        put("hasMultiAce", s.hasMultiAce)
        put("hasChangeToolMacro", s.hasChangeToolMacro)
        put("toolheadsCount", s.toolheads.size)
        put("aceUnitsCount", s.aceUnits.size)
    }

    private fun slotsToJson(slots: List<OrcaFilamentSlot>): JSONArray = JSONArray().apply {
        slots.forEach { slot ->
            put(JSONObject().apply {
                put("slotIndex", slot.slotIndex)
                put("sourceLabel", slot.sourceLabel)
                put("toolCommand", slot.toolCommand)
                put("material", slot.material)
                put("subType", slot.subType)
                put("colorHex", slot.colorHex)
                put("colorCss", slot.colorCssHex)
                put("nozzleTemp", slot.nozzleTemp)
                put("bedTemp", slot.bedTemp)
                put("flowRatio", slot.flowRatio)
                put("pressureAdvance", slot.pressureAdvance)
                put("maxVolumetricSpeed", slot.maxVolumetricSpeed)
                put("loaded", slot.loaded)
                put("enabled", slot.enabled)
                put("fanMinSpeed", slot.fanMinSpeed)
                put("fanMaxSpeed", slot.fanMaxSpeed)
                put("overhangFanSpeed", slot.overhangFanSpeed)
                put("additionalCoolingFanSpeed", slot.additionalCoolingFanSpeed)
                put("slowDownLayerTime", slot.slowDownLayerTime)
                put("slowDownMinSpeed", slot.slowDownMinSpeed)
                put("closeFanFirstLayers", slot.closeFanFirstLayers)
                put("fullFanSpeedLayers", slot.fullFanSpeedLayers)
                put("cost", slot.cost)
                put("profileName", slot.profileName)
            })
        }
    }

    private fun entriesToJson(entries: List<cz.klipper.klippercontrol.slicer.profiles.OrcaProfileEntry>): JSONArray =
        JSONArray().apply {
            entries.forEach { e ->
                put(JSONObject().apply {
                    put("name", e.name)
                    put("vendor", e.vendor)
                    put("type", e.type.name)
                    put("isBase", e.isLikelyBaseTemplate)
                })
            }
        }

    private fun presetsArrayToJson(presets: List<OrcaSlicerPreset>): JSONArray = JSONArray().apply {
        presets.forEach { p ->
            put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("printerKey", p.printerKey)
                put("primarySlotIndex", p.primarySlotIndex)
                put("multiExtruderActive", p.multiExtruderActive)
                put("updatedAtMs", p.updatedAtMs)
                put("settings", OrcaPrinterSync.jobSettingsToJson(p.settings))
            })
        }
    }
}
