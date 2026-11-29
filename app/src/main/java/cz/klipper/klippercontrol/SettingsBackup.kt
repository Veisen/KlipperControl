package cz.klipper.klippercontrol

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

data class BackupFilamentSlot(
    val index: Int,
    val material: String,
    val colorHex: Long,
    val temp: Int
)

data class AppBackupData(
    val profiles: List<PrinterProfile>,
    val activeProfileId: String,
    val mqttConfig: MqttConfig,
    val language: AppLanguage,
    val runInBackground: Boolean? = null,
    val snapshotIntervalMs: Long? = null,
    val autoSwitchLanCf: Boolean? = null,
    val aaCoolwalkMediaWidget: Boolean? = null,
    val filaments: List<BackupFilamentSlot> = emptyList(),
    val energySettings: EnergySettings? = null,
    val energyRecords: List<MeasuredPrintEnergy>? = null
)

object SettingsBackup {
    fun exportToJson(
        context: Context,
        profiles: List<PrinterProfile>,
        activeProfileId: String,
        mqttConfig: MqttConfig,
        language: AppLanguage,
        runInBackground: Boolean,
        snapshotIntervalMs: Long,
        autoSwitchLanCf: Boolean
    ): String {
        val profilesArr = JSONArray()
        profiles.forEach { p ->
            profilesArr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("host", p.host)
                put("port", p.port)
                put("remote_url", p.remoteUrl)
                put("use_remote", p.useRemote)
                put("remote_token", p.remoteToken)
                put("cam_url", p.fallbackCamUrl)
                put("cam_mode", p.fallbackCamMode.name)
                put("power_mode", p.powerMode.name)
                put("shelly_host", p.shellyHost)
                put("shelly_remote_url", p.shellyRemoteUrl)
                put("mqtt_prefix", p.mqttPrefix)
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
            put("lang", language.code)
            put("run_in_background", runInBackground)
            put("snapshot_interval_ms", snapshotIntervalMs)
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
        }
        return root.toString(2)
    }

    fun importFromJson(jsonText: String): Result<AppBackupData> {
        return try {
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("profiles")
                ?: return Result.failure(IllegalArgumentException("Chybí pole 'profiles'"))

            val profiles = mutableListOf<PrinterProfile>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                profiles.add(
                    PrinterProfile(
                        id = o.optString("id", "p_$i"),
                        name = o.optString("name", "Klipper"),
                        host = o.optString("host", ""),
                        port = o.optString("port", "7125").ifBlank { "7125" },
                        remoteUrl = o.optString("remote_url", ""),
                        useRemote = o.optBoolean("use_remote", false),
                        remoteToken = o.optString("remote_token", ""),
                        fallbackCamUrl = o.optString("cam_url", ""),
                        fallbackCamMode = if (o.optString("cam_mode") == "WHEP") WebRtcMode.WHEP else WebRtcMode.CAMERA_STREAMER,
                        powerMode = PowerMode.entries.firstOrNull { it.name == o.optString("power_mode") } ?: PowerMode.NONE,
                        shellyHost = o.optString("shelly_host", ""),
                        shellyRemoteUrl = o.optString("shelly_remote_url", ""),
                        mqttPrefix = o.optString("mqtt_prefix", "")
                    )
                )
            }
            if (profiles.isEmpty()) {
                return Result.failure(IllegalArgumentException("Záloha neobsahuje žádné tiskárny"))
            }

            val savedActive = root.optString("active_profile_id", "")
            val activeId = profiles.firstOrNull { it.id == savedActive }?.id ?: profiles.first().id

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

            Result.success(
                AppBackupData(
                    profiles = profiles,
                    activeProfileId = activeId,
                    mqttConfig = mqtt,
                    language = lang,
                    runInBackground = bg,
                    snapshotIntervalMs = snapMs,
                    autoSwitchLanCf = autoLanCf,
                    aaCoolwalkMediaWidget = aaCoolwalk,
                    filaments = filaments,
                    energySettings = energySettings,
                    energyRecords = energyRecords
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