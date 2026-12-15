package cz.klipper.klippercontrol.wear.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

enum class WearTransportMode {
    DIRECT_LAN,
    DIRECT_CF,
    PHONE_BT,
    OFFLINE
}

data class WearPrinterProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: String = "7125",
    val remoteUrl: String = "",
    val useRemote: Boolean = false,
    val connectionMode: String = if (useRemote) "cf" else "lan",
    val remoteToken: String = "",
    val snapmakerSn: String = "",
    val powerMode: String = "NONE"
) {
    val isSnapmakerCloud: Boolean
        get() = connectionMode.equals("snapmaker", ignoreCase = true) ||
            connectionMode.equals("snapmaker_cloud", ignoreCase = true)

    fun effectiveEndpoint(): String {
        if (isSnapmakerCloud) return ""
        if ((connectionMode.equals("cf", ignoreCase = true) || useRemote) && remoteUrl.isNotBlank()) {
            val trimmed = remoteUrl.trim().trimEnd('/')
            return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
        val cleanHost = host.removePrefix("http://").removePrefix("https://").trim().trimEnd('/')
        if (cleanHost.isBlank()) return ""
        return "http://$cleanHost:${port.ifBlank { "7125" }}"
    }

    fun fallbackRemoteEndpoint(): String {
        if (isSnapmakerCloud || remoteUrl.isBlank()) return ""
        val trimmed = remoteUrl.trim().trimEnd('/')
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}

data class WearToolhead(
    val objectName: String,
    val label: String,
    val temp: Double = 0.0,
    val target: Double = 0.0,
    val active: Boolean = false
)

data class WearSensor(
    val label: String,
    val temp: Double = 0.0
)

data class WearLight(
    val objectName: String,
    val label: String,
    val brightness: Float = 0f,
    val isOutputPin: Boolean = true
)

data class WearPrinterSnapshot(
    val profileId: String = "",
    val profileName: String = "Klipper",
    val connected: Boolean = false,
    val statusText: String = "Odpojeno",
    val printState: String = "standby",
    val filename: String = "",
    val printMessage: String = "",
    val progress: Float = 0f,
    val printDurationSec: Double = 0.0,
    val estimatedTimeSec: Double = 0.0,
    val currentLayer: Int = 0,
    val totalLayers: Int = 0,
    val bedTemp: Double = 0.0,
    val bedTarget: Double = 0.0,
    val speedFactor: Int = 100,
    val extrudeFactor: Int = 100,
    val zOffset: Double = 0.0,
    val tools: List<WearToolhead> = emptyList(),
    val sensors: List<WearSensor> = emptyList(),
    val lights: List<WearLight> = emptyList(),
    val macros: List<String> = emptyList(),
    val powerConfigured: Boolean = false,
    val powerOnline: Boolean = false,
    val powerOn: Boolean = false,
    val powerW: Double = 0.0,
    val autoPowerOff: Boolean = false,
    val transportMode: WearTransportMode = WearTransportMode.OFFLINE,
    val timestampMs: Long = 0L
) {
    fun activeTool(): WearToolhead? = tools.firstOrNull { it.active } ?: tools.firstOrNull()

    fun remainingSeconds(): Double? {
        if (printState != "printing" && printState != "paused") return null
        if (estimatedTimeSec > 0.0) {
            return (estimatedTimeSec - printDurationSec).coerceAtLeast(0.0)
        }
        if (progress > 0.02f && printDurationSec > 10.0) {
            val totalEst = printDurationSec / progress.toDouble()
            return (totalEst - printDurationSec).coerceAtLeast(0.0)
        }
        return null
    }

    fun progressPercent(): Int = (progress * 100f).toInt().coerceIn(0, 100)

    fun shortFilename(): String = filename.substringAfterLast("/").ifBlank { "—" }

    fun stateLabel(): String {
        if (!connected) return "Odpojeno"
        return when (printState) {
            "printing" -> "Tiskne"
            "paused" -> "Pozastaveno"
            "complete" -> "Dokončeno"
            "cancelled" -> "Zrušeno"
            "error" -> "Chyba"
            "standby" -> "Připraveno"
            else -> printState
        }
    }

    fun transportLabel(): String = when (transportMode) {
        WearTransportMode.DIRECT_LAN -> "LAN"
        WearTransportMode.DIRECT_CF -> "CF"
        WearTransportMode.PHONE_BT -> "Mobil"
        WearTransportMode.OFFLINE -> "Offline"
    }
}

object WearJsonParser {
    fun parseProfiles(rawJson: String?): List<WearPrinterProfile> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val legacyUseRemote = o.optBoolean("use_remote", false)
                    val modeRaw = o.optString("connection_mode", "").trim().lowercase()
                    val resolvedMode = when (modeRaw) {
                        "lan", "cf", "snapmaker", "snapmaker_cloud" -> modeRaw
                        "remote", "cloudflare" -> "cf"
                        "cloud" -> "snapmaker"
                        else -> if (legacyUseRemote) "cf" else "lan"
                    }
                    add(
                        WearPrinterProfile(
                            id = o.optString("id", "p_$i"),
                            name = o.optString("name", "Klipper"),
                            host = o.optString("host", ""),
                            port = o.optString("port", "7125").ifBlank { "7125" },
                            remoteUrl = o.optString("remote_url", ""),
                            useRemote = resolvedMode == "cf",
                            connectionMode = resolvedMode,
                            remoteToken = o.optString("remote_token", ""),
                            snapmakerSn = o.optString("snapmaker_sn", ""),
                            powerMode = o.optString("power_mode", "NONE")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parsePhoneSnapshot(rawJson: String?): WearPrinterSnapshot? {
        if (rawJson.isNullOrBlank()) return null
        return try {
            val o = JSONObject(rawJson)
            val tools = mutableListOf<WearToolhead>()
            o.optJSONArray("tools")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i) ?: continue
                    tools.add(
                        WearToolhead(
                            objectName = t.optString("objectName", "extruder"),
                            label = t.optString("label", "T$i"),
                            temp = t.optDouble("temp", 0.0),
                            target = t.optDouble("target", 0.0),
                            active = t.optBoolean("active", false)
                        )
                    )
                }
            }
            val sensors = mutableListOf<WearSensor>()
            o.optJSONArray("sensors")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    sensors.add(WearSensor(s.optString("label", "Senzor"), s.optDouble("temp", 0.0)))
                }
            }
            val lights = mutableListOf<WearLight>()
            o.optJSONArray("lights")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val l = arr.optJSONObject(i) ?: continue
                    lights.add(
                        WearLight(
                            objectName = l.optString("objectName", ""),
                            label = l.optString("label", "Světlo"),
                            brightness = l.optDouble("brightness", 0.0).toFloat(),
                            isOutputPin = l.optBoolean("isOutputPin", true)
                        )
                    )
                }
            }
            val macros = mutableListOf<String>()
            o.optJSONArray("macros")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val m = arr.optString(i, "")
                    if (m.isNotBlank()) macros.add(m)
                }
            }

            val connected = o.optBoolean("connected", false)
            WearPrinterSnapshot(
                profileId = o.optString("profileId", ""),
                profileName = o.optString("profileName", "Klipper"),
                connected = connected,
                statusText = o.optString("statusText", "Odpojeno"),
                printState = o.optString("printState", "standby"),
                filename = o.optString("filename", ""),
                printMessage = o.optString("printMessage", ""),
                progress = o.optDouble("progress", 0.0).toFloat(),
                printDurationSec = o.optDouble("printDurationSec", 0.0),
                estimatedTimeSec = o.optDouble("estimatedTimeSec", 0.0),
                currentLayer = o.optInt("currentLayer", 0),
                totalLayers = o.optInt("totalLayers", 0),
                bedTemp = o.optDouble("bedTemp", 0.0),
                bedTarget = o.optDouble("bedTarget", 0.0),
                speedFactor = o.optInt("speedFactor", 100),
                extrudeFactor = o.optInt("extrudeFactor", 100),
                zOffset = o.optDouble("zOffset", 0.0),
                tools = tools,
                sensors = sensors,
                lights = lights,
                macros = macros,
                powerConfigured = o.optBoolean("powerConfigured", false),
                powerOnline = o.optBoolean("powerOnline", false),
                powerOn = o.optBoolean("powerOn", false),
                powerW = o.optDouble("powerW", 0.0),
                autoPowerOff = o.optBoolean("autoPowerOff", false),
                transportMode = if (connected) WearTransportMode.PHONE_BT else WearTransportMode.OFFLINE,
                timestampMs = o.optLong("timestampMs", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    fun formatDurationShort(seconds: Double): String {
        val total = seconds.roundToInt().coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m"
            else -> "${total}s"
        }
    }
}
