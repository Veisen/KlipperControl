package cz.klipper.klippercontrol

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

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

object DesktopEnergyTracker {
    private fun settingsFile() = File(DesktopDataPaths.dataDir(), "energy_settings.json")
    private fun downloadedFile() = File(DesktopDataPaths.dataDir(), "downloaded_files.json")
    private fun recordsFile() = File(DesktopDataPaths.dataDir(), "energy_records.json")
    private fun activePrintFile(profileId: String) = File(DesktopDataPaths.dataDir(), "energy_active_${profileId.replace(Regex("[^a-zA-Z0-9_-]"), "_")}.json")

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

    fun resolveEnergyKwh(job: PrintHistoryItem, settings: EnergySettings): Double {
        return (job.printDurationSec / 3600.0) * (settings.estimatedAvgWatts / 1000.0)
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

    fun calculateCurrentMonthKwh(jobs: List<PrintHistoryItem>, settings: EnergySettings): Double {
        val cal = Calendar.getInstance()
        val curYear = cal.get(Calendar.YEAR)
        val curMonth = cal.get(Calendar.MONTH)
        return jobs.sumOf { job ->
            if (job.startTimeSec <= 0L) 0.0
            else {
                val jc = Calendar.getInstance().apply { timeInMillis = job.startTimeSec * 1000L }
                if (jc.get(Calendar.YEAR) == curYear && jc.get(Calendar.MONTH) == curMonth) {
                    resolveEnergyKwh(job, settings)
                } else 0.0
            }
        }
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
