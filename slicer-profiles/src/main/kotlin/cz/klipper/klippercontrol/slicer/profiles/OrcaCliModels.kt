package cz.klipper.klippercontrol.slicer.profiles

import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

enum class OrcaFeedMode {
    SINGLE_EXTRUDER,
    MULTI_TOOLHEAD,
    MULTI_ACE,
    HYBRID_MULTI_ACE_AND_TOOLHEADS
}

data class OrcaSyncedToolhead(
    val index: Int,
    val objectName: String,
    val label: String,
    val temp: Double,
    val target: Double,
    val pressureAdvance: Double,
    val filamentMaterial: String?,
    val filamentSubType: String?,
    val filamentVendor: String?,
    val filamentColorHex: Long?,
    val filamentTemp: Int?,
    val filamentLoaded: Boolean?
)

data class OrcaSyncedAceSlot(
    val unitIndex: Int,
    val slotIndex: Int,
    val status: String,
    val material: String,
    val subType: String,
    val colorHex: Long?,
    val brand: String,
    val temp: Int?
)

data class OrcaSyncedAceUnit(
    val index: Int,
    val label: String,
    val connected: Boolean,
    val slots: List<OrcaSyncedAceSlot>
)

data class OrcaHardwareSnapshot(
    val printerName: String = "Klipper",
    val bedMinX: Float = 0f,
    val bedMinY: Float = 0f,
    val bedMaxX: Float = 270f,
    val bedMaxY: Float = 270f,
    val maxPrintHeight: Float = 270f,
    val nozzleDiameter: Float = 0.4f,
    val toolheads: List<OrcaSyncedToolhead> = emptyList(),
    val aceUnits: List<OrcaSyncedAceUnit> = emptyList(),
    val hasMultiAce: Boolean = false,
    val currentAceSlot: Int? = null,
    val hasChangeToolMacro: Boolean = false,
    val hasParkMacro: Boolean = false,
    val hasFeedMacro: Boolean = false,
    val hasPrintStartMacro: Boolean = true,
    val hasPrintEndMacro: Boolean = true
) {
    val bedWidth: Float get() = (bedMaxX - bedMinX).coerceAtLeast(50f)
    val bedDepth: Float get() = (bedMaxY - bedMinY).coerceAtLeast(50f)

    val feedMode: OrcaFeedMode
        get() {
            val totalAceSlots = aceUnits.sumOf { it.slots.size }
            val multiAceActive = hasMultiAce || totalAceSlots > 1
            val multiHead = toolheads.size > 1
            return when {
                multiAceActive && multiHead -> OrcaFeedMode.HYBRID_MULTI_ACE_AND_TOOLHEADS
                multiAceActive -> OrcaFeedMode.MULTI_ACE
                multiHead -> OrcaFeedMode.MULTI_TOOLHEAD
                else -> OrcaFeedMode.SINGLE_EXTRUDER
            }
        }
}

data class OrcaFilamentSlot(
    val slotIndex: Int,
    val sourceLabel: String,
    val toolCommand: String,
    val material: String,
    val subType: String,
    val colorHex: Long,
    val nozzleTemp: Int,
    val bedTemp: Int,
    val flowRatio: Float,
    val pressureAdvance: Float,
    val maxVolumetricSpeed: Float,
    val loaded: Boolean,
    val enabled: Boolean = true,
    val fanMinSpeed: Int = 35,
    val fanMaxSpeed: Int = 100,
    val overhangFanSpeed: Int = 100,
    val additionalCoolingFanSpeed: Int = 70,
    val slowDownLayerTime: Float = 6f,
    val slowDownMinSpeed: Float = 15f,
    val closeFanFirstLayers: Int = 1,
    val fullFanSpeedLayers: Int = 3,
    val cost: Float = 25f,
    val profileName: String = ""
) {
    val colorCssHex: String
        get() = String.format(Locale.US, "#%06X", colorHex and 0xFFFFFFL)
}

data class OrcaJobSettings(
    val layerHeight: Float = 0.2f,
    val firstLayerHeight: Float = 0.25f,
    val lineWidth: Float = 0.42f,
    val outerWallLineWidth: Float = 0.42f,
    val wallGenerator: String = "classic",
    val seamPosition: String = "aligned",
    val ironingType: String = "no ironing",
    val elephantFootComp: Float = 0.15f,
    val perimeters: Int = 2,
    val topSolidLayers: Int = 4,
    val bottomSolidLayers: Int = 4,
    val wallSequence: String = "inner wall/outer wall",
    val fillDensity: Float = 0.15f,
    val fillPattern: String = "gyroid",
    val printSpeed: Float = 180f,
    val outerWallSpeedRatio: Float = 0.78f,
    val travelSpeed: Float = 350f,
    val firstLayerSpeed: Float = 50f,
    val retractLength: Float = 0.8f,
    val retractSpeed: Float = 45f,
    val zHop: Float = 0.4f,
    val supportEnabled: Boolean = false,
    val supportType: String = "normal",
    val supportAngle: Float = 45f,
    val supportOnBuildPlateOnly: Boolean = false,
    val supportInterfaceTopLayers: Int = 2,
    val brimWidth: Float = 0f,
    val brimType: String = "auto",
    val skirtLoops: Int = 1,
    val wipeTowerEnabled: Boolean = true,
    val wipeTowerWidth: Float = 50f,
    val flushMultiplier: Float = 1.0f,
    val labelObjects: Boolean = true,
    val primarySlotIndex: Int = 0,
    val useAceChangeToolMacro: Boolean = false,
    val startGcodeTemplate: String = "",
    val endGcodeTemplate: String = "",
    val changeFilamentGcode: String = "",
    val processProfileName: String = "",
    val machineProfileName: String = ""
)

data class OrcaSlicerPreset(
    val id: String,
    val name: String,
    val printerKey: String = "",
    val settings: OrcaJobSettings = OrcaJobSettings(),
    val primarySlotIndex: Int = 0,
    val multiExtruderActive: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

object OrcaPrinterSync {

    fun defaultNozzleTempForMaterial(material: String): Int {
        return when (material.trim().uppercase(Locale.US)) {
            "PLA", "PLA+", "PLA-CF", "SILK PLA" -> 215
            "PETG", "PETG-CF" -> 240
            "ABS" -> 255
            "ASA" -> 260
            "TPU", "TPE" -> 225
            "PA", "PA-CF", "NYLON" -> 275
            "PC" -> 270
            "PVA", "BVOH" -> 210
            "HIPS" -> 240
            else -> 215
        }
    }

    fun defaultBedTempForMaterial(material: String): Int {
        return when (material.trim().uppercase(Locale.US)) {
            "PLA", "PLA+", "PLA-CF", "SILK PLA" -> 60
            "PETG", "PETG-CF" -> 75
            "ABS", "ASA" -> 100
            "TPU", "TPE" -> 50
            "PA", "PA-CF", "NYLON" -> 80
            "PC" -> 105
            "PVA", "BVOH" -> 60
            "HIPS" -> 95
            else -> 60
        }
    }

    fun defaultFlowForMaterial(material: String): Float {
        return when (material.trim().uppercase(Locale.US)) {
            "PETG", "PETG-CF" -> 0.96f
            "ABS", "ASA" -> 0.95f
            "TPU", "TPE" -> 1.02f
            else -> 0.98f
        }
    }

    fun defaultVolumetricSpeedForMaterial(material: String): Float {
        return when (material.trim().uppercase(Locale.US)) {
            "TPU", "TPE" -> 6f
            "PETG", "PETG-CF" -> 14f
            "ABS", "ASA" -> 18f
            else -> 21f
        }
    }

    fun resolveSlots(snapshot: OrcaHardwareSnapshot): List<OrcaFilamentSlot> {
        val allAceSlots = snapshot.aceUnits
            .sortedBy { it.index }
            .flatMap { unit ->
                unit.slots.sortedBy { it.slotIndex }.map { unit to it }
            }

        val defaultPalette = longArrayOf(
            0xFF1E88E5L,
            0xFFE53935L,
            0xFF43A047L,
            0xFFFB8C00L,
            0xFF8E24AAL,
            0xFF00ACC1L,
            0xFFFDD835L,
            0xFF6D4C41L
        )

        if (allAceSlots.isNotEmpty() && (snapshot.hasMultiAce || allAceSlots.size > 1) && snapshot.toolheads.size <= 1) {
            val activePa = snapshot.toolheads.firstOrNull()?.pressureAdvance?.toFloat() ?: 0.04f
            return allAceSlots.mapIndexed { globalIdx, (unit, slot) ->
                val mat = slot.material.ifBlank { "PLA" }.uppercase(Locale.US)
                val loaded = slot.status.lowercase(Locale.US) !in setOf("empty", "none", "")
                val nozzle = slot.temp?.takeIf { it in 150..350 } ?: defaultNozzleTempForMaterial(mat)
                val bed = defaultBedTempForMaterial(mat)
                val color = slot.colorHex ?: defaultPalette[globalIdx % defaultPalette.size]
                val cmd = if (snapshot.hasChangeToolMacro) "ACE_CHANGE_TOOL TOOL=$globalIdx" else "T$globalIdx"
                OrcaFilamentSlot(
                    slotIndex = globalIdx,
                    sourceLabel = "${unit.label} · Slot ${slot.slotIndex + 1}",
                    toolCommand = cmd,
                    material = mat,
                    subType = slot.subType,
                    colorHex = color,
                    nozzleTemp = nozzle,
                    bedTemp = bed,
                    flowRatio = defaultFlowForMaterial(mat),
                    pressureAdvance = activePa.takeIf { it > 0f } ?: 0.04f,
                    maxVolumetricSpeed = defaultVolumetricSpeedForMaterial(mat),
                    loaded = loaded,
                    enabled = loaded || globalIdx == 0
                )
            }
        }

        if (snapshot.toolheads.size > 1) {
            return snapshot.toolheads.sortedBy { it.index }.mapIndexed { idx, th ->
                val mat = th.filamentMaterial?.ifBlank { null }?.uppercase(Locale.US) ?: "PLA"
                val nozzle = th.filamentTemp?.takeIf { it in 150..350 } ?: defaultNozzleTempForMaterial(mat)
                val bed = defaultBedTempForMaterial(mat)
                val color = th.filamentColorHex ?: defaultPalette[idx % defaultPalette.size]
                val loaded = th.filamentLoaded ?: true
                OrcaFilamentSlot(
                    slotIndex = idx,
                    sourceLabel = "${th.label} (${th.objectName})",
                    toolCommand = "T$idx",
                    material = mat,
                    subType = th.filamentSubType.orEmpty(),
                    colorHex = color,
                    nozzleTemp = nozzle,
                    bedTemp = bed,
                    flowRatio = defaultFlowForMaterial(mat),
                    pressureAdvance = th.pressureAdvance.toFloat().takeIf { it > 0f } ?: 0.04f,
                    maxVolumetricSpeed = defaultVolumetricSpeedForMaterial(mat),
                    loaded = loaded,
                    enabled = loaded || idx == 0
                )
            }
        }

        val th = snapshot.toolheads.firstOrNull()
        val aceActive = allAceSlots.getOrNull(snapshot.currentAceSlot ?: -1)?.second
        val mat = (th?.filamentMaterial?.ifBlank { null }
            ?: aceActive?.material?.ifBlank { null }
            ?: "PLA").uppercase(Locale.US)
        val nozzle = th?.filamentTemp?.takeIf { it in 150..350 }
            ?: aceActive?.temp?.takeIf { it in 150..350 }
            ?: defaultNozzleTempForMaterial(mat)
        val color = th?.filamentColorHex ?: aceActive?.colorHex ?: defaultPalette[0]
        return listOf(
            OrcaFilamentSlot(
                slotIndex = 0,
                sourceLabel = th?.let { "${it.label} (${it.objectName})" } ?: "T0 (extruder)",
                toolCommand = "T0",
                material = mat,
                subType = th?.filamentSubType ?: aceActive?.subType.orEmpty(),
                colorHex = color,
                nozzleTemp = nozzle,
                bedTemp = defaultBedTempForMaterial(mat),
                flowRatio = defaultFlowForMaterial(mat),
                pressureAdvance = th?.pressureAdvance?.toFloat()?.takeIf { it > 0f } ?: 0.04f,
                maxVolumetricSpeed = defaultVolumetricSpeedForMaterial(mat),
                loaded = th?.filamentLoaded ?: true,
                enabled = true
            )
        )
    }

    fun applyProcessProfile(
        current: OrcaJobSettings,
        resolved: ResolvedOrcaProfile
    ): OrcaJobSettings {
        val summary = resolved.toProcessSummary()
        return current.copy(
            layerHeight = (summary.layerHeight ?: current.layerHeight).coerceIn(0.06f, 0.4f),
            firstLayerHeight = (summary.initialLayerHeight ?: current.firstLayerHeight).coerceIn(0.1f, 0.45f),
            perimeters = (summary.wallLoops ?: current.perimeters).coerceIn(1, 12),
            topSolidLayers = (summary.topShellLayers ?: current.topSolidLayers).coerceIn(0, 20),
            bottomSolidLayers = (summary.bottomShellLayers ?: current.bottomSolidLayers).coerceIn(0, 20),
            fillDensity = (summary.sparseInfillDensity ?: current.fillDensity).coerceIn(0f, 1f),
            fillPattern = summary.sparseInfillPattern?.takeIf { it.isNotBlank() } ?: current.fillPattern,
            printSpeed = (summary.printSpeed ?: current.printSpeed).coerceIn(20f, 500f),
            travelSpeed = (summary.travelSpeed ?: current.travelSpeed).coerceIn(50f, 800f),
            firstLayerSpeed = (summary.initialLayerSpeed ?: current.firstLayerSpeed).coerceIn(10f, 150f),
            supportEnabled = summary.enableSupport ?: current.supportEnabled,
            supportType = summary.supportType ?: current.supportType,
            supportAngle = (summary.supportThresholdAngle ?: current.supportAngle).coerceIn(10f, 80f),
            brimWidth = (summary.brimWidth ?: current.brimWidth).coerceIn(0f, 30f),
            skirtLoops = (summary.skirtLoops ?: current.skirtLoops).coerceIn(0, 10),
            wipeTowerEnabled = summary.enablePrimeTower ?: current.wipeTowerEnabled,
            wipeTowerWidth = (summary.primeTowerWidth ?: current.wipeTowerWidth).coerceIn(25f, 80f),
            processProfileName = resolved.name
        )
    }

    fun applyFilamentProfile(
        slot: OrcaFilamentSlot,
        resolved: ResolvedOrcaProfile
    ): OrcaFilamentSlot {
        val summary = resolved.toFilamentSummary()
        val resolvedPa = if (summary.enablePressureAdvance == true && summary.pressureAdvance != null) {
            summary.pressureAdvance.coerceIn(0f, 1.5f)
        } else {
            slot.pressureAdvance
        }
        return slot.copy(
            material = summary.filamentType.ifBlank { slot.material },
            nozzleTemp = (summary.nozzleTemp ?: slot.nozzleTemp).coerceIn(150, 350),
            bedTemp = (summary.bedTemp ?: slot.bedTemp).coerceIn(0, 140),
            flowRatio = (summary.flowRatio ?: slot.flowRatio).coerceIn(0.5f, 1.5f),
            pressureAdvance = resolvedPa,
            maxVolumetricSpeed = (summary.maxVolumetricSpeed ?: slot.maxVolumetricSpeed).coerceIn(1f, 60f),
            fanMinSpeed = (summary.fanMinSpeed ?: slot.fanMinSpeed).coerceIn(0, 100),
            fanMaxSpeed = (summary.fanMaxSpeed ?: slot.fanMaxSpeed).coerceIn(0, 100),
            overhangFanSpeed = (summary.overhangFanSpeed ?: slot.overhangFanSpeed).coerceIn(0, 100),
            additionalCoolingFanSpeed = (summary.additionalCoolingFanSpeed ?: slot.additionalCoolingFanSpeed).coerceIn(0, 100),
            slowDownLayerTime = (summary.slowDownLayerTime ?: slot.slowDownLayerTime).coerceIn(0f, 60f),
            slowDownMinSpeed = (summary.slowDownMinSpeed ?: slot.slowDownMinSpeed).coerceIn(1f, 200f),
            closeFanFirstLayers = (summary.closeFanFirstLayers ?: slot.closeFanFirstLayers).coerceIn(0, 20),
            fullFanSpeedLayers = (summary.fullFanSpeedLayers ?: slot.fullFanSpeedLayers).coerceIn(0, 20),
            cost = (summary.cost ?: slot.cost).coerceAtLeast(0f),
            profileName = resolved.name
        )
    }

    fun applyMachineProfile(
        snapshot: OrcaHardwareSnapshot,
        settings: OrcaJobSettings,
        resolved: ResolvedOrcaProfile,
        applyBedDimensions: Boolean = true,
        applyGcodeTemplates: Boolean = false
    ): Pair<OrcaHardwareSnapshot, OrcaJobSettings> {
        val summary = resolved.toMachineSummary()
        val updatedSnapshot = snapshot.copy(
            printerName = summary.name.ifBlank { snapshot.printerName },
            bedMinX = if (applyBedDimensions) summary.bedMinX else snapshot.bedMinX,
            bedMinY = if (applyBedDimensions) summary.bedMinY else snapshot.bedMinY,
            bedMaxX = if (applyBedDimensions) summary.bedMinX + summary.bedWidth else snapshot.bedMaxX,
            bedMaxY = if (applyBedDimensions) summary.bedMinY + summary.bedDepth else snapshot.bedMaxY,
            maxPrintHeight = if (applyBedDimensions) summary.maxPrintHeight else snapshot.maxPrintHeight,
            nozzleDiameter = summary.nozzleDiameter
        )
        val updatedSettings = settings.copy(
            retractLength = (summary.retractLength ?: settings.retractLength).coerceIn(0f, 10f),
            retractSpeed = (summary.retractSpeed ?: settings.retractSpeed).coerceIn(10f, 120f),
            startGcodeTemplate = if (applyGcodeTemplates && summary.startGcode.isNotBlank()) {
                summary.startGcode
            } else {
                settings.startGcodeTemplate
            },
            endGcodeTemplate = if (applyGcodeTemplates && summary.endGcode.isNotBlank()) {
                summary.endGcode
            } else {
                settings.endGcodeTemplate
            },
            machineProfileName = resolved.name
        )
        return updatedSnapshot to updatedSettings
    }

    fun postProcessKlipperGcode(
        rawGcode: String,
        feedMode: OrcaFeedMode,
        slots: List<OrcaFilamentSlot>,
        useAceChangeToolMacro: Boolean
    ): String {
        if (rawGcode.isBlank()) return rawGcode
        val lines = rawGcode.lines()
        val out = ArrayList<String>(lines.size + 16)
        out.add("; sliced_by: KlipperControl (OrcaSlicer CLI)")
        out.add("; feed_mode: ${feedMode.name}")
        if (slots.isNotEmpty()) {
            out.add("; synced_slots: ${slots.joinToString(",") { "${it.slotIndex}:${it.material}:${it.colorCssHex}" }}")
        }

        val toolRegex = Regex("""^T(\d+)(\s*;.*)?$""")
        val m104Regex = Regex("""^M104\s+S(\d+(?:\.\d+)?)(?:\s+T(\d+))?(.*)$""")
        val minPrintTemp = (slots.minOfOrNull { it.nozzleTemp } ?: 200) - 25

        for (line in lines) {
            val trimmed = line.trim()
            if (feedMode == OrcaFeedMode.MULTI_ACE) {
                val m104 = m104Regex.matchEntire(trimmed)
                if (m104 != null) {
                    val temp = m104.groupValues[1].toFloatOrNull() ?: 0f
                    if (temp in 1f..minPrintTemp.toFloat()) {
                        out.add("; stripped single-nozzle standby cool-down: $trimmed")
                        continue
                    }
                    if (m104.groupValues[2].isNotEmpty()) {
                        out.add("M104 S${m104.groupValues[1]}${m104.groupValues[3]}")
                        continue
                    }
                }
                if (useAceChangeToolMacro) {
                    val tMatch = toolRegex.matchEntire(trimmed)
                    if (tMatch != null) {
                        val idx = tMatch.groupValues[1]
                        val comment = tMatch.groupValues[2]
                        out.add("ACE_CHANGE_TOOL TOOL=$idx$comment")
                        continue
                    }
                }
            }
            out.add(line)
        }
        return out.joinToString("\n")
    }

    fun jobSettingsToJson(s: OrcaJobSettings): JSONObject = JSONObject().apply {
        put("layerHeight", s.layerHeight.toDouble())
        put("firstLayerHeight", s.firstLayerHeight.toDouble())
        put("lineWidth", s.lineWidth.toDouble())
        put("outerWallLineWidth", s.outerWallLineWidth.toDouble())
        put("wallGenerator", s.wallGenerator)
        put("seamPosition", s.seamPosition)
        put("ironingType", s.ironingType)
        put("elephantFootComp", s.elephantFootComp.toDouble())
        put("perimeters", s.perimeters)
        put("topSolidLayers", s.topSolidLayers)
        put("bottomSolidLayers", s.bottomSolidLayers)
        put("wallSequence", s.wallSequence)
        put("fillDensity", s.fillDensity.toDouble())
        put("fillPattern", s.fillPattern)
        put("printSpeed", s.printSpeed.toDouble())
        put("outerWallSpeedRatio", s.outerWallSpeedRatio.toDouble())
        put("travelSpeed", s.travelSpeed.toDouble())
        put("firstLayerSpeed", s.firstLayerSpeed.toDouble())
        put("retractLength", s.retractLength.toDouble())
        put("retractSpeed", s.retractSpeed.toDouble())
        put("zHop", s.zHop.toDouble())
        put("supportEnabled", s.supportEnabled)
        put("supportType", s.supportType)
        put("supportAngle", s.supportAngle.toDouble())
        put("supportOnBuildPlateOnly", s.supportOnBuildPlateOnly)
        put("supportInterfaceTopLayers", s.supportInterfaceTopLayers)
        put("brimWidth", s.brimWidth.toDouble())
        put("brimType", s.brimType)
        put("skirtLoops", s.skirtLoops)
        put("wipeTowerEnabled", s.wipeTowerEnabled)
        put("wipeTowerWidth", s.wipeTowerWidth.toDouble())
        put("flushMultiplier", s.flushMultiplier.toDouble())
        put("labelObjects", s.labelObjects)
        put("primarySlotIndex", s.primarySlotIndex)
        put("useAceChangeToolMacro", s.useAceChangeToolMacro)
        put("startGcodeTemplate", s.startGcodeTemplate)
        put("endGcodeTemplate", s.endGcodeTemplate)
        put("changeFilamentGcode", s.changeFilamentGcode)
        put("processProfileName", s.processProfileName)
        put("machineProfileName", s.machineProfileName)
    }

    fun jobSettingsFromJson(o: JSONObject, base: OrcaJobSettings = OrcaJobSettings()): OrcaJobSettings {
        return base.copy(
            layerHeight = o.optDouble("layerHeight", base.layerHeight.toDouble()).toFloat().coerceIn(0.06f, 0.4f),
            firstLayerHeight = o.optDouble("firstLayerHeight", base.firstLayerHeight.toDouble()).toFloat().coerceIn(0.1f, 0.45f),
            lineWidth = o.optDouble("lineWidth", base.lineWidth.toDouble()).toFloat().coerceIn(0.2f, 1.2f),
            outerWallLineWidth = o.optDouble("outerWallLineWidth", base.outerWallLineWidth.toDouble()).toFloat().coerceIn(0.2f, 1.2f),
            wallGenerator = o.optString("wallGenerator", base.wallGenerator).ifBlank { base.wallGenerator },
            seamPosition = o.optString("seamPosition", base.seamPosition).ifBlank { base.seamPosition },
            ironingType = o.optString("ironingType", base.ironingType).ifBlank { base.ironingType },
            elephantFootComp = o.optDouble("elephantFootComp", base.elephantFootComp.toDouble()).toFloat().coerceIn(0f, 1.0f),
            perimeters = o.optInt("perimeters", base.perimeters).coerceIn(1, 12),
            topSolidLayers = o.optInt("topSolidLayers", base.topSolidLayers).coerceIn(0, 20),
            bottomSolidLayers = o.optInt("bottomSolidLayers", base.bottomSolidLayers).coerceIn(0, 20),
            wallSequence = o.optString("wallSequence", base.wallSequence).ifBlank { base.wallSequence },
            fillDensity = o.optDouble("fillDensity", base.fillDensity.toDouble()).toFloat().coerceIn(0f, 1f),
            fillPattern = o.optString("fillPattern", base.fillPattern).ifBlank { base.fillPattern },
            printSpeed = o.optDouble("printSpeed", base.printSpeed.toDouble()).toFloat().coerceIn(20f, 500f),
            outerWallSpeedRatio = o.optDouble("outerWallSpeedRatio", base.outerWallSpeedRatio.toDouble()).toFloat().coerceIn(0.2f, 1.5f),
            travelSpeed = o.optDouble("travelSpeed", base.travelSpeed.toDouble()).toFloat().coerceIn(50f, 800f),
            firstLayerSpeed = o.optDouble("firstLayerSpeed", base.firstLayerSpeed.toDouble()).toFloat().coerceIn(10f, 150f),
            retractLength = o.optDouble("retractLength", base.retractLength.toDouble()).toFloat().coerceIn(0f, 10f),
            retractSpeed = o.optDouble("retractSpeed", base.retractSpeed.toDouble()).toFloat().coerceIn(10f, 120f),
            zHop = o.optDouble("zHop", base.zHop.toDouble()).toFloat().coerceIn(0f, 3f),
            supportEnabled = o.optBoolean("supportEnabled", base.supportEnabled),
            supportType = o.optString("supportType", base.supportType).ifBlank { base.supportType },
            supportAngle = o.optDouble("supportAngle", base.supportAngle.toDouble()).toFloat().coerceIn(10f, 80f),
            supportOnBuildPlateOnly = o.optBoolean("supportOnBuildPlateOnly", base.supportOnBuildPlateOnly),
            supportInterfaceTopLayers = o.optInt("supportInterfaceTopLayers", base.supportInterfaceTopLayers).coerceIn(0, 8),
            brimWidth = o.optDouble("brimWidth", base.brimWidth.toDouble()).toFloat().coerceIn(0f, 30f),
            brimType = o.optString("brimType", base.brimType).ifBlank { base.brimType },
            skirtLoops = o.optInt("skirtLoops", base.skirtLoops).coerceIn(0, 10),
            wipeTowerEnabled = o.optBoolean("wipeTowerEnabled", base.wipeTowerEnabled),
            wipeTowerWidth = o.optDouble("wipeTowerWidth", base.wipeTowerWidth.toDouble()).toFloat().coerceIn(25f, 80f),
            flushMultiplier = o.optDouble("flushMultiplier", base.flushMultiplier.toDouble()).toFloat().coerceIn(0.2f, 3.0f),
            labelObjects = o.optBoolean("labelObjects", base.labelObjects),
            primarySlotIndex = o.optInt("primarySlotIndex", base.primarySlotIndex).coerceAtLeast(0),
            useAceChangeToolMacro = o.optBoolean("useAceChangeToolMacro", base.useAceChangeToolMacro),
            startGcodeTemplate = o.optString("startGcodeTemplate", base.startGcodeTemplate),
            endGcodeTemplate = o.optString("endGcodeTemplate", base.endGcodeTemplate),
            changeFilamentGcode = o.optString("changeFilamentGcode", base.changeFilamentGcode),
            processProfileName = o.optString("processProfileName", base.processProfileName),
            machineProfileName = o.optString("machineProfileName", base.machineProfileName)
        )
    }
}

class OrcaPresetStore(private val file: File) {
    data class StoreSnapshot(
        val presets: List<OrcaSlicerPreset> = emptyList(),
        val lastByPrinter: Map<String, OrcaJobSettings> = emptyMap()
    )

    @Synchronized
    fun load(): StoreSnapshot {
        if (!file.exists() || !file.isFile) return StoreSnapshot()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val presetsArr = root.optJSONArray("presets") ?: JSONArray()
            val presets = (0 until presetsArr.length()).mapNotNull { i ->
                val p = presetsArr.optJSONObject(i) ?: return@mapNotNull null
                val id = p.optString("id").ifBlank { return@mapNotNull null }
                val name = p.optString("name").ifBlank { id }
                val settingsObj = p.optJSONObject("settings") ?: JSONObject()
                OrcaSlicerPreset(
                    id = id,
                    name = name,
                    printerKey = p.optString("printerKey", ""),
                    settings = OrcaPrinterSync.jobSettingsFromJson(settingsObj),
                    primarySlotIndex = p.optInt("primarySlotIndex", 0),
                    multiExtruderActive = p.optBoolean("multiExtruderActive", false),
                    updatedAtMs = p.optLong("updatedAtMs", 0L)
                )
            }
            val lastObj = root.optJSONObject("lastByPrinter") ?: JSONObject()
            val lastMap = LinkedHashMap<String, OrcaJobSettings>()
            val keys = lastObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val sObj = lastObj.optJSONObject(k) ?: continue
                lastMap[k] = OrcaPrinterSync.jobSettingsFromJson(sObj)
            }
            StoreSnapshot(presets = presets, lastByPrinter = lastMap)
        }.getOrDefault(StoreSnapshot())
    }

    @Synchronized
    fun save(snapshot: StoreSnapshot) {
        file.parentFile?.mkdirs()
        val root = JSONObject()
        val arr = JSONArray()
        snapshot.presets.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("printerKey", p.printerKey)
                put("settings", OrcaPrinterSync.jobSettingsToJson(p.settings))
                put("primarySlotIndex", p.primarySlotIndex)
                put("multiExtruderActive", p.multiExtruderActive)
                put("updatedAtMs", p.updatedAtMs)
            })
        }
        root.put("presets", arr)
        val lastObj = JSONObject()
        snapshot.lastByPrinter.forEach { (k, v) ->
            lastObj.put(k, OrcaPrinterSync.jobSettingsToJson(v))
        }
        root.put("lastByPrinter", lastObj)
        file.writeText(root.toString(2), Charsets.UTF_8)
    }

    @Synchronized
    fun upsertPreset(preset: OrcaSlicerPreset): StoreSnapshot {
        val cur = load()
        val updated = cur.presets.filterNot { it.id == preset.id } + preset
        val next = cur.copy(presets = updated.sortedByDescending { it.updatedAtMs })
        save(next)
        return next
    }

    @Synchronized
    fun deletePreset(id: String): StoreSnapshot {
        val cur = load()
        val next = cur.copy(presets = cur.presets.filterNot { it.id == id })
        save(next)
        return next
    }

    @Synchronized
    fun saveLastForPrinter(printerKey: String, settings: OrcaJobSettings): StoreSnapshot {
        val key = printerKey.ifBlank { "default" }
        val cur = load()
        val next = cur.copy(lastByPrinter = cur.lastByPrinter + (key to settings))
        save(next)
        return next
    }
}

/**
 * Packed STL mesh for lightweight desktop / preview rendering:
 * [positions] holds 9 floats per triangle (x0,y0,z0,x1,y1,z1,x2,y2,z2) shifted so X/Y center is (0,0) and minZ is 0.
 * [normals] holds 3 floats per triangle (nx,ny,nz).
 */
data class StlTriangleMesh(
    val triangleCount: Int,
    val totalTrianglesInFile: Int,
    val positions: FloatArray,
    val normals: FloatArray,
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
    val minZ: Float,
    val maxZ: Float
) {
    val sizeX: Float get() = maxX - minX
    val sizeY: Float get() = maxY - minY
    val sizeZ: Float get() = maxZ - minZ
}

object SimpleStlParser {

    fun parseAnyModelFile(file: File, maxPreviewTriangles: Int = 24_000): StlTriangleMesh? {
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            parseAnyModelBytes(file.name, file.readBytes(), maxPreviewTriangles)
        }.getOrNull()
    }

    fun parseAnyModelBytes(
        fileName: String,
        bytes: ByteArray,
        maxPreviewTriangles: Int = 24_000
    ): StlTriangleMesh? {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "obj" -> parseObjBytes(bytes, maxPreviewTriangles)
            "3mf" -> parse3mfBytes(bytes, maxPreviewTriangles)
            else -> parseBytes(bytes, maxPreviewTriangles)
        }
    }

    fun parseFile(file: File, maxPreviewTriangles: Int = 24_000): StlTriangleMesh? {
        if (!file.exists() || !file.isFile) return null
        return parseAnyModelFile(file, maxPreviewTriangles)
    }

    fun parseObjBytes(bytes: ByteArray, maxPreviewTriangles: Int = 24_000): StlTriangleMesh? {
        val text = bytes.toString(Charsets.UTF_8)
        val verts = ArrayList<Float>(1024)
        val tris = ArrayList<Float>(2048)
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            if (line.startsWith("v ") || line.startsWith("v\t")) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 4) {
                    val x = parts[1].toFloatOrNull()
                    val y = parts[2].toFloatOrNull()
                    val z = parts[3].toFloatOrNull()
                    if (x != null && y != null && z != null && x.isFinite() && y.isFinite() && z.isFinite()) {
                        verts.add(x); verts.add(y); verts.add(z)
                    }
                }
            } else if (line.startsWith("f ") || line.startsWith("f\t")) {
                val parts = line.split(Regex("\\s+"))
                val vertCount = verts.size / 3
                val faceIdx = ArrayList<Int>(parts.size - 1)
                for (i in 1 until parts.size) {
                    val token = parts[i].substringBefore("/")
                    val rawIdx = token.toIntOrNull() ?: continue
                    val idx = if (rawIdx > 0) rawIdx - 1 else vertCount + rawIdx
                    if (idx in 0 until vertCount) faceIdx.add(idx)
                }
                if (faceIdx.size >= 3) {
                    val i0 = faceIdx[0]
                    for (k in 1 until faceIdx.size - 1) {
                        val i1 = faceIdx[k]
                        val i2 = faceIdx[k + 1]
                        tris.add(verts[i0 * 3]); tris.add(verts[i0 * 3 + 1]); tris.add(verts[i0 * 3 + 2])
                        tris.add(verts[i1 * 3]); tris.add(verts[i1 * 3 + 1]); tris.add(verts[i1 * 3 + 2])
                        tris.add(verts[i2 * 3]); tris.add(verts[i2 * 3 + 1]); tris.add(verts[i2 * 3 + 2])
                    }
                }
            }
        }
        val totalTris = tris.size / 9
        if (totalTris <= 0) return null
        val step = max(1, (totalTris + maxPreviewTriangles - 1) / maxPreviewTriangles)
        val keptCount = (totalTris + step - 1) / step
        val packed = FloatArray(keptCount * 9)
        var outIdx = 0
        var t = 0
        while (t < totalTris && outIdx + 8 < packed.size) {
            val b = t * 9
            for (k in 0 until 9) packed[outIdx++] = tris[b + k]
            t += step
        }
        return buildCenteredMesh(if (outIdx < packed.size) packed.copyOf(outIdx) else packed, totalTris)
    }

    fun parse3mfBytes(bytes: ByteArray, maxPreviewTriangles: Int = 24_000): StlTriangleMesh? {
        val allTris = ArrayList<Float>(4096)
        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name.lowercase(Locale.US)
                if (!entry.isDirectory && name.endsWith(".model")) {
                    val xmlBytes = zis.readBytes()
                    runCatching {
                        val doc = dbf.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
                        val meshNodes = doc.getElementsByTagName("mesh")
                        for (mIdx in 0 until meshNodes.length) {
                            val meshEl = meshNodes.item(mIdx) as? Element ?: continue
                            val vNodes = meshEl.getElementsByTagName("vertex")
                            val verts = FloatArray(vNodes.length * 3)
                            for (vi in 0 until vNodes.length) {
                                val ve = vNodes.item(vi) as? Element ?: continue
                                verts[vi * 3] = ve.getAttribute("x").toFloatOrNull() ?: 0f
                                verts[vi * 3 + 1] = ve.getAttribute("y").toFloatOrNull() ?: 0f
                                verts[vi * 3 + 2] = ve.getAttribute("z").toFloatOrNull() ?: 0f
                            }
                            val tNodes = meshEl.getElementsByTagName("triangle")
                            for (ti in 0 until tNodes.length) {
                                val te = tNodes.item(ti) as? Element ?: continue
                                val i0 = te.getAttribute("v1").toIntOrNull() ?: continue
                                val i1 = te.getAttribute("v2").toIntOrNull() ?: continue
                                val i2 = te.getAttribute("v3").toIntOrNull() ?: continue
                                if (i0 in 0 until vNodes.length && i1 in 0 until vNodes.length && i2 in 0 until vNodes.length) {
                                    allTris.add(verts[i0 * 3]); allTris.add(verts[i0 * 3 + 1]); allTris.add(verts[i0 * 3 + 2])
                                    allTris.add(verts[i1 * 3]); allTris.add(verts[i1 * 3 + 1]); allTris.add(verts[i1 * 3 + 2])
                                    allTris.add(verts[i2 * 3]); allTris.add(verts[i2 * 3 + 1]); allTris.add(verts[i2 * 3 + 2])
                                }
                            }
                        }
                    }
                }
                zis.closeEntry()
            }
        }
        val totalTris = allTris.size / 9
        if (totalTris <= 0) return null
        val step = max(1, (totalTris + maxPreviewTriangles - 1) / maxPreviewTriangles)
        val keptCount = (totalTris + step - 1) / step
        val packed = FloatArray(keptCount * 9)
        var outIdx = 0
        var t = 0
        while (t < totalTris && outIdx + 8 < packed.size) {
            val b = t * 9
            for (k in 0 until 9) packed[outIdx++] = allTris[b + k]
            t += step
        }
        return buildCenteredMesh(if (outIdx < packed.size) packed.copyOf(outIdx) else packed, totalTris)
    }

    fun writeArrangedPlateStl(
        mesh: StlTriangleMesh,
        outFile: File,
        bedMinX: Float,
        bedMinY: Float,
        bedWidth: Float,
        bedDepth: Float,
        scale: Float = 1f,
        rotationZDeg: Float = 0f,
        mirrorX: Boolean = false,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        copies: Int = 1,
        centerOnBed: Boolean = true
    ): File {
        outFile.parentFile?.mkdirs()
        val safeCopies = copies.coerceIn(1, 25)
        val rad = (rotationZDeg * PI / 180.0).toFloat()
        val cr = cos(rad)
        val sr = sin(rad)
        val triCount = mesh.triangleCount

        val transformed = FloatArray(triCount * 9)
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        for (t in 0 until triCount) {
            val b = t * 9
            for (v in 0 until 3) {
                val vi = if (mirrorX && v == 1) 2 else if (mirrorX && v == 2) 1 else v
                val src = b + vi * 3
                val rawX = mesh.positions[src] * scale * (if (mirrorX) -1f else 1f)
                val rawY = mesh.positions[src + 1] * scale
                val rawZ = mesh.positions[src + 2] * scale
                val rx = rawX * cr - rawY * sr
                val ry = rawX * sr + rawY * cr
                val dst = b + v * 3
                transformed[dst] = rx
                transformed[dst + 1] = ry
                transformed[dst + 2] = rawZ
                if (rx < minX) minX = rx
                if (rx > maxX) maxX = rx
                if (ry < minY) minY = ry
                if (ry > maxY) maxY = ry
            }
        }

        val itemW = (maxX - minX).coerceAtLeast(2f)
        val itemD = (maxY - minY).coerceAtLeast(2f)
        val spacing = 8f
        val cols = ceil(sqrt(safeCopies.toDouble())).toInt().coerceAtLeast(1)
        val rows = ((safeCopies + cols - 1) / cols).coerceAtLeast(1)
        val gridW = cols * itemW + (cols - 1) * spacing
        val gridD = rows * itemD + (rows - 1) * spacing
        val baseCenterX = (if (centerOnBed) bedMinX + bedWidth * 0.5f else bedMinX + bedWidth * 0.5f) + offsetX
        val baseCenterY = (if (centerOnBed) bedMinY + bedDepth * 0.5f else bedMinY + bedDepth * 0.5f) + offsetY

        val totalPlateTris = triCount * safeCopies
        val bb = ByteBuffer.allocate(84 + totalPlateTris * 50).order(ByteOrder.LITTLE_ENDIAN)
        val header = "KlipperControl Arranged Plate".toByteArray(Charsets.US_ASCII)
        header.copyInto(bb.array(), 0, 0, min(80, header.size))
        bb.position(80)
        bb.putInt(totalPlateTris)

        for (c in 0 until safeCopies) {
            val col = c % cols
            val row = c / cols
            val cx = baseCenterX - gridW * 0.5f + col * (itemW + spacing) + itemW * 0.5f
            val cy = baseCenterY - gridD * 0.5f + row * (itemD + spacing) + itemD * 0.5f
            for (t in 0 until triCount) {
                val b = t * 9
                bb.putFloat(0f); bb.putFloat(0f); bb.putFloat(0f)
                for (v in 0 until 3) {
                    val idx = b + v * 3
                    bb.putFloat(transformed[idx] + cx)
                    bb.putFloat(transformed[idx + 1] + cy)
                    bb.putFloat(transformed[idx + 2])
                }
                bb.putShort(0)
            }
        }
        outFile.writeBytes(bb.array())
        return outFile
    }

    fun parseBytes(bytes: ByteArray, maxPreviewTriangles: Int = 24_000): StlTriangleMesh? {
        if (bytes.size < 84) return null

        // Check binary STL: 80-byte header + uint32 count, expected size = 84 + count * 50
        val countBuf = ByteBuffer.wrap(bytes, 80, 4).order(ByteOrder.LITTLE_ENDIAN)
        val rawTriCount = countBuf.int.toLong() and 0xFFFFFFFFL
        val expectedBinarySize = 84L + rawTriCount * 50L
        val isLikelyBinary = rawTriCount > 0L && expectedBinarySize == bytes.size.toLong()

        val rawTris: FloatArray
        val totalTris: Int
        if (isLikelyBinary) {
            totalTris = rawTriCount.toInt()
            val step = max(1, (totalTris + maxPreviewTriangles - 1) / maxPreviewTriangles)
            val keptCount = (totalTris + step - 1) / step
            rawTris = FloatArray(keptCount * 9)
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var outIdx = 0
            var t = 0
            while (t < totalTris && outIdx + 8 < rawTris.size) {
                val base = 84 + t * 50 + 12 // skip 12-byte normal, read 3x vec3
                for (v in 0 until 9) {
                    rawTris[outIdx++] = bb.getFloat(base + v * 4)
                }
                t += step
            }
            if (outIdx < rawTris.size) {
                return buildCenteredMesh(rawTris.copyOf(outIdx), totalTris)
            }
            return buildCenteredMesh(rawTris, totalTris)
        }

        // Fallback ASCII STL
        val text = bytes.toString(Charsets.UTF_8)
        val coords = ArrayList<Float>(1024)
        val vertexRegex = Regex("""^\s*vertex\s+([^\s]+)\s+([^\s]+)\s+([^\s]+)""", RegexOption.IGNORE_CASE)
        text.lineSequence().forEach { line ->
            val m = vertexRegex.find(line)
            if (m != null) {
                val x = m.groupValues[1].toFloatOrNull()
                val y = m.groupValues[2].toFloatOrNull()
                val z = m.groupValues[3].toFloatOrNull()
                if (x != null && y != null && z != null && x.isFinite() && y.isFinite() && z.isFinite()) {
                    coords.add(x)
                    coords.add(y)
                    coords.add(z)
                }
            }
        }
        val parsedTris = coords.size / 9
        if (parsedTris <= 0) return null
        totalTris = parsedTris
        val step = max(1, (parsedTris + maxPreviewTriangles - 1) / maxPreviewTriangles)
        val keptCount = (parsedTris + step - 1) / step
        val packed = FloatArray(keptCount * 9)
        var outIdx = 0
        var t = 0
        while (t < parsedTris && outIdx + 8 < packed.size) {
            val base = t * 9
            for (k in 0 until 9) packed[outIdx++] = coords[base + k]
            t += step
        }
        return buildCenteredMesh(if (outIdx < packed.size) packed.copyOf(outIdx) else packed, totalTris)
    }

    private fun buildCenteredMesh(rawPositions: FloatArray, totalTrianglesInFile: Int): StlTriangleMesh? {
        val triCount = rawPositions.size / 9
        if (triCount <= 0) return null

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        var i = 0
        while (i + 2 < rawPositions.size) {
            val x = rawPositions[i]
            val y = rawPositions[i + 1]
            val z = rawPositions[i + 2]
            if (x.isFinite() && y.isFinite() && z.isFinite()) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                if (z < minZ) minZ = z
                if (z > maxZ) maxZ = z
            }
            i += 3
        }
        if (!minX.isFinite()) return null

        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val z0 = minZ

        val centered = FloatArray(triCount * 9)
        val normals = FloatArray(triCount * 3)
        for (t in 0 until triCount) {
            val b = t * 9
            val x0 = rawPositions[b] - cx
            val y0 = rawPositions[b + 1] - cy
            val zA = rawPositions[b + 2] - z0
            val x1 = rawPositions[b + 3] - cx
            val y1 = rawPositions[b + 4] - cy
            val zB = rawPositions[b + 5] - z0
            val x2 = rawPositions[b + 6] - cx
            val y2 = rawPositions[b + 7] - cy
            val zC = rawPositions[b + 8] - z0

            centered[b] = x0; centered[b + 1] = y0; centered[b + 2] = zA
            centered[b + 3] = x1; centered[b + 4] = y1; centered[b + 5] = zB
            centered[b + 6] = x2; centered[b + 7] = y2; centered[b + 8] = zC

            val ux = x1 - x0
            val uy = y1 - y0
            val uz = zB - zA
            val vx = x2 - x0
            val vy = y2 - y0
            val vz = zC - zA
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            if (len > 1e-6f) {
                nx /= len; ny /= len; nz /= len
            } else {
                nx = 0f; ny = 0f; nz = 1f
            }
            normals[t * 3] = nx
            normals[t * 3 + 1] = ny
            normals[t * 3 + 2] = nz
        }

        val halfX = (maxX - minX) * 0.5f
        val halfY = (maxY - minY) * 0.5f
        val sizeZ = maxZ - minZ
        return StlTriangleMesh(
            triangleCount = triCount,
            totalTrianglesInFile = totalTrianglesInFile,
            positions = centered,
            normals = normals,
            minX = -halfX,
            maxX = halfX,
            minY = -halfY,
            maxY = halfY,
            minZ = 0f,
            maxZ = sizeZ
        )
    }

    fun writeCalibrationCubeStl(dir: File, sizeMm: Float = 20f): File {
        dir.mkdirs()
        val outFile = File(dir, "calibration_cube_${sizeMm.toInt()}mm.stl")
        val h = sizeMm / 2f
        val zMax = sizeMm
        val tris = arrayOf(
            floatArrayOf(-h, -h, 0f, h, h, 0f, h, -h, 0f),
            floatArrayOf(-h, -h, 0f, -h, h, 0f, h, h, 0f),
            floatArrayOf(-h, -h, zMax, h, -h, zMax, h, h, zMax),
            floatArrayOf(-h, -h, zMax, h, h, zMax, -h, h, zMax),
            floatArrayOf(-h, -h, 0f, h, -h, 0f, h, -h, zMax),
            floatArrayOf(-h, -h, 0f, h, -h, zMax, -h, -h, zMax),
            floatArrayOf(-h, h, 0f, h, h, zMax, h, h, 0f),
            floatArrayOf(-h, h, 0f, -h, h, zMax, h, h, zMax),
            floatArrayOf(-h, -h, 0f, -h, -h, zMax, -h, h, zMax),
            floatArrayOf(-h, -h, 0f, -h, h, zMax, -h, h, 0f),
            floatArrayOf(h, -h, 0f, h, h, zMax, h, -h, zMax),
            floatArrayOf(h, -h, 0f, h, h, 0f, h, h, zMax)
        )
        val bb = ByteBuffer.allocate(84 + tris.size * 50).order(ByteOrder.LITTLE_ENDIAN)
        val header = "KlipperControl Calibration Cube".toByteArray(Charsets.US_ASCII)
        header.copyInto(bb.array(), 0, 0, min(80, header.size))
        bb.position(80)
        bb.putInt(tris.size)
        for (tri in tris) {
            bb.putFloat(0f); bb.putFloat(0f); bb.putFloat(0f)
            for (v in tri) bb.putFloat(v)
            bb.putShort(0)
        }
        outFile.writeBytes(bb.array())
        return outFile
    }
}
