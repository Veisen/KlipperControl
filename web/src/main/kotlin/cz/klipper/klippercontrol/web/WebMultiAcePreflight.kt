package cz.klipper.klippercontrol.web

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

class PreflightException(message: String) : Exception(message)
class PreflightMismatchException(message: String) : Exception(message)

data class PreflightFilamentRow(
    val t: Int,
    val material: String,
    val hex: String,
    val name: String,
    val nozzle: Double?
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("t", t)
        put("material", material)
        put("hex", hex)
        put("name", name)
        if (nozzle != null) put("nozzle", nozzle)
    }
}

data class PreflightTargetRow(
    val id: String,
    val kind: String,
    val ace: Int?,
    val slot: Int?,
    val head: Int,
    val material: String,
    val color: String,
    val name: String,
    val loaded: Boolean,
    val nozzle: Double?
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("kind", kind)
        if (ace != null) put("ace", ace)
        if (slot != null) put("slot", slot)
        put("head", head)
        put("material", material)
        put("color", color)
        put("name", name)
        put("loaded", loaded)
        if (nozzle != null) put("nozzle", nozzle)
    }
}

data class PreflightPlanOption(
    val id: String,
    val label: String,
    val mapping: Map<String, String>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("mapping", JSONObject().apply {
            mapping.forEach { (k, v) -> put(k, v) }
        })
    }
}

data class PreflightPickerModel(
    val mode: String,
    val filename: String,
    val reason: String,
    val filaments: List<PreflightFilamentRow>,
    val targets: List<PreflightTargetRow>,
    val plans: List<PreflightPlanOption>,
    val defaultPlan: String,
    val defaults: Map<String, String>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("mode", mode)
        put("filename", filename)
        put("reason", reason)
        put("filaments", JSONArray().apply { filaments.forEach { put(it.toJson()) } })
        put("targets", JSONArray().apply { targets.forEach { put(it.toJson()) } })
        put("plans", JSONArray().apply { plans.forEach { put(it.toJson()) } })
        put("default_plan", defaultPlan)
        put("defaults", JSONObject().apply { defaults.forEach { (k, v) -> put(k, v) } })
    }
}

data class PreflightLiveSlot(
    val ace: Int,
    val slot: Int,
    val material: String,
    val color: String,
    val name: String
)

data class PreflightLiveSnapshot(
    val mode: String,
    val liveSlots: List<PreflightLiveSlot>,
    val headCtx: JSONObject,
    val canonicalKey: String
)

data class PreflightGcodeMeta(
    val settings: Map<String, String>,
    val usedTools: Set<Int>
)

sealed class PreflightPrepared {
    abstract val origin: String
    abstract val bearerToken: String?
    abstract val mode: String
    abstract val originalFilename: String
    abstract val report: JSONObject
    abstract val live: PreflightLiveSnapshot
    abstract val ejectSupported: Boolean

    data class Ready(
        override val origin: String,
        override val bearerToken: String?,
        override val mode: String,
        override val originalFilename: String,
        override val report: JSONObject,
        override val live: PreflightLiveSnapshot,
        override val ejectSupported: Boolean,
        val assignment: Map<String, Any>,
        val planName: String
    ) : PreflightPrepared()

    data class PickerRequired(
        override val origin: String,
        override val bearerToken: String?,
        override val mode: String,
        override val originalFilename: String,
        override val report: JSONObject,
        override val live: PreflightLiveSnapshot,
        override val ejectSupported: Boolean,
        val picker: PreflightPickerModel
    ) : PreflightPrepared()
}

data class PreflightExecutionResult(
    val rewrittenBytes: ByteArray,
    val preparedFilename: String,
    val liveCanonicalKey: String,
    val origin: String,
    val bearerToken: String?,
    val resetMapScript: String
)

object WebMultiAcePreflight {
    const val MAX_FILE_BYTES = 110L * 1024L * 1024L
    const val MAX_RESULT_BYTES = 128L * 1024L * 1024L
    const val DEADLINE_MS = 240_000L
    const val NEAR_DELTA_E = 25.0
    private const val API = "/multiace/api"
    private val PROCESSED_MARKER = "; multiACE processed:".toByteArray(Charsets.US_ASCII)
    private val HEX_COLOR_RE = Regex("^#[0-9a-fA-F]{6}$")
    private val HEX32_RE = Regex("^[0-9a-f]{32}$")
    private val STAGED_RE = Regex("-u1ma-[a-f0-9]{16}\\.gcode$")
    private val VERSION_RE = Regex("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?(?:-pre)?(?:\\+[0-9a-f]{7,40})?$")
    private val SETTING_RE = Regex("^;\\s*([A-Za-z0-9_]+)\\s*=\\s*(.*)$")
    private val TOOL_RE = Regex("^T(\\d+)(?:\\s|;|$)")
    private val REF_RE = Regex("^#/components/schemas/[A-Za-z0-9_]+$")
    private val random = SecureRandom()

    private val PLAN_LABELS = mapOf(
        "loadout" to "As loaded",
        "optimize" to "Optimize",
        "layer" to "Layer",
        "color" to "Color",
        "slicer" to "Slicer"
    )

    private const val MSG_COMPAT = "multiACE 1.94 or newer with the return-only preflight API is required; nothing was started"
    private const val MSG_INVALID = "multiACE returned an incomplete or unsafe preflight answer; nothing was started"
    private const val MSG_CHANGED = "multiACE's slots, wiring or nozzles changed; run print setup again; nothing was started"
    private const val MSG_MISMATCH = "multiACE has no matching spool for every filament under the current tolerance; use manual selection"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    fun enabled(preflightEnabled: Boolean, multiAceMode: String?): Boolean {
        val m = multiAceMode?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return preflightEnabled && (m == "head" || m == "multi")
    }

    fun resetMapScript(): String =
        (0 until 4).joinToString("\n") { "SET_PRINT_EXTRUDER_MAP CONFIG_EXTRUDER=$it MAP_EXTRUDER=$it" }

    fun refuseStagedReprint(filenameOrPath: String) {
        if (STAGED_RE.containsMatchIn(filenameOrPath.trim())) {
            throw PreflightException(MSG_CHANGED)
        }
    }

    fun preparedName(filename: String): String {
        val base = filename.substringAfterLast('/').substringAfterLast('\\')
        val dot = base.lastIndexOf('.')
        val stem = (if (dot > 0) base.substring(0, dot) else base).take(80).ifBlank { "job" }
        val bytes = ByteArray(8)
        random.nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return "$stem-u1ma-$hex.gcode"
    }

    fun resolveOrigin(profile: PrinterProfile): String {
        val raw = profile.effectiveEndpoint().trim()
        if (raw.isBlank()) return ""
        val normalized = if (raw.contains("://")) raw else "http://$raw"
        return runCatching {
            val uri = URI(normalized)
            val scheme = if (uri.scheme.equals("https", true)) "https" else "http"
            var host = uri.host.orEmpty()
            if (host.isBlank()) return raw.trimEnd('/')
            if (host.contains(":") && !host.startsWith("[")) {
                host = "[$host]"
            }
            val port = uri.port
            val dropPort = port <= 0 ||
                port == 7125 ||
                port == 7126 ||
                (scheme == "http" && port == 80) ||
                (scheme == "https" && port == 443)
            if (dropPort) "$scheme://$host" else "$scheme://$host:$port"
        }.getOrElse { raw.trimEnd('/') }
    }

    fun deltaE(hex1: String, hex2: String): Double {
        val (l1, a1, b1) = hexToLab(hex1)
        val (l2, a2, b2) = hexToLab(hex2)
        val dl = l1 - l2
        val da = a1 - a2
        val db = b1 - b2
        return sqrt(dl * dl + da * da + db * db)
    }

    private fun hexToLab(hex: String): Triple<Double, Double, Double> {
        val clean = hex.trim().removePrefix("#")
        val r8 = clean.substring(0, 2).toInt(16) / 255.0
        val g8 = clean.substring(2, 4).toInt(16) / 255.0
        val b8 = clean.substring(4, 6).toInt(16) / 255.0
        fun lin(c: Double): Double = if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        val r = lin(r8)
        val g = lin(g8)
        val b = lin(b8)
        val x = (r * 0.4124564 + g * 0.3575761 + b * 0.1804375) * 100.0
        val y = (r * 0.2126729 + g * 0.7151522 + b * 0.0721750) * 100.0
        val z = (r * 0.0193339 + g * 0.1191920 + b * 0.9503041) * 100.0
        fun f(t: Double): Double = if (t > 0.008856) t.pow(1.0 / 3.0) else (7.787 * t + 16.0 / 116.0)
        val fx = f(x / 95.047)
        val fy = f(y / 100.000)
        val fz = f(z / 108.883)
        return Triple(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
    }

    fun colourOk(targetColour: String?, filamentHex: String?, tolerance: String): Pair<Boolean, Double> {
        if (tolerance == "material") return true to 0.0
        val fh = filamentHex?.trim().orEmpty()
        val tc = targetColour?.trim().orEmpty()
        if (!HEX_COLOR_RE.matches(fh) || !HEX_COLOR_RE.matches(tc)) return false to 999.0
        if (tc.equals(fh, ignoreCase = true)) return true to 0.0
        val de = deltaE(tc, fh)
        if (tolerance == "exact") return false to de
        return (de <= NEAR_DELTA_E) to de
    }

    fun parseGcodeMetadata(bytes: ByteArray): PreflightGcodeMeta {
        val settings = LinkedHashMap<String, String>()
        val usedTools = LinkedHashSet<Int>()
        val text = bytes.toString(Charsets.UTF_8)
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith(";")) {
                val m = SETTING_RE.matchEntire(line)
                if (m != null) {
                    settings[m.groupValues[1]] = m.groupValues[2].trim()
                }
            } else {
                val tm = TOOL_RE.find(line)
                if (tm != null) {
                    tm.groupValues[1].toIntOrNull()?.let { usedTools.add(it) }
                }
            }
        }
        return PreflightGcodeMeta(settings, usedTools)
    }

    private fun splitSettingList(raw: String?): List<String> {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return emptyList()
        val delim = if (s.contains(';')) ';' else ','
        return s.split(delim).map { it.trim().removeSurrounding("\"") }
    }

    fun slicedNozzles(settings: Map<String, String>): List<String> {
        val raw = settings["nozzle_type"] ?: settings["extruder_nozzle_type"] ?: return emptyList()
        return splitSettingList(raw).map { item ->
            val low = item.lowercase(Locale.ROOT)
            when {
                low.contains("high_flow") || low.contains("high-flow") || low == "hf" -> "high_flow"
                low == "standard" -> "standard"
                else -> ""
            }
        }
    }

    fun checkRequirements(meta: PreflightGcodeMeta, report: JSONObject): List<String> {
        val types = splitSettingList(meta.settings["filament_type"])
        val colours = splitSettingList(meta.settings["filament_colour"])
        val nozzles = splitSettingList(meta.settings["nozzle_diameter"]).map { it.toDoubleOrNull() }
        val rows = report.optJSONArray("slicer_colors") ?: throw PreflightException(MSG_INVALID)
        if (rows.length() == 0) throw PreflightException(MSG_INVALID)
        val reportNozzles = report.optJSONObject("nozzles") ?: JSONObject()
        val actual = HashSet<Int>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: throw PreflightException(MSG_INVALID)
            val tObj = row.opt("t")
            if (tObj !is Number) throw PreflightException(MSG_INVALID)
            val t = tObj.toInt()
            if (t < 0 || !actual.add(t)) throw PreflightException(MSG_INVALID)
            val minLen = minOf(types.size, colours.size, nozzles.size)
            if (t >= minLen) {
                throw PreflightMismatchException("T${t + 1}: filament metadata missing in G-code")
            }
            val rowMat = row.optString("material", "").trim()
            if (!rowMat.equals(types[t].trim(), ignoreCase = true)) {
                throw PreflightMismatchException("T${t + 1}: slicer material ${types[t]} != report $rowMat")
            }
            val rowHex = row.optString("hex", "").trim()
            if (!rowHex.equals(colours[t].trim(), ignoreCase = true)) {
                throw PreflightMismatchException("T${t + 1}: slicer colour ${colours[t]} != report $rowHex")
            }
            val repNoz = reportNozzles.optDouble(t.toString(), Double.NaN)
            val gNoz = nozzles[t]
            if (gNoz == null || repNoz.isNaN() || abs(repNoz - gNoz) > 1e-4) {
                throw PreflightMismatchException("T${t + 1}: nozzle diameter mismatch")
            }
        }
        val missingTools = meta.usedTools.filter { it !in actual }.sorted()
        if (missingTools.isNotEmpty()) {
            val missing = missingTools.joinToString(", ") { "T${it + 1}" }
            throw PreflightMismatchException("used tools missing from preflight report: $missing")
        }
        return slicedNozzles(meta.settings)
    }

    fun canonicalSnapshotKey(liveJson: JSONObject): String {
        val ctx = liveJson.optJSONObject("head_ctx") ?: JSONObject()
        val mode = if (ctx.optString("mode") in listOf("head", "multi")) ctx.optString("mode") else "multi"
        val slots = liveJson.optJSONArray("live_slots") ?: JSONArray()
        val slotList = mutableListOf<String>()
        for (i in 0 until slots.length()) {
            val s = slots.optJSONObject(i) ?: continue
            slotList += "${s.optInt("ace")}-${s.optInt("slot")}:${s.optString("material").trim()}:${s.optString("color").trim().lowercase(Locale.ROOT)}:${s.optString("name").trim()}"
        }
        slotList.sort()
        val sortedCtx = canonicalJson(ctx)
        return "$mode|[${slotList.joinToString(";")}]|$sortedCtx"
    }

    private fun canonicalJson(v: Any?): String = when (v) {
        is JSONObject -> {
            val keys = v.keys().asSequence().toList().sorted()
            keys.joinToString(",", "{", "}") { k -> "\"$k\":${canonicalJson(v.opt(k))}" }
        }
        is JSONArray -> {
            (0 until v.length()).joinToString(",", "[", "]") { i -> canonicalJson(v.opt(i)) }
        }
        is String -> JSONObject.quote(v)
        null, JSONObject.NULL -> "null"
        else -> v.toString()
    }

    fun parseLiveSnapshot(liveJson: JSONObject): PreflightLiveSnapshot {
        val ctx = liveJson.optJSONObject("head_ctx") ?: JSONObject()
        val rawMode = ctx.optString("mode", "multi")
        val mode = if (rawMode == "head" || rawMode == "multi") rawMode else "multi"
        val slotsArr = liveJson.optJSONArray("live_slots") ?: throw PreflightException(MSG_INVALID)
        if (slotsArr.length() == 0) throw PreflightException(MSG_INVALID)

        val connected = HashSet<Int>()
        if (mode == "head") {
            val headNozzles = ctx.optJSONObject("head_nozzles") ?: throw PreflightException(MSG_INVALID)
            val headAce = ctx.optJSONObject("head_ace") ?: throw PreflightException(MSG_INVALID)
            val connArr = ctx.optJSONArray("connected_aces") ?: throw PreflightException(MSG_INVALID)
            if (connArr.length() == 0) throw PreflightException(MSG_INVALID)
            for (i in 0 until connArr.length()) {
                val n = connArr.opt(i) as? Number ?: throw PreflightException(MSG_INVALID)
                val idx = n.toInt()
                if (idx !in 0..3 || !connected.add(idx)) throw PreflightException(MSG_INVALID)
            }
            ctx.optJSONArray("ace_heads")?.let { ah ->
                for (i in 0 until ah.length()) {
                    val h = (ah.opt(i) as? Number)?.toInt() ?: throw PreflightException(MSG_INVALID)
                    if (h !in 0..3) throw PreflightException(MSG_INVALID)
                }
            }
            for (k in headAce.keys()) {
                if (k !in setOf("0", "1", "2", "3")) throw PreflightException(MSG_INVALID)
                val v = (headAce.opt(k) as? Number)?.toInt() ?: throw PreflightException(MSG_INVALID)
                if (v !in 0..3) throw PreflightException(MSG_INVALID)
            }
            if (headNozzles.length() == 0) throw PreflightException(MSG_INVALID)
        } else {
            val connArr = ctx.optJSONArray("connected_aces")
            if (connArr != null && connArr.length() > 0) {
                for (i in 0 until connArr.length()) {
                    (connArr.opt(i) as? Number)?.toInt()?.takeIf { it in 0..3 }?.let { connected.add(it) }
                }
            }
            if (connected.isEmpty()) connected.addAll(listOf(0, 1, 2, 3))
        }

        val seen = HashSet<Pair<Int, Int>>()
        val slots = mutableListOf<PreflightLiveSlot>()
        for (i in 0 until slotsArr.length()) {
            val s = slotsArr.optJSONObject(i) ?: throw PreflightException(MSG_INVALID)
            val ace = (s.opt("ace") as? Number)?.toInt() ?: throw PreflightException(MSG_INVALID)
            val slot = (s.opt("slot") as? Number)?.toInt() ?: throw PreflightException(MSG_INVALID)
            val mat = s.optString("material", "").trim()
            val col = s.optString("color", "").trim()
            if (ace !in 0..3 || slot !in 0..3 || ace !in connected || mat.isEmpty() || !HEX_COLOR_RE.matches(col) || !seen.add(ace to slot)) {
                throw PreflightException(MSG_INVALID)
            }
            slots += PreflightLiveSlot(
                ace = ace,
                slot = slot,
                material = mat,
                color = col,
                name = s.optString("name", "").trim()
            )
        }
        return PreflightLiveSnapshot(
            mode = mode,
            liveSlots = slots,
            headCtx = ctx,
            canonicalKey = canonicalSnapshotKey(liveJson)
        )
    }

    fun planHead(
        report: JSONObject,
        live: PreflightLiveSnapshot,
        nozzleKinds: List<String> = emptyList(),
        requireToken: Boolean = true,
        tolerance: String = "exact"
    ): Pair<Map<String, Any>, String> {
        if (!report.optBoolean("head_mode", false) || report.optString("topology") != "head") {
            throw PreflightException(MSG_INVALID)
        }
        if (requireToken && !HEX32_RE.matches(report.optString("token", ""))) {
            throw PreflightException(MSG_INVALID)
        }
        val plan = report.optJSONObject("plans")?.optJSONObject("loadout")
            ?: throw PreflightMismatchException("multiACE could not build a feasible loadout plan for all filaments")
        val rows = plan.optJSONArray("mapping")
        val targets = report.optJSONArray("targets")
        val filaments = report.optJSONArray("slicer_colors")
        if (!plan.optBoolean("feasible", false) || rows == null || rows.length() == 0 || targets == null || targets.length() == 0 || filaments == null || filaments.length() == 0) {
            throw PreflightMismatchException("multiACE could not build a feasible loadout plan for all filaments")
        }

        val byId = HashMap<String, JSONObject>()
        for (i in 0 until targets.length()) {
            val t = targets.optJSONObject(i) ?: throw PreflightException(MSG_INVALID)
            val id = t.optString("id", "")
            val head = (t.opt("head") as? Number)?.toInt()
            if (id.isEmpty() || id in byId || head == null || head !in 0..3) throw PreflightException(MSG_INVALID)
            byId[id] = t
        }
        val byT = HashMap<Int, JSONObject>()
        for (i in 0 until filaments.length()) {
            val f = filaments.optJSONObject(i) ?: throw PreflightException(MSG_INVALID)
            val t = (f.opt("t") as? Number)?.toInt()
            if (t == null || t < 0 || t in byT) throw PreflightException(MSG_INVALID)
            byT[t] = f
        }
        val maxCopies = if (live.headCtx.has("max_copies") && !live.headCtx.isNull("max_copies")) live.headCtx.optInt("max_copies", 1) else 1
        if (maxCopies != 1) throw PreflightException(MSG_INVALID)

        val badTiers = if (tolerance == "exact") setOf("fallback", "duplicate", "no_slot") else setOf("duplicate", "no_slot")
        val assigned = LinkedHashMap<String, Any>()
        val used = HashSet<String>()
        val reasons = mutableListOf<String>()
        val reportNozzles = report.optJSONObject("nozzles") ?: JSONObject()
        val headNozzles = live.headCtx.optJSONObject("head_nozzles") ?: JSONObject()
        val headAce = live.headCtx.optJSONObject("head_ace") ?: JSONObject()
        val headNozzleTypes = live.headCtx.optJSONObject("head_nozzle_types") ?: JSONObject()
        val feeders = live.headCtx.optJSONArray("feeders") ?: JSONArray()

        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i)
            val tIdx = (row?.opt("t") as? Number)?.toInt()
            if (row == null || tIdx == null || tIdx !in byT) {
                throw PreflightMismatchException(MSG_MISMATCH)
            }
            val tLabel = "T${tIdx + 1}"
            val filament = byT.getValue(tIdx)
            val tid = row.optString("target_id", "")
            if (tIdx.toString() in assigned || tid !in byId || tid in used) {
                reasons += "$tLabel: no unique spool available"
                continue
            }
            val tier = row.optString("tier", "")
            if (tier in badTiers) {
                reasons += "$tLabel (${filament.optString("material", "?")} ${filament.optString("hex", "")}): $tier match"
                continue
            }
            val target = byId.getValue(tid)
            val fMat = filament.optString("material", "").trim()
            val tMat = target.optString("material", "").trim()
            if (fMat.isEmpty() || !tMat.equals(fMat, ignoreCase = true)) {
                reasons += "$tLabel (${fMat.ifEmpty { "?" }}): material mismatch with ${tMat.ifEmpty { "?" }}"
                continue
            }
            val (colOk, de) = colourOk(target.optString("color", ""), filament.optString("hex", ""), tolerance)
            if (!colOk) {
                reasons += String.format(Locale.US, "%s (%s %s): colour mismatch with %s (ΔE %.1f)", tLabel, fMat, filament.optString("hex", "?"), target.optString("color", "?"), de)
                continue
            }
            val targetHead = target.optInt("head", -1)
            when (target.optString("kind", "")) {
                "ace" -> {
                    val ace = (target.opt("ace") as? Number)?.toInt() ?: -1
                    val slot = (target.opt("slot") as? Number)?.toInt() ?: -1
                    val expectedId = "slot-$ace-$slot"
                    val mappedAce = if (headAce.has(targetHead.toString())) headAce.optInt(targetHead.toString(), -1) else -1
                    val liveMatch = live.liveSlots.any { it.ace == ace && it.slot == slot && it.material.equals(fMat, ignoreCase = true) }
                    if (tid != expectedId || mappedAce != ace || !liveMatch) {
                        throw PreflightException(MSG_INVALID)
                    }
                }
                "pin" -> {
                    var feederMatch = false
                    for (fi in 0 until feeders.length()) {
                        val fObj = feeders.optJSONObject(fi) ?: continue
                        if ((fObj.opt("head") as? Number)?.toInt() == targetHead &&
                            fObj.optString("material", "").trim().equals(fMat, ignoreCase = true)
                        ) {
                            feederMatch = true
                            break
                        }
                    }
                    if (tid != "feeder-$targetHead" || !feederMatch) {
                        throw PreflightException(MSG_INVALID)
                    }
                }
                else -> throw PreflightException(MSG_INVALID)
            }
            val sliced = nozzleKinds.getOrNull(tIdx).orEmpty()
            val actual = headNozzleTypes.optString(targetHead.toString(), "")
            if (sliced in setOf("standard", "high_flow") && actual in setOf("standard", "high_flow") && sliced != actual) {
                reasons += "$tLabel: nozzle type $sliced != $actual on T${targetHead + 1}"
                continue
            }
            val nozzle = reportNozzles.optDouble(tIdx.toString(), Double.NaN)
            val physical = headNozzles.optDouble(targetHead.toString(), Double.NaN)
            if (nozzle.isNaN() || physical.isNaN() || abs(nozzle - physical) > 1e-4) {
                reasons += String.format(Locale.US, "%s: nozzle %.2g mm != %.2g mm on T%d", tLabel, nozzle, physical, targetHead + 1)
                continue
            }
            assigned[tIdx.toString()] = tid
            used += tid
        }
        if (reasons.isNotEmpty()) {
            throw PreflightMismatchException(reasons.joinToString("; "))
        }
        if (assigned.size != byT.size) {
            throw PreflightMismatchException("not all filaments could be assigned to loaded spools")
        }
        if (assigned.values.none { byId[it.toString()]?.optString("kind") == "ace" }) {
            throw PreflightMismatchException("no filament assigned to an ACE slot")
        }
        return assigned to "loadout"
    }

    fun planMulti(
        report: JSONObject,
        live: PreflightLiveSnapshot,
        requireToken: Boolean = true,
        tolerance: String = "exact"
    ): Pair<Map<String, Any>, String> {
        if (requireToken && !HEX32_RE.matches(report.optString("token", ""))) {
            throw PreflightException(MSG_INVALID)
        }
        val filaments = report.optJSONArray("slicer_colors") ?: throw PreflightException(MSG_INVALID)
        if (filaments.length() == 0) throw PreflightException(MSG_INVALID)
        val slotMap = live.liveSlots.associateBy { it.ace * 4 + it.slot }
        val reasons = mutableListOf<String>()
        val remap = LinkedHashMap<String, Any>()
        for (i in 0 until filaments.length()) {
            val f = filaments.optJSONObject(i) ?: throw PreflightException(MSG_INVALID)
            val tIdx = (f.opt("t") as? Number)?.toInt() ?: throw PreflightException(MSG_INVALID)
            val tLabel = "T${tIdx + 1}"
            val fMat = f.optString("material", "").trim()
            val sl = slotMap[tIdx]
            if (sl == null) {
                reasons += "$tLabel (${fMat.ifEmpty { "?" }}): ACE slot ${tIdx + 1} is empty"
                continue
            }
            if (fMat.isNotEmpty() && !sl.material.equals(fMat, ignoreCase = true)) {
                reasons += "$tLabel ($fMat): material mismatch with slot ${tIdx + 1} (${sl.material})"
                continue
            }
            val (colOk, de) = colourOk(sl.color, f.optString("hex", ""), tolerance)
            if (!colOk) {
                reasons += String.format(Locale.US, "%s (%s %s): colour mismatch with slot %d (%s, ΔE %.1f)", tLabel, fMat, f.optString("hex", "?"), tIdx + 1, sl.color, de)
                continue
            }
            remap[tIdx.toString()] = tIdx
        }
        if (reasons.isNotEmpty()) {
            throw PreflightMismatchException(reasons.joinToString("; "))
        }
        return remap to "slicer"
    }

    private fun loadedSet(live: PreflightLiveSnapshot): Set<Pair<Int, Int>> {
        val loaded = HashSet<Pair<Int, Int>>()
        val sources = live.headCtx.optJSONObject("head_source") ?: return loaded
        for (k in sources.keys()) {
            val src = sources.optJSONObject(k) ?: continue
            val a = when {
                src.has("ace_index") -> (src.opt("ace_index") as? Number)?.toInt()
                src.has("ace") -> (src.opt("ace") as? Number)?.toInt()
                else -> null
            }
            val s = (src.opt("slot") as? Number)?.toInt()
            if (a != null && s != null) loaded.add(a to s)
        }
        return loaded
    }

    fun buildPickerModel(report: JSONObject, live: PreflightLiveSnapshot, reason: String = ""): PreflightPickerModel {
        val mode = live.mode
        val headNozzles = live.headCtx.optJSONObject("head_nozzles") ?: JSONObject()
        val reportNozzles = report.optJSONObject("nozzles") ?: JSONObject()
        val loaded = loadedSet(live)

        val filaments = mutableListOf<PreflightFilamentRow>()
        val rawFil = report.optJSONArray("slicer_colors") ?: JSONArray()
        for (i in 0 until rawFil.length()) {
            val f = rawFil.optJSONObject(i) ?: continue
            val t = (f.opt("t") as? Number)?.toInt() ?: continue
            val noz = reportNozzles.optDouble(t.toString(), Double.NaN).takeIf { !it.isNaN() }
            filaments += PreflightFilamentRow(
                t = t,
                material = f.optString("material", ""),
                hex = f.optString("hex", ""),
                name = f.optString("name", ""),
                nozzle = noz
            )
        }

        val targets = mutableListOf<PreflightTargetRow>()
        if (mode == "head") {
            val rawTargets = report.optJSONArray("targets") ?: JSONArray()
            for (i in 0 until rawTargets.length()) {
                val t = rawTargets.optJSONObject(i) ?: continue
                val id = t.optString("id", "")
                if (id.isEmpty() || t.optBoolean("ghost", false)) continue
                val kind = t.optString("kind", "")
                val ace = (t.opt("ace") as? Number)?.toInt()
                val slot = (t.opt("slot") as? Number)?.toInt()
                val head = (t.opt("head") as? Number)?.toInt() ?: 0
                val isLoaded = kind == "pin" || (ace != null && slot != null && (ace to slot) in loaded)
                val noz = headNozzles.optDouble(head.toString(), Double.NaN).takeIf { !it.isNaN() }
                targets += PreflightTargetRow(
                    id = id,
                    kind = kind,
                    ace = ace,
                    slot = slot,
                    head = head,
                    material = t.optString("material", ""),
                    color = t.optString("color", ""),
                    name = t.optString("name", ""),
                    loaded = isLoaded,
                    nozzle = noz
                )
            }
        } else {
            for (s in live.liveSlots) {
                val idx = s.ace * 4 + s.slot
                targets += PreflightTargetRow(
                    id = idx.toString(),
                    kind = "ace",
                    ace = s.ace,
                    slot = s.slot,
                    head = 0,
                    material = s.material,
                    color = s.color,
                    name = s.name,
                    loaded = (s.ace to s.slot) in loaded,
                    nozzle = null
                )
            }
        }

        val targetIds = targets.map { it.id }.toSet()
        val plansList = mutableListOf<PreflightPlanOption>()
        val rawPlans = report.optJSONObject("plans")
        if (mode == "head" && rawPlans != null) {
            for (pid in listOf("loadout", "optimize", "layer", "color")) {
                val pl = rawPlans.optJSONObject(pid) ?: continue
                if (pl.has("feasible") && !pl.optBoolean("feasible", true)) continue
                val mpArr = pl.optJSONArray("mapping") ?: continue
                val mp = LinkedHashMap<String, String>()
                for (i in 0 until mpArr.length()) {
                    val row = mpArr.optJSONObject(i) ?: continue
                    val t = (row.opt("t") as? Number)?.toInt() ?: continue
                    val tid = row.optString("target_id", "")
                    if (tid in targetIds) mp[t.toString()] = tid
                }
                if (mp.isNotEmpty()) {
                    plansList += PreflightPlanOption(pid, PLAN_LABELS[pid] ?: pid.replaceFirstChar { it.uppercaseChar() }, mp)
                }
            }
        }
        val defaultPlan = plansList.firstOrNull()?.id ?: if (mode == "head") "loadout" else "slicer"
        val defaults = LinkedHashMap<String, String>()
        plansList.firstOrNull()?.mapping?.let { defaults.putAll(it) }
        if (mode == "multi") {
            for (f in filaments) {
                val k = f.t.toString()
                if (k in targetIds) defaults[k] = k
            }
        }
        return PreflightPickerModel(
            mode = mode,
            filename = report.optString("filename", ""),
            reason = reason,
            filaments = filaments,
            targets = targets,
            plans = plansList,
            defaultPlan = defaultPlan,
            defaults = defaults
        )
    }

    private fun resolveSchema(schema: JSONObject?, doc: JSONObject): JSONObject {
        var cur = schema
        repeat(8) {
            if (cur == null) return JSONObject()
            val ref = cur.optString("\$ref", "")
            if (ref.isEmpty()) return cur
            if (!REF_RE.matches(ref)) return JSONObject()
            val name = ref.substringAfterLast('/')
            cur = doc.optJSONObject("components")?.optJSONObject("schemas")?.optJSONObject(name)
        }
        return JSONObject()
    }

    private fun schemaString(schema: JSONObject?, doc: JSONObject, value: String): Boolean {
        val spec = resolveSchema(schema, doc)
        if (spec.optString("type") != "string") return false
        if (spec.has("allOf") || spec.has("anyOf") || spec.has("oneOf") || spec.has("const")) return false
        val enumArr = spec.optJSONArray("enum") ?: return true
        for (i in 0 until enumArr.length()) {
            if (enumArr.optString(i) == value) return true
        }
        return false
    }

    private fun schemaAssignment(schema: JSONObject?, doc: JSONObject): Boolean {
        var spec = resolveSchema(schema, doc)
        if (spec.has("anyOf")) {
            val arr = spec.optJSONArray("anyOf") ?: return false
            if (arr.length() != 2) return false
            val parts = listOf(resolveSchema(arr.optJSONObject(0), doc), resolveSchema(arr.optJSONObject(1), doc))
            if (parts.count { it.optString("type") == "null" } != 1) return false
            spec = parts.first { it.optString("type") != "null" }
        }
        if (spec.optString("type") != "object") return false
        if (spec.has("allOf") || spec.has("anyOf") || spec.has("oneOf") || spec.has("const")) return false
        return schemaString(spec.optJSONObject("additionalProperties"), doc, "slot-0-0")
    }

    private fun httpJson(
        origin: String,
        bearerToken: String?,
        method: String,
        path: String,
        bodyJson: JSONObject? = null
    ): JSONObject {
        val reqBuilder = Request.Builder().url(origin.trimEnd('/') + path)
        if (!bearerToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $bearerToken")
        }
        when (method) {
            "GET" -> reqBuilder.get()
            "POST" -> {
                val payload = (bodyJson ?: JSONObject()).toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                reqBuilder.post(payload)
            }
            else -> throw IllegalArgumentException("Unsupported method $method")
        }
        val text = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw PreflightException("multiACE preflight failed: HTTP ${resp.code}; nothing was started")
            }
            resp.body?.string().orEmpty()
        }
        return runCatching { JSONObject(text) }.getOrElse { throw PreflightException(MSG_INVALID) }
    }

    private fun checkCompat(origin: String, bearerToken: String?, mode: String): Boolean {
        val ver = httpJson(origin, bearerToken, "GET", "$API/version").optString("web", "")
        val vm = VERSION_RE.matchEntire(ver) ?: throw PreflightException(MSG_COMPAT)
        val major = vm.groupValues[1].toIntOrNull() ?: 0
        val minor = vm.groupValues[2].toIntOrNull() ?: 0
        if (major < 1 || (major == 1 && minor < 94)) {
            throw PreflightException(MSG_COMPAT)
        }
        val doc = httpJson(origin, bearerToken, "GET", "/multiace/openapi.json")
        val paths = doc.optJSONObject("paths") ?: throw PreflightException(MSG_COMPAT)
        val postSchema = paths.optJSONObject("/api/preflight/print")
            ?.optJSONObject("post")
            ?.optJSONObject("requestBody")
            ?.optJSONObject("content")
            ?.optJSONObject("application/json")
            ?.optJSONObject("schema")
        val props = resolveSchema(postSchema, doc).optJSONObject("properties") ?: throw PreflightException(MSG_COMPAT)
        var supported = schemaString(props.optJSONObject("deliver"), doc, "return") &&
            schemaString(props.optJSONObject("mode"), doc, mode)
        if (mode == "head") {
            supported = supported &&
                schemaString(props.optJSONObject("head_plan"), doc, "loadout") &&
                schemaAssignment(props.optJSONObject("head_assignment"), doc)
        }
        supported = supported &&
            paths.optJSONObject("/api/preflight/result")?.has("get") == true &&
            paths.optJSONObject("/api/preflight/print/status")?.has("get") == true
        val ejectSpec = resolveSchema(props.optJSONObject("eject"), doc)
        val ejectOk = if (!props.has("eject")) {
            true
        } else {
            val def = ejectSpec.opt("default")
            def == null || def == JSONObject.NULL || (def is JSONArray && def.length() == 0)
        }
        if (!supported || !ejectOk) throw PreflightException(MSG_COMPAT)
        return props.has("eject")
    }

    private fun fetchLiveSnapshot(origin: String, bearerToken: String?): PreflightLiveSnapshot {
        val raw = httpJson(origin, bearerToken, "GET", "$API/preflight/livedata")
        return parseLiveSnapshot(raw)
    }

    private fun uploadReport(origin: String, bearerToken: String?, gcodeBytes: ByteArray): JSONObject {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "job.gcode",
                gcodeBytes.toRequestBody("application/octet-stream".toMediaType())
            )
            .build()
        val reqBuilder = Request.Builder()
            .url(origin.trimEnd('/') + "$API/preflight")
            .post(body)
        if (!bearerToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer $bearerToken")
        }
        val text = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw PreflightException("multiACE preflight failed: HTTP ${resp.code}; nothing was started")
            }
            resp.body?.string().orEmpty()
        }
        return runCatching { JSONObject(text) }.getOrElse { throw PreflightException(MSG_INVALID) }
    }

    fun prepare(
        profile: PrinterProfile,
        originalFilename: String,
        gcodeBytes: ByteArray,
        selectMode: String,
        tolerance: String
    ): PreflightPrepared {
        refuseStagedReprint(originalFilename)
        if (gcodeBytes.isEmpty() || gcodeBytes.size.toLong() > MAX_FILE_BYTES) {
            throw PreflightException(MSG_INVALID)
        }
        val origin = resolveOrigin(profile)
        if (origin.isBlank()) throw PreflightException(MSG_INVALID)
        val bearer = if (profile.useRemote && profile.remoteToken.isNotBlank()) profile.remoteToken.trim() else null

        val live = fetchLiveSnapshot(origin, bearer)
        val ejectSupported = checkCompat(origin, bearer, live.mode)
        val report = uploadReport(origin, bearer, gcodeBytes)
        if (!report.has("filename")) report.put("filename", originalFilename)
        val meta = parseGcodeMetadata(gcodeBytes)

        val normalizedSelect = selectMode.trim().lowercase(Locale.ROOT)
        val normalizedTol = tolerance.trim().lowercase(Locale.ROOT).let {
            if (it in setOf("exact", "near", "material")) it else "exact"
        }

        if (normalizedSelect == "manual") {
            val picker = buildPickerModel(report, live, "")
            if (picker.targets.isEmpty() || picker.filaments.isEmpty()) throw PreflightException(MSG_INVALID)
            return PreflightPrepared.PickerRequired(
                origin = origin,
                bearerToken = bearer,
                mode = live.mode,
                originalFilename = originalFilename,
                report = report,
                live = live,
                ejectSupported = ejectSupported,
                picker = picker
            )
        }

        return try {
            val nozzleKinds = checkRequirements(meta, report)
            val (assignment, planName) = if (live.mode == "head") {
                planHead(report, live, nozzleKinds, requireToken = true, tolerance = normalizedTol)
            } else {
                planMulti(report, live, requireToken = true, tolerance = normalizedTol)
            }
            PreflightPrepared.Ready(
                origin = origin,
                bearerToken = bearer,
                mode = live.mode,
                originalFilename = originalFilename,
                report = report,
                live = live,
                ejectSupported = ejectSupported,
                assignment = assignment,
                planName = planName
            )
        } catch (m: PreflightMismatchException) {
            if (normalizedSelect == "on_mismatch") {
                val picker = buildPickerModel(report, live, m.message.orEmpty())
                if (picker.targets.isEmpty() || picker.filaments.isEmpty()) throw PreflightException(MSG_INVALID)
                PreflightPrepared.PickerRequired(
                    origin = origin,
                    bearerToken = bearer,
                    mode = live.mode,
                    originalFilename = originalFilename,
                    report = report,
                    live = live,
                    ejectSupported = ejectSupported,
                    picker = picker
                )
            } else {
                throw PreflightException(m.message ?: MSG_MISMATCH)
            }
        }
    }

    fun validateUserAssignment(
        prepared: PreflightPrepared.PickerRequired,
        rawAssignment: Map<String, String>,
        chosenPlan: String?
    ): Pair<Map<String, Any>, String> {
        val targetIds = prepared.picker.targets.map { it.id }.toSet()
        val assignment = LinkedHashMap<String, Any>()
        for (f in prepared.picker.filaments) {
            val k = f.t.toString()
            val tid = rawAssignment[k]?.trim().orEmpty()
            if (tid !in targetIds) throw PreflightException(MSG_INVALID)
            assignment[k] = if (prepared.mode == "multi") {
                tid.toIntOrNull() ?: throw PreflightException(MSG_INVALID)
            } else {
                tid
            }
        }
        val plan = chosenPlan?.trim().takeIf { !it.isNullOrEmpty() } ?: prepared.picker.defaultPlan
        return assignment to plan
    }

    fun executePrint(
        prepared: PreflightPrepared,
        assignment: Map<String, Any>,
        planName: String
    ): PreflightExecutionResult {
        val deadline = System.currentTimeMillis() + DEADLINE_MS
        val snapBefore = fetchLiveSnapshot(prepared.origin, prepared.bearerToken)
        if (snapBefore.canonicalKey != prepared.live.canonicalKey) {
            throw PreflightException(MSG_CHANGED)
        }
        val token = prepared.report.optString("token", "")
        if (!HEX32_RE.matches(token)) throw PreflightException(MSG_INVALID)

        val request = JSONObject().apply {
            put("token", token)
            put("mode", prepared.mode)
            put("deliver", "return")
            put("bed_mesh", false)
            put("camera", false)
            put("flow_cal", false)
            put("queue", false)
            if (prepared.mode == "head") {
                put("head_plan", planName)
                put("head_assignment", JSONObject().apply {
                    assignment.forEach { (k, v) -> put(k, v.toString()) }
                })
            } else if (assignment.isNotEmpty()) {
                put("remap", JSONObject().apply {
                    assignment.forEach { (k, v) -> put(k, v) }
                })
            }
            if (prepared.ejectSupported) {
                put("eject", JSONArray())
            }
        }

        val job = httpJson(prepared.origin, prepared.bearerToken, "POST", "$API/preflight/print", request)
        val jid = job.optString("job_id", "")
        if (!HEX32_RE.matches(jid) || job.optString("deliver") != "return" || job.optString("mode") != prepared.mode) {
            throw PreflightException(MSG_INVALID)
        }

        var resultSize = -1L
        while (true) {
            if (System.currentTimeMillis() >= deadline) {
                throw PreflightException("multiACE preflight failed: timeout; nothing was started")
            }
            val status = httpJson(prepared.origin, prepared.bearerToken, "GET", "$API/preflight/print/status?job_id=$jid")
            if (status.optString("job_id") != jid ||
                status.optString("deliver") != "return" ||
                status.optString("mode") != prepared.mode
            ) {
                throw PreflightException(MSG_INVALID)
            }
            val err = status.optString("error", "").trim()
            if (err.isNotEmpty() && err != "null") {
                throw PreflightException("multiACE preflight failed: ${err.take(500)}; nothing was started")
            }
            if (status.optBoolean("done", false)) {
                resultSize = status.optLong("size", -1L)
                if (!status.optBoolean("result", false) || resultSize <= 0L || resultSize > MAX_RESULT_BYTES) {
                    throw PreflightException(MSG_INVALID)
                }
                break
            }
            Thread.sleep(250L)
        }

        val reqBuilder = Request.Builder().url(prepared.origin.trimEnd('/') + "$API/preflight/result?job_id=$jid").get()
        if (!prepared.bearerToken.isNullOrBlank()) {
            reqBuilder.header("Authorization", "Bearer ${prepared.bearerToken}")
        }
        val bytes = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw PreflightException("multiACE preflight failed: HTTP ${resp.code}; nothing was started")
            }
            resp.body?.bytes() ?: ByteArray(0)
        }
        if (bytes.size.toLong() != resultSize || !containsProcessedMarker(bytes)) {
            throw PreflightException(MSG_INVALID)
        }

        val snapAfter = fetchLiveSnapshot(prepared.origin, prepared.bearerToken)
        if (snapAfter.canonicalKey != prepared.live.canonicalKey) {
            throw PreflightException(MSG_CHANGED)
        }

        return PreflightExecutionResult(
            rewrittenBytes = bytes,
            preparedFilename = preparedName(prepared.originalFilename),
            liveCanonicalKey = prepared.live.canonicalKey,
            origin = prepared.origin,
            bearerToken = prepared.bearerToken,
            resetMapScript = resetMapScript()
        )
    }

    fun revalidate(profile: PrinterProfile, expectedOrigin: String, expectedCanonicalKey: String) {
        if (resolveOrigin(profile) != expectedOrigin) throw PreflightException(MSG_CHANGED)
        val bearer = if (profile.useRemote && profile.remoteToken.isNotBlank()) profile.remoteToken.trim() else null
        val snap = fetchLiveSnapshot(expectedOrigin, bearer)
        if (snap.canonicalKey != expectedCanonicalKey) {
            throw PreflightException(MSG_CHANGED)
        }
    }

    private fun containsProcessedMarker(bytes: ByteArray): Boolean {
        val limit = minOf(bytes.size, 512 * 1024)
        if (limit < PROCESSED_MARKER.size) return false
        outer@ for (i in 0..(limit - PROCESSED_MARKER.size)) {
            for (j in PROCESSED_MARKER.indices) {
                if (bytes[i + j] != PROCESSED_MARKER[j]) continue@outer
            }
            return true
        }
        return false
    }
}
