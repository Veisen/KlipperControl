package cz.klipper.klippercontrol.slicer

import com.u1.slicer.data.SliceConfig
import cz.klipper.klippercontrol.slicer.profiles.OrcaFilamentSlot
import cz.klipper.klippercontrol.slicer.profiles.OrcaHardwareSnapshot
import cz.klipper.klippercontrol.slicer.profiles.OrcaJobSettings
import cz.klipper.klippercontrol.slicer.profiles.OrcaSyncedAceSlot
import cz.klipper.klippercontrol.slicer.profiles.OrcaSyncedAceUnit
import cz.klipper.klippercontrol.slicer.profiles.OrcaSyncedToolhead
import cz.klipper.klippercontrol.slicer.profiles.ResolvedOrcaProfile
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

enum class SlicerFeedMode {
    SINGLE_EXTRUDER,
    MULTI_TOOLHEAD,
    MULTI_ACE,
    HYBRID_MULTI_ACE_AND_TOOLHEADS
}

data class SyncedToolhead(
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

data class SyncedAceSlot(
    val unitIndex: Int,
    val slotIndex: Int,
    val status: String,
    val material: String,
    val subType: String,
    val colorHex: Long?,
    val brand: String,
    val temp: Int?
)

data class SyncedAceUnit(
    val index: Int,
    val label: String,
    val connected: Boolean,
    val slots: List<SyncedAceSlot>
)

data class SlicerHardwareSnapshot(
    val printerName: String = "Klipper",
    val bedMinX: Float = 0f,
    val bedMinY: Float = 0f,
    val bedMaxX: Float = 270f,
    val bedMaxY: Float = 270f,
    val maxPrintHeight: Float = 270f,
    val nozzleDiameter: Float = 0.4f,
    val toolheads: List<SyncedToolhead> = emptyList(),
    val aceUnits: List<SyncedAceUnit> = emptyList(),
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

    val feedMode: SlicerFeedMode
        get() {
            val totalAceSlots = aceUnits.sumOf { it.slots.size }
            val multiAceActive = hasMultiAce || totalAceSlots > 1
            val multiHead = toolheads.size > 1
            return when {
                multiAceActive && multiHead -> SlicerFeedMode.HYBRID_MULTI_ACE_AND_TOOLHEADS
                multiAceActive -> SlicerFeedMode.MULTI_ACE
                multiHead -> SlicerFeedMode.MULTI_TOOLHEAD
                else -> SlicerFeedMode.SINGLE_EXTRUDER
            }
        }
}

data class SlicerFilamentSlot(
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

data class SlicerJobSettings(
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

object SlicerPrinterSync {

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

    fun resolveSlots(snapshot: SlicerHardwareSnapshot): List<SlicerFilamentSlot> {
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
                SlicerFilamentSlot(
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
                SlicerFilamentSlot(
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

        // Single extruder (or hybrid fallback)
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
            SlicerFilamentSlot(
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

    fun buildSliceConfig(
        snapshot: SlicerHardwareSnapshot,
        slots: List<SlicerFilamentSlot>,
        settings: SlicerJobSettings,
        multiExtruderActive: Boolean
    ): SliceConfig {
        val effectiveSlots = if (slots.isEmpty()) resolveSlots(snapshot) else slots
        val primary = effectiveSlots.getOrNull(settings.primarySlotIndex) ?: effectiveSlots.first()
        val extruderCount = if (multiExtruderActive) effectiveSlots.size.coerceAtLeast(1) else 1
        val bedW = snapshot.bedWidth
        val bedD = snapshot.bedDepth
        val bedXMin = snapshot.bedMinX
        val bedYMin = snapshot.bedMinY

        val activeList = if (extruderCount == 1) listOf(primary) else effectiveSlots.take(extruderCount)
        val maxBedTemp = activeList.maxOfOrNull { it.bedTemp } ?: primary.bedTemp
        val nozzleTemps = activeList.map { it.nozzleTemp }.toIntArray()
        val bedTemps = IntArray(extruderCount) { maxBedTemp }
        val filamentTypes = activeList.map { it.material }.toTypedArray()
        val flowRatios = activeList.map { it.flowRatio }.toFloatArray()
        val maxVolSpeeds = activeList.map { it.maxVolumetricSpeed }.toFloatArray()
        val paValues = activeList.map { it.pressureAdvance }.toFloatArray()
        val paEnable = activeList.map { if (it.pressureAdvance > 0f) 1 else 0 }.toIntArray()

        val towerWidth = settings.wipeTowerWidth.coerceIn(25f, min(80f, bedW * 0.35f))
        val towerX = (bedXMin + bedW - towerWidth - 15f).coerceAtLeast(bedXMin + 10f)
        val towerY = (bedYMin + bedD - 45f).coerceAtLeast(bedYMin + 15f)

        val defaultStart = if (snapshot.hasPrintStartMacro) {
            buildString {
                append("; KlipperControl Orca Slice\n")
                append("M140 S${maxBedTemp}\n")
                append("M104 S${primary.nozzleTemp}\n")
                append("PRINT_START BED=${maxBedTemp} EXTRUDER=${primary.nozzleTemp}\n")
            }
        } else {
            buildString {
                append("; KlipperControl Orca Slice\n")
                append("G90\n")
                append("G28\n")
                append("M190 S${maxBedTemp}\n")
                append("M109 S${primary.nozzleTemp}\n")
            }
        }

        val defaultEnd = if (snapshot.hasPrintEndMacro) {
            "PRINT_END\n"
        } else {
            "M104 S0\nM140 S0\nG91\nG1 Z10 F600\nG90\nM84\n"
        }

        val defaultChangeGcode = if (snapshot.feedMode == SlicerFeedMode.MULTI_ACE &&
            (settings.useAceChangeToolMacro || snapshot.hasChangeToolMacro)
        ) {
            "ACE_CHANGE_TOOL TOOL=[next_extruder]\n"
        } else {
            "T[next_extruder]\n"
        }
        val changeGcode = settings.changeFilamentGcode.ifBlank { defaultChangeGcode }

        return SliceConfig(
            layerHeight = settings.layerHeight.coerceIn(0.06f, 0.4f),
            firstLayerHeight = settings.firstLayerHeight.coerceIn(0.1f, 0.45f),
            perimeters = settings.perimeters.coerceIn(1, 12),
            topSolidLayers = settings.topSolidLayers.coerceIn(0, 20),
            bottomSolidLayers = settings.bottomSolidLayers.coerceIn(0, 20),
            fillDensity = settings.fillDensity.coerceIn(0f, 1f),
            fillPattern = settings.fillPattern,
            printSpeed = settings.printSpeed.coerceIn(20f, 500f),
            travelSpeed = settings.travelSpeed.coerceIn(50f, 800f),
            firstLayerSpeed = settings.firstLayerSpeed.coerceIn(10f, 150f),
            nozzleTemp = primary.nozzleTemp,
            bedTemp = maxBedTemp,
            retractLength = settings.retractLength.coerceIn(0f, 10f),
            retractSpeed = settings.retractSpeed.coerceIn(10f, 120f),
            supportEnabled = settings.supportEnabled,
            supportType = settings.supportType,
            supportAngle = settings.supportAngle.coerceIn(10f, 80f),
            skirtLoops = settings.skirtLoops.coerceIn(0, 10),
            brimWidth = settings.brimWidth.coerceIn(0f, 30f),
            bedSizeX = bedW,
            bedSizeY = bedD,
            maxPrintHeight = max(50f, snapshot.maxPrintHeight),
            nozzleDiameter = snapshot.nozzleDiameter.coerceIn(0.15f, 1.2f),
            filamentType = primary.material,
            filamentTypes = filamentTypes,
            extruderCount = extruderCount,
            extruderTemps = nozzleTemps,
            wipeTowerEnabled = extruderCount > 1 && settings.wipeTowerEnabled,
            wipeTowerX = towerX,
            wipeTowerY = towerY,
            wipeTowerWidth = towerWidth,
            machineStartGcode = settings.startGcodeTemplate.ifBlank { defaultStart },
            machineEndGcode = settings.endGcodeTemplate.ifBlank { defaultEnd },
            machineChangeFilamentGcode = changeGcode,
            filamentFlowRatios = flowRatios,
            filamentMaxVolumetricSpeeds = maxVolSpeeds,
            filamentFanMinSpeeds = activeList.map { it.fanMinSpeed.coerceIn(0, 100) }.toIntArray(),
            filamentFanMaxSpeeds = activeList.map { it.fanMaxSpeed.coerceIn(0, 100) }.toIntArray(),
            filamentOverhangFanSpeeds = activeList.map { it.overhangFanSpeed.coerceIn(0, 100) }.toIntArray(),
            filamentAdditionalCoolingFanSpeeds = activeList.map { it.additionalCoolingFanSpeed.coerceIn(0, 100) }.toIntArray(),
            filamentSlowDownLayerTimes = activeList.map { it.slowDownLayerTime.coerceIn(0f, 60f) }.toFloatArray(),
            filamentSlowDownMinSpeeds = activeList.map { it.slowDownMinSpeed.coerceIn(1f, 200f) }.toFloatArray(),
            filamentCloseFanFirstLayers = activeList.map { it.closeFanFirstLayers.coerceIn(0, 20) }.toIntArray(),
            filamentFullFanSpeedLayers = activeList.map { it.fullFanSpeedLayers.coerceIn(0, 20) }.toIntArray(),
            filamentEnablePressureAdvance = paEnable,
            filamentPressureAdvances = paValues,
            filamentNozzleTempInitialLayers = nozzleTemps,
            filamentBedTempInitialLayers = bedTemps,
            filamentCosts = activeList.map { it.cost.coerceAtLeast(0f) }.toFloatArray()
        )
    }

    fun applyProcessProfile(
        current: SlicerJobSettings,
        resolved: ResolvedOrcaProfile
    ): SlicerJobSettings {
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
        slot: SlicerFilamentSlot,
        resolved: ResolvedOrcaProfile
    ): SlicerFilamentSlot {
        val summary = resolved.toFilamentSummary()
        val resolvedPa = if (summary.enablePressureAdvance == true && summary.pressureAdvance != null) {
            summary.pressureAdvance!!.coerceIn(0f, 1.5f)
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
        snapshot: SlicerHardwareSnapshot,
        settings: SlicerJobSettings,
        resolved: ResolvedOrcaProfile,
        applyBedDimensions: Boolean = true,
        applyGcodeTemplates: Boolean = false
    ): Pair<SlicerHardwareSnapshot, SlicerJobSettings> {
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

    /**
     * Adjusts G-code generated by the Android native engine for Klipper & Multi-ACE quirks:
     * - For single-nozzle Multi-ACE, prevents `sapil_print.cpp` standby-temp (-100 C) drops
     *   from cooling the single shared hotend between ACE slot swaps.
     * - Optionally rewrites bare `T<n>` toolchanges to `ACE_CHANGE_TOOL TOOL=<n>`.
     * - Adds KlipperControl slicer header comment.
     */
    fun postProcessKlipperGcode(
        rawGcode: String,
        feedMode: SlicerFeedMode,
        slots: List<SlicerFilamentSlot>,
        useAceChangeToolMacro: Boolean
    ): String {
        if (rawGcode.isBlank()) return rawGcode
        val lines = rawGcode.lines()
        val out = ArrayList<String>(lines.size + 16)
        out.add("; sliced_by: KlipperControl (OrcaSlicer ARM64)")
        out.add("; feed_mode: ${feedMode.name}")
        if (slots.isNotEmpty()) {
            out.add("; synced_slots: ${slots.joinToString(",") { "${it.slotIndex}:${it.material}:${it.colorCssHex}" }}")
        }

        val toolRegex = Regex("""^T(\d+)(\s*;.*)?$""")
        val m104Regex = Regex("""^M104\s+S(\d+(?:\.\d+)?)(?:\s+T(\d+))?(.*)$""")
        val minPrintTemp = (slots.minOfOrNull { it.nozzleTemp } ?: 200) - 25

        for (line in lines) {
            val trimmed = line.trim()
            if (feedMode == SlicerFeedMode.MULTI_ACE) {
                val m104 = m104Regex.matchEntire(trimmed)
                if (m104 != null) {
                    val temp = m104.groupValues[1].toFloatOrNull() ?: 0f
                    // Strip standby cool-down M104 commands (e.g. 115 C) on single-nozzle Multi-ACE
                    // while keeping M104 S0 at end-of-print and real print temperatures.
                    if (temp in 1f..minPrintTemp.toFloat()) {
                        out.add("; stripped single-nozzle standby cool-down: $trimmed")
                        continue
                    }
                    // Strip T<n> suffix from M104 on single-extruder Multi-ACE so Klipper doesn't complain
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

    fun toOrcaJobSettings(s: SlicerJobSettings): OrcaJobSettings = OrcaJobSettings(
        layerHeight = s.layerHeight,
        firstLayerHeight = s.firstLayerHeight,
        lineWidth = s.lineWidth,
        outerWallLineWidth = s.outerWallLineWidth,
        wallGenerator = s.wallGenerator,
        seamPosition = s.seamPosition,
        ironingType = s.ironingType,
        elephantFootComp = s.elephantFootComp,
        perimeters = s.perimeters,
        topSolidLayers = s.topSolidLayers,
        bottomSolidLayers = s.bottomSolidLayers,
        wallSequence = s.wallSequence,
        fillDensity = s.fillDensity,
        fillPattern = s.fillPattern,
        printSpeed = s.printSpeed,
        outerWallSpeedRatio = s.outerWallSpeedRatio,
        travelSpeed = s.travelSpeed,
        firstLayerSpeed = s.firstLayerSpeed,
        retractLength = s.retractLength,
        retractSpeed = s.retractSpeed,
        zHop = s.zHop,
        supportEnabled = s.supportEnabled,
        supportType = s.supportType,
        supportAngle = s.supportAngle,
        supportOnBuildPlateOnly = s.supportOnBuildPlateOnly,
        supportInterfaceTopLayers = s.supportInterfaceTopLayers,
        brimWidth = s.brimWidth,
        brimType = s.brimType,
        skirtLoops = s.skirtLoops,
        wipeTowerEnabled = s.wipeTowerEnabled,
        wipeTowerWidth = s.wipeTowerWidth,
        flushMultiplier = s.flushMultiplier,
        labelObjects = s.labelObjects,
        primarySlotIndex = s.primarySlotIndex,
        useAceChangeToolMacro = s.useAceChangeToolMacro,
        startGcodeTemplate = s.startGcodeTemplate,
        endGcodeTemplate = s.endGcodeTemplate,
        changeFilamentGcode = s.changeFilamentGcode,
        processProfileName = s.processProfileName,
        machineProfileName = s.machineProfileName
    )

    fun fromOrcaJobSettings(o: OrcaJobSettings): SlicerJobSettings = SlicerJobSettings(
        layerHeight = o.layerHeight,
        firstLayerHeight = o.firstLayerHeight,
        lineWidth = o.lineWidth,
        outerWallLineWidth = o.outerWallLineWidth,
        wallGenerator = o.wallGenerator,
        seamPosition = o.seamPosition,
        ironingType = o.ironingType,
        elephantFootComp = o.elephantFootComp,
        perimeters = o.perimeters,
        topSolidLayers = o.topSolidLayers,
        bottomSolidLayers = o.bottomSolidLayers,
        wallSequence = o.wallSequence,
        fillDensity = o.fillDensity,
        fillPattern = o.fillPattern,
        printSpeed = o.printSpeed,
        outerWallSpeedRatio = o.outerWallSpeedRatio,
        travelSpeed = o.travelSpeed,
        firstLayerSpeed = o.firstLayerSpeed,
        retractLength = o.retractLength,
        retractSpeed = o.retractSpeed,
        zHop = o.zHop,
        supportEnabled = o.supportEnabled,
        supportType = o.supportType,
        supportAngle = o.supportAngle,
        supportOnBuildPlateOnly = o.supportOnBuildPlateOnly,
        supportInterfaceTopLayers = o.supportInterfaceTopLayers,
        brimWidth = o.brimWidth,
        brimType = o.brimType,
        skirtLoops = o.skirtLoops,
        wipeTowerEnabled = o.wipeTowerEnabled,
        wipeTowerWidth = o.wipeTowerWidth,
        flushMultiplier = o.flushMultiplier,
        labelObjects = o.labelObjects,
        primarySlotIndex = o.primarySlotIndex,
        useAceChangeToolMacro = o.useAceChangeToolMacro,
        startGcodeTemplate = o.startGcodeTemplate,
        endGcodeTemplate = o.endGcodeTemplate,
        changeFilamentGcode = o.changeFilamentGcode,
        processProfileName = o.processProfileName,
        machineProfileName = o.machineProfileName
    )

    fun toOrcaHardwareSnapshot(s: SlicerHardwareSnapshot): OrcaHardwareSnapshot = OrcaHardwareSnapshot(
        printerName = s.printerName,
        bedMinX = s.bedMinX,
        bedMinY = s.bedMinY,
        bedMaxX = s.bedMaxX,
        bedMaxY = s.bedMaxY,
        maxPrintHeight = s.maxPrintHeight,
        nozzleDiameter = s.nozzleDiameter,
        toolheads = s.toolheads.map { th ->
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
        },
        aceUnits = s.aceUnits.map { u ->
            OrcaSyncedAceUnit(
                index = u.index,
                label = u.label,
                connected = u.connected,
                slots = u.slots.map { slot ->
                    OrcaSyncedAceSlot(
                        unitIndex = slot.unitIndex,
                        slotIndex = slot.slotIndex,
                        status = slot.status,
                        material = slot.material,
                        subType = slot.subType,
                        colorHex = slot.colorHex,
                        brand = slot.brand,
                        temp = slot.temp
                    )
                }
            )
        },
        hasMultiAce = s.hasMultiAce,
        currentAceSlot = s.currentAceSlot,
        hasChangeToolMacro = s.hasChangeToolMacro,
        hasParkMacro = s.hasParkMacro,
        hasFeedMacro = s.hasFeedMacro,
        hasPrintStartMacro = s.hasPrintStartMacro,
        hasPrintEndMacro = s.hasPrintEndMacro
    )

    fun toOrcaSlots(slots: List<SlicerFilamentSlot>): List<OrcaFilamentSlot> = slots.map { slot ->
        OrcaFilamentSlot(
            slotIndex = slot.slotIndex,
            sourceLabel = slot.sourceLabel,
            toolCommand = slot.toolCommand,
            material = slot.material,
            subType = slot.subType,
            colorHex = slot.colorHex,
            nozzleTemp = slot.nozzleTemp,
            bedTemp = slot.bedTemp,
            flowRatio = slot.flowRatio,
            pressureAdvance = slot.pressureAdvance,
            maxVolumetricSpeed = slot.maxVolumetricSpeed,
            loaded = slot.loaded,
            enabled = slot.enabled,
            fanMinSpeed = slot.fanMinSpeed,
            fanMaxSpeed = slot.fanMaxSpeed,
            overhangFanSpeed = slot.overhangFanSpeed,
            additionalCoolingFanSpeed = slot.additionalCoolingFanSpeed,
            slowDownLayerTime = slot.slowDownLayerTime,
            slowDownMinSpeed = slot.slowDownMinSpeed,
            closeFanFirstLayers = slot.closeFanFirstLayers,
            fullFanSpeedLayers = slot.fullFanSpeedLayers,
            cost = slot.cost,
            profileName = slot.profileName
        )
    }
}
