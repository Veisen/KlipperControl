package cz.klipper.klippercontrol.slicer.profiles

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.max

data class OrcaCustomMachine(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "My Klipper Printer",
    val vendor: String = "Custom",
    val bedMinX: Float = 0f,
    val bedMinY: Float = 0f,
    val bedWidth: Float = 250f,
    val bedDepth: Float = 250f,
    val maxPrintHeight: Float = 250f,
    val originCenter: Boolean = false,
    val nozzleDiameter: Float = 0.4f,
    val extruderCount: Int = 1,
    val multiAce: Boolean = false,
    val gcodeFlavor: String = "klipper",
    val retractLength: Float = 0.8f,
    val retractSpeed: Float = 45f,
    val zHop: Float = 0.4f,
    val startGcode: String = "M140 S[bed_temperature_initial_layer_single]\nM104 S[nozzle_temperature_initial_layer]\nPRINT_START BED=[bed_temperature_initial_layer_single] EXTRUDER=[nozzle_temperature_initial_layer]",
    val endGcode: String = "PRINT_END",
    val changeFilamentGcode: String = "T[next_extruder]",
    val layerChangeGcode: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun effectiveBedMinX(): Float = if (originCenter) -(bedWidth / 2f) else bedMinX
    fun effectiveBedMinY(): Float = if (originCenter) -(bedDepth / 2f) else bedMinY

    fun applyTo(
        snapshot: OrcaHardwareSnapshot,
        settings: OrcaJobSettings
    ): Pair<OrcaHardwareSnapshot, OrcaJobSettings> {
        val minX = effectiveBedMinX()
        val minY = effectiveBedMinY()
        val w = max(50f, bedWidth)
        val d = max(50f, bedDepth)
        val updatedSnapshot = snapshot.copy(
            printerName = name.ifBlank { snapshot.printerName },
            bedMinX = minX,
            bedMinY = minY,
            bedMaxX = minX + w,
            bedMaxY = minY + d,
            maxPrintHeight = max(50f, maxPrintHeight),
            nozzleDiameter = nozzleDiameter.coerceIn(0.15f, 1.2f),
            hasMultiAce = multiAce || snapshot.hasMultiAce
        )
        val updatedSettings = settings.copy(
            retractLength = retractLength.coerceIn(0f, 10f),
            retractSpeed = retractSpeed.coerceIn(10f, 120f),
            zHop = zHop.coerceIn(0f, 3f),
            startGcodeTemplate = startGcode,
            endGcodeTemplate = endGcode,
            changeFilamentGcode = changeFilamentGcode,
            machineProfileName = name.ifBlank { settings.machineProfileName }
        )
        return updatedSnapshot to updatedSettings
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("vendor", vendor)
        put("bedMinX", bedMinX.toDouble())
        put("bedMinY", bedMinY.toDouble())
        put("bedWidth", bedWidth.toDouble())
        put("bedDepth", bedDepth.toDouble())
        put("maxPrintHeight", maxPrintHeight.toDouble())
        put("originCenter", originCenter)
        put("nozzleDiameter", nozzleDiameter.toDouble())
        put("extruderCount", extruderCount)
        put("multiAce", multiAce)
        put("gcodeFlavor", gcodeFlavor)
        put("retractLength", retractLength.toDouble())
        put("retractSpeed", retractSpeed.toDouble())
        put("zHop", zHop.toDouble())
        put("startGcode", startGcode)
        put("endGcode", endGcode)
        put("changeFilamentGcode", changeFilamentGcode)
        put("layerChangeGcode", layerChangeGcode)
        put("updatedAtMs", updatedAtMs)
    }

    companion object {
        fun fromJson(o: JSONObject): OrcaCustomMachine {
            val w = o.optDouble("bedWidth", 250.0).toFloat().coerceIn(50f, 2000f)
            val d = o.optDouble("bedDepth", 250.0).toFloat().coerceIn(50f, 2000f)
            val originCenter = o.optBoolean("originCenter", false)
            return OrcaCustomMachine(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                name = o.optString("name", "Custom Printer").ifBlank { "Custom Printer" },
                vendor = o.optString("vendor", "Custom").ifBlank { "Custom" },
                bedMinX = o.optDouble("bedMinX", if (originCenter) -(w / 2.0) else 0.0).toFloat(),
                bedMinY = o.optDouble("bedMinY", if (originCenter) -(d / 2.0) else 0.0).toFloat(),
                bedWidth = w,
                bedDepth = d,
                maxPrintHeight = o.optDouble("maxPrintHeight", 250.0).toFloat().coerceIn(50f, 2000f),
                originCenter = originCenter,
                nozzleDiameter = o.optDouble("nozzleDiameter", 0.4).toFloat().coerceIn(0.15f, 1.2f),
                extruderCount = o.optInt("extruderCount", 1).coerceIn(1, 16),
                multiAce = o.optBoolean("multiAce", false),
                gcodeFlavor = o.optString("gcodeFlavor", "klipper").ifBlank { "klipper" },
                retractLength = o.optDouble("retractLength", 0.8).toFloat().coerceIn(0f, 10f),
                retractSpeed = o.optDouble("retractSpeed", 45.0).toFloat().coerceIn(10f, 120f),
                zHop = o.optDouble("zHop", 0.4).toFloat().coerceIn(0f, 3f),
                startGcode = o.optString("startGcode", ""),
                endGcode = o.optString("endGcode", ""),
                changeFilamentGcode = o.optString("changeFilamentGcode", ""),
                layerChangeGcode = o.optString("layerChangeGcode", ""),
                updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
            )
        }

        fun fromHardwareSnapshot(
            snapshot: OrcaHardwareSnapshot,
            settings: OrcaJobSettings,
            id: String = UUID.randomUUID().toString(),
            name: String = snapshot.printerName.ifBlank { "Custom Printer" }
        ): OrcaCustomMachine {
            val defaultStart = if (snapshot.hasPrintStartMacro) {
                "M140 S[bed_temperature_initial_layer_single]\nM104 S[nozzle_temperature_initial_layer]\nPRINT_START BED=[bed_temperature_initial_layer_single] EXTRUDER=[nozzle_temperature_initial_layer]"
            } else {
                "G90\nG28\nM190 S[bed_temperature_initial_layer_single]\nM109 S[nozzle_temperature_initial_layer]"
            }
            val defaultEnd = if (snapshot.hasPrintEndMacro) {
                "PRINT_END"
            } else {
                "M104 S0\nM140 S0\nG91\nG1 Z10 F600\nG90\nM84"
            }
            val defaultChange = if (snapshot.hasMultiAce || snapshot.hasChangeToolMacro) {
                "ACE_CHANGE_TOOL TOOL=[next_extruder]"
            } else {
                "T[next_extruder]"
            }
            val originCenter = snapshot.bedMinX < -10f && snapshot.bedMinY < -10f
            return OrcaCustomMachine(
                id = id,
                name = name,
                vendor = "Custom",
                bedMinX = snapshot.bedMinX,
                bedMinY = snapshot.bedMinY,
                bedWidth = snapshot.bedWidth,
                bedDepth = snapshot.bedDepth,
                maxPrintHeight = snapshot.maxPrintHeight,
                originCenter = originCenter,
                nozzleDiameter = snapshot.nozzleDiameter,
                extruderCount = max(snapshot.toolheads.size, if (snapshot.hasMultiAce) 4 else 1).coerceIn(1, 16),
                multiAce = snapshot.hasMultiAce,
                gcodeFlavor = "klipper",
                retractLength = settings.retractLength,
                retractSpeed = settings.retractSpeed,
                zHop = settings.zHop,
                startGcode = settings.startGcodeTemplate.ifBlank { defaultStart },
                endGcode = settings.endGcodeTemplate.ifBlank { defaultEnd },
                changeFilamentGcode = settings.changeFilamentGcode.ifBlank { defaultChange },
                layerChangeGcode = ""
            )
        }

        fun fromResolvedProfile(
            resolved: ResolvedOrcaProfile,
            id: String = UUID.randomUUID().toString()
        ): OrcaCustomMachine {
            val sum = resolved.toMachineSummary()
            return OrcaCustomMachine(
                id = id,
                name = sum.name,
                vendor = sum.vendor,
                bedMinX = sum.bedMinX,
                bedMinY = sum.bedMinY,
                bedWidth = sum.bedWidth,
                bedDepth = sum.bedDepth,
                maxPrintHeight = sum.maxPrintHeight,
                originCenter = sum.originCenter,
                nozzleDiameter = sum.nozzleDiameter,
                extruderCount = sum.extruderCount,
                multiAce = false,
                gcodeFlavor = sum.gcodeFlavor,
                retractLength = sum.retractLength ?: 0.8f,
                retractSpeed = sum.retractSpeed ?: 45f,
                zHop = sum.zHop ?: 0.4f,
                startGcode = sum.startGcode,
                endGcode = sum.endGcode,
                changeFilamentGcode = sum.changeFilamentGcode,
                layerChangeGcode = sum.layerChangeGcode
            )
        }
    }
}

class OrcaMachineProfileStore(private val file: File) {

    @Synchronized
    fun list(): List<OrcaCustomMachine> {
        if (!file.exists() || !file.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            (0 until arr.length())
                .mapNotNull { i -> arr.optJSONObject(i)?.let { OrcaCustomMachine.fromJson(it) } }
                .sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun findById(id: String): OrcaCustomMachine? {
        if (id.isBlank()) return null
        return list().firstOrNull { it.id == id }
    }

    @Synchronized
    fun saveAll(machines: List<OrcaCustomMachine>) {
        file.parentFile?.mkdirs()
        val arr = JSONArray()
        machines.forEach { arr.put(it.toJson()) }
        file.writeText(arr.toString(2), Charsets.UTF_8)
    }

    @Synchronized
    fun upsert(machine: OrcaCustomMachine): List<OrcaCustomMachine> {
        val current = list().filterNot { it.id == machine.id }
        val updated = (listOf(machine.copy(updatedAtMs = System.currentTimeMillis())) + current)
            .sortedByDescending { it.updatedAtMs }
        saveAll(updated)
        return updated
    }

    @Synchronized
    fun delete(id: String): List<OrcaCustomMachine> {
        val updated = list().filterNot { it.id == id }
        saveAll(updated)
        return updated
    }
}
