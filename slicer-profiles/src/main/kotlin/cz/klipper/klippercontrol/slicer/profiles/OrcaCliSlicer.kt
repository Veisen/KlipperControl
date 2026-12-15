package cz.klipper.klippercontrol.slicer.profiles

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

data class OrcaCliStatus(
    val available: Boolean,
    val binaryPath: String? = null,
    val version: String? = null
)

data class OrcaCliSliceRequest(
    val modelFile: File,
    val outputDir: File,
    val snapshot: OrcaHardwareSnapshot,
    val slots: List<OrcaFilamentSlot>,
    val settings: OrcaJobSettings,
    val multiExtruderActive: Boolean,
    val scale: Float = 1f,
    val rotationZDeg: Float = 0f,
    val mirrorX: Boolean = false,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val copies: Int = 1,
    val centerOnBed: Boolean = true,
    val primarySlotOverride: Int? = null,
    val resolvedMachine: ResolvedOrcaProfile? = null,
    val resolvedProcess: ResolvedOrcaProfile? = null,
    val resolvedFilaments: Map<Int, ResolvedOrcaProfile> = emptyMap(),
    val gcodeFlavor: String = "klipper",
    val extruderCountOverride: Int? = null,
    val layerChangeGcode: String = "",
    val timeoutSec: Long = 300L
)

data class GcodeHeaderMetadata(
    val totalLayers: Int = 0,
    val estimatedTimeText: String = "",
    val filamentGrams: Double = 0.0,
    val filamentMm: Double = 0.0
)

data class OrcaCliSliceResult(
    val success: Boolean,
    val gcodeFile: File? = null,
    val totalLayers: Int = 0,
    val estimatedTimeText: String = "",
    val filamentGrams: Double = 0.0,
    val filamentMm: Double = 0.0,
    val gcodeSizeBytes: Long = 0L,
    val logs: String = "",
    val error: String? = null
)

data class ExportedCliConfigs(
    val machineJsonFile: File,
    val processJsonFile: File,
    val filamentJsonFiles: List<File>
)

object OrcaCliSlicer {

    fun detectOrcaSlicerBinary(customPath: String? = null, extraDataDir: File? = null): File? {
        val candidates = ArrayList<String>()
        customPath?.trim()?.takeIf { it.isNotEmpty() }?.let { candidates.add(it) }
        System.getenv("KLIPPER_ORCA_SLICER_BIN")?.trim()?.takeIf { it.isNotEmpty() }?.let { candidates.add(it) }
        OrcaCliInstaller.findInstalledBinary(extraDataDir)?.let { candidates.add(it.absolutePath) }

        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        when {
            os.contains("win") -> {
                val localAppData = System.getenv("LOCALAPPDATA").orEmpty()
                val progFiles = System.getenv("ProgramFiles") ?: "C:\\Program Files"
                val progFilesX86 = System.getenv("ProgramFiles(x86)") ?: "C:\\Program Files (x86)"
                candidates.add("$progFiles\\OrcaSlicer\\orca-slicer.exe")
                candidates.add("$progFiles\\OrcaSlicer\\OrcaSlicer.exe")
                if (localAppData.isNotBlank()) {
                    candidates.add("$localAppData\\Programs\\OrcaSlicer\\orca-slicer.exe")
                    candidates.add("$localAppData\\Programs\\OrcaSlicer\\OrcaSlicer.exe")
                }
                candidates.add("$progFilesX86\\OrcaSlicer\\orca-slicer.exe")
                candidates.add("$progFilesX86\\OrcaSlicer\\OrcaSlicer.exe")
            }
            os.contains("mac") -> {
                candidates.add("/Applications/OrcaSlicer.app/Contents/MacOS/OrcaSlicer")
                candidates.add("/Applications/OrcaSlicer.app/Contents/MacOS/orca-slicer")
                candidates.add("/usr/local/bin/orca-slicer")
                candidates.add("/opt/homebrew/bin/orca-slicer")
            }
            else -> {
                candidates.add("/opt/orca-slicer/orca-slicer")
                candidates.add("/usr/local/bin/orca-slicer")
                candidates.add("/usr/bin/orca-slicer")
                candidates.add("/app/bin/orca-slicer")
                candidates.add("/usr/bin/OrcaSlicer")
            }
        }

        for (raw in candidates) {
            val f = File(raw)
            if (f.exists() && f.isFile) return f
        }

        // PATH lookup
        val pathEnv = System.getenv("PATH").orEmpty()
        val pathSep = File.pathSeparator
        val exeNames = if (os.contains("win")) {
            listOf("orca-slicer.exe", "OrcaSlicer.exe", "orca-slicer-cli.exe")
        } else {
            listOf("orca-slicer", "orca-slicer-cli", "OrcaSlicer")
        }
        for (dirStr in pathEnv.split(pathSep)) {
            val dir = dirStr.trim()
            if (dir.isEmpty()) continue
            for (name in exeNames) {
                val f = File(dir, name)
                if (f.exists() && f.isFile) return f
            }
        }

        return null
    }

    fun inspectStatus(customPath: String? = null, extraDataDir: File? = null): OrcaCliStatus {
        val bin = detectOrcaSlicerBinary(customPath, extraDataDir) ?: return OrcaCliStatus(available = false)
        val ver = readBinaryVersion(bin)
        return OrcaCliStatus(
            available = true,
            binaryPath = bin.absolutePath,
            version = ver
        )
    }

    fun readBinaryVersion(binary: File): String? {
        return runCatching {
            val pb = buildHeadlessAwareProcess(listOf(binary.absolutePath, "--help"))
                .redirectErrorStream(true)
            val proc = pb.start()
            val output = proc.inputStream.bufferedReader().readText()
            val finished = proc.waitFor(10, TimeUnit.SECONDS)
            if (!finished) proc.destroyForcibly()
            output.lineSequence()
                .map { it.trim().trimEnd(':') }
                .firstOrNull { it.contains("OrcaSlicer", ignoreCase = true) }
                ?: if (proc.exitValue() == 0) binary.name else null
        }.getOrNull()
    }

    private fun buildHeadlessAwareProcess(cmd: List<String>): ProcessBuilder {
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.US)
        if (!os.contains("win") && !os.contains("mac")) {
            val hasDisplay = !System.getenv("DISPLAY").isNullOrBlank() || !System.getenv("WAYLAND_DISPLAY").isNullOrBlank()
            if (!hasDisplay) {
                val xvfb = findInPath("xvfb-run")
                if (xvfb != null && !cmd.firstOrNull().orEmpty().endsWith("orca-slicer")) {
                    return ProcessBuilder(listOf(xvfb.absolutePath, "-a") + cmd)
                }
                return ProcessBuilder(cmd).apply {
                    environment().putIfAbsent("QT_QPA_PLATFORM", "offscreen")
                }
            }
        }
        return ProcessBuilder(cmd)
    }

    private fun findInPath(exeName: String): File? {
        val pathEnv = System.getenv("PATH").orEmpty()
        for (dir in pathEnv.split(File.pathSeparator)) {
            val trimmed = dir.trim()
            if (trimmed.isEmpty()) continue
            val f = File(trimmed, exeName)
            if (f.exists() && f.isFile && f.canExecute()) return f
        }
        return null
    }

    fun exportCliConfigs(
        configDir: File,
        snapshot: OrcaHardwareSnapshot,
        slots: List<OrcaFilamentSlot>,
        settings: OrcaJobSettings,
        multiExtruderActive: Boolean,
        resolvedMachine: ResolvedOrcaProfile? = null,
        resolvedProcess: ResolvedOrcaProfile? = null,
        resolvedFilaments: Map<Int, ResolvedOrcaProfile> = emptyMap(),
        gcodeFlavor: String = "klipper",
        extruderCountOverride: Int? = null,
        layerChangeGcode: String = ""
    ): ExportedCliConfigs {
        configDir.mkdirs()
        val effectiveSlots = if (slots.isEmpty()) OrcaPrinterSync.resolveSlots(snapshot) else slots
        val primary = effectiveSlots.getOrNull(settings.primarySlotIndex) ?: effectiveSlots.first()
        val extruderCount = (extruderCountOverride ?: if (multiExtruderActive) effectiveSlots.size else 1).coerceAtLeast(1)
        val activeSlots = if (extruderCount == 1) listOf(primary) else {
            val list = ArrayList<OrcaFilamentSlot>(extruderCount)
            for (i in 0 until extruderCount) {
                list.add(effectiveSlots.getOrNull(i) ?: primary.copy(slotIndex = i))
            }
            list
        }

        val bedMinX = snapshot.bedMinX
        val bedMinY = snapshot.bedMinY
        val bedMaxX = bedMinX + snapshot.bedWidth
        val bedMaxY = bedMinY + snapshot.bedDepth
        val maxBedTemp = activeSlots.maxOfOrNull { it.bedTemp } ?: primary.bedTemp

        val defaultStart = if (snapshot.hasPrintStartMacro) {
            "M140 S[bed_temperature_initial_layer_single]\nM104 S[nozzle_temperature_initial_layer]\nPRINT_START BED=[bed_temperature_initial_layer_single] EXTRUDER=[nozzle_temperature_initial_layer]\n"
        } else {
            "G90\nG28\nM190 S[bed_temperature_initial_layer_single]\nM109 S[nozzle_temperature_initial_layer]\n"
        }
        val defaultEnd = if (snapshot.hasPrintEndMacro) {
            "PRINT_END\n"
        } else {
            "M104 S0\nM140 S0\nG91\nG1 Z10 F600\nG90\nM84\n"
        }
        val changeGcode = settings.changeFilamentGcode.ifBlank {
            if (snapshot.feedMode == OrcaFeedMode.MULTI_ACE &&
                (settings.useAceChangeToolMacro || snapshot.hasChangeToolMacro)
            ) {
                "ACE_CHANGE_TOOL TOOL=[next_extruder]\n"
            } else {
                "T[next_extruder]\n"
            }
        }

        // 1. Machine JSON
        val machineName = settings.machineProfileName.ifBlank { "${snapshot.printerName} (KlipperControl)" }
        val machineJson = JSONObject()
        resolvedMachine?.properties?.forEach { (k, v) ->
            putProperty(machineJson, k, v)
        }
        machineJson.put("type", "machine")
        machineJson.put("from", "User")
        machineJson.put("version", "2.2.0.4")
        machineJson.put("name", machineName)
        machineJson.put("printer_settings_id", machineName)
        machineJson.put("instantiation", "true")
        machineJson.put("gcode_flavor", gcodeFlavor.ifBlank { "klipper" })
        machineJson.put(
            "printable_area",
            JSONArray(
                listOf(
                    "${fmtFloat(bedMinX)}x${fmtFloat(bedMinY)}",
                    "${fmtFloat(bedMaxX)}x${fmtFloat(bedMinY)}",
                    "${fmtFloat(bedMaxX)}x${fmtFloat(bedMaxY)}",
                    "${fmtFloat(bedMinX)}x${fmtFloat(bedMaxY)}"
                )
            )
        )
        machineJson.put("printable_height", fmtFloat(max(50f, snapshot.maxPrintHeight)))
        machineJson.put("nozzle_diameter", JSONArray(List(extruderCount) { fmtFloat(snapshot.nozzleDiameter.coerceIn(0.15f, 1.2f)) }))
        machineJson.put("retraction_length", JSONArray(List(extruderCount) { fmtFloat(settings.retractLength.coerceIn(0f, 10f)) }))
        machineJson.put("retraction_speed", JSONArray(List(extruderCount) { fmtFloat(settings.retractSpeed.coerceIn(10f, 120f)) }))
        machineJson.put("z_hop", JSONArray(List(extruderCount) { fmtFloat(settings.zHop.coerceIn(0f, 3f)) }))
        machineJson.put("machine_start_gcode", settings.startGcodeTemplate.ifBlank { defaultStart })
        machineJson.put("machine_end_gcode", settings.endGcodeTemplate.ifBlank { defaultEnd })
        if (layerChangeGcode.isNotBlank()) {
            machineJson.put("layer_change_gcode", layerChangeGcode)
        }
        if (extruderCount > 1) {
            machineJson.put("change_filament_gcode", changeGcode)
            machineJson.put("single_extruder_multi_material", if (snapshot.feedMode == OrcaFeedMode.MULTI_ACE) "1" else "0")
        }

        val machineFile = File(configDir, "machine.json")
        machineFile.writeText(machineJson.toString(2), Charsets.UTF_8)

        // 2. Process JSON
        val processName = settings.processProfileName.ifBlank { "KlipperControl Process" }
        val processJson = JSONObject()
        resolvedProcess?.properties?.forEach { (k, v) ->
            putProperty(processJson, k, v)
        }
        processJson.put("type", "process")
        processJson.put("from", "User")
        processJson.put("version", "2.2.0.4")
        processJson.put("name", processName)
        processJson.put("print_settings_id", processName)
        processJson.put("instantiation", "true")
        processJson.put("layer_height", fmtFloat(settings.layerHeight.coerceIn(0.06f, 0.4f)))
        processJson.put("initial_layer_print_height", fmtFloat(settings.firstLayerHeight.coerceIn(0.1f, 0.45f)))
        processJson.put("line_width", fmtFloat(settings.lineWidth.coerceIn(0.2f, 1.2f)))
        processJson.put("outer_wall_line_width", fmtFloat(settings.outerWallLineWidth.coerceIn(0.2f, 1.2f)))
        processJson.put("wall_generator", if (settings.wallGenerator.equals("arachne", true)) "arachne" else "classic")
        processJson.put("seam_position", settings.seamPosition.ifBlank { "aligned" })
        processJson.put("ironing_type", settings.ironingType.ifBlank { "no ironing" })
        processJson.put("elefant_foot_compensation", fmtFloat(settings.elephantFootComp.coerceIn(0f, 1.0f)))
        processJson.put("wall_loops", settings.perimeters.coerceIn(1, 12).toString())
        processJson.put("top_shell_layers", settings.topSolidLayers.coerceIn(0, 20).toString())
        processJson.put("bottom_shell_layers", settings.bottomSolidLayers.coerceIn(0, 20).toString())
        processJson.put("wall_sequence", settings.wallSequence.ifBlank { "inner wall/outer wall" })
        processJson.put("sparse_infill_density", "${(settings.fillDensity.coerceIn(0f, 1f) * 100f).toInt()}%")
        processJson.put("sparse_infill_pattern", settings.fillPattern.ifBlank { "gyroid" })
        val spd = settings.printSpeed.coerceIn(20f, 500f)
        processJson.put("outer_wall_speed", fmtFloat(spd * settings.outerWallSpeedRatio.coerceIn(0.2f, 1.5f)))
        processJson.put("inner_wall_speed", fmtFloat(spd))
        processJson.put("sparse_infill_speed", fmtFloat(spd))
        processJson.put("internal_solid_infill_speed", fmtFloat(spd * 0.9f))
        processJson.put("travel_speed", fmtFloat(settings.travelSpeed.coerceIn(50f, 800f)))
        processJson.put("initial_layer_speed", fmtFloat(settings.firstLayerSpeed.coerceIn(10f, 150f)))
        processJson.put("initial_layer_infill_speed", fmtFloat(settings.firstLayerSpeed.coerceIn(10f, 150f)))
        processJson.put("enable_support", if (settings.supportEnabled) "1" else "0")
        processJson.put(
            "support_type",
            if (settings.supportType.equals("tree", ignoreCase = true)) "tree(auto)" else "normal(auto)"
        )
        processJson.put("support_threshold_angle", settings.supportAngle.coerceIn(10f, 80f).toInt().toString())
        processJson.put("support_on_build_plate_only", if (settings.supportOnBuildPlateOnly) "1" else "0")
        processJson.put("support_interface_top_layers", settings.supportInterfaceTopLayers.coerceIn(0, 8).toString())
        val brimW = settings.brimWidth.coerceIn(0f, 30f)
        processJson.put("brim_width", fmtFloat(brimW))
        processJson.put("brim_type", if (brimW > 0f) settings.brimType.takeIf { it != "no_brim" } ?: "outer_only" else "no_brim")
        processJson.put("skirt_loops", settings.skirtLoops.coerceIn(0, 10).toString())
        processJson.put("exclude_object", if (settings.labelObjects) "1" else "0")
        val towerW = settings.wipeTowerWidth.coerceIn(25f, min(80f, snapshot.bedWidth * 0.35f))
        val towerX = (bedMinX + snapshot.bedWidth - towerW - 15f).coerceAtLeast(bedMinX + 10f)
        val towerY = (bedMinY + snapshot.bedDepth - 45f).coerceAtLeast(bedMinY + 15f)
        processJson.put("enable_prime_tower", if (extruderCount > 1 && settings.wipeTowerEnabled) "1" else "0")
        processJson.put("prime_tower_width", fmtFloat(towerW))
        processJson.put("wipe_tower_x", JSONArray(listOf(fmtFloat(towerX))))
        processJson.put("wipe_tower_y", JSONArray(listOf(fmtFloat(towerY))))

        val processFile = File(configDir, "process.json")
        processFile.writeText(processJson.toString(2), Charsets.UTF_8)

        // 3. Filament JSON(s)
        val filamentFiles = activeSlots.mapIndexed { idx, slot ->
            val filName = slot.profileName.ifBlank { "${slot.material} (${slot.sourceLabel})" }
            val filJson = JSONObject()
            resolvedFilaments[slot.slotIndex]?.properties?.forEach { (k, v) ->
                putProperty(filJson, k, v)
            }
            filJson.put("type", "filament")
            filJson.put("from", "User")
            filJson.put("version", "2.2.0.4")
            filJson.put("name", filName)
            filJson.put("filament_settings_id", JSONArray(listOf(filName)))
            filJson.put("instantiation", "true")
            filJson.put("filament_type", JSONArray(listOf(slot.material.ifBlank { "PLA" })))
            filJson.put("default_filament_colour", JSONArray(listOf(slot.colorCssHex)))
            filJson.put("nozzle_temperature", JSONArray(listOf(slot.nozzleTemp.toString())))
            filJson.put("nozzle_temperature_initial_layer", JSONArray(listOf(slot.nozzleTemp.toString())))
            filJson.put("hot_plate_temp", JSONArray(listOf(maxBedTemp.toString())))
            filJson.put("hot_plate_temp_initial_layer", JSONArray(listOf(maxBedTemp.toString())))
            filJson.put("textured_plate_temp", JSONArray(listOf(maxBedTemp.toString())))
            filJson.put("textured_plate_temp_initial_layer", JSONArray(listOf(maxBedTemp.toString())))
            filJson.put("eng_plate_temp", JSONArray(listOf(maxBedTemp.toString())))
            filJson.put("eng_plate_temp_initial_layer", JSONArray(listOf(maxBedTemp.toString())))
            filJson.put("cool_plate_temp", JSONArray(listOf(maxBedTemp.toString())))
            filJson.put("cool_plate_temp_initial_layer", JSONArray(listOf(maxBedTemp.toString())))
            filJson.put("filament_flow_ratio", JSONArray(listOf(fmtFloat(slot.flowRatio.coerceIn(0.5f, 1.5f)))))
            filJson.put("filament_max_volumetric_speed", JSONArray(listOf(fmtFloat(slot.maxVolumetricSpeed.coerceIn(1f, 60f)))))
            filJson.put("enable_pressure_advance", JSONArray(listOf(if (slot.pressureAdvance > 0f) "1" else "0")))
            filJson.put("pressure_advance", JSONArray(listOf(String.format(Locale.US, "%.4f", slot.pressureAdvance.coerceIn(0f, 1.5f)))))
            filJson.put("fan_min_speed", JSONArray(listOf(slot.fanMinSpeed.coerceIn(0, 100).toString())))
            filJson.put("fan_max_speed", JSONArray(listOf(slot.fanMaxSpeed.coerceIn(0, 100).toString())))
            filJson.put("overhang_fan_speed", JSONArray(listOf(slot.overhangFanSpeed.coerceIn(0, 100).toString())))
            filJson.put("additional_cooling_fan_speed", JSONArray(listOf(slot.additionalCoolingFanSpeed.coerceIn(0, 100).toString())))
            filJson.put("slow_down_layer_time", JSONArray(listOf(fmtFloat(slot.slowDownLayerTime.coerceIn(0f, 60f)))))
            filJson.put("slow_down_min_speed", JSONArray(listOf(fmtFloat(slot.slowDownMinSpeed.coerceIn(1f, 200f)))))
            filJson.put("close_fan_the_first_x_layers", JSONArray(listOf(slot.closeFanFirstLayers.coerceIn(0, 20).toString())))
            filJson.put("full_fan_speed_layer", JSONArray(listOf(slot.fullFanSpeedLayers.coerceIn(0, 20).toString())))
            filJson.put("filament_cost", JSONArray(listOf(fmtFloat(slot.cost.coerceAtLeast(0f)))))
            if (!filJson.has("filament_density")) {
                filJson.put("filament_density", JSONArray(listOf(defaultDensityForMaterial(slot.material))))
            }

            val outFile = File(configDir, "filament_$idx.json")
            outFile.writeText(filJson.toString(2), Charsets.UTF_8)
            outFile
        }

        return ExportedCliConfigs(
            machineJsonFile = machineFile,
            processJsonFile = processFile,
            filamentJsonFiles = filamentFiles
        )
    }

    fun sliceModel(
        binary: File,
        request: OrcaCliSliceRequest,
        onLog: (String) -> Unit = {}
    ): OrcaCliSliceResult {
        if (!binary.exists() || !binary.isFile) {
            return OrcaCliSliceResult(success = false, error = "OrcaSlicer binary not found: ${binary.absolutePath}")
        }
        if (!request.modelFile.exists() || !request.modelFile.isFile) {
            return OrcaCliSliceResult(success = false, error = "Model file not found: ${request.modelFile.absolutePath}")
        }

        val configDir = File(request.outputDir, "cfg")
        val outDir = File(request.outputDir, "out")
        outDir.listFiles()?.forEach { it.deleteRecursively() }
        outDir.mkdirs()

        val exported = exportCliConfigs(
            configDir = configDir,
            snapshot = request.snapshot,
            slots = request.slots,
            settings = request.settings,
            multiExtruderActive = request.multiExtruderActive,
            resolvedMachine = request.resolvedMachine,
            resolvedProcess = request.resolvedProcess,
            resolvedFilaments = request.resolvedFilaments,
            gcodeFlavor = request.gcodeFlavor,
            extruderCountOverride = request.extruderCountOverride,
            layerChangeGcode = request.layerChangeGcode
        )

        val needsArrangedPlate = request.mirrorX ||
            request.copies > 1 ||
            kotlin.math.abs(request.offsetX) > 0.05f ||
            kotlin.math.abs(request.offsetY) > 0.05f
        val effectiveModelFile = if (needsArrangedPlate) {
            val fullMesh = SimpleStlParser.parseAnyModelFile(request.modelFile, maxPreviewTriangles = 2_000_000)
            if (fullMesh != null) {
                SimpleStlParser.writeArrangedPlateStl(
                    mesh = fullMesh,
                    outFile = File(configDir, "plate_arranged.stl"),
                    bedMinX = request.snapshot.bedMinX,
                    bedMinY = request.snapshot.bedMinY,
                    bedWidth = request.snapshot.bedWidth,
                    bedDepth = request.snapshot.bedDepth,
                    scale = request.scale.coerceIn(0.05f, 20f),
                    rotationZDeg = request.rotationZDeg,
                    mirrorX = request.mirrorX,
                    offsetX = request.offsetX,
                    offsetY = request.offsetY,
                    copies = request.copies.coerceIn(1, 25),
                    centerOnBed = request.centerOnBed
                )
            } else {
                request.modelFile
            }
        } else {
            request.modelFile
        }
        val bakedTransform = effectiveModelFile.name == "plate_arranged.stl"

        val cmd = ArrayList<String>()
        cmd.add(binary.absolutePath)
        cmd.add("--slice")
        cmd.add("0")
        cmd.add("--debug")
        cmd.add("2")
        cmd.add("--arrange")
        cmd.add(if (!bakedTransform && request.centerOnBed) "1" else "0")
        cmd.add("--ensure-on-bed")
        if (request.multiExtruderActive && exported.filamentJsonFiles.size > 1) {
            cmd.add("--allow-mix-temp")
        }
        if (!bakedTransform && kotlin.math.abs(request.scale - 1f) > 0.001f) {
            cmd.add("--scale")
            cmd.add(String.format(Locale.US, "%.4f", request.scale.coerceIn(0.05f, 20f)))
        }
        if (!bakedTransform && kotlin.math.abs(request.rotationZDeg) > 0.01f) {
            cmd.add("--rotate")
            cmd.add(String.format(Locale.US, "%.2f", request.rotationZDeg))
        }
        val filId = ((request.primarySlotOverride ?: request.settings.primarySlotIndex) + 1)
            .coerceIn(1, exported.filamentJsonFiles.size.coerceAtLeast(1))
        if (exported.filamentJsonFiles.size > 1) {
            cmd.add("--load-filament-ids")
            cmd.add(filId.toString())
        }
        cmd.add("--outputdir")
        cmd.add(outDir.absolutePath)
        cmd.add("--load-settings")
        cmd.add("${exported.machineJsonFile.absolutePath};${exported.processJsonFile.absolutePath}")
        cmd.add("--load-filaments")
        cmd.add(exported.filamentJsonFiles.joinToString(";") { it.absolutePath })
        cmd.add(effectiveModelFile.absolutePath)

        val logBuf = StringBuilder()
        val proc = try {
            buildHeadlessAwareProcess(cmd)
                .redirectErrorStream(true)
                .start()
        } catch (e: Exception) {
            return OrcaCliSliceResult(
                success = false,
                error = e.message ?: "Failed to start OrcaSlicer"
            )
        }

        proc.inputStream.bufferedReader().use { reader ->
            var line = reader.readLine()
            while (line != null) {
                logBuf.appendLine(line)
                onLog(line)
                line = reader.readLine()
            }
        }

        val finished = proc.waitFor(request.timeoutSec, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return OrcaCliSliceResult(
                success = false,
                logs = logBuf.toString(),
                error = "OrcaSlicer timed out after ${request.timeoutSec}s"
            )
        }

        val exitCode = proc.exitValue()
        val gcodeFiles = outDir.walkTopDown()
            .filter { it.isFile && it.extension.equals("gcode", ignoreCase = true) }
            .sortedByDescending { it.length() }
            .toList()
        val rawGcodeFile = gcodeFiles.firstOrNull()

        if (exitCode != 0 || rawGcodeFile == null) {
            val tailLog = logBuf.toString().lines().takeLast(12).joinToString("\n")
            return OrcaCliSliceResult(
                success = false,
                logs = logBuf.toString(),
                error = "OrcaSlicer exit=$exitCode${if (rawGcodeFile == null) " (no .gcode generated)" else ""}\n$tailLog"
            )
        }

        // Post-process for Klipper / Multi-ACE
        val effectiveSlots = if (request.slots.isEmpty()) OrcaPrinterSync.resolveSlots(request.snapshot) else request.slots
        val rawText = rawGcodeFile.readText(Charsets.UTF_8)
        val processedText = OrcaPrinterSync.postProcessKlipperGcode(
            rawGcode = rawText,
            feedMode = request.snapshot.feedMode,
            slots = effectiveSlots,
            useAceChangeToolMacro = request.settings.useAceChangeToolMacro
        )
        rawGcodeFile.writeText(processedText, Charsets.UTF_8)

        val meta = parseGcodeMetadata(rawGcodeFile)
        return OrcaCliSliceResult(
            success = true,
            gcodeFile = rawGcodeFile,
            totalLayers = meta.totalLayers,
            estimatedTimeText = meta.estimatedTimeText.ifBlank { "—" },
            filamentGrams = meta.filamentGrams,
            filamentMm = meta.filamentMm,
            gcodeSizeBytes = rawGcodeFile.length(),
            logs = logBuf.toString()
        )
    }

    fun parseGcodeMetadata(gcodeFile: File): GcodeHeaderMetadata {
        if (!gcodeFile.exists() || !gcodeFile.isFile) return GcodeHeaderMetadata()
        val lines = gcodeFile.readLines(Charsets.UTF_8)
        val scanLines = if (lines.size <= 800) {
            lines
        } else {
            lines.take(300) + lines.takeLast(500)
        }

        var totalLayers = 0
        var estTime = ""
        var filamentGrams = 0.0
        var filamentMm = 0.0
        var countedLayerMarkers = 0

        for (raw in scanLines) {
            val line = raw.trim()
            if (!line.startsWith(";")) continue
            val lower = line.lowercase(Locale.US)
            when {
                lower.startsWith("; total layers count") ||
                    lower.startsWith("; total layer number") ||
                    lower.startsWith("; total_layer_number") -> {
                    val valPart = line.substringAfter("=", line.substringAfter(":", "")).trim()
                    valPart.toIntOrNull()?.let { if (it > 0) totalLayers = it }
                }
                lower.startsWith("; estimated printing time (normal mode)") -> {
                    estTime = line.substringAfter("=", line.substringAfter(":", "")).trim()
                }
                estTime.isBlank() && lower.startsWith("; estimated printing time") -> {
                    estTime = line.substringAfter("=", line.substringAfter(":", "")).trim()
                }
                lower.startsWith("; filament used [g]") || lower.startsWith("; total filament used [g]") -> {
                    val vals = line.substringAfter("=", line.substringAfter(":", "")).split(',')
                    val sum = vals.mapNotNull { it.trim().toDoubleOrNull() }.sum()
                    if (sum > 0.0) filamentGrams = sum
                }
                lower.startsWith("; filament used [mm]") -> {
                    val vals = line.substringAfter("=", line.substringAfter(":", "")).split(',')
                    val sum = vals.mapNotNull { it.trim().toDoubleOrNull() }.sum()
                    if (sum > 0.0) filamentMm = sum
                }
                lower.startsWith(";layer_change") || lower.startsWith("; layer_change") -> {
                    countedLayerMarkers++
                }
            }
        }

        if (totalLayers <= 0 && countedLayerMarkers > 0) {
            totalLayers = countedLayerMarkers
        }

        return GcodeHeaderMetadata(
            totalLayers = totalLayers,
            estimatedTimeText = estTime,
            filamentGrams = filamentGrams,
            filamentMm = filamentMm
        )
    }

    private fun defaultDensityForMaterial(material: String): String {
        return when (material.trim().uppercase(Locale.US)) {
            "ABS" -> "1.04"
            "ASA" -> "1.07"
            "PETG", "PETG-CF" -> "1.27"
            "TPU", "TPE" -> "1.21"
            "PA", "PA-CF", "NYLON" -> "1.14"
            "PC" -> "1.20"
            "HIPS" -> "1.04"
            else -> "1.24"
        }
    }

    private fun putProperty(target: JSONObject, key: String, value: Any?) {
        if (key == "inherits" || key == "compatible_printers" || key == "compatible_prints") return
        when (value) {
            null -> Unit
            is List<*> -> target.put(key, JSONArray(value.map { it?.toString() ?: "" }))
            else -> target.put(key, value)
        }
    }

    private fun fmtFloat(v: Float): String {
        val rounded = String.format(Locale.US, "%.3f", v)
        return rounded.trimEnd('0').trimEnd('.')
    }
}
