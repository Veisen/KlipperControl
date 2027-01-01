package cz.klipper.klippercontrol.web

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class WebRtcMode { CAMERA_STREAMER, WHEP, GO2RTC_WS, JANUS, UV4L }

enum class PowerMode { NONE, SHELLY_HTTP, MQTT }

enum class PrinterConnectionMode(val wire: String) {
    LAN("lan"),
    CF("cf"),
    SNAPMAKER_CLOUD("snapmaker");

    companion object {
        fun fromWire(raw: String?, fallbackUseRemote: Boolean = false): PrinterConnectionMode {
            val clean = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return when (clean) {
                "lan" -> LAN
                "cf", "remote", "cloudflare" -> CF
                "snapmaker", "snapmaker_cloud", "cloud" -> SNAPMAKER_CLOUD
                else -> if (fallbackUseRemote) CF else LAN
            }
        }
    }
}

enum class AppLanguage(val code: String, val label: String) {
    AUTO("auto", "Auto (Systém)"),
    CS("cs", "Čeština"),
    EN("en", "English"),
    DE("de", "Deutsch"),
    PL("pl", "Polski"),
    ES("es", "Español"),
    FR("fr", "Français"),
    ZH("zh", "中文")
}

data class MqttConfig(
    val host: String = "",
    val port: String = "1883",
    val user: String = "",
    val pass: String = ""
)

data class PrinterProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: String = "7125",
    val remoteUrl: String = "",
    val useRemote: Boolean = false,
    val connectionMode: PrinterConnectionMode = if (useRemote) PrinterConnectionMode.CF else PrinterConnectionMode.LAN,
    val remoteToken: String = "",
    val snapmakerSn: String = "",
    val snapmakerDeviceId: String = "",
    val snapmakerDeviceName: String = "",
    val fallbackCamUrl: String = "",
    val fallbackCamMode: WebRtcMode = WebRtcMode.CAMERA_STREAMER,
    val powerMode: PowerMode = PowerMode.NONE,
    val shellyHost: String = "",
    val shellyRemoteUrl: String = "",
    val mqttPrefix: String = "",
    val dryerHost: String = "",
    val dryerRemoteUrl: String = ""
) {
    val isSnapmakerCloud: Boolean
        get() = connectionMode == PrinterConnectionMode.SNAPMAKER_CLOUD

    fun withConnectionMode(mode: PrinterConnectionMode): PrinterProfile = copy(
        useRemote = (mode == PrinterConnectionMode.CF),
        connectionMode = mode
    )

    fun availableModes(): List<PrinterConnectionMode> = buildList {
        if (host.isNotBlank() || connectionMode == PrinterConnectionMode.LAN) add(PrinterConnectionMode.LAN)
        if (remoteUrl.isNotBlank() || connectionMode == PrinterConnectionMode.CF) add(PrinterConnectionMode.CF)
        if (snapmakerSn.isNotBlank() || connectionMode == PrinterConnectionMode.SNAPMAKER_CLOUD) add(PrinterConnectionMode.SNAPMAKER_CLOUD)
    }.distinct()

    fun effectiveEndpoint(): String {
        if (isSnapmakerCloud) return ""
        if ((connectionMode == PrinterConnectionMode.CF || useRemote) && remoteUrl.isNotBlank()) {
            val trimmed = remoteUrl.trim().trimEnd('/')
            return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
        val cleanHost = host.removePrefix("http://").removePrefix("https://").trim().trimEnd('/')
        if (cleanHost.isBlank()) return ""
        if (cleanHost.contains(":")) return "http://$cleanHost"
        val cleanPort = port.trim().ifBlank { "7125" }
        return "http://$cleanHost:$cleanPort"
    }

    fun effectiveShellyUrl(): String {
        if ((useRemote || isSnapmakerCloud) && shellyRemoteUrl.isNotBlank()) {
            val trimmed = shellyRemoteUrl.trim().trimEnd('/')
            return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
        val clean = shellyHost.trim().trimEnd('/')
        if (clean.isBlank()) return ""
        return if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
            clean
        } else {
            "http://$clean"
        }
    }

    fun effectiveDryerUrl(): String {
        if ((useRemote || isSnapmakerCloud) && dryerRemoteUrl.isNotBlank()) {
            val trimmed = dryerRemoteUrl.trim().trimEnd('/')
            return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
        val clean = dryerHost.trim().trimEnd('/')
        if (clean.isBlank()) return ""
        return if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
            clean
        } else {
            "http://$clean"
        }
    }

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("host", host)
        put("port", port)
        put("remote_url", remoteUrl)
        put("use_remote", connectionMode == PrinterConnectionMode.CF || useRemote)
        put("connection_mode", connectionMode.wire)
        put("remote_token", remoteToken)
        put("snapmaker_sn", snapmakerSn)
        put("snapmaker_device_id", snapmakerDeviceId)
        put("snapmaker_device_name", snapmakerDeviceName)
        put("cam_url", fallbackCamUrl)
        put("cam_mode", fallbackCamMode.name)
        put("power_mode", powerMode.name)
        put("shelly_host", shellyHost)
        put("shelly_remote_url", shellyRemoteUrl)
        put("mqtt_prefix", mqttPrefix)
        put("dryer_host", dryerHost)
        put("dryer_remote_url", dryerRemoteUrl)
    }
}

data class DashboardCardConfig(
    val id: String,
    val enabled: Boolean = true
)

object DashboardCardIds {
    const val CAMERA = "camera"
    const val PRINT_STATUS = "print_status"
    const val HEADS_BED = "heads_bed"
    const val POWER = "power"
    const val TEMP_CHART = "temp_chart"
    const val TUNING = "tuning"
    const val SENSORS = "sensors"
    const val QUICK_ACTIONS = "quick_actions"
    const val CONSOLE = "console"

    val ALL_ORDERED = listOf(
        CAMERA,
        PRINT_STATUS,
        HEADS_BED,
        POWER,
        TEMP_CHART,
        TUNING,
        SENSORS,
        QUICK_ACTIONS,
        CONSOLE
    )
}

fun defaultDashboardCards(): List<DashboardCardConfig> =
    DashboardCardIds.ALL_ORDERED.map { DashboardCardConfig(it, enabled = true) }

fun normalizeDashboardCards(raw: List<DashboardCardConfig>?): List<DashboardCardConfig> {
    val validIds = DashboardCardIds.ALL_ORDERED.toSet()
    val seen = HashSet<String>()
    val result = mutableListOf<DashboardCardConfig>()
    raw?.forEach { item ->
        if (item.id in validIds && seen.add(item.id)) {
            result.add(item)
        }
    }
    DashboardCardIds.ALL_ORDERED.forEach { id ->
        if (seen.add(id)) {
            result.add(DashboardCardConfig(id, enabled = true))
        }
    }
    return result
}

data class WebConfig(
    val profiles: List<PrinterProfile> = emptyList(),
    val activeProfileId: String = "",
    val mqttConfig: MqttConfig = MqttConfig(),
    val languageCode: String = "auto",
    val snapshotIntervalMs: Long = 600L,
    val mjpegFps: Int = 0,
    val cfCamMode: String = "mjpeg",
    val autoSwitchLanCf: Boolean = true,
    val dashboardCards: List<DashboardCardConfig> = defaultDashboardCards(),
    val multiacePreflight: Boolean = false,
    val multiaceSelect: String = "auto",
    val multiaceTolerance: String = "exact",
    val slicerMode: String = "quick"
) {
    val language: AppLanguage
        get() = AppLanguage.entries.firstOrNull { it.code == languageCode } ?: AppLanguage.AUTO
}

data class FilamentSlotInfo(
    val material: String = "PLA",
    val colorHex: Long = 0xFF212121L,
    val temp: Int = 210
)

val FilamentPalette: List<Long> = listOf(
    0xFF212121L, // Černá
    0xFFF5F5F5L, // Bílá
    0xFF9E9E9EL, // Šedá
    0xFFE53935L, // Červená
    0xFFFB8C00L, // Oranžová
    0xFFFDD835L, // Žlutá
    0xFF43A047L, // Zelená
    0xFF1E88E5L, // Modrá
    0xFF8E24AAL, // Fialová
    0xFF6D4C41L  // Hnědá
)

data class EnergySettings(
    val pricePerKwh: Double = 6.0,
    val estimatedAvgWatts: Double = 150.0,
    val currency: String = "Kč",
    val maxWattsAlert: Double = 0.0
)

data class MeasuredPrintEnergy(
    val profileId: String,
    val filename: String,
    val endTimeSec: Long,
    val kwh: Double,
    val durationSec: Long = 0L
)

object WebDataPaths {
    fun dataDir(): File {
        val envDir = System.getenv("KLIPPER_DATA_DIR")?.trim().orEmpty()
        val baseDir = if (envDir.isNotBlank()) {
            File(envDir)
        } else {
            val os = System.getProperty("os.name").lowercase()
            when {
                os.contains("win") -> File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "KlipperControl")
                os.contains("mac") -> File(System.getProperty("user.home"), "Library/Application Support/KlipperControl")
                else -> File(System.getProperty("user.home"), ".config/KlipperControl")
            }
        }
        if (!baseDir.exists()) baseDir.mkdirs()
        return baseDir
    }
}

data class CustomLanguagePack(
    val code: String,
    val name: String,
    val author: String = "",
    val fileName: String = "$code.json",
    val strings: Map<String, String> = emptyMap()
)

object WebLanguageStore {
    fun languagesDir(): File {
        val dir = File(WebDataPaths.dataDir(), "languages")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun sanitizeCode(raw: String): String {
        val cleaned = raw.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "")
        return cleaned.take(24)
    }

    fun parseLanguageJson(
        rawJson: String,
        fileNameHint: String = "",
        codeOverride: String = "",
        nameOverride: String = ""
    ): Result<CustomLanguagePack> = runCatching {
        val root = JSONObject(rawJson)
        val meta = root.optJSONObject("_meta")
        val stringsObj = root.optJSONObject("strings") ?: root

        val stem = fileNameHint.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.').trim()
        val rawCode = codeOverride.ifBlank {
            meta?.optString("code", "")?.takeIf { it.isNotBlank() }
                ?: root.optString("code", "").takeIf { it.isNotBlank() && root.has("strings") }
                ?: stem
        }
        val code = sanitizeCode(rawCode).ifBlank { "custom" }
        require(code != "auto") { "Kód jazyka nemůže být 'auto'" }

        val name = nameOverride.ifBlank {
            meta?.optString("name", "")?.takeIf { it.isNotBlank() }
                ?: root.optString("name", "").takeIf { it.isNotBlank() && root.has("strings") }
                ?: code.uppercase()
        }.trim()
        val author = (meta?.optString("author", "") ?: "").trim()

        val map = linkedMapOf<String, String>()
        val keys = stringsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k == "_meta" || (stringsObj === root && (k == "code" || k == "name" || k == "author"))) continue
            val v = stringsObj.opt(k)
            if (v is String) {
                map[k] = v
            }
        }
        require(map.isNotEmpty()) { "Jazykový soubor neobsahuje žádné řetězce" }

        CustomLanguagePack(
            code = code,
            name = name,
            author = author,
            fileName = "$code.json",
            strings = map
        )
    }

    @Synchronized
    fun listPacks(): List<CustomLanguagePack> {
        val dir = languagesDir()
        val files = dir.listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                parseLanguageJson(file.readText(Charsets.UTF_8), fileNameHint = file.nameWithoutExtension).getOrThrow()
            }.getOrNull()
        }
    }

    @Synchronized
    fun savePack(
        rawJson: String,
        fileNameHint: String = "",
        codeOverride: String = "",
        nameOverride: String = ""
    ): Result<CustomLanguagePack> = runCatching {
        val pack = parseLanguageJson(rawJson, fileNameHint, codeOverride, nameOverride).getOrThrow()
        val outObj = JSONObject().apply {
            put("_meta", JSONObject().apply {
                put("code", pack.code)
                put("name", pack.name)
                if (pack.author.isNotBlank()) put("author", pack.author)
            })
            put("strings", JSONObject().apply {
                pack.strings.forEach { (k, v) -> put(k, v) }
            })
        }
        File(languagesDir(), pack.fileName).writeText(outObj.toString(2), Charsets.UTF_8)
        pack
    }

    @Synchronized
    fun deletePack(code: String): Boolean {
        val safe = sanitizeCode(code)
        if (safe.isBlank()) return false
        val target = File(languagesDir(), "$safe.json")
        return target.exists() && target.delete()
    }

    fun toJsonArray(): JSONArray = JSONArray().apply {
        listPacks().forEach { pack ->
            put(JSONObject().apply {
                put("code", pack.code)
                put("name", pack.name)
                put("author", pack.author)
                put("fileName", pack.fileName)
                put("keysCount", pack.strings.size)
                put("strings", JSONObject().apply {
                    pack.strings.forEach { (k, v) -> put(k, v) }
                })
            })
        }
    }
}

data class WebThemeConfig(
    val presetId: String = "default",
    val layoutDensity: String = "comfortable",
    val navStyle: String = "rail",
    val fontFamily: String = "default",
    val vars: Map<String, String> = emptyMap(),
    val customCss: String = ""
)

object WebThemeStore {
    private fun themeFile() = File(WebDataPaths.dataDir(), "theme.json")
    private fun customCssFile() = File(WebDataPaths.dataDir(), "custom-theme.css")

    fun toJsonObject(theme: WebThemeConfig): JSONObject = JSONObject().apply {
        put("presetId", theme.presetId)
        put("layoutDensity", theme.layoutDensity)
        put("navStyle", theme.navStyle)
        put("fontFamily", theme.fontFamily)
        put("vars", JSONObject().apply {
            theme.vars.forEach { (k, v) -> put(k, v) }
        })
        put("customCss", theme.customCss)
    }

    fun fromJsonObject(obj: JSONObject): WebThemeConfig {
        val varsObj = obj.optJSONObject("vars")
        val varsMap = linkedMapOf<String, String>()
        if (varsObj != null) {
            val keys = varsObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = varsObj.optString(k, "").trim()
                if (k.startsWith("--") && v.isNotBlank()) {
                    varsMap[k] = v
                }
            }
        }
        val density = obj.optString("layoutDensity", "comfortable").let {
            if (it in setOf("compact", "comfortable", "spacious")) it else "comfortable"
        }
        val nav = obj.optString("navStyle", "rail").let {
            if (it in setOf("rail", "top")) it else "rail"
        }
        val font = obj.optString("fontFamily", "default").let {
            if (it in setOf("default", "mono", "rounded")) it else "default"
        }
        return WebThemeConfig(
            presetId = obj.optString("presetId", "default").trim().ifBlank { "default" },
            layoutDensity = density,
            navStyle = nav,
            fontFamily = font,
            vars = varsMap,
            customCss = obj.optString("customCss", "")
        )
    }

    @Synchronized
    fun load(): WebThemeConfig {
        val f = themeFile()
        if (!f.exists()) return WebThemeConfig()
        val base = runCatching {
            fromJsonObject(JSONObject(f.readText(Charsets.UTF_8)))
        }.getOrDefault(WebThemeConfig())
        val cssFile = customCssFile()
        return if (cssFile.exists() && base.customCss.isBlank()) {
            base.copy(customCss = runCatching { cssFile.readText(Charsets.UTF_8) }.getOrDefault(""))
        } else {
            base
        }
    }

    @Synchronized
    fun save(theme: WebThemeConfig) {
        themeFile().writeText(toJsonObject(theme).toString(2), Charsets.UTF_8)
        val cssFile = customCssFile()
        if (theme.customCss.isNotBlank()) {
            cssFile.writeText(theme.customCss, Charsets.UTF_8)
        } else if (cssFile.exists()) {
            cssFile.delete()
        }
    }

    @Synchronized
    fun reset(): WebThemeConfig {
        themeFile().takeIf { it.exists() }?.delete()
        customCssFile().takeIf { it.exists() }?.delete()
        return WebThemeConfig()
    }
}

data class WebPluginInfo(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val author: String = "",
    val description: String = "",
    val enabled: Boolean = true,
    val hasJs: Boolean = false,
    val hasCss: Boolean = false
)

object WebPluginStore {
    fun pluginsDir(): File {
        val dir = File(WebDataPaths.dataDir(), "plugins")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun sanitizeId(raw: String): String =
        raw.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "-").trim('-').take(48)

    @Synchronized
    fun listPlugins(): List<WebPluginInfo> {
        val dir = pluginsDir()
        val folders = dir.listFiles { f -> f.isDirectory }
            ?.sortedBy { it.name.lowercase() }
            ?: return emptyList()
        return folders.mapNotNull { folder ->
            val manifestFile = File(folder, "manifest.json")
            val jsFile = File(folder, "index.js")
            val cssFile = File(folder, "style.css")
            if (!manifestFile.exists() && !jsFile.exists() && !cssFile.exists()) return@mapNotNull null
            val meta = runCatching {
                if (manifestFile.exists()) JSONObject(manifestFile.readText(Charsets.UTF_8)) else JSONObject()
            }.getOrDefault(JSONObject())
            val id = sanitizeId(meta.optString("id", folder.name)).ifBlank { sanitizeId(folder.name) }
            if (id.isBlank()) return@mapNotNull null
            WebPluginInfo(
                id = id,
                name = meta.optString("name", id).ifBlank { id },
                version = meta.optString("version", "1.0.0").ifBlank { "1.0.0" },
                author = meta.optString("author", ""),
                description = meta.optString("description", ""),
                enabled = meta.optBoolean("enabled", true),
                hasJs = jsFile.exists() && jsFile.length() > 0L,
                hasCss = cssFile.exists() && cssFile.length() > 0L
            )
        }
    }

    @Synchronized
    fun installPluginBundleJson(rawJson: String, fileNameHint: String = ""): Result<WebPluginInfo> = runCatching {
        val root = JSONObject(rawJson)
        val stem = fileNameHint.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.').trim()
        val id = sanitizeId(root.optString("id", "").ifBlank { stem }).ifBlank { "plugin-${System.currentTimeMillis()}" }
        val name = root.optString("name", id).trim().ifBlank { id }
        val version = root.optString("version", "1.0.0").trim().ifBlank { "1.0.0" }
        val author = root.optString("author", "").trim()
        val description = root.optString("description", "").trim()
        val enabled = root.optBoolean("enabled", true)
        val js = root.optString("js", "")
        val css = root.optString("css", "")
        require(js.isNotBlank() || css.isNotBlank()) { "Plugin neobsahuje žádný JS ani CSS kód" }

        val folder = File(pluginsDir(), id)
        if (!folder.exists()) folder.mkdirs()

        val manifest = JSONObject().apply {
            put("id", id)
            put("name", name)
            put("version", version)
            if (author.isNotBlank()) put("author", author)
            if (description.isNotBlank()) put("description", description)
            put("enabled", enabled)
        }
        File(folder, "manifest.json").writeText(manifest.toString(2), Charsets.UTF_8)

        val jsFile = File(folder, "index.js")
        if (js.isNotBlank()) jsFile.writeText(js, Charsets.UTF_8) else if (jsFile.exists()) jsFile.delete()

        val cssFile = File(folder, "style.css")
        if (css.isNotBlank()) cssFile.writeText(css, Charsets.UTF_8) else if (cssFile.exists()) cssFile.delete()

        WebPluginInfo(
            id = id,
            name = name,
            version = version,
            author = author,
            description = description,
            enabled = enabled,
            hasJs = js.isNotBlank(),
            hasCss = css.isNotBlank()
        )
    }

    @Synchronized
    fun togglePlugin(id: String, enabled: Boolean): Boolean {
        val safe = sanitizeId(id)
        if (safe.isBlank()) return false
        val folder = File(pluginsDir(), safe)
        if (!folder.exists() || !folder.isDirectory) return false
        val manifestFile = File(folder, "manifest.json")
        val obj = runCatching {
            if (manifestFile.exists()) JSONObject(manifestFile.readText(Charsets.UTF_8)) else JSONObject()
        }.getOrDefault(JSONObject())
        obj.put("id", obj.optString("id", safe).ifBlank { safe })
        if (!obj.has("name")) obj.put("name", safe)
        obj.put("enabled", enabled)
        manifestFile.writeText(obj.toString(2), Charsets.UTF_8)
        return true
    }

    @Synchronized
    fun deletePlugin(id: String): Boolean {
        val safe = sanitizeId(id)
        if (safe.isBlank()) return false
        val folder = File(pluginsDir(), safe)
        return folder.exists() && folder.isDirectory && folder.deleteRecursively()
    }

    fun readPluginAsset(id: String, assetName: String): String? {
        val safe = sanitizeId(id)
        if (safe.isBlank()) return null
        if (assetName != "index.js" && assetName != "style.css") return null
        val file = File(File(pluginsDir(), safe), assetName)
        if (!file.exists() || !file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun toJsonArray(): JSONArray = JSONArray().apply {
        listPlugins().forEach { p ->
            put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("version", p.version)
                put("author", p.author)
                put("description", p.description)
                put("enabled", p.enabled)
                put("hasJs", p.hasJs)
                put("hasCss", p.hasCss)
            })
        }
    }

    fun toBackupJsonArray(): JSONArray = JSONArray().apply {
        listPlugins().forEach { p ->
            val js = readPluginAsset(p.id, "index.js").orEmpty()
            val css = readPluginAsset(p.id, "style.css").orEmpty()
            if (js.isNotBlank() || css.isNotBlank()) {
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("version", p.version)
                    if (p.author.isNotBlank()) put("author", p.author)
                    if (p.description.isNotBlank()) put("description", p.description)
                    put("enabled", p.enabled)
                    if (js.isNotBlank()) put("js", js)
                    if (css.isNotBlank()) put("css", css)
                })
            }
        }
    }
}

object WebFilamentStore {
    private fun filamentFile() = File(WebDataPaths.dataDir(), "filament_slots.json")

    private val _slots = MutableStateFlow(loadFromDisk())
    val slots: StateFlow<List<FilamentSlotInfo>> = _slots.asStateFlow()

    private fun defaultSlots(): List<FilamentSlotInfo> = List(4) { i ->
        FilamentSlotInfo(colorHex = FilamentPalette[i % FilamentPalette.size])
    }

    private fun loadFromDisk(): List<FilamentSlotInfo> {
        val f = filamentFile()
        if (!f.exists()) return defaultSlots()
        return runCatching {
            val arr = JSONArray(f.readText())
            List(4) { i ->
                val o = arr.optJSONObject(i)
                if (o == null) {
                    FilamentSlotInfo(colorHex = FilamentPalette[i % FilamentPalette.size])
                } else {
                    FilamentSlotInfo(
                        material = o.optString("material", "PLA"),
                        colorHex = o.optLong("colorHex", o.optLong("color_hex", FilamentPalette[i % FilamentPalette.size])),
                        temp = o.optInt("temp", 210)
                    )
                }
            }
        }.getOrDefault(defaultSlots())
    }

    fun updateSlot(index: Int, info: FilamentSlotInfo) {
        val updated = _slots.value.toMutableList()
        while (updated.size <= index) {
            updated.add(FilamentSlotInfo(colorHex = FilamentPalette[updated.size % FilamentPalette.size]))
        }
        updated[index] = info
        replaceAll(updated)
    }

    fun replaceAll(newSlots: List<FilamentSlotInfo>) {
        if (newSlots.isEmpty()) return
        val normalized = List(4) { i ->
            newSlots.getOrElse(i) { FilamentSlotInfo(colorHex = FilamentPalette[i % FilamentPalette.size]) }
        }
        _slots.value = normalized
        val arr = JSONArray()
        normalized.forEach { s ->
            arr.put(JSONObject().apply {
                put("material", s.material)
                put("colorHex", s.colorHex)
                put("temp", s.temp)
            })
        }
        filamentFile().writeText(arr.toString(2))
    }

    fun toJsonArray(): JSONArray = JSONArray().apply {
        _slots.value.forEachIndexed { idx, slot ->
            put(JSONObject().apply {
                put("index", idx)
                put("material", slot.material)
                put("colorHex", slot.colorHex)
                put("colorCss", String.format("#%06X", (slot.colorHex and 0xFFFFFFL)))
                put("temp", slot.temp)
            })
        }
    }
}

object WebEnergyTracker {
    private fun settingsFile() = File(WebDataPaths.dataDir(), "energy_settings.json")
    private fun downloadedFile() = File(WebDataPaths.dataDir(), "downloaded_files.json")
    private fun recordsFile() = File(WebDataPaths.dataDir(), "energy_records.json")
    private fun activePrintFile(profileId: String) =
        File(WebDataPaths.dataDir(), "energy_active_${profileId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.json")

    fun loadSettings(lang: AppLanguage = AppLanguage.AUTO): EnergySettings {
        val f = settingsFile()
        val effectiveLang = if (lang == AppLanguage.AUTO) Locale.getDefault().language.lowercase() else lang.code.lowercase()
        val (defCurrency, defPrice) = when (effectiveLang) {
            "cs" -> "Kč" to 6.0
            "pl" -> "zł" to 1.10
            "de", "fr", "es", "sk" -> "€" to 0.30
            "zh" -> "¥" to 0.60
            else -> "$" to 0.16
        }
        if (!f.exists()) return EnergySettings(pricePerKwh = defPrice, currency = defCurrency)
        return runCatching {
            val o = JSONObject(f.readText())
            EnergySettings(
                pricePerKwh = o.optDouble("price_per_kwh", defPrice),
                estimatedAvgWatts = o.optDouble("estimated_avg_watts", 150.0),
                currency = o.optString("currency", defCurrency).ifBlank { defCurrency },
                maxWattsAlert = o.optDouble("max_watts_alert", 0.0)
            )
        }.getOrDefault(EnergySettings(pricePerKwh = defPrice, currency = defCurrency))
    }

    fun saveSettings(s: EnergySettings) {
        val o = JSONObject().apply {
            put("price_per_kwh", s.pricePerKwh.coerceAtLeast(0.0))
            put("estimated_avg_watts", s.estimatedAvgWatts.coerceAtLeast(1.0))
            put("currency", s.currency.trim().ifBlank { "Kč" })
            put("max_watts_alert", s.maxWattsAlert.coerceAtLeast(0.0))
        }
        settingsFile().writeText(o.toString(2))
    }

    fun onPrintStateUpdate(
        profileId: String,
        printState: String,
        filename: String,
        powerState: PowerState
    ) {
        if (profileId.isBlank() || !powerState.online || powerState.totalKwh <= 0.0) return
        val activeFile = activePrintFile(profileId)
        val currentActive = if (activeFile.exists()) {
            runCatching { JSONObject(activeFile.readText()) }.getOrNull()
        } else null

        if (printState == "printing" && filename.isNotBlank()) {
            if (currentActive == null || currentActive.optString("filename") != filename) {
                val obj = JSONObject().apply {
                    put("filename", filename)
                    put("startKwh", powerState.totalKwh)
                    put("startTimeSec", System.currentTimeMillis() / 1000L)
                }
                activeFile.writeText(obj.toString())
            }
        } else if (printState in listOf("complete", "cancelled", "error") && currentActive != null) {
            runCatching { activeFile.delete() }
            val startKwh = currentActive.optDouble("startKwh", -1.0)
            val startTimeSec = currentActive.optLong("startTimeSec", 0L)
            val trackedFile = currentActive.optString("filename", filename)
            val nowSec = System.currentTimeMillis() / 1000L
            val durationSec = if (startTimeSec > 0L) (nowSec - startTimeSec).coerceAtLeast(0L) else 0L

            if (startKwh >= 0.0 && trackedFile.isNotBlank()) {
                val deltaKwh = (powerState.totalKwh - startKwh).coerceAtLeast(0.0)
                if (deltaKwh > 0.0001) {
                    saveRecord(
                        MeasuredPrintEnergy(
                            profileId = profileId,
                            filename = trackedFile,
                            endTimeSec = nowSec,
                            kwh = deltaKwh,
                            durationSec = durationSec
                        )
                    )
                }
            }
        }
    }

    fun loadRecords(): List<MeasuredPrintEnergy> {
        val f = recordsFile()
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        MeasuredPrintEnergy(
                            profileId = o.optString("profileId", ""),
                            filename = o.optString("filename", ""),
                            endTimeSec = o.optLong("endTimeSec", 0L),
                            kwh = o.optDouble("kwh", 0.0),
                            durationSec = o.optLong("durationSec", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveRecord(record: MeasuredPrintEnergy) {
        replaceRecords(loadRecords() + record)
    }

    fun replaceRecords(records: List<MeasuredPrintEnergy>) {
        val updated = records.takeLast(200)
        val arr = JSONArray()
        updated.forEach { r ->
            arr.put(JSONObject().apply {
                put("profileId", r.profileId)
                put("filename", r.filename)
                put("endTimeSec", r.endTimeSec)
                put("kwh", r.kwh)
                put("durationSec", r.durationSec)
            })
        }
        recordsFile().writeText(arr.toString(2))
    }

    fun calculateAutoAvgWatts(
        profileId: String,
        records: List<MeasuredPrintEnergy> = loadRecords()
    ): Double? {
        val valid = records.filter { rec ->
            (profileId.isBlank() || rec.profileId == profileId) &&
                rec.durationSec >= 120L &&
                rec.kwh > 0.001
        }
        if (valid.isEmpty()) return null
        val totalKwh = valid.sumOf { it.kwh }
        val totalHours = valid.sumOf { it.durationSec } / 3600.0
        if (totalHours <= 0.0) return null
        return (totalKwh * 1000.0) / totalHours
    }

    fun resolveEnergyKwh(
        profileId: String,
        job: PrintHistoryItem,
        records: List<MeasuredPrintEnergy>,
        settings: EnergySettings
    ): Pair<Double, Boolean> {
        val matched = records.firstOrNull { rec ->
            (profileId.isBlank() || rec.profileId == profileId) &&
                rec.filename == job.filename &&
                job.endTimeSec > 0 &&
                abs(rec.endTimeSec - job.endTimeSec) <= 900
        }
        if (matched != null) return matched.kwh to true
        val effectiveWatts = calculateAutoAvgWatts(profileId, records) ?: settings.estimatedAvgWatts
        val estKwh = (job.printDurationSec / 3600.0) * (effectiveWatts / 1000.0)
        return estKwh to false
    }

    fun calculateCurrentMonthKwh(
        profileId: String,
        jobs: List<PrintHistoryItem>,
        records: List<MeasuredPrintEnergy>,
        settings: EnergySettings
    ): Double {
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val monthStartSec = cal.timeInMillis / 1000L
        return jobs
            .filter { it.startTimeSec >= monthStartSec }
            .sumOf { job -> resolveEnergyKwh(profileId, job, records, settings).first }
    }

    fun loadDownloadedKeys(): Set<String> {
        val f = downloadedFile()
        if (!f.exists()) return emptySet()
        return runCatching {
            val arr = JSONArray(f.readText())
            buildSet {
                for (i in 0 until arr.length()) add(arr.optString(i))
            }
        }.getOrDefault(emptySet())
    }

    fun saveDownloadedKeys(keys: Set<String>) {
        val arr = JSONArray()
        keys.forEach { arr.put(it) }
        downloadedFile().writeText(arr.toString())
    }
}

object WebConfigStore {
    private fun configFile() = File(WebDataPaths.dataDir(), "config.json")

    fun dashboardCardsToJsonArray(cards: List<DashboardCardConfig>): JSONArray = JSONArray().apply {
        normalizeDashboardCards(cards).forEach { c ->
            put(JSONObject().apply {
                put("id", c.id)
                put("enabled", c.enabled)
            })
        }
    }

    fun parseDashboardCardsJsonArray(arr: JSONArray?): List<DashboardCardConfig> {
        if (arr == null) return defaultDashboardCards()
        val parsed = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "").trim()
                if (id.isNotBlank()) {
                    add(DashboardCardConfig(id = id, enabled = o.optBoolean("enabled", true)))
                }
            }
        }
        return normalizeDashboardCards(parsed)
    }

    @Synchronized
    fun load(): WebConfig {
        val f = configFile()
        if (!f.exists()) return WebConfig()
        return parseJson(f.readText(), applyExternalStores = false).getOrDefault(WebConfig())
    }

    @Synchronized
    fun save(cfg: WebConfig) {
        configFile().writeText(toJson(cfg))
    }

    fun exportBackupJson(cfg: WebConfig): String = toJson(cfg, includeExternalStores = true)

    private fun mapWebPresetToMobileThemeId(presetId: String): String {
        val clean = presetId.trim().lowercase()
        return when (clean) {
            "", "default" -> "dark"
            "dark", "midnight", "slate", "amber", "emerald", "daylight" -> clean
            else -> "dark"
        }
    }

    private fun mapMobileThemeIdToWebPreset(themeId: String): String {
        val clean = themeId.trim().lowercase()
        return when (clean) {
            "", "dark", "default" -> "default"
            "midnight", "slate", "amber", "emerald", "daylight" -> clean
            else -> "default"
        }
    }

    fun toJson(cfg: WebConfig, includeExternalStores: Boolean = false): String {
        val arr = JSONArray()
        cfg.profiles.forEach { p -> arr.put(p.toJsonObject()) }
        val filamentsArr = JSONArray()
        WebFilamentStore.slots.value.forEachIndexed { i, slot ->
            filamentsArr.put(JSONObject().apply {
                put("index", i)
                put("material", slot.material)
                put("color_hex", slot.colorHex)
                put("temp", slot.temp)
            })
        }
        val energySettings = WebEnergyTracker.loadSettings(cfg.language)
        val energyRecordsArr = JSONArray()
        WebEnergyTracker.loadRecords().forEach { r ->
            energyRecordsArr.put(JSONObject().apply {
                put("profileId", r.profileId)
                put("filename", r.filename)
                put("endTimeSec", r.endTimeSec)
                put("kwh", r.kwh)
                put("durationSec", r.durationSec)
            })
        }
        val root = JSONObject().apply {
            put("version", 3)
            put("active_profile_id", cfg.activeProfileId)
            put("profiles", arr)
            put("mqtt", JSONObject().apply {
                put("host", cfg.mqttConfig.host)
                put("port", cfg.mqttConfig.port)
                put("user", cfg.mqttConfig.user)
                put("pass", cfg.mqttConfig.pass)
            })
            put("lang", cfg.languageCode)
            put("snapshot_interval_ms", cfg.snapshotIntervalMs)
            put("mjpeg_fps", cfg.mjpegFps.coerceIn(0, 60))
            put("cf_cam_mode", if (cfg.cfCamMode.equals("snapshot", true)) "snapshot" else "mjpeg")
            put("auto_switch_lan_cf", cfg.autoSwitchLanCf)
            put("multiace_preflight", cfg.multiacePreflight)
            put("multiace_select", cfg.multiaceSelect)
            put("multiace_tolerance", cfg.multiaceTolerance)
            put("slicer_mode", cfg.slicerMode)
            put("filaments", filamentsArr)
            put("energy_settings", JSONObject().apply {
                put("price_per_kwh", energySettings.pricePerKwh)
                put("estimated_avg_watts", energySettings.estimatedAvgWatts)
                put("currency", energySettings.currency)
                put("max_watts_alert", energySettings.maxWattsAlert)
            })
            put("energy_records", energyRecordsArr)
            put("dashboard_cards", dashboardCardsToJsonArray(cfg.dashboardCards))
            if (includeExternalStores) {
                val webTheme = WebThemeStore.load()
                val mappedThemeId = mapWebPresetToMobileThemeId(webTheme.presetId)
                put("theme", WebThemeStore.toJsonObject(webTheme))
                put("theme_id", mappedThemeId)
                put("app_theme", mappedThemeId)
                val langs = WebLanguageStore.toJsonArray()
                if (langs.length() > 0) put("custom_languages", langs)
                val webPlugins = WebPluginStore.toBackupJsonArray()
                if (webPlugins.length() > 0) put("web_plugins", webPlugins)
                val downloaded = WebEnergyTracker.loadDownloadedKeys()
                if (downloaded.isNotEmpty()) {
                    put("downloaded_files", JSONArray().apply { downloaded.forEach { put(it) } })
                }
                SnapmakerCloudAccount(File(WebDataPaths.dataDir(), "snapmaker_cloud.json"))
                    .exportSessionJson()
                    ?.let { put("snapmaker_cloud", it) }
            }
        }
        return root.toString(2)
    }

    fun importBackupJson(jsonText: String): Result<WebConfig> =
        parseJson(jsonText, applyExternalStores = true)

    fun parseJson(jsonText: String, applyExternalStores: Boolean = false): Result<WebConfig> = runCatching {
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("profiles") ?: error("Chybí pole 'profiles'")
        val profiles = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val legacyUseRemote = o.optBoolean("use_remote", false)
                val connMode = PrinterConnectionMode.fromWire(o.optString("connection_mode", ""), legacyUseRemote)
                add(
                    PrinterProfile(
                        id = o.optString("id", "p_$i"),
                        name = o.optString("name", "Klipper"),
                        host = o.optString("host", ""),
                        port = o.optString("port", "7125").ifBlank { "7125" },
                        remoteUrl = o.optString("remote_url", ""),
                        useRemote = (connMode == PrinterConnectionMode.CF),
                        connectionMode = connMode,
                        remoteToken = o.optString("remote_token", ""),
                        snapmakerSn = o.optString("snapmaker_sn", ""),
                        snapmakerDeviceId = o.optString("snapmaker_device_id", ""),
                        snapmakerDeviceName = o.optString("snapmaker_device_name", ""),
                        fallbackCamUrl = o.optString("cam_url", ""),
                        fallbackCamMode = WebRtcMode.entries.firstOrNull { it.name == o.optString("cam_mode") } ?: WebRtcMode.CAMERA_STREAMER,
                        powerMode = PowerMode.entries.firstOrNull { it.name == o.optString("power_mode") } ?: PowerMode.NONE,
                        shellyHost = o.optString("shelly_host", ""),
                        shellyRemoteUrl = o.optString("shelly_remote_url", ""),
                        mqttPrefix = o.optString("mqtt_prefix", ""),
                        dryerHost = o.optString("dryer_host", ""),
                        dryerRemoteUrl = o.optString("dryer_remote_url", "")
                    )
                )
            }
        }
        val savedActive = root.optString("active_profile_id", "")
        val activeId = profiles.firstOrNull { it.id == savedActive }?.id ?: profiles.firstOrNull()?.id.orEmpty()
        val m = root.optJSONObject("mqtt")
        val mqtt = MqttConfig(
            host = m?.optString("host", "") ?: "",
            port = m?.optString("port", "1883")?.ifBlank { "1883" } ?: "1883",
            user = m?.optString("user", "") ?: "",
            pass = m?.optString("pass", "") ?: ""
        )
        val langCode = root.optString("lang", "auto").trim().ifBlank { "auto" }.lowercase()
        val snapMs = root.optLong("snapshot_interval_ms", 600L).coerceIn(250L, 10000L)
        val mjpegFps = (if (root.has("mjpeg_fps")) root.optInt("mjpeg_fps", 0) else root.optInt("mjpegFps", 0)).coerceIn(0, 60)
        val cfCamMode = root.optString("cf_cam_mode", root.optString("cfCamMode", "mjpeg"))
            .trim().lowercase().let { if (it == "snapshot") "snapshot" else "mjpeg" }
        val autoLanCf = if (root.has("auto_switch_lan_cf")) root.optBoolean("auto_switch_lan_cf", true) else true

        if (applyExternalStores) {
            root.optJSONArray("filaments")?.let { fArr ->
                if (fArr.length() > 0) {
                    val importedSlots = MutableList(4) { i ->
                        FilamentSlotInfo(colorHex = FilamentPalette[i % FilamentPalette.size])
                    }
                    for (i in 0 until fArr.length()) {
                        val f = fArr.optJSONObject(i) ?: continue
                        val idx = f.optInt("index", i).coerceIn(0, 3)
                        importedSlots[idx] = FilamentSlotInfo(
                            material = f.optString("material", "PLA"),
                            colorHex = f.optLong("color_hex", f.optLong("colorHex", FilamentPalette[idx % FilamentPalette.size])),
                            temp = f.optInt("temp", 210)
                        )
                    }
                    WebFilamentStore.replaceAll(importedSlots)
                }
            }

            root.optJSONObject("energy_settings")?.let { eObj ->
                WebEnergyTracker.saveSettings(
                    EnergySettings(
                        pricePerKwh = eObj.optDouble("price_per_kwh", 6.0).coerceAtLeast(0.0),
                        estimatedAvgWatts = eObj.optDouble("estimated_avg_watts", 150.0).coerceAtLeast(1.0),
                        currency = eObj.optString("currency", "Kč").ifBlank { "Kč" },
                        maxWattsAlert = eObj.optDouble("max_watts_alert", 0.0).coerceAtLeast(0.0)
                    )
                )
            }

            if (root.has("energy_records")) {
                val rArr = root.optJSONArray("energy_records")
                val records = buildList {
                    if (rArr != null) {
                        for (i in 0 until rArr.length()) {
                            val r = rArr.optJSONObject(i) ?: continue
                            add(
                                MeasuredPrintEnergy(
                                    profileId = r.optString("profileId", ""),
                                    filename = r.optString("filename", ""),
                                    endTimeSec = r.optLong("endTimeSec", 0L),
                                    kwh = r.optDouble("kwh", 0.0),
                                    durationSec = r.optLong("durationSec", 0L)
                                )
                            )
                        }
                    }
                }
                WebEnergyTracker.replaceRecords(records)
            }

            root.optJSONObject("theme")?.let { tObj ->
                WebThemeStore.save(WebThemeStore.fromJsonObject(tObj))
            } ?: run {
                val rawThemeId = root.optString("theme_id", root.optString("app_theme", "")).trim()
                if (rawThemeId.isNotBlank()) {
                    val curTheme = WebThemeStore.load()
                    WebThemeStore.save(curTheme.copy(presetId = mapMobileThemeIdToWebPreset(rawThemeId)))
                }
            }

            root.optJSONArray("custom_languages")?.let { lArr ->
                for (i in 0 until lArr.length()) {
                    val lObj = lArr.optJSONObject(i) ?: continue
                    val hint = lObj.optString("code", lObj.optJSONObject("_meta")?.optString("code", "") ?: "custom_$i")
                    WebLanguageStore.savePack(lObj.toString(), fileNameHint = hint)
                }
            }

            root.optJSONArray("web_plugins")?.let { pArr ->
                for (i in 0 until pArr.length()) {
                    val pObj = pArr.optJSONObject(i) ?: continue
                    val hint = pObj.optString("id", "plugin_$i")
                    WebPluginStore.installPluginBundleJson(pObj.toString(), fileNameHint = hint)
                }
            }

            root.optJSONArray("downloaded_files")?.let { dArr ->
                val keys = buildSet {
                    for (i in 0 until dArr.length()) {
                        val k = dArr.optString(i, "").trim()
                        if (k.isNotBlank()) add(k)
                    }
                }
                if (keys.isNotEmpty()) {
                    WebEnergyTracker.saveDownloadedKeys(WebEnergyTracker.loadDownloadedKeys() + keys)
                }
            }

            root.optJSONObject("snapmaker_cloud")?.let { smObj ->
                SnapmakerCloudAccount(File(WebDataPaths.dataDir(), "snapmaker_cloud.json"))
                    .importSessionJson(smObj)
            }
        }

        val dashboardCards = if (root.has("dashboard_cards")) {
            parseDashboardCardsJsonArray(root.optJSONArray("dashboard_cards"))
        } else {
            defaultDashboardCards()
        }
        val multiacePreflight = root.optBoolean("multiace_preflight", root.optBoolean("multiacePreflight", false))
        val rawSelect = root.optString("multiace_select", root.optString("multiaceSelect", "auto")).trim().lowercase()
        val multiaceSelect = if (rawSelect in setOf("auto", "on_mismatch", "manual")) rawSelect else "auto"
        val rawTol = root.optString("multiace_tolerance", root.optString("multiaceTolerance", "exact")).trim().lowercase()
        val multiaceTolerance = if (rawTol in setOf("exact", "near", "material")) rawTol else "exact"
        val rawSlicerMode = root.optString("slicer_mode", root.optString("slicerMode", "quick")).trim().lowercase()
        val slicerMode = if (rawSlicerMode == "full") "full" else "quick"

        WebConfig(
            profiles = profiles,
            activeProfileId = activeId,
            mqttConfig = mqtt,
            languageCode = langCode,
            snapshotIntervalMs = snapMs,
            mjpegFps = mjpegFps,
            cfCamMode = cfCamMode,
            autoSwitchLanCf = autoLanCf,
            dashboardCards = dashboardCards,
            multiacePreflight = multiacePreflight,
            multiaceSelect = multiaceSelect,
            multiaceTolerance = multiaceTolerance,
            slicerMode = slicerMode
        )
    }
}
