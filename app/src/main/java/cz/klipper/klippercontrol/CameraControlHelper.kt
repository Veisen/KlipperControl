package cz.klipper.klippercontrol

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class CamControlMenuOption(
    val value: Int,
    val label: String
)

data class V4l2ControlItem(
    val name: String,
    val type: String, // "int" | "bool" | "menu"
    val min: Int = 0,
    val max: Int = 0,
    val step: Int = 1,
    val defaultValue: Int = 0,
    val value: Int = 0,
    val readonly: Boolean = false,
    val inactive: Boolean = false,
    val menu: List<CamControlMenuOption> = emptyList()
)

data class V4l2ControlsSnapshot(
    val driverInfo: String = "",
    val controls: List<V4l2ControlItem> = emptyList()
)

val MjpegFpsPresets: List<Int> = listOf(0, 1, 2, 5, 10, 15, 25, 30)

fun withMjpegFps(url: String, fps: Int): String {
    val cleanUrl = url.trim()
    if (cleanUrl.isBlank()) return ""
    val pathOnly = cleanUrl.substringBefore("?").lowercase()
    if (!pathOnly.contains(".mjpg") && !pathOnly.contains(".mjpeg")) {
        return cleanUrl
    }
    val base = cleanUrl.substringBefore("?")
    val query = cleanUrl.substringAfter("?", "")
    val params = if (query.isBlank()) {
        mutableListOf()
    } else {
        query.split("&")
            .filter { it.isNotBlank() && !it.startsWith("fps=", ignoreCase = true) }
            .toMutableList()
    }
    val clamped = fps.coerceIn(0, 60)
    if (clamped > 0) {
        params.add("fps=$clamped")
    } else if (pathOnly.contains("/stream.mjpg")) {
        params.add("fps=5")
    }
    return if (params.isEmpty()) base else "$base?${params.joinToString("&")}"
}

fun derivePrimaryAndAltMjpegUrls(
    cam: WebcamInfo?,
    profileCamBase: String,
    mjpegFps: Int
): Pair<String, String> {
    val rawStream = cam?.streamUrl?.trim().orEmpty()
    val rawSnap = cam?.snapshotUrl?.trim().orEmpty()
    val base = profileCamBase.trim().trimEnd('/')

    val (primaryBase, altBase) = when {
        cam?.detectedProtocol == WebcamProtocol.MJPEG || cam?.detectedProtocol == WebcamProtocol.ADAPTIVE_MJPEG -> {
            val p = rawStream.ifBlank { if (base.isNotBlank()) "$base/webcam/stream.mjpg" else "" }
            val a = when {
                p.contains("/stream.mjpg", ignoreCase = true) -> p.replace("/stream.mjpg", "/?action=stream", ignoreCase = true)
                p.contains("/?action=stream", ignoreCase = true) -> p.replace("/?action=stream", "/stream.mjpg", ignoreCase = true)
                p.contains("?action=stream", ignoreCase = true) -> p.replace("?action=stream", "/stream.mjpg", ignoreCase = true)
                else -> ""
            }
            p to a
        }
        rawStream.contains("/webrtc", ignoreCase = true) && !rawStream.contains("/api/webrtc", ignoreCase = true) -> {
            val prefix = rawStream.substringBefore("/webrtc").trimEnd('/')
            if (rawSnap.contains("action=snapshot", ignoreCase = true)) {
                "$prefix/?action=stream" to "$prefix/stream.mjpg"
            } else {
                "$prefix/stream.mjpg" to "$prefix/?action=stream"
            }
        }
        rawStream.contains("/api/webrtc", ignoreCase = true) -> {
            rawStream.replace("/api/webrtc", "/api/stream.mjpeg", ignoreCase = true) to ""
        }
        base.isNotBlank() -> {
            "$base/webcam/stream.mjpg" to "$base/webcam/?action=stream"
        }
        else -> "" to ""
    }

    val pOut = withMjpegFps(primaryBase, mjpegFps)
    val aOut = withMjpegFps(altBase, mjpegFps).let { if (it == pOut) "" else it }
    return pOut to aOut
}

fun derivePrimaryAndAltSnapshotUrls(
    cam: WebcamInfo?,
    profileCamBase: String
): Pair<String, String> {
    val rawStream = cam?.streamUrl?.trim().orEmpty()
    val rawSnap = cam?.snapshotUrl?.trim().orEmpty()
    val base = profileCamBase.trim().trimEnd('/')

    val primary = rawSnap.ifBlank {
        when {
            rawStream.contains("action=stream", ignoreCase = true) ->
                rawStream.replace("action=stream", "action=snapshot", ignoreCase = true)
            rawStream.contains("/stream.mjpg", ignoreCase = true) ->
                rawStream.substringBefore("?").replace("/stream.mjpg", "/snapshot.jpg", ignoreCase = true)
            rawStream.contains("/webrtc", ignoreCase = true) && !rawStream.contains("/api/webrtc", ignoreCase = true) ->
                rawStream.substringBefore("/webrtc").trimEnd('/') + "/snapshot.jpg"
            rawStream.contains("/api/webrtc", ignoreCase = true) ->
                rawStream.replace("/api/webrtc", "/api/frame.jpeg", ignoreCase = true)
            base.isNotBlank() -> "$base/webcam/snapshot.jpg"
            else -> ""
        }
    }
    if (primary.isBlank()) return "" to ""
    val alt = when {
        primary.contains("/?action=snapshot", ignoreCase = true) ->
            primary.replace("/?action=snapshot", "/snapshot.jpg", ignoreCase = true)
        primary.contains("?action=snapshot", ignoreCase = true) ->
            primary.replace("?action=snapshot", "/snapshot.jpg", ignoreCase = true)
        primary.contains("/snapshot.jpg", ignoreCase = true) ->
            primary.replace("/snapshot.jpg", "/?action=snapshot", ignoreCase = true)
        else -> ""
    }.let { if (it == primary) "" else it }
    return primary to alt
}

fun deriveV4l2ControlUrl(cam: WebcamInfo?, profileCamBase: String): String {
    if (cam?.isRemoteScreen == true) return ""
    val candidates = listOf(cam?.streamUrl.orEmpty(), cam?.snapshotUrl.orEmpty())
    for (raw in candidates) {
        val u = raw.trim()
        if (!u.startsWith("http://", ignoreCase = true) && !u.startsWith("https://", ignoreCase = true)) continue
        val low = u.lowercase()
        if (low.contains("/api/webrtc") || low.contains("/api/frame.jpeg") || low.contains("/api/stream.") ||
            low.contains("/janus") || low.contains("/screen") || low.endsWith("/gui") || low.contains("/multiace")
        ) continue

        val uri = runCatching { URI(u) }.getOrNull() ?: continue
        val scheme = uri.scheme ?: continue
        val auth = uri.rawAuthority ?: continue
        var path = uri.rawPath.orEmpty().trimEnd('/')
        val suffixes = listOf("/stream.mjpg", "/stream.mjpeg", "/webrtc", "/snapshot.jpg", "/control")
        for (sfx in suffixes) {
            if (path.endsWith(sfx, ignoreCase = true)) {
                path = path.dropLast(sfx.length)
                break
            }
        }
        val cleanPrefix = "$scheme://$auth${path.trimEnd('/')}"
        return if (path.isBlank()) "$cleanPrefix/webcam/control" else "$cleanPrefix/control"
    }
    val base = profileCamBase.trim().trimEnd('/')
    return if (base.isNotBlank()) "$base/webcam/control" else ""
}

private val camControlHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()
}

private fun formatAuthHeader(token: String): String? {
    val clean = token.trim()
    if (clean.isBlank()) return null
    return if (clean.startsWith("Bearer ", true) || clean.startsWith("Basic ", true)) clean else "Bearer $clean"
}

private fun executeV4l2Rpc(
    controlUrl: String,
    remoteToken: String,
    method: String,
    params: JSONObject? = null
): Result<JSONObject> {
    if (controlUrl.isBlank()) return Result.failure(IllegalArgumentException("Chybí URL kamery"))
    val payload = JSONObject().apply {
        put("jsonrpc", "2.0")
        put("id", 1)
        put("method", method)
        if (params != null) put("params", params)
    }
    val reqBuilder = Request.Builder()
        .url(controlUrl)
        .post(payload.toString().toRequestBody("application/json".toMediaType()))
    if (controlUrl.startsWith("https://", ignoreCase = true)) {
        formatAuthHeader(remoteToken)?.let { reqBuilder.header("Authorization", it) }
    }
    return try {
        camControlHttpClient.newCall(reqBuilder.build()).execute().use { res ->
            val bodyStr = res.body.string()
            if (!res.isSuccessful) {
                return Result.failure(IOException("HTTP ${res.code}"))
            }
            val trimmed = bodyStr.trim()
            if (!trimmed.startsWith("{")) {
                return Result.failure(IOException("Neplatná odpověď serveru"))
            }
            val json = JSONObject(trimmed)
            val errObj = json.optJSONObject("error")
            if (errObj != null) {
                return Result.failure(IOException(errObj.optString("message", "JSON-RPC chyba")))
            }
            Result.success(json.optJSONObject("result") ?: JSONObject())
        }
    } catch (t: Throwable) {
        Result.failure(t)
    }
}

suspend fun fetchV4l2Controls(controlUrl: String, remoteToken: String): Result<V4l2ControlsSnapshot> =
    withContext(Dispatchers.IO) {
        val listRes = executeV4l2Rpc(controlUrl, remoteToken, "list")
        if (listRes.isFailure) return@withContext Result.failure(listRes.exceptionOrNull()!!)
        val resObj = listRes.getOrThrow()
        val arr = resObj.optJSONArray("controls")
        val items = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name", "").trim()
                    if (name.isBlank()) continue
                    val type = o.optString("type", "int").trim().lowercase()
                    val intVal = when (val rawVal = o.opt("value")) {
                        is Boolean -> if (rawVal) 1 else 0
                        is Number -> rawVal.toInt()
                        null -> 0
                        else -> o.optInt("value", 0)
                    }
                    val intDef = when (val rawDef = o.opt("default")) {
                        is Boolean -> if (rawDef) 1 else 0
                        is Number -> rawDef.toInt()
                        null -> 0
                        else -> o.optInt("default", 0)
                    }
                    val menuArr = o.optJSONArray("menu")
                    val menuItems = buildList {
                        if (menuArr != null) {
                            for (m in 0 until menuArr.length()) {
                                val mo = menuArr.optJSONObject(m) ?: continue
                                add(
                                    CamControlMenuOption(
                                        value = mo.optInt("value", 0),
                                        label = mo.optString("label", mo.optInt("value", 0).toString())
                                    )
                                )
                            }
                        }
                    }
                    add(
                        V4l2ControlItem(
                            name = name,
                            type = type,
                            min = o.optInt("min", 0),
                            max = o.optInt("max", 0),
                            step = o.optInt("step", 1).coerceAtLeast(1),
                            defaultValue = intDef,
                            value = intVal,
                            readonly = o.optBoolean("readonly", false),
                            inactive = o.optBoolean("inactive", false),
                            menu = menuItems
                        )
                    )
                }
            }
        }
        val driverInfo = executeV4l2Rpc(controlUrl, remoteToken, "info")
            .getOrNull()
            ?.optString("info", "")
            ?.trim()
            .orEmpty()
        Result.success(V4l2ControlsSnapshot(driverInfo = driverInfo, controls = items))
    }

suspend fun setV4l2Control(
    controlUrl: String,
    remoteToken: String,
    name: String,
    value: Any
): Result<Unit> = withContext(Dispatchers.IO) {
    executeV4l2Rpc(
        controlUrl = controlUrl,
        remoteToken = remoteToken,
        method = "set",
        params = JSONObject().put("name", name).put("value", value)
    ).map { }
}

suspend fun resetV4l2Controls(controlUrl: String, remoteToken: String): Result<Unit> =
    withContext(Dispatchers.IO) {
        executeV4l2Rpc(controlUrl, remoteToken, "reset").map { }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AndroidCameraSettingsDialog(
    isSnapmakerCloud: Boolean,
    isRemoteScreen: Boolean,
    controlUrl: String,
    remoteToken: String,
    mjpegFps: Int,
    cfCamMode: String,
    snapshotIntervalMs: Long,
    onMjpegFpsChange: (Int) -> Unit,
    onCfCamModeChange: (String) -> Unit,
    onSnapshotIntervalChange: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val canQueryV4l2 = !isSnapmakerCloud && !isRemoteScreen && controlUrl.isNotBlank()

    var loading by remember(controlUrl) { mutableStateOf(canQueryV4l2) }
    var busyAction by remember { mutableStateOf(false) }
    var v4l2Error by remember(controlUrl) { mutableStateOf<String?>(null) }
    var driverInfo by remember(controlUrl) { mutableStateOf("") }
    var controls by remember(controlUrl) { mutableStateOf<List<V4l2ControlItem>>(emptyList()) }
    var sliderDrafts by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(canQueryV4l2, controlUrl, remoteToken, reloadNonce) {
        if (!canQueryV4l2) {
            loading = false
            controls = emptyList()
            driverInfo = ""
            v4l2Error = null
            return@LaunchedEffect
        }
        loading = true
        v4l2Error = null
        fetchV4l2Controls(controlUrl, remoteToken)
            .onSuccess { snap ->
                driverInfo = snap.driverInfo
                controls = snap.controls
                sliderDrafts = emptyMap()
            }
            .onFailure { err ->
                controls = emptyList()
                v4l2Error = err.message
            }
        loading = false
    }

    fun applyControlValue(item: V4l2ControlItem, rawValue: Any, displayInt: Int) {
        scope.launch {
            busyAction = true
            setV4l2Control(controlUrl, remoteToken, item.name, rawValue)
                .onSuccess {
                    controls = controls.map { if (it.name == item.name) it.copy(value = displayInt) else it }
                    v4l2Error = null
                }
                .onFailure { err ->
                    v4l2Error = err.message
                }
            busyAction = false
        }
    }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.camSettingsTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    s.camStreamSettingsTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                if (isSnapmakerCloud) {
                    Text(
                        s.camSnapmakerModeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(s.mjpegFpsLabel, style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MjpegFpsPresets.forEach { fps ->
                            FilterChip(
                                selected = mjpegFps == fps,
                                onClick = { onMjpegFpsChange(fps) },
                                label = { Text(if (fps == 0) s.mjpegFpsAuto else "$fps") }
                            )
                        }
                    }

                    Text(s.cfCamModeLabel, style = MaterialTheme.typography.labelMedium)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = cfCamMode != "snapshot",
                            onClick = { onCfCamModeChange("mjpeg") },
                            label = { Text(s.cfCamModeMjpeg, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = cfCamMode == "snapshot",
                            onClick = { onCfCamModeChange("snapshot") },
                            label = { Text(s.cfCamModeSnapshot, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(s.snapshotIntervalLabel, style = MaterialTheme.typography.labelMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(500L to "0.5 s", 1000L to "1 s", 2000L to "2 s", 5000L to "5 s").forEach { (ms, lbl) ->
                        FilterChip(
                            selected = snapshotIntervalMs == ms,
                            onClick = { onSnapshotIntervalChange(ms) },
                            label = { Text(lbl, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (!isSnapmakerCloud && !isRemoteScreen) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                s.camV4l2Title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (driverInfo.isNotBlank()) {
                                Text(
                                    "${s.camControlsDriver}: $driverInfo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                enabled = !loading && !busyAction,
                                onClick = { reloadNonce++ }
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = s.refresh)
                            }
                            if (controls.isNotEmpty()) {
                                TextButton(
                                    enabled = !loading && !busyAction,
                                    onClick = {
                                        scope.launch {
                                            busyAction = true
                                            resetV4l2Controls(controlUrl, remoteToken)
                                                .onSuccess { reloadNonce++ }
                                                .onFailure { v4l2Error = it.message }
                                            busyAction = false
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(s.camControlsReset, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    if (loading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(s.camControlsLoading, style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (controls.isEmpty()) {
                        Text(
                            text = v4l2Error?.let { "${s.camControlsEmpty} ($it)" } ?: s.camControlsEmpty,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        v4l2Error?.let { err ->
                            Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        controls.forEach { ctrl ->
                            val enabled = !ctrl.readonly && !ctrl.inactive && !busyAction
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            ctrl.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (ctrl.value != ctrl.defaultValue) {
                                            Text(
                                                "${s.camControlsDefault}: ${ctrl.defaultValue}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    when (ctrl.type) {
                                        "bool" -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    if (ctrl.value != 0) "ON" else "OFF",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                                Switch(
                                                    checked = ctrl.value != 0,
                                                    enabled = enabled,
                                                    onCheckedChange = { checked ->
                                                        applyControlValue(ctrl, checked, if (checked) 1 else 0)
                                                    }
                                                )
                                            }
                                        }
                                        "menu" -> {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                ctrl.menu.forEach { opt ->
                                                    FilterChip(
                                                        selected = ctrl.value == opt.value,
                                                        enabled = enabled,
                                                        onClick = { applyControlValue(ctrl, opt.value, opt.value) },
                                                        label = { Text(opt.label) }
                                                    )
                                                }
                                            }
                                        }
                                        else -> {
                                            val draftVal = sliderDrafts[ctrl.name]
                                            val shownInt = draftVal?.roundToInt() ?: ctrl.value
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                FilledTonalIconButton(
                                                    enabled = enabled && ctrl.value > ctrl.min,
                                                    onClick = {
                                                        val next = (ctrl.value - ctrl.step).coerceIn(ctrl.min, ctrl.max)
                                                        applyControlValue(ctrl, next, next)
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Text("−", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                }
                                                if (ctrl.max > ctrl.min) {
                                                    Slider(
                                                        value = (draftVal ?: ctrl.value.toFloat()).coerceIn(
                                                            ctrl.min.toFloat(),
                                                            ctrl.max.toFloat()
                                                        ),
                                                        onValueChange = { v ->
                                                            sliderDrafts = sliderDrafts + (ctrl.name to v)
                                                        },
                                                        onValueChangeFinished = {
                                                            val raw = sliderDrafts[ctrl.name] ?: return@Slider
                                                            val snapped = (
                                                                ctrl.min + ((raw - ctrl.min) / ctrl.step).roundToInt() * ctrl.step
                                                                ).coerceIn(ctrl.min, ctrl.max)
                                                            sliderDrafts = sliderDrafts - ctrl.name
                                                            applyControlValue(ctrl, snapped, snapped)
                                                        },
                                                        valueRange = ctrl.min.toFloat()..ctrl.max.toFloat(),
                                                        enabled = enabled,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                } else {
                                                    Spacer(Modifier.weight(1f))
                                                }
                                                FilledTonalIconButton(
                                                    enabled = enabled && ctrl.value < ctrl.max,
                                                    onClick = {
                                                        val next = (ctrl.value + ctrl.step).coerceIn(ctrl.min, ctrl.max)
                                                        applyControlValue(ctrl, next, next)
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Add, contentDescription = "+")
                                                }
                                                Text(
                                                    text = "$shownInt",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text(s.close) }
        }
    )
}
