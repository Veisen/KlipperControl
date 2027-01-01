package cz.klipper.klippercontrol

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class BackupFilamentSlot(
    val index: Int,
    val material: String,
    val colorHex: Long,
    val temp: Int
)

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

fun estimateDashboardCardHeight(
    cardId: String,
    compactPrint: Boolean,
    toolheadCount: Int,
    sensorCount: Int
): Int = when (cardId) {
    DashboardCardIds.CAMERA -> 260
    DashboardCardIds.PRINT_STATUS -> if (compactPrint) 190 else 235
    DashboardCardIds.HEADS_BED -> {
        val toolRows = if (toolheadCount <= 1) 1 else (toolheadCount + 1) / 2
        85 + toolRows * 76 + 56
    }
    DashboardCardIds.POWER -> 120
    DashboardCardIds.TEMP_CHART -> 250
    DashboardCardIds.TUNING -> 210
    DashboardCardIds.SENSORS -> 60 + ((sensorCount.coerceAtLeast(1) + 1) / 2) * 44
    DashboardCardIds.QUICK_ACTIONS -> 175
    DashboardCardIds.CONSOLE -> 260
    else -> 180
}

fun splitDashboardCardsIntoColumns(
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

data class AppBackupData(
    val profiles: List<PrinterProfile>,
    val activeProfileId: String,
    val mqttConfig: MqttConfig,
    val language: AppLanguage,
    val languageCode: String = language.code,
    val runInBackground: Boolean? = null,
    val snapshotIntervalMs: Long? = null,
    val mjpegFps: Int? = null,
    val cfCamMode: String? = null,
    val autoSwitchLanCf: Boolean? = null,
    val aaCoolwalkMediaWidget: Boolean? = null,
    val filaments: List<BackupFilamentSlot> = emptyList(),
    val energySettings: EnergySettings? = null,
    val energyRecords: List<MeasuredPrintEnergy>? = null,
    val dashboardCards: List<DashboardCardConfig>? = null,
    val themeId: String? = null,
    val slicerMode: String? = null,
    val multiacePreflight: Boolean? = null,
    val multiaceSelect: String? = null,
    val multiaceTolerance: String? = null
)

object AppLanguageStore {
    fun languagesDir(context: Context): File {
        val dir = File(context.filesDir, "languages")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listPacks(context: Context): List<CustomLanguagePack> =
        LanguagePackHelper.listPacksFromDir(languagesDir(context))

    fun savePack(context: Context, rawJson: String, fileNameHint: String = ""): Result<CustomLanguagePack> =
        LanguagePackHelper.savePackToDir(languagesDir(context), rawJson, fileNameHint)

    fun deletePack(context: Context, code: String): Boolean =
        LanguagePackHelper.deletePackFromDir(languagesDir(context), code)
}

object SettingsBackup {
    fun loadDashboardCards(context: Context): List<DashboardCardConfig> {
        val raw = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            .getString("dashboard_cards_json", null)
        if (raw.isNullOrBlank()) return defaultDashboardCards()
        return runCatching {
            parseDashboardCardsJsonArray(JSONArray(raw))
        }.getOrDefault(defaultDashboardCards())
    }

    fun saveDashboardCards(context: Context, cards: List<DashboardCardConfig>) {
        val normalized = normalizeDashboardCards(cards)
        context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE).edit {
            putString("dashboard_cards_json", dashboardCardsToJsonArray(normalized).toString())
        }
    }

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

    fun exportToJson(
        context: Context,
        profiles: List<PrinterProfile>,
        activeProfileId: String,
        mqttConfig: MqttConfig,
        language: AppLanguage,
        runInBackground: Boolean,
        snapshotIntervalMs: Long,
        autoSwitchLanCf: Boolean,
        dashboardCards: List<DashboardCardConfig> = loadDashboardCards(context),
        languageCode: String = language.code,
        themeId: String = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            .getString("app_theme", "dark") ?: "dark",
        slicerMode: String = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            .getString("slicer_ui_mode", "quick") ?: "quick",
        multiacePreflight: Boolean = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            .getBoolean("multiace_preflight", false),
        multiaceSelect: String = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            .getString("multiace_select", "auto") ?: "auto",
        multiaceTolerance: String = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            .getString("multiace_tolerance", "exact") ?: "exact",
        mjpegFps: Int = context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            .getInt("mjpeg_fps", 0).coerceIn(0, 60),
        cfCamMode: String = (context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE)
            .getString("cf_cam_mode", "mjpeg") ?: "mjpeg")
            .let { if (it.equals("snapshot", true)) "snapshot" else "mjpeg" }
    ): String {
        val profilesArr = JSONArray()
        profiles.forEach { p ->
            profilesArr.put(JSONObject().apply {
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

        val filPrefs = context.getSharedPreferences("u1_filaments", Context.MODE_PRIVATE)
        val filamentsArr = JSONArray()
        for (i in 0 until 4) {
            filamentsArr.put(JSONObject().apply {
                put("index", i)
                put("material", filPrefs.getString("mat_$i", "PLA") ?: "PLA")
                put("color_hex", filPrefs.getLong("col_$i", FilamentPalette[i % FilamentPalette.size]))
                put("temp", filPrefs.getInt("tmp_$i", 210))
            })
        }

        val energySettings = PrintEnergyTracker.loadSettings(context)
        val energyRecordsArr = JSONArray()
        PrintEnergyTracker.loadRecords(context).forEach { r ->
            energyRecordsArr.put(JSONObject().apply {
                put("profileId", r.profileId)
                put("filename", r.filename)
                put("endTimeSec", r.endTimeSec)
                put("kwh", r.kwh)
                put("durationSec", r.durationSec)
            })
        }

        val langsArr = JSONArray().apply {
            AppLanguageStore.listPacks(context).forEach { pack ->
                put(JSONObject().apply {
                    put("code", pack.code)
                    put("name", pack.name)
                    if (pack.author.isNotBlank()) put("author", pack.author)
                    put("strings", JSONObject().apply {
                        pack.strings.forEach { (k, v) -> put(k, v) }
                    })
                })
            }
        }
        val pluginsArr = JSONArray().apply {
            AppPluginStore.listPlugins(context).forEach { plugin ->
                put(PluginJsonHelper.toJsonObject(plugin))
            }
        }
        val downloadedKeys = context.getSharedPreferences("u1_downloaded_files", Context.MODE_PRIVATE)
            .getStringSet("keys", emptySet())
            .orEmpty()
        val snapmakerCloudJson = runCatching {
            SnapmakerCloudStore.account(context).exportSessionJson()
        }.getOrNull()

        val root = JSONObject().apply {
            put("version", 3)
            put("active_profile_id", activeProfileId)
            put("profiles", profilesArr)
            put("mqtt", JSONObject().apply {
                put("host", mqttConfig.host)
                put("port", mqttConfig.port)
                put("user", mqttConfig.user)
                put("pass", mqttConfig.pass)
            })
            put("lang", languageCode)
            put("run_in_background", runInBackground)
            put("snapshot_interval_ms", snapshotIntervalMs)
            put("mjpeg_fps", mjpegFps.coerceIn(0, 60))
            put("cf_cam_mode", if (cfCamMode.equals("snapshot", true)) "snapshot" else "mjpeg")
            put("auto_switch_lan_cf", autoSwitchLanCf)
            put("aa_coolwalk_media_widget", cz.klipper.klippercontrol.auto.CarMediaBridge.isEnabled(context))
            put("filaments", filamentsArr)
            put("energy_settings", JSONObject().apply {
                put("price_per_kwh", energySettings.pricePerKwh)
                put("estimated_avg_watts", energySettings.estimatedAvgWatts)
                put("currency", energySettings.currency)
                put("max_watts_alert", energySettings.maxWattsAlert)
            })
            put("energy_records", energyRecordsArr)
            put("dashboard_cards", dashboardCardsToJsonArray(dashboardCards))
            put("theme_id", themeId)
            put("app_theme", themeId)
            put("slicer_mode", slicerMode)
            put("multiace_preflight", multiacePreflight)
            put("multiace_select", multiaceSelect)
            put("multiace_tolerance", multiaceTolerance)
            if (langsArr.length() > 0) put("custom_languages", langsArr)
            if (pluginsArr.length() > 0) put("plugins", pluginsArr)
            if (downloadedKeys.isNotEmpty()) {
                put("downloaded_files", JSONArray().apply { downloadedKeys.forEach { put(it) } })
            }
            snapmakerCloudJson?.let { put("snapmaker_cloud", it) }
        }
        return root.toString(2)
    }

    fun importFromJson(jsonText: String, context: Context? = null): Result<AppBackupData> {
        return try {
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("profiles")
                ?: return Result.failure(IllegalArgumentException("Chybí pole 'profiles'"))

            val profiles = mutableListOf<PrinterProfile>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val legacyUseRemote = o.optBoolean("use_remote", false)
                val connMode = PrinterConnectionMode.fromWire(o.optString("connection_mode", ""), legacyUseRemote)
                profiles.add(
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
            val savedActive = root.optString("active_profile_id", "")
            val activeId = profiles.firstOrNull { it.id == savedActive }?.id
                ?: profiles.firstOrNull()?.id.orEmpty()

            val mqttObj = root.optJSONObject("mqtt")
            val mqtt = MqttConfig(
                host = mqttObj?.optString("host", "") ?: "",
                port = mqttObj?.optString("port", "1883")?.ifBlank { "1883" } ?: "1883",
                user = mqttObj?.optString("user", "") ?: "",
                pass = mqttObj?.optString("pass", "") ?: ""
            )

            val langCode = root.optString("lang", AppLanguage.AUTO.code)
            val lang = AppLanguage.entries.firstOrNull { it.code == langCode } ?: AppLanguage.AUTO
            val bg = if (root.has("run_in_background")) root.optBoolean("run_in_background", false) else null
            val snapMs = if (root.has("snapshot_interval_ms")) {
                root.optLong("snapshot_interval_ms", 600L).coerceIn(250L, 10000L)
            } else {
                null
            }
            val mjpegFps = when {
                root.has("mjpeg_fps") -> root.optInt("mjpeg_fps", 0).coerceIn(0, 60)
                root.has("mjpegFps") -> root.optInt("mjpegFps", 0).coerceIn(0, 60)
                else -> null
            }
            val cfCamMode = when {
                root.has("cf_cam_mode") || root.has("cfCamMode") -> {
                    val raw = root.optString("cf_cam_mode", root.optString("cfCamMode", "mjpeg")).trim().lowercase()
                    if (raw == "snapshot") "snapshot" else "mjpeg"
                }
                else -> null
            }
            val autoLanCf = if (root.has("auto_switch_lan_cf")) {
                root.optBoolean("auto_switch_lan_cf", true)
            } else {
                null
            }
            val aaCoolwalk = if (root.has("aa_coolwalk_media_widget")) {
                root.optBoolean("aa_coolwalk_media_widget", false)
            } else {
                null
            }

            val filaments = mutableListOf<BackupFilamentSlot>()
            root.optJSONArray("filaments")?.let { fArr ->
                for (i in 0 until fArr.length()) {
                    val f = fArr.optJSONObject(i) ?: continue
                    val idx = f.optInt("index", i).coerceIn(0, 3)
                    filaments.add(
                        BackupFilamentSlot(
                            index = idx,
                            material = f.optString("material", "PLA"),
                            colorHex = f.optLong("color_hex", f.optLong("colorHex", FilamentPalette[idx % FilamentPalette.size])),
                            temp = f.optInt("temp", 210)
                        )
                    )
                }
            }

            val energySettings = root.optJSONObject("energy_settings")?.let { eObj ->
                EnergySettings(
                    pricePerKwh = eObj.optDouble("price_per_kwh", 6.0).coerceAtLeast(0.0),
                    estimatedAvgWatts = eObj.optDouble("estimated_avg_watts", 150.0).coerceAtLeast(1.0),
                    currency = eObj.optString("currency", "Kč").ifBlank { "Kč" },
                    maxWattsAlert = eObj.optDouble("max_watts_alert", 0.0).coerceAtLeast(0.0)
                )
            }

            val energyRecords = if (root.has("energy_records")) {
                val rArr = root.optJSONArray("energy_records")
                buildList<MeasuredPrintEnergy> {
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
            } else {
                null
            }

            val dashboardCards = if (root.has("dashboard_cards")) {
                parseDashboardCardsJsonArray(root.optJSONArray("dashboard_cards"))
            } else {
                null
            }

            val rawTheme = root.optString(
                "app_theme",
                root.optString("theme_id", root.optJSONObject("theme")?.optString("presetId", "").orEmpty())
            ).trim()
            val themeId = if (rawTheme.isNotBlank()) {
                val mapped = if (rawTheme.equals("default", true)) "dark" else rawTheme
                AppThemePreset.fromId(mapped).id
            } else {
                null
            }
            val slicerMode = if (root.has("slicer_mode") || root.has("slicer_ui_mode")) {
                val raw = root.optString("slicer_mode", root.optString("slicer_ui_mode", "quick")).trim().lowercase()
                if (raw == "full") "full" else "quick"
            } else {
                null
            }
            val multiacePreflight = if (root.has("multiace_preflight")) {
                root.optBoolean("multiace_preflight", false)
            } else {
                null
            }
            val multiaceSelect = if (root.has("multiace_select")) {
                when (root.optString("multiace_select", "auto").lowercase()) {
                    "on_mismatch", "manual", "auto" -> root.optString("multiace_select", "auto").lowercase()
                    else -> "auto"
                }
            } else {
                null
            }
            val multiaceTolerance = if (root.has("multiace_tolerance")) {
                when (root.optString("multiace_tolerance", "exact").lowercase()) {
                    "exact", "near", "material" -> root.optString("multiace_tolerance", "exact").lowercase()
                    else -> "exact"
                }
            } else {
                null
            }

            if (context != null) {
                if (slicerMode != null) {
                    context.getSharedPreferences("u1_prefs", Context.MODE_PRIVATE).edit {
                        putString("slicer_ui_mode", slicerMode)
                    }
                }
                root.optJSONArray("custom_languages")?.let { lArr ->
                    for (i in 0 until lArr.length()) {
                        val lObj = lArr.optJSONObject(i) ?: continue
                        val hint = lObj.optString("code", lObj.optJSONObject("_meta")?.optString("code", "") ?: "custom_$i")
                        AppLanguageStore.savePack(context, lObj.toString(), fileNameHint = hint)
                    }
                }
                root.optJSONArray("plugins")?.let { pArr ->
                    for (i in 0 until pArr.length()) {
                        val pObj = pArr.optJSONObject(i) ?: continue
                        val hint = pObj.optString("id", "plugin_$i")
                        AppPluginStore.savePlugin(context, pObj.toString(), fileNameHint = hint)
                    }
                }
                root.optJSONArray("downloaded_files")?.let { dArr ->
                    val importedKeys = buildSet {
                        for (i in 0 until dArr.length()) {
                            val k = dArr.optString(i, "").trim()
                            if (k.isNotBlank()) add(k)
                        }
                    }
                    if (importedKeys.isNotEmpty()) {
                        val dlPrefs = context.getSharedPreferences("u1_downloaded_files", Context.MODE_PRIVATE)
                        val existing = dlPrefs.getStringSet("keys", emptySet()).orEmpty()
                        dlPrefs.edit {
                            putStringSet("keys", existing + importedKeys)
                        }
                    }
                }
                root.optJSONObject("snapmaker_cloud")?.let { smObj ->
                    runCatching {
                        SnapmakerCloudStore.account(context).importSessionJson(smObj)
                    }
                }
            }

            Result.success(
                AppBackupData(
                    profiles = profiles,
                    activeProfileId = activeId,
                    mqttConfig = mqtt,
                    language = lang,
                    languageCode = langCode,
                    runInBackground = bg,
                    snapshotIntervalMs = snapMs,
                    mjpegFps = mjpegFps,
                    cfCamMode = cfCamMode,
                    autoSwitchLanCf = autoLanCf,
                    aaCoolwalkMediaWidget = aaCoolwalk,
                    filaments = filaments,
                    energySettings = energySettings,
                    energyRecords = energyRecords,
                    dashboardCards = dashboardCards,
                    themeId = themeId,
                    slicerMode = slicerMode,
                    multiacePreflight = multiacePreflight,
                    multiaceSelect = multiaceSelect,
                    multiaceTolerance = multiaceTolerance
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun restoreFilaments(context: Context, filaments: List<BackupFilamentSlot>) {
        if (filaments.isEmpty()) return
        context.getSharedPreferences("u1_filaments", Context.MODE_PRIVATE).edit {
            filaments.forEach { slot ->
                val idx = slot.index.coerceIn(0, 3)
                putString("mat_$idx", slot.material)
                putLong("col_$idx", slot.colorHex)
                putInt("tmp_$idx", slot.temp)
            }
        }
    }
}