package cz.klipper.klippercontrol.slicer.profiles

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

enum class OrcaProfileType(val subDir: String) {
    MACHINE("machine"),
    PROCESS("process"),
    FILAMENT("filament")
}

data class OrcaProfileEntry(
    val name: String,
    val subPath: String,
    val type: OrcaProfileType,
    val vendor: String,
    val instantiation: Boolean? = null
) {
    val isLikelyBaseTemplate: Boolean
        get() {
            if (instantiation == false) return true
            val lower = name.lowercase(Locale.US)
            return lower.startsWith("fdm_") ||
                lower.contains("@base") ||
                lower.contains("_common") ||
                lower.endsWith(" common") ||
                lower.endsWith(" base")
        }
}

data class OrcaVendorBundle(
    val vendor: String,
    val version: String = "",
    val description: String = "",
    val machines: List<OrcaProfileEntry> = emptyList(),
    val processes: List<OrcaProfileEntry> = emptyList(),
    val filaments: List<OrcaProfileEntry> = emptyList()
) {
    fun entriesFor(type: OrcaProfileType): List<OrcaProfileEntry> = when (type) {
        OrcaProfileType.MACHINE -> machines
        OrcaProfileType.PROCESS -> processes
        OrcaProfileType.FILAMENT -> filaments
    }

    fun findEntry(name: String, preferredType: OrcaProfileType? = null): OrcaProfileEntry? {
        val target = name.trim()
        if (target.isEmpty()) return null
        if (preferredType != null) {
            entriesFor(preferredType).firstOrNull { it.name.equals(target, ignoreCase = true) }?.let { return it }
        }
        return (machines + processes + filaments).firstOrNull { it.name.equals(target, ignoreCase = true) }
    }
}

data class OrcaMachineProfileSummary(
    val name: String,
    val vendor: String,
    val bedMinX: Float,
    val bedMinY: Float,
    val bedWidth: Float,
    val bedDepth: Float,
    val maxPrintHeight: Float,
    val nozzleDiameter: Float,
    val retractLength: Float?,
    val retractSpeed: Float?,
    val startGcode: String,
    val endGcode: String,
    val changeFilamentGcode: String,
    val gcodeFlavor: String = "klipper",
    val extruderCount: Int = 1,
    val layerChangeGcode: String = "",
    val zHop: Float? = null,
    val originCenter: Boolean = false
)

data class OrcaProcessProfileSummary(
    val name: String,
    val vendor: String,
    val layerHeight: Float?,
    val initialLayerHeight: Float?,
    val wallLoops: Int?,
    val topShellLayers: Int?,
    val bottomShellLayers: Int?,
    val sparseInfillDensity: Float?,
    val sparseInfillPattern: String?,
    val printSpeed: Float?,
    val travelSpeed: Float?,
    val initialLayerSpeed: Float?,
    val enableSupport: Boolean?,
    val supportType: String?,
    val supportThresholdAngle: Float?,
    val brimWidth: Float?,
    val skirtLoops: Int?,
    val enablePrimeTower: Boolean?,
    val primeTowerWidth: Float?
)

data class OrcaFilamentProfileSummary(
    val name: String,
    val vendor: String,
    val filamentType: String,
    val nozzleTemp: Int?,
    val nozzleTempInitialLayer: Int?,
    val bedTemp: Int?,
    val bedTempInitialLayer: Int?,
    val flowRatio: Float?,
    val maxVolumetricSpeed: Float?,
    val enablePressureAdvance: Boolean?,
    val pressureAdvance: Float?,
    val fanMinSpeed: Int?,
    val fanMaxSpeed: Int?,
    val overhangFanSpeed: Int?,
    val additionalCoolingFanSpeed: Int?,
    val slowDownLayerTime: Float?,
    val slowDownMinSpeed: Float?,
    val closeFanFirstLayers: Int?,
    val fullFanSpeedLayers: Int?,
    val cost: Float?,
    val colorCss: String?
)

data class ResolvedOrcaProfile(
    val name: String,
    val type: OrcaProfileType,
    val vendor: String,
    val instantiation: Boolean,
    val inheritanceChain: List<String>,
    val properties: Map<String, Any?>
) {
    fun scalarString(key: String): String? {
        val raw = properties[key] ?: return null
        val text = when (raw) {
            is List<*> -> raw.firstOrNull()?.toString()
            else -> raw.toString()
        }?.trim() ?: return null
        if (text.isEmpty() || text.equals("nil", ignoreCase = true) || text.equals("null", ignoreCase = true)) {
            return null
        }
        return text
    }

    fun firstString(vararg keys: String): String? {
        for (k in keys) {
            scalarString(k)?.let { return it }
        }
        return null
    }

    fun getStringList(vararg keys: String): List<String> {
        for (k in keys) {
            val raw = properties[k] ?: continue
            return when (raw) {
                is List<*> -> raw.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                else -> listOf(raw.toString().trim()).filter { it.isNotEmpty() }
            }
        }
        return emptyList()
    }

    fun getFloat(vararg keys: String): Float? {
        val s = firstString(*keys) ?: return null
        return s.removeSuffix("%").trim().replace(',', '.').toFloatOrNull()
    }

    fun getPercentFraction(vararg keys: String): Float? {
        val s = firstString(*keys) ?: return null
        val trimmed = s.trim()
        val hasPercent = trimmed.endsWith("%")
        val num = trimmed.removeSuffix("%").trim().replace(',', '.').toFloatOrNull() ?: return null
        return if (hasPercent || num > 1f) (num / 100f).coerceIn(0f, 1f) else num.coerceIn(0f, 1f)
    }

    fun getInt(vararg keys: String): Int? {
        val s = firstString(*keys) ?: return null
        s.toIntOrNull()?.let { return it }
        return s.removeSuffix("%").trim().replace(',', '.').toFloatOrNull()?.toInt()
    }

    fun getBoolean(vararg keys: String): Boolean? {
        val raw = keys.firstNotNullOfOrNull { properties[it] }
        if (raw is Boolean) return raw
        val s = firstString(*keys)?.lowercase(Locale.US) ?: return null
        return when (s) {
            "1", "true", "yes", "on" -> true
            "0", "false", "no", "off" -> false
            else -> null
        }
    }

    fun toMachineSummary(): OrcaMachineProfileSummary {
        val areaPoints = getStringList("printable_area").mapNotNull { token ->
            val parts = token.lowercase(Locale.US).split("x")
            if (parts.size == 2) {
                val x = parts[0].trim().toFloatOrNull()
                val y = parts[1].trim().toFloatOrNull()
                if (x != null && y != null) x to y else null
            } else {
                null
            }
        }
        val minX = areaPoints.minOfOrNull { it.first } ?: 0f
        val maxX = areaPoints.maxOfOrNull { it.first } ?: 250f
        val minY = areaPoints.minOfOrNull { it.second } ?: 0f
        val maxY = areaPoints.maxOfOrNull { it.second } ?: 250f
        val width = max(50f, maxX - minX)
        val depth = max(50f, maxY - minY)
        val nozzleCount = max(getStringList("nozzle_diameter").size, getInt("extruder_count") ?: 1).coerceAtLeast(1)

        return OrcaMachineProfileSummary(
            name = name,
            vendor = vendor,
            bedMinX = minX,
            bedMinY = minY,
            bedWidth = width,
            bedDepth = depth,
            maxPrintHeight = max(50f, getFloat("printable_height") ?: min(width, depth)),
            nozzleDiameter = (getFloat("nozzle_diameter") ?: 0.4f).coerceIn(0.15f, 1.2f),
            retractLength = getFloat("retraction_length"),
            retractSpeed = getFloat("retraction_speed"),
            startGcode = firstString("machine_start_gcode").orEmpty(),
            endGcode = firstString("machine_end_gcode").orEmpty(),
            changeFilamentGcode = firstString("change_filament_gcode").orEmpty(),
            gcodeFlavor = firstString("gcode_flavor") ?: "klipper",
            extruderCount = nozzleCount,
            layerChangeGcode = firstString("layer_change_gcode", "before_layer_change_gcode").orEmpty(),
            zHop = getFloat("z_hop"),
            originCenter = minX < -10f && minY < -10f
        )
    }

    fun toProcessSummary(): OrcaProcessProfileSummary {
        val rawSupportType = firstString("support_type")?.lowercase(Locale.US)
        val normalizedSupportType = when {
            rawSupportType == null -> null
            rawSupportType.contains("tree") || rawSupportType.contains("organic") -> "tree"
            else -> "normal"
        }
        return OrcaProcessProfileSummary(
            name = name,
            vendor = vendor,
            layerHeight = getFloat("layer_height"),
            initialLayerHeight = getFloat("initial_layer_print_height"),
            wallLoops = getInt("wall_loops"),
            topShellLayers = getInt("top_shell_layers"),
            bottomShellLayers = getInt("bottom_shell_layers"),
            sparseInfillDensity = getPercentFraction("sparse_infill_density"),
            sparseInfillPattern = firstString("sparse_infill_pattern"),
            printSpeed = getFloat("outer_wall_speed", "inner_wall_speed", "sparse_infill_speed"),
            travelSpeed = getFloat("travel_speed"),
            initialLayerSpeed = getFloat("initial_layer_speed", "initial_layer_infill_speed"),
            enableSupport = getBoolean("enable_support"),
            supportType = normalizedSupportType,
            supportThresholdAngle = getFloat("support_threshold_angle"),
            brimWidth = getFloat("brim_width"),
            skirtLoops = getInt("skirt_loops"),
            enablePrimeTower = getBoolean("enable_prime_tower"),
            primeTowerWidth = getFloat("prime_tower_width")
        )
    }

    fun toFilamentSummary(): OrcaFilamentProfileSummary {
        return OrcaFilamentProfileSummary(
            name = name,
            vendor = vendor,
            filamentType = (firstString("filament_type") ?: "PLA").uppercase(Locale.US),
            nozzleTemp = getInt("nozzle_temperature"),
            nozzleTempInitialLayer = getInt("nozzle_temperature_initial_layer", "nozzle_temperature"),
            bedTemp = getInt(
                "hot_plate_temp",
                "textured_plate_temp",
                "eng_plate_temp",
                "cool_plate_temp",
                "bed_temperature"
            ),
            bedTempInitialLayer = getInt(
                "hot_plate_temp_initial_layer",
                "textured_plate_temp_initial_layer",
                "hot_plate_temp",
                "textured_plate_temp",
                "bed_temperature"
            ),
            flowRatio = getFloat("filament_flow_ratio"),
            maxVolumetricSpeed = getFloat("filament_max_volumetric_speed"),
            enablePressureAdvance = getBoolean("enable_pressure_advance"),
            pressureAdvance = getFloat("pressure_advance"),
            fanMinSpeed = getInt("fan_min_speed"),
            fanMaxSpeed = getInt("fan_max_speed"),
            overhangFanSpeed = getInt("overhang_fan_speed"),
            additionalCoolingFanSpeed = getInt("additional_cooling_fan_speed"),
            slowDownLayerTime = getFloat("slow_down_layer_time"),
            slowDownMinSpeed = getFloat("slow_down_min_speed"),
            closeFanFirstLayers = getInt("close_fan_the_first_x_layers"),
            fullFanSpeedLayers = getInt("full_fan_speed_layer"),
            cost = getFloat("filament_cost"),
            colorCss = firstString("default_filament_colour")
        )
    }

    fun toJsonString(): String {
        val root = JSONObject()
        root.put("name", name)
        root.put("type", type.name)
        root.put("vendor", vendor)
        root.put("instantiation", instantiation)
        root.put("inheritanceChain", JSONArray(inheritanceChain))
        val propsObj = JSONObject()
        for ((k, v) in properties) {
            when (v) {
                null -> propsObj.put(k, JSONObject.NULL)
                is List<*> -> propsObj.put(k, JSONArray(v.map { it?.toString() ?: "" }))
                else -> propsObj.put(k, v)
            }
        }
        root.put("properties", propsObj)
        return root.toString(2)
    }

    companion object {
        fun fromJsonString(raw: String): ResolvedOrcaProfile {
            val root = JSONObject(raw)
            val chainArr = root.optJSONArray("inheritanceChain") ?: JSONArray()
            val chain = (0 until chainArr.length()).mapNotNull { chainArr.optString(it).takeIf(String::isNotBlank) }
            val propsObj = root.optJSONObject("properties") ?: JSONObject()
            val props = LinkedHashMap<String, Any?>()
            val keys = propsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = propsObj.opt(k)
                props[k] = when (v) {
                    null, JSONObject.NULL -> null
                    is JSONArray -> (0 until v.length()).map { idx -> v.opt(idx)?.toString() ?: "" }
                    else -> v
                }
            }
            val typeStr = root.optString("type", OrcaProfileType.PROCESS.name)
            val parsedType = runCatching { OrcaProfileType.valueOf(typeStr) }.getOrDefault(OrcaProfileType.PROCESS)
            return ResolvedOrcaProfile(
                name = root.optString("name"),
                type = parsedType,
                vendor = root.optString("vendor"),
                instantiation = root.optBoolean("instantiation", true),
                inheritanceChain = chain,
                properties = props
            )
        }
    }
}
