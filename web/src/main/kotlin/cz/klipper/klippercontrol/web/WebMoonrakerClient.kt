package cz.klipper.klippercontrol.web

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.util.Collections
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

data class ToolheadState(
    val index: Int,
    val objectName: String,
    val label: String,
    val temp: Double = 0.0,
    val target: Double = 0.0,
    val pressureAdvance: Double = 0.0,
    val smoothTime: Double = 0.04,
    val filamentMaterial: String? = null,
    val filamentSubType: String? = null,
    val filamentVendor: String? = null,
    val filamentColorHex: Long? = null,
    val filamentTemp: Int? = null,
    val filamentLoaded: Boolean? = null,
    val filamentOfficial: Boolean = false,
    val filamentEditable: Boolean = true
)

data class SensorState(
    val objectName: String,
    val label: String,
    val temp: Double = 0.0
)

data class FanState(
    val objectName: String,
    val label: String,
    val speed: Float = 0f,
    val isGeneric: Boolean = false,
    val controllable: Boolean = true,
    val rpm: Double? = null
)

data class ChamberHeaterState(
    val objectName: String,
    val heaterName: String,
    val label: String,
    val temp: Double = 0.0,
    val target: Double = 0.0,
    val power: Double = 0.0,
    val isBreath: Boolean = false
)

data class PandaBreathState(
    val detected: Boolean = false,
    val backend: String = "",
    val objectName: String = "",
    val heaterObjectName: String = "",
    val heaterName: String = "",
    val filterPinObjectName: String = "",
    val filterFanOn: Boolean = false,
    val connected: Boolean = true,
    val heating: Boolean = false,
    val fault: Boolean = false,
    val inhibited: Boolean = false,
    val faultReason: String = "",
    val protocolError: String = "",
    val chamberStatus: String = "",
    val ptcStatus: String = "",
    val leaseOwned: Boolean = false,
    val mode: String = "",
    val source: String = "",
    val firmwareVersion: String = "",
    val chamberTemp: Double? = null,
    val targetTemp: Double = 0.0,
    val ptcTemp: Double? = null,
    val filterTemp: Double? = null,
    val humidity: Double? = null,
    val vocIndex: Double? = null,
    val heaterDemand: Double? = null,
    val fanPercent: Int? = null,
    val fanReason: String = "",
    val dryingRunning: Boolean = false,
    val dryingRemainMin: Int = 0,
    val hasResetCommand: Boolean = false,
    val hasM141: Boolean = false,
    val hasM191: Boolean = false
)

data class AceSlotInfo(
    val index: Int,
    val status: String = "empty",
    val material: String = "",
    val subType: String = "",
    val colorHex: Long? = null,
    val brand: String = "",
    val sku: String = "",
    val source: String = "",
    val temp: Int? = null
)

data class AceUnitState(
    val index: Int = 0,
    val objectName: String = "ace",
    val label: String = "ACE",
    val connected: Boolean = true,
    val status: String = "",
    val action: String = "",
    val protocol: String = "",
    val temp: Double? = null,
    val humidity: Double? = null,
    val dryerStatus: String = "stop",
    val dryerTargetTemp: Int = 0,
    val dryerDurationMin: Int = 0,
    val dryerRemainSec: Int = 0,
    val enableRfid: Boolean = false,
    val feedAssistCount: Int = 0,
    val slots: List<AceSlotInfo> = emptyList()
)

data class MultiAceOrchestrationState(
    val detected: Boolean = false,
    val mode: String = "",
    val headSource: String = "",
    val headManual: Int? = null,
    val currentIndex: Int? = null,
    val swapInProgress: Boolean = false,
    val swapPhase: String = "",
    val lastSwapResult: String = "",
    val activeFeedAssistSlot: Int? = null,
    val hasChangeToolMacro: Boolean = false,
    val hasFeedAssistMacro: Boolean = false,
    val hasDryerMacro: Boolean = false,
    val hasParkMacro: Boolean = false,
    val hasFeedMacro: Boolean = false,
    val hasRetractMacro: Boolean = false
)

data class LightState(
    val objectName: String,
    val label: String,
    val brightness: Float = 0f,
    val isOutputPin: Boolean = true
)

enum class WebcamProtocol {
    WEBRTC,
    MJPEG,
    ADAPTIVE_MJPEG,
    HLS,
    RTSP,
    VIDEO_STREAM,
    SNAPSHOT,
    REMOTE_SCREEN
}

data class WebcamInfo(
    val name: String,
    val streamUrl: String,
    val service: String,
    val snapshotUrl: String = "",
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val rotation: Int = 0,
    val targetFps: Int = 15,
    val aspectRatio: String = "16:9",
    val location: String = "",
    val source: String = ""
) {
    val isRemoteScreen: Boolean
        get() {
            val n = name.trim().lowercase()
            val svc = service.trim().lowercase()
            val u = streamUrl.trim().lowercase()
            val snap = snapshotUrl.trim().lowercase()
            return n == "gui" ||
                n.startsWith("gui ") ||
                n.endsWith(" gui") ||
                n.contains("screen") ||
                n == "display" ||
                svc.contains("iframe") ||
                svc.contains("webpage") ||
                svc == "web" ||
                u.contains("/screen") ||
                u.endsWith("/gui") ||
                snap.contains("/screen")
        }

    val detectedProtocol: WebcamProtocol
        get() {
            if (isRemoteScreen) return WebcamProtocol.REMOTE_SCREEN
            val svc = service.trim().lowercase()
            val u = streamUrl.trim().lowercase()
            val snap = snapshotUrl.trim().lowercase()
            return when {
                u.startsWith("rtsp://") || u.startsWith("rtsps://") || svc == "rtsp" -> WebcamProtocol.RTSP
                svc.contains("hls") || u.contains(".m3u8") -> WebcamProtocol.HLS
                svc.contains("webrtc") ||
                    svc.contains("janus") ||
                    svc.contains("go2rtc") ||
                    svc.contains("mediamtx") ||
                    u.contains("webrtc") ||
                    u.contains("whep") ||
                    u.contains("/api/ws") -> WebcamProtocol.WEBRTC
                svc == "mjpegstreamer-adaptive" -> WebcamProtocol.ADAPTIVE_MJPEG
                svc.contains("mjpeg") ||
                    svc.contains("uv4l-mjpeg") ||
                    u.contains("action=stream") ||
                    u.endsWith(".mjpg") ||
                    u.endsWith(".mjpeg") ||
                    u.contains("/stream.mjpeg") -> WebcamProtocol.MJPEG
                svc.contains("ipstream") ||
                    u.contains(".mp4") ||
                    u.contains(".webm") ||
                    u.contains(".mkv") ||
                    u.contains("/api/stream.mp4") -> WebcamProtocol.VIDEO_STREAM
                u.isBlank() && snap.isNotBlank() -> WebcamProtocol.SNAPSHOT
                u.isNotBlank() -> WebcamProtocol.MJPEG
                else -> WebcamProtocol.SNAPSHOT
            }
        }

    val isWebRtc: Boolean
        get() = detectedProtocol == WebcamProtocol.WEBRTC

    val webrtcMode: WebRtcMode
        get() {
            val svc = service.trim().lowercase()
            val u = streamUrl.trim().lowercase()
            return when {
                svc.contains("janus") || u.contains("/janus") -> WebRtcMode.JANUS
                svc.contains("uv4l") || u.contains("/stream/webrtc") -> WebRtcMode.UV4L
                (svc.contains("go2rtc") || u.contains(":1984") || u.contains("/api/ws")) &&
                    (u.startsWith("ws://") || u.startsWith("wss://") || u.contains("/api/ws")) -> WebRtcMode.GO2RTC_WS
                svc.contains("go2rtc") ||
                    svc.contains("mediamtx") ||
                    u.contains("whep") ||
                    u.contains("/api/webrtc") ||
                    u.contains("webrtc.html") ||
                    u.contains("stream.html") ||
                    u.contains(":8889") ||
                    u.contains(":1984") -> WebRtcMode.WHEP
                else -> WebRtcMode.CAMERA_STREAMER
            }
        }
}

data class ExcludeObjectItem(
    val name: String,
    val centerX: Float? = null,
    val centerY: Float? = null,
    val polygon: List<Pair<Float, Float>> = emptyList()
)

data class TempSample(
    val bed: Float,
    val tools: List<Float>,
    val sensors: List<Float> = emptyList()
)

data class ConsoleEntry(
    val text: String,
    val isCommand: Boolean = false
)

data class RemoteFileItem(
    val path: String,
    val size: Long,
    val modified: Double
)

data class PrintHistoryItem(
    val jobId: String,
    val filename: String,
    val status: String,
    val startTimeSec: Long,
    val endTimeSec: Long,
    val printDurationSec: Double,
    val totalDurationSec: Double,
    val filamentUsedMm: Double
)

data class PrintHistoryTotals(
    val totalJobs: Int,
    val totalTimeSec: Double,
    val totalPrintTimeSec: Double,
    val totalFilamentMm: Double
)

data class MacroParam(
    val name: String,
    val defaultValue: String = ""
)

data class MacroInfo(
    val name: String,
    val isHidden: Boolean = false,
    val params: List<MacroParam> = emptyList()
)

data class BedMeshState(
    val activeProfile: String = "",
    val meshMinX: Float = 0f,
    val meshMinY: Float = 0f,
    val meshMaxX: Float = 270f,
    val meshMaxY: Float = 270f,
    val probedMatrix: List<List<Float>> = emptyList(),
    val profiles: List<String> = emptyList()
) {
    val minZ: Float get() = probedMatrix.flatten().minOrNull() ?: 0f
    val maxZ: Float get() = probedMatrix.flatten().maxOrNull() ?: 0f
    val variance: Float get() = if (probedMatrix.isEmpty()) 0f else (maxZ - minZ)
}

data class MoonrakerPowerDevice(
    val device: String,
    val status: String = "off",
    val lockedWhilePrinting: Boolean = false,
    val type: String = ""
) {
    val isOn: Boolean get() = status.equals("on", ignoreCase = true)
}

data class JobQueueItem(
    val jobId: String,
    val filename: String,
    val timeAdded: Long = 0L,
    val timeInQueue: Double = 0.0
)

data class SpoolmanSpool(
    val id: Int,
    val name: String,
    val vendor: String = "",
    val material: String = "",
    val colorHex: String = "",
    val remainingWeightG: Double = 0.0,
    val initialWeightG: Double = 0.0
)

data class AnnouncementItem(
    val entryId: String,
    val title: String,
    val description: String = "",
    val url: String = "",
    val priority: String = "normal",
    val dismissed: Boolean = false
)

data class PrinterState(
    val connected: Boolean = false,
    val statusText: String = "Odpojeno",
    val hasExtendedFw: Boolean = false,
    val activeExtruder: String = "extruder",
    val homedAxes: String = "",
    val bedMinX: Float = 0f,
    val printMessage: String = "",
    val bedMinY: Float = 0f,
    val bedMaxX: Float = 270f,
    val bedMaxY: Float = 270f,
    val toolheadX: Float? = null,
    val toolheadY: Float? = null,
    val toolheadZ: Float? = null,
    val bedTemp: Double = 0.0,
    val bedTarget: Double = 0.0,
    val printState: String = "standby",
    val filename: String = "",
    val progress: Float = 0f,
    val toolheads: List<ToolheadState> = listOf(ToolheadState(0, "extruder", "T0")),
    val sensors: List<SensorState> = emptyList(),
    val fans: List<FanState> = emptyList(),
    val webcams: List<WebcamInfo> = emptyList(),
    val aceUnits: List<String> = emptyList(),
    val macros: List<String> = emptyList(),
    val consoleLog: List<ConsoleEntry> = emptyList(),
    val excludeObjects: List<ExcludeObjectItem> = emptyList(),
    val excludedObjectNames: Set<String> = emptySet(),
    val currentObject: String? = null,
    val tempHistory: List<TempSample> = emptyList(),
    val lights: List<LightState> = emptyList(),
    val printDurationSec: Double = 0.0,
    val estimatedTimeSec: Double = 0.0,
    val filamentUsedMm: Double = 0.0,
    val currentLayer: Int = 0,
    val totalLayers: Int = 0,
    val zOffset: Double = 0.0,
    val speedFactor: Int = 100,
    val extrudeFactor: Int = 100,
    val liveVelocity: Double = 0.0,
    val liveExtruderVelocity: Double = 0.0,
    val requestedSpeed: Double = 0.0,
    val maxVelocity: Double = 0.0,
    val maxAccel: Double = 0.0,
    val minCruiseRatio: Double? = null,
    val maxAccelToDecel: Double? = null,
    val squareCornerVelocity: Double = 0.0,
    val pressureAdvance: Double = 0.0,
    val smoothTime: Double = 0.04,
    val hasFirmwareRetraction: Boolean = false,
    val retractLength: Double = 0.0,
    val retractSpeed: Double = 0.0,
    val unretractExtraLength: Double = 0.0,
    val unretractSpeed: Double = 0.0,
    val klippyState: String = "ready",
    val klippyMessage: String = "",
    val supportsPrinterFilamentConfig: Boolean = false,
    val macroInfos: List<MacroInfo> = emptyList(),
    val gcodeHelp: Map<String, String> = emptyMap(),
    val bedMesh: BedMeshState = BedMeshState(),
    val hasBedMesh: Boolean = false,
    val hasProbe: Boolean = false,
    val hasZTilt: Boolean = false,
    val hasQuadGantryLevel: Boolean = false,
    val hasInputShaper: Boolean = false,
    val shaperTypeX: String = "",
    val shaperFreqX: Double = 0.0,
    val shaperTypeY: String = "",
    val shaperFreqY: Double = 0.0,
    val moonrakerPowerDevices: List<MoonrakerPowerDevice> = emptyList(),
    val jobQueueState: String = "ready",
    val jobQueue: List<JobQueueItem> = emptyList(),
    val spoolmanConnected: Boolean = false,
    val spoolmanActiveId: Int? = null,
    val spoolmanSpools: List<SpoolmanSpool> = emptyList(),
    val announcements: List<AnnouncementItem> = emptyList(),
    val throttledFlags: List<String> = emptyList(),
    val throttledBits: Int = 0,
    val genericHeaters: List<ChamberHeaterState> = emptyList(),
    val pandaBreath: PandaBreathState = PandaBreathState(),
    val aceUnitStates: List<AceUnitState> = emptyList(),
    val multiAce: MultiAceOrchestrationState = MultiAceOrchestrationState()
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("connected", connected)
        put("statusText", statusText)
        put("hasExtendedFw", hasExtendedFw)
        put("activeExtruder", activeExtruder)
        put("homedAxes", homedAxes)
        put("bedMinX", bedMinX)
        put("bedMinY", bedMinY)
        put("bedMaxX", bedMaxX)
        put("bedMaxY", bedMaxY)
        put("toolheadX", toolheadX ?: JSONObject.NULL)
        put("toolheadY", toolheadY ?: JSONObject.NULL)
        put("toolheadZ", toolheadZ ?: JSONObject.NULL)
        put("bedTemp", bedTemp)
        put("bedTarget", bedTarget)
        put("printState", printState)
        put("printMessage", printMessage)
        put("filename", filename)
        put("progress", progress)
        put("printDurationSec", printDurationSec)
        put("estimatedTimeSec", estimatedTimeSec)
        put("filamentUsedMm", filamentUsedMm)
        put("currentLayer", currentLayer)
        put("totalLayers", totalLayers)
        put("zOffset", zOffset)
        put("speedFactor", speedFactor)
        put("extrudeFactor", extrudeFactor)
        put("liveVelocity", liveVelocity)
        put("liveExtruderVelocity", liveExtruderVelocity)
        put("requestedSpeed", requestedSpeed)
        put("maxVelocity", maxVelocity)
        put("maxAccel", maxAccel)
        put("minCruiseRatio", minCruiseRatio ?: JSONObject.NULL)
        put("maxAccelToDecel", maxAccelToDecel ?: JSONObject.NULL)
        put("squareCornerVelocity", squareCornerVelocity)
        put("pressureAdvance", pressureAdvance)
        put("smoothTime", smoothTime)
        put("hasFirmwareRetraction", hasFirmwareRetraction)
        put("retractLength", retractLength)
        put("retractSpeed", retractSpeed)
        put("unretractExtraLength", unretractExtraLength)
        put("unretractSpeed", unretractSpeed)
        put("klippyState", klippyState)
        put("klippyMessage", klippyMessage)
        put("currentObject", currentObject ?: JSONObject.NULL)
        put("supportsPrinterFilamentConfig", supportsPrinterFilamentConfig)

        put("toolheads", JSONArray().apply {
            toolheads.forEach { t ->
                put(JSONObject().apply {
                    put("index", t.index)
                    put("objectName", t.objectName)
                    put("label", t.label)
                    put("temp", t.temp)
                    put("target", t.target)
                    put("pressureAdvance", t.pressureAdvance)
                    put("smoothTime", t.smoothTime)
                    if (t.filamentMaterial != null) put("filamentMaterial", t.filamentMaterial)
                    if (t.filamentSubType != null) put("filamentSubType", t.filamentSubType)
                    if (t.filamentVendor != null) put("filamentVendor", t.filamentVendor)
                    if (t.filamentColorHex != null) {
                        put("filamentColorHex", t.filamentColorHex)
                        put("filamentColorCss", String.format("#%06X", (t.filamentColorHex and 0xFFFFFFL)))
                    }
                    if (t.filamentTemp != null) put("filamentTemp", t.filamentTemp)
                    if (t.filamentLoaded != null) put("filamentLoaded", t.filamentLoaded)
                    put("filamentOfficial", t.filamentOfficial)
                    put("filamentEditable", t.filamentEditable)
                })
            }
        })
        put("sensors", JSONArray().apply {
            sensors.forEach { s ->
                put(JSONObject().apply {
                    put("objectName", s.objectName)
                    put("label", s.label)
                    put("temp", s.temp)
                })
            }
        })
        put("fans", JSONArray().apply {
            fans.forEach { f ->
                put(JSONObject().apply {
                    put("objectName", f.objectName)
                    put("label", f.label)
                    put("speed", f.speed)
                    put("rpm", f.rpm ?: JSONObject.NULL)
                    put("isGeneric", f.isGeneric)
                    put("controllable", f.controllable)
                })
            }
        })
        put("lights", JSONArray().apply {
            lights.forEach { l ->
                put(JSONObject().apply {
                    put("objectName", l.objectName)
                    put("label", l.label)
                    put("brightness", l.brightness)
                    put("isOutputPin", l.isOutputPin)
                })
            }
        })
        put("webcams", JSONArray().apply {
            webcams.forEach { w ->
                put(JSONObject().apply {
                    put("name", w.name)
                    put("streamUrl", w.streamUrl)
                    put("service", w.service)
                    put("snapshotUrl", w.snapshotUrl)
                    put("flipHorizontal", w.flipHorizontal)
                    put("flipVertical", w.flipVertical)
                    put("rotation", w.rotation)
                    put("targetFps", w.targetFps)
                    put("aspectRatio", w.aspectRatio)
                    put("location", w.location)
                    put("source", w.source)
                    put("isRemoteScreen", w.isRemoteScreen)
                    put("detectedProtocol", w.detectedProtocol.name)
                    put("isWebRtc", w.isWebRtc)
                    put("webrtcMode", w.webrtcMode.name)
                })
            }
        })
        put("aceUnits", JSONArray(aceUnits))
        put("macros", JSONArray(macros))
        put("consoleLog", JSONArray().apply {
            consoleLog.forEach { c ->
                put(JSONObject().apply {
                    put("text", c.text)
                    put("isCommand", c.isCommand)
                })
            }
        })
        put("excludeObjects", JSONArray().apply {
            excludeObjects.forEach { o ->
                put(JSONObject().apply {
                    put("name", o.name)
                    put("centerX", o.centerX ?: JSONObject.NULL)
                    put("centerY", o.centerY ?: JSONObject.NULL)
                    put("polygon", JSONArray().apply {
                        o.polygon.forEach { (x, y) -> put(JSONArray().put(x).put(y)) }
                    })
                })
            }
        })
        put("excludedObjectNames", JSONArray(excludedObjectNames.toList()))
        put("tempHistory", JSONArray().apply {
            tempHistory.forEach { sample ->
                put(JSONObject().apply {
                    put("bed", sample.bed)
                    put("tools", JSONArray(sample.tools))
                    put("sensors", JSONArray(sample.sensors))
                })
            }
        })
        put("macroInfos", JSONArray().apply {
            macroInfos.forEach { m ->
                put(JSONObject().apply {
                    put("name", m.name)
                    put("isHidden", m.isHidden)
                    put("params", JSONArray().apply {
                        m.params.forEach { pr ->
                            put(JSONObject().apply {
                                put("name", pr.name)
                                put("defaultValue", pr.defaultValue)
                            })
                        }
                    })
                })
            }
        })
        put("gcodeHelp", JSONObject().apply {
            gcodeHelp.forEach { (k, v) -> put(k, v) }
        })
        put("hasBedMesh", hasBedMesh)
        put("bedMesh", JSONObject().apply {
            put("activeProfile", bedMesh.activeProfile)
            put("meshMinX", bedMesh.meshMinX)
            put("meshMinY", bedMesh.meshMinY)
            put("meshMaxX", bedMesh.meshMaxX)
            put("meshMaxY", bedMesh.meshMaxY)
            put("minZ", bedMesh.minZ)
            put("maxZ", bedMesh.maxZ)
            put("variance", bedMesh.variance)
            put("profiles", JSONArray(bedMesh.profiles))
            put("probedMatrix", JSONArray().apply {
                bedMesh.probedMatrix.forEach { row ->
                    put(JSONArray().apply { row.forEach { put(it) } })
                }
            })
        })
        put("hasProbe", hasProbe)
        put("hasZTilt", hasZTilt)
        put("hasQuadGantryLevel", hasQuadGantryLevel)
        put("hasInputShaper", hasInputShaper)
        put("shaperTypeX", shaperTypeX)
        put("shaperFreqX", shaperFreqX)
        put("shaperTypeY", shaperTypeY)
        put("shaperFreqY", shaperFreqY)
        put("moonrakerPowerDevices", JSONArray().apply {
            moonrakerPowerDevices.forEach { d ->
                put(JSONObject().apply {
                    put("device", d.device)
                    put("status", d.status)
                    put("isOn", d.isOn)
                    put("lockedWhilePrinting", d.lockedWhilePrinting)
                    put("type", d.type)
                })
            }
        })
        put("jobQueueState", jobQueueState)
        put("jobQueue", JSONArray().apply {
            jobQueue.forEach { j ->
                put(JSONObject().apply {
                    put("jobId", j.jobId)
                    put("filename", j.filename)
                    put("timeAdded", j.timeAdded)
                    put("timeInQueue", j.timeInQueue)
                })
            }
        })
        put("spoolmanConnected", spoolmanConnected)
        put("spoolmanActiveId", spoolmanActiveId ?: JSONObject.NULL)
        put("spoolmanSpools", JSONArray().apply {
            spoolmanSpools.forEach { sp ->
                put(JSONObject().apply {
                    put("id", sp.id)
                    put("name", sp.name)
                    put("vendor", sp.vendor)
                    put("material", sp.material)
                    put("colorHex", sp.colorHex)
                    put("remainingWeightG", sp.remainingWeightG)
                    put("initialWeightG", sp.initialWeightG)
                })
            }
        })
        put("announcements", JSONArray().apply {
            announcements.forEach { a ->
                put(JSONObject().apply {
                    put("entryId", a.entryId)
                    put("title", a.title)
                    put("description", a.description)
                    put("url", a.url)
                    put("priority", a.priority)
                    put("dismissed", a.dismissed)
                })
            }
        })
        put("throttledFlags", JSONArray(throttledFlags))
        put("throttledBits", throttledBits)
        put("genericHeaters", JSONArray().apply {
            genericHeaters.forEach { gh ->
                put(JSONObject().apply {
                    put("objectName", gh.objectName)
                    put("heaterName", gh.heaterName)
                    put("label", gh.label)
                    put("temp", gh.temp)
                    put("target", gh.target)
                    put("power", gh.power)
                    put("isBreath", gh.isBreath)
                })
            }
        })
        put("pandaBreath", JSONObject().apply {
            val pb = pandaBreath
            put("detected", pb.detected)
            put("backend", pb.backend)
            put("objectName", pb.objectName)
            put("heaterObjectName", pb.heaterObjectName)
            put("heaterName", pb.heaterName)
            put("filterPinObjectName", pb.filterPinObjectName)
            put("filterFanOn", pb.filterFanOn)
            put("connected", pb.connected)
            put("heating", pb.heating)
            put("fault", pb.fault)
            put("inhibited", pb.inhibited)
            put("faultReason", pb.faultReason)
            put("protocolError", pb.protocolError)
            put("chamberStatus", pb.chamberStatus)
            put("ptcStatus", pb.ptcStatus)
            put("leaseOwned", pb.leaseOwned)
            put("mode", pb.mode)
            put("source", pb.source)
            put("firmwareVersion", pb.firmwareVersion)
            put("chamberTemp", pb.chamberTemp ?: JSONObject.NULL)
            put("targetTemp", pb.targetTemp)
            put("ptcTemp", pb.ptcTemp ?: JSONObject.NULL)
            put("filterTemp", pb.filterTemp ?: JSONObject.NULL)
            put("humidity", pb.humidity ?: JSONObject.NULL)
            put("vocIndex", pb.vocIndex ?: JSONObject.NULL)
            put("heaterDemand", pb.heaterDemand ?: JSONObject.NULL)
            put("fanPercent", pb.fanPercent ?: JSONObject.NULL)
            put("fanReason", pb.fanReason)
            put("dryingRunning", pb.dryingRunning)
            put("dryingRemainMin", pb.dryingRemainMin)
            put("hasResetCommand", pb.hasResetCommand)
            put("hasM141", pb.hasM141)
            put("hasM191", pb.hasM191)
        })
        put("aceUnitStates", JSONArray().apply {
            aceUnitStates.forEach { u ->
                put(JSONObject().apply {
                    put("index", u.index)
                    put("objectName", u.objectName)
                    put("label", u.label)
                    put("connected", u.connected)
                    put("status", u.status)
                    put("action", u.action)
                    put("protocol", u.protocol)
                    put("temp", u.temp ?: JSONObject.NULL)
                    put("humidity", u.humidity ?: JSONObject.NULL)
                    put("dryerStatus", u.dryerStatus)
                    put("dryerTargetTemp", u.dryerTargetTemp)
                    put("dryerDurationMin", u.dryerDurationMin)
                    put("dryerRemainSec", u.dryerRemainSec)
                    put("enableRfid", u.enableRfid)
                    put("feedAssistCount", u.feedAssistCount)
                    put("slots", JSONArray().apply {
                        u.slots.forEach { sl ->
                            put(JSONObject().apply {
                                put("index", sl.index)
                                put("status", sl.status)
                                put("material", sl.material)
                                put("subType", sl.subType)
                                put("colorCss", sl.colorHex?.let { String.format(Locale.US, "#%06X", it and 0xFFFFFFL) } ?: JSONObject.NULL)
                                put("brand", sl.brand)
                                put("sku", sl.sku)
                                put("source", sl.source)
                                put("temp", sl.temp ?: JSONObject.NULL)
                            })
                        }
                    })
                })
            }
        })
        put("multiAce", JSONObject().apply {
            val ma = multiAce
            put("detected", ma.detected)
            put("mode", ma.mode)
            put("headSource", ma.headSource)
            put("headManual", ma.headManual ?: JSONObject.NULL)
            put("currentIndex", ma.currentIndex ?: JSONObject.NULL)
            put("swapInProgress", ma.swapInProgress)
            put("swapPhase", ma.swapPhase)
            put("lastSwapResult", ma.lastSwapResult)
            put("activeFeedAssistSlot", ma.activeFeedAssistSlot ?: JSONObject.NULL)
            put("hasChangeToolMacro", ma.hasChangeToolMacro)
            put("hasFeedAssistMacro", ma.hasFeedAssistMacro)
            put("hasDryerMacro", ma.hasDryerMacro)
            put("hasParkMacro", ma.hasParkMacro)
            put("hasFeedMacro", ma.hasFeedMacro)
            put("hasRetractMacro", ma.hasRetractMacro)
        })
    }
}

class WebMoonrakerClient {
    @Volatile private var remoteToken: String = ""

    fun setRemoteToken(token: String) {
        remoteToken = token.trim()
    }

    fun currentAuthHeader(): String {
        val token = remoteToken
        if (!isHttps || token.isBlank()) return ""
        return if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) {
            token
        } else {
            "Bearer $token"
        }
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val token = remoteToken
            if (isHttps && token.isNotBlank()) {
                val value = if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) {
                    token
                } else {
                    "Bearer $token"
                }
                chain.proceed(req.newBuilder().header("Authorization", value).build())
            } else {
                chain.proceed(req)
            }
        }
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val wsClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val token = remoteToken
            if (isHttps && token.isNotBlank()) {
                val value = if (token.startsWith("Bearer ", true) || token.startsWith("Basic ", true)) {
                    token
                } else {
                    "Bearer $token"
                }
                chain.proceed(req.newBuilder().header("Authorization", value).build())
            } else {
                chain.proceed(req)
            }
        }
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val _state = MutableStateFlow(PrinterState())
    val state: StateFlow<PrinterState> = _state.asStateFlow()

    private var webSocket: WebSocket? = null
    private var currentHost: String = ""
    @Volatile private var isHttps: Boolean = false
    private val reqCounter = AtomicInteger(1)
    private var listObjectsReqId = -1
    private var tempStoreReqId = -1
    private var webcamsReqId = -1
    private var laneDataReqId = -1
    private var gcodeHelpReqId = -1
    private var configQueryReqId = -1
    private var lastSampleTimeMs = 0L
    private var afcLaneNames: List<String> = emptyList()
    @Volatile private var mcuObjectNames: List<String> = listOf("mcu")
    @Volatile private var breathObjectName: String = ""
    @Volatile private var breathFilterPinObjectName: String = ""
    @Volatile private var aceObjectNames: List<String> = emptyList()
    private val laneDataTemps = mutableMapOf<Int, Pair<String, Int>>()
    private val macroParamRegex = Regex("""params\.([A-Za-z_][A-Za-z0-9_]*)(?:\s*\|\s*default\(([^)]*)\))?""")

    private val reconnectExecutor = Executors.newSingleThreadScheduledExecutor()
    private var reconnectFuture: ScheduledFuture<*>? = null
    @Volatile private var shouldReconnect = false
    @Volatile private var lastHostAndPort: String = ""

    fun baseHttpUrl(): String {
        val clean = lastHostAndPort
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("wss://")
            .removePrefix("ws://")
            .trimEnd('/')
        if (clean.isBlank()) return ""
        val scheme = if (isHttps) "https" else "http"
        return "$scheme://$clean"
    }

    private fun camBaseUrl(): String {
        val clean = lastHostAndPort
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("wss://")
            .removePrefix("ws://")
            .trimEnd('/')
        if (clean.isBlank()) return ""
        val authority = clean.substringBefore("/")
        val hostPart = authority.substringBefore(":")
        val portNum = authority.substringAfter(":", "").toIntOrNull()
        return if (isHttps) {
            if (portNum != null && portNum !in 7125..7135 && portNum != 443) "https://$hostPart:$portNum" else "https://$hostPart"
        } else {
            if (portNum != null && portNum !in 7125..7135 && portNum != 80) "http://$hostPart:$portNum" else "http://$hostPart"
        }
    }

    private fun isLanCamHost(h: String?): Boolean {
        val low = h?.lowercase()?.trim().orEmpty()
        if (low.isBlank()) return false
        return low == "localhost" ||
            low == "127.0.0.1" ||
            low == "::1" ||
            low.endsWith(".local") ||
            (currentHost.isNotBlank() && low == currentHost.lowercase()) ||
            low.startsWith("192.168.") ||
            low.startsWith("10.") ||
            Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(low)
    }

    private fun normalizeWebcamUrl(rawUrl: String): String {
        val u = rawUrl.trim()
        if (u.isBlank()) return ""
        if (u.startsWith("//")) return (if (isHttps) "https:" else "http:") + u
        val camBase = camBaseUrl()
        if (u.startsWith("/")) return if (camBase.isNotBlank()) "$camBase$u" else u
        if (!u.contains("://")) return if (camBase.isNotBlank()) "$camBase/$u" else u

        val uri = runCatching { URI(u) }.getOrNull() ?: return u
        val scheme = uri.scheme?.lowercase().orEmpty()
        val uHost = uri.host.orEmpty()
        if (scheme == "rtsp" || scheme == "rtsps") {
            if ((uHost.equals("localhost", true) || uHost == "127.0.0.1") &&
                currentHost.isNotBlank() && !currentHost.equals("localhost", true) && currentHost != "127.0.0.1"
            ) {
                val portPart = if (uri.port > 0) ":${uri.port}" else ""
                val path = uri.rawPath?.takeIf { it.isNotBlank() } ?: "/"
                val q = uri.rawQuery?.let { "?$it" }.orEmpty()
                return "$scheme://$currentHost$portPart$path$q"
            }
            return u
        }

        if (scheme in listOf("http", "https", "ws", "wss")) {
            val path = uri.rawPath?.takeIf { it.isNotBlank() } ?: "/"
            val q = uri.rawQuery?.let { "?$it" }.orEmpty()
            if (isHttps && isLanCamHost(uHost) && camBase.isNotBlank()) {
                val outScheme = if (scheme.startsWith("ws")) "wss" else "https"
                val baseAuth = camBase.substringAfter("://")
                return "$outScheme://$baseAuth$path$q"
            }
            if ((uHost.equals("localhost", true) || uHost == "127.0.0.1") &&
                currentHost.isNotBlank() && !currentHost.equals("localhost", true) && currentHost != "127.0.0.1"
            ) {
                val portPart = if (uri.port > 0 && uri.port !in 7125..7135) ":${uri.port}" else ""
                return "$scheme://$currentHost$portPart$path$q"
            }
        }
        return u
    }

    private fun parseWebcamObject(c: JSONObject, fallbackIndex: Int, source: String): WebcamInfo? {
        if (!c.optBoolean("enabled", true)) return null
        val name = c.optString("name", "").ifBlank { "Camera ${fallbackIndex + 1}" }
        val service = c.optString("service", "").ifBlank { c.optString("type", "") }
        val rawStream = c.optString("stream_url", "")
            .ifBlank { c.optString("urlStream", "") }
            .ifBlank { c.optString("url", "") }
        val rawSnap = c.optString("snapshot_url", "")
            .ifBlank { c.optString("urlSnapshot", "") }
            .ifBlank { c.optString("snapUrl", "") }
        val streamUrl = normalizeWebcamUrl(rawStream)
        val snapUrl = normalizeWebcamUrl(rawSnap)
        if (streamUrl.isBlank() && snapUrl.isBlank()) return null
        val flipH = c.optBoolean("flip_horizontal", c.optBoolean("flipHorizontal", c.optBoolean("flipX", false)))
        val flipV = c.optBoolean("flip_vertical", c.optBoolean("flipVertical", c.optBoolean("flipY", false)))
        val rot = c.optInt("rotation", 0).let { if (it in listOf(0, 90, 180, 270)) it else 0 }
        val fps = c.optInt("target_fps", c.optInt("targetFps", 15)).coerceIn(1, 120)
        val ar = c.optString("aspect_ratio", c.optString("aspectRatio", "16:9")).ifBlank { "16:9" }
        val loc = c.optString("location", "")
        return WebcamInfo(
            name = name,
            streamUrl = streamUrl,
            service = service,
            snapshotUrl = snapUrl,
            flipHorizontal = flipH,
            flipVertical = flipV,
            rotation = rot,
            targetFps = fps,
            aspectRatio = ar,
            location = loc,
            source = source
        )
    }

    private fun parseWebcamsArray(arr: JSONArray?, source: String): List<WebcamInfo> {
        if (arr == null) return emptyList()
        val list = mutableListOf<WebcamInfo>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseWebcamObject(obj, list.size, source)?.let { list.add(it) }
        }
        return list
    }

    private fun parseWebcamsDbValue(valueAny: Any?, source: String): List<WebcamInfo> {
        return when (valueAny) {
            is JSONArray -> parseWebcamsArray(valueAny, source)
            is JSONObject -> {
                val arr = valueAny.optJSONArray("webcams") ?: valueAny.optJSONArray("cameras")
                if (arr != null) {
                    parseWebcamsArray(arr, source)
                } else {
                    val list = mutableListOf<WebcamInfo>()
                    val keys = valueAny.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val item = valueAny.optJSONObject(k) ?: continue
                        parseWebcamObject(item, list.size, source)?.let { list.add(it) }
                    }
                    list
                }
            }
            else -> emptyList()
        }
    }

    private fun discoverWebcamsFallbackAsync(epochHost: String) {
        val baseApi = baseHttpUrl()
        val camBase = camBaseUrl()
        val hostSnapshot = currentHost
        val httpsSnapshot = isHttps
        if (baseApi.isBlank()) return

        reconnectExecutor.execute {
            if (lastHostAndPort != epochHost) return@execute
            val probeClient = httpClient.newBuilder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .writeTimeout(2, TimeUnit.SECONDS)
                .build()

            fun getJson(url: String): JSONObject? = runCatching {
                probeClient.newCall(Request.Builder().url(url).get().build()).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    JSONObject(res.body.string())
                }
            }.getOrNull()

            val restWebcams = getJson("$baseApi/server/webcams/list")
                ?.optJSONObject("result")
                ?.optJSONArray("webcams")
                ?.let { parseWebcamsArray(it, "moonraker-rest") }
                .orEmpty()
            if (restWebcams.isNotEmpty()) {
                if (lastHostAndPort == epochHost) _state.update { it.copy(webcams = restWebcams) }
                return@execute
            }

            val dbSources = listOf(
                "$baseApi/server/database/item?namespace=webcams" to "moonraker-db",
                "$baseApi/server/database/item?namespace=mainsail&key=webcams" to "mainsail-db",
                "$baseApi/server/database/item?namespace=fluidd&key=cameras" to "fluidd-db"
            )
            for ((url, src) in dbSources) {
                val valueAny = getJson(url)?.optJSONObject("result")?.opt("value")
                val parsed = parseWebcamsDbValue(valueAny, src)
                if (parsed.isNotEmpty()) {
                    if (lastHostAndPort == epochHost) _state.update { it.copy(webcams = parsed) }
                    return@execute
                }
            }

            val go2rtcBases = buildList {
                if (camBase.isNotBlank()) add(camBase)
                if (!httpsSnapshot && hostSnapshot.isNotBlank()) add("http://$hostSnapshot:1984")
            }
            for (gBase in go2rtcBases) {
                val streamsObj = getJson("$gBase/api/streams")
                if (streamsObj != null && streamsObj.length() > 0) {
                    val discovered = mutableListOf<WebcamInfo>()
                    val keys = streamsObj.keys()
                    while (keys.hasNext()) {
                        val sName = keys.next()
                        if (sName.startsWith("_")) continue
                        val enc = URLEncoder.encode(sName, "UTF-8").replace("+", "%20")
                        discovered.add(
                            WebcamInfo(
                                name = sName,
                                streamUrl = "$gBase/api/webrtc?src=$enc",
                                service = "webrtc-go2rtc",
                                snapshotUrl = "$gBase/api/frame.jpeg?src=$enc",
                                source = "go2rtc"
                            )
                        )
                    }
                    if (discovered.isNotEmpty()) {
                        if (lastHostAndPort == epochHost) _state.update { it.copy(webcams = discovered) }
                        return@execute
                    }
                }
            }

            if (camBase.isBlank()) return@execute
            val probed = mutableListOf<WebcamInfo>()
            val snapCandidates = listOf("$camBase/webcam/?action=snapshot", "$camBase/webcam/snapshot.jpg")
            var foundSnap = ""
            for (sc in snapCandidates) {
                val ok = runCatching {
                    probeClient.newCall(Request.Builder().url(sc).get().build()).execute().use { res ->
                        res.isSuccessful && (res.header("Content-Type")?.contains("image", true) == true)
                    }
                }.getOrDefault(false)
                if (ok) {
                    foundSnap = sc
                    break
                }
            }

            val webrtcOk = runCatching {
                val body = JSONObject().put("type", "request").toString().toRequestBody("application/json".toMediaType())
                probeClient.newCall(Request.Builder().url("$camBase/webcam/webrtc").post(body).build()).execute().use { res ->
                    res.isSuccessful && res.body.string().contains("\"sdp\"")
                }
            }.getOrDefault(false)
            if (webrtcOk) {
                probed.add(WebcamInfo("Camera", "$camBase/webcam/webrtc", "webrtc-camerastreamer", foundSnap, source = "probe"))
            } else {
                val mjpegCandidates = buildList {
                    add("$camBase/webcam/?action=stream")
                    if (!httpsSnapshot && hostSnapshot.isNotBlank()) add("http://$hostSnapshot:8080/?action=stream")
                }
                var mjpegFound = ""
                for (mc in mjpegCandidates) {
                    val ok = runCatching {
                        probeClient.newCall(Request.Builder().url(mc).get().build()).execute().use { res ->
                            val ct = res.header("Content-Type").orEmpty()
                            res.isSuccessful && (ct.contains("multipart", true) || ct.contains("image", true))
                        }
                    }.getOrDefault(false)
                    if (ok) {
                        mjpegFound = mc
                        break
                    }
                }
                if (mjpegFound.isNotBlank()) {
                    val snap = foundSnap.ifBlank { mjpegFound.replace("action=stream", "action=snapshot") }
                    probed.add(WebcamInfo("Camera", mjpegFound, "mjpegstreamer", snap, source = "probe"))
                } else {
                    val hlsCandidates = listOf("$camBase/webcam/index.m3u8", "$camBase/webcam/stream.m3u8")
                    val hlsFound = hlsCandidates.firstOrNull { hc ->
                        runCatching {
                            probeClient.newCall(Request.Builder().url(hc).get().build()).execute().use { res ->
                                res.isSuccessful && res.body.string().contains("#EXTM3U")
                            }
                        }.getOrDefault(false)
                    }
                    if (!hlsFound.isNullOrBlank()) {
                        probed.add(WebcamInfo("Camera", hlsFound, "hlsstream", foundSnap, source = "probe"))
                    } else if (foundSnap.isNotBlank()) {
                        probed.add(WebcamInfo("Camera", "", "mjpegstreamer-adaptive", foundSnap, source = "probe"))
                    }
                }
            }

            if (probed.isNotEmpty() && lastHostAndPort == epochHost) {
                _state.update { if (it.webcams.isEmpty()) it.copy(webcams = probed) else it }
            }
        }
    }

    private fun encodeFilePath(path: String): String {
        return path.split("/").joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
    }

    fun clearConsole() {
        _state.update { it.copy(consoleLog = emptyList()) }
    }

    private fun appendConsole(text: String, isCommand: Boolean = false) {
        if (text.isBlank()) return
        _state.update { st ->
            st.copy(consoleLog = (st.consoleLog + ConsoleEntry(text, isCommand)).takeLast(200))
        }
    }

    fun startPrint(filename: String) {
        sendRpc("printer.print.start", JSONObject().put("filename", filename))
    }

    suspend fun listFiles(root: String): Pair<List<RemoteFileItem>, String?> =
        suspendCancellableCoroutine { cont ->
            if (lastHostAndPort.isBlank()) {
                cont.resume(emptyList<RemoteFileItem>() to "Není připojeno")
                return@suspendCancellableCoroutine
            }
            val req = Request.Builder()
                .url("${baseHttpUrl()}/server/files/list?root=$root")
                .get()
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(emptyList<RemoteFileItem>() to (e.message ?: "Chyba sítě"))
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!res.isSuccessful) {
                            if (cont.isActive) cont.resume(emptyList<RemoteFileItem>() to "HTTP ${res.code}")
                            return
                        }
                        try {
                            val body = res.body.string()
                            val arr = JSONObject(body).optJSONArray("result")
                            val items = mutableListOf<RemoteFileItem>()
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val o = arr.optJSONObject(i) ?: continue
                                    items.add(
                                        RemoteFileItem(
                                            path = o.optString("path", ""),
                                            size = o.optLong("size", 0L),
                                            modified = o.optDouble("modified", 0.0)
                                        )
                                    )
                                }
                            }
                            items.sortByDescending { it.modified }
                            if (cont.isActive) cont.resume(items to null)
                        } catch (e: Exception) {
                            if (cont.isActive) cont.resume(emptyList<RemoteFileItem>() to e.message)
                        }
                    }
                }
            })
        }

    suspend fun downloadFileBytes(root: String, path: String): Pair<ByteArray?, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(null to "Není připojeno")
                return@suspendCancellableCoroutine
            }
            val req = Request.Builder()
                .url("$base/server/files/$root/${encodeFilePath(path)}")
                .get()
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null to (e.message ?: "Chyba stahování"))
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!res.isSuccessful) {
                            if (cont.isActive) cont.resume(null to "HTTP ${res.code}")
                            return
                        }
                        val bytes = res.body.bytes()
                        if (cont.isActive) cont.resume(bytes to null)
                    }
                }
            })
        }

    suspend fun fetchGcodeToolpathJson(path: String): Pair<JSONObject?, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(null to "Není připojeno")
                return@suspendCancellableCoroutine
            }
            val req = Request.Builder()
                .url("$base/server/files/gcodes/${encodeFilePath(path)}")
                .get()
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null to (e.message ?: "Chyba stahování"))
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!res.isSuccessful) {
                            if (cont.isActive) cont.resume(null to "HTTP ${res.code}")
                            return
                        }
                        val parsed = runCatching {
                            res.body.byteStream().use { WebGcodeToolpathParser.parseToJson(path, it) }
                        }
                        parsed.onSuccess { obj ->
                            if (cont.isActive) cont.resume(obj to null)
                        }.onFailure { err ->
                            if (cont.isActive) cont.resume(null to (err.message ?: "Chyba parsování"))
                        }
                    }
                }
            })
        }

    suspend fun fetchPrintHistory(limit: Int = 50): Triple<List<PrintHistoryItem>, PrintHistoryTotals?, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(Triple(emptyList(), null, "Není připojeno"))
                return@suspendCancellableCoroutine
            }
            val listReq = Request.Builder()
                .url("$base/server/history/list?limit=$limit&order=desc")
                .get()
                .build()
            val call = httpClient.newCall(listReq)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(Triple(emptyList(), null, e.message ?: "Chyba sítě"))
                }

                override fun onResponse(call: Call, response: Response) {
                    val jobs = mutableListOf<PrintHistoryItem>()
                    val errorMsg = response.use { res ->
                        if (!res.isSuccessful) return@use "HTTP ${res.code}"
                        try {
                            val arr = JSONObject(res.body.string())
                                .optJSONObject("result")
                                ?.optJSONArray("jobs")
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    val j = arr.optJSONObject(i) ?: continue
                                    jobs.add(
                                        PrintHistoryItem(
                                            jobId = j.optString("job_id", "$i"),
                                            filename = j.optString("filename", ""),
                                            status = j.optString("status", ""),
                                            startTimeSec = j.optDouble("start_time", 0.0).toLong(),
                                            endTimeSec = j.optDouble("end_time", 0.0).toLong(),
                                            printDurationSec = j.optDouble("print_duration", 0.0),
                                            totalDurationSec = j.optDouble("total_duration", 0.0),
                                            filamentUsedMm = j.optDouble("filament_used", 0.0)
                                        )
                                    )
                                }
                            }
                            null
                        } catch (e: Exception) {
                            e.message
                        }
                    }
                    if (errorMsg != null) {
                        if (cont.isActive) cont.resume(Triple(emptyList(), null, errorMsg))
                        return
                    }
                    val totalsReq = Request.Builder().url("$base/server/history/totals").get().build()
                    httpClient.newCall(totalsReq).enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) {
                            if (cont.isActive) cont.resume(Triple(jobs, null, null))
                        }

                        override fun onResponse(call: Call, resp: Response) {
                            val totals = resp.use { r ->
                                if (!r.isSuccessful) return@use null
                                try {
                                    val jt = JSONObject(r.body.string())
                                        .optJSONObject("result")
                                        ?.optJSONObject("job_totals") ?: return@use null
                                    PrintHistoryTotals(
                                        totalJobs = jt.optInt("total_jobs", 0),
                                        totalTimeSec = jt.optDouble("total_time", 0.0),
                                        totalPrintTimeSec = jt.optDouble("total_print_time", 0.0),
                                        totalFilamentMm = jt.optDouble("total_filament_used", 0.0)
                                    )
                                } catch (_: Exception) {
                                    null
                                }
                            }
                            if (cont.isActive) cont.resume(Triple(jobs, totals, null))
                        }
                    })
                }
            })
        }

    suspend fun uploadFileBytes(
        root: String,
        path: String,
        bytes: ByteArray,
        startPrint: Boolean = false
    ): Pair<Boolean, String?> = suspendCancellableCoroutine { cont ->
        val fileName = path.substringAfterLast("/")
        val dirPath = if (path.contains("/")) path.substringBeforeLast("/") else ""

        val bodyBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("root", root)
            .addFormDataPart(
                "file",
                fileName,
                bytes.toRequestBody("application/octet-stream".toMediaType())
            )
        if (dirPath.isNotBlank()) bodyBuilder.addFormDataPart("path", dirPath)
        if (startPrint && root == "gcodes") bodyBuilder.addFormDataPart("print", "true")

        val req = Request.Builder()
            .url("${baseHttpUrl()}/server/files/upload")
            .post(bodyBuilder.build())
            .build()
        val call = httpClient.newCall(req)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(false to (e.message ?: "Chyba nahrávání"))
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                }
            }
        })
    }

    suspend fun deleteFile(root: String, path: String): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val req = Request.Builder()
                .url("${baseHttpUrl()}/server/files/$root/${encodeFilePath(path)}")
                .delete()
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba mazání"))
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    suspend fun moveFile(source: String, dest: String): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(false to "Není připojeno")
                return@suspendCancellableCoroutine
            }
            val payload = JSONObject().put("source", source).put("dest", dest)
            val req = Request.Builder()
                .url("$base/server/files/move")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba přesunu"))
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    private val thumbCache: MutableMap<String, ByteArray> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ByteArray>(80, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?) = size > 80
        }
    )

    suspend fun fetchGcodeThumbnailBytes(path: String): ByteArray? = suspendCancellableCoroutine { cont ->
        thumbCache[path]?.let { cached ->
            cont.resume(cached)
            return@suspendCancellableCoroutine
        }
        val base = baseHttpUrl()
        if (base.isBlank()) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val metaReq = Request.Builder()
            .url("$base/server/files/metadata?filename=${encodeFilePath(path)}")
            .get()
            .build()
        val call = httpClient.newCall(metaReq)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                val relPath = response.use { res ->
                    if (!res.isSuccessful) return@use null
                    try {
                        val thumbs = JSONObject(res.body.string())
                            .optJSONObject("result")
                            ?.optJSONArray("thumbnails") ?: return@use null
                        var bestPath: String? = null
                        var bestWidth = -1
                        for (i in 0 until thumbs.length()) {
                            val t = thumbs.optJSONObject(i) ?: continue
                            val w = t.optInt("width", 0)
                            val p = t.optString("relative_path", "")
                            if (p.isNotBlank() && w > bestWidth) {
                                bestWidth = w
                                bestPath = p
                            }
                        }
                        bestPath
                    } catch (_: Exception) {
                        null
                    }
                }
                if (relPath.isNullOrBlank()) {
                    if (cont.isActive) cont.resume(null)
                    return
                }
                val dir = if (path.contains("/")) path.substringBeforeLast("/") + "/" else ""
                val fullThumbPath = "$dir$relPath"
                val imgReq = Request.Builder()
                    .url("$base/server/files/gcodes/${encodeFilePath(fullThumbPath)}")
                    .get()
                    .build()
                httpClient.newCall(imgReq).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        val bytes = response.use { r -> if (r.isSuccessful) r.body.bytes() else null }
                        if (bytes != null && bytes.isNotEmpty()) thumbCache[path] = bytes
                        if (cont.isActive) cont.resume(bytes)
                    }
                })
            }
        })
    }

    suspend fun fetchFileMetadataJson(path: String): JSONObject? = suspendCancellableCoroutine { cont ->
        val base = baseHttpUrl()
        if (base.isBlank() || path.isBlank()) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val req = Request.Builder()
            .url("$base/server/files/metadata?filename=${encodeFilePath(path)}")
            .get()
            .build()
        val call = httpClient.newCall(req)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                val resObj = response.use { r ->
                    if (!r.isSuccessful) return@use null
                    runCatching { JSONObject(r.body.string()).optJSONObject("result") }.getOrNull()
                }
                if (cont.isActive) cont.resume(resObj)
            }
        })
    }

    fun setLightBrightness(light: LightState, brightness0to1: Float) {
        val v = brightness0to1.coerceIn(0f, 1f)
        val formatted = String.format(Locale.US, "%.2f", v)
        if (light.isOutputPin) {
            val pinName = light.objectName.removePrefix("output_pin ")
            sendGcode("SET_PIN PIN=$pinName VALUE=$formatted")
        } else {
            val ledName = light.objectName.substringAfter(" ")
            sendGcode("SET_LED LED=$ledName RED=$formatted GREEN=$formatted BLUE=$formatted WHITE=$formatted")
        }
    }

    fun connect(endpoint: String) {
        reconnectFuture?.cancel(false)
        shouldReconnect = true
        val isSameHost = (endpoint == lastHostAndPort)
        lastHostAndPort = endpoint

        webSocket?.close(1000, "Reconnect")
        webSocket = null

        isHttps = endpoint.startsWith("https://", ignoreCase = true) ||
            endpoint.startsWith("wss://", ignoreCase = true)

        val clean = endpoint
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("wss://")
            .removePrefix("ws://")
            .trimEnd('/')

        currentHost = clean.substringBefore("/").substringBefore(":")
        val wsScheme = if (isHttps) "wss" else "ws"
        val wsUrl = "$wsScheme://$clean/websocket"

        if (isSameHost) {
            _state.update { it.copy(connected = false, statusText = "Připojuji k $clean...") }
        } else {
            _state.value = PrinterState(connected = false, statusText = "Připojuji k $clean...")
        }
        checkExtendedFw(clean)

        val request = Request.Builder().url(wsUrl).build()
        webSocket = wsClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== this@WebMoonrakerClient.webSocket) return
                reconnectFuture?.cancel(false)
                _state.update { it.copy(connected = true, statusText = "Připojeno ($clean)") }
                laneDataTemps.clear()
                afcLaneNames = emptyList()
                listObjectsReqId = sendRpc("printer.objects.list")
                webcamsReqId = sendRpc("server.webcams.list")
                laneDataReqId = sendRpc("server.database.get_item", JSONObject().put("namespace", "lane_data"))
                gcodeHelpReqId = sendRpc("printer.gcode.help")
                configQueryReqId = sendRpc(
                    "printer.objects.query",
                    JSONObject().put("objects", JSONObject().put("configfile", JSONArray(listOf("settings"))))
                )
                fetchDevicePower()
                fetchJobQueue()
                fetchSpoolman()
                fetchAnnouncements()
                fetchThrottledState()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== this@WebMoonrakerClient.webSocket) return
                handleMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== this@WebMoonrakerClient.webSocket) return
                _state.update { it.copy(connected = false, statusText = "Odpojeno – zkouším znovu za 3 s...") }
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== this@WebMoonrakerClient.webSocket) return
                _state.update { it.copy(connected = false, statusText = "Odpojeno – zkouším znovu za 3 s...") }
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (!shouldReconnect || lastHostAndPort.isBlank()) return
        reconnectFuture?.cancel(false)
        reconnectFuture = reconnectExecutor.schedule({
            if (shouldReconnect && lastHostAndPort.isNotBlank()) {
                connect(lastHostAndPort)
            }
        }, 3, TimeUnit.SECONDS)
    }

    fun disconnect() {
        shouldReconnect = false
        reconnectFuture?.cancel(false)
        lastHostAndPort = ""
        webSocket?.close(1000, "Client disconnect")
        webSocket = null
        _state.value = PrinterState(connected = false, statusText = "Odpojeno")
    }

    private fun checkExtendedFw(cleanEndpoint: String) {
        if (cleanEndpoint.isBlank()) return
        val url = if (isHttps) {
            "https://$cleanEndpoint/firmware-config/"
        } else {
            "http://${cleanEndpoint.substringBefore(":")}/firmware-config/"
        }
        val req = Request.Builder().url(url).head().build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                _state.update { it.copy(hasExtendedFw = false) }
            }

            override fun onResponse(call: Call, response: Response) {
                val exists = response.isSuccessful
                response.close()
                _state.update { it.copy(hasExtendedFw = exists) }
            }
        })
    }

    private fun sendRpc(method: String, params: JSONObject? = null): Int {
        val id = reqCounter.getAndIncrement()
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("method", method)
            put("id", id)
            if (params != null) put("params", params)
        }
        webSocket?.send(payload.toString())
        return id
    }

    fun sendGcode(script: String) {
        appendConsole("> $script", isCommand = true)
        sendRpc("printer.gcode.script", JSONObject().put("script", script))
    }

    fun setToolheadTemp(objectName: String, temp: Int) =
        sendGcode("SET_HEATER_TEMPERATURE HEATER=$objectName TARGET=$temp")

    fun setBedTemp(temp: Int) =
        sendGcode("SET_HEATER_TEMPERATURE HEATER=heater_bed TARGET=$temp")

    fun setChamberTarget(heaterName: String, target: Int) {
        val clean = heaterName.trim()
        if (clean.isNotBlank()) {
            val h = if (clean.contains(" ")) "\"${clean.replace("\"", "")}\"" else clean
            sendGcode("SET_HEATER_TEMPERATURE HEATER=$h TARGET=$target")
        } else if (_state.value.pandaBreath.hasM141) {
            sendGcode("M141 S$target")
        }
    }

    fun waitChamberTemp(heaterName: String, target: Int) {
        val clean = heaterName.trim()
        if (_state.value.pandaBreath.hasM191) {
            sendGcode("M191 S$target")
        } else if (clean.isNotBlank()) {
            sendGcode("TEMPERATURE_WAIT SENSOR=\"heater_generic ${clean.replace("\"", "")}\" MINIMUM=$target")
        }
    }

    fun resetPandaBreath() {
        val hasPbReset = _state.value.macroInfos.any { it.name.equals("PANDA_BREATH_RESET", ignoreCase = true) }
        sendGcode(if (hasPbReset) "PANDA_BREATH_RESET" else "DRAGONBREATH_RESET")
    }

    fun setBreathFilter(on: Boolean) {
        val pinObj = breathFilterPinObjectName.ifBlank { _state.value.pandaBreath.filterPinObjectName }
        if (pinObj.isBlank()) return
        val pinName = pinObj.removePrefix("output_pin ").trim()
        if (pinName.isBlank()) return
        val p = if (pinName.contains(" ")) "\"${pinName.replace("\"", "")}\"" else pinName
        sendGcode("SET_PIN PIN=$p VALUE=${if (on) 1 else 0}")
    }

    fun cooldownAll() = sendGcode("TURN_OFF_HEATERS")
    fun selectToolhead(index: Int) = sendGcode("T$index")
    fun detachToolhead() = sendGcode("PARK_EXTRUDER")
    fun loadFilament(index: Int, temp: Int) = sendGcode("T$index\nM109 S$temp\nM83\nG1 E60 F300")
    fun unloadFilament(index: Int, temp: Int) = sendGcode("T$index\nM109 S$temp\nM83\nG1 E-60 F300")

    fun setFilamentConfig(index: Int, material: String, colorHex: Long, subType: String = "") {
        if (!_state.value.supportsPrinterFilamentConfig) return
        val tool = _state.value.toolheads.getOrNull(index)
        if (tool != null && !tool.filamentEditable) return
        val laneName = afcLaneNames.firstOrNull { it.endsWith("E$index", ignoreCase = true) }
            ?.removePrefix("AFC_lane ")
            ?: "E$index"
        val cleanMat = material.trim().replace("'", "").replace("\n", " ")
        val cleanSub = subType.trim().replace("'", "").replace("\n", " ")
        val rgba = String.format(Locale.US, "%06XFF", (colorHex and 0xFFFFFFL))
        val cmds = buildList {
            if (cleanMat.isNotBlank() && !cleanMat.contains(" ")) {
                val subPart = if (cleanSub.isNotBlank() && !cleanSub.contains(" ")) " SUBTYPE=$cleanSub" else ""
                add("SET_MATERIAL LANE=$laneName MATERIAL=$cleanMat$subPart")
            }
            add("SET_COLOR LANE=$laneName COLOR=$rgba")
        }
        if (cmds.isNotEmpty()) {
            sendGcode(cmds.joinToString("\n"))
        }
    }

    fun setFanSpeed(fan: FanState, speed0to1: Float) {
        if (!fan.controllable) return
        val clamped = speed0to1.coerceIn(0f, 1f)
        if (fan.isGeneric) {
            val fanName = fan.objectName.removePrefix("fan_generic ")
            sendGcode("SET_FAN_SPEED FAN=$fanName SPEED=${String.format(Locale.US, "%.2f", clamped)}")
        } else {
            val pwm = (clamped * 255f).toInt()
            sendGcode("M106 S$pwm")
        }
    }

    fun home(axes: String = "") = sendGcode(if (axes.isBlank()) "G28" else "G28 $axes")
    fun jog(axis: String, dist: Float, feedrate: Int = 6000) =
        sendGcode("G91\nG1 $axis${String.format(Locale.US, "%.2f", dist)} F$feedrate\nG90")

    fun extrude(dist: Float, feedrate: Int = 300) =
        sendGcode("M83\nG1 E${String.format(Locale.US, "%.1f", dist)} F$feedrate")

    fun pausePrint() = sendRpc("printer.print.pause")
    fun resumePrint() = sendRpc("printer.print.resume")
    fun cancelPrint() = sendRpc("printer.print.cancel")
    fun emergencyStop() = sendRpc("printer.emergency_stop")
    fun excludeObject(name: String) = sendGcode("EXCLUDE_OBJECT NAME=$name")
    fun restartKlipper() = sendRpc("printer.restart")
    fun firmwareRestart() = sendRpc("printer.firmware_restart")
    fun rebootHost() = sendRpc("machine.reboot")
    fun bedMeshCalibrate() = sendGcode("BED_MESH_CALIBRATE")
    fun loadBedMeshProfile(name: String) = sendGcode("BED_MESH_PROFILE LOAD=\"${name.replace("\"", "")}\"")
    fun saveBedMeshProfile(name: String) = sendGcode("BED_MESH_PROFILE SAVE=\"${name.replace("\"", "")}\"")
    fun removeBedMeshProfile(name: String) = sendGcode("BED_MESH_PROFILE REMOVE=\"${name.replace("\"", "")}\"")
    fun clearBedMesh() = sendGcode("BED_MESH_CLEAR")
    fun probeCalibrate() = sendGcode("PROBE_CALIBRATE")
    fun testZ(deltaMm: Double) = sendGcode(String.format(Locale.US, "TESTZ Z=%+.3f", deltaMm))
    fun probeAccept() = sendGcode("ACCEPT")
    fun probeAbort() = sendGcode("ABORT")
    fun screwsTiltCalculate() = sendGcode("SCREWS_TILT_CALCULATE")
    fun shaperCalibrate(axis: String? = null) = sendGcode(if (axis.isNullOrBlank()) "SHAPER_CALIBRATE" else "SHAPER_CALIBRATE AXIS=$axis")
    fun zTiltAdjust() = sendGcode("Z_TILT_ADJUST")
    fun quadGantryLevel() = sendGcode("QUAD_GANTRY_LEVEL")
    fun preheat(nozzleTemp: Int, bedTemp: Int) {
        val targetExtruder = _state.value.activeExtruder.ifBlank { "extruder" }
        sendGcode("SET_HEATER_TEMPERATURE HEATER=$targetExtruder TARGET=$nozzleTemp\nSET_HEATER_TEMPERATURE HEATER=heater_bed TARGET=$bedTemp")
    }
    fun motorsOff() = sendGcode("M84")
    fun saveConfig() = sendGcode("SAVE_CONFIG")
    fun pidCalibrate(heater: String, target: Int) = sendGcode("PID_CALIBRATE HEATER=$heater TARGET=$target")

    private fun findMacroInfo(vararg names: String): MacroInfo? {
        val infos = _state.value.macroInfos
        for (n in names) {
            infos.firstOrNull { it.name.equals(n, ignoreCase = true) }?.let { return it }
        }
        return null
    }

    private fun pickMacroParamName(macro: MacroInfo?, fallback: String, vararg candidates: String): String {
        if (macro != null && macro.params.isNotEmpty()) {
            for (c in candidates) {
                macro.params.firstOrNull { it.name.equals(c, ignoreCase = true) }?.let { return it.name }
            }
        }
        return fallback
    }

    private fun buildAceUnitArg(macro: MacroInfo?, unitIdx: Int): String? {
        val multi = _state.value.aceUnitStates.size > 1 || unitIdx > 0
        val explicit = macro?.params?.firstOrNull { p ->
            p.name.equals("INSTANCE", true) || p.name.equals("ACE", true) || p.name.equals("UNIT", true)
        }?.name
        return when {
            explicit != null -> "$explicit=$unitIdx"
            multi -> "INSTANCE=$unitIdx"
            else -> null
        }
    }

    fun aceFeed(unitIdx: Int, slotIdx: Int, length: Int = 50) {
        val m = findMacroInfo("ACE_FEED")
        val pSlot = pickMacroParamName(m, "INDEX", "INDEX", "SLOT")
        val pLen = pickMacroParamName(m, "LENGTH", "LENGTH", "DISTANCE")
        val parts = mutableListOf("ACE_FEED", "$pSlot=$slotIdx", "$pLen=$length")
        buildAceUnitArg(m, unitIdx)?.let { parts.add(it) }
        sendGcode(parts.joinToString(" "))
    }

    fun aceRetract(unitIdx: Int, slotIdx: Int, length: Int = 50) {
        val m = findMacroInfo("ACE_RETRACT")
        val pSlot = pickMacroParamName(m, "INDEX", "INDEX", "SLOT")
        val pLen = pickMacroParamName(m, "LENGTH", "LENGTH", "DISTANCE")
        val parts = mutableListOf("ACE_RETRACT", "$pSlot=$slotIdx", "$pLen=$length")
        buildAceUnitArg(m, unitIdx)?.let { parts.add(it) }
        sendGcode(parts.joinToString(" "))
    }

    fun aceStop(unitIdx: Int, slotIdx: Int) {
        val mFeed = findMacroInfo("ACE_STOP_FEED")
        val mRet = findMacroInfo("ACE_STOP_RETRACT")
        val action = _state.value.aceUnitStates.firstOrNull { it.index == unitIdx }?.action.orEmpty().lowercase()
        val targetMacro = when {
            action.contains("retract") && mRet != null -> mRet.name
            mFeed != null -> mFeed.name
            mRet != null -> mRet.name
            else -> "ACE_STOP_FEED"
        }
        val m = findMacroInfo(targetMacro)
        val parts = mutableListOf(targetMacro)
        if (m == null || m.params.any { it.name.equals("INDEX", true) || it.name.equals("SLOT", true) }) {
            val pSlot = pickMacroParamName(m, "INDEX", "INDEX", "SLOT")
            parts.add("$pSlot=$slotIdx")
        }
        buildAceUnitArg(m, unitIdx)?.let { parts.add(it) }
        sendGcode(parts.joinToString(" "))
    }

    fun aceParkToToolhead(unitIdx: Int, slotIdx: Int) {
        val m = findMacroInfo("ACE_PARK_TO_TOOLHEAD")
        if (m != null || _state.value.multiAce.hasParkMacro) {
            val pSlot = pickMacroParamName(m, "INDEX", "INDEX", "SLOT")
            val parts = mutableListOf("ACE_PARK_TO_TOOLHEAD", "$pSlot=$slotIdx")
            buildAceUnitArg(m, unitIdx)?.let { parts.add(it) }
            sendGcode(parts.joinToString(" "))
        } else {
            aceChangeTool(unitIdx * 4 + slotIdx)
        }
    }

    fun aceChangeTool(toolIdx: Int) {
        val m = findMacroInfo("ACE_CHANGE_TOOL")
        if (m != null || _state.value.multiAce.hasChangeToolMacro) {
            val pTool = pickMacroParamName(m, "TOOL", "TOOL", "INDEX", "T")
            sendGcode("ACE_CHANGE_TOOL $pTool=$toolIdx")
        } else {
            sendGcode("T$toolIdx")
        }
    }

    fun aceStartDryer(unitIdx: Int, temp: Int, durationMin: Int) {
        val m = findMacroInfo("ACE_START_DRYING")
        val pTemp = pickMacroParamName(m, "TEMP", "TEMP", "TEMPERATURE")
        val pDur = pickMacroParamName(m, "DURATION", "DURATION", "TIME")
        val parts = mutableListOf("ACE_START_DRYING", "$pTemp=$temp", "$pDur=$durationMin")
        buildAceUnitArg(m, unitIdx)?.let { parts.add(it) }
        sendGcode(parts.joinToString(" "))
    }

    fun aceStopDryer(unitIdx: Int) {
        val m = findMacroInfo("ACE_STOP_DRYING")
        val parts = mutableListOf("ACE_STOP_DRYING")
        buildAceUnitArg(m, unitIdx)?.let { parts.add(it) }
        sendGcode(parts.joinToString(" "))
    }

    fun aceSetFeedAssist(unitIdx: Int, slotIdx: Int, enable: Boolean) {
        val macroName = if (enable) "ACE_ENABLE_FEED_ASSIST" else "ACE_DISABLE_FEED_ASSIST"
        val m = findMacroInfo(macroName)
        val parts = mutableListOf(macroName)
        if (enable || (m != null && m.params.any { it.name.equals("INDEX", true) || it.name.equals("SLOT", true) })) {
            val pSlot = pickMacroParamName(m, "INDEX", "INDEX", "SLOT")
            parts.add("$pSlot=$slotIdx")
        }
        buildAceUnitArg(m, unitIdx)?.let { parts.add(it) }
        sendGcode(parts.joinToString(" "))
    }

    private fun subscribeObjects(
        extruderObjects: List<String>,
        aceObjects: List<String>,
        sensorObjects: List<String>,
        fanObjects: List<String>,
        lightObjects: List<String>,
        afcLaneObjects: List<String>,
        genericHeaterObjects: List<String>,
        breathObjects: List<String>,
        breathFilterPinObject: String,
        hasPrintTaskConfig: Boolean,
        hasFilamentDetect: Boolean,
        hasMotionReport: Boolean,
        hasFirmwareRetraction: Boolean,
        hasBedMesh: Boolean,
        hasSaveVariables: Boolean
    ) {
        val objects = JSONObject().apply {
            put(
                "toolhead",
                JSONArray(
                    listOf(
                        "extruder", "homed_axes", "axis_minimum", "axis_maximum", "position",
                        "max_velocity", "max_accel", "minimum_cruise_ratio", "max_accel_to_decel",
                        "square_corner_velocity"
                    )
                )
            )
            put("heater_bed", JSONArray(listOf("temperature", "target")))
            put("display_status", JSONArray(listOf("progress")))
            put("virtual_sdcard", JSONArray(listOf("progress")))
            put("exclude_object", JSONArray(listOf("objects", "excluded_objects", "current_object")))
            put("print_stats", JSONArray(listOf("state", "filename", "message", "print_duration", "filament_used", "info")))
            put("gcode_move", JSONArray(listOf("homing_origin", "speed_factor", "extrude_factor", "speed")))
            put("webhooks", JSONArray(listOf("state", "state_message")))
            if (hasMotionReport) {
                put("motion_report", JSONArray(listOf("live_velocity", "live_extruder_velocity", "live_position")))
            }
            if (hasFirmwareRetraction) {
                put(
                    "firmware_retraction",
                    JSONArray(listOf("retract_length", "retract_speed", "unretract_extra_length", "unretract_speed"))
                )
            }
            if (hasPrintTaskConfig) {
                put(
                    "print_task_config",
                    JSONArray(
                        listOf(
                            "filament_vendor", "filament_type", "filament_sub_type",
                            "filament_color", "filament_color_rgba",
                            "filament_official", "filament_edit", "filament_exist"
                        )
                    )
                )
            }
            if (hasFilamentDetect) {
                put("filament_detect", JSONArray(listOf("info", "state")))
            }
            afcLaneObjects.forEach { lane ->
                put(
                    lane,
                    JSONArray(listOf("lane", "extruder", "map", "material", "filament_name", "color", "load", "tool_loaded", "prep"))
                )
            }
            extruderObjects.forEach { ext ->
                put(ext, JSONArray(listOf("temperature", "target", "pressure_advance", "smooth_time")))
            }
            aceObjects.forEach { ace -> put(ace, JSONObject.NULL) }
            genericHeaterObjects.forEach { gh ->
                put(gh, JSONArray(listOf("temperature", "target", "power")))
            }
            breathObjects.forEach { bo ->
                put(bo, JSONObject.NULL)
            }
            if (breathFilterPinObject.isNotBlank()) {
                put(breathFilterPinObject, JSONArray(listOf("value")))
            }
            val mergedSubFields = linkedMapOf<String, MutableSet<String>>()
            sensorObjects.forEach { sensor ->
                mergedSubFields.getOrPut(sensor) { linkedSetOf() }.add("temperature")
            }
            fanObjects.forEach { fan ->
                mergedSubFields.getOrPut(fan) { linkedSetOf() }.addAll(listOf("speed", "rpm"))
            }
            mergedSubFields.forEach { (objName, fields) ->
                put(objName, JSONArray(fields.toList()))
            }
            lightObjects.forEach { light ->
                val field = if (light.startsWith("output_pin ")) "value" else "color_data"
                put(light, JSONArray(listOf(field)))
            }
            if (hasBedMesh) {
                put("bed_mesh", JSONArray(listOf("profile_name", "mesh_min", "mesh_max", "probed_matrix", "mesh_matrix", "profiles")))
            }
            if (hasSaveVariables) {
                put("save_variables", JSONArray(listOf("variables")))
            }
        }
        sendRpc("printer.objects.subscribe", JSONObject().put("objects", objects))
        tempStoreReqId = sendRpc("server.temperature_store")
    }

    private fun handleMessage(text: String) {
        try {
            val json = JSONObject(text)
            val id = json.optInt("id", -1)
            val method = json.optString("method", "")

            if (method == "notify_gcode_response") {
                val params = json.optJSONArray("params")
                if (params != null) {
                    for (i in 0 until params.length()) {
                        appendConsole(params.optString(i, ""), isCommand = false)
                    }
                }
                return
            }

            if (method == "notify_webcams_changed") {
                val pArr = json.optJSONArray("params")
                val firstObj = pArr?.optJSONObject(0)
                val directCams = parseWebcamsArray(firstObj?.optJSONArray("webcams"), "moonraker-notify")
                if (directCams.isNotEmpty()) {
                    _state.value = _state.value.copy(webcams = directCams)
                } else {
                    webcamsReqId = sendRpc("server.webcams.list")
                }
                return
            }

            if (id == webcamsReqId) {
                val cams = if (json.has("result")) {
                    parseWebcamsArray(json.getJSONObject("result").optJSONArray("webcams"), "moonraker")
                } else {
                    emptyList()
                }
                if (cams.isNotEmpty()) {
                    _state.value = _state.value.copy(webcams = cams)
                } else {
                    _state.value = _state.value.copy(webcams = emptyList())
                    discoverWebcamsFallbackAsync(lastHostAndPort)
                }
                return
            }

            if (id == laneDataReqId && json.has("result")) {
                val valueObj = json.getJSONObject("result").optJSONObject("value")
                if (valueObj != null) {
                    val keys = valueObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val entry = valueObj.optJSONObject(key) ?: continue
                        val idx = key.removePrefix("T").toIntOrNull()
                            ?: entry.optString("lane", "").toIntOrNull()
                            ?: continue
                        val mat = entry.optString("material", "").trim()
                        val nozzleTemp = entry.optInt("nozzle_temp", 0)
                        if (mat.isNotBlank() && nozzleTemp in 150..350) {
                            laneDataTemps[idx] = mat to nozzleTemp
                        }
                    }
                    _state.update { cur ->
                        val updated = cur.toolheads.map { t ->
                            val ld = laneDataTemps[t.index]
                            if (ld != null && !t.filamentOfficial &&
                                (t.filamentMaterial.isNullOrBlank() || t.filamentMaterial.equals(ld.first, ignoreCase = true))
                            ) {
                                t.copy(filamentTemp = ld.second)
                            } else t
                        }
                        cur.copy(toolheads = updated)
                    }
                }
                return
            }

            if (id == gcodeHelpReqId && json.has("result")) {
                val helpObj = json.optJSONObject("result")
                if (helpObj != null) {
                    val map = linkedMapOf<String, String>()
                    val keys = helpObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        map[k] = helpObj.optString(k, "")
                    }
                    _state.update { it.copy(gcodeHelp = map) }
                }
                return
            }

            if (id == configQueryReqId && json.has("result")) {
                val settings = json.optJSONObject("result")
                    ?.optJSONObject("status")
                    ?.optJSONObject("configfile")
                    ?.optJSONObject("settings")
                if (settings != null) {
                    val hasProbeCfg = settings.has("probe") || settings.has("bltouch") ||
                        settings.has("beacon") || settings.has("scanner") || settings.has("eddy")
                    val hasZTiltCfg = settings.has("z_tilt")
                    val hasQglCfg = settings.has("quad_gantry_level")
                    val shaperObj = settings.optJSONObject("input_shaper")
                    val hasShaper = shaperObj != null
                    val sxType = shaperObj?.optString("shaper_type_x", shaperObj.optString("shaper_type", "")).orEmpty()
                    val sxFreq = shaperObj?.optDouble("shaper_freq_x", 0.0) ?: 0.0
                    val syType = shaperObj?.optString("shaper_type_y", shaperObj.optString("shaper_type", "")).orEmpty()
                    val syFreq = shaperObj?.optDouble("shaper_freq_y", 0.0) ?: 0.0

                    _state.update { cur ->
                        val updatedMacros = cur.macroInfos.map { info ->
                            val macroCfg = settings.optJSONObject("gcode_macro ${info.name.lowercase()}")
                            val gcodeBody = macroCfg?.optString("gcode", "").orEmpty()
                            if (gcodeBody.isBlank()) info
                            else {
                                val parsedParams = linkedMapOf<String, String>()
                                macroParamRegex.findAll(gcodeBody).forEach { m ->
                                    val pName = m.groupValues[1].trim()
                                    val rawDef = m.groupValues.getOrNull(2)?.trim().orEmpty()
                                        .removeSurrounding("'")
                                        .removeSurrounding("\"")
                                    if (pName.isNotBlank() && !parsedParams.containsKey(pName)) {
                                        parsedParams[pName] = rawDef
                                    } else if (pName.isNotBlank() && parsedParams[pName].isNullOrEmpty() && rawDef.isNotEmpty()) {
                                        parsedParams[pName] = rawDef
                                    }
                                }
                                info.copy(params = parsedParams.map { (k, v) -> MacroParam(k, v) })
                            }
                        }
                        cur.copy(
                            macroInfos = updatedMacros,
                            hasProbe = cur.hasProbe || hasProbeCfg,
                            hasZTilt = cur.hasZTilt || hasZTiltCfg,
                            hasQuadGantryLevel = cur.hasQuadGantryLevel || hasQglCfg,
                            hasInputShaper = hasShaper,
                            shaperTypeX = sxType,
                            shaperFreqX = sxFreq,
                            shaperTypeY = syType,
                            shaperFreqY = syFreq
                        )
                    }
                }
                return
            }

            if (id == listObjectsReqId && json.has("result")) {
                val arr = json.getJSONObject("result").optJSONArray("objects") ?: return
                val foundExtruders = mutableListOf<String>()
                val foundAce = mutableListOf<String>()
                val foundMacros = mutableListOf<String>()
                val foundAllMacroNames = mutableListOf<String>()
                val foundSensors = mutableListOf<String>()
                val foundFans = mutableListOf<String>()
                val foundLights = mutableListOf<String>()
                val foundAfcLanes = mutableListOf<String>()
                val foundMcus = mutableListOf<String>()
                val foundGenericHeaters = mutableListOf<String>()
                val foundBreathObjects = mutableListOf<String>()
                val foundBreathFilterPins = mutableListOf<String>()
                var hasMotionReport = false
                var hasFirmwareRetraction = false
                var hasPrintTaskConfig = false
                var hasFilamentDetect = false
                var hasBedMesh = false
                var hasProbeObj = false
                var hasZTiltObj = false
                var hasQglObj = false
                var hasSetMaterialMacro = false
                var hasSetColorMacro = false
                var hasM141 = false
                var hasM191 = false
                var hasBreathReset = false
                var hasSaveVariables = false

                for (i in 0 until arr.length()) {
                    val name = arr.optString(i, "")
                    when {
                        name == "motion_report" -> hasMotionReport = true
                        name == "firmware_retraction" -> hasFirmwareRetraction = true
                        name == "print_task_config" -> hasPrintTaskConfig = true
                        name == "filament_detect" -> hasFilamentDetect = true
                        name == "bed_mesh" -> hasBedMesh = true
                        name == "z_tilt" -> hasZTiltObj = true
                        name == "quad_gantry_level" -> hasQglObj = true
                        name == "save_variables" -> hasSaveVariables = true
                        name == "probe" || name == "bltouch" || name.startsWith("probe ") -> hasProbeObj = true
                        name == "mcu" || name.startsWith("mcu ") -> foundMcus.add(name)
                        name.startsWith("AFC_lane ") -> foundAfcLanes.add(name)
                        name == "extruder" || name.matches(Regex("^extruder\\d+$")) -> foundExtruders.add(name)
                        name == "ace" || name.startsWith("ace ") || name.startsWith("ace_") || name == "filament_hub" -> foundAce.add(name)
                        name.startsWith("heater_generic ") -> foundGenericHeaters.add(name)
                        name == "dragonbreath" || name.startsWith("dragonbreath ") ||
                            name == "panda_breath" || name.startsWith("panda_breath ") -> foundBreathObjects.add(name)
                        name.startsWith("gcode_macro ") -> {
                            val m = name.removePrefix("gcode_macro ")
                            if (m.equals("SET_MATERIAL", ignoreCase = true)) hasSetMaterialMacro = true
                            if (m.equals("SET_COLOR", ignoreCase = true)) hasSetColorMacro = true
                            if (m.equals("M141", ignoreCase = true)) hasM141 = true
                            if (m.equals("M191", ignoreCase = true)) hasM191 = true
                            if (m.equals("DRAGONBREATH_RESET", ignoreCase = true) ||
                                m.equals("PANDA_BREATH_RESET", ignoreCase = true)
                            ) hasBreathReset = true
                            foundAllMacroNames.add(m)
                            if (!m.startsWith("_")) foundMacros.add(m)
                        }
                        name.startsWith("temperature_sensor ") -> foundSensors.add(name)
                        name.startsWith("temperature_fan ") -> {
                            foundSensors.add(name)
                            foundFans.add(name)
                        }
                        name == "fan" ||
                            name.startsWith("fan_generic ") ||
                            name.startsWith("heater_fan ") ||
                            name.startsWith("controller_fan ") -> foundFans.add(name)
                        name.startsWith("led ") || name.startsWith("neopixel ") || name.startsWith("dotstar ") -> {
                            foundLights.add(name)
                        }
                        name.startsWith("output_pin ") -> {
                            val low = name.lowercase()
                            if (low.contains("light") || low.contains("led") || low.contains("lamp") || low.contains("case")) {
                                foundLights.add(name)
                            } else if (low.contains("dragonbreath") || low.contains("panda_breath") || low == "output_pin filter") {
                                foundBreathFilterPins.add(name)
                            }
                        }
                    }
                }

                val sortedAfcLanes = foundAfcLanes.sorted()
                afcLaneNames = sortedAfcLanes
                mcuObjectNames = foundMcus.sorted().ifEmpty { listOf("mcu") }
                breathObjectName = foundBreathObjects.firstOrNull { it == "dragonbreath" }
                    ?: foundBreathObjects.firstOrNull { it == "panda_breath" }
                    ?: foundBreathObjects.firstOrNull().orEmpty()
                val breathFilterPin = foundBreathFilterPins.firstOrNull {
                    it.equals("output_pin dragonbreath_filter", ignoreCase = true)
                } ?: foundBreathFilterPins.firstOrNull().orEmpty()
                breathFilterPinObjectName = breathFilterPin

                val genericHeaters = foundGenericHeaters.sorted().map { objName ->
                    val heaterName = objName.removePrefix("heater_generic ").trim()
                    val low = heaterName.lowercase()
                    val isBreath = low.contains("dragonbreath") || low.contains("panda_breath") || low.contains("breath")
                    val nice = when {
                        low == "dragonbreath" -> "DragonBreath"
                        low == "panda_breath" -> "Panda Breath"
                        else -> heaterName.replace("_", " ").replaceFirstChar { it.uppercase() }
                    }
                    ChamberHeaterState(
                        objectName = objName,
                        heaterName = heaterName,
                        label = nice,
                        isBreath = isBreath
                    )
                }
                val breathSuffix = breathObjectName.substringAfter(" ", "").trim()
                val primaryBreathHeater = genericHeaters.firstOrNull {
                    breathSuffix.isNotBlank() && it.heaterName.equals(breathSuffix, ignoreCase = true)
                } ?: genericHeaters.firstOrNull { it.isBreath }
                    ?: genericHeaters.firstOrNull { it.heaterName.contains("chamber", true) || it.heaterName.contains("enclosure", true) }
                val hasBreathMacro = foundAllMacroNames.any {
                    it.contains("DRAGONBREATH", ignoreCase = true) || it.contains("PANDA_BREATH", ignoreCase = true)
                }
                val hasDragonBreathObj = foundBreathObjects.any { it == "dragonbreath" || it.startsWith("dragonbreath ") }
                val breathDetected = foundBreathObjects.isNotEmpty() || genericHeaters.any { it.isBreath } || hasBreathMacro || breathFilterPin.isNotBlank()
                val breathBackend = when {
                    hasDragonBreathObj || primaryBreathHeater?.heaterName?.contains("dragonbreath", true) == true || breathFilterPin.contains("dragonbreath", true) -> "DragonBreath"
                    breathObjectName.startsWith("panda_breath", true) || primaryBreathHeater?.heaterName?.contains("panda_breath", true) == true -> "Panda Breath"
                    breathDetected -> "Panda Breath"
                    else -> ""
                }

                val lights = foundLights.sorted().map { objName ->
                    val isPin = objName.startsWith("output_pin ")
                    val nice = objName.substringAfter(" ").replace("_", " ").replaceFirstChar { it.uppercase() }
                    LightState(objectName = objName, label = nice, isOutputPin = isPin)
                }

                val sortedExtruders = foundExtruders.sortedBy {
                    if (it == "extruder") 0 else it.removePrefix("extruder").toIntOrNull() ?: 99
                }
                val toolheads = sortedExtruders.mapIndexed { idx, objName ->
                    ToolheadState(index = idx, objectName = objName, label = "T$idx")
                }
                val sensors = foundSensors.sorted().map { objName ->
                    val nice = objName.substringAfter(" ").replace("_", " ").replaceFirstChar { it.uppercase() }
                    SensorState(objectName = objName, label = nice)
                }
                val fans = foundFans.sortedWith(
                    compareBy<String>(
                        { !(it == "fan" || it.startsWith("fan_generic ")) },
                        { it != "fan" },
                        { it }
                    )
                ).map { objName ->
                    val isGen = objName.startsWith("fan_generic ")
                    val controllable = objName == "fan" || isGen
                    val nice = if (objName == "fan") {
                        "Part Cooling"
                    } else {
                        objName.substringAfter(" ").replace("_", " ").replaceFirstChar { it.uppercase() }
                    }
                    FanState(
                        objectName = objName,
                        label = nice,
                        isGeneric = isGen,
                        controllable = controllable
                    )
                }
                val sortedAce = foundAce.sorted()
                aceObjectNames = sortedAce
                val hasAnyAceMacro = foundAllMacroNames.any { it.startsWith("ACE_", ignoreCase = true) }
                val hasAceChangeTool = foundAllMacroNames.any { it.equals("ACE_CHANGE_TOOL", ignoreCase = true) }
                val hasAceFeedAssist = foundAllMacroNames.any {
                    it.equals("ACE_ENABLE_FEED_ASSIST", ignoreCase = true) ||
                        it.equals("ACE_DISABLE_FEED_ASSIST", ignoreCase = true)
                }
                val hasAceDryer = foundAllMacroNames.any {
                    it.equals("ACE_START_DRYING", ignoreCase = true) ||
                        it.equals("ACE_STOP_DRYING", ignoreCase = true)
                }
                val hasAcePark = foundAllMacroNames.any { it.equals("ACE_PARK_TO_TOOLHEAD", ignoreCase = true) }
                val hasAceFeed = foundAllMacroNames.any { it.equals("ACE_FEED", ignoreCase = true) }
                val hasAceRetract = foundAllMacroNames.any { it.equals("ACE_RETRACT", ignoreCase = true) }

                _state.update { cur ->
                    val existingParamMap = cur.macroInfos.associateBy({ it.name }, { it.params })
                    val builtMacros = foundAllMacroNames.sorted().map { mName ->
                        MacroInfo(
                            name = mName,
                            isHidden = mName.startsWith("_"),
                            params = existingParamMap[mName] ?: emptyList()
                        )
                    }
                    cur.copy(
                        toolheads = toolheads.ifEmpty { listOf(ToolheadState(0, "extruder", "T0")) },
                        aceUnits = sortedAce,
                        aceUnitStates = sortedAce.mapIndexed { idx, objName ->
                            val parsedIdx = Regex("""(\d+)$""").find(objName)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: idx
                            val nice = if (objName == "ace" || objName == "filament_hub") "ACE" else "ACE #${parsedIdx + 1}"
                            AceUnitState(index = parsedIdx, objectName = objName, label = nice)
                        },
                        multiAce = MultiAceOrchestrationState(
                            detected = sortedAce.isNotEmpty() || hasAnyAceMacro,
                            hasChangeToolMacro = hasAceChangeTool,
                            hasFeedAssistMacro = hasAceFeedAssist,
                            hasDryerMacro = hasAceDryer,
                            hasParkMacro = hasAcePark,
                            hasFeedMacro = hasAceFeed,
                            hasRetractMacro = hasAceRetract
                        ),
                        sensors = sensors,
                        fans = fans,
                        lights = lights,
                        genericHeaters = genericHeaters,
                        pandaBreath = PandaBreathState(
                            detected = breathDetected,
                            backend = breathBackend,
                            objectName = breathObjectName,
                            heaterObjectName = primaryBreathHeater?.objectName.orEmpty(),
                            heaterName = primaryBreathHeater?.heaterName.orEmpty(),
                            filterPinObjectName = breathFilterPin,
                            hasResetCommand = hasBreathReset || hasDragonBreathObj,
                            hasM141 = hasM141 || hasDragonBreathObj,
                            hasM191 = hasM191 || hasDragonBreathObj
                        ),
                        macros = foundMacros.sorted(),
                        macroInfos = builtMacros,
                        hasBedMesh = hasBedMesh,
                        hasProbe = cur.hasProbe || hasProbeObj,
                        hasZTilt = cur.hasZTilt || hasZTiltObj,
                        hasQuadGantryLevel = cur.hasQuadGantryLevel || hasQglObj,
                        hasFirmwareRetraction = hasFirmwareRetraction,
                        supportsPrinterFilamentConfig = hasSetMaterialMacro && hasSetColorMacro
                    )
                }
                subscribeObjects(
                    extruderObjects = sortedExtruders.ifEmpty { listOf("extruder") },
                    aceObjects = sortedAce,
                    sensorObjects = foundSensors,
                    fanObjects = foundFans,
                    lightObjects = foundLights,
                    afcLaneObjects = sortedAfcLanes,
                    genericHeaterObjects = foundGenericHeaters.sorted(),
                    breathObjects = foundBreathObjects,
                    breathFilterPinObject = breathFilterPin,
                    hasPrintTaskConfig = hasPrintTaskConfig,
                    hasFilamentDetect = hasFilamentDetect,
                    hasMotionReport = hasMotionReport,
                    hasFirmwareRetraction = hasFirmwareRetraction,
                    hasBedMesh = hasBedMesh,
                    hasSaveVariables = hasSaveVariables && (sortedAce.isNotEmpty() || hasAnyAceMacro)
                )
                if (sortedAce.isNotEmpty() || hasAnyAceMacro) {
                    fetchAceRestFallbackAsync(lastHostAndPort)
                }
                return
            }

            if (id == tempStoreReqId && json.has("result")) {
                val result = json.getJSONObject("result")
                val bedTemps = result.optJSONObject("heater_bed")?.optJSONArray("temperatures")
                val toolArrays = _state.value.toolheads.map { tool ->
                    result.optJSONObject(tool.objectName)?.optJSONArray("temperatures")
                }
                val sensorArrays = _state.value.sensors.map { sensor ->
                    result.optJSONObject(sensor.objectName)?.optJSONArray("temperatures")
                }
                val totalPoints = maxOf(
                    bedTemps?.length() ?: 0,
                    toolArrays.maxOfOrNull { it?.length() ?: 0 } ?: 0,
                    sensorArrays.maxOfOrNull { it?.length() ?: 0 } ?: 0
                )
                if (totalPoints > 0) {
                    val startIdx = (totalPoints - 120).coerceAtLeast(0)
                    val history = mutableListOf<TempSample>()
                    for (i in startIdx until totalPoints) {
                        val b = bedTemps?.optDouble(i, 0.0)?.toFloat() ?: 0f
                        val ts = toolArrays.map { it?.optDouble(i, 0.0)?.toFloat() ?: 0f }
                        val ss = sensorArrays.map { it?.optDouble(i, 0.0)?.toFloat() ?: 0f }
                        history.add(TempSample(b, ts, ss))
                    }
                    _state.value = _state.value.copy(tempHistory = history)
                }
                return
            }

            if (json.has("result")) {
                json.getJSONObject("result").optJSONObject("status")?.let { applyStatusUpdate(it) }
            } else if (method == "notify_status_update") {
                val params = json.optJSONArray("params")
                if (params != null && params.length() > 0) {
                    params.optJSONObject(0)?.let { applyStatusUpdate(it) }
                }
            }
        } catch (_: Exception) { }
    }

    private fun applyStatusUpdate(status: JSONObject) {
        var current = _state.value

        status.optJSONObject("webhooks")?.let { wh ->
            current = current.copy(
                klippyState = wh.optString("state", current.klippyState),
                klippyMessage = wh.optString("state_message", current.klippyMessage)
            )
        }

        status.optJSONObject("toolhead")?.let { th ->
            val minArr = th.optJSONArray("axis_minimum")
            val maxArr = th.optJSONArray("axis_maximum")
            val posArr = th.optJSONArray("position")
            val newCruise = if (th.has("minimum_cruise_ratio") && !th.isNull("minimum_cruise_ratio")) {
                th.optDouble("minimum_cruise_ratio")
            } else current.minCruiseRatio
            val newAccelToDecel = if (th.has("max_accel_to_decel") && !th.isNull("max_accel_to_decel")) {
                th.optDouble("max_accel_to_decel")
            } else current.maxAccelToDecel

            current = current.copy(
                activeExtruder = th.optString("extruder", current.activeExtruder),
                homedAxes = th.optString("homed_axes", current.homedAxes),
                bedMinX = minArr?.optDouble(0, current.bedMinX.toDouble())?.toFloat() ?: current.bedMinX,
                bedMinY = minArr?.optDouble(1, current.bedMinY.toDouble())?.toFloat() ?: current.bedMinY,
                bedMaxX = maxArr?.optDouble(0, current.bedMaxX.toDouble())?.toFloat() ?: current.bedMaxX,
                bedMaxY = maxArr?.optDouble(1, current.bedMaxY.toDouble())?.toFloat() ?: current.bedMaxY,
                toolheadX = posArr?.optDouble(0)?.toFloat() ?: current.toolheadX,
                toolheadY = posArr?.optDouble(1)?.toFloat() ?: current.toolheadY,
                toolheadZ = posArr?.optDouble(2)?.toFloat() ?: current.toolheadZ,
                maxVelocity = if (th.has("max_velocity")) th.optDouble("max_velocity", current.maxVelocity) else current.maxVelocity,
                maxAccel = if (th.has("max_accel")) th.optDouble("max_accel", current.maxAccel) else current.maxAccel,
                minCruiseRatio = newCruise,
                maxAccelToDecel = newAccelToDecel,
                squareCornerVelocity = if (th.has("square_corner_velocity")) {
                    th.optDouble("square_corner_velocity", current.squareCornerVelocity)
                } else current.squareCornerVelocity
            )
        }

        status.optJSONObject("motion_report")?.let { mr ->
            val livePos = mr.optJSONArray("live_position")
            current = current.copy(
                liveVelocity = if (mr.has("live_velocity")) mr.optDouble("live_velocity", current.liveVelocity) else current.liveVelocity,
                liveExtruderVelocity = if (mr.has("live_extruder_velocity")) {
                    mr.optDouble("live_extruder_velocity", current.liveExtruderVelocity)
                } else current.liveExtruderVelocity,
                toolheadZ = if (livePos != null && livePos.length() >= 3) livePos.optDouble(2).toFloat() else current.toolheadZ
            )
        }

        status.optJSONObject("firmware_retraction")?.let { fr ->
            current = current.copy(
                hasFirmwareRetraction = true,
                retractLength = if (fr.has("retract_length")) fr.optDouble("retract_length", current.retractLength) else current.retractLength,
                retractSpeed = if (fr.has("retract_speed")) fr.optDouble("retract_speed", current.retractSpeed) else current.retractSpeed,
                unretractExtraLength = if (fr.has("unretract_extra_length")) fr.optDouble("unretract_extra_length", current.unretractExtraLength) else current.unretractExtraLength,
                unretractSpeed = if (fr.has("unretract_speed")) fr.optDouble("unretract_speed", current.unretractSpeed) else current.unretractSpeed
            )
        }

        status.optJSONObject("display_status")?.let { ds ->
            if (ds.has("progress")) {
                current = current.copy(progress = ds.optDouble("progress", current.progress.toDouble()).toFloat())
            }
        }

        status.optJSONObject("virtual_sdcard")?.let { vsd ->
            if (vsd.has("progress")) {
                val vsdProg = vsd.optDouble("progress", 0.0).toFloat()
                if (vsdProg > 0f || current.progress == 0f) {
                    current = current.copy(progress = vsdProg)
                }
            }
        }

        status.optJSONObject("heater_bed")?.let { bed ->
            current = current.copy(
                bedTemp = bed.optDouble("temperature", current.bedTemp),
                bedTarget = bed.optDouble("target", current.bedTarget)
            )
        }

        val ptc = status.optJSONObject("print_task_config")
        val fdInfo = status.optJSONObject("filament_detect")?.optJSONArray("info")
        val afcLanesInStatus = mutableMapOf<Int, JSONObject>()
        val statusKeys = status.keys()
        while (statusKeys.hasNext()) {
            val k = statusKeys.next()
            if (k.startsWith("AFC_lane ")) {
                val laneObj = status.optJSONObject(k) ?: continue
                val laneIdx = if (laneObj.has("lane")) {
                    laneObj.optInt("lane", -1)
                } else {
                    k.removePrefix("AFC_lane ").removePrefix("E").toIntOrNull() ?: -1
                }
                if (laneIdx >= 0) afcLanesInStatus[laneIdx] = laneObj
            }
        }

        val updatedTools = current.toolheads.map { tool ->
            val tJson = status.optJSONObject(tool.objectName)
            val nextTool = if (tJson != null) {
                tool.copy(
                    temp = tJson.optDouble("temperature", tool.temp),
                    target = tJson.optDouble("target", tool.target),
                    pressureAdvance = if (tJson.has("pressure_advance")) {
                        tJson.optDouble("pressure_advance", tool.pressureAdvance)
                    } else tool.pressureAdvance,
                    smoothTime = if (tJson.has("smooth_time")) {
                        tJson.optDouble("smooth_time", tool.smoothTime)
                    } else tool.smoothTime
                )
            } else tool

            var mat = nextTool.filamentMaterial
            var sub = nextTool.filamentSubType
            var vendor = nextTool.filamentVendor
            var colorHex = nextTool.filamentColorHex
            var filTemp = nextTool.filamentTemp
            var loaded = nextTool.filamentLoaded
            var official = nextTool.filamentOfficial
            var editable = nextTool.filamentEditable

            afcLanesInStatus[tool.index]?.let { lJson ->
                if (lJson.has("material")) {
                    val m = lJson.optString("material", "").trim()
                    if (m.isNotBlank() && !m.equals("NONE", ignoreCase = true)) mat = m
                }
                if (lJson.has("color")) {
                    parseHexColorLong(lJson.optString("color", ""))?.let { colorHex = it }
                }
                if (lJson.has("tool_loaded") || lJson.has("load")) {
                    loaded = lJson.optBoolean("tool_loaded", lJson.optBoolean("load", loaded ?: false))
                }
            }

            ptc?.let { pObj ->
                pObj.optJSONArray("filament_exist")?.let { arr ->
                    if (tool.index < arr.length()) loaded = arr.optBoolean(tool.index, loaded ?: true)
                }
                pObj.optJSONArray("filament_type")?.let { arr ->
                    if (tool.index < arr.length()) {
                        val m = arr.optString(tool.index, "").trim()
                        if (m.isNotBlank() && !m.equals("NONE", ignoreCase = true)) mat = m
                    }
                }
                pObj.optJSONArray("filament_sub_type")?.let { arr ->
                    if (tool.index < arr.length()) {
                        val st = arr.optString(tool.index, "").trim()
                        if (st.isNotBlank() && !st.equals("NONE", ignoreCase = true)) sub = st
                    }
                }
                pObj.optJSONArray("filament_vendor")?.let { arr ->
                    if (tool.index < arr.length()) {
                        val v = arr.optString(tool.index, "").trim()
                        if (v.isNotBlank() && !v.equals("NONE", ignoreCase = true)) vendor = v
                    }
                }
                var parsedPtcColor: Long? = null
                pObj.optJSONArray("filament_color_rgba")?.let { arr ->
                    if (tool.index < arr.length()) {
                        parsedPtcColor = parseRgbaColorLong(arr.optString(tool.index, ""))
                    }
                }
                if (parsedPtcColor == null) {
                    pObj.optJSONArray("filament_color")?.let { arr ->
                        if (tool.index < arr.length()) {
                            val argb = arr.optLong(tool.index, -1L)
                            if (argb >= 0L) parsedPtcColor = (argb or 0xFF000000L) and 0xFFFFFFFFL
                        }
                    }
                }
                if (parsedPtcColor != null) colorHex = parsedPtcColor
                pObj.optJSONArray("filament_official")?.let { arr ->
                    if (tool.index < arr.length()) official = arr.optBoolean(tool.index, official)
                }
                pObj.optJSONArray("filament_edit")?.let { arr ->
                    if (tool.index < arr.length()) editable = arr.optBoolean(tool.index, editable)
                }
            }

            if (fdInfo != null && tool.index < fdInfo.length()) {
                fdInfo.optJSONObject(tool.index)?.let { d ->
                    val mainType = d.optString("MAIN_TYPE", "").trim()
                    val isOff = d.optBoolean("OFFICIAL", false)
                    if (mainType.isNotBlank() && !mainType.equals("NONE", ignoreCase = true)) {
                        if (isOff || mat.isNullOrBlank()) mat = mainType
                        val subT = d.optString("SUB_TYPE", "").trim()
                        if (subT.isNotBlank() && !subT.equals("NONE", ignoreCase = true) && (isOff || sub.isNullOrBlank())) sub = subT
                        val vend = d.optString("VENDOR", "").trim()
                        if (vend.isNotBlank() && !vend.equals("NONE", ignoreCase = true) && (isOff || vendor.isNullOrBlank())) vendor = vend
                        val otherT = d.optInt("OTHER_LAYER_TEMP", 0)
                        val firstT = d.optInt("FIRST_LAYER_TEMP", 0)
                        val minT = d.optInt("HOTEND_MIN_TEMP", 0)
                        val maxT = d.optInt("HOTEND_MAX_TEMP", 0)
                        val rfidTemp = when {
                            otherT in 150..350 -> otherT
                            firstT in 150..350 -> firstT
                            minT in 150..350 && maxT in 150..350 -> (minT + maxT) / 2
                            maxT in 150..350 -> maxT
                            else -> null
                        }
                        if (rfidTemp != null) filTemp = rfidTemp
                        val argb = d.optLong("ARGB_COLOR", -1L)
                        if (colorHex == null && argb > 0L && argb != 0xFFFFFFFFL) {
                            colorHex = (argb or 0xFF000000L) and 0xFFFFFFFFL
                        }
                    }
                }
            }

            if (!mat.isNullOrBlank() && (filTemp == null || !mat.equals(nextTool.filamentMaterial, ignoreCase = true))) {
                val ld = laneDataTemps[tool.index]
                filTemp = if (ld != null && ld.first.equals(mat, ignoreCase = true)) {
                    ld.second
                } else {
                    defaultTempForMaterial(mat)
                }
            }

            nextTool.copy(
                filamentMaterial = mat,
                filamentSubType = sub,
                filamentVendor = vendor,
                filamentColorHex = colorHex,
                filamentTemp = filTemp,
                filamentLoaded = loaded,
                filamentOfficial = official,
                filamentEditable = editable
            )
        }
        val activeTool = updatedTools.firstOrNull { it.objectName == current.activeExtruder } ?: updatedTools.firstOrNull()
        current = current.copy(
            toolheads = updatedTools,
            pressureAdvance = activeTool?.pressureAdvance ?: current.pressureAdvance,
            smoothTime = activeTool?.smoothTime ?: current.smoothTime
        )

        if (current.sensors.isNotEmpty()) {
            val updatedSensors = current.sensors.map { sensor ->
                val sJson = status.optJSONObject(sensor.objectName)
                if (sJson != null) sensor.copy(temp = sJson.optDouble("temperature", sensor.temp)) else sensor
            }
            current = current.copy(sensors = updatedSensors)
        }

        if (current.genericHeaters.isNotEmpty()) {
            val updatedHeaters = current.genericHeaters.map { gh ->
                val hJson = status.optJSONObject(gh.objectName)
                if (hJson != null) {
                    gh.copy(
                        temp = if (hJson.has("temperature")) hJson.optDouble("temperature", gh.temp) else gh.temp,
                        target = if (hJson.has("target")) hJson.optDouble("target", gh.target) else gh.target,
                        power = if (hJson.has("power")) hJson.optDouble("power", gh.power) else gh.power
                    )
                } else gh
            }
            current = current.copy(genericHeaters = updatedHeaters)
        }

        run {
            var pb = current.pandaBreath
            val bKey = breathObjectName.takeIf { it.isNotBlank() }
                ?: listOf("dragonbreath", "panda_breath").firstOrNull { status.has(it) }
            val bObj = if (bKey != null) status.optJSONObject(bKey) else null
            if (bObj != null) {
                fun optD(vararg keys: String): Double? {
                    for (k in keys) {
                        if (bObj.has(k) && !bObj.isNull(k)) {
                            val v = bObj.optDouble(k, Double.NaN)
                            if (!v.isNaN()) return v
                        }
                    }
                    return null
                }
                val remainMin = when {
                    bObj.has("drying_remaining_min") && !bObj.isNull("drying_remaining_min") -> bObj.optInt("drying_remaining_min", pb.dryingRemainMin)
                    bObj.has("remaining_seconds") && !bObj.isNull("remaining_seconds") -> (bObj.optInt("remaining_seconds", 0) + 59) / 60
                    else -> pb.dryingRemainMin
                }
                val parsedTarget = optD("device_target")?.takeIf { it > 0.0 }
                    ?: optD("target_temp", "set_temp", "target", "device_target")
                val parsedMode = when {
                    bObj.has("mode") && !bObj.isNull("mode") -> bObj.optString("mode", pb.mode)
                    bObj.has("work_mode") && !bObj.isNull("work_mode") -> {
                        when (val wm = bObj.opt("work_mode")) {
                            is Number -> when (wm.toInt()) {
                                1 -> "auto"
                                2 -> "manual"
                                3 -> "drying"
                                else -> wm.toInt().toString()
                            }
                            else -> wm?.toString()?.trim().orEmpty().ifBlank { pb.mode }
                        }
                    }
                    else -> pb.mode
                }
                val parsedDemand = when (val rawDemand = bObj.opt("heater_demand")) {
                    is Number -> rawDemand.toDouble()
                    is Boolean -> if (rawDemand) 100.0 else 0.0
                    else -> pb.heaterDemand
                }
                val parsedDrying = when {
                    bObj.has("drying_running") && !bObj.isNull("drying_running") -> bObj.optBoolean("drying_running", pb.dryingRunning)
                    bObj.has("filament_drying_active") && !bObj.isNull("filament_drying_active") -> bObj.optBoolean("filament_drying_active", pb.dryingRunning)
                    else -> pb.dryingRunning
                }
                val nextChamberStatus = if (bObj.has("chamber_status") && !bObj.isNull("chamber_status")) bObj.optString("chamber_status", pb.chamberStatus) else pb.chamberStatus
                val nextPtcStatus = if (bObj.has("ptc_status") && !bObj.isNull("ptc_status")) bObj.optString("ptc_status", pb.ptcStatus) else pb.ptcStatus
                val rawPtcTemp = optD("ptc_temp", "heater_temp")
                val nextPtcTemp = if (rawPtcTemp != null && !(nextPtcStatus.equals("uninit", ignoreCase = true) && rawPtcTemp == 0.0)) rawPtcTemp else pb.ptcTemp

                pb = pb.copy(
                    detected = true,
                    objectName = bKey ?: pb.objectName,
                    connected = if (bObj.has("connected")) bObj.optBoolean("connected", pb.connected) else pb.connected,
                    heating = when {
                        bObj.has("heating") -> bObj.optBoolean("heating", pb.heating)
                        bObj.has("work_on") -> bObj.optBoolean("work_on", pb.heating)
                        else -> pb.heating
                    },
                    fault = if (bObj.has("fault")) bObj.optBoolean("fault", pb.fault) else pb.fault,
                    inhibited = if (bObj.has("inhibited")) bObj.optBoolean("inhibited", pb.inhibited) else pb.inhibited,
                    faultReason = if (bObj.has("fault_reason") && !bObj.isNull("fault_reason")) bObj.optString("fault_reason", "") else pb.faultReason,
                    protocolError = if (bObj.has("protocol_error") && !bObj.isNull("protocol_error")) bObj.optString("protocol_error", "") else pb.protocolError,
                    chamberStatus = nextChamberStatus,
                    ptcStatus = nextPtcStatus,
                    leaseOwned = if (bObj.has("lease_owned") && !bObj.isNull("lease_owned")) bObj.optBoolean("lease_owned", pb.leaseOwned) else pb.leaseOwned,
                    mode = parsedMode,
                    source = if (bObj.has("source") && !bObj.isNull("source")) bObj.optString("source", pb.source) else pb.source,
                    firmwareVersion = if (bObj.has("firmware_version") && !bObj.isNull("firmware_version")) bObj.optString("firmware_version", pb.firmwareVersion) else pb.firmwareVersion,
                    chamberTemp = optD("temperature", "chamber_temp", "cal_warehouse_temp", "warehouse_temper", "temp") ?: pb.chamberTemp,
                    targetTemp = parsedTarget ?: pb.targetTemp,
                    ptcTemp = nextPtcTemp,
                    filterTemp = optD("filter_temp", "filtertemp") ?: pb.filterTemp,
                    humidity = optD("humidity", "rh") ?: pb.humidity,
                    vocIndex = optD("voc", "iaq", "gas") ?: pb.vocIndex,
                    heaterDemand = parsedDemand,
                    fanPercent = optD("fan_percent", "fan_speed")?.toInt() ?: pb.fanPercent,
                    fanReason = if (bObj.has("fan_reason") && !bObj.isNull("fan_reason")) bObj.optString("fan_reason", pb.fanReason) else pb.fanReason,
                    dryingRunning = parsedDrying,
                    dryingRemainMin = remainMin
                )
            }
            val fPin = breathFilterPinObjectName.takeIf { it.isNotBlank() } ?: pb.filterPinObjectName
            val fPinObj = if (fPin.isNotBlank()) status.optJSONObject(fPin) else null
            if (fPinObj != null && fPinObj.has("value") && !fPinObj.isNull("value")) {
                pb = pb.copy(
                    detected = true,
                    filterPinObjectName = fPin,
                    filterFanOn = fPinObj.optDouble("value", 0.0) > 0.5
                )
            }
            val matchHeater = current.genericHeaters.firstOrNull {
                (pb.heaterObjectName.isNotBlank() && it.objectName == pb.heaterObjectName) || it.isBreath
            }
            if (matchHeater != null) {
                val heaterStatusInDelta = status.optJSONObject(matchHeater.objectName)
                val heaterTargetUpdated = heaterStatusInDelta?.has("target") == true
                val mergedTemp = if (bObj != null && pb.chamberTemp != null && pb.chamberTemp != 0.0) {
                    pb.chamberTemp
                } else {
                    pb.chamberTemp ?: matchHeater.temp
                }
                val mergedTarget = when {
                    matchHeater.target > 0.0 -> matchHeater.target
                    heaterTargetUpdated && matchHeater.target <= 0.0 && (pb.leaseOwned || pb.source == "klipper" || pb.source.isBlank()) -> 0.0
                    pb.targetTemp > 0.0 -> pb.targetTemp
                    else -> matchHeater.target
                }
                pb = pb.copy(
                    detected = true,
                    heaterObjectName = matchHeater.objectName,
                    heaterName = matchHeater.heaterName,
                    chamberTemp = mergedTemp,
                    targetTemp = mergedTarget,
                    heaterDemand = pb.heaterDemand ?: (matchHeater.power * 100.0),
                    heating = pb.heating || matchHeater.power > 0.01 || mergedTarget > 0.0
                )
            }
            current = current.copy(pandaBreath = pb)
        }

        status.optJSONObject("save_variables")?.optJSONObject("variables")?.let { vars ->
            if (vars.has("ace_current_index") && !vars.isNull("ace_current_index")) {
                val curIdx = vars.optInt("ace_current_index", -1).takeIf { it >= 0 }
                current = current.copy(multiAce = current.multiAce.copy(currentIndex = curIdx))
            }
        }

        current = applyAceStatusToState(status, current)

        if (current.fans.isNotEmpty()) {
            val updatedFans = current.fans.map { fan ->
                val fJson = status.optJSONObject(fan.objectName)
                if (fJson != null) {
                    val newSpeed = if (fJson.has("speed") && !fJson.isNull("speed")) {
                        fJson.optDouble("speed", fan.speed.toDouble()).toFloat()
                    } else fan.speed
                    val newRpm = if (fJson.has("rpm")) {
                        if (fJson.isNull("rpm")) null else fJson.optDouble("rpm")
                    } else fan.rpm
                    fan.copy(speed = newSpeed, rpm = newRpm)
                } else fan
            }
            current = current.copy(fans = updatedFans)
        }

        if (current.lights.isNotEmpty()) {
            val updatedLights = current.lights.map { light ->
                val lJson = status.optJSONObject(light.objectName)
                if (lJson != null) {
                    val b = if (light.isOutputPin) {
                        lJson.optDouble("value", light.brightness.toDouble()).toFloat()
                    } else {
                        val firstLed = lJson.optJSONArray("color_data")?.optJSONArray(0)
                        if (firstLed != null && firstLed.length() >= 3) {
                            var maxC = 0f
                            for (i in 0 until firstLed.length()) {
                                maxC = maxOf(maxC, firstLed.optDouble(i, 0.0).toFloat())
                            }
                            maxC
                        } else light.brightness
                    }
                    light.copy(brightness = b)
                } else light
            }
            current = current.copy(lights = updatedLights)
        }

        status.optJSONObject("print_stats")?.let { ps ->
            val newFile = ps.optString("filename", current.filename)
            val info = ps.optJSONObject("info")
            val curLayer = info?.optInt("current_layer", current.currentLayer) ?: current.currentLayer
            val totLayer = info?.optInt("total_layer", current.totalLayers) ?: current.totalLayers

            if (newFile.isNotBlank() && newFile != current.filename) {
                fetchFileMetadata(newFile)
            }

            current = current.copy(
                printState = ps.optString("state", current.printState),
                filename = newFile,
                printMessage = ps.optString("message", current.printMessage),
                printDurationSec = ps.optDouble("print_duration", current.printDurationSec),
                filamentUsedMm = ps.optDouble("filament_used", current.filamentUsedMm),
                currentLayer = curLayer,
                totalLayers = totLayer
            )
        }

        status.optJSONObject("gcode_move")?.let { gm ->
            val origin = gm.optJSONArray("homing_origin")
            val zOff = if (origin != null && origin.length() >= 3) origin.optDouble(2, current.zOffset) else current.zOffset
            val spd = if (gm.has("speed_factor")) (gm.optDouble("speed_factor", 1.0) * 100).toInt() else current.speedFactor
            val flw = if (gm.has("extrude_factor")) (gm.optDouble("extrude_factor", 1.0) * 100).toInt() else current.extrudeFactor
            val reqSpeedMmSec = if (gm.has("speed")) gm.optDouble("speed", 0.0) / 60.0 else current.requestedSpeed
            current = current.copy(
                zOffset = zOff,
                speedFactor = spd,
                extrudeFactor = flw,
                requestedSpeed = reqSpeedMmSec
            )
        }

        status.optJSONObject("exclude_object")?.let { ex ->
            if (ex.has("objects")) {
                val arr = ex.optJSONArray("objects")
                val list = mutableListOf<ExcludeObjectItem>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val name = obj.optString("name", "")
                        if (name.isNotBlank()) {
                            val center = obj.optJSONArray("center")
                            val polyArr = obj.optJSONArray("polygon")
                            val polyPoints = mutableListOf<Pair<Float, Float>>()
                            if (polyArr != null) {
                                for (p in 0 until polyArr.length()) {
                                    val pt = polyArr.optJSONArray(p)
                                    if (pt != null && pt.length() >= 2) {
                                        polyPoints.add(pt.optDouble(0).toFloat() to pt.optDouble(1).toFloat())
                                    }
                                }
                            }
                            list.add(
                                ExcludeObjectItem(
                                    name = name,
                                    centerX = center?.optDouble(0)?.toFloat(),
                                    centerY = center?.optDouble(1)?.toFloat(),
                                    polygon = polyPoints
                                )
                            )
                        }
                    }
                }
                current = current.copy(excludeObjects = list)
            }
            if (ex.has("excluded_objects")) {
                val arr = ex.optJSONArray("excluded_objects")
                val excluded = mutableSetOf<String>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val n = arr.optString(i, "")
                        if (n.isNotBlank()) excluded.add(n)
                    }
                }
                current = current.copy(excludedObjectNames = excluded)
            }
            if (ex.has("current_object")) {
                val curr = if (ex.isNull("current_object")) null else ex.optString("current_object")
                current = current.copy(currentObject = curr)
            }
        }

        status.optJSONObject("bed_mesh")?.let { bm ->
            var mesh = current.bedMesh
            if (bm.has("profile_name")) {
                mesh = mesh.copy(activeProfile = if (bm.isNull("profile_name")) "" else bm.optString("profile_name", ""))
            }
            bm.optJSONArray("mesh_min")?.let { arr ->
                if (arr.length() >= 2) {
                    mesh = mesh.copy(
                        meshMinX = arr.optDouble(0, mesh.meshMinX.toDouble()).toFloat(),
                        meshMinY = arr.optDouble(1, mesh.meshMinY.toDouble()).toFloat()
                    )
                }
            }
            bm.optJSONArray("mesh_max")?.let { arr ->
                if (arr.length() >= 2) {
                    mesh = mesh.copy(
                        meshMaxX = arr.optDouble(0, mesh.meshMaxX.toDouble()).toFloat(),
                        meshMaxY = arr.optDouble(1, mesh.meshMaxY.toDouble()).toFloat()
                    )
                }
            }
            val matrixArr = bm.optJSONArray("probed_matrix") ?: bm.optJSONArray("mesh_matrix")
            if (matrixArr != null) {
                val rows = mutableListOf<List<Float>>()
                for (r in 0 until matrixArr.length()) {
                    val rowArr = matrixArr.optJSONArray(r) ?: continue
                    val rowVals = mutableListOf<Float>()
                    for (c in 0 until rowArr.length()) {
                        rowVals.add(rowArr.optDouble(c, 0.0).toFloat())
                    }
                    if (rowVals.isNotEmpty()) rows.add(rowVals)
                }
                mesh = mesh.copy(probedMatrix = rows)
            }
            bm.optJSONObject("profiles")?.let { pObj ->
                val pNames = mutableListOf<String>()
                val keys = pObj.keys()
                while (keys.hasNext()) pNames.add(keys.next())
                mesh = mesh.copy(profiles = pNames.sorted())
            }
            current = current.copy(bedMesh = mesh, hasBedMesh = true)
        }

        val now = System.currentTimeMillis()
        if (now - lastSampleTimeMs >= 2000L) {
            lastSampleTimeMs = now
            val sample = TempSample(
                bed = current.bedTemp.toFloat(),
                tools = current.toolheads.map { it.temp.toFloat() },
                sensors = current.sensors.map { it.temp.toFloat() }
            )
            current = current.copy(tempHistory = (current.tempHistory + sample).takeLast(120))
        }

        _state.value = current
    }

    private fun parseAceColorHex(raw: Any?): Long? = when (raw) {
        is JSONArray -> if (raw.length() >= 3) {
            val r = raw.optInt(0, 0).coerceIn(0, 255)
            val g = raw.optInt(1, 0).coerceIn(0, 255)
            val b = raw.optInt(2, 0).coerceIn(0, 255)
            0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
        } else null
        is String -> parseHexColorLong(raw)
        is Number -> (raw.toLong() or 0xFF000000L) and 0xFFFFFFFFL
        else -> null
    }

    private fun parseAceSlotsArray(arr: JSONArray?): List<AceSlotInfo> {
        if (arr == null) return emptyList()
        val list = mutableListOf<AceSlotInfo>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val slotIdx = when {
                o.has("index") -> o.optInt("index", i)
                o.has("slot") -> o.optInt("slot", i)
                else -> i
            }
            val st = o.optString("status", o.optString("state", "empty")).ifBlank { "empty" }
            val mat = o.optString("type", o.optString("material", "")).let { if (it.equals("NONE", true)) "" else it }
            val sub = o.optString("sub_type", o.optString("subtype", "")).let { if (it.equals("NONE", true)) "" else it }
            val brand = o.optString("brand", o.optString("vendor", "")).let { if (it.equals("NONE", true)) "" else it }
            val sku = o.optString("sku", "").let { if (it.equals("NONE", true)) "" else it }
            val src = o.optString("source", "")
            val col = parseAceColorHex(o.opt("color"))
            val tmp = if (o.has("temp") && !o.isNull("temp")) o.optInt("temp", 0).takeIf { it > 0 } else null
            list.add(
                AceSlotInfo(
                    index = slotIdx,
                    status = st,
                    material = mat,
                    subType = sub,
                    colorHex = col,
                    brand = brand,
                    sku = sku,
                    source = src,
                    temp = tmp
                )
            )
        }
        return list
    }

    private fun mergeAceUnitFromJson(
        prev: AceUnitState?,
        obj: JSONObject,
        idx: Int,
        objName: String,
        defaultLabel: String
    ): AceUnitState {
        val dryerObj = obj.optJSONObject("dryer") ?: obj.optJSONObject("dryer_status")
        val dStatus = dryerObj?.let { d ->
            when {
                d.has("status") && !d.isNull("status") -> d.optString("status", "stop")
                d.optBoolean("active", false) || d.optBoolean("running", false) -> "drying"
                else -> "stop"
            }
        } ?: prev?.dryerStatus ?: "stop"
        val dTarget = dryerObj?.optInt("target_temp", prev?.dryerTargetTemp ?: 0) ?: prev?.dryerTargetTemp ?: 0
        val dDur = dryerObj?.optInt("duration", prev?.dryerDurationMin ?: 0) ?: prev?.dryerDurationMin ?: 0
        val dRem = dryerObj?.let { d ->
            when {
                d.has("remain_time") && !d.isNull("remain_time") -> d.optInt("remain_time", 0)
                d.has("remain_min") && !d.isNull("remain_min") -> d.optInt("remain_min", 0) * 60
                else -> prev?.dryerRemainSec ?: 0
            }
        } ?: prev?.dryerRemainSec ?: 0

        val slots = if (obj.has("slots")) parseAceSlotsArray(obj.optJSONArray("slots")) else (prev?.slots ?: emptyList())
        val temp = when {
            obj.has("temp") && !obj.isNull("temp") -> obj.optDouble("temp", Double.NaN).takeIf { !it.isNaN() }
            obj.has("temperature") && !obj.isNull("temperature") -> obj.optDouble("temperature", Double.NaN).takeIf { !it.isNaN() }
            else -> prev?.temp
        }
        val hum = if (obj.has("humidity") && !obj.isNull("humidity")) {
            obj.optDouble("humidity", Double.NaN).takeIf { !it.isNaN() }
        } else prev?.humidity

        return AceUnitState(
            index = idx,
            objectName = objName,
            label = prev?.label?.takeIf { it.isNotBlank() } ?: defaultLabel,
            connected = if (obj.has("connected")) obj.optBoolean("connected", prev?.connected ?: true) else (prev?.connected ?: true),
            status = if (obj.has("status") && !obj.isNull("status")) obj.optString("status", prev?.status ?: "") else (prev?.status ?: ""),
            action = if (obj.has("action") && !obj.isNull("action")) obj.optString("action", prev?.action ?: "") else (prev?.action ?: ""),
            protocol = when {
                obj.has("protocol") && !obj.isNull("protocol") -> obj.optString("protocol", "")
                obj.has("kind") && !obj.isNull("kind") -> obj.optString("kind", "")
                else -> prev?.protocol ?: ""
            },
            temp = temp,
            humidity = hum,
            dryerStatus = dStatus,
            dryerTargetTemp = dTarget,
            dryerDurationMin = dDur,
            dryerRemainSec = dRem,
            enableRfid = if (obj.has("enable_rfid")) obj.optBoolean("enable_rfid", prev?.enableRfid ?: false) else (prev?.enableRfid ?: false),
            feedAssistCount = if (obj.has("feed_assist_count")) obj.optInt("feed_assist_count", prev?.feedAssistCount ?: 0) else (prev?.feedAssistCount ?: 0),
            slots = slots
        )
    }

    private fun applyAceStatusToState(status: JSONObject, baseState: PrinterState): PrinterState {
        val candidateKeys = (aceObjectNames + listOf("ace", "filament_hub")).distinct()
            .filter { status.has(it) }
        if (candidateKeys.isEmpty()) return baseState

        var units = baseState.aceUnitStates.toMutableList()
        var ma = baseState.multiAce.copy(detected = true)

        for (key in candidateKeys) {
            val obj = status.optJSONObject(key) ?: continue
            val acesArr = obj.optJSONArray("aces")
            if (acesArr != null) {
                val parsed = mutableListOf<AceUnitState>()
                for (i in 0 until acesArr.length()) {
                    val item = acesArr.optJSONObject(i) ?: continue
                    val uIdx = if (item.has("idx")) item.optInt("idx", i) else item.optInt("index", i)
                    val prev = units.firstOrNull { it.index == uIdx }
                    parsed.add(mergeAceUnitFromJson(prev, item, uIdx, key, "ACE #${uIdx + 1}"))
                }
                if (parsed.isNotEmpty()) units = parsed
                ma = ma.copy(
                    mode = if (obj.has("mode") && !obj.isNull("mode")) obj.optString("mode", ma.mode) else ma.mode,
                    headSource = if (obj.has("head_source") && !obj.isNull("head_source")) obj.optString("head_source", ma.headSource) else ma.headSource,
                    headManual = if (obj.has("head_manual")) (if (obj.isNull("head_manual")) null else obj.optInt("head_manual")) else ma.headManual,
                    currentIndex = when {
                        obj.has("current_index") && !obj.isNull("current_index") -> obj.optInt("current_index", -1).takeIf { it >= 0 }
                        else -> ma.currentIndex
                    },
                    swapInProgress = if (obj.has("swap_in_progress")) obj.optBoolean("swap_in_progress", ma.swapInProgress) else ma.swapInProgress,
                    swapPhase = if (obj.has("swap_phase") && !obj.isNull("swap_phase")) obj.optString("swap_phase", ma.swapPhase) else ma.swapPhase,
                    lastSwapResult = if (obj.has("last_swap_result") && !obj.isNull("last_swap_result")) obj.optString("last_swap_result", ma.lastSwapResult) else ma.lastSwapResult,
                    activeFeedAssistSlot = if (obj.has("active_feed_assist_slot")) (if (obj.isNull("active_feed_assist_slot")) null else obj.optInt("active_feed_assist_slot")) else ma.activeFeedAssistSlot
                )
            } else {
                val parsedIdx = Regex("""(\d+)$""").find(key)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val prev = units.firstOrNull { it.objectName == key } ?: units.firstOrNull { it.index == parsedIdx }
                val defaultLabel = if (key == "ace" || key == "filament_hub") "ACE" else "ACE #${parsedIdx + 1}"
                val merged = mergeAceUnitFromJson(prev, obj, parsedIdx, key, defaultLabel)
                val pos = units.indexOfFirst { it.objectName == key || it.index == parsedIdx }
                if (pos >= 0) units[pos] = merged else units.add(merged)

                if (obj.has("active_feed_assist_slot") || obj.has("feed_assist_slot")) {
                    val slotVal = when {
                        obj.has("active_feed_assist_slot") && !obj.isNull("active_feed_assist_slot") -> obj.optInt("active_feed_assist_slot")
                        obj.has("feed_assist_slot") && !obj.isNull("feed_assist_slot") -> obj.optInt("feed_assist_slot")
                        else -> null
                    }
                    ma = ma.copy(activeFeedAssistSlot = slotVal)
                }
                if (obj.has("current_index") && !obj.isNull("current_index")) {
                    ma = ma.copy(currentIndex = obj.optInt("current_index", -1).takeIf { it >= 0 })
                }
            }
        }
        return baseState.copy(aceUnitStates = units.sortedBy { it.index }, multiAce = ma)
    }

    private fun fetchAceRestFallbackAsync(epochHost: String) {
        val base = baseHttpUrl()
        if (base.isBlank()) return
        val urls = listOf("$base/multiace/api/state", "$base/server/ace/status")
        fun tryNext(i: Int) {
            if (i >= urls.size || lastHostAndPort != epochHost) return
            val req = Request.Builder().url(urls[i]).get().build()
            httpClient.newCall(req).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = tryNext(i + 1)
                override fun onResponse(call: Call, response: Response) {
                    var handled = false
                    response.use { res ->
                        if (res.isSuccessful) {
                            val bodyStr = res.body?.string().orEmpty()
                            runCatching {
                                val root = JSONObject(bodyStr)
                                val payload = root.optJSONObject("result") ?: root
                                val wrapper = if (payload.has("aces") || payload.has("slots") || payload.has("dryer") || payload.has("dryer_status")) {
                                    JSONObject().put("ace", payload)
                                } else {
                                    payload
                                }
                                _state.update { cur -> applyAceStatusToState(wrapper, cur) }
                                handled = true
                            }
                        }
                    }
                    if (!handled) tryNext(i + 1)
                }
            })
        }
        tryNext(0)
    }

    private fun fetchFileMetadata(filename: String) {
        val base = baseHttpUrl()
        if (base.isBlank()) return
        val encoded = URLEncoder.encode(filename, "UTF-8")
        val req = Request.Builder()
            .url("$base/server/files/metadata?filename=$encoded")
            .get()
            .build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) return
                    try {
                        val result = JSONObject(res.body.string()).optJSONObject("result") ?: return
                        val est = result.optDouble("estimated_time", 0.0)
                        val layers = result.optInt("layer_count", 0)
                        _state.update {
                            it.copy(
                                estimatedTimeSec = est,
                                totalLayers = if (it.totalLayers > 0) it.totalLayers else layers
                            )
                        }
                    } catch (_: Exception) { }
                }
            }
        })
    }

    fun adjustZOffset(deltaMm: Double) {
        val sign = if (deltaMm >= 0) "+" else ""
        sendGcode(String.format(Locale.US, "SET_GCODE_OFFSET Z_ADJUST=%s%.3f MOVE=1", sign, deltaMm))
    }

    fun setSpeedFactor(percent: Int) = sendGcode("M220 S${percent.coerceIn(10, 300)}")
    fun setExtrudeFactor(percent: Int) = sendGcode("M221 S${percent.coerceIn(50, 200)}")

    fun setVelocityLimit(
        velocity: Double? = null,
        accel: Double? = null,
        minCruiseRatio: Double? = null,
        accelToDecel: Double? = null,
        scv: Double? = null
    ) {
        val parts = mutableListOf("SET_VELOCITY_LIMIT")
        velocity?.let { parts.add(String.format(Locale.US, "VELOCITY=%.1f", it.coerceAtLeast(1.0))) }
        accel?.let { parts.add(String.format(Locale.US, "ACCEL=%.0f", it.coerceAtLeast(100.0))) }
        minCruiseRatio?.let { parts.add(String.format(Locale.US, "MINIMUM_CRUISE_RATIO=%.2f", it.coerceIn(0.0, 0.99))) }
        accelToDecel?.let { parts.add(String.format(Locale.US, "ACCEL_TO_DECEL=%.0f", it.coerceAtLeast(100.0))) }
        scv?.let { parts.add(String.format(Locale.US, "SQUARE_CORNER_VELOCITY=%.1f", it.coerceAtLeast(0.1))) }
        if (parts.size > 1) sendGcode(parts.joinToString(" "))
    }

    fun setPressureAdvance(advance: Double, smoothTime: Double? = null, extruder: String? = null) {
        val parts = mutableListOf("SET_PRESSURE_ADVANCE")
        if (!extruder.isNullOrBlank()) parts.add("EXTRUDER=$extruder")
        parts.add(String.format(Locale.US, "ADVANCE=%.4f", advance.coerceAtLeast(0.0)))
        smoothTime?.let { parts.add(String.format(Locale.US, "SMOOTH_TIME=%.3f", it.coerceIn(0.005, 0.2))) }
        sendGcode(parts.joinToString(" "))
    }

    fun setFirmwareRetraction(
        retractLength: Double? = null,
        retractSpeed: Double? = null,
        unretractExtra: Double? = null,
        unretractSpeed: Double? = null
    ) {
        val parts = mutableListOf("SET_RETRACTION")
        retractLength?.let { parts.add(String.format(Locale.US, "RETRACT_LENGTH=%.2f", it.coerceAtLeast(0.0))) }
        retractSpeed?.let { parts.add(String.format(Locale.US, "RETRACT_SPEED=%.0f", it.coerceAtLeast(1.0))) }
        unretractExtra?.let { parts.add(String.format(Locale.US, "UNRETRACT_EXTRA_LENGTH=%.2f", it.coerceAtLeast(0.0))) }
        unretractSpeed?.let { parts.add(String.format(Locale.US, "UNRETRACT_SPEED=%.0f", it.coerceAtLeast(1.0))) }
        if (parts.size > 1) sendGcode(parts.joinToString(" "))
    }

    private fun parseHexColorLong(hex: String): Long? {
        val clean = hex.trim().removePrefix("#")
        if (clean.length < 6) return null
        val rgb = clean.take(6).toLongOrNull(16) ?: return null
        return 0xFF000000L or rgb
    }

    private fun parseRgbaColorLong(rgba: String): Long? {
        val clean = rgba.trim().removePrefix("#")
        if (clean.length < 6) return null
        val rgb = clean.take(6).toLongOrNull(16) ?: return null
        return 0xFF000000L or rgb
    }

    private fun defaultTempForMaterial(material: String): Int {
        val m = material.trim().uppercase()
        return when {
            m.contains("PC") || m.contains("PA") || m.contains("NYLON") -> 275
            m.contains("ABS") || m.contains("ASA") -> 255
            m.contains("HIPS") -> 245
            m.contains("PETG") || m.contains("PP") -> 240
            m.contains("TPU") || m.contains("TPE") -> 220
            m.contains("PLA+") -> 215
            else -> 210
        }
    }

    suspend fun createDirectory(root: String, path: String): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(false to "Není připojeno")
                return@suspendCancellableCoroutine
            }
            val cleanPath = path.trim().trim('/')
            if (cleanPath.isBlank()) {
                cont.resume(false to "Prázdný název")
                return@suspendCancellableCoroutine
            }
            val bodyJson = JSONObject().put("path", "$root/$cleanPath")
            val req = Request.Builder()
                .url("$base/server/files/directory")
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    fun fetchDevicePower() {
        val base = baseHttpUrl()
        if (base.isBlank()) return
        val req = Request.Builder().url("$base/machine/device_power/devices").get().build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) return
                    try {
                        val arr = JSONObject(res.body.string())
                            .optJSONObject("result")?.optJSONArray("devices") ?: return
                        val list = (0 until arr.length()).mapNotNull { i ->
                            val o = arr.optJSONObject(i) ?: return@mapNotNull null
                            MoonrakerPowerDevice(
                                device = o.optString("device", ""),
                                status = o.optString("status", "off"),
                                lockedWhilePrinting = o.optBoolean("locked_while_printing", false),
                                type = o.optString("type", "")
                            )
                        }.filter { it.device.isNotBlank() }
                        _state.update { it.copy(moonrakerPowerDevices = list) }
                    } catch (_: Exception) { }
                }
            }
        })
    }

    suspend fun setDevicePower(device: String, action: String): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(false to "Není připojeno")
                return@suspendCancellableCoroutine
            }
            val encDev = URLEncoder.encode(device, "UTF-8")
            val req = Request.Builder()
                .url("$base/machine/device_power/device?device=$encDev&action=$action")
                .post("".toRequestBody(null))
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        fetchDevicePower()
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    fun fetchJobQueue() {
        val base = baseHttpUrl()
        if (base.isBlank()) return
        val req = Request.Builder().url("$base/server/job_queue/status").get().build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) return
                    try {
                        val result = JSONObject(res.body.string()).optJSONObject("result") ?: return
                        val qState = result.optString("queue_state", "ready")
                        val arr = result.optJSONArray("queued_jobs")
                        val items = if (arr != null) {
                            (0 until arr.length()).mapNotNull { i ->
                                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                                JobQueueItem(
                                    jobId = o.optString("job_id", ""),
                                    filename = o.optString("filename", ""),
                                    timeAdded = o.optLong("time_added", 0L),
                                    timeInQueue = o.optDouble("time_in_queue", 0.0)
                                )
                            }.filter { it.jobId.isNotBlank() }
                        } else emptyList()
                        _state.update { it.copy(jobQueueState = qState, jobQueue = items) }
                    } catch (_: Exception) { }
                }
            }
        })
    }

    suspend fun enqueueJobs(filenames: List<String>, reset: Boolean = false): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank() || filenames.isEmpty()) {
                cont.resume(false to "Není připojeno")
                return@suspendCancellableCoroutine
            }
            val body = JSONObject().put("filenames", JSONArray(filenames)).put("reset", reset)
            val req = Request.Builder()
                .url("$base/server/job_queue/job")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        fetchJobQueue()
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    suspend fun startJobQueue(): Pair<Boolean, String?> = postSimpleSuspend("/server/job_queue/start") { fetchJobQueue() }
    suspend fun pauseJobQueue(): Pair<Boolean, String?> = postSimpleSuspend("/server/job_queue/pause") { fetchJobQueue() }

    suspend fun removeJobQueue(jobIds: List<String>): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank() || jobIds.isEmpty()) {
                cont.resume(false to "Neplatný požadavek")
                return@suspendCancellableCoroutine
            }
            val q = jobIds.joinToString("&") { "job_ids=${URLEncoder.encode(it, "UTF-8")}" }
            val req = Request.Builder().url("$base/server/job_queue/job?$q").delete().build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        fetchJobQueue()
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    suspend fun clearJobQueue(): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(false to "Není připojeno")
                return@suspendCancellableCoroutine
            }
            val req = Request.Builder().url("$base/server/job_queue/job?all=true").delete().build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        fetchJobQueue()
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    fun fetchSpoolman() {
        val base = baseHttpUrl()
        if (base.isBlank()) return
        val statusReq = Request.Builder().url("$base/server/spoolman/status").get().build()
        httpClient.newCall(statusReq).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        _state.update { it.copy(spoolmanConnected = false) }
                        return
                    }
                    try {
                        val result = JSONObject(res.body.string()).optJSONObject("result") ?: return
                        val connected = result.optBoolean("spoolman_connected", false)
                        val activeId = if (result.isNull("spool_id")) null else result.optInt("spool_id", -1).takeIf { it > 0 }
                        _state.update { it.copy(spoolmanConnected = connected, spoolmanActiveId = activeId) }
                        if (!connected) return
                        val proxyBody = JSONObject()
                            .put("request_method", "GET")
                            .put("path", "/v1/spool")
                            .put("use_v2_response", true)
                        val proxyReq = Request.Builder()
                            .url("$base/server/spoolman/proxy")
                            .post(proxyBody.toString().toRequestBody("application/json".toMediaType()))
                            .build()
                        httpClient.newCall(proxyReq).enqueue(object : Callback {
                            override fun onFailure(call: Call, e: IOException) {}
                            override fun onResponse(call: Call, pRes: Response) {
                                pRes.use { pr ->
                                    if (!pr.isSuccessful) return
                                    try {
                                        val arr = JSONObject(pr.body.string()).optJSONArray("result") ?: return
                                        val spools = (0 until arr.length()).mapNotNull { i ->
                                            val sp = arr.optJSONObject(i) ?: return@mapNotNull null
                                            if (sp.optBoolean("archived", false)) return@mapNotNull null
                                            val fil = sp.optJSONObject("filament")
                                            val vend = fil?.optJSONObject("vendor")?.optString("name", "").orEmpty()
                                            SpoolmanSpool(
                                                id = sp.optInt("id", 0),
                                                name = fil?.optString("name", "Spool #${sp.optInt("id")}").orEmpty(),
                                                vendor = vend,
                                                material = fil?.optString("material", "").orEmpty(),
                                                colorHex = fil?.optString("color_hex", "").orEmpty(),
                                                remainingWeightG = sp.optDouble("remaining_weight", 0.0),
                                                initialWeightG = sp.optDouble("initial_weight", fil?.optDouble("weight", 1000.0) ?: 1000.0)
                                            )
                                        }.filter { it.id > 0 }
                                        _state.update { it.copy(spoolmanSpools = spools) }
                                    } catch (_: Exception) { }
                                }
                            }
                        })
                    } catch (_: Exception) { }
                }
            }
        })
    }

    suspend fun setActiveSpool(spoolId: Int?): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(false to "Není připojeno")
                return@suspendCancellableCoroutine
            }
            val body = JSONObject().put("spool_id", spoolId ?: JSONObject.NULL)
            val req = Request.Builder()
                .url("$base/server/spoolman/spool_id")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        fetchSpoolman()
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    fun fetchAnnouncements() {
        val base = baseHttpUrl()
        if (base.isBlank()) return
        val req = Request.Builder().url("$base/server/announcements/list").get().build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) return
                    try {
                        val entries = JSONObject(res.body.string())
                            .optJSONObject("result")?.optJSONArray("entries") ?: return
                        val items = (0 until entries.length()).mapNotNull { i ->
                            val o = entries.optJSONObject(i) ?: return@mapNotNull null
                            AnnouncementItem(
                                entryId = o.optString("entry_id", ""),
                                title = o.optString("title", ""),
                                description = o.optString("description", ""),
                                url = o.optString("url", ""),
                                priority = o.optString("priority", "normal"),
                                dismissed = o.optBoolean("dismissed", false)
                            )
                        }.filter { it.entryId.isNotBlank() && !it.dismissed }
                        _state.update { it.copy(announcements = items) }
                    } catch (_: Exception) { }
                }
            }
        })
    }

    suspend fun dismissAnnouncement(entryId: String): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(false to "Není připojeno")
                return@suspendCancellableCoroutine
            }
            val body = JSONObject().put("entry_id", entryId)
            val req = Request.Builder()
                .url("$base/server/announcements/dismiss")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        fetchAnnouncements()
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    fun fetchThrottledState() {
        val base = baseHttpUrl()
        if (base.isBlank()) return
        val req = Request.Builder().url("$base/machine/proc_stats").get().build()
        httpClient.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) return
                    val procJson = runCatching { JSONObject(res.body.string()).optJSONObject("result") }.getOrNull() ?: return
                    val thrObj = procJson.optJSONObject("throttled_state") ?: return
                    val bits = thrObj.optInt("bits", 0)
                    val flags = thrObj.optJSONArray("flags")?.let { arr ->
                        (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
                    } ?: emptyList()
                    _state.update { it.copy(throttledFlags = flags, throttledBits = bits) }
                }
            }
        })
    }

    suspend fun fetchLogTail(logName: String): Pair<String?, String?> = suspendCancellableCoroutine { cont ->
        val base = baseHttpUrl()
        if (base.isBlank()) {
            cont.resume(null to "Offline")
            return@suspendCancellableCoroutine
        }
        val cleanName = if (logName == "moonraker.log") "moonraker.log" else "klippy.log"
        fun requestAt(path: String, allowFallback: Boolean) {
            val req = Request.Builder()
                .url("$base$path")
                .header("Range", "bytes=-32768")
                .get()
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(null to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (res.code == 404 && allowFallback) {
                            requestAt("/server/files/logs/$cleanName", false)
                            return
                        }
                        if (!res.isSuccessful && res.code != 206) {
                            if (cont.isActive) cont.resume(null to "HTTP ${res.code}")
                            return
                        }
                        val raw = runCatching { res.body.string() }.getOrDefault("")
                        val tailLines = raw.lineSequence().toList().let { lines ->
                            val trimmed = if (res.code == 206 && lines.size > 1) lines.drop(1) else lines
                            trimmed.takeLast(160).joinToString("\n")
                        }
                        if (cont.isActive) cont.resume(tailLines to null)
                    }
                }
            })
        }
        requestAt("/server/files/$cleanName", true)
    }

    suspend fun fetchSystemStatsJson(): JSONObject? = suspendCancellableCoroutine { cont ->
        val base = baseHttpUrl()
        if (base.isBlank()) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val sysReq = Request.Builder().url("$base/machine/system_info").get().build()
        val procReq = Request.Builder().url("$base/machine/proc_stats").get().build()
        val mcuSnapshot = mcuObjectNames.ifEmpty { listOf("mcu") }
        val queryParts = (listOf("system_stats") + mcuSnapshot).joinToString("&") {
            URLEncoder.encode(it, "UTF-8").replace("+", "%20")
        }
        val objReq = Request.Builder().url("$base/printer/objects/query?$queryParts").get().build()

        val sysCall = httpClient.newCall(sysReq)
        cont.invokeOnCancellation { sysCall.cancel() }

        fun finishWith(sysJson: JSONObject?, procJson: JSONObject?, objStatus: JSONObject?) {
            if (sysJson == null && procJson == null && objStatus == null) {
                if (cont.isActive) cont.resume(null)
                return
            }
            val cpuInfo = sysJson?.optJSONObject("cpu_info")
            val cpuCount = cpuInfo?.optInt("cpu_count", 0) ?: 0
            val cpuModel = cpuInfo?.optString("cpu_desc", "").orEmpty().ifBlank {
                cpuInfo?.optString("model", "").orEmpty().ifBlank {
                    cpuInfo?.optString("processor", "").orEmpty()
                }
            }
            val memUnits = cpuInfo?.optString("memory_units", "kB").orEmpty()
            val totalMemKb = cpuInfo?.optDouble("total_memory", 0.0) ?: 0.0
            val totalMemMb = if (memUnits.equals("kB", true)) totalMemKb / 1024.0 else totalMemKb
            val sysUsage = procJson?.optJSONObject("system_cpu_usage")
            val cpuPct = sysUsage?.optDouble("cpu", 0.0) ?: 0.0
            val memUsedMb = procJson?.optJSONObject("system_memory")?.let { sm ->
                val tot = sm.optDouble("total", 0.0)
                val avail = sm.optDouble("available", 0.0)
                if (tot > 0) (tot - avail) / 1024.0 else 0.0
            } ?: 0.0
            val memTotFromProc = procJson?.optJSONObject("system_memory")?.optDouble("total", 0.0)?.let { it / 1024.0 } ?: 0.0
            val finalMemTot = if (memTotFromProc > 0) memTotFromProc else totalMemMb
            val hostTemp = procJson?.optDouble("cpu_temp")?.takeIf { !it.isNaN() && it > 0 }
            val sdInfo = sysJson?.optJSONObject("sd_info")
            val availServices = sysJson?.optJSONObject("available_services")?.let { svcs ->
                svcs.keys().asSequence().toList().sorted()
            } ?: (sysJson?.optJSONArray("available_services")?.let { arr ->
                (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }.sorted()
            } ?: emptyList())
            val thrObj = procJson?.optJSONObject("throttled_state")
            val throttledBits = thrObj?.optInt("bits", 0) ?: 0
            val throttled = thrObj?.optJSONArray("flags")?.let { arr ->
                (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
            } ?: emptyList()
            _state.update { it.copy(throttledFlags = throttled, throttledBits = throttledBits) }

            val websocketCount = procJson?.optInt("websocket_connections", 0) ?: 0
            val osName = sysJson?.optJSONObject("distribution")?.optString("name", "").orEmpty()
            val diskTotalGb = (sdInfo?.optDouble("total_bytes", 0.0) ?: 0.0) / (1024.0 * 1024.0 * 1024.0)
            val diskFreeGb = (sdInfo?.optDouble("available_bytes", 0.0) ?: 0.0) / (1024.0 * 1024.0 * 1024.0)
            val hostLoad = objStatus?.optJSONObject("system_stats")?.optDouble("sysload")
                ?.takeIf { !it.isNaN() && it >= 0.0 }

            val mcuArr = JSONArray()
            if (objStatus != null) {
                val keys = objStatus.keys().asSequence().filter { it == "mcu" || it.startsWith("mcu ") }.sorted().toList()
                keys.forEach { mcuKey ->
                    val mObj = objStatus.optJSONObject(mcuKey) ?: return@forEach
                    val stats = mObj.optJSONObject("last_stats")
                    val consts = mObj.optJSONObject("mcu_constants")
                    val awakeSec = stats?.optDouble("mcu_awake", 0.0)?.takeIf { !it.isNaN() } ?: 0.0
                    val loadPct = ((awakeSec / 5.0) * 100.0).coerceIn(0.0, 100.0)
                    val taskAvgUs = (stats?.optDouble("mcu_task_avg", 0.0)?.takeIf { !it.isNaN() } ?: 0.0) * 1_000_000.0
                    val srttMs = (stats?.optDouble("srtt", 0.0)?.takeIf { !it.isNaN() } ?: 0.0) * 1000.0
                    val freqHz = stats?.optDouble("freq", 0.0)?.takeIf { !it.isNaN() } ?: 0.0
                    mcuArr.put(JSONObject().apply {
                        put("name", mcuKey)
                        put("chip", consts?.optString("MCU", "").orEmpty())
                        put("version", mObj.optString("mcu_version", "").orEmpty())
                        put("loadPercent", loadPct)
                        put("taskAvgUs", taskAvgUs)
                        put("srttMs", srttMs)
                        put("freqMhz", freqHz / 1_000_000.0)
                        put("bytesWrite", stats?.optLong("bytes_write", 0L) ?: 0L)
                        put("bytesRead", stats?.optLong("bytes_read", 0L) ?: 0L)
                        put("bytesRetransmit", stats?.optLong("bytes_retransmit", 0L) ?: 0L)
                        put("bytesInvalid", stats?.optLong("bytes_invalid", 0L) ?: 0L)
                        put("stalledBytes", stats?.optLong("stalled_bytes", 0L) ?: 0L)
                    })
                }
            }

            val out = JSONObject().apply {
                put("cpuPercent", cpuPct)
                put("cpuCount", cpuCount)
                put("cpuModel", cpuModel)
                put("hostLoad1m", hostLoad ?: JSONObject.NULL)
                put("memUsedMb", memUsedMb)
                put("memTotalMb", finalMemTot)
                put("hostTempC", hostTemp ?: JSONObject.NULL)
                put("diskFreeGb", diskFreeGb)
                put("diskTotalGb", diskTotalGb)
                put("throttledFlags", JSONArray(throttled))
                put("throttledBits", throttledBits)
                put("websocketCount", websocketCount)
                put("osDistro", osName)
                put("services", JSONArray(availServices))
                put("mcus", mcuArr)
            }
            if (cont.isActive) cont.resume(out)
        }

        sysCall.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(null)
            }
            override fun onResponse(call: Call, sysRes: Response) {
                val sysJson = sysRes.use {
                    if (it.isSuccessful) runCatching { JSONObject(it.body.string()).optJSONObject("result")?.optJSONObject("system_info") }.getOrNull() else null
                }
                httpClient.newCall(procReq).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resume(null)
                    }
                    override fun onResponse(call: Call, procRes: Response) {
                        val procJson = procRes.use {
                            if (it.isSuccessful) runCatching { JSONObject(it.body.string()).optJSONObject("result") }.getOrNull() else null
                        }
                        httpClient.newCall(objReq).enqueue(object : Callback {
                            override fun onFailure(call: Call, e: IOException) {
                                finishWith(sysJson, procJson, null)
                            }
                            override fun onResponse(call: Call, objRes: Response) {
                                val objStatus = objRes.use {
                                    if (it.isSuccessful) runCatching {
                                        JSONObject(it.body.string()).optJSONObject("result")?.optJSONObject("status")
                                    }.getOrNull() else null
                                }
                                finishWith(sysJson, procJson, objStatus)
                            }
                        })
                    }
                })
            }
        })
    }

    suspend fun controlService(service: String, action: String): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(false to "Offline")
                return@suspendCancellableCoroutine
            }
            val enc = URLEncoder.encode(service, "UTF-8")
            val req = Request.Builder()
                .url("$base/machine/services/$action?service=$enc")
                .post("".toRequestBody(null))
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    suspend fun fetchUpdateStatusJson(): JSONObject = suspendCancellableCoroutine { cont ->
        val base = baseHttpUrl()
        if (base.isBlank()) {
            cont.resume(JSONObject().put("error", "Offline").put("repos", JSONArray()))
            return@suspendCancellableCoroutine
        }
        val req = Request.Builder().url("$base/machine/update/status").get().build()
        val call = httpClient.newCall(req)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(JSONObject().put("error", e.message ?: "Chyba sítě").put("repos", JSONArray()))
            }
            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        if (cont.isActive) cont.resume(JSONObject().put("error", "HTTP ${res.code}").put("repos", JSONArray()))
                        return
                    }
                    try {
                        val vInfo = JSONObject(res.body.string())
                            .optJSONObject("result")?.optJSONObject("version_info")
                        val reposArr = JSONArray()
                        if (vInfo != null) {
                            val names = vInfo.keys().asSequence().toList().sorted()
                            for (name in names) {
                                val o = vInfo.optJSONObject(name) ?: continue
                                val curVer = o.optString("version", o.optString("package_count", ""))
                                val remVer = o.optString("remote_version", curVer)
                                val commitsBehind = o.optInt("commits_behind_count", 0)
                                val pkgs = o.optJSONArray("package_list")?.length() ?: 0
                                val hasUpdate = commitsBehind > 0 || pkgs > 0 || (remVer.isNotBlank() && remVer != curVer)
                                reposArr.put(JSONObject().apply {
                                    put("name", name)
                                    put("currentVersion", curVer)
                                    put("remoteVersion", remVer)
                                    put("hasUpdate", hasUpdate)
                                    put("isDirty", o.optBoolean("is_dirty", false))
                                })
                            }
                        }
                        if (cont.isActive) cont.resume(JSONObject().put("repos", reposArr))
                    } catch (e: Exception) {
                        if (cont.isActive) cont.resume(JSONObject().put("error", e.message ?: "Chyba").put("repos", JSONArray()))
                    }
                }
            }
        })
    }

    suspend fun upgradeUpdateTarget(nameOrAll: String): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(false to "Offline")
                return@suspendCancellableCoroutine
            }
            val url = if (nameOrAll == "all") "$base/machine/update/full"
            else "$base/machine/update/upgrade?name=${URLEncoder.encode(nameOrAll, "UTF-8")}"
            val req = Request.Builder().url(url).post("".toRequestBody(null)).build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    suspend fun fetchTimelapseSettingsJson(): JSONObject? = suspendCancellableCoroutine { cont ->
        val base = baseHttpUrl()
        if (base.isBlank()) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val req = Request.Builder().url("$base/machine/timelapse/settings").get().build()
        val call = httpClient.newCall(req)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resume(null)
            }
            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        if (cont.isActive) cont.resume(null)
                        return
                    }
                    val obj = runCatching {
                        JSONObject(res.body.string()).optJSONObject("result")
                    }.getOrNull()
                    if (cont.isActive) cont.resume(obj)
                }
            }
        })
    }

    suspend fun updateTimelapseSettingsJson(body: JSONObject): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(false to "Offline")
                return@suspendCancellableCoroutine
            }
            val req = Request.Builder()
                .url("$base/machine/timelapse/settings")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }

    suspend fun renderTimelapse(): Pair<Boolean, String?> =
        postSimpleSuspend("/machine/timelapse/render") {}

    private suspend fun postSimpleSuspend(path: String, onSuccess: () -> Unit): Pair<Boolean, String?> =
        suspendCancellableCoroutine { cont ->
            val base = baseHttpUrl()
            if (base.isBlank()) {
                cont.resume(false to "Offline")
                return@suspendCancellableCoroutine
            }
            val req = Request.Builder().url("$base$path").post("".toRequestBody(null)).build()
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(false to (e.message ?: "Chyba sítě"))
                }
                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (res.isSuccessful) onSuccess()
                        if (cont.isActive) cont.resume(res.isSuccessful to if (res.isSuccessful) null else "HTTP ${res.code}")
                    }
                }
            })
        }
}
