package cz.klipper.klippercontrol.slicer.profiles

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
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
    val perimeters: Int = 2,
    val topSolidLayers: Int = 4,
    val bottomSolidLayers: Int = 4,
    val fillDensity: Float = 0.15f,
    val fillPattern: String = "gyroid",
    val printSpeed: Float = 180f,
    val travelSpeed: Float = 350f,
    val firstLayerSpeed: Float = 50f,
    val retractLength: Float = 0.8f,
    val retractSpeed: Float = 45f,
    val supportEnabled: Boolean = false,
    val supportType: String = "normal",
    val supportAngle: Float = 45f,
    val brimWidth: Float = 0f,
    val skirtLoops: Int = 1,
    val wipeTowerEnabled: Boolean = true,
    val wipeTowerWidth: Float = 50f,
    val primarySlotIndex: Int = 0,
    val useAceChangeToolMacro: Boolean = false,
    val startGcodeTemplate: String = "",
    val endGcodeTemplate: String = "",
    val processProfileName: String = "",
    val machineProfileName: String = ""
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

    fun parseFile(file: File, maxPreviewTriangles: Int = 24_000): StlTriangleMesh? {
        if (!file.exists() || !file.isFile || !file.extension.equals("stl", ignoreCase = true)) {
            return null
        }
        return runCatching { parseBytes(file.readBytes(), maxPreviewTriangles) }.getOrNull()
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
