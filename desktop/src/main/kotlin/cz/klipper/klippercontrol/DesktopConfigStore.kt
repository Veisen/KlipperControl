package cz.klipper.klippercontrol

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

enum class WebRtcMode { CAMERA_STREAMER, WHEP, GO2RTC_WS, JANUS, UV4L }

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

fun estimateDesktopDashboardCardHeight(
    cardId: String,
    toolheadCount: Int,
    sensorCount: Int
): Int = when (cardId) {
    DashboardCardIds.CAMERA -> 290
    DashboardCardIds.PRINT_STATUS -> 240
    DashboardCardIds.HEADS_BED -> {
        val toolRows = if (toolheadCount <= 1) 1 else (toolheadCount + 1) / 2
        80 + toolRows * 74 + 54
    }
    DashboardCardIds.POWER -> 125
    DashboardCardIds.TEMP_CHART -> 260
    DashboardCardIds.TUNING -> 215
    DashboardCardIds.SENSORS -> 60 + ((sensorCount.coerceAtLeast(1) + 1) / 2) * 44
    DashboardCardIds.QUICK_ACTIONS -> 165
    DashboardCardIds.CONSOLE -> 260
    else -> 180
}

fun splitDesktopDashboardCardsIntoColumns(
    visibleCardIds: List<String>,
    estimateHeight: (String) -> Int
): Pair<List<String>, List<String>> {
    val left = mutableListOf<String>()
    val right = mutableListOf<String>()
    var leftH = 0
    var rightH = 0
    visibleCardIds.forEach { id ->
        val h = estimateHeight(id).coerceAtLeast(60)
        if (leftH <= rightH) {
            left.add(id)
            leftH += h
        } else {
            right.add(id)
            rightH += h
        }
    }
    return left to right
}

enum class DesktopThemePreset(
    val id: String,
    val labelCs: String,
    val labelEn: String,
    val isDark: Boolean,
    val swatchHex: Long
) {
    DARK("dark", "Tmavý (Klipper)", "Dark (Klipper)", true, 0xFF38BDF8L),
    MIDNIGHT("midnight", "Půlnoční fialový", "Midnight Purple", true, 0xFFA78BFAL),
    SLATE("slate", "Břidlicový tyrkys", "Slate Teal", true, 0xFF2DD4BFL),
    AMBER("amber", "Jantarový", "Amber Gold", true, 0xFFF59E0BL),
    EMERALD("emerald", "Smaragdový", "Emerald", true, 0xFF34D399L),
    DAYLIGHT("daylight", "Světlý (Daylight)", "Light (Daylight)", false, 0xFF2563EBL);

    companion object {
        fun fromId(id: String?): DesktopThemePreset =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: DARK
    }
}

data class DesktopConfig(
    val profiles: List<PrinterProfile> = emptyList(),
    val activeProfileId: String = "",
    val mqttConfig: MqttConfig = MqttConfig(),
    val languageCode: String = "auto",
    val snapshotIntervalMs: Long = 600L,
    val mjpegFps: Int = 0,
    val cfCamMode: String = "mjpeg",
    val autoSwitchLanCf: Boolean = true,
    val dashboardCards: List<DashboardCardConfig> = defaultDashboardCards(),
    val themeId: String = "dark"
) {
    val language: AppLanguage
        get() = AppLanguage.entries.firstOrNull { it.code == languageCode } ?: AppLanguage.AUTO
}

object DesktopDataPaths {
    fun dataDir(): File {
        val os = System.getProperty("os.name").lowercase()
        val baseDir = when {
            os.contains("win") -> File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "KlipperControl")
            os.contains("mac") -> File(System.getProperty("user.home"), "Library/Application Support/KlipperControl")
            else -> File(System.getProperty("user.home"), ".config/KlipperControl")
        }
        if (!baseDir.exists()) baseDir.mkdirs()
        return baseDir
    }
}

object DesktopLanguageStore {
    fun languagesDir(): File {
        val dir = File(DesktopDataPaths.dataDir(), "languages")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listPacks(): List<CustomLanguagePack> = LanguagePackHelper.listPacksFromDir(languagesDir())

    fun savePack(rawJson: String, fileNameHint: String = ""): Result<CustomLanguagePack> =
        LanguagePackHelper.savePackToDir(languagesDir(), rawJson, fileNameHint)

    fun deletePack(code: String): Boolean =
        LanguagePackHelper.deletePackFromDir(languagesDir(), code)
}

object DesktopFilamentStore {
    private fun filamentFile() = File(DesktopDataPaths.dataDir(), "filament_slots.json")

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
}

object DesktopConfigStore {
    private fun configFile() = File(DesktopDataPaths.dataDir(), "config.json")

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

    fun load(): DesktopConfig {
        val f = configFile()
        if (!f.exists()) return DesktopConfig()
        return parseJson(f.readText(), applyExternalStores = false).getOrDefault(DesktopConfig())
    }

    fun save(cfg: DesktopConfig) {
        configFile().writeText(toJson(cfg))
    }

    fun exportBackupJson(cfg: DesktopConfig): String = toJson(cfg, includeExternalStores = true)

    fun toJson(cfg: DesktopConfig, includeExternalStores: Boolean = false): String {
        val arr = JSONArray()
        cfg.profiles.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("host", p.host)
                put("port", p.port)
                put("remote_url", p.remoteUrl)
                put("use_remote", p.connectionMode == PrinterConnectionMode.CF || p.useRemote)
                put("connection_mode", p.connectionMode.wire)
                put("remote_token", p.remoteToken)
                put("snapmaker_sn", p.snapmakerSn)
                put("snapmaker_device_id", p.snapmakerDeviceId)
                put("snapmaker_device_name", p.snapmakerDeviceName)
                put("cam_url", p.fallbackCamUrl)
                put("cam_mode", p.fallbackCamMode.name)
                put("power_mode", p.powerMode.name)
                put("shelly_host", p.shellyHost)
                put("shelly_remote_url", p.shellyRemoteUrl)
                put("mqtt_prefix", p.mqttPrefix)
                put("dryer_host", p.dryerHost)
                put("dryer_remote_url", p.dryerRemoteUrl)
            })
        }
        val filamentsArr = JSONArray()
        DesktopFilamentStore.slots.value.forEachIndexed { i, slot ->
            filamentsArr.put(JSONObject().apply {
                put("index", i)
                put("material", slot.material)
                put("color_hex", slot.colorHex)
                put("temp", slot.temp)
            })
        }
        val energySettings = DesktopEnergyTracker.loadSettings(cfg.language)
        val energyRecordsArr = JSONArray()
        DesktopEnergyTracker.loadRecords().forEach { r ->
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
            put("filaments", filamentsArr)
            put("energy_settings", JSONObject().apply {
                put("price_per_kwh", energySettings.pricePerKwh)
                put("estimated_avg_watts", energySettings.estimatedAvgWatts)
                put("currency", energySettings.currency)
                put("max_watts_alert", energySettings.maxWattsAlert)
            })
            put("energy_records", energyRecordsArr)
            put("dashboard_cards", dashboardCardsToJsonArray(cfg.dashboardCards))
            put("theme_id", cfg.themeId)
            put("app_theme", cfg.themeId)
            if (includeExternalStores) {
                val langsArr = JSONArray().apply {
                    DesktopLanguageStore.listPacks().forEach { pack ->
                        put(JSONObject().apply {
                            put("code", pack.code)
                            put("name", pack.name)
                            put("author", pack.author)
                            put("strings", JSONObject().apply {
                                pack.strings.forEach { (k, v) -> put(k, v) }
                            })
                        })
                    }
                }
                if (langsArr.length() > 0) put("custom_languages", langsArr)

                val pluginsArr = JSONArray().apply {
                    DesktopPluginStore.listPlugins().forEach { plugin ->
                        put(PluginJsonHelper.toJsonObject(plugin))
                    }
                }
                if (pluginsArr.length() > 0) put("plugins", pluginsArr)

                val downloaded = DesktopEnergyTracker.loadDownloadedKeys()
                if (downloaded.isNotEmpty()) {
                    put("downloaded_files", JSONArray().apply { downloaded.forEach { put(it) } })
                }

                SnapmakerCloudAccount(File(DesktopDataPaths.dataDir(), "snapmaker_cloud.json"))
                    .exportSessionJson()
                    ?.let { put("snapmaker_cloud", it) }
            }
        }
        return root.toString(2)
    }

    fun importBackupJson(jsonText: String): Result<DesktopConfig> =
        parseJson(jsonText, applyExternalStores = true)

    fun parseJson(jsonText: String, applyExternalStores: Boolean = false): Result<DesktopConfig> = runCatching {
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
                    DesktopFilamentStore.replaceAll(importedSlots)
                }
            }

            root.optJSONObject("energy_settings")?.let { eObj ->
                DesktopEnergyTracker.saveSettings(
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
                DesktopEnergyTracker.replaceRecords(records)
            }

            root.optJSONArray("custom_languages")?.let { lArr ->
                for (i in 0 until lArr.length()) {
                    val lObj = lArr.optJSONObject(i) ?: continue
                    val hint = lObj.optString("code", lObj.optJSONObject("_meta")?.optString("code", "") ?: "custom_$i")
                    DesktopLanguageStore.savePack(lObj.toString(), fileNameHint = hint)
                }
            }

            root.optJSONArray("plugins")?.let { pArr ->
                for (i in 0 until pArr.length()) {
                    val pObj = pArr.optJSONObject(i) ?: continue
                    val hint = pObj.optString("id", "plugin_$i")
                    DesktopPluginStore.savePlugin(pObj.toString(), fileNameHint = hint)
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
                    DesktopEnergyTracker.saveDownloadedKeys(DesktopEnergyTracker.loadDownloadedKeys() + keys)
                }
            }

            root.optJSONObject("snapmaker_cloud")?.let { smObj ->
                SnapmakerCloudAccount(File(DesktopDataPaths.dataDir(), "snapmaker_cloud.json"))
                    .importSessionJson(smObj)
            }
        }

        val dashboardCards = if (root.has("dashboard_cards")) {
            parseDashboardCardsJsonArray(root.optJSONArray("dashboard_cards"))
        } else {
            defaultDashboardCards()
        }
        val rawTheme = root.optString(
            "theme_id",
            root.optString("app_theme", root.optJSONObject("theme")?.optString("presetId", "dark").orEmpty())
        ).let { if (it.equals("default", true)) "dark" else it }
        val themeId = DesktopThemePreset.fromId(rawTheme).id

        DesktopConfig(
            profiles = profiles,
            activeProfileId = activeId,
            mqttConfig = mqtt,
            languageCode = langCode,
            snapshotIntervalMs = snapMs,
            mjpegFps = mjpegFps,
            cfCamMode = cfCamMode,
            autoSwitchLanCf = autoLanCf,
            dashboardCards = dashboardCards,
            themeId = themeId
        )
    }
}
